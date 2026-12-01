package app.ink.music

import org.json.JSONObject
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * The web player's queries, each by its hash (what Spotify calls a persisted query), for every ask of Spotify's: the
 * library and a playlist (the import), search, a song's canvas, an artist's page (Tours). Spotify changes a hash when
 * it rebuilds its player, and the old one is then turned away ("PersistedQueryNotFound"): the hashes read afresh from
 * the player's own scripts then, all of them at once (the import's too: those were written in alone, 2026-12-01,
 * and an import would've broken at Spotify's next rebuild till ink music's next release), and kept on disk, so the
 * next start begins with them. Meld fetches its from a file of its own online; the player's scripts need no one to keep
 * them up.
 */
object SpotifyQueries {
    // as the web player had them (2026-11-23 to 30): what's asked first, till Spotify says otherwise
    private val written = mapOf(
        "libraryV3" to "973e511ca44261fda7eebac8b653155e7caee3675abb4fb110cc1b8c78b091c3",
        "fetchPlaylist" to "346811f856fb0b7e4f6c59f8ebea78dd081c6e2fb01b77c954b26259d5fc6763",
        "fetchLibraryTracks" to "087278b20b743578a6262c2b0b4bcd20d879c503cc359a2285baf083ef944240",
        "canvas" to "575138ab27cd5c1b3e54da54d0a7cc8d85485402de26340c2145f0f6bb5e7a9f",
        "searchTracks" to "bc1ca2fcd0ba1013a0fc88e6cc4f190af501851e3dafd3e1ef85840297694428",
        "queryArtistOverview" to "eafb1620d783ece118e72fbfede2b0064483e029d3c1aafafa1c2de0e25a89e7",
        // Spotify's home, what's new and a record's songs (SpotifyHome), as Meld had them (2026-11)
        "home" to "23e37f2e58d82d567f27080101d36609009d8c3676457b1086cb0acc55b72a5d",
        "queryWhatsNewFeed" to "3b53dede3c6054e8b7c962dd280eb6761c5d1c82b06b039f4110d76a62b4966b",
        "getAlbum" to "b9bfabef66ed756e5e13f68a942deb60bd4125ec1f1be8cc42769dc0259b4b10",
    )

    /** Read from the player's scripts since (and kept): these win over [written]. */
    private val found = ConcurrentHashMap<String, String>()
    @Volatile private var file: File? = null
    /** When the scripts were last read: not again within minutes for a query they didn't have (it may be gone for good). */
    @Volatile private var readAt = 0L

    /** Where the hashes found are kept (each app its own cache folder); those found before, taken back. */
    @Synchronized fun keepIn(f: File) {
        if (file != null) return
        file = f
        runCatching { JSONObject(f.readText()).let { o -> o.keys().forEach { k -> o.optString(k).takeIf(::isHash)?.let { found[k] = it } } } }
    }

    /** The hash a query's asked with now. */
    fun hash(operation: String): String? = found[operation] ?: written[operation]

    /**
     * One of the web player's queries ([SpotifyCanvas.ask]); its hash read afresh from the player's scripts once
     * Spotify says it's stale, and asked once more with that. Throws as [SpotifyCanvas.ask] does.
     */
    fun ask(operation: String, vars: JSONObject, pass: SpotifyCanvas.Pass): JSONObject {
        val hash = hash(operation) ?: fresh(operation, pass) ?: error("$operation: no hash")
        return runCatching { SpotifyCanvas.ask(operation, hash, vars, pass) }.getOrElse { e ->
            if (!stale(e)) throw e
            val again = fresh(operation, pass)?.takeIf { it != hash } ?: throw e
            SpotifyCanvas.ask(operation, again, vars, pass)
        }
    }

    /** Spotify's word for a hash it no longer knows. */
    fun stale(e: Throwable) = "PersistedQuery" in e.message.orEmpty()

    /**
     * The query's hash as the player's scripts have it now: all the queries they name kept, not just this one (the
     * next stale one's then already known). Null when the scripts don't name it, or were read only minutes ago.
     */
    @Synchronized private fun fresh(operation: String, pass: SpotifyCanvas.Pass): String? {
        // read a moment ago (for another stale query, or by another ask of this one): what that found ([ask] won't
        // take it again if it's the very hash just turned away)
        if (System.currentTimeMillis() - readAt < 10 * 60_000L) return found[operation]
        readAt = System.currentTimeMillis()
        val now = runCatching { fromScripts(pass) }.getOrDefault(emptyMap())
        if (now.isEmpty()) return null
        found.putAll(now)
        file?.let { f -> runCatching { f.parentFile?.mkdirs(); f.writeText(JSONObject(found as Map<*, *>).toString()) } }
        return now[operation]
    }

    /** Every query the web player's scripts name, by name: their hashes. */
    private fun fromScripts(pass: SpotifyCanvas.Pass): Map<String, String> {
        val html = get("https://open.spotify.com/", pass)
        val out = HashMap<String, String>()
        Regex("https://open\\.spotifycdn\\.com/cdn/build/web-player/[A-Za-z0-9._~-]+\\.js").findAll(html).map { it.value }.distinct().take(20)
            .forEach { js ->
                val body = runCatching { get(js, pass) }.getOrNull() ?: return@forEach
                Regex("[\"'](\\w+)[\"']\\s*,\\s*[\"'](?:query|mutation)[\"']\\s*,\\s*[\"']([0-9a-f]{64})[\"']").findAll(body)
                    .forEach { m -> out.putIfAbsent(m.groupValues[1], m.groupValues[2]) }
            }
        return out
    }

    private fun get(url: String, pass: SpotifyCanvas.Pass): String {
        val r = http(url, headers = mapOf("User-Agent" to pass.agent), connectMs = 10_000, readMs = 15_000)
        if (r.code >= 400) error("get: http ${r.code}")
        return r.text
    }

    private fun isHash(s: String) = s.length == 64 && s.all { it in '0'..'9' || it in 'a'..'f' }
}
