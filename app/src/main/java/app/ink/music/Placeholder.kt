package app.ink.music

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect

/**
 * Navidrome's own picture for a record with no cover (a blue vinyl, sent as an ordinary 200 image at whatever size is asked):
 * not a cover, so ink draws its own sleeve instead (2026-12-07, as the computer's). Told by how it looks, not its bytes, since
 * the server makes it at each size: both scaled to 24 by 24 on white and compared.
 */
object Placeholder {
    private const val N = 24
    @Volatile private var reference: IntArray? = null

    fun start(c: Context) {
        if (reference != null) return
        reference = runCatching { c.assets.open("navidrome-placeholder.png").use { BitmapFactory.decodeStream(it) }?.let(::small) }.getOrNull()
    }

    private fun small(b: Bitmap): IntArray {
        val out = Bitmap.createBitmap(N, N, Bitmap.Config.ARGB_8888)
        val c = Canvas(out); c.drawColor(Color.WHITE)
        c.drawBitmap(b, Rect(0, 0, b.width, b.height), Rect(0, 0, N, N), android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG))
        return IntArray(N * N).also { out.getPixels(it, 0, N, 0, 0, N, N); out.recycle() }
    }

    /** Whether this bitmap is Navidrome's picture for no cover. */
    fun isIt(b: Bitmap): Boolean {
        val ref = reference ?: return false
        val got = small(b)
        var diff = 0L
        for (i in ref.indices) diff += kotlin.math.abs(Color.red(ref[i]) - Color.red(got[i])) + kotlin.math.abs(Color.green(ref[i]) - Color.green(got[i])) + kotlin.math.abs(Color.blue(ref[i]) - Color.blue(got[i]))
        return diff.toDouble() / (ref.size * 3) / 255.0 < .05
    }
}
