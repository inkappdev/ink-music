package app.ink.music

import kotlin.io.path.createTempDirectory
import kotlin.test.*

class SyncedLikesTest {
    @Test fun onlyNewRemoteLikesOnce() {
        val dir = createTempDirectory().toFile()
        try {
            fun sync(vararg ids: String, account: String = "me", local: Set<String> = emptySet()) =
                SyncedLikes.additions(dir, account, local, ids.toList())
            assertTrue(sync("old").isEmpty())
            SyncedLikes.set(dir, true)
            assertTrue(sync("old", "older").isEmpty())
            assertTrue(sync().isEmpty())
            assertEquals(setOf("remote"), sync("local", "remote", "old", "older", local = setOf("local")))
            assertTrue(sync("local", "remote", "old", "older").isEmpty())
            assertTrue(sync("remote", "old", "older", "older-page").isEmpty())
            assertTrue(sync("different", "remote", account = "other").isEmpty())
            assertTrue(sync("unrelated", account = "other").isEmpty())
            SyncedLikes.set(dir, false)
            assertFalse(SyncedLikes.enabled(dir))
            SyncedLikes.set(dir, true)
            assertTrue(sync("missed", "unrelated", account = "other").isEmpty())
        } finally { dir.deleteRecursively() }
    }

    @Test fun emptyFirstResponseDoesNotBackfillOnRecovery() {
        val dir = createTempDirectory().toFile()
        try {
            SyncedLikes.set(dir, true)
            fun sync(vararg ids: String) = SyncedLikes.additions(dir, "me", emptySet(), ids.toList())
            assertTrue(sync().isEmpty())
            assertTrue(sync("old", "older").isEmpty())
            assertEquals(setOf("new"), sync("new", "old", "older"))
        } finally { dir.deleteRecursively() }
    }

    @Test fun emptyAccountCanGetItsFirstLike() {
        val dir = createTempDirectory().toFile()
        try {
            SyncedLikes.set(dir, true)
            assertTrue(SyncedLikes.additions(dir, "me", emptySet(), emptyList()).isEmpty())
            assertEquals(setOf("first"), SyncedLikes.additions(dir, "me", emptySet(), listOf("first")))
        } finally { dir.deleteRecursively() }
    }
}
