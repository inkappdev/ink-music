package app.ink.music

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer
import java.util.concurrent.ConcurrentHashMap

/**
 * A YouTube song as a plain MP4 file, for a DLNA receiver (2026-10-30): YouTube's audio is fragmented MP4, a
 * stream with no length or index at its head, and a Denon given it couldn't seek, never knew the song's length, said
 * "transitioning" all through it, raced through its start, and, given it as next, opened it minutes early and found it
 * gone when it got there. Here: the whole stream fetched at once, its audio put in a plain MP4 as it is (Android's own
 * extractor and muxer; nothing re-encoded), kept in the cache (the last dozen), served from the phone ([Serve]). Made
 * the first time it's asked for (the next song's while this one plays: [prepare]); asked twice at once, made once.
 */
object Plain {
    private val making = ConcurrentHashMap<String, Any>()

    /** A lossless file an extension had for a song, kept for a receiver that plays lossless: what it is, and how to say it. */
    class Found(val file: File, val mime: String, val label: String)
    private val found = ConcurrentHashMap<String, Found>()
    private val tried = ConcurrentHashMap.newKeySet<String>()

    /** The lossless file found for a YouTube song (by its video id), if one was and it's still kept. */
    fun cached(video: String): Found? = found[video]?.takeIf { it.file.length() > 0 }

    /** Whether looking for a lossless file for this song hasn't been done yet. */
    fun untried(s: Song) = s.tube && Extensions.available && s.id.removePrefix("y") !in tried

    /**
     * What a file is, if it's lossless: FLAC (said with its bits and kHz, "flac 24/96"), WAV, or ALAC in an MP4 (from the
     * head of the file); null for anything else (an mp3 or AAC from an extension is no better than YouTube's own).
     */
    fun sniff(h: ByteArray): Pair<String, String>? {
        fun at(i: Int, t: String) = h.size >= i + t.length && t.indices.all { h[i + it] == t[it].code.toByte() }
        return when {
            at(0, "fLaC") -> {
                var label = "flac"
                if (h.size >= 22) {
                    fun b(i: Int) = h[i].toInt() and 0xFF
                    val rate = (b(18) shl 12) or (b(19) shl 4) or (b(20) shr 4)
                    val bits = (((b(20) and 1) shl 4) or (b(21) shr 4)) + 1
                    if (rate > 0) label = "flac $bits/" + (if (rate % 1000 == 0) "${rate / 1000}" else "%.1f".format(rate / 1000.0))
                }
                "audio/flac" to label
            }
            at(0, "RIFF") && at(8, "WAVE") -> "audio/wav" to "wav"
            at(4, "ftyp") && String(h, Charsets.ISO_8859_1).contains("alac") -> "audio/mp4" to "alac"
            else -> null
        }
    }

    /**
     * A YouTube song's lossless file, if an extension has one (the same ask the player makes, at the original quality),
     * fetched whole and kept (the last dozen) for a receiver that plays it. Blocking: the first ask finds and downloads;
     * asked twice at once, done once; a song not found isn't looked for again. Null: none (it goes as the plain m4a).
     */
    fun resolve(c: Context, s: Song): Found? {
        if (!s.tube || !Extensions.available || !Extensions.anyOn(c)) return null
        val video = s.id.removePrefix("y")
        cached(video)?.let { return it }
        synchronized(making.getOrPut("x$video") { Any() }) {
            cached(video)?.let { return it }
            if (!tried.add(video)) return null
            val file = File(dir(c), "$video.ext")
            try {
                val t0 = System.currentTimeMillis()
                val u = Extensions.stream(c, s.uri.toString(), Extensions.Track(s.title, s.artist, s.album, s.duration, video), Quality.ORIGINAL, ahead = true)
                    ?: return null
                if (u.scheme == "file") File(u.path!!).copyTo(file, overwrite = true)
                else {
                    val conn = URL(u.toString()).openConnection() as HttpURLConnection
                    conn.connectTimeout = 10_000; conn.readTimeout = 20_000
                    if (conn.responseCode !in 200..299) return null
                    conn.inputStream.use { i -> file.outputStream().use { o -> i.copyTo(o, 64 * 1024) } }
                }
                val head = file.inputStream().use { i -> ByteArray(4096).let { b -> b.copyOf(i.read(b).coerceAtLeast(0)) } }
                val (mime, label) = sniff(head) ?: run { file.delete(); android.util.Log.d("ink-cast", "lossless $video: not lossless, sent as the m4a"); return null }
                android.util.Log.d("ink-cast", "lossless $video: $label, ${file.length() / 1024} kB in ${System.currentTimeMillis() - t0} ms")
                dir(c).listFiles { f -> f.name.endsWith(".ext") }?.sortedByDescending { it.lastModified() }?.drop(12)?.forEach { it.delete() }
                return Found(file, mime, label).also { found[video] = it }
            } catch (e: Exception) {
                android.util.Log.w("ink-cast", "lossless $video: $e"); file.delete(); return null
            }
        }
    }

    private fun dir(c: Context) = File(c.cacheDir, "speaker").apply { mkdirs() }

    /** Made ahead, out of sight. */
    fun prepare(c: Context, s: Song) {
        if (!s.tube) return
        Thread({ runCatching { of(c, s.id.removePrefix("y")) } }, "plain ahead").apply { isDaemon = true }.start()
    }

    fun of(c: Context, video: String): File? {
        val done = File(dir(c), "$video.m4a")
        if (done.length() > 0) return done.also { it.setLastModified(System.currentTimeMillis()) }
        synchronized(making.getOrPut(video) { Any() }) {
            if (done.length() > 0) return done
            val t0 = System.currentTimeMillis()
            val raw = File(dir(c), "$video.raw")
            try {
                val link = YouTubeMusic.stream("y$video", true)?.first ?: return null
                // the whole file asked for at once (its length is in the link): YouTube slows a plain long read to playing speed
                val whole = Regex("[?&]clen=(\\d+)").find(link)?.groupValues?.get(1)?.toLongOrNull()
                    ?.takeIf { "range=" !in link }?.let { "$link&range=0-${it - 1}" } ?: link
                val conn = URL(whole).openConnection() as HttpURLConnection
                conn.connectTimeout = 10_000; conn.readTimeout = 20_000
                if (conn.responseCode !in 200..299) return null
                conn.inputStream.use { i -> raw.outputStream().use { o -> i.copyTo(o, 64 * 1024) } }
                remux(raw, done)
                android.util.Log.d("ink-cast", "plain $video: ${done.length() / 1024} kB in ${System.currentTimeMillis() - t0} ms")
            } catch (e: Exception) {
                android.util.Log.w("ink-cast", "plain $video: $e"); done.delete(); return null
            } finally { raw.delete() }
            // the last dozen kept
            dir(c).listFiles { f -> f.name.endsWith(".m4a") }?.sortedByDescending { it.lastModified() }?.drop(12)?.forEach { it.delete() }
            return done.takeIf { it.length() > 0 }
        }
    }

    /** The audio of `from` put as it is into a plain MP4 at `to`. */
    private fun remux(from: File, to: File) {
        val ex = MediaExtractor()
        ex.setDataSource(from.path)
        val track = (0 until ex.trackCount).first { ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true }
        ex.selectTrack(track)
        val mux = MediaMuxer(to.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        try {
            val t = mux.addTrack(ex.getTrackFormat(track))
            mux.start()
            val buf = ByteBuffer.allocate(1 shl 20)
            val info = MediaCodec.BufferInfo()
            while (true) {
                val n = ex.readSampleData(buf, 0)
                if (n < 0) break
                info.set(0, n, ex.sampleTime, if (ex.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0)
                mux.writeSampleData(t, buf, info)
                ex.advance()
            }
            mux.stop()
        } finally { runCatching { mux.release() }; ex.release() }
    }
}
