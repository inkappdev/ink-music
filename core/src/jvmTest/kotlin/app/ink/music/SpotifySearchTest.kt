package app.ink.music

import org.json.JSONObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Spotify's search answer read as the web player's song search gives it (its shape as of 2026-11). */
class SpotifySearchTest {
    private fun item(name: String, uri: String, artists: List<String>, album: String?, ms: Long?, covers: List<Pair<String, Int>>) =
        JSONObject().put("item", JSONObject().put("data", JSONObject().put("name", name).put("uri", uri)
            .put("artists", JSONObject().put("items", org.json.JSONArray(artists.map { JSONObject().put("profile", JSONObject().put("name", it)) })))
            .apply { if (album != null) put("albumOfTrack", JSONObject().put("name", album).put("coverArt", JSONObject().put("sources",
                org.json.JSONArray(covers.map { (u, w) -> JSONObject().put("url", u).put("width", w) }))))
            }
            .apply { if (ms != null) put("duration", JSONObject().put("totalMilliseconds", ms)) }))

    private fun answer(vararg items: JSONObject) = JSONObject().put("data", JSONObject().put("searchV2",
        JSONObject().put("tracksV2", JSONObject().put("items", org.json.JSONArray(items.toList())))))

    @Test fun readsASong() {
        val hits = SpotifySearch.hits(answer(item("Lost in Yesterday", "spotify:track:1", listOf("Tame Impala"), "The Slow Rush", 249_000,
            listOf("https://i.scdn.co/64" to 64, "https://i.scdn.co/640" to 640, "https://i.scdn.co/300" to 300))))
        assertEquals(listOf(SpotifySearch.Hit("Lost in Yesterday", "Tame Impala", "The Slow Rush", 249_000, "https://i.scdn.co/640", "spotify:track:1")), hits)
    }

    @Test fun artistsJoined() {
        val h = SpotifySearch.hits(answer(item("Midnight City", "spotify:track:2", listOf("M83", "Anthony Gonzalez"), "Hurry Up", 243_000, emptyList()))).single()
        assertEquals("M83, Anthony Gonzalez", h.artist)
        assertNull(h.art)
    }

    @Test fun leavesOutWhatIsNotASong() {
        val hits = SpotifySearch.hits(answer(
            item("An Episode", "spotify:episode:3", listOf("Someone"), null, 1000, emptyList()),
            item("", "spotify:track:4", listOf("No Name"), null, 1000, emptyList()),
            item("No Artist", "spotify:track:5", emptyList(), null, 1000, emptyList()),
            item("Kept", "spotify:track:6", listOf("Someone"), null, null, emptyList()),
        ))
        assertEquals(listOf("Kept"), hits.map { it.title })
        assertEquals(0L, hits.single().ms)
        assertEquals("", hits.single().album)
    }

    @Test fun noAnswerIsNoSongs() {
        assertEquals(emptyList(), SpotifySearch.hits(JSONObject()))
        assertEquals(emptyList(), SpotifySearch.hits(JSONObject().put("errors", org.json.JSONArray())))
    }
}
