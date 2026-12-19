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
              report: (String) -> Unit, mornye: (() -> HttpURLConnection?)? = null,
              fallback: List<() -> String?> = emptyList(), destination: String = "Music",
              available: () -> Boolean = { true }, publish: (File) -> Boolean) {
        if (!active.add(name)) return report("Already downloading")
        report("Downloading FLAC")
        worker.execute {
            try {
                if (!available()) {
                    report("Already in $destination")
                    return@execute
                }
                val staged = File.createTempFile("song-", ".part", temp)
                try {
                    val requests = sources.map { source -> { source()?.let(::open) } } +
                        listOfNotNull(mornye) + fallback.map { source -> { source()?.let(::open) } }
                    for (source in requests) {
                        if (!runCatching { fetch(source() ?: return@runCatching false, staged, duration) }.getOrDefault(false)) continue
                        report(if (publish(staged)) "Saved to $destination" else "Already in $destination")
                        return@execute
                    }
                    report("No FLAC available from your sources")
                } finally { staged.delete() }
            } catch (_: Exception) {
                report("Could not save to $destination · check folder access")
            } finally { active.remove(name) }
        }
    }

    private fun open(address: String): java.net.URLConnection {
        val url = URL(address)
        if (url.protocol == "https" && url.host == "assets.blocsonic.com" && url.ref?.startsWith("ink-track=") == true) return BlocSonic.open(url)
        require(url.protocol in listOf("file", "https", "http"))
        if (url.host == "upload.wikimedia.org") return url.openConnection().apply {
            connectTimeout = 15000; readTimeout = 30000
            setRequestProperty("User-Agent", "InkMusic/3 (https://github.com/inkappdev/ink-music)")
        }
        return url.openConnection().apply { connectTimeout = 15000; readTimeout = 30000 }
    }

    private fun fetch(c: java.net.URLConnection, file: File, duration: Long): Boolean {
        try {
            if (c is HttpURLConnection && c.url.host == "archive.org") {
                val native = runCatching { NativeTransfer.fetch(c.url.toString(), file) && valid(file, duration) }
                System.err.println("ink-download: native transfer " + native.fold({ if (it) "saved" else "declined" }, { "failed: ${it.javaClass.simpleName}" }))
                if (native.getOrDefault(false)) return true
            }
            if (c is HttpURLConnection && c.url.host.endsWith(".music.126.net")) c.instanceFollowRedirects = false
            if (c is HttpURLConnection && c.responseCode != 200) return false
            val size = c.contentLengthLong
            if (size > 1073741824L) return false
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
    internal fun valid(file: File, duration: Long): Boolean = try {
        checkStream(file, duration)
    } catch (_: java.io.EOFException) { false }

    private fun checkStream(file: File, duration: Long): Boolean = file.inputStream().buffered().use { input ->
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
        // A transfer can stop exactly after a good frame. Count the samples described by
        // consecutive frame headers as well as checking the CRC of the audio bytes.
        val bytes = ByteArray(65536)
        var sum = 0
        var frames = 0L
        var decoded = 0L
        var carry = 0
        while (true) {
            val n = input.read(bytes, carry, bytes.size - carry)
            val end = carry + maxOf(n, 0)
            // Keep enough lookahead for the longest possible header across reads.
            val limit = if (n < 0) end else maxOf(0, end - 16)
            for (i in 0 until limit) {
                val b = bytes[i].toInt() and 255
                if (sum == 0 && b == 255) {
                    val count = frameSamples(bytes, i, end, frames, decoded)
                    if (count > 0) {
                        decoded += count
                        frames++
                        if (decoded > samples) return false
                    }
                }
                if (frames == 0L) return false
                sum = ((sum shl 8) and 65535) xor crc[(sum ushr 8) xor b]
            }
            if (n < 0) break
            bytes.copyInto(bytes, 0, limit, end)
            carry = end - limit
        }
        sum == 0 && decoded == samples
    }

    private fun frameSamples(bytes: ByteArray, start: Int, end: Int, frame: Long, sample: Long): Int {
        var pos = start
        fun next() = bytes[pos++].toInt() and 255
        if (end - start < 6) return 0
        val sync = (next() shl 8) or next()
        if (sync and 0xfffe != 0xfff8) return 0
        val format = next()
        if (next() and 1 != 0) return 0
        // FLAC uses an extended UTF-8 integer for the frame or absolute sample number.
        val first = next()
        val width = Integer.numberOfLeadingZeros(first.inv() and 255) - 24
        if (width == 1 || width > 7 || pos + width > end) return 0
        var number = (first and (127 shr width)).toLong()
        for (j in 1 until width) {
            val b = next()
            if (b and 192 != 128) return 0
            number = (number shl 6) or (b and 63).toLong()
        }
        if (number != (if (sync == 0xfff8) frame else sample)) return 0
        val count = when (val code = format shr 4) {
            0 -> return 0
            1 -> 192
            in 2..5 -> 576 shl (code - 2)
            6 -> if (pos < end) next() + 1 else return 0
            7 -> if (pos + 1 < end) (next() shl 8) + next() + 1 else return 0
            else -> 256 shl (code - 8)
        }
        pos += when (format and 15) {
            12 -> 1
            13, 14 -> 2
            15 -> return 0
            else -> 0
        }
        if (pos + 3 >= end) return 0
        var header = 0
        for (i in start until pos) {
            header = header xor (bytes[i].toInt() and 255)
            repeat(8) { header = ((header shl 1) xor if (header and 128 != 0) 7 else 0) and 255 }
        }
        return if (header == next()) count else 0
    }
}
