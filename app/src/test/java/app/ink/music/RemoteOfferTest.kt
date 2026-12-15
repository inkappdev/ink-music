package app.ink.music

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RemoteOfferTest {
    private val remote = Everywhere.Remote("desk", "Computer", "", true, emptyList(), 0, 0, 0, playing = true)
    private val paused = Now(null, "", "", "", 0, 0, 0, playing = false, moving = false, index = 0, count = 1)

    @Test fun liveBarReplacesOnlyItsOwnOffer() {
        assertTrue(remote.replacesOffer("desk", null, false))
        assertFalse(remote.replacesOffer("tv", null, false))
        assertFalse(remote.replacesOffer("", null, false))
        assertFalse(remote.replacesOffer("desk", null, true))
    }

    @Test fun pausedHereTakesPrecedenceOverPausedThere() {
        val idle = remote.copy(playing = false)
        assertFalse(idle.replacesOffer("desk", paused, false))
        assertTrue(idle.replacesOffer("desk", paused.copy(stopped = true), false))
        assertTrue(remote.replacesOffer("desk", paused, false))
        assertFalse(remote.showsInBar(paused.copy(playing = true), false))
    }
}
