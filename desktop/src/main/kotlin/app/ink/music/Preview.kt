package app.ink.music

import kotlinx.coroutines.flow.MutableStateFlow
import java.util.concurrent.ConcurrentHashMap

/**
 * Preview (2026-11-12, a tester, after Chosic's preview and foobar2000's foo_preview): a taste of each song and on to the
 * next, to get through more of a library or a playlist in the time one song takes. Each song from somewhere between a
 * fifth and seven tenths of the way in, chosen afresh for each (2026-11-17, the tester: always "about a minute in" was
 * too foreseeable), [secs] of it, then the next: through the transition chosen (Crossfade, its handover at the taste's
 * end, the next coming in at its own), else straight on. Off at the start of each run.
 */
object Preview {
    /** How long each song plays; 0, preview off. */
    val secs = MutableStateFlow(0)
    val CHOICES = listOf(10, 20, 30)
    @Volatile private var song: String? = null
    @Volatile private var from = 0L
    /** The seek to the taste asked for: when, and how many times (a stream not ready yet can let a seek go). */
    @Volatile private var askedAt = 0L
    @Volatile private var asks = 0
    /** Where a song's next taste begins, chosen when it's first asked for (the transition into it and the player's
     *  seek agree on it) and let go once it plays: played again, it's from somewhere new (2026-11-18, the tester:
     *  a song gone back to began at the very same place, as if fixed to it). */
    private val starts = ConcurrentHashMap<String, Long>()

    fun set(n: Int) { secs.value = n; song = null; starts.clear() }

    /** Off, then each length in turn: the bar's word. */
    fun next() = set(listOf(0, *CHOICES.toTypedArray()).let { l -> l[(l.indexOf(secs.value) + 1) % l.size] })

    /** Where `id`'s taste begins (ms), for a song this long. */
    fun startOf(id: String, duration: Long): Long = starts.getOrPut(id) { fresh(duration) }

    private fun fresh(duration: Long): Long {
        val n = secs.value * 1000L
        val at = (duration * (.2 + Math.random() * .5)).toLong()
        return at.coerceAtMost(duration - n - 3_000).coerceAtLeast(0)
    }

    /** The playing song's taste's end, where the transition hands over (null: preview off, or a station). */
    fun endOf(s: Song, duration: Long): Long? {
        val n = secs.value
        if (n <= 0 || s.station || duration <= 0) return null
        return (if (song == s.id) from else startOf(s.id, duration)) + n * 1000L
    }

    /** A seek not preview's own (the listener's, the keys, the lock screen's): where it's put stays, never sought back. */
    fun moved() { asks = 0 }

    /** The player's position as it goes (its own thread): a new song sent to its taste, a song heard long enough left. */
    fun tick(s: Song, ms: Long, duration: Long, paused: Boolean) {
        val n = secs.value
        if (n <= 0 || s.station || duration <= 0) return
        // the queue's last song, left: nothing after it to go to (it had been taken as new and sent on again, every tick)
        if (song == "done:" + s.id && Player.index() == Player.queue.value.lastIndex) return
        if (song != s.id) {
            song = s.id
            from = starts.remove(s.id) ?: fresh(duration)
            // come in by a transition, it's there already
            asks = 0
            if (ms < from - 1_000) { Player.seekTo(from); askedAt = System.currentTimeMillis(); asks = 1 }
            return
        }
        // the seek let go (2026-11-24, the tester: now and then a song played on from its start, preview as if off for
        // it): asked again, a second apart, till it takes, for 15 s (a YouTube stream can take that long to seek; four
        // tries let 2.1.36's slower ones play on from the start, 2026-11-28); a seek of the listener's own stops it ([moved])
        if (asks in 1..15 && ms < from - 1_000 && System.currentTimeMillis() - askedAt > 1_000) {
            Player.seekTo(from); askedAt = System.currentTimeMillis(); asks++
            return
        }
        if (ms >= from - 1_000) asks = 0
        // a transition hands over at the taste's end; a moment more given it before going on without one
        val grace = if (Crossfade.mode.value != Crossfade.OFF) 2_500L else 0L
        if (!paused && ms - from >= n * 1000L + grace) { song = "done:" + s.id; Player.next() }
    }
}
