package app.ink.music

import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.io.path.createTempDirectory
import kotlin.test.*

class DirectoryV2Test {
    private val track = YourExtensions.Track("A Song", "The Band", "First Album", 10000, "")

    @Test fun zipMatchesExactlyOneSong() {
        fun archive(vararg tracks: String): ByteArray {
            val out = ByteArrayOutputStream()
            ZipOutputStream(out).use { zip ->
                tracks.forEach {
                    zip.putNextEntry(ZipEntry("2026 - The Band - First Album/$it.flac"))
                    zip.write(1)
                    zip.closeEntry()
                }
            }
            return out.toByteArray()
        }
        val one = archive("01 - A Song")
        assertEquals(0L, BlocSonic.offset(one, track))
        assertNull(BlocSonic.offset(one, track.copy(artist = "Someone Else")))
        assertNull(BlocSonic.offset(archive("01 - A Song", "02 - A Song"), track))
        assertNull(BlocSonic.offset(one.copyOf(20), track))
    }

    @Test fun commonsRequiresPublicDomainAndDuration() {
        val url = "https://upload.wikimedia.org/wikipedia/commons/a/ab/Song.flac"
        val page = JSONObject("""{"title":"File:The Band - A Song.flac","imageinfo":[{
            "url":"$url?utm_source=example","metadata":[{"name":"playtime_seconds","value":10}],
            "extmetadata":{"License":{"value":"pd"},"Copyrighted":{"value":"False"}}}]}""")
        val source = DownloadCatalog.COMMONS
        assertEquals(url, source.commons(page, track))
        assertNull(source.commons(page, track.copy(durationMs = 30000)))
        page.getJSONArray("imageinfo").getJSONObject(0).remove("extmetadata")
        assertNull(source.commons(page, track))
    }

    @Test fun folderIsPrivateAndDisconnectCancelsQueuedLookup() {
        val dir = createTempDirectory().toFile()
        try {
            assertFalse(CloudFolder.save(dir, "https://user:pass@example.org/"))
            assertFalse(CloudFolder.save(dir, "https://example.org/?token=secret"))
            assertTrue(CloudFolder.save(dir, "https://example.org/Music"))
            val request = CloudFolder.sources(dir, "A #1.flac").single()
            assertEquals("https://example.org/Music/A%20%231.flac", request())
            CloudFolder.remove(dir)
            assertNull(request())
        } finally { dir.deleteRecursively() }
    }

    @Test fun echoSelectsLosslessWithoutChangingPlayback() {
        val kind = YourExtensions.Kind(true, "low", options = listOf("low", "FLAC"), downloadsAllowed = true)
        assertEquals("FLAC", kind.forDownload().quality)
        assertEquals("low", kind.quality)
    }
}
