package app.ink.music

import kotlin.io.path.createTempDirectory
import kotlin.test.*

class ProviderDirectoryTest {
    private val bundled = checkNotNull(javaClass.getResourceAsStream("/ink-providers.json")).bufferedReader().use { it.readText() }

    @Test fun signedBundleRejectsTamperingAndReplay() {
        val dir = createTempDirectory().toFile()
        try {
            assertTrue(ProviderDirectory.verify(bundled).providers.size >= 2)
            assertFalse(ProviderDirectory.install(dir, bundled))
            val forged = JSONObject(bundled).put("payload", "e30=").toString()
            assertFails { ProviderDirectory.install(dir, forged) }
            assertFalse(dir.resolve("providers-signed.json").exists())
        } finally { dir.deleteRecursively() }
    }

    @Test fun checksSignedFeedAndKeepsWorkingCopyOnFailure() {
        val dir = createTempDirectory().toFile()
        val state = ProviderDirectory.current
        val original = state.value
        val server = com.sun.net.httpserver.HttpServer.create(java.net.InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { request ->
            request.use {
                val path = it.requestURI.path
                val bytes = when (path) {
                    "/tampered" -> JSONObject(bundled).put("payload", "e30=").toString()
                    "/oversize" -> "x".repeat(65537)
                    else -> bundled
                }.toByteArray()
                it.sendResponseHeaders(if (path == "/missing") 404 else 200, bytes.size.toLong())
                runCatching { it.responseBody.write(bytes) }
            }
        }
        server.start()
        fun checkFeed(path: String) = ProviderDirectory.refresh(dir, java.net.URL("http://127.0.0.1:${server.address.port}/$path"))
        try {
            state.value = ProviderDirectory.Release(0, emptyList())
            assertTrue(checkFeed("directory.json").startsWith("updated to"))
            assertEquals(original, state.value)
            assertTrue(checkFeed("directory.json").startsWith("no newer"))
            assertTrue(checkFeed("missing").contains("using directory v${original.version}"))
            for (path in listOf("tampered", "oversize")) {
                assertTrue(checkFeed(path).startsWith("update failed"))
                assertEquals(original, state.value)
                assertEquals(bundled, dir.resolve("providers-signed.json").readText())
            }
            assertTrue(dir.resolve("providers-checked").isFile)
        } finally {
            server.stop(0)
            state.value = original
            dir.deleteRecursively()
        }
    }

    @Test fun installsAndRestoresANewerSignedRelease() {
        val dir = createTempDirectory().toFile()
        val state = ProviderDirectory.current
        val original = state.value
        val older = ProviderDirectory.Release(0, emptyList())
        try {
            state.value = older
            assertTrue(ProviderDirectory.install(dir, bundled))
            assertEquals(original, state.value)
            state.value = older
            ProviderDirectory.start(dir, local = true)
            assertEquals(original, state.value)
            assertFalse(ProviderDirectory.install(dir, bundled))
        } finally {
            state.value = original
            dir.deleteRecursively()
        }
    }

    private fun parse(endpoint: String, adapter: String = "echo", id: String = "echo-example") =
        ProviderDirectory.parse("""{"version":2,"schema":1,"providers":[{"adapter":"$adapter","id":"$id",
            "name":"Example","description":"A catalog","endpoint":"$endpoint"}]}""").providers.single()

    @Test fun onlySupportedAdaptersAndHttps() {
        assertFails { parse("http://example.org") }
        assertFails { parse("https://token@example.org") }
        assertFails { parse("https://example.org", "script") }
        assertFails { parse("https://example.org", id = "../escape") }
    }

    @Test fun consentIsBoundToTheEndpoint() {
        val dir = createTempDirectory().toFile()
        try {
            val one = parse("https://one.example.org")
            one.set(dir, true)
            assertTrue(one.enabled(dir))
            assertFalse(parse("https://two.example.org").installed(dir))
        } finally { dir.deleteRecursively() }
    }

    @Test fun explicitPermission() {
        fun permission(value: String) = YourExtensions.kindIn("""{"resources":["search","stream"],"allowDownloads":$value}""").downloadsAllowed
        assertEquals(true, permission("true"))
        assertEquals(true, permission("1"))
        assertEquals(false, permission("0"))
        assertEquals(false, permission("false"))
        assertNull(YourExtensions.kindIn("""{"resources":["search","stream"]}""").downloadsAllowed)
    }
}
