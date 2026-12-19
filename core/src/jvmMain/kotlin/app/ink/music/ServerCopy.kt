package app.ink.music

import java.net.HttpURLConnection
import java.net.URL

/**
 * Your server's copy of a song played from YouTube Music (2026-12-19, Bronson: "plays the flac if you have it"): the
 * same song by [LoveKeeping.key], its length within 5 s where both are known, played from your server in its place.
 * Only when the server answers: away from it, the song plays from YouTube as before.
 */
object ServerCopy {
    /** The server's song that is this one, from [servers] (each its title, artist and length in ms). */
    fun <T> of(title: String, artist: String, durationMs: Long, servers: List<T>, describe: (T) -> Triple<String, String, Long>): T? {
        if (title.isBlank() || artist.isBlank()) return null
        val key = LoveKeeping.key(title, artist)
        return servers.firstOrNull {
            val (t, a, d) = describe(it)
            LoveKeeping.key(t, a) == key && (durationMs <= 0 || d <= 0 || kotlin.math.abs(d - durationMs) <= 5000)
        }
    }

    private var checked = 0L
    private var answered = false
    private var base = ""

    /** Whether the server answers its ping (asked at most once a minute, 1.5 s at the most: a song waits on it). */
    @Synchronized fun reachable(ping: String): Boolean {
        val now = System.currentTimeMillis()
        val at = ping.substringBefore("/rest/")
        if (at == base && now - checked < 60_000) return answered
        base = at
        checked = now
        answered = runCatching {
            val c = URL(ping).openConnection() as HttpURLConnection
            try {
                c.connectTimeout = 1500
                c.readTimeout = 1500
                c.responseCode == 200 && c.inputStream.bufferedReader().use { it.readText() }.contains("\"ok\"")
            } finally { c.disconnect() }
        }.getOrDefault(false)
        return answered
    }
}
