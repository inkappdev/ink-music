package app.ink.music

import kotlin.test.*

class ServerCopyTest {
    private data class S(val title: String, val artist: String, val ms: Long)
    private val server = listOf(S("drifting", "Night Tapes", 213000), S("Drifting (Live)", "Night Tapes", 240000), S("Alone", "Other", 1))
    private fun of(title: String, artist: String, ms: Long) = ServerCopy.of(title, artist, ms, server) { Triple(it.title, it.artist, it.ms) }

    @Test fun theSameSongAboutAsLong() {
        assertEquals(server[0], of("drifting", "Night Tapes", 214500))
        assertEquals(server[0], of("Drifting (Official Audio)", "Night Tapes", 213000))
        assertEquals(server[0], of("drifting", "Night Tapes, Someone", 0))
    }

    @Test fun notAnotherTakeOrLength() {
        assertNull(of("drifting", "Night Tapes", 230000))
        assertNull(of("drifting", "Someone Else", 213000))
        assertNull(of("", "Night Tapes", 213000))
        assertEquals(server[1], of("Drifting (Live)", "Night Tapes", 240000))
    }
}
