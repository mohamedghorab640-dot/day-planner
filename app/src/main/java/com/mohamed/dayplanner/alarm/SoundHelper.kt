package com.mohamed.dayplanner.alarm

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * The 8 alarm ringtones from the web trial version — same names, same order:
 * جرس، رنة تليفون، لحن جميل، نغمة هادية، تغريد عصافير، منبّه، منبّه قوي، صفّارة.
 *
 * No audio files are used — every ringtone is synthesised in code as PCM
 * samples (sine waves with envelopes, bell harmonics, chirp sweeps) and
 * played through an [AudioTrack] on the alarm stream, so there is no
 * copyrighted audio and no raw resources to bundle.
 *
 * The ringtone Mohamed picks in the UI is persisted in SharedPreferences
 * ([saveSelectedKey] / [selectedKey]) and AlarmService rings with exactly
 * that one. Default: جرس ("bell").
 *
 * [play] loops the ringtone on a background thread until [stop] is called.
 * [playPreview] plays it once (about 2–3 seconds) — used when he taps a
 * ringtone in the picker to hear and choose it. Starting a new preview (or
 * the real alarm) cuts off the previous preview.
 */
object SoundHelper {

    data class SoundOption(val key: String, val labelAr: String)

    val OPTIONS = listOf(
        SoundOption("bell", "جرس"),
        SoundOption("phone", "رنة تليفون"),
        SoundOption("melody", "لحن جميل"),
        SoundOption("calm", "نغمة هادية"),
        SoundOption("birds", "تغريد عصافير"),
        SoundOption("alarm", "منبّه"),
        SoundOption("strong_alarm", "منبّه قوي"),
        SoundOption("whistle", "صفّارة")
    )

    const val DEFAULT_KEY = "bell"

    fun labelFor(key: String): String =
        OPTIONS.firstOrNull { it.key == key }?.labelAr ?: "جرس"

    fun keyForLabel(label: String): String =
        OPTIONS.firstOrNull { it.labelAr == label }?.key ?: DEFAULT_KEY

    /** The ringtone Mohamed picked in the UI; used for every reminder. */
    fun selectedKey(context: Context): String {
        val stored = context
            .getSharedPreferences("day_planner_prefs", Context.MODE_PRIVATE)
            .getString("ringtone", DEFAULT_KEY) ?: DEFAULT_KEY
        // Migrate the 4 keys of version 1.0 to the 8 web-version ringtones.
        val migrated = when (stored) {
            "classic" -> "bell"
            "digital" -> "alarm"
            "strong" -> "strong_alarm"
            else -> stored
        }
        return if (OPTIONS.any { it.key == migrated }) migrated else DEFAULT_KEY
    }

    fun saveSelectedKey(context: Context, key: String) {
        context.getSharedPreferences("day_planner_prefs", Context.MODE_PRIVATE)
            .edit().putString("ringtone", key).apply()
    }

    // ------------------------------------------------------------------
    // Playback
    // ------------------------------------------------------------------

    private const val SAMPLE_RATE = 44_100

    private val playing = AtomicBoolean(false)
    private var worker: Thread? = null

    /** Bumped whenever a preview starts/stops, so old previews cut off. */
    private val previewToken = AtomicInteger(0)
    private var previewWorker: Thread? = null

    fun isPlaying(): Boolean = playing.get()

    /** Loop [soundKey] until [stop] — the real alarm ringing. */
    fun play(soundKey: String) {
        stopPreview()
        stop()
        playing.set(true)
        worker = Thread {
            val track = newTrack() ?: return@Thread
            try {
                track.play()
                val cycle = renderCycle(soundKey)
                while (playing.get()) {
                    if (!writeAll(track, cycle) { playing.get() }) break
                }
            } catch (_: Exception) {
                // Never crash the alarm service over audio.
            } finally {
                releaseQuietly(track)
            }
        }.also { it.isDaemon = true; it.start() }
    }

    /** Play [soundKey] once, for the ringtone picker. Own thread. */
    fun playPreview(soundKey: String) {
        val myToken = previewToken.incrementAndGet()
        previewWorker = Thread {
            val track = newTrack() ?: return@Thread
            try {
                track.play()
                writeAll(track, renderCycle(soundKey)) {
                    previewToken.get() == myToken && !playing.get()
                }
            } catch (_: Exception) {
            } finally {
                releaseQuietly(track)
            }
        }.also { it.isDaemon = true; it.start() }
    }

    fun stopPreview() {
        previewToken.incrementAndGet()
        previewWorker = null
    }

    fun stop() {
        playing.set(false)
        worker?.interrupt()
        worker = null
    }

    private fun newTrack(): AudioTrack? = try {
        val minBuffer = AudioTrack.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(maxOf(minBuffer, SAMPLE_RATE)) // ~0.5s of PCM16
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
    } catch (_: Exception) {
        null
    }

    /**
     * Write [samples] in small chunks, checking [keepGoing] between chunks
     * so stopping is quick. Returns false when told to stop.
     */
    private fun writeAll(
        track: AudioTrack,
        samples: ShortArray,
        keepGoing: () -> Boolean
    ): Boolean {
        var offset = 0
        val chunk = 4_096
        while (offset < samples.size) {
            if (!keepGoing()) return false
            val count = minOf(chunk, samples.size - offset)
            val written = try {
                track.write(samples, offset, count)
            } catch (_: Exception) {
                -1
            }
            if (written <= 0) return false
            offset += written
        }
        // Let the tail of the buffer actually play out before looping/stopping.
        try {
            Thread.sleep(120)
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
            return false
        }
        return keepGoing()
    }

    private fun releaseQuietly(track: AudioTrack) {
        try { track.pause() } catch (_: Exception) { }
        try { track.flush() } catch (_: Exception) { }
        try { track.release() } catch (_: Exception) { }
    }

    // ------------------------------------------------------------------
    // Synthesis — one cycle of each ringtone as PCM16 samples
    // ------------------------------------------------------------------

    /**
     * One note. [freq] Hz, sweeping to [endFreq] when different (chirps,
     * whistle). [bell] adds a decaying harmonic for a bell-like ring.
     * [harsh] adds odd harmonics for a buzzer-like alarm beep.
     */
    private data class Note(
        val freq: Double,
        val ms: Int,
        val endFreq: Double = freq,
        val bell: Boolean = false,
        val harsh: Boolean = false,
        val gapAfterMs: Int = 0
    )

    private fun notesFor(soundKey: String): Pair<List<Note>, Double> =
        when (soundKey) {
            // رنة تليفون — classic two-tone telephone trill, then a pause.
            "phone" -> {
                val trill = mutableListOf<Note>()
                repeat(10) {
                    trill.add(Note(950.0, 55))
                    trill.add(Note(1400.0, 55))
                }
                trill.add(Note(0.0, 900))
                trill to 0.65
            }
            // لحن جميل — a pleasant little arpeggio melody.
            "melody" -> listOf(
                Note(523.25, 260, gapAfterMs = 30),   // C5
                Note(659.25, 260, gapAfterMs = 30),   // E5
                Note(783.99, 260, gapAfterMs = 30),   // G5
                Note(1046.50, 420, gapAfterMs = 60),  // C6
                Note(783.99, 260, gapAfterMs = 30),   // G5
                Note(880.00, 260, gapAfterMs = 30),   // A5
                Note(783.99, 520, gapAfterMs = 500)   // G5
            ) to 0.6
            // نغمة هادية — slow, soft, low notes.
            "calm" -> listOf(
                Note(523.25, 800, gapAfterMs = 250),  // C5
                Note(659.25, 800, gapAfterMs = 250),  // E5
                Note(587.33, 1000, gapAfterMs = 700)  // D5
            ) to 0.35
            // تغريد عصافير — quick upward chirps like birdsong.
            "birds" -> listOf(
                Note(2800.0, 140, endFreq = 4200.0, gapAfterMs = 90),
                Note(3200.0, 120, endFreq = 4600.0, gapAfterMs = 90),
                Note(2600.0, 160, endFreq = 3900.0, gapAfterMs = 160),
                Note(3400.0, 110, endFreq = 4800.0, gapAfterMs = 80),
                Note(3000.0, 130, endFreq = 4300.0, gapAfterMs = 600)
            ) to 0.5
            // منبّه — three plain alarm beeps.
            "alarm" -> listOf(
                Note(880.0, 220, harsh = true, gapAfterMs = 160),
                Note(880.0, 220, harsh = true, gapAfterMs = 160),
                Note(880.0, 220, harsh = true, gapAfterMs = 700)
            ) to 0.75
            // منبّه قوي — fast, loud high/low siren beeps.
            "strong_alarm" -> {
                val beeps = mutableListOf<Note>()
                repeat(4) {
                    beeps.add(Note(1250.0, 160, harsh = true, gapAfterMs = 40))
                    beeps.add(Note(800.0, 160, harsh = true, gapAfterMs = 40))
                }
                beeps.add(Note(0.0, 450))
                beeps to 0.95
            }
            // صفّارة — a whistle sweeping up and back down.
            "whistle" -> listOf(
                Note(1500.0, 650, endFreq = 2600.0, gapAfterMs = 60),
                Note(2600.0, 650, endFreq = 1500.0, gapAfterMs = 600)
            ) to 0.6
            // جرس (default) — two bell rings with a decaying harmonic.
            else -> listOf(
                Note(1567.98, 750, bell = true, gapAfterMs = 180),  // G6
                Note(1567.98, 750, bell = true, gapAfterMs = 650)
            ) to 0.7
        }

    private fun renderCycle(soundKey: String): ShortArray {
        val (notes, volume) = notesFor(soundKey)
        val totalMs = notes.sumOf { it.ms + it.gapAfterMs }
        val out = ShortArray(SAMPLE_RATE * totalMs / 1000)
        var pos = 0
        for (note in notes) {
            val count = SAMPLE_RATE * note.ms / 1000
            if (note.freq > 0.0) {
                var phase = 0.0
                for (i in 0 until count) {
                    if (pos + i >= out.size) break
                    val t = i.toDouble() / count
                    val freq = note.freq + (note.endFreq - note.freq) * t
                    phase += 2.0 * PI * freq / SAMPLE_RATE
                    // Short fade in/out avoids clicks; bells decay fully.
                    val envelope = if (note.bell) {
                        exp(-3.2 * t)
                    } else {
                        minOf(1.0, minOf(i, count - i) / (SAMPLE_RATE * 0.012))
                    }
                    var sample = sin(phase)
                    if (note.bell) {
                        sample = 0.75 * sample + 0.45 * sin(phase * 2.76) * exp(-5.0 * t)
                    }
                    if (note.harsh) {
                        sample += 0.35 * sin(phase * 3.0) + 0.15 * sin(phase * 5.0)
                        sample /= 1.5
                    }
                    val value = (sample * envelope * volume * Short.MAX_VALUE)
                        .toInt()
                        .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                    out[pos + i] = value.toShort()
                }
            }
            pos += count + SAMPLE_RATE * note.gapAfterMs / 1000
        }
        return out
    }
}
