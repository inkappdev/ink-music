package app.ink.music

import android.graphics.Bitmap

/**
 * A cover without its plain border (2026-12-09, Bronson: covers with black round their ends made the grid's squares look
 * different sizes): the flat black or white edge lines cut off (a tenth of a side at the most, so a black cover with its
 * lettering isn't blown up), then the middle square kept, so covers side by side fill their cells alike.
 */
internal fun trimmed(src: Bitmap): Bitmap {
    val bmp = if (src.config == Bitmap.Config.HARDWARE) src.copy(Bitmap.Config.ARGB_8888, false) ?: return src else src
    val w = bmp.width; val h = bmp.height
    if (w < 24 || h < 24) return src
    val px = IntArray(w * h).also { bmp.getPixels(it, 0, w, 0, 0, w, h) }
    fun chan(c: Int, s: Int) = (c shr s) and 0xff
    fun lum(c: Int) = (chan(c, 16) * 3 + chan(c, 8) * 6 + chan(c, 0)) / 10
    fun far(a: Int, b: Int) = maxOf(Math.abs(chan(a, 16) - chan(b, 16)), Math.abs(chan(a, 8) - chan(b, 8)), Math.abs(chan(a, 0) - chan(b, 0))) > 24
    // a line is border when it's one flat colour that is nearly black or nearly white
    fun flat(start: Int, step: Int, n: Int): Boolean {
        val c = px[start]; val l = lum(c)
        if (l in 40..215) return false
        for (k in 1 until n) if (far(px[start + k * step], c)) return false
        return true
    }
    val capY = h / 10; val capX = w / 10
    var top = 0; while (top < capY && flat(top * w, 1, w)) top++
    var bottom = 0; while (bottom < capY && flat((h - 1 - bottom) * w, 1, w)) bottom++
    var left = 0; while (left < capX && flat(left, w, h)) left++
    var right = 0; while (right < capX && flat(w - 1 - right, w, h)) right++
    val rw = w - left - right; val rh = h - top - bottom
    val side = minOf(rw, rh)
    if (side >= w && side >= h) return src
    val x = left + (rw - side) / 2; val y = top + (rh - side) / 2
    return Bitmap.createBitmap(bmp, x, y, side, side)
}
