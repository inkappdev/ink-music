package app.ink.music

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Playlists and shelves pinned or hidden, carried between two devices: each part the one changed last. */
class ArrangedTest {
    private fun fresh() = java.nio.file.Files.createTempDirectory("arranged").toFile().also { Arranged.dir = it }

    @Test fun pinsAndHidesKeepTheirOrderAndUndoEachOther() {
        fresh()
        Arranged.pinList("mine:here:1", true); Arranged.pinList("loved", true)
        assertEquals(listOf("mine:here:1", "loved"), Arranged.lists())
        Arranged.pinShelf("monday", true); Arranged.hideShelf("monday", true)
        assertEquals(emptyList(), Arranged.shelvesPinned())
        assertEquals(setOf("monday"), Arranged.shelvesHidden())
        Arranged.pinShelf("monday", true)
        assertEquals(listOf("monday"), Arranged.shelvesPinned())
        assertEquals(emptySet(), Arranged.shelvesHidden())
    }

    @Test fun theLaterPartWinsEachOnItsOwn() {
        fresh()
        Arranged.pinList("loved", true)
        Thread.sleep(5)
        val phone = JSONObject(Arranged.syncPart()!!.toString())
        Thread.sleep(5)
        Arranged.hideShelf("nts", true)
        // theirs: lists changed later, shelves earlier
        phone.put("lists", JSONObject().put("pinned", JSONArray(listOf("tube:abc"))).put("at", nowMs() + 1_000))
        phone.put("shelves", JSONObject().put("pinned", JSONArray(listOf("friday"))).put("hidden", JSONArray()).put("at", 1L))
        var told = 0
        Arranged.onChange { told++ }
        assertTrue(Arranged.takeSync(phone))
        assertEquals(listOf("tube:abc"), Arranged.lists())
        assertEquals(setOf("nts"), Arranged.shelvesHidden())
        assertTrue(told > 0)
        assertFalse(Arranged.takeSync(phone))
    }
}
