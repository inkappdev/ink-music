package app.ink.music

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Find's songs on Spotify (SpotifySearch: signed in to Spotify, the full build), as the computer's: each played from
 * YouTube Music, found there as find answers (a few at a time) and kept (TubeMatches), so it's a song like any other.
 * Shown as Spotify says it; YouTube's id plays. A version chosen by hand for it (Versions) comes first.
 */
object SpotifyFind {
    // YouTube Music asked for a few at once, not ten (it slows a burst of them, and find asks it already)
    private val gate = Semaphore(3)

    fun start(c: Context) = TubeMatches.keepIn(File(c.cacheDir, "tube-matches.json"))

    /** The songs Spotify finds for these words that YouTube Music has, Spotify's best first; empty signed out, or no answer. */
    suspend fun songs(c: Context, text: String): List<Song> {
        if (!YouTubeMusic.available || !Spotify.signedIn()) return emptyList()
        val pass = Spotify.passFor(c) ?: return emptyList()
        // the passes kept for the player's radio too (SpotifyPassKept)
        SpotifyPassKept.write(c.filesDir, pass)
        return songsWith(text, pass, c)
    }

    /** As [songs], with the passes in hand (the player's, from what the screens kept). */
    suspend fun songsWith(text: String, pass: SpotifyCanvas.Pass, c: Context, max: Int = 10): List<Song> {
        if (!YouTubeMusic.available) return emptyList()
        return withContext(Dispatchers.IO) {
            val hits = runCatching { SpotifySearch.songs(text, pass, max) }
                .onFailure { android.util.Log.d("ink-spotify", "search: ${it.message}") }.getOrNull() ?: return@withContext emptyList()
            coroutineScope { hits.map { h -> async { gate.withPermit { song(c, h) } } }.awaitAll() }.filterNotNull().distinctBy { it.id }
        }
    }

    /** A Spotify song as it plays here: the version you chose, else the one kept for it, else found now (and kept); null: not there. */
    private fun song(c: Context, h: SpotifySearch.Hit): Song? {
        Versions.byWords(c, h.title, h.artist)?.let { v -> return of(TubeMatches.Match("y$v", h.title, h.artist, h.album, h.ms, h.art)) }
        TubeMatches.of(h.title, h.artist)?.let { return of(it) }
        val t = YouTubeMusic.find(h.title, h.artist.substringBefore(", "), h.ms) ?: return null
        val m = TubeMatches.Match(t.id, h.title, h.artist, h.album.ifEmpty { t.album }, h.ms.takeIf { it > 0 } ?: t.duration, h.art ?: t.art)
        TubeMatches.found(h.title, h.artist, m)
        return of(m)
    }

    /** A kept match as a song (known to YouTube's side by its id, so it plays at once). */
    private fun of(m: TubeMatches.Match): Song {
        val vid = m.id.removePrefix("y")
        return Song(id = m.id, uri = Uri.parse("ytm://$vid"), title = m.title, artist = m.artist, album = m.album, albumId = m.id,
            albumArtist = m.artist.substringBefore(", "), duration = m.ms, disc = 1, track = 0, year = 0, art = m.art, format = "youtube")
            .also(YouTubeMusic::remember)
    }
}
