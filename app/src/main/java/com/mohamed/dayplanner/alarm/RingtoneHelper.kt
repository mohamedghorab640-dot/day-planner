package com.mohamed.dayplanner.alarm

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Handler
import android.os.Looper

/**
 * Plays a ringtone chosen from the device itself (RingtoneManager picker)
 * through a [MediaPlayer] on the alarm stream (USAGE_ALARM), so it rings
 * at alarm volume even when media volume is low.
 *
 * The stored value is the picked URI as a string:
 * - ""       -> nothing chosen yet: caller falls back to the old
 *               code-generated tones in [SoundHelper].
 * - "silent" -> Mohamed picked صامت in the system picker: no tone.
 * - a URI    -> that device ringtone, looped while the alarm rings.
 *
 * If the URI is no longer playable (file deleted, permission lost), the
 * default alarm tone is tried, and if that also fails the caller falls
 * back to [SoundHelper] — the alarm must never stay silent by accident.
 */
object RingtoneHelper {

    const val SILENT = "silent"

    private val handler = Handler(Looper.getMainLooper())
    private var player: MediaPlayer? = null
    private var previewPlayer: MediaPlayer? = null
    private val stopPreviewRunnable = Runnable { stopPreview() }

    /** URI of the device's default alarm tone, or null when none exists. */
    fun defaultAlarmUri(context: Context): Uri? =
        RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)

    /** Display name for a picked URI (for the form field). */
    fun titleFor(context: Context, uriString: String): String = when {
        uriString == SILENT -> "صامت"
        uriString.isBlank() -> "النغمة الافتراضية"
        else -> try {
            RingtoneManager.getRingtone(context, Uri.parse(uriString))
                ?.getTitle(context) ?: "نغمة من الجهاز"
        } catch (_: Exception) {
            "نغمة من الجهاز"
        }
    }

    private fun newPlayer(context: Context, uri: Uri, looping: Boolean): MediaPlayer? {
        return try {
            MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                setDataSource(context.applicationContext, uri)
                isLooping = looping
                prepare()
            }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Loop the chosen device ringtone until [stop].
     * Returns true when a tone is actually playing (or صامت was chosen on
     * purpose); false when the caller should fall back to [SoundHelper].
     */
    fun playLoop(context: Context, uriString: String): Boolean {
        stop()
        if (uriString == SILENT) return true
        if (uriString.isBlank()) return false
        val picked = try {
            Uri.parse(uriString)
        } catch (_: Exception) {
            null
        }
        var mp = picked?.let { newPlayer(context, it, looping = true) }
        if (mp == null) {
            // Picked tone unavailable: try the device default alarm tone.
            mp = defaultAlarmUri(context)?.let {
                newPlayer(context, it, looping = true)
            }
        }
        if (mp == null) return false
        return try {
            mp.start()
            player = mp
            true
        } catch (_: Exception) {
            try { mp.release() } catch (_: Exception) { }
            false
        }
    }

    /**
     * Preview the chosen tone once (stops itself after a few seconds).
     * Blank means the default alarm tone. Returns false when nothing
     * could be played, so the caller can preview a built-in tone instead.
     */
    fun playPreview(context: Context, uriString: String): Boolean {
        stopPreview()
        if (uriString == SILENT) return true
        val uri = if (uriString.isBlank()) {
            defaultAlarmUri(context)
        } else {
            try {
                Uri.parse(uriString)
            } catch (_: Exception) {
                null
            } ?: defaultAlarmUri(context)
        } ?: return false
        val mp = newPlayer(context, uri, looping = false)
            ?: defaultAlarmUri(context)?.let { newPlayer(context, it, looping = false) }
            ?: return false
        return try {
            mp.setOnCompletionListener { stopPreview() }
            mp.start()
            previewPlayer = mp
            handler.removeCallbacks(stopPreviewRunnable)
            handler.postDelayed(stopPreviewRunnable, 4_000L)
            true
        } catch (_: Exception) {
            try { mp.release() } catch (_: Exception) { }
            false
        }
    }

    fun stopPreview() {
        handler.removeCallbacks(stopPreviewRunnable)
        previewPlayer?.let { mp ->
            try { mp.stop() } catch (_: Exception) { }
            try { mp.release() } catch (_: Exception) { }
        }
        previewPlayer = null
    }

    fun stop() {
        player?.let { mp ->
            try { mp.stop() } catch (_: Exception) { }
            try { mp.release() } catch (_: Exception) { }
        }
        player = null
    }
}
