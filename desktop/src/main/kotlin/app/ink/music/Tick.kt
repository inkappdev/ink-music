package app.ink.music

import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.SourceDataLine

/**
 * FREQUENCY's dial heard as the mouse goes along it (2026-11-27, Bronson: "some sort of subtle audio effect or haptic"; a
 * computer has no haptics to speak of): a tick as quiet as a watch's at each column crossed, and at concert A's notch a
 * soft A itself, 440 Hz. Its own line out, beside mpv's, opened once and kept; a tick that can't be played is let go.
 */
object Tick {
    private val silent = System.getProperty("ink.ao") == "null"
    private const val RATE = 44_100
    private val run = java.util.concurrent.Executors.newSingleThreadExecutor { Thread(it, "ink-tick").apply { isDaemon = true } }
    @Volatile private var line: SourceDataLine? = null
    @Volatile private var failed = false
    private val tick = tone(2_400.0, 6, .05)
    private val a = tone(440.0, 220, .06)

    /** A column crossed. */
    fun tick() = play(tick)

    /** The needle in concert A's notch. */
    fun a() = play(a)

    /** A tick sounding: one crossed meanwhile is let go, the mouse has moved on. */
    private val busy = java.util.concurrent.atomic.AtomicBoolean(false)
    /** Silence after each, so the line ends on nothing. */
    private val hush = ByteArray(RATE / 25 * 2)

    private fun play(pcm: ByteArray) {
        if (silent || failed || !busy.compareAndSet(false, true)) return
        run.execute {
            try {
                val l = line ?: runCatching {
                    AudioSystem.getSourceDataLine(AudioFormat(RATE.toFloat(), 16, 1, true, false)).apply { open(format, RATE / 10 * 2) }
                }.getOrElse { failed = true; return@execute }.also { line = it }
                // played out and the line stopped after each (2026-11-28, a tester on Windows: a line left running empty
                // played what was last in its buffer over and over, "like a radiation detector" stuck)
                l.start()
                l.write(pcm, 0, pcm.size); l.write(hush, 0, hush.size)
                l.drain(); l.stop(); l.flush()
            } catch (_: Exception) {
            } finally { busy.set(false) }
        }
    }

    /** A sine of `hz` for `ms`, at `level` (0..1), its start eased in and its end dying away so it never clicks. */
    private fun tone(hz: Double, ms: Int, level: Double): ByteArray {
        val n = RATE * ms / 1000
        val out = ByteArray(n * 2)
        for (i in 0 until n) {
            val t = i.toDouble() / n
            val env = minOf(1.0, i / (RATE * .002)) * Math.pow(1 - t, if (ms < 20) 3.0 else 1.6)
            val v = (kotlin.math.sin(2 * Math.PI * hz * i / RATE) * env * level * 32767).toInt()
            out[i * 2] = (v and 0xff).toByte(); out[i * 2 + 1] = (v shr 8 and 0xff).toByte()
        }
        return out
    }
}
