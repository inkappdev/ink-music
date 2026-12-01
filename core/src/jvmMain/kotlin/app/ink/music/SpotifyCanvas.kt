package app.ink.music

import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * A song's Spotify Canvas (the looping clip Spotify shows behind a song, an .mp4, tall), asked as the web player asks,
 * with its passes (the phone's sign-in takes them from its web player; the computer is handed them by the phone, in
 * sync: 2026-10-30). The song found on Spotify by title and artist (the same artist), then its canvas. Kept,
 * a found one and a none (a week: one may come), so a song is asked about once.
 */
object SpotifyCanvas {
    /** The web player's passes: its bearer and client token, and the browser it said it was. They last an hour. */
    data class Pass(val bearer: String, val client: String?, val agent: String, val at: Long) {
        fun json(): String = JSONObject().put("bearer", bearer).put("client", client ?: "").put("agent", agent).put("at", at).toString()
        val fresh get() = System.currentTimeMillis() - at < 50 * 60_000L

        companion object {
            fun of(text: String): Pass? = runCatching {
                val o = JSONObject(text)
                Pass(o.getString("bearer").ifEmpty { return null }, o.optString("client").ifEmpty { null }, o.getString("agent"), o.getLong("at"))
            }.getOrNull()
        }
    }

    /** Turned away: Spotify ended the passes before their hour. */
    class Refused : Exception("http 401")

    private const val QUERY = "https://api-partner.spotify.com/pathfinder/v2/query"

    private val kept = HashMap<String, Pair<String?, Long>>()
    @Volatile private var file: File? = null

    /** Where what's been found is kept (each app its own cache folder). */
    fun keepIn(f: File) { synchronized(kept) {
        if (file != null) return
        file = f
        SpotifyQueries.keepIn(File(f.parentFile, "spotify-queries.json"))
        runCatching { JSONObject(f.readText()).let { o -> o.keys().forEach { k -> val e = o.getJSONObject(k); kept[k] = e.optString("url").ifEmpty { null } to e.optLong("at") } } }
    } }

    /** What's known of the song already: Pair(true, url or null) if asked lately, else Pair(false, null). */
    fun known(title: String, artist: String): Pair<Boolean, String?> = synchronized(kept) {
        kept[Search.fold("$artist / $title")]?.let { (url, at) -> if (url != null || System.currentTimeMillis() - at < 7 * 86_400_000L) return true to url }
        false to null
    }

    /**
     * The song's canvas, asked with `pass` (and kept): null if it has none. Throws if Spotify couldn't be asked
     * ([Refused] for passes it turned away), so a song isn't marked as having none when it wasn't asked.
     */
    fun find(title: String, artist: String, pass: Pass): String? {
        val url = track(title, artist, pass)?.let { canvasOf(it, pass) }
        synchronized(kept) {
            kept[Search.fold("$artist / $title")] = url to System.currentTimeMillis()
            runCatching {
                val o = JSONObject(); kept.forEach { (k, v) -> o.put(k, JSONObject().put("url", v.first ?: "").put("at", v.second)) }
                file?.writeText(o.toString())
            }
        }
        return url
    }

    /**
     * The song on Spotify (its uri), by the web player's own search (its public API turns the web player's pass away,
     * a 429): the first with the same title and artist.
     */
    private fun track(title: String, artist: String, pass: Pass): String? {
        val root = searchTracks("$title $artist", pass)
        val items = root.optJSONObject("data")?.optJSONObject("searchV2")?.optJSONObject("tracksV2")?.optJSONArray("items") ?: return null
        val a = Search.fold(artist); val t = Search.fold(title.substringBefore(" (").substringBefore(" - "))
        for (i in 0 until items.length()) {
            val d = items.optJSONObject(i)?.optJSONObject("item")?.optJSONObject("data") ?: continue
            val name = Search.fold(d.optString("name").substringBefore(" (").substringBefore(" - "))
            val artists = d.optJSONObject("artists")?.optJSONArray("items") ?: continue
            val same = (0 until artists.length()).any { j ->
                Search.fold(artists.optJSONObject(j)?.optJSONObject("profile")?.optString("name").orEmpty()).let { n -> n == a || a.startsWith("$n ") || n.startsWith("$a ") }
            }
            if (same && (name == t || name.startsWith(t) || t.startsWith(name))) return d.optString("uri").takeIf { it.startsWith("spotify:track:") }
        }
        return null
    }

    /** The web player's song search, its answer as it comes (also how [Tours] finds an artist: by their songs). */
    fun searchTracks(term: String, pass: Pass, limit: Int = 10): JSONObject {
        val vars = JSONObject().put("searchTerm", term).put("offset", 0).put("limit", limit).put("numberOfTopResults", 5)
            .put("includeAudiobooks", false).put("includePreReleases", false)
        return SpotifyQueries.ask("searchTracks", vars, pass)
    }

    /** The song's canvas by the web player's own query ([SpotifyQueries]: its hash read again once stale). */
    private fun canvasOf(uri: String, pass: Pass): String? {
        val canvas = SpotifyQueries.ask("canvas", JSONObject().put("trackUri", uri), pass)
            .optJSONObject("data")?.optJSONObject("trackUnion")?.optJSONObject("canvas") ?: return null
        // a video only (some are still pictures)
        return canvas.optString("url").takeIf { it.startsWith("https://") && Regex("\\.mp4(?:[?#]|$)", RegexOption.IGNORE_CASE).containsMatchIn(it) }
    }

    /** One of the web player's queries, by a hash given ([SpotifyQueries.ask] finds it; the computer's JVM sends Origin only as allowed at its start: Main). */
    fun ask(operation: String, hash: String, vars: JSONObject, pass: Pass): JSONObject {
        val body = JSONObject().put("variables", vars).put("operationName", operation)
            .put("extensions", JSONObject().put("persistedQuery", JSONObject().put("version", 1).put("sha256Hash", hash)))
        val h = mutableMapOf("Authorization" to "Bearer ${pass.bearer}", "Content-Type" to "application/json;charset=UTF-8", "Accept" to "application/json",
            "app-platform" to "WebPlayer", "Origin" to "https://open.spotify.com", "Referer" to "https://open.spotify.com/", "User-Agent" to pass.agent)
        pass.client?.let { h["client-token"] = it }
        val r = http(QUERY, "POST", h, body.toString().encodeToByteArray(), 10_000, 20_000)
        val code = r.code
        val text = r.text
        if (code == 401) throw Refused()
        if (code >= 400) error("$operation: http $code")
        val root = JSONObject(text)
        root.optJSONArray("errors")?.optJSONObject(0)?.optString("message")?.takeIf { it.isNotBlank() }?.let { error("$operation: $it") }
        return root
    }
}
