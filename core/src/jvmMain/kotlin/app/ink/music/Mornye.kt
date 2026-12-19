package app.ink.music

import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.net.URLEncoder
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.security.SecureRandom
import kotlin.math.abs

/** A separate download connection to Mornye Python. Never replaces the playback server. */
object Mornye {
    private fun file(dir: File) = File(dir, "mornye-download.json")
    private fun read(dir: File) = runCatching { JSONObject(file(dir).readText()) }.getOrNull()
    fun host(dir: File) = runCatching { read(dir)?.let { URI(base(it.getString("base"))).host } }.getOrNull()
    fun forget(dir: File) = file(dir).delete()

    internal fun base(address: String): String {
        val uri = URI(address.trim().trimEnd('/'))
        require(!uri.host.isNullOrBlank() && uri.userInfo == null && uri.query == null && uri.fragment == null)
        require(uri.scheme == "https" || uri.scheme == "http" && uri.host in setOf("localhost", "127.0.0.1", "[::1]"))
        return uri.toASCIIString()
    }

    private fun hex(bytes: ByteArray) = bytes.joinToString("") { "%02x".format(it.toInt() and 255) }

    fun connect(dir: File, address: String, username: String, password: String): String {
        val url = runCatching { base(address) }.getOrNull() ?: return "use https or a local loopback address"
        if (username.isBlank() || password.isEmpty()) return "enter your subsonic username and password"
        val salt = hex(ByteArray(16).also { SecureRandom().nextBytes(it) })
        val token = hex(MessageDigest.getInstance("MD5").digest((password + salt).toByteArray()))
        val account = JSONObject().put("base", url).put("u", username.trim()).put("s", salt).put("t", token)
        val ping = runCatching { request(account, "ping") }.getOrNull() ?: return "couldn’t reach the subsonic service"
        if (ping.optString("status") != "ok") return "check your subsonic login and server settings"
        if (ping.optString("type") != "mornye") return "this server isn’t Mornye Python"
        return runCatching {
            val tmp = Files.createTempFile(dir.toPath(), "mornye-", ".tmp").toFile()
            try {
                tmp.writeText(account.toString())
                Files.move(tmp.toPath(), file(dir).toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            } finally { tmp.delete() }
            "connected"
        }.getOrDefault("couldn’t save the connection")
    }

    private fun post(account: JSONObject, method: String, args: Map<String, String>): HttpURLConnection {
        val fields = listOf("u", "s", "t").associateWith { account.getString(it) } +
            mapOf("c" to "InkMusic", "v" to "1.16.1", "f" to "json") + args
        val body = fields.entries.joinToString("&") { it.key + "=" + URLEncoder.encode(it.value, "UTF-8") }
        val c = URI(base(account.getString("base")) + "/rest/$method.view").toURL().openConnection() as HttpURLConnection
        try {
            c.instanceFollowRedirects = false
            c.connectTimeout = 8000
            c.readTimeout = if (method == "download") 120000 else 20000
            c.doOutput = true
            c.requestMethod = "POST"
            c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            c.outputStream.use { it.write(body.toByteArray()) }
            return c
        } catch (e: Exception) { c.disconnect(); throw e }
    }

    private fun request(account: JSONObject, method: String, args: Map<String, String> = emptyMap()): JSONObject {
        val c = post(account, method, args)
        try {
            check(c.responseCode == 200)
            val text = StringBuilder()
            c.inputStream.bufferedReader().use { reader ->
                val buf = CharArray(8192)
                while (true) {
                    val n = reader.read(buf)
                    if (n < 0) break
                    check(text.length + n <= 1048576)
                    text.append(buf, 0, n)
                }
            }
            return JSONObject(text.toString()).getJSONObject("subsonic-response")
        } finally { c.disconnect() }
    }

    internal fun pick(songs: JSONArray, track: YourExtensions.Track): String? {
        fun clean(v: String) = v.trim().lowercase().replace(Regex("[,;]\\s*"), ",").replace(Regex("\\s+"), " ")
        if (track.durationMs <= 0 || track.title.isBlank() || track.artist.isBlank()) return null
        return (0 until songs.length()).mapNotNull { songs.optJSONObject(it) }.filter {
            val id = it.optString("id")
            id.isNotBlank() && (id.startsWith("sp-") || it.optString("suffix").equals("flac", true)) &&
                clean(it.optString("artist")) == clean(track.artist) && clean(it.optString("title")) == clean(track.title) &&
                it.optLong("duration") > 0 && abs(it.optLong("duration") * 1000 - track.durationMs) <= 3000
        }.minWithOrNull(compareBy<JSONObject>({ it.optString("id").startsWith("sp-") },
            { clean(it.optString("album")) != clean(track.album) },
            { abs(it.optLong("duration") * 1000 - track.durationMs) }))?.getString("id")
    }

    fun download(dir: File, track: YourExtensions.Track): HttpURLConnection? {
        val account = read(dir) ?: return null
        val response = request(account, "search3", mapOf("query" to "${track.title} ${track.artist}",
            "artistCount" to "0", "albumCount" to "0", "songCount" to "25"))
        val songs = response.optJSONObject("searchResult3")?.optJSONArray("song") ?: return null
        val id = pick(songs, track) ?: return null
        if (read(dir)?.optString("t") != account.getString("t")) return null
        return post(account, "download", mapOf("id" to id))
    }
}
