package app.ink.music

import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import kotlin.test.*

class EchoDownloadTest {
    @Test fun titleOnlyRetryKeepsOriginalArtistAndDurationChecks() {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val base = "http://127.0.0.1:${server.address.port}"
        val queries = java.util.concurrent.CopyOnWriteArrayList<String>()
        server.createContext("/search") { e ->
            e.use {
                val query = e.requestURI.query.substringBefore('&')
                queries.add(query)
                val result = if (query == "q=Song") """{"tracks":[
                    {"id":"1","title":"Song","artist":"Cover","duration":150,"directUrl":"$base/wrong"},
                    {"id":"2","title":"Song","artist":"Artist","duration":100,"directUrl":"$base/wrong"},
                    {"id":"3","title":"Song","artist":"Artist","duration":150,"directUrl":"$base/right"}]}"""
                    else """{"tracks":[]}"""
                val bytes = result.toByteArray()
                e.sendResponseHeaders(200, bytes.size.toLong())
                e.responseBody.write(bytes)
            }
        }
        server.createContext("/right") { e ->
            e.use {
                e.responseHeaders.add("Content-Type", "audio/flac")
                e.sendResponseHeaders(206, 1)
                e.responseBody.write(1)
            }
        }
        server.start()
        try {
            val track = YourExtensions.Track("Song", "Artist, Guest", "", 150000, "")
            val kind = YourExtensions.Kind(true, "lossless", downloadsAllowed = true)
            assertEquals("$base/right", YourExtensions.searchProbe(base, kind, track, download = true).stream)
            assertEquals(listOf("q=Song Artist", "q=Song"), queries.toList())
            queries.clear()
            assertNull(YourExtensions.searchProbe(base, kind, track).stream)
            assertEquals(listOf("q=Song Artist, Guest"), queries.toList())
        } finally { server.stop(0) }
    }
}
