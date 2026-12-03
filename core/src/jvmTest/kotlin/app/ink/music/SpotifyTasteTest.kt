package app.ink.music

import org.json.JSONArray
import org.json.JSONObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Your Spotify taste for similar: who your liked songs are by, weighed; an artist's "fans also like" read. */
class SpotifyTasteTest {
    @Test fun theMostLikedIsOne() {
        val w = SpotifyTaste.weightsOf(listOf("Wishy", "Wishy", "Wishy", "Wishy", "M83"), emptyList())
        assertEquals(1.0, w.getValue("wishy"), 1e-9)
        // four to one: half as much, not a quarter (the square root)
        assertEquals(0.5, w.getValue("m83"), 0.01)
    }

    @Test fun newerLikesCountMore() {
        val first = SpotifyTaste.weightsOf(listOf("A") + List(498) { "x$it" } + listOf("B"), emptyList())
        assertTrue(first.getValue("a") > first.getValue("b"))
    }

    @Test fun homeArtistsCountAndNamesFold() {
        val w = SpotifyTaste.weightsOf(listOf("The Beths, Someone", "Beths"), listOf("Alvvays"))
        // "The Beths" and "Beths" one artist (the first of several, no "the"); one on your home as a few likes
        assertEquals(setOf("beths", "alvvays"), w.keys)
        assertTrue(w.getValue("alvvays") > 0.5)
    }

    @Test fun nothingLikedIsNoTaste() {
        assertEquals(emptyMap(), SpotifyTaste.weightsOf(emptyList(), emptyList()))
        assertEquals(emptyMap(), SpotifyTaste.weightsOf(listOf("", " "), emptyList()))
    }

    @Test fun readsFansAlsoLike() {
        val root = JSONObject().put("data", JSONObject().put("artistUnion", JSONObject().put("relatedContent", JSONObject()
            .put("relatedArtists", JSONObject().put("items", JSONArray()
                .put(JSONObject().put("profile", JSONObject().put("name", "Alvvays")))
                .put(JSONObject().put("profile", JSONObject().put("name", "")))
                .put(JSONObject().put("profile", JSONObject().put("name", "Snail Mail"))))))))
        assertEquals(listOf("Alvvays", "Snail Mail"), SpotifyTaste.nearOf(root))
        assertEquals(emptyList(), SpotifyTaste.nearOf(JSONObject()))
    }

    @Test fun readsDiscoveredOn() {
        fun list(uri: String, name: String, owner: String) = JSONObject().put("__typename", "PlaylistResponseWrapper").put("data", JSONObject()
            .put("uri", uri).put("name", name).put("ownerV2", JSONObject().put("data", JSONObject().put("name", owner))))
        val root = JSONObject().put("data", JSONObject().put("artistUnion", JSONObject().put("relatedContent", JSONObject()
            .put("discoveredOnV2", JSONObject().put("items", JSONArray()
                .put(list("spotify:playlist:a", "Indie Pop", "Spotify"))
                .put(list("spotify:playlist:a", "Indie Pop", "Spotify"))
                .put(list("spotify:album:b", "Not a list", "x"))
                .put(list("spotify:playlist:c", "Bedroom", "Someone")))))))
        val got = SpotifyTaste.discoveredOf(root)
        assertEquals(listOf("Indie Pop", "Bedroom"), got.map { it.name })
        assertEquals(listOf("playlist", "by someone"), got.map { it.said })
        assertEquals(emptyList(), SpotifyTaste.discoveredOf(JSONObject()))
    }
}
