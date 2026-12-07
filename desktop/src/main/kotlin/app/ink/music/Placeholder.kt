package app.ink.music

import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.Rect
import java.util.concurrent.ConcurrentHashMap

/**
 * Navidrome's own picture for a record with no cover (a blue vinyl, sent as an ordinary 200 image at whatever size was asked):
 * not a cover, so ink draws its own sleeve instead (2026-12-07, Bronson: a lot of songs showed it). Told by how it looks, not its
 * bytes, since the server makes it at each size: both scaled to 24 by 24 on white and compared.
 */
object Placeholder {
    private const val N = 24
    private val seen = ConcurrentHashMap<Long, Boolean>()

    private fun small(bytes: ByteArray): ByteArray? = runCatching {
        val img = Image.makeFromEncoded(bytes)
        val bmp = Bitmap().apply { allocN32Pixels(N, N) }
        val c = Canvas(bmp); c.clear(0xFFFFFFFF.toInt()); c.drawImageRect(img, Rect.makeWH(N.toFloat(), N.toFloat()))
        bmp.readPixels(ImageInfo.makeN32Premul(N, N))
    }.getOrNull()

    private val reference: ByteArray? by lazy { Placeholder::class.java.getResourceAsStream("/navidrome-placeholder.png")?.use { small(it.readBytes()) } }

    /** Whether these bytes are Navidrome's picture for no cover. */
    fun isIt(bytes: ByteArray): Boolean {
        val key = bytes.size * 31L + bytes.contentHashCode()
        return seen.getOrPut(key) {
            val ref = reference ?: return@getOrPut false
            val got = small(bytes) ?: return@getOrPut false
            var diff = 0L
            for (i in ref.indices) diff += kotlin.math.abs((ref[i].toInt() and 255) - (got[i].toInt() and 255))
            diff.toDouble() / ref.size / 255.0 < .05
        }
    }
}
