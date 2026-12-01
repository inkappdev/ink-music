package app.ink.music

import org.json.JSONObject

/**
 * Find's answer from Spotify (after Meld, 2026-12-01): its search is the cleaner of the two, the release as it came
 * out where YouTube Music mixes in its uploads, live takes and videos. Asked by the web player's own song search
 * (with the passes of a Spotify sign-in, as the import and the canvas are), and each song played from YouTube Music:
 * found there by its title and artist ([TubeMatches] keeps what each was found as, so it's looked for once).
 */
object SpotifySearch {
    /** A song as Spotify has it: its artists as one ("a, b"), its length, its record's cover (the largest), its uri. */
    data class Hit(val title: String, val artist: String, val album: String, val ms: Long, val art: String?, val uri: String)

    /** Spotify's songs for these words, its best first (blocking; throws as [SpotifyCanvas.ask] does). */
    fun songs(term: String, pass: SpotifyCanvas.Pass, max: Int = 10): List<Hit> =
        hits(SpotifyCanvas.searchTracks(term, pass, limit = max))

    /** The songs in an answer of the web player's song search ([SpotifyCanvas.searchTracks]). */
    fun hits(root: JSONObject): List<Hit> {
        val items = root.optJSONObject("data")?.optJSONObject("searchV2")?.optJSONObject("tracksV2")?.optJSONArray("items") ?: return emptyList()
        return (0 until items.length()).mapNotNull { i ->
            val d = items.optJSONObject(i)?.optJSONObject("item")?.optJSONObject("data") ?: return@mapNotNull null
            val uri = d.optString("uri").takeIf { it.startsWith("spotify:track:") } ?: return@mapNotNull null
            val title = d.optString("name").ifBlank { return@mapNotNull null }
            val artists = d.optJSONObject("artists")?.optJSONArray("items")
            val artist = (0 until (artists?.length() ?: 0)).mapNotNull { j -> artists?.optJSONObject(j)?.optJSONObject("profile")?.optString("name")?.takeIf { it.isNotBlank() } }
                .joinToString(", ").ifEmpty { return@mapNotNull null }
            val record = d.optJSONObject("albumOfTrack")
            val sources = record?.optJSONObject("coverArt")?.optJSONArray("sources")
            val art = (0 until (sources?.length() ?: 0)).mapNotNull { j -> sources?.optJSONObject(j) }
                .maxByOrNull { it.optInt("width") }?.optString("url")?.takeIf { it.startsWith("https://") }
            Hit(title, artist, record?.optString("name").orEmpty(), d.optJSONObject("duration")?.optLong("totalMilliseconds") ?: 0L, art, uri)
        }
    }
}
