package app.ink.music

import org.json.JSONArray
import org.json.JSONObject

/**
 * A playlist brought in from its link, pasted (2026-12-17, Bronson: "simplify how people bring in playlists", no more
 * Exportify): its name and songs read from the service's own public answers, both apps.
 *  - Spotify: its embed page (open.spotify.com/embed/playlist/...), the first 100 songs (all it gives); every one
 *    with the Spotify sign-in, whose playlists the import page lists anyway;
 *  - Apple Music: the playlist's own page (its server data), the songs it shows;
 *  - Deezer: its public API, every song.
 * A playlist only: a song's or a record's link is find's ([PastedLink]). Blocking: off the main thread.
 */
object LinkedPlaylist {
    /** What a link read: the playlist, and Spotify's id where it was Spotify's (so a copy can be kept in step). */
    data class Read(val list: SpotifyLibrary.Listed, val spotify: String? = null)

    private val SPOTIFY = Regex("""spotify\.com/(?:intl-[a-z]+/)?(?:embed/)?playlist/([A-Za-z0-9]+)""")
    private val APPLE = Regex("""music\.apple\.com/[a-z]{2}/playlist/[^/?\s]+/(pl\.[A-Za-z0-9.-]+)""")
    private val DEEZER = Regex("""deezer\.com/(?:[a-z]{2}/)?playlist/(\d+)""")

    /** Whether these words are a playlist's link this reads. */
    fun isLink(q: String): Boolean = q.trim().let { u -> SPOTIFY.containsMatchIn(u) || APPLE.containsMatchIn(u) || DEEZER.containsMatchIn(u) || "deezer.page.link" in u }

    fun read(q: String, agent: String = PastedLink.BROWSER): Read? = runCatching {
        val url = q.trim()
        SPOTIFY.find(url)?.let { return@runCatching spotify(it.groupValues[1], agent) }
        APPLE.find(url)?.let { return@runCatching apple(url, agent) }
        val whole = if ("deezer.page.link" in url) http(url, headers = mapOf("User-Agent" to agent), follow = 0).header("location") ?: return@runCatching null else url
        DEEZER.find(whole)?.let { return@runCatching deezer(it.groupValues[1]) }
        null
    }.getOrNull()

    private fun nextData(html: String): JSONObject? =
        Regex("""<script id="__NEXT_DATA__" type="application/json">(.*?)</script>""", RegexOption.DOT_MATCHES_ALL).find(html)?.groupValues?.get(1)?.let(::JSONObject)

    private fun spotify(id: String, agent: String): Read? {
        val e = nextData(http("https://open.spotify.com/embed/playlist/$id", headers = mapOf("User-Agent" to agent)).text)
            ?.optJSONObject("props")?.optJSONObject("pageProps")?.optJSONObject("state")?.optJSONObject("data")?.optJSONObject("entity") ?: return null
        val tracks = e.optJSONArray("trackList") ?: JSONArray()
        val songs = (0 until tracks.length()).mapNotNull { i ->
            val t = tracks.optJSONObject(i) ?: return@mapNotNull null
            // "Justin Bieber, Nicki Minaj": the first is who it's by
            val artist = t.optString("subtitle").replace(' ', ' ').substringBefore(",").trim()
            SpotifyLibrary.Said(t.optString("title"), artist, "", t.optLong("duration")).takeIf { it.title.isNotBlank() && artist.isNotEmpty() }
        }
        val name = e.optString("name").ifEmpty { e.optString("title") }.ifEmpty { "spotify playlist" }
        return Read(SpotifyLibrary.Listed(name, songs), id).takeIf { songs.isNotEmpty() }
    }

    private fun apple(url: String, agent: String): Read? {
        val html = http(url, headers = mapOf("User-Agent" to agent)).text
        val raw = Regex("""<script type="application/json" id="serialized-server-data">(.*?)</script>""", RegexOption.DOT_MATCHES_ALL).find(html)?.groupValues?.get(1) ?: return null
        val sections = JSONObject(raw).optJSONArray("data")?.optJSONObject(0)?.optJSONObject("data")?.optJSONArray("sections") ?: return null
        var name = ""
        val songs = ArrayList<SpotifyLibrary.Said>()
        for (i in 0 until sections.length()) {
            val s = sections.optJSONObject(i) ?: continue
            val items = s.optJSONArray("items") ?: continue
            when (s.optString("itemKind")) {
                "containerDetailHeaderLockup" -> name = items.optJSONObject(0)?.optString("title").orEmpty()
                "trackLockup" -> for (j in 0 until items.length()) {
                    val t = items.optJSONObject(j) ?: continue
                    val artist = t.optJSONArray("subtitleLinks")?.optJSONObject(0)?.optString("title").orEmpty()
                    val album = t.optJSONArray("tertiaryLinks")?.optJSONObject(0)?.optString("title").orEmpty()
                    if (t.optString("title").isNotBlank() && artist.isNotBlank()) songs += SpotifyLibrary.Said(t.optString("title"), artist, album, t.optLong("duration"))
                }
            }
        }
        return Read(SpotifyLibrary.Listed(name.ifEmpty { "apple music playlist" }, songs)).takeIf { songs.isNotEmpty() }
    }

    private fun deezer(id: String): Read? {
        val o = JSONObject(http("https://api.deezer.com/playlist/$id").text)
        val name = o.optString("title").ifEmpty { return null }
        val songs = ArrayList<SpotifyLibrary.Said>()
        var next: String? = "https://api.deezer.com/playlist/$id/tracks?limit=100"
        while (next != null && songs.size < 2000) {
            val page = JSONObject(http(next).text)
            val data = page.optJSONArray("data") ?: break
            for (i in 0 until data.length()) {
                val t = data.optJSONObject(i) ?: continue
                val artist = t.optJSONObject("artist")?.optString("name").orEmpty()
                if (t.optString("title").isNotBlank() && artist.isNotBlank())
                    songs += SpotifyLibrary.Said(t.optString("title"), artist, t.optJSONObject("album")?.optString("title").orEmpty(), t.optLong("duration") * 1000)
            }
            next = page.optString("next").takeIf { it.startsWith("https://") }
        }
        return Read(SpotifyLibrary.Listed(name, songs)).takeIf { songs.isNotEmpty() }
    }
}
