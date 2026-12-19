package app.ink.music

import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import java.security.KeyFactory
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import kotlinx.coroutines.flow.MutableStateFlow

/** Only signed data is updated. The network clients and their behavior ship with the app. */
object ProviderDirectory {
    private const val PUBLIC = "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEcgxdLCr+cokTaItAXaqXzS7LA8Xriq3p+kPhtxpObOiCrGXKBy9BmofVPL0BlFxrOflw4GuMSAAn7VLc6EvxTA=="
    private const val FEED = "https://raw.githubusercontent.com/inkappdev/ink-music-providers/main/v2/directory.json"
    private const val LIMIT = 65536

    data class Provider(val id: String, val name: String, val description: String, val catalog: DownloadCatalog?,
                        val results: Int, val endpoint: String) {
        val host get() = catalog?.host ?: URI(endpoint).host
        // Changing an endpoint requires a fresh install, even when the provider id is unchanged.
        private fun state(dir: File) = File(dir, "downloads-$id")
        fun installed(dir: File): Boolean = runCatching {
            val f = state(dir)
            f.isFile && f.readText().removePrefix("paused:") == endpoint
        }.getOrDefault(false)
        fun enabled(dir: File) = runCatching { state(dir).readText() == endpoint }.getOrDefault(false)
        fun set(dir: File, on: Boolean?) {
            if (on == null) state(dir).delete()
            else state(dir).writeText(if (on) endpoint else "paused:$endpoint")
        }
    }
    data class Release(val version: Int, val providers: List<Provider>)
    private val bundled by lazy {
        val text = checkNotNull(javaClass.getResourceAsStream("/ink-providers.json")).bufferedReader().use { it.readText() }
        verify(text)
    }
    val current by lazy { MutableStateFlow(bundled) }
    private val resolver = YourExtensions()
    private fun cache(dir: File) = File(dir, "providers-signed.json")
    fun auto(dir: File) = File(dir, "download-on-love")
    fun updates(dir: File) = File(dir, "provider-updates")

    internal fun verify(text: String): Release {
        require(text.length <= LIMIT)
        val envelope = JSONObject(text)
        val decoder = Base64.getDecoder()
        val bytes = decoder.decode(envelope.getString("payload"))
        val key = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(decoder.decode(PUBLIC)))
        val verifier = Signature.getInstance("SHA256withECDSA")
        verifier.initVerify(key)
        verifier.update(bytes)
        require(verifier.verify(decoder.decode(envelope.getString("signature"))))
        return parse(String(bytes, Charsets.UTF_8))
    }

    internal fun parse(json: String): Release {
        val data = JSONObject(json)
        require(data.getInt("schema") == 1)
        val version = data.getInt("version").also { require(it > 0) }
        val items = data.getJSONArray("providers")
        require(items.length() <= 40)
        val providers = (0 until items.length()).map { i ->
            val row = items.getJSONObject(i)
            val id = row.getString("id")
            require(id.matches(Regex("[a-z][a-z0-9-]{0,39}")))
            val adapter = row.getString("adapter")
            val catalog = DownloadCatalog.entries.firstOrNull { it.collection == adapter }
            val endpoint = row.optString("endpoint")
            if (catalog == null) {
                require(adapter == "echo" && id.startsWith("echo-"))
                val u = URI(endpoint)
                require(u.scheme == "https" && !u.host.isNullOrBlank() && u.userInfo == null &&
                    u.query == null && u.fragment == null && u.port in listOf(-1, 443))
            } else require(id == adapter && endpoint.isEmpty())
            val name = row.getString("name")
            val detail = row.getString("description")
            require(name.length in 1..48 && detail.length in 1..120 && (name + detail).none { it.isISOControl() })
            Provider(id, name, detail, catalog, row.optInt("results", 3).also { require(it in 1..5) }, endpoint)
        }
        require(providers.distinctBy { it.id }.size == providers.size)
        return Release(version, providers)
    }

    @Synchronized internal fun install(dir: File, text: String): Boolean {
        val next = verify(text)
        if (next.version <= current.value.version) return false
        val tmp = File.createTempFile("providers", ".tmp", dir)
        try {
            tmp.writeText(text)
            Files.move(tmp.toPath(), cache(dir).toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
            current.value = next
        } finally { tmp.delete() }
        return true
    }

    fun start(dir: File, local: Boolean) {
        val saved = cache(dir)
        if (saved.isFile && saved.length() <= LIMIT) runCatching {
            val release = verify(saved.readText())
            if (release.version > current.value.version) current.value = release
        }
        if (!local && updates(dir).exists() && System.currentTimeMillis() - File(dir, "providers-checked").lastModified() > 86400000L)
            Thread({ refresh(dir) }, "provider updates").apply { isDaemon = true }.start()
    }

    fun refresh(dir: File): String = refresh(dir, URL(FEED))

    internal fun refresh(dir: File, feed: URL): String = runCatching {
        val c = feed.openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 6000
            c.readTimeout = 8000
            c.instanceFollowRedirects = false
            if (c.responseCode == 404) return "github feed unavailable · using directory v${current.value.version}"
            check(c.responseCode == 200)
            val bytes = ByteArray(LIMIT + 1)
            var size = 0
            c.inputStream.use { input ->
                while (size <= LIMIT) {
                    val n = input.read(bytes, size, bytes.size - size)
                    if (n < 0) break
                    size += n
                }
            }
            require(size <= LIMIT)
            val updated = install(dir, String(bytes, 0, size, Charsets.UTF_8))
            if (updated) "updated to directory v${current.value.version}" else "no newer directory on github"
        } finally {
            c.disconnect()
            File(dir, "providers-checked").writeText("")
        }
    }.getOrDefault("update failed · kept the current directory")

    fun sources(dir: File, track: YourExtensions.Track): List<() -> String?> =
        // Check consent both when queued and when the worker reaches this provider.
        current.value.providers.filter { it.enabled(dir) }.map { provider ->
            {
                when {
                    !provider.enabled(dir) || provider !in current.value.providers -> null
                    provider.catalog != null -> provider.catalog.find(track, provider.results)
                    else -> resolver.directoryDownload(provider.endpoint, track)
                }
            }
        }
}
