package app.ink.music

import java.util.Base64
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.io.path.createTempDirectory
import kotlin.test.*

class FlacDownloadTest {
    // One second of mono silence, encoded by libFLAC.
    private val audio = Base64.getDecoder().decode("ZkxhQwAAACIQABAAAAALAAANAfQA8AAAH0Ae4Bk2cWCcfWPP6JuSCtMThAAAKCAAAAByZWZlcmVuY2UgbGliRkxBQyAxLjUuMCAyMDI1MDIxMQAAAAD/+MQIAAQAAAD4VP/4dAgBDz+AAAAASPM=")

    @Test fun downloadsOnlyFlac() {
        val dir = createTempDirectory().toFile()
        try {
            val f = dir.resolve("audio")
            f.writeBytes(audio)
            assertTrue(FlacDownload.valid(f, 1000))
            assertFalse(FlacDownload.valid(f, 180000))
            f.writeBytes(audio.copyOf(audio.size - 1))
            assertFalse(FlacDownload.valid(f, 1000))
            f.writeText("ID3 fake")
            assertFalse(FlacDownload.valid(f, 1000))
            val good = dir.resolve("good").apply { writeBytes(audio) }
            val done = CountDownLatch(1)
            val dest = dir.resolve("song.flac")
            FlacDownload.start("song", 1000, dir, listOf({ error("offline") },
                { f.toURI().toString() }, { good.toURI().toString() }),
                { if (it == "Saved to Music") done.countDown() }) {
                it.copyTo(dest)
                true
            }
            assertTrue(done.await(5, TimeUnit.SECONDS))
            assertContentEquals(audio, dest.readBytes())
        } finally { dir.deleteRecursively() }
    }

    @Test fun safeNames() {
        assertEquals("A_B - Title_.flac", FlacDownload.name("A/B", "Title?"))
        assertTrue(FlacDownload.name("", "歌".repeat(300)).toByteArray().size < 255)
    }
}
