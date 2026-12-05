package app.ink.music

import android.content.Context
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.session.MediaConstants
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.first
import java.io.File
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The library read in the player's process too (Android Auto, covers), so the car has it with the
 * app closed: the phone's files and the server's kept songs (no sync: the screens do that), loves.
 */
object Shelf {
    fun load(c: Context) {
        Library.start(c)
        Server.startQuiet(c)
        Loved.start(c)
    }

    /** Waits (a few seconds at most) for the phone's files to have been read once. */
    suspend fun ready(c: Context) {
        load(c)
        withTimeoutOrNull(5_000) { Library.read.first { it } }
        // what the screens have loved since the player started
        Loved.reread(c)
    }
}

/**
 * ink music in the car (Android Auto, through the player's MediaLibrarySession): records as a grid
 * of covers, artists, and lists (loved, your playlists); search, and "play ... on ink music". A
 * song is listed with where it was found ("r:<record>|<song>"), so tapped, the record (or artist,
 * or list) plays from there; each opens on a shuffle row.
 */
object Auto {
    const val ROOT = "root"
    private const val RECORDS = "records"
    private const val ARTISTS = "artists"
    private const val LISTS = "lists"
    private const val LOVED = "l:loved"
    private const val SPOTIFY = "spotify"
    private const val RADIO = "radio"
    /** The car's "recent" root (its resume suggestion): the last songs heard. */
    const val RECENT = "recent"
    /** How many top tabs this car allows (EXTRAS_KEY_ROOT_CHILDREN_LIMIT, as the root was last asked; four where it doesn't say). */
    @Volatile var limit = 4

    /** Told when a Spotify list's songs have grown (its browse id, its count now): the player tells the car. */
    @Volatile var changed: (String, Int) -> Unit = { _, _ -> }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    /** A Spotify list's songs as found on YouTube Music so far, and the lists whose songs are all found. */
    private val spotify = java.util.concurrent.ConcurrentHashMap<String, List<Song>>()
    private val spotifyDone: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()

    /** Spotify's home as the screens last kept it (shelves as listen shows them), read each time. */
    private fun shelves(c: Context) = SpotifyHome.shelves(SpotifyHome.kept(File(c.cacheDir, "spotify-home.json")))

    fun recentRoot(): MediaItem = folder(RECENT, "recent", MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)

    fun root(): MediaItem = folder(ROOT, "ink music", MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)

    suspend fun children(c: Context, parent: String): List<MediaItem> {
        Shelf.ready(c)
        return when {
            parent == ROOT -> listOfNotNull(
                folder(RECORDS, "records", MediaMetadata.MEDIA_TYPE_FOLDER_ALBUMS, grid = true),
                folder(ARTISTS, "artists", MediaMetadata.MEDIA_TYPE_FOLDER_ARTISTS),
                // lists once there's one (an empty folder in the car looks broken)
                folder(LISTS, "lists", MediaMetadata.MEDIA_TYPE_FOLDER_PLAYLISTS)
                    .takeIf { loved().isNotEmpty() || mine(c).isNotEmpty() || Server.playlistsNow(c).isNotEmpty() },
                // Spotify's home (signed in on the phone), its songs played from YouTube Music
                folder(SPOTIFY, "spotify", MediaMetadata.MEDIA_TYPE_FOLDER_MIXED).takeIf { shelves(c).isNotEmpty() },
                // kept stations: a tab only where the car has room for more than the four
                folder(RADIO, "radio", MediaMetadata.MEDIA_TYPE_FOLDER_RADIO_STATIONS).takeIf { KeptStations.fresh(c).isNotEmpty() },
            ).take(limit)
            parent == RECENT -> recent(c).map { song(RECENT, it) }
            parent == RADIO -> KeptStations.fresh(c).map { song(RADIO, it) }
            parent == SPOTIFY -> shelves(c).mapIndexed { i, s -> folder("spx:$i", s.title.lowercase(), MediaMetadata.MEDIA_TYPE_FOLDER_MIXED, subtitle = count(s.items.size).replace("song", "thing")) }
            parent.startsWith("spx:") -> shelves(c).getOrNull(parent.removePrefix("spx:").toIntOrNull() ?: -1)?.items.orEmpty()
                .filter { it.kind != SpotifyHome.Kind.ARTIST }.map {
                    folder("sp:" + it.uri, it.name, if (it.kind == SpotifyHome.Kind.ALBUM) MediaMetadata.MEDIA_TYPE_ALBUM else MediaMetadata.MEDIA_TYPE_PLAYLIST,
                        subtitle = it.said, url = it.art)
                }
            parent == RECORDS -> Library.albums.value.map { a ->
                folder("r:" + a.id, a.title, MediaMetadata.MEDIA_TYPE_ALBUM, subtitle = a.artist, art = a.songs.first().id)
            }
            parent == ARTISTS -> artistsOf(Library.albums.value, Library.songs.value).map { a ->
                folder("a:" + a.name, a.name, MediaMetadata.MEDIA_TYPE_ARTIST,
                    subtitle = "${a.songs} ${if (a.songs == 1) "song" else "songs"}")
            }
            parent == LISTS -> buildList {
                if (loved().isNotEmpty()) add(folder(LOVED, "loved", MediaMetadata.MEDIA_TYPE_PLAYLIST, subtitle = "${loved().size} songs"))
                // your own playlists (MyLists), then the server's
                mine(c).forEach { m ->
                    val songs = playable(m.songs)
                    add(folder("m:" + m.id, m.name, MediaMetadata.MEDIA_TYPE_PLAYLIST, subtitle = count(songs.size)))
                }
                Server.playlistsNow(c).forEach { add(folder("p:" + it.id, it.name, MediaMetadata.MEDIA_TYPE_PLAYLIST, subtitle = count(it.count))) }
            }
            else -> songsIn(c, parent).let { songs ->
                // a record, artist or list: shuffle first, then its songs in order (Metrolist's row); a single song needs none
                (if (songs.size > 1) listOf(shuffleRow(parent, songs.size)) else emptyList()) + songs.map { song(parent, it) }
            }
        }
    }

    /** Tapped, the list's songs played shuffled ("x:<list>|shuffle": [play] reads the list after the "x:"). */
    private fun shuffleRow(list: String, n: Int) = MediaItem.Builder().setMediaId("x:$list|shuffle").setMediaMetadata(
        MediaMetadata.Builder().setTitle("shuffle").setSubtitle(count(n))
            .setIsBrowsable(false).setIsPlayable(true).setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC).build(),
    ).build()

    /** The songs a browsable item holds, in its order. */
    private suspend fun songsIn(c: Context, list: String, whole: Boolean = false): List<Song> = when {
        list == RECENT -> recent(c)
        list == RADIO -> KeptStations.fresh(c)
        list.startsWith("sp:") -> spotifySongs(c, list.removePrefix("sp:"), whole)
        list.startsWith("r:") -> Library.albums.value.firstOrNull { it.id == list.removePrefix("r:") }?.songs.orEmpty()
        list.startsWith("a:") -> list.removePrefix("a:").let { name ->
            Library.songs.value.filter { name in it.artist.split(", ") || it.albumArtist == name }
        }
        list == LOVED -> loved()
        list.startsWith("m:") -> list.removePrefix("m:").let { id -> mine(c).firstOrNull { it.id == id }?.songs?.let(::playable).orEmpty() }
        list.startsWith("p:") -> Server.playlist(list.removePrefix("p:"))
        list.startsWith("s:") -> found(list.removePrefix("s:"))
        list.startsWith("x:") -> songsIn(c, list.removePrefix("x:"), whole)
        else -> emptyList()
    }

    /**
     * A Spotify playlist's or record's songs as YouTube Music has them: the first two found at once (the car waits on
     * a browse), the rest, to twenty in all, in the background and the car told as they come ([changed]). Played, it waits for them all
     * (half a minute at most). The passes are what the screens kept; none fresh, none.
     */
    private suspend fun spotifySongs(c: Context, uri: String, whole: Boolean): List<Song> {
        if (!spotify.containsKey(uri)) {
            val item = shelves(c).flatMap { it.items }.firstOrNull { it.uri == uri } ?: return emptyList()
            val pass = SpotifyPassKept.read(c.filesDir) ?: return emptyList()
            // the first twenty only (2026-12-05: a long list, Liked's thousands, was all searched for at once and starved the app)
            val said = withContext(Dispatchers.IO) { runCatching { SpotifyHome.songs(item, pass) }.getOrDefault(emptyList()) }.take(20)
            if (said.isEmpty()) return emptyList()
            val seen = HashSet<String>()
            val first = withContext(Dispatchers.IO) { Import.match(said.take(2)).filterNotNull().filter { seen.add(it.id) } }
            spotify[uri] = first
            scope.launch {
                var all = first
                said.drop(2).chunked(8).forEach { part ->
                    all = all + Import.match(part).filterNotNull().filter { seen.add(it.id) }
                    spotify[uri] = all
                    changed("sp:$uri", all.size + 1)
                }
                spotifyDone.add(uri)
            }
        }
        if (whole) { var waited = 0; while (uri !in spotifyDone && waited < 30_000) { delay(300); waited += 300 } }
        return spotify[uri].orEmpty()
    }

    /** The last five songs heard (each once, the newest first) that the phone can play again. */
    private fun recent(c: Context): List<Song> =
        History.read(c).asReversed().mapNotNull { Library.song(it.id) }.distinctBy { it.id }.take(5)

    /** Your own playlists, read from their file each time (the screens change them in another process), empty ones left out. */
    private fun mine(c: Context) = MyLists.fresh(c).filter { playable(it.songs).isNotEmpty() }

    /** A list's songs the phone can play: not one only the computer has (kept by name, nowhere to play from). */
    private fun playable(songs: List<Song>) = songs.filter { it.tube || it.uri != android.net.Uri.EMPTY }

    private fun count(n: Int) = "$n ${if (n == 1) "song" else "songs"}"

    private fun loved(): List<Song> {
        val ids = Loved.ids.value
        return (Library.songs.value.filter { it.id in ids } + Loved.tube.value).sortedBy { Library.sortName(it.title) }
    }

    /**
     * What a tapped song plays: the list it was found in, from it. A song asked for by id alone is
     * itself; an id not ours (a screen's queue item, say), null.
     */
    suspend fun play(c: Context, id: String): Pair<List<Song>, Int>? {
        Shelf.ready(c)
        val list = id.substringBefore('|', "")
        val songId = id.substringAfter('|')
        if (list.isEmpty()) return Library.song(id)?.let { listOf(it) to 0 }
        // the shuffle row: its list's songs, shuffled, from the first
        if (list.startsWith("x:")) return songsIn(c, list.removePrefix("x:"), whole = true).shuffled().takeIf { it.isNotEmpty() }?.let { it to 0 }
        val songs = songsIn(c, list, whole = true)
        // a playlist can hold a song twice: the first is as good as any
        val at = songs.indexOfFirst { it.id == songId }
        return if (at >= 0) songs to at else Library.song(songId)?.let { listOf(it) to 0 }
    }

    /** The car's search, and "play ... on ink music": an artist named, their songs; a record, it; else the songs found. */
    fun found(q: String): List<Song> {
        val l = q.trim().lowercase()
        if (l.isEmpty()) return emptyList()
        val songs = Library.songs.value
        artistsOf(Library.albums.value, songs).firstOrNull { it.name.lowercase() == l }?.let { a ->
            return songs.filter { a.name in it.artist.split(", ") || it.albumArtist == a.name }
        }
        Library.albums.value.firstOrNull { it.title.lowercase() == l }?.let { return it.songs }
        fun rank(s: String): Int? { val t = s.lowercase(); return when { t.startsWith(l) -> 0; t.contains(" $l") -> 1; t.contains(l) -> 2; else -> null } }
        return songs.mapNotNull { s -> listOfNotNull(rank(s.title), rank(s.artist)?.plus(1), rank(s.album)?.plus(2)).minOrNull()?.let { it to s } }
            .sortedBy { it.first }.map { it.second }.take(50)
    }

    /**
     * "Play ... on ink music" for what the library hasn't: Spotify's search (the passes the screens kept, an hour
     * at most), each song played from YouTube Music. Nothing found, or no passes, nothing.
     */
    suspend fun foundOrSpotify(c: Context, q: String): List<Song> {
        found(q).takeIf { it.isNotEmpty() }?.let { return it }
        val pass = SpotifyPassKept.read(c.filesDir) ?: return emptyList()
        SpotifyFind.start(c)
        return runCatching { SpotifyFind.songsWith(q, pass, c, max = 5) }.getOrDefault(emptyList())
    }

    fun searchResults(q: String): List<MediaItem> = found(q).map { song("s:$q", it) }

    private fun folder(id: String, title: String, type: Int, subtitle: String? = null, art: String? = null, grid: Boolean = false, url: String? = null) =
        MediaItem.Builder().setMediaId(id).setMediaMetadata(
            MediaMetadata.Builder().setTitle(title).setSubtitle(subtitle).setIsBrowsable(true).setIsPlayable(false).setMediaType(type)
                .apply { art?.let { setArtworkUri(CoverProvider.of(it)) } }
                .apply { url?.let { setArtworkUri(android.net.Uri.parse(it)) } }
                .apply {
                    // records as a grid of covers, as the library shows them
                    if (grid) setExtras(Bundle().apply {
                        putInt(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_BROWSABLE, MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_GRID_ITEM)
                    })
                }
                .build(),
        ).build()

    private fun song(list: String, s: Song) = MediaItem.Builder().setMediaId("$list|${s.id}").setMediaMetadata(
        MediaMetadata.Builder().setTitle(s.title).setArtist(s.artist).setAlbumTitle(s.album).setSubtitle(s.artist)
            .setIsBrowsable(false).setIsPlayable(true).setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
            .setArtworkUri(if (s.tube) s.art?.let(android.net.Uri::parse) else CoverProvider.of(s.id)).build(),
    ).build()
}
