package app.ink.music

import kotlin.test.*

class MornyeTest {
    private val track = YourExtensions.Track("Rain", "A, B", "Album", 187000L, "local")
    private fun hit(id: String, title: String = "Rain", artist: String = "A;B", duration: Int = 187, suffix: String = "flac") =
        JSONObject().put("id", id).put("artist", artist).put("title", title).put("duration", duration).put("suffix", suffix)

    @Test fun preferTheLibraryBeforeTriggeringAJob() {
        val songs = JSONArray().put(hit("sp-remote")).put(hit("stored", duration = 186))
        assertEquals("stored", Mornye.pick(songs, track))
    }

    @Test fun onDemandWhenOnlyLossyCopyExists() {
        val songs = JSONArray().put(hit("lossy", suffix = "mp3")).put(hit("sp-track", suffix = ""))
        assertEquals("sp-track", Mornye.pick(songs, track))
    }

    @Test fun avoidOtherVersionsAndMissingDurations() {
        val songs = JSONArray().put(hit("live", title = "Rain (Live)")).put(hit("cover", artist = "A"))
            .put(hit("long", duration = 210)).put(hit("unknown", duration = 0))
        assertNull(Mornye.pick(songs, track))
        assertNull(Mornye.pick(JSONArray().put(hit("one")), track.copy(durationMs = 0)))
    }

    @Test fun credentialsStayOutOfAddresses() {
        assertEquals("http://127.0.0.1:8000", Mornye.base("http://127.0.0.1:8000/"))
        assertEquals("https://music.example.org/path", Mornye.base("https://music.example.org/path"))
        assertFails { Mornye.base("https://user:secret@music.example.org") }
        assertFails { Mornye.base("http://music.example.org") }
        assertFails { Mornye.base("https://music.example.org/?token=test") }
    }
}
