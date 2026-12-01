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

    /** A playlist's or record's songs, found on YouTube Music, played (shuffled). */
    fun play(c: Context, item: SpotifyHome.Item, shuffle: Boolean = false) {
        if (finding.value != null) return
        finding.value = item.uri
        scope.launch {
            try {
                val pass = Spotify.passFor(c) ?: return@launch
                val said = runCatching { SpotifyHome.songs(item, pass) }
                    .onFailure { android.util.Log.d("ink-spotify", "home: ${item.name}: ${it.message}") }.getOrDefault(emptyList())
                val songs = Import.match(said).filterNotNull().distinctBy { it.id }.let { if (shuffle) it.shuffled() else it }
                if (songs.isNotEmpty()) withContext(Dispatchers.Main) { Playback.play(songs, 0) }
            } finally { finding.value = null }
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
