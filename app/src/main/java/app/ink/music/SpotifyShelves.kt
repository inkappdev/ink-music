package app.ink.music

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Spotify's home on listen (SpotifyHome: signed in to Spotify, the full build), as the computer's: its sections as
 * shelves. A playlist or record plays from YouTube Music (its songs found there as an import's are: yours first); an
 * artist opens their page here.
 */
object SpotifyShelves {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    /** The thing whose songs are being found, so its tile can say so. */
    val finding = MutableStateFlow<String?>(null)
    /** Your own playlists on Spotify, liked songs first (the shelf on listen); empty signed out. */
    val mine = MutableStateFlow<List<SpotifyLibrary.Theirs>>(emptyList())

    fun start(c: Context) {
        SpotifyHome.keepIn(File(c.cacheDir, "spotify-home.json"))
        SpotifyTaste.keepIn(c.filesDir)
    }

    /**
     * Read again if it's due (home six hours, your taste a day: SpotifyTaste), the passes kept for the player's radio
     * (SpotifyPassKept); signed out, all of it let go.
     */
    fun refresh(c: Context) = scope.launch {
        if (!Spotify.available) return@launch
        if (!Spotify.signedIn()) {
            if (SpotifyHome.sections.value.isNotEmpty()) SpotifyHome.forget()
            if (SpotifyTaste.known) SpotifyTaste.forget()
            mine.value = emptyList()
            SpotifyPassKept.forget(c.filesDir)
            return@launch
        }
        val pass = Spotify.passFor(c) ?: return@launch
        SpotifyPassKept.write(c.filesDir, pass)
        SpotifyHome.refresh(pass)
        SpotifyTaste.refresh(pass)
        Spotify.playlists()?.let { all ->
            android.util.Log.i("ink-spotify", "your playlists: ${all.size}, ${all.count { it.art != null }} with a picture")
            mine.value = ordered(all.filter { it.name != "Your Episodes" })
        }
    }

    /** The lists Spotify remakes on its own (daylist, Discover Weekly...), in this order, then liked songs, then the rest as they came. */
    private val dynamic = listOf("daylist", "discover weekly", "release radar", "on repeat", "repeat rewind", "time capsule")
    internal fun ordered(all: List<SpotifyLibrary.Theirs>): List<SpotifyLibrary.Theirs> {
        fun rank(l: SpotifyLibrary.Theirs): Int {
            val own = l.by.isEmpty() || l.by.equals("spotify", true)
            val d = if (own) dynamic.indexOfFirst { l.name.lowercase().startsWith(it) } else -1
            return when { d >= 0 -> d; l.id == SpotifyLibrary.LIKED_ID -> dynamic.size; else -> dynamic.size + 1 }
        }
        return all.sortedBy(::rank)
    }

    /** All of a playlist's or record's songs as ones that play (for the sheet: play next, add to queue, keep). */
    suspend fun matched(c: Context, item: SpotifyHome.Item): List<Song> = withContext(Dispatchers.IO) {
        val pass = Spotify.passFor(c) ?: return@withContext emptyList()
        Import.match(SpotifyHome.songs(item, pass)).filterNotNull().distinctBy { it.id }
    }

    /**
     * A playlist's or record's songs, found on YouTube Music, played (shuffled), as the computer's: played as soon as the
     * first are found (the first two looked for alone), the rest added to the queue in their order as they're found;
     * something else played meanwhile, no more added.
     */
    fun play(c: Context, item: SpotifyHome.Item, shuffle: Boolean = false, startAt: Int = 0) {
        if (finding.value != null) return
        finding.value = item.uri
        scope.launch {
            try {
                val pass = Spotify.passFor(c) ?: return@launch
                val said = runCatching { SpotifyHome.songs(item, pass) }
                    .onFailure { android.util.Log.d("ink-spotify", "home: ${item.name}: ${it.message}") }.getOrDefault(emptyList())
                    .let { if (shuffle) it.shuffled() else it.drop(startAt) + it.take(startAt) }
                val seen = HashSet<String>()
                var first: String? = null
                for (part in listOf(said.take(2)) + said.drop(2).chunked(8)) {
                    // a long list (Liked: thousands) is found as it's played, not all at once: no more than a couple of dozen
                    // songs ahead of the one playing, the rest when it comes down (2026-12-05: all of it at once starved the screens)
                    while (first != null) {
                        val q = Playback.queue.value
                        if (q.isNotEmpty() && q.none { it.song?.id == first }) return@launch
                        val at = Playback.now.value?.index ?: 0
                        if (q.size - at - 1 <= 20) break
                        kotlinx.coroutines.delay(8_000)
                    }
                    val songs = Import.match(part).filterNotNull().filter { seen.add(it.id) }
                    if (songs.isEmpty()) continue
                    if (first == null) {
                        first = songs.first().id
                        withContext(Dispatchers.Main) { Playback.play(songs, 0) }
                        finding.value = null
                    } else {
                        // you've played something else since: it isn't added to
                        // (a queue not told yet is no sign: the player's tells the screens a moment after)
                        Playback.queue.value.let { q -> if (q.isNotEmpty() && q.none { it.song?.id == first }) return@launch }
                        withContext(Dispatchers.Main) { songs.forEach(Playback::add) }
                    }
                }
            } finally { if (finding.value == item.uri) finding.value = null }
        }
    }
}

/** Spotify's sections, one shelf each (the first saying where it's from). */
@Composable
fun SpotifyShelvesShown(sections: List<SpotifyHome.Section>, open: (Page) -> Unit) {
    Column {
        sections.forEachIndexed { i, sec ->
            if (i == 0) Heading(sec.title.lowercase(), "spotify's, made for you, played from youtube music") else Label(sec.title.lowercase())
            Shelf(sec.items) { item -> SpotifyTile(item, open) }
        }
    }
}

/** Your own Spotify playlists as a shelf: a tap opens one, a hold its options (play, keep, import to YouTube Music). */
@Composable
fun SpotifyMineShelf(lists: List<SpotifyLibrary.Theirs>, open: (Page) -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    Heading("your spotify playlists", "liked songs and every playlist, played from youtube music")
    Shelf(lists) { l ->
        val item = SpotifyHome.Item(SpotifyHome.Kind.PLAYLIST, "spotify:playlist:${l.id}", l.name,
            if (l.id == SpotifyLibrary.LIKED_ID) "yours" else l.by.lowercase().let { if (it.isEmpty()) "playlist" else "by $it" }, l.art)
        val liked = l.id == SpotifyLibrary.LIKED_ID
        // liked songs has no picture on Spotify: ink's own red pixel heart on a plate
        Tile(null, l.name, item.said, face = l.art, dither = true,
            plate = if (liked) ({ m -> androidx.compose.foundation.layout.Box(m.background(Ink.raised), androidx.compose.ui.Alignment.Center) { Sprite(HEART, HeartRed, 11.dp) } }) else null, held = { Held.list(Held.OfList(l.name, item.said, l.art?.let { faceSong(l.name, it) }, { open(Page.SpotifyList(item)) },
            // your liked songs are thousands: they play from the page as they're found, not all found for a menu
            songs = if (l.id == SpotifyLibrary.LIKED_ID) null else ({ SpotifyShelves.matched(ctx, item) }), keep = l.id != SpotifyLibrary.LIKED_ID,
            import = { open(Page.ImportOf(l.id, l.name)) })) }) { open(Page.SpotifyList(item)) }
    }
}

/** One of Spotify's playlists, records or artists as a tile: a playlist dithered as YouTube's mixes are, opened by a tap, its options held; an artist their page. */
@Composable
fun SpotifyTile(item: SpotifyHome.Item, open: (Page) -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val finding by SpotifyShelves.finding.collectAsState()
    val artist = item.kind == SpotifyHome.Kind.ARTIST
    Tile(null, item.name, if (finding == item.uri) "finding it on youtube music" else item.said, face = item.art, dither = item.kind == SpotifyHome.Kind.PLAYLIST,
        held = if (artist) null else ({ Held.list(Held.OfList(item.name, item.said, item.art?.let { faceSong(item.name, it) }, { open(Page.SpotifyList(item)) },
            songs = { SpotifyShelves.matched(ctx, item) }, keep = true,
            import = if (item.kind == SpotifyHome.Kind.PLAYLIST) ({ open(Page.ImportOf(item.id, item.name)) }) else null)) })) {
        open(if (artist) Page.Artist(item.name) else Page.SpotifyList(item))
    }
}
