package app.ink.music

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.io.File

/**
 * Spotify's home on listen (SpotifyHome), with the passes the phone hands over: its sections as shelves, each thing a
 * tile. A playlist or record plays from YouTube Music (its songs found there as an import's are: yours first); an
 * artist opens their page here.
 */
object SpotifyShelves {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    /** The thing whose songs are being found, so its tile can say so. */
    val finding = MutableStateFlow<String?>(null)

    fun start() {
        SpotifyHome.keepIn(File(Home.cache, "spotify-home.json"))
        SpotifyTaste.keepIn(Home.dir)
    }

    /** Read again if it's due (home six hours, your taste for similar a day: SpotifyTaste), with the passes there are. */
    fun refresh(pass: SpotifyCanvas.Pass) = scope.launch { SpotifyHome.refresh(pass); SpotifyTaste.refresh(pass) }

    /**
     * A playlist's or record's songs, found on YouTube Music, played (shuffled, or next). Played as soon as the first are
     * found (the first two looked for alone, so it starts in a moment, not once all fifty are), the rest added to the
     * queue in their order as they're found; something else played meanwhile, no more added. Next waits for them all
     * (they go in together, in order).
     */
    fun play(item: SpotifyHome.Item, shuffle: Boolean = false, next: Boolean = false) {
        val pass = SpotifyHanded.pass.value ?: return
        if (finding.value != null) return
        finding.value = item.uri
        scope.launch {
            try {
                val said = runCatching { SpotifyHome.songs(item, pass) }.onFailure { Log.d("spotify home: ${item.name}: ${it.message}") }
                    .getOrDefault(emptyList()).let { if (shuffle) it.shuffled() else it }
                if (next) {
                    val songs = Import.match(said).filterNotNull().distinctBy { it.id }
                    if (songs.isNotEmpty()) javax.swing.SwingUtilities.invokeLater { songs.reversed().forEach { Player.playNext(it) } }
                    return@launch
                }
                val seen = HashSet<String>()
                var first: String? = null
                for (part in listOf(said.take(2)) + said.drop(2).chunked(8)) {
                    val songs = Import.match(part).filterNotNull().filter { seen.add(it.id) }
                    if (songs.isEmpty()) continue
                    if (first == null) {
                        first = songs.first().id
                        javax.swing.SwingUtilities.invokeAndWait { Player.play(songs) }
                        finding.value = null
                    } else {
                        // you've played something else since: it isn't added to
                        Player.queue.value.let { q -> if (q.isNotEmpty() && q.none { it.id == first }) return@launch }
                        javax.swing.SwingUtilities.invokeLater { songs.forEach(Player::add) }
                    }
                }
            } finally { if (finding.value == item.uri) finding.value = null }
        }
    }
}

/** Spotify's sections, each a shelf of its own under listen's (signed in on the phone, and handed over). */
fun LazyListScope.spotifyShelves(sections: List<SpotifyHome.Section>, open: (Page) -> Unit) {
    sections.forEachIndexed { i, sec ->
        item(key = "spotify$i") {
            Column {
                Section(sec.title.uppercase(), if (i == 0) "spotify's, made for you, played from youtube music" else "on spotify")
                Shelf { items(sec.items, key = { it.uri }) { SpotifyTile(it, open) } }
            }
        }
    }
}

/** One thing of Spotify's: its picture, name and a word under it; "finding it" while its songs are found. */
@Composable
private fun SpotifyTile(item: SpotifyHome.Item, open: (Page) -> Unit) {
    val finding by SpotifyShelves.finding.collectAsState()
    // its picture as a face (a link, never looked up in the catalogs by its name)
    val face = remember(item) {
        item.art?.let { Song(id = "yface:" + item.uri, path = "", title = item.name, artist = item.said, album = item.name, albumId = "face:" + item.uri,
            albumArtist = item.said, duration = 0, disc = 1, track = 0, year = 0, art = it) }
    }
    val go = { if (item.kind == SpotifyHome.Kind.ARTIST) open(Page.Artist(item.name)) else SpotifyShelves.play(item) }
    WithMenu({
        if (item.kind == SpotifyHome.Kind.ARTIST) listOf(listOf("open" to { open(Page.Artist(item.name)) }))
        else listOf(listOf("play" to { SpotifyShelves.play(item) }, "shuffle" to { SpotifyShelves.play(item, shuffle = true) },
            "play next" to { SpotifyShelves.play(item, next = true) }))
    }) {
        Column(Modifier.width(170.dp).clickable(remember { MutableInteractionSource() }, indication = null, onClick = felt(then = go))) {
            CoverOf(face, item.name, Modifier.fillMaxWidth().aspectRatio(1f), px = 400)
            Spacer(Modifier.height(8.dp))
            BasicText(item.name.uppercase(), style = headline(14.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
            BasicText(if (finding == item.uri) "finding it on youtube music" else item.said, style = pixel(12.sp, if (finding == item.uri) Ink.ink else Ink.mid),
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
