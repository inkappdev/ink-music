package app.ink.music

import java.net.HttpURLConnection
import java.net.URL
import java.net.URLConnection
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipInputStream

/** Read the ZIP directory first, then request just one track. Never unpack paths to disk. */
internal object BlocSonic {
    private val asset = Regex("""href="(https://assets\.blocsonic\.com/releases/[a-zA-Z0-9/_-]+_FLAC\.zip)"""")
    private fun slug(s: String) = s.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-')
    private fun request(url: String, range: String? = null): HttpURLConnection {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 6000
        c.readTimeout = 20000
        c.setRequestProperty("Accept-Encoding", "identity")
        if (range != null) c.setRequestProperty("Range", "bytes=$range")
        return c
    }

    private fun read(url: String, range: String?, limit: Int): ByteArray {
        val c = request(url, range)
        try {
            check(c.responseCode == if (range == null) 200 else 206)
            val out = java.io.ByteArrayOutputStream()
            c.inputStream.use { input ->
                val buf = ByteArray(8192)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    check(out.size() + n <= limit)
                    out.write(buf, 0, n)
                }
            }
            return out.toByteArray()
        } finally { c.disconnect() }
    }

    fun find(t: YourExtensions.Track): String? {
        val artist = slug(t.artist)
        val album = slug(t.album)
        if (artist.isEmpty() || album.isEmpty() || slug(t.title).isEmpty()) return null
        val page = read("https://blocsonic.com/releases/$artist/$album/", null, 4000000).decodeToString()
        if ("creativecommons.org/licenses/" !in page) return null
        val url = asset.find(page)?.groupValues?.get(1) ?: return null
        val offset = offset(read(url, "-65536", 65536), t) ?: return null
        return "$url#ink-track=$offset"
    }

    internal fun offset(tail: ByteArray, t: YourExtensions.Track): Long? {
        val b = ByteBuffer.wrap(tail).order(ByteOrder.LITTLE_ENDIAN)
        fun short(i: Int) = b.getShort(i).toInt() and 65535
        val end = (tail.size - 22 downTo 0).firstOrNull { b.getInt(it) == 0x06054b50 } ?: return null
        var pos = end - b.getInt(end + 12)
        var found: Long? = null
        repeat(short(end + 10)) {
            if (pos < 0 || pos + 46 > end || b.getInt(pos) != 0x02014b50) return null
            val len = short(pos + 28)
            if (pos + 46 + len > end) return null
            val path = String(tail, pos + 46, len, Charsets.UTF_8)
            val name = path.substringAfterLast('/')
            val song = name.dropLast(5).replaceFirst(Regex("^\\d+\\s*-\\s*"), "")
            if (name.endsWith(".flac", true) && slug(song) == slug(t.title) &&
                path.split('/').any { slug(it).replaceFirst(Regex("^[0-9]{4}-"), "") == slug(t.artist + " " + t.album) }) {
                if (found != null || b.getInt(pos + 24) !in 1..1073741824) return null
                found = b.getInt(pos + 42).toLong() and 0xffffffffL
            }
            pos += 46 + len + short(pos + 30) + short(pos + 32)
        }
        return found
    }

    fun open(url: URL): URLConnection = object : URLConnection(url) {
        override fun connect() {}
        override fun getContentLengthLong() = -1L
        override fun getInputStream(): java.io.InputStream {
            val start = url.ref.removePrefix("ink-track=").toLong()
            val c = request(url.toString().substringBefore('#'), "$start-")
            try {
                check(c.responseCode == 206 && c.getHeaderField("Content-Range").startsWith("bytes $start-"))
                val zip = object : ZipInputStream(c.inputStream.buffered()) {
                    override fun close() { try { super.close() } finally { c.disconnect() } }
                }
                check(zip.nextEntry?.name?.endsWith(".flac", true) == true)
                return zip
            } catch (e: Exception) { c.disconnect(); throw e }
        }
    }
}
