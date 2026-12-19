package app.ink.music

import java.io.File
import java.net.URI
import java.net.URLEncoder

/** User-provided direct HTTPS folder. Credentials never belong in the directory. */
object CloudFolder {
    private fun file(dir: File) = File(dir, "flac-folder")
    fun read(dir: File) = runCatching { file(dir).readText() }.getOrNull()
    fun save(dir: File, address: String): Boolean = runCatching {
        val uri = URI(address.trim())
        require(uri.scheme == "https" && !uri.host.isNullOrBlank() && uri.userInfo == null &&
            uri.query == null && uri.fragment == null && uri.port in listOf(-1, 443))
        file(dir).writeText(uri.toASCIIString().trimEnd('/') + "/")
        true
    }.getOrDefault(false)
    fun remove(dir: File) = file(dir).delete()
    fun sources(dir: File, name: String): List<() -> String?> {
        val base = read(dir) ?: return emptyList()
        return listOf({ if (read(dir) != base) null else base + URLEncoder.encode(name, "UTF-8").replace("+", "%20") })
    }
}
