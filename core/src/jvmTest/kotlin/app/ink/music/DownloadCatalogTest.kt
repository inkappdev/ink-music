package app.ink.music

import kotlin.io.path.createTempDirectory
import kotlin.test.*

class DownloadCatalogTest {
    private val track = YourExtensions.Track("First Song", "The Band", "Live 2001-02-03", 123000, "y1")
    private fun item() = JSONObject("""{
        "metadata":{"creator":"The Band","date":"2001-02-03","licenseurl":"https://creativecommons.org/licenses/by/4.0/"},
        "files":[{"name":"01.flac","title":"First Song","length":"123.4"}]
    }""")

    @Test fun catalogsAreOptIn() {
        val dir = createTempDirectory().toFile()
        try {
            val before = ProviderDirectory.sources(dir, track)
            val p = ProviderDirectory.current.value.providers.first()
            p.set(dir, true)
            assertTrue(p.enabled(dir))
            assertTrue(before.isEmpty())
            val queued = ProviderDirectory.sources(dir, track).single()
            p.set(dir, false)
            assertTrue(p.installed(dir))
            assertFalse(p.enabled(dir))
            assertNull(queued())
            p.set(dir, null)
            assertFalse(p.installed(dir))
        } finally { dir.deleteRecursively() }
    }

    @Test fun liveNeedsTheRightShow() {
        val live = DownloadCatalog.LIVE
        assertEquals("01.flac", live.match(item(), track))
        assertNull(live.match(item(), track.copy(album = "Live 2001-02-04")))
        assertNull(live.match(item(), track.copy(durationMs = 119000)))
        assertNull(live.match(item(), track.copy(artist = "Other")))
        assertNull(live.match(item(), track.copy(title = "First Song (Remix)")))
    }

    @Test fun publicFilesOnly() {
        val labels = DownloadCatalog.LABELS
        assertEquals("01.flac", labels.match(item(), track))
        assertNull(labels.match(item().apply { getJSONObject("metadata").remove("licenseurl") }, track))
        assertNull(labels.match(item().apply { getJSONObject("metadata").put("access-restricted-item", true) }, track))
        assertNull(labels.match(item().apply { getJSONArray("files").getJSONObject(0).put("private", true) }, track))
    }

    @Test fun filenamesAsNetlabelsWriteThem() {
        val labels = DownloadCatalog.LABELS
        val forever = YourExtensions.Track("Forever and Ever", "Boogie Belgique", "", 200000, "y")
        assertTrue(labels.stemMatches("Boogie_Belgique_-_01_-_Forever_and_Ever", forever))
        assertTrue(labels.stemMatches("03 Forever and Ever", forever))
        assertTrue(labels.stemMatches("Forever and Ever - Boogie Belgique", forever))
        val brick = YourExtensions.Track("Brick City Love Song", "Riding Alone For Thousands Of Miles", "", 200000, "y")
        assertTrue(labels.stemMatches("RidingAloneForThousandsOfMiles-BrickCityLoveSong", brick))
        assertFalse(labels.stemMatches("Boogie_Belgique_-_02_-_Forever_and_Ever_Remix", forever))
        assertFalse(labels.stemMatches("Boogie_Belgique_-_02_-_Ever", forever))
        val numbers = YourExtensions.Track("1979", "The Band", "", 200000, "y")
        assertTrue(labels.stemMatches("01 1979", numbers))
        assertFalse(labels.stemMatches("01 1980", numbers))
        val file = JSONObject("""{
            "metadata":{"creator":"Boogie Belgique","licenseurl":"https://creativecommons.org/licenses/by-nc/3.0/"},
            "files":[{"name":"Boogie_Belgique_-_01_-_Forever_and_Ever.flac","length":"200.2"}]
        }""")
        assertEquals("Boogie_Belgique_-_01_-_Forever_and_Ever.flac", labels.match(file, forever))
    }

    @Test fun extensionsWorkBeforeOpeningSettings() {
        val dir = createTempDirectory().toFile()
        try {
            dir.resolve("extensions.json").writeText("""[
                {"url":"https://one.invalid","on":true},
                {"url":"https://two.invalid","on":false},
                {"url":"https://three.invalid","on":true}
            ]""")
            val sources = YourExtensions().downloads(dir, track)
            assertEquals(2, sources.size)
            dir.resolve("extensions.json").delete()
            assertTrue(sources.all { it() == null })
        } finally { dir.deleteRecursively() }
    }
}
