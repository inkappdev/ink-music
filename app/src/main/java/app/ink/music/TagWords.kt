package app.ink.music

import android.content.Context
import java.io.DataInputStream
import java.io.InputStream

/**
 * A song's own words, as its file holds them (#21, #22): a server song's as the server reads them (Navidrome: its tags,
 * a .lrc beside it), or from the kept copy away from it; a phone file's tags: an MP3's USLT, a FLAC's LYRICS (or
 * UNSYNCEDLYRICS). Words kept timed in a tag (lrc in USLT is common) come back timed.
 */
object TagWords {
    /** The words; "" for none; null when they couldn't be asked (the server out of reach), so they're asked again. */
    fun of(c: Context, s: Song): String? = when {
        s.station || s.episode || s.tube -> ""
        s.server -> Server.lyrics(s) ?: Offline.file(c, s.id)?.inputStream()?.buffered()?.use(::read)
        else -> runCatching { c.contentResolver.openInputStream(s.uri)?.buffered()?.use(::read) }.getOrNull() ?: ""
    }

    // shortcut: MP4 (©lyr) and Ogg/Opus aren't read, nor an ID3 tag written unsynchronised; add them if someone asks
    fun read(input: InputStream): String = runCatching {
        val d = DataInputStream(input)
        val head = ByteArray(4).also { d.readFully(it) }
        when {
            head[0] == 'I'.code.toByte() && head[1] == 'D'.code.toByte() && head[2] == '3'.code.toByte() -> id3(d, head[3].toInt())
            String(head, Charsets.ISO_8859_1) == "fLaC" -> flac(d)
            else -> ""
        }
    }.getOrDefault("")

    private fun id3(d: DataInputStream, version: Int): String {
        d.readByte(); d.readByte()   // revision, flags
        var left = syncsafe(d.readInt())
        val wide = version >= 3   // 2.3 and 2.4: four-letter frames, ten-byte headers; 2.2: three, six
        while (left > (if (wide) 10 else 6)) {
            val id = String(ByteArray(if (wide) 4 else 3).also { d.readFully(it) }, Charsets.ISO_8859_1)
            if (id[0] == '\u0000') return ""   // padding: no more frames
            val size = if (wide) d.readInt().let { if (version >= 4) syncsafe(it) else it }.also { d.readShort() }
                else (d.readUnsignedByte() shl 16) or (d.readUnsignedByte() shl 8) or d.readUnsignedByte()
            left -= (if (wide) 10 else 6) + size
            if (size <= 0 || left < 0) return ""
            if (id != "USLT" && id != "ULT") { skip(d, size.toLong()); continue }
            val b = ByteArray(size).also { d.readFully(it) }
            val cs = when (b[0].toInt()) { 1 -> Charsets.UTF_16; 2 -> Charsets.UTF_16BE; 3 -> Charsets.UTF_8; else -> Charsets.ISO_8859_1 }
            // its language (three letters), then a description ended by a nought (two in UTF-16), then the words
            val two = b[0].toInt() == 1 || b[0].toInt() == 2
            var i = 4
            val step = if (two) 2 else 1
            while (i + step - 1 < b.size && !(b[i] == 0.toByte() && b[i + step - 1] == 0.toByte())) i += step
            i += step
            return if (i < b.size) String(b, i, b.size - i, cs).trimEnd('\u0000').trim() else ""
        }
        return ""
    }

    private fun flac(d: DataInputStream): String {
        while (true) {
            val h = d.readInt()
            val last = h ushr 31 == 1
            val type = (h ushr 24) and 0x7f
            val len = h and 0xffffff
            if (type == 4) {
                val b = ByteArray(len).also { d.readFully(it) }
                val buf = java.nio.ByteBuffer.wrap(b).order(java.nio.ByteOrder.LITTLE_ENDIAN)
                buf.position(4 + buf.getInt(0))   // past the vendor
                repeat(buf.getInt()) {
                    val n = buf.getInt()
                    val kv = String(b, buf.position(), n, Charsets.UTF_8); buf.position(buf.position() + n)
                    val k = kv.substringBefore('=').uppercase()
                    if (k == "LYRICS" || k == "UNSYNCEDLYRICS") return kv.substringAfter('=').trim()
                }
                return ""
            }
            skip(d, len.toLong())
            if (last) return ""
        }
    }

    private fun syncsafe(n: Int) = ((n shr 24) and 0x7f shl 21) or ((n shr 16) and 0x7f shl 14) or ((n shr 8) and 0x7f shl 7) or (n and 0x7f)

    private fun skip(d: InputStream, n: Long) {
        var left = n
        while (left > 0) { val s = d.skip(left); if (s <= 0) { if (d.read() < 0) throw java.io.EOFException(); left-- } else left -= s }
    }
}
