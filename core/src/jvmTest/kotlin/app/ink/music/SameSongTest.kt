package app.ink.music

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

/** A song kept once wherever it's from (LoveKeeping.key, .together). */
class SameSongTest {
    private fun k(t: String, a: String) = LoveKeeping.key(t, a)

    @Test fun theSameWhereverFrom() {
        assertEquals(k("After the Rain", "Overmono"), k("after the rain", "overmono"))
        assertEquals(k("Galvarino", "Ciarán"), k("GALVARINO", "Ciarán, someone"))
        assertEquals(k("Easy Rider", "untitled (halo)"), k("easy rider", "untitled (halo)"))
        assertEquals(k("Broken Chair (feat. X)", "Rachel Chinouriri"), k("Broken chair", "Rachel Chinouriri & X"))
        assertEquals(k("Trillions [2024 Remaster]", "DIIV"), k("Trillions", "DIIV"))
        // as YouTube's videos name them (2026-12-18, the phone's kept)
        assertEquals(k("In Mind (Single Version - Official Audio)", "Slowdive"), k("In Mind - Single Version", "Slowdive"))
        assertEquals(k("untitled (halo) - sex (official)", "untitled (halo)"), k("sex", "untitled (halo)"))
        assertEquals(k("Easy Rider (Official)", "untitled (halo)"), k("easy rider", "untitled (halo)"))
    }

    @Test fun anotherTakeIsAnotherSong() {
        assertNotEquals(k("After the Rain (Four Tet Remix)", "Overmono"), k("After the Rain", "Overmono"))
        assertNotEquals(k("Trillions (Live)", "DIIV"), k("Trillions", "DIIV"))
        assertNotEquals(k("Look Out For Me: Four Tet Version", "Turnstile"), k("Look Out For Me", "Turnstile"))
        assertNotEquals(k("Trillions", "DIIV"), k("Trillions", "Someone Else"))
    }

    @Test fun playsCountedTogether() {
        val key = k("After the Rain", "Overmono")
        val heard = List(5) { Triple("yTube", key, it.toLong()) } + List(2) { Triple("nServer", key, 10L + it) } + Triple("yOther", "x/y", 20L)
        // the server's copy named: all seven its
        val withServer = LoveKeeping.together(heard) { if (it == key) "nServer" else null }
        assertEquals(7, withServer.count { it.first == "nServer" })
        assertEquals("yOther", withServer.last().first)
        // none named: the id heard most
        assertEquals(7, LoveKeeping.together(heard) { null }.count { it.first == "yTube" })
        assertEquals(listOf("nServer"), LoveKeeping.mostPlayed(withServer.filter { it.first != "yOther" }, 100L, n = 5))
    }
}
