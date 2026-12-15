package app.ink.music

import org.json.JSONArray
import org.json.JSONObject

/**
 * Bringing playlists in from Spotify, the parts both apps share (2026-11-23, the computer's import): your playlists and a
 * playlist's songs read as Spotify's own web player reads them (with its passes: the phone's sign-in, or the ones it hands
 * the computer), and the files Spotify's songs come in otherwise (Exportify's CSV, Spotify's own data download).
 */
object SpotifyLibrary {
    /** A song as Spotify or a file says it; its length where it's said (0: not), so its match is held to it. */
    data class Said(val title: String, val artist: String, val album: String, val ms: Long = 0, val art: String? = null)

    /** A record's cover from Spotify's sources, the one nearest 300 across (a row's small square; the biggest is 640). */
    fun coverOf(sources: org.json.JSONArray?): String? = (0 until (sources?.length() ?: 0)).mapNotNull { sources?.optJSONObject(it) }
        .minByOrNull { kotlin.math.abs(it.optInt("width", 300) - 300) }?.optString("url")?.takeIf { it.startsWith("https://") }

    /**
     * Whether a song found elsewhere is as long as the one asked for (within a fifth of a minute, or an eighth of the
     * song): a live take, an extended mix or the video with its intro isn't. Either length not known: it is.
     */
    fun sameLength(want: Long, got: Long) = want <= 0 || got <= 0 || kotlin.math.abs(got - want) <= maxOf(20_000L, want / 8)
    /** One of your playlists on Spotify: its id ("liked" for your liked songs), its name, whose it is, its picture (when it sent one). */
    data class Theirs(val id: String, val name: String, val by: String, val art: String? = null)
    /** A playlist as a file has it. */
    data class Listed(val name: String, val songs: List<Said>)

    const val LIKED_ID = "liked"

    /** Your playlists, liked songs first; throws when Spotify wouldn't say. Blocking. */
    fun playlists(pass: SpotifyCanvas.Pass): List<Theirs> {
        val out = mutableListOf(Theirs(LIKED_ID, "liked songs", ""))
        var offset = 0
        while (true) {
            val vars = JSONObject().put("filters", JSONArray().put("Playlists")).put("order", JSONObject.NULL).put("textFilter", "")
                .put("features", JSONArray(listOf("LIKED_SONGS", "YOUR_EPISODES_V2", "PRERELEASES", "EVENTS")))
                .put("limit", 50).put("offset", offset).put("flatten", true).put("expandedFolders", JSONArray())
                .put("folderUri", JSONObject.NULL).put("includeFoldersWhenFlattening", false)
            val lib = SpotifyQueries.ask("libraryV3", vars, pass).getJSONObject("data").getJSONObject("me").getJSONObject("libraryV3")
            val items = lib.optJSONArray("items") ?: JSONArray()
            for (i in 0 until items.length()) {
                val w = items.optJSONObject(i)?.optJSONObject("item") ?: continue
                val d = w.optJSONObject("data") ?: continue
                if (d.optString("__typename") != "Playlist") continue
                val name = d.optString("name").ifBlank { continue }
                // its picture as home's playlists have theirs: the widest of the first image's sizes
                val sources = d.optJSONObject("images")?.optJSONArray("items")?.optJSONObject(0)?.optJSONArray("sources")
                val art = (0 until (sources?.length() ?: 0)).mapNotNull { sources?.optJSONObject(it) }.maxByOrNull { it.optInt("width") }
                    ?.optString("url")?.takeIf { it.startsWith("https://") }
                out += Theirs(w.optString("_uri").substringAfterLast(':'), name, d.optJSONObject("ownerV2")?.optJSONObject("data")?.optString("name").orEmpty(), art)
            }
            offset += items.length()
            if (items.length() == 0 || offset >= lib.optInt("totalCount", offset)) break
        }
        return out
    }

    /** A playlist's songs (or your liked ones), all of them (or the first [max]), [got] told how many as each page comes. Throws when Spotify wouldn't say. Blocking. */
    fun songs(id: String, pass: SpotifyCanvas.Pass, max: Int = Int.MAX_VALUE, got: (Int) -> Unit = {}): List<Said> {
        // one page of 100: its songs, and how many there are in all
        fun page(offset: Int): Pair<List<JSONObject>, Int> = if (id == LIKED_ID) {
            val t = SpotifyQueries.ask("fetchLibraryTracks", JSONObject().put("offset", offset).put("limit", 100), pass)
                .getJSONObject("data").getJSONObject("me").getJSONObject("library").getJSONObject("tracks")
            (t.optJSONArray("items") ?: JSONArray()).let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it)?.optJSONObject("track")?.optJSONObject("data") } } to t.optInt("totalCount")
        } else {
            val c = SpotifyQueries.ask("fetchPlaylist", JSONObject().put("uri", "spotify:playlist:$id").put("offset", offset).put("limit", 100)
                .put("enableWatchFeedEntrypoint", false), pass).getJSONObject("data").getJSONObject("playlistV2").getJSONObject("content")
            (c.optJSONArray("items") ?: JSONArray()).let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it)?.optJSONObject("itemV2")?.optJSONObject("data") } } to c.optInt("totalCount")
        }
        val out = mutableListOf<Said>()
        fun add(items: List<JSONObject>) {
            items.forEach { d ->
                val title = d.optString("name").ifBlank { return@forEach }
                val artist = d.optJSONObject("artists")?.optJSONArray("items")?.optJSONObject(0)?.optJSONObject("profile")?.optString("name").orEmpty()
                val record = d.optJSONObject("albumOfTrack")
                out += Said(title, artist, record?.optString("name").orEmpty(),
                    d.optJSONObject("duration")?.optLong("totalMilliseconds") ?: d.optJSONObject("trackDuration")?.optLong("totalMilliseconds") ?: 0L,
                    coverOf(record?.optJSONObject("coverArt")?.optJSONArray("sources")))
            }
            got(out.size)
        }
        val (first, total) = page(0)
        add(first)
        // the rest, once the total's known, four pages at a time (2,000 songs was twenty asks one after another), kept in order
        val more = (100 until minOf(total, max) step 100).toList()
        if (first.isNotEmpty() && more.isNotEmpty()) {
            val pool = java.util.concurrent.Executors.newFixedThreadPool(4)
            try {
                // a page that fails is asked once more, alone
                val asked = more.map { o -> pool.submit<List<JSONObject>> { runCatching { page(o).first }.getOrElse { page(o).first } } }
                for (f in asked) { val items = f.get(); if (items.isEmpty()) break; add(items) }
            } finally { pool.shutdownNow() }
        }
        return out
    }

    /** The playlists in a file's text: Spotify's own download (every playlist in it), else an Exportify CSV (one, `name`). */
    fun parse(text: String, name: String): List<Listed> =
        if (text.trimStart().startsWith("{")) download(text) else listOfNotNull(csv(text, name))

    /** Spotify's own download: {"playlists": [{"name", "items": [{"track": {"trackName", "artistName", "albumName"}}]}]}. */
    private fun download(text: String): List<Listed> {
        val lists = JSONObject(text).optJSONArray("playlists") ?: return emptyList()
        return (0 until lists.length()).mapNotNull { i ->
            val l = lists.optJSONObject(i) ?: return@mapNotNull null
            val items = l.optJSONArray("items") ?: JSONArray()
            val songs = (0 until items.length()).mapNotNull { j ->
                val t = items.optJSONObject(j)?.optJSONObject("track") ?: return@mapNotNull null
                Said(t.optString("trackName"), t.optString("artistName"), t.optString("albumName")).takeIf { it.title.isNotBlank() }
            }
            Listed(l.optString("name").ifEmpty { "playlist ${i + 1}" }, songs).takeIf { songs.isNotEmpty() }
        }
    }

    /** Exportify's CSV: a header row naming its columns ("Track Name", "Artist Name(s)", "Album Name", ...). */
    private fun csv(text: String, name: String): Listed? {
        val rows = rows(text)
        val head = rows.firstOrNull()?.map { it.trim().lowercase() } ?: return null
        fun col(vararg names: String) = head.indexOfFirst { h -> names.any { h == it } }
        val title = col("track name", "title", "name").takeIf { it >= 0 } ?: return null
        val artist = col("artist name(s)", "artist name", "artist", "artists")
        val album = col("album name", "album")
        val songs = rows.drop(1).mapNotNull { r ->
            Said(r.getOrNull(title).orEmpty(), r.getOrNull(artist).orEmpty().substringBefore(';').substringBefore(", "), r.getOrNull(album).orEmpty())
                .takeIf { it.title.isNotBlank() }
        }
        return Listed(name, songs).takeIf { songs.isNotEmpty() }
    }

    /** CSV rows, quotes and all ("a, b" and "say ""hi""" kept whole; a quoted field may hold a line break). */
    private fun rows(text: String): List<List<String>> {
        val out = ArrayList<List<String>>()
        var row = ArrayList<String>(); val field = StringBuilder(); var quoted = false; var i = 0
        while (i < text.length) {
            val ch = text[i]
            when {
                quoted && ch == '"' && text.getOrNull(i + 1) == '"' -> { field.append('"'); i++ }
                ch == '"' -> quoted = !quoted
                !quoted && ch == ',' -> { row.add(field.toString()); field.clear() }
                !quoted && (ch == '\n' || ch == '\r') -> {
                    if (ch == '\r' && text.getOrNull(i + 1) == '\n') i++
                    row.add(field.toString()); field.clear()
                    if (row.any { it.isNotEmpty() }) out.add(row)
                    row = ArrayList()
                }
                else -> field.append(ch)
            }
            i++
        }
        row.add(field.toString()); if (row.any { it.isNotEmpty() }) out.add(row)
        return out
    }

    /** The same artist, near enough (a catalog's first answer can be someone else's song of the same name). */
    fun sameArtist(a: String, b: String): Boolean {
        fun n(x: String) = x.lowercase().substringBefore(",").substringBefore(" & ").filter { it.isLetterOrDigit() }
        val x = n(a); val y = n(b)
        return x.isNotEmpty() && y.isNotEmpty() && (x.contains(y) || y.contains(x))
    }
}
