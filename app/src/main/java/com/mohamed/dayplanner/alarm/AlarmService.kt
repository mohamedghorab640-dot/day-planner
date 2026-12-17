package com.mohamed.dayplanner.alarm

import android.app.Notification
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import com.mohamed.dayplanner.data.AppDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicInteger

/**
 * Foreground service that keeps ringing + speaking while the alarm screen
 * is shown. Android kills background work aggressively, so the tone and the
 * native Arabic TextToSpeech live here (foreground, with a notification)
 * instead of in the receiver — this is what makes the alarm speak the item
 * name even when the app is closed and the phone is locked.
 *
 * The name is spoken again every 10 seconds for as long as it rings —
 * Mohamed explicitly wants repetition, not a single announcement.
 *
 * Actions (sent by AlarmActivity buttons):
 * - ACTION_STOP: stop tone + TTS and stop the service.
 * - ACTION_SPEAK_AGAIN: speak the item name again right now.
 *
 * NOTE: onStartCommand's intent is NULLABLE, so every extra is read with a
 * safe call (`intent?.get... ?: default`). Reading it directly was the exact
 * compile error that failed the Tanbeeh v6 GitHub build.
 */
class AlarmService : Service() {

    companion object {
        const val ACTION_STOP = "com.mohamed.dayplanner.ACTION_STOP"
        const val ACTION_SPEAK_AGAIN = "com.mohamed.dayplanner.ACTION_SPEAK_AGAIN"
        private const val SPEAK_REPEAT_MS = 10_000L
        private const val FIRST_SPEAK_DELAY_MS = 1_200L
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val handler = Handler(Looper.getMainLooper())
    private val generation = AtomicInteger(0)

    private var tts: TtsHelper? = null
    private var currentTitle: String = ""
    private var currentPhrase: String = ""

    /** «انطق اسم الموعد» toggle of the ringing item. */
    private var speakEnabled: Boolean = true

    private val speakRunnable = object : Runnable {
        override fun run() {
            if (speakEnabled && currentPhrase.isNotBlank()) {
                tts?.speak(currentPhrase)
            }
            handler.postDelayed(this, SPEAK_REPEAT_MS)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopRinging()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_SPEAK_AGAIN -> {
                speakAgain(intent?.getLongExtra(AlarmScheduler.EXTRA_ITEM_ID, -1L) ?: -1L)
                return START_STICKY
            }
        }

        val itemId = intent?.getLongExtra(AlarmScheduler.EXTRA_ITEM_ID, -1L) ?: -1L
        val extraTitle = intent?.getStringExtra(AlarmScheduler.EXTRA_TITLE) ?: ""
        val isPre = intent?.getBooleanExtra(AlarmScheduler.EXTRA_IS_PRE, false) ?: false
        val preMin = intent?.getIntExtra(AlarmScheduler.EXTRA_PRE_MIN, 0) ?: 0
        if (itemId == -1L) {
            stopSelf()
            return START_NOT_STICKY
        }

        AlarmReceiver.createChannel(this)
        currentTitle = extraTitle
        currentPhrase = TtsHelper.phraseFor(extraTitle, isPre, preMin)
        startForegroundWithType(ringingNotification())

        val myGeneration = generation.incrementAndGet()
        scope.launch {
            val item = AppDatabase.get(this@AlarmService).dayItemDao().getById(itemId)
            if (generation.get() != myGeneration) return@launch
            if (item == null || item.isDone || !item.alarmEnabled) {
                handler.post {
                    if (generation.get() == myGeneration) {
                        stopRinging()
                        stopSelf()
                    }
                }
                return@launch
            }
            handler.post {
                if (generation.get() != myGeneration) return@post
                currentTitle = item.title
                currentPhrase = TtsHelper.phraseFor(item.title, isPre, preMin)
                speakEnabled = item.speakEnabled
                tts?.shutdown()
                tts = TtsHelper(this@AlarmService)
                // Device ringtone chosen in the form wins; when none was
                // chosen (or it is no longer playable) fall back to the
                // built-in tones, so the alarm is never silent by accident.
                // صامت returns true on purpose: speech only.
                val deviceTonePlaying =
                    RingtoneHelper.playLoop(this@AlarmService, item.ringtoneUri)
                if (!deviceTonePlaying) {
                    SoundHelper.play(SoundHelper.selectedKey(this@AlarmService))
                }
                handler.removeCallbacks(speakRunnable)
                handler.postDelayed(speakRunnable, FIRST_SPEAK_DELAY_MS)
            }
        }
        return START_STICKY
    }

    private fun speakAgain(itemId: Long) {
        if (currentPhrase.isNotBlank()) {
            if (tts == null) tts = TtsHelper(this)
            tts?.speak(currentPhrase)
            return
        }
        if (itemId == -1L) return
        scope.launch {
            val item = AppDatabase.get(this@AlarmService).dayItemDao().getById(itemId)
                ?: return@launch
            handler.post {
                currentTitle = item.title
                currentPhrase = TtsHelper.phraseFor(item.title, isPre = false, preMin = 0)
                if (tts == null) tts = TtsHelper(this@AlarmService)
                tts?.speak(currentPhrase)
            }
        }
    }

    private fun startForegroundWithType(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                1,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            )
        } else {
            startForeground(1, notification)
        }
    }

    private fun ringingNotification(): Notification {
        return NotificationCompat.Builder(this, AlarmReceiver.CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("المنبه بيرن")
            .setContentText(currentTitle.ifBlank { "حان وقت الميعاد" })
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setOngoing(true)
            .build()
    }

    private fun stopRinging() {
        generation.incrementAndGet()
        handler.removeCallbacks(speakRunnable)
        SoundHelper.stop()
        RingtoneHelper.stop()
        tts?.stop()
        tts?.shutdown()
        tts = null
        currentTitle = ""
        currentPhrase = ""
    }

    override fun onDestroy() {
        stopRinging()
        scope.cancel()
        super.onDestroy()
    }
}
