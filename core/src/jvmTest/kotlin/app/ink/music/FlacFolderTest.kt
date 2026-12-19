package app.ink.music

import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import kotlin.io.path.createTempDirectory
import kotlin.test.*

class FlacFolderTest {
    @Test fun persistsChoiceAndNeverOverwrites() {
        val home = createTempDirectory().toFile()
        try {
            val music = home.resolve("Navidrome Incoming").apply { mkdir() }
            val staged = home.resolve("source").apply { writeText("first") }
            FlacFolder.choose(home, music)
            val target = FlacFolder.load(home)
            assertEquals(music.canonicalFile, target.folder)
            assertTrue(target.publish("song.flac", staged))
            staged.writeText("second")
            assertFalse(target.publish("song.flac", staged))
            assertEquals("first", music.resolve("song.flac").readText())
            assertEquals(1, music.list()!!.size)
            assertFalse(FlacFolder.choose(home, null).custom)
            assertTrue(music.resolve("song.flac").exists())
        } finally { home.deleteRecursively() }
    }

    @Test fun disconnectedOrReplacedShareStopsBeforeProviderLookup() {
        val home = createTempDirectory().toFile()
        try {
            val share = home.resolve("share").apply { mkdir() }
            val target = FlacFolder.choose(home, share)
            assertTrue(share.delete())
            val result = CompletableFuture<String>()
            var searched = false
            FlacDownload.start("absent.flac", 1000, home, listOf({ searched = true; null }),
                { if (it != "Downloading FLAC") result.complete(it) }, destination = target.label,
                available = { target.available("absent.flac") }) { error("missing destination") }
            assertTrue(result.get(5, TimeUnit.SECONDS).contains("check folder access"))
            assertFalse(searched)
            assertFalse(share.exists())
            share.mkdir()
            val settings = home.resolve("flac-destination.json")
            settings.writeText(JSONObject(settings.readText()).put("store", "offline").toString())
            assertFails { FlacFolder.load(home).available("song.flac") }
        } finally { home.deleteRecursively() }
    }
}
