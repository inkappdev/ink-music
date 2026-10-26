package app.ink.music

import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

/**
 * Internet radio, from radio-browser.info (a free, open, community-kept list of stations): the
 * stations people play most for a genre. A station is a song that never ends: "s<uuid>", its
 * stream as its address, its name as its title, ink's own sleeve as its cover (station logos are
 * small and every shape; a word works). In every build, so a phone with nothing on it still plays.
 */
object Stations {
    /** The genres offered, as said, and the tag asked for. */
    val genres = listOf(
        "lofi" to "lofi", "jazz" to "jazz", "indie" to "indie", "classical" to "classical", "ambient" to "ambient",
        "electronic" to "electronic", "hip hop" to "hip hop", "soul" to "soul", "rock" to "rock", "folk" to "folk",
        "house" to "house", "reggae" to "reggae",
    )

    private val known = ConcurrentHashMap<String, Song>()
    private val byTag = ConcurrentHashMap<String, List<Song>>()

    fun known(id: String): Song? = known[id]

    /** The stations most played for `tag` (direct streams, 96 kbps or better; HLS left out, the player has no HLS). */
    suspend fun top(tag: String, n: Int = 20): List<Song> = byTag[tag] ?: withContext(Dispatchers.IO) {
        val url = "https://all.api.radio-browser.info/json/stations/search?tag=" + URLEncoder.encode(tag, "UTF-8") +
            "&order=clickcount&reverse=true&hidebroken=true&hls=false&limit=60"
        val list = runCatching {
            val c = URL(url).openConnection() as HttpURLConnection
            c.connectTimeout = 10_000; c.readTimeout = 15_000
            c.setRequestProperty("User-Agent", "ink music/" + BuildConfig.VERSION_NAME)   // as the list asks
            try { JSONArray(c.inputStream.bufferedReader().use { it.readText() }) } finally { c.disconnect() }
        }.getOrNull() ?: return@withContext emptyList()
        val seen = HashSet<String>()
        (0 until list.length()).mapNotNull { list.optJSONObject(it) }
            .filter { it.optInt("bitrate") >= 96 && it.optString("url_resolved").startsWith("http") }
            .filter { seen.add(it.optString("name").trim().lowercase()) }   // one of each (stations are often listed twice)
            .take(n)
            .map { o ->
                val id = "s" + o.optString("stationuuid")
                Song(
                    id = id, uri = Uri.parse(o.optString("url_resolved")), title = o.optString("name").trim(),
                    artist = tag + " radio", album = "", albumId = id, albumArtist = o.optString("name").trim(),
                    duration = 0, disc = 1, track = 0, year = 0, format = "radio",
                    mime = when (o.optString("codec").uppercase()) { "AAC", "AAC+" -> "audio/aac"; "OGG" -> "audio/ogg"; else -> "audio/mpeg" },
                ).also { known[id] = it }
            }
            .also { if (it.isNotEmpty()) byTag[tag] = it }
    }
}
