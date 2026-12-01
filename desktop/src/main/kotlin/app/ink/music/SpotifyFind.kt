package app.ink.music

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Find's songs on Spotify (SpotifySearch), with the passes the phone hands over (SpotifyHanded): each played from
 * YouTube Music, found there as find answers (a few at a time) and kept (TubeMatches), so it's a song like any other
 * (its menu, the queue, loving it). Shown as Spotify says it: its title, artist, record and cover; YouTube's id plays.
 */
object SpotifyFind {
    // YouTube Music asked for a few at once, not ten (it slows a burst of them, and find asks it already)
    private val gate = Semaphore(3)

    fun start() = TubeMatches.keepIn(File(Home.cache, "tube-matches.json"))

    /** The songs Spotify finds for these words that YouTube Music has, Spotify's best first; null: Spotify didn't answer. */
    suspend fun songs(text: String, pass: SpotifyCanvas.Pass): List<Song>? = withContext(Dispatchers.IO) {
        val hits = runCatching { SpotifySearch.songs(text, pass) }
            .onFailure { Log.d("spotify search: ${it.message}") }.getOrNull() ?: return@withContext null
        coroutineScope { hits.map { h -> async { gate.withPermit { song(h) } } }.awaitAll() }.filterNotNull().distinctBy { it.id }
    }

    /** A Spotify song as it plays here: the one kept for it, else found on YouTube Music now (and kept); null: not there. */
    fun song(h: SpotifySearch.Hit): Song? {
        TubeMatches.of(h.title, h.artist)?.let { return of(it) }
        val t = YouTube.find(h.title, h.artist.substringBefore(", "), h.ms) ?: return null
        val m = TubeMatches.Match(t.id, h.title, h.artist, h.album.ifEmpty { t.album }, h.ms.takeIf { it > 0 } ?: t.duration, h.art ?: t.art)
        TubeMatches.found(h.title, h.artist, m)
        return of(m)
    }

    /** A kept match as a song (known to YouTube's side by its id, so it plays at once). */
    fun of(m: TubeMatches.Match): Song = Song(
        id = m.id, path = "", title = m.title, artist = m.artist, album = m.album, albumId = m.id,
        albumArtist = m.artist.substringBefore(", "), duration = m.ms, disc = 1, track = 0, year = 0, format = "youtube", art = m.art,
    ).also(YouTube::remember)
}
