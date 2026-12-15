package app.ink.music

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Spotify's home for you, on listen (after Meld, 2026-12-01): its own sections as its web player has them ("made for
 * you", daily mixes, discover weekly, release radar, "jump back in", more like an artist), and what's new from those you
 * follow; each a playlist, a record or an artist. Its songs played from YouTube Music, matched as an import's are.
 *
 * Kept on disk and shown at once (listen never waits on Spotify), asked again after six hours, and not for a while
 * after Spotify says too many (a 429). Your top songs and artists (Meld asks Spotify's public API) aren't asked: that
 * API turns the web player's passes away with a 429, as the canvas found (SpotifyCanvas).
 */
object SpotifyHome {
    enum class Kind { PLAYLIST, ALBUM, ARTIST }

    /** One thing on it: what it is, its uri, its name, a word under it (whose, or how many), its picture. */
    data class Item(val kind: Kind, val uri: String, val name: String, val said: String, val art: String?) {
        val id get() = uri.substringAfterLast(':')
        fun json(): JSONObject = JSONObject().put("kind", kind.name).put("uri", uri).put("name", name).put("said", said).put("art", art ?: "")

        companion object {
            fun of(o: JSONObject): Item? = runCatching {
                Item(Kind.valueOf(o.getString("kind")), o.getString("uri"), o.getString("name"), o.optString("said"), o.optString("art").ifEmpty { null })
            }.getOrNull()
        }
    }

    data class Section(val title: String, val items: List<Item>)

    private val _sections = MutableStateFlow<List<Section>>(emptyList())
    /** What's shown: the last read, from disk at the start. */
    val sections: StateFlow<List<Section>> = _sections

    private const val FRESH_MS = 6 * 3_600_000L
    private const val AWAY_MS = 30 * 60_000L

    @Volatile private var file: File? = null
    @Volatile private var readAt = 0L
    /** Not asked before this (Spotify said too many). */
    @Volatile private var awayTill = 0L

    /** Where it's kept (each app's cache folder); the last read, shown at once. */
    @Synchronized fun keepIn(f: File) {
        if (file != null) return
        file = f
        runCatching {
            val o = JSONObject(f.readText())
            readAt = o.optLong("at")
            _sections.value = fromJson(o.optJSONArray("sections") ?: JSONArray())
        }
    }

    /** What's kept in a file, read afresh (the car's, in the player's process: the screens write it). Empty: none. */
    fun kept(f: File): List<Section> = runCatching { fromJson(JSONObject(f.readText()).optJSONArray("sections") ?: JSONArray()) }.getOrDefault(emptyList())

    /** Nothing kept: signed out of Spotify, so its home isn't shown (or kept) for someone else. */
    @Synchronized fun forget() {
        _sections.value = emptyList(); readAt = 0L
        file?.delete()
    }

    /**
     * Read again if it's six hours old (or `now`), and not while Spotify's asked us to wait (blocking). True: it was
     * read. What's shown stays as it was when it couldn't be.
     */
    @Synchronized fun refresh(pass: SpotifyCanvas.Pass, now: Boolean = false): Boolean {
        val t = System.currentTimeMillis()
        if (t < awayTill) return false
        if (!now && t - readAt < FRESH_MS && _sections.value.isNotEmpty()) return false
        val home = runCatching { sectionsOf(SpotifyQueries.ask("home", homeVars(), pass)) }
        // what's new from those you follow: its own query, its records as a section of their own (asked even if home isn't)
        val new = runCatching { releasesOf(SpotifyQueries.ask("queryWhatsNewFeed", newVars(), pass)) }
        listOfNotNull(home.exceptionOrNull(), new.exceptionOrNull()).firstOrNull { "http 429" in it.message.orEmpty() }?.let { awayTill = t + AWAY_MS }
        val all = home.getOrNull().orEmpty() + listOfNotNull(new.getOrNull())
        if (all.isEmpty()) return false
        _sections.value = all
        readAt = t
        file?.let { f -> runCatching { f.parentFile?.mkdirs(); f.writeText(JSONObject().put("at", t).put("sections", toJson(all)).toString()) } }
        return true
    }

    /**
     * Shelves to show: sections with one thing each ("more like mildred", "made for you", "for fans of...": Spotify
     * sends nineteen of them) gathered into one shelf, each saying which it was ("more like mildred"); the rest as they are.
     */
    fun shelves(all: List<Section>): List<Section> {
        val (one, many) = all.partition { it.items.size == 1 }
        val seen = HashSet<String>()
        val picks = one.mapNotNull { s -> s.items[0].takeIf { seen.add(it.uri) }?.copy(said = s.title.lowercase()) }
        if (picks.size < 2) return all
        val at = many.indexOfFirst { it.title.startsWith("new from") }.let { if (it < 0) many.size else it }
        return many.take(at) + Section("picked for you", picks) + many.drop(at)
    }

    /** A playlist's or record's songs, as Spotify says them, in order (blocking; throws as [SpotifyCanvas.ask] does). An artist has none. */
    fun songs(item: Item, pass: SpotifyCanvas.Pass): List<SpotifyLibrary.Said> = when (item.kind) {
        Kind.PLAYLIST -> SpotifyLibrary.songs(item.id, pass)
        Kind.ALBUM -> albumSongs(SpotifyQueries.ask("getAlbum",
            JSONObject().put("uri", item.uri).put("locale", "").put("offset", 0).put("limit", 50), pass), item.name, item.art)
        Kind.ARTIST -> emptyList()
    }

    private fun homeVars() = JSONObject().put("homeEndUserIntegration", "INTEGRATION_WEB_PLAYER")
        .put("timeZone", java.util.TimeZone.getDefault().id).put("sp_t", "").put("facet", "").put("sectionItemsLimit", 12)
        .put("includeEpisodeContentRatingsV2", false)

    private fun newVars() = JSONObject().put("offset", 0).put("limit", 20).put("onlyUnPlayedItems", false)
        .put("includedContentTypes", JSONArray().put("ALBUM"))

    // ---- Spotify's answers read (the shapes its web player had, 2026-11; Meld's reading of them) ----

    /** Home's sections: those with something ink music can show (playlists, records, artists; not podcasts). */
    fun sectionsOf(root: JSONObject): List<Section> {
        val items = root.optJSONObject("data")?.optJSONObject("home")?.optJSONObject("sectionContainer")
            ?.optJSONObject("sections")?.optJSONArray("items") ?: return emptyList()
        return (0 until items.length()).mapNotNull { i ->
            val s = items.optJSONObject(i) ?: return@mapNotNull null
            val t = s.optJSONObject("data")?.optJSONObject("title")
            val title = listOf("transformedLabel", "translatedBaseText", "text").firstNotNullOfOrNull { k -> t?.optString(k)?.takeIf { it.isNotBlank() } }
                ?: return@mapNotNull null
            val list = s.optJSONObject("sectionItems")?.optJSONArray("items") ?: return@mapNotNull null
            val got = (0 until list.length()).mapNotNull { j -> list.optJSONObject(j)?.optJSONObject("content")?.let(::itemOf) }.distinctBy { it.uri }
            got.takeIf { it.isNotEmpty() }?.let { Section(title, it) }
        }
    }

    /** What's new from those you follow: its records, newest first, as one section. */
    fun releasesOf(root: JSONObject): Section? {
        val items = root.optJSONObject("data")?.optJSONObject("whatsNewFeedItems")?.optJSONArray("items") ?: return null
        val got = (0 until items.length()).mapNotNull { i -> items.optJSONObject(i)?.optJSONObject("content")?.let(::itemOf) }
            .filter { it.kind == Kind.ALBUM }.distinctBy { it.uri }
        return got.takeIf { it.isNotEmpty() }?.let { Section("new from who you follow", it) }
    }

    /** A record's songs (getAlbum's answer), its name the album's. */
    fun albumSongs(root: JSONObject, album: String, art: String? = null): List<SpotifyLibrary.Said> {
        val tracks = root.optJSONObject("data")?.optJSONObject("albumUnion")?.optJSONObject("tracksV2")?.optJSONArray("items") ?: return emptyList()
        return (0 until tracks.length()).mapNotNull { i ->
            val t = tracks.optJSONObject(i)?.optJSONObject("track") ?: return@mapNotNull null
            val title = t.optString("name").ifBlank { return@mapNotNull null }
            SpotifyLibrary.Said(title, artistsOf(t.optJSONObject("artists")).ifEmpty { return@mapNotNull null }, album,
                t.optJSONObject("duration")?.optLong("totalMilliseconds") ?: 0L, art)
        }
    }

    /** One of a section's things ({__typename: "…ResponseWrapper", data}); null for what isn't shown (an episode, a show). */
    internal fun itemOf(content: JSONObject): Item? {
        val d = content.optJSONObject("data") ?: return null
        val uri = d.optString("uri").ifEmpty { return null }
        val name = d.optString("name").ifBlank { d.optJSONObject("profile")?.optString("name").orEmpty() }.ifBlank { return null }
        return when (content.optString("__typename")) {
            "PlaylistResponseWrapper" -> {
                val image = d.optJSONObject("images")?.optJSONArray("items")?.optJSONObject(0)
                val by = d.optJSONObject("ownerV2")?.optJSONObject("data")?.optString("name").orEmpty()
                // Spotify's DJ is a voice and a live pick, not a list: it has no songs to read (2026-12-04, Bronson: it showed 0 songs, hide it)
                if (uri.endsWith("37i9dQZF1EYkqdzj48dyYq") || (name == "DJ" && by.equals("spotify", true))) return null
                Item(Kind.PLAYLIST, uri, name, by.lowercase().let { if (it == "spotify" || it.isEmpty()) "playlist" else "by $it" }, best(image?.optJSONArray("sources")))
            }
            "AlbumResponseWrapper" -> Item(Kind.ALBUM, uri, name, artistsOf(d.optJSONObject("artists")).lowercase(), best(d.optJSONObject("coverArt")?.optJSONArray("sources")))
            "ArtistResponseWrapper" -> Item(Kind.ARTIST, uri, name, "artist", best(d.optJSONObject("visuals")?.optJSONObject("avatarImage")?.optJSONArray("sources")))
            else -> null
        }
    }

    private fun artistsOf(o: JSONObject?): String {
        val a = o?.optJSONArray("items") ?: return ""
        return (0 until a.length()).mapNotNull { a.optJSONObject(it)?.optJSONObject("profile")?.optString("name")?.takeIf { n -> n.isNotBlank() } }.joinToString(", ")
    }

    /** The largest of a picture's sizes (one with no width said counts as small). */
    private fun best(sources: JSONArray?): String? = (0 until (sources?.length() ?: 0)).mapNotNull { sources?.optJSONObject(it) }
        .maxByOrNull { it.optInt("width") }?.optString("url")?.takeIf { it.startsWith("https://") }

    private fun toJson(all: List<Section>) = JSONArray(all.map { s -> JSONObject().put("title", s.title).put("items", JSONArray(s.items.map(Item::json))) })

    private fun fromJson(a: JSONArray) = (0 until a.length()).mapNotNull { i ->
        val o = a.optJSONObject(i) ?: return@mapNotNull null
        val items = o.optJSONArray("items") ?: return@mapNotNull null
        Section(o.optString("title"), (0 until items.length()).mapNotNull { j -> items.optJSONObject(j)?.let(Item::of) }
            // a copy kept before the DJ was hidden still has it
            .filterNot { it.uri.endsWith("37i9dQZF1EYkqdzj48dyYq") || (it.name == "DJ" && it.said == "playlist") }).takeIf { it.items.isNotEmpty() }
    }
}
