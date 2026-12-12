package com.mohamed.dayplanner.alarm

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import java.util.concurrent.atomic.AtomicBoolean

/**
 * The 4 alarm sounds. No audio files are used — every sound is generated
 * in code with ToneGenerator, so there is no copyrighted audio and no
 * raw resources to bundle.
 *
 * Mapping (soundKey -> pattern):
 * - "classic"  جرس كلاسيك   : long bell-like tone, 2 short rings
 * - "digital"  صفارة رقمية  : fast high beeps
 * - "calm"     رنين هادي    : slow soft low tone
 * - "strong"   إنذار قوي    : loud fast alternating high/low siren
 *
 * [play] loops the pattern on a background thread until [stop] is called.
 * [playPreview] plays the pattern once (about 2 seconds) — used by the
 * "سماع" button in the add/edit form.
 */
object SoundHelper {

    data class SoundOption(val key: String, val labelAr: String)

    val OPTIONS = listOf(
        SoundOption("classic", "جرس كلاسيك"),
        SoundOption("digital", "صفارة رقمية"),
        SoundOption("calm", "رنين هادي"),
        SoundOption("strong", "إنذار قوي")
    )

    fun labelFor(key: String): String =
        OPTIONS.firstOrNull { it.key == key }?.labelAr ?: "جرس كلاسيك"

    fun keyForLabel(label: String): String =
        OPTIONS.firstOrNull { it.labelAr == label }?.key ?: "classic"

    /** The ringtone Mohamed picked in the UI; used for every reminder. */
    fun selectedKey(context: Context): String =
        context.getSharedPreferences("day_planner_prefs", Context.MODE_PRIVATE)
            .getString("ringtone", "classic") ?: "classic"

    fun saveSelectedKey(context: Context, key: String) {
        context.getSharedPreferences("day_planner_prefs", Context.MODE_PRIVATE)
            .edit().putString("ringtone", key).apply()
    }

    private val playing = AtomicBoolean(false)
    private var worker: Thread? = null

    fun isPlaying(): Boolean = playing.get()

    fun play(soundKey: String) {
        stop()
        playing.set(true)
        worker = Thread {
            val gen = try {
                ToneGenerator(AudioManager.STREAM_ALARM, 100)
            } catch (e: Exception) {
                null
            } ?: return@Thread
            try {
                while (playing.get()) {
                    playOneCycle(gen, soundKey)
                }
            } finally {
                try { gen.release() } catch (_: Exception) { }
            }
        }.also { it.isDaemon = true; it.start() }
    }

    /** Play the sound once, for the preview button. Runs on its own thread. */
    fun playPreview(soundKey: String) {
        Thread {
            val gen = try {
                ToneGenerator(AudioManager.STREAM_ALARM, 80)
            } catch (e: Exception) {
                null
            } ?: return@Thread
            try {
                playOneCycle(gen, soundKey)
            } finally {
                try { gen.release() } catch (_: Exception) { }
            }
        }.also { it.isDaemon = true; it.start() }
    }

    fun stop() {
        playing.set(false)
        worker?.interrupt()
        worker = null
    }

    private fun tone(gen: ToneGenerator, tone: Int, ms: Int) {
        try {
            gen.startTone(tone, ms)
            Thread.sleep(ms.toLong() + 60)
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
        } catch (_: Exception) {
        }
    }

    private fun pause(ms: Int) {
        try { Thread.sleep(ms.toLong()) } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
        }
    }

    private fun playOneCycle(gen: ToneGenerator, soundKey: String) {
        when (soundKey) {
            "digital" -> {
                repeat(4) { tone(gen, ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 150) }
                pause(250)
            }
            "calm" -> {
                tone(gen, ToneGenerator.TONE_CDMA_DIAL_TONE_LITE, 900)
                pause(600)
            }
            "strong" -> {
                tone(gen, ToneGenerator.TONE_CDMA_HIGH_L, 300)
                tone(gen, ToneGenerator.TONE_CDMA_LOW_L, 300)
                tone(gen, ToneGenerator.TONE_CDMA_HIGH_L, 300)
                pause(200)
            }
            else -> { // classic
                tone(gen, ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 600)
                pause(150)
                tone(gen, ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 600)
                pause(700)
            }
        }
    }
}
