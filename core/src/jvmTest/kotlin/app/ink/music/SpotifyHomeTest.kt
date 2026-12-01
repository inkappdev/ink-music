package app.ink.music

import org.json.JSONArray
import org.json.JSONObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Spotify's home, what's new and a record's songs, read as its web player's answers have them (2026-11). */
class SpotifyHomeTest {
    private fun artists(vararg names: String) = JSONObject().put("items", JSONArray(names.map { JSONObject().put("profile", JSONObject().put("name", it)) }))
    private fun sources(vararg w: Pair<String, Int>) = JSONArray(w.map { (u, n) -> JSONObject().put("url", u).put("width", n) })
    private fun wrap(type: String, data: JSONObject) = JSONObject().put("content", JSONObject().put("__typename", type).put("data", data))

    private fun playlist(uri: String, name: String, owner: String) = wrap("PlaylistResponseWrapper", JSONObject().put("uri", uri).put("name", name)
        .put("ownerV2", JSONObject().put("data", JSONObject().put("name", owner)))
        .put("images", JSONObject().put("items", JSONArray().put(JSONObject().put("sources", sources("https://i/s" to 60, "https://i/l" to 300))))))
    private fun album(uri: String, name: String, vararg by: String) = wrap("AlbumResponseWrapper", JSONObject().put("uri", uri).put("name", name)
        .put("artists", artists(*by)).put("coverArt", JSONObject().put("sources", sources("https://c/640" to 640))))
    private fun artist(uri: String, name: String) = wrap("ArtistResponseWrapper", JSONObject().put("uri", uri)
        .put("profile", JSONObject().put("name", name)))
    private fun episode() = wrap("EpisodeOrChapterResponseWrapper", JSONObject().put("uri", "spotify:episode:1").put("name", "A Show"))

    private fun section(title: String, vararg items: JSONObject) = JSONObject()
        .put("data", JSONObject().put("__typename", "HomeGenericSectionData").put("title", JSONObject().put("transformedLabel", title)))
        .put("sectionItems", JSONObject().put("items", JSONArray(items.toList())))

    private fun home(vararg sections: JSONObject) = JSONObject().put("data", JSONObject().put("home", JSONObject()
        .put("sectionContainer", JSONObject().put("sections", JSONObject().put("items", JSONArray(sections.toList()))))))

    @Test fun readsHomesSections() {
        val got = SpotifyHome.sectionsOf(home(
            section("Made For You", playlist("spotify:playlist:a", "Daily Mix 1", "Spotify"), playlist("spotify:playlist:b", "Road", "Sam")),
            section("Jump back in", album("spotify:album:c", "The Slow Rush", "Tame Impala"), artist("spotify:artist:d", "M83")),
        ))
        assertEquals(listOf("Made For You", "Jump back in"), got.map { it.title })
        assertEquals(SpotifyHome.Item(SpotifyHome.Kind.PLAYLIST, "spotify:playlist:a", "Daily Mix 1", "playlist", "https://i/l"), got[0].items[0])
        assertEquals("by sam", got[0].items[1].said)
        assertEquals(SpotifyHome.Item(SpotifyHome.Kind.ALBUM, "spotify:album:c", "The Slow Rush", "tame impala", "https://c/640"), got[1].items[0])
        assertEquals(SpotifyHome.Item(SpotifyHome.Kind.ARTIST, "spotify:artist:d", "M83", "artist", null), got[1].items[1])
        assertEquals("c", got[1].items[0].id)
    }

    @Test fun leavesOutShowsAndEmptySections() {
        val got = SpotifyHome.sectionsOf(home(
            section("Your shows", episode()),
            section("", playlist("spotify:playlist:a", "Untitled section", "Spotify")),
            section("Mixed", episode(), playlist("spotify:playlist:a", "Daily Mix 1", "Spotify"), playlist("spotify:playlist:a", "Daily Mix 1", "Spotify")),
        ))
        assertEquals(listOf("Mixed"), got.map { it.title })
        assertEquals(1, got.single().items.size)
    }

    @Test fun readsWhatsNew() {
        val root = JSONObject().put("data", JSONObject().put("whatsNewFeedItems", JSONObject().put("items", JSONArray()
            .put(album("spotify:album:n", "New One", "Wishy", "Someone")).put(episode()))))
        val s = SpotifyHome.releasesOf(root)!!
        assertEquals(listOf("New One"), s.items.map { it.name })
        assertEquals("wishy, someone", s.items.single().said)
        assertNull(SpotifyHome.releasesOf(JSONObject()))
    }

    @Test fun aLiveTakeIsntTheSameLength() {
        // a four-minute song: a few seconds off is it, a nine-minute live take isn't; not known either side, it is
        assertEquals(true, SpotifyLibrary.sameLength(240_000, 236_000))
        assertEquals(true, SpotifyLibrary.sameLength(240_000, 259_000))
        assertEquals(false, SpotifyLibrary.sameLength(240_000, 540_000))
        assertEquals(false, SpotifyLibrary.sameLength(240_000, 190_000))
        // a long one: an eighth of it (twelve minutes: ninety seconds)
        assertEquals(true, SpotifyLibrary.sameLength(720_000, 800_000))
        assertEquals(true, SpotifyLibrary.sameLength(0, 540_000))
        assertEquals(true, SpotifyLibrary.sameLength(240_000, 0))
    }

    @Test fun readsARecordsSongs() {
        fun track(name: String, vararg by: String) = JSONObject().put("track", JSONObject().put("name", name).put("artists", artists(*by)))
        val root = JSONObject().put("data", JSONObject().put("albumUnion", JSONObject().put("tracksV2", JSONObject().put("items", JSONArray()
            .put(track("One More Year", "Tame Impala")).put(track("", "Tame Impala")).put(track("Borderline", "Tame Impala", "Someone"))))))
        assertEquals(listOf(SpotifyLibrary.Said("One More Year", "Tame Impala", "The Slow Rush"), SpotifyLibrary.Said("Borderline", "Tame Impala, Someone", "The Slow Rush")),
            SpotifyHome.albumSongs(root, "The Slow Rush"))
    }
}
