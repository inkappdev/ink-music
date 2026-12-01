package app.ink.music

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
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
            SpotifyPassKept.forget(c.filesDir)
            return@launch
        }
        val pass = Spotify.passFor(c) ?: return@launch
        SpotifyPassKept.write(c.filesDir, pass)
        SpotifyHome.refresh(pass)
        SpotifyTaste.refresh(pass)
    }

    /**
     * A playlist's or record's songs, found on YouTube Music, played (shuffled), as the computer's: played as soon as the
     * first are found (the first two looked for alone), the rest added to the queue in their order as they're found;
     * something else played meanwhile, no more added.
     */
    fun play(c: Context, item: SpotifyHome.Item, shuffle: Boolean = false) {
        if (finding.value != null) return
        finding.value = item.uri
        scope.launch {
            try {
                val pass = Spotify.passFor(c) ?: return@launch
                val said = runCatching { SpotifyHome.songs(item, pass) }
                    .onFailure { android.util.Log.d("ink-spotify", "home: ${item.name}: ${it.message}") }.getOrDefault(emptyList())
                    .let { if (shuffle) it.shuffled() else it }
                val seen = HashSet<String>()
                var first: String? = null
                for (part in listOf(said.take(2)) + said.drop(2).chunked(8)) {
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
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val finding by SpotifyShelves.finding.collectAsState()
    Column {
        sections.forEachIndexed { i, sec ->
            if (i == 0) Heading(sec.title.lowercase(), "spotify's, made for you, played from youtube music") else Label(sec.title.lowercase())
            Shelf(sec.items) { item ->
                Tile(null, item.name, if (finding == item.uri) "finding it on youtube music" else item.said, face = item.art,
                    held = if (item.kind == SpotifyHome.Kind.ARTIST) null else ({ SpotifyShelves.play(ctx, item, shuffle = true) })) {
                    if (item.kind == SpotifyHome.Kind.ARTIST) open(Page.Artist(item.name)) else SpotifyShelves.play(ctx, item)
                }
            }
        }
    }
}
