package app.ink.music

import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import kotlin.math.abs

/** A permanent copy, independent of the offline cache and the heart. */
object FlacDownload {
    private val active = ConcurrentHashMap.newKeySet<String>()
    private val worker = Executors.newSingleThreadExecutor { Thread(it, "flac download").apply { isDaemon = true } }

    fun name(artist: String, title: String): String {
        val stem = listOf(artist, title).filter { it.isNotBlank() }.joinToString(" - ")
            .map { if (it.code < 32 || it in "/\\:*?\"<>|") '_' else it }.joinToString("")
            .trim(' ', '.').ifEmpty { "Song" }
        return stem.toByteArray().take(220).toByteArray().decodeToString().trimEnd('\uFFFD') + ".flac"
    }

    fun start(name: String, duration: Long, temp: File, sources: List<() -> String?>,
              report: (String) -> Unit, publish: (File) -> Boolean) {
        if (!active.add(name)) return report("Already downloading")
        report("Downloading FLAC")
        worker.execute {
            try {
                val staged = File.createTempFile("song-", ".part", temp)
                try {
                    for (source in sources) {
                        if (!runCatching { fetch(source() ?: return@runCatching false, staged, duration) }.getOrDefault(false)) continue
                        report(if (publish(staged)) "Saved to Music" else "Already in Music")
                        return@execute
                    }
                    report("No FLAC available from your sources")
                } finally { staged.delete() }
            } catch (_: Exception) {
                report("Could not save to Music")
            } finally { active.remove(name) }
        }
    }

    private fun fetch(address: String, file: File, duration: Long): Boolean {
        val url = URL(address)
        require(url.protocol in listOf("file", "https", "http"))
        val c = url.openConnection().apply { connectTimeout = 15000; readTimeout = 30000 }
        try {
            if (c is HttpURLConnection && c.responseCode != 200) return false
            val size = c.contentLengthLong
            c.getInputStream().buffered().use { input ->
                file.outputStream().buffered().use { out ->
                    val buf = ByteArray(65536)
                    var total = 0L
                    while (true) {
                        val count = input.read(buf)
                        if (count < 0) break
                        total += count
                        require(total <= 1024L * 1024 * 1024)
                        out.write(buf, 0, count)
                    }
                    if (size >= 0 && total != size) return false
                }
            }
            return valid(file, duration)
        } finally { (c as? HttpURLConnection)?.disconnect() }
    }

    private val crc = IntArray(256) { value ->
        var n = value shl 8
        repeat(8) { n = (n shl 1) xor if (n and 32768 != 0) 0x8005 else 0 }
        n and 65535
    }

    // STREAMINFO holds the sample count. Each complete frame including its CRC16 has zero remainder.
    internal fun valid(file: File, duration: Long): Boolean = file.inputStream().buffered().use { input ->
        val data = java.io.DataInputStream(input)
        if (data.readInt() != 0x664c6143) return false
        var block = data.readInt()
        if (block and Int.MAX_VALUE != 34) return false
        data.readFully(ByteArray(10))
        val info = data.readLong()
        val rate = info ushr 44
        val samples = info and 0xfffffffffL
        if (rate == 0L || samples == 0L || duration > 0 && abs(samples * 1000 / rate - duration) > 5000) return false
        data.readFully(ByteArray(16))
        while (block >= 0) {
            block = data.readInt()
            val size = block and 0xffffff
            if (data.skipBytes(size) != size) return false
        }
        input.mark(2)
        if (data.readUnsignedShort() and 0xfffe != 0xfff8) return false
        input.reset()
        val bytes = ByteArray(65536)
        var sum = 0
        while (true) {
            val n = input.read(bytes)
            if (n < 0) break
            for (i in 0 until n) sum = ((sum shl 8) and 65535) xor crc[(sum ushr 8) xor (bytes[i].toInt() and 255)]
        }
        sum == 0
    }
}
