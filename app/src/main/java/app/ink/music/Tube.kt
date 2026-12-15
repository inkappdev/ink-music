package app.ink.music

/**
 * A YouTube Music record found: its link, name, artist and cover (the full build's only); on an artist's page, its year
 * and whether it's a single or an EP (2026-11-16, Bronson: years on albums, singles and EPs, the latest first). 0 and
 * "": not known.
 */
data class TubeAlbum(val url: String, val title: String, val artist: String, val art: String?, val year: Int = 0, val kind: String = "") {
    /** What's said under its cover on an artist's page: "2021", "single · 2021", "ep · 2025". */
    val dated: String get() = listOf(kind, if (year > 0) "$year" else "").filter { it.isNotEmpty() }.joinToString(" · ")
    /**
     * A playlist (a mix, a chart, someone's list), not a record: a record's link is a playlist's too ("list=OLAK5uy_...")
     * or its browse page (MPRE...). 2026-11-09: "list=" alone took DIIV's ZIRP! for a playlist (mix and covers on it,
     * no critics' quote, no artist link).
     */
    val playlist: Boolean get() = "list=" in url && ("list=OLAK5uy_" !in url || CHART in url)

    companion object {
        /**
         * On a chart's link: a playlist though its id is a record's (2026-11-17, Bronson: "a bunch of the same album art and
         * songs are weird": YouTube's trending charts are "OLAK5uy_" lists, read as a record, every song its name and cover).
         */
        const val CHART = "&ink=chart"
    }
}

/** A mood or genre on YouTube Music's own page of them (chill, focus...; african to soundtracks); its `params` open it. */
data class TubeMood(val title: String, val params: String, val genre: Boolean)

/** What a YouTube Music search found: songs, records, artists, playlists. */
data class TubeFound(
    val songs: List<Song> = emptyList(), val albums: List<TubeAlbum> = emptyList(),
    val artists: List<TubeArtist> = emptyList(), val lists: List<TubeAlbum> = emptyList(),
)

/** An artist on YouTube Music: their name and photo (the onboarding's faces), and their page ("UC...") when known. */
data class TubeArtist(val name: String, val face: String?, val id: String = "")

/** Who's signed in to YouTube Music: their name, and their handle or email. */
data class TubeWho(val name: String, val handle: String)

/** One of your playlists on YouTube Music: its id (no "VL"), name, what it says of itself, cover. */
data class TubeList(val id: String, val name: String, val said: String, val art: String?)

/**
 * An artist as YouTube Music knows them, for their page: their photo (wide), what's said of them,
 * how many listen a month, their best-known songs, records and singles, and the artists like them.
 */
data class ArtistInfo(
    val id: String, val name: String, val photo: String?, val about: String, val audience: String,
    val top: List<Song>, val albums: List<TubeAlbum>, val singles: List<TubeAlbum>, val like: List<TubeArtist>,
    /** The playlists they're on (YouTube Music's "featured on", and their own), 2026-11-08. */
    val featured: List<TubeList> = emptyList(),
)

/**
 * Lists pinned to the top of the lists tab (#40), the first pinned first: their keys ([ListEntry]), kept in
 * files/pinned-lists.json. Any list can be, yours, your server's, YouTube's, loved.
 */
object PinnedLists {
    val keys = kotlinx.coroutines.flow.MutableStateFlow<List<String>>(emptyList())
    private var file: java.io.File? = null

    fun load(c: android.content.Context) {
        if (file != null) return
        val f = java.io.File(c.filesDir, "pinned-lists.json").also { file = it }
        keys.value = runCatching { org.json.JSONArray(f.readText()).let { a -> (0 until a.length()).map { a.getString(it) } } }.getOrDefault(emptyList())
    }

    fun flip(key: String) {
        keys.value = if (key in keys.value) keys.value - key else keys.value + key
        runCatching { file?.writeText(org.json.JSONArray(keys.value).toString()) }
    }
}

/**
 * YouTube Music playlists hidden from ink music (#1, 2026-10-30: a signed-in library brings every playlist, music or
 * not): out of lists and find, your YouTube untouched. Their ids, kept in files/youtube-hidden.json.
 */
object HiddenLists {
    val ids = kotlinx.coroutines.flow.MutableStateFlow<Set<String>>(emptySet())
    private var file: java.io.File? = null

    fun load(c: android.content.Context) {
        if (file != null) return
        val f = java.io.File(c.filesDir, "youtube-hidden.json").also { file = it }
        ids.value = runCatching { org.json.JSONArray(f.readText()).let { a -> (0 until a.length()).map { a.getString(it) }.toSet() } }.getOrDefault(emptySet())
    }

    fun set(id: String, hidden: Boolean) {
        ids.value = if (hidden) ids.value + id else ids.value - id
        runCatching { file?.writeText(org.json.JSONArray(ids.value.toList()).toString()) }
    }
}
