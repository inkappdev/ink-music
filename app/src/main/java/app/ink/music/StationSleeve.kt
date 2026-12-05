package app.ink.music

import androidx.compose.animation.core.animateFloat
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.res.ResourcesCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * A station's sleeve, where a record's cover would be and the station gives none: its name as
 * ink's own sleeve says a record's (Archivo at the plate's foot), and over it the name sending,
 * rings widening from just above its first letter and thinning toward the far corner, 1-bit in
 * the dither of the player's look (Bayer 4 x 4, 3 dp dots, 56 across at the least so a small one
 * still reads), in the station's own colour on black. The rings' spacing and start differ a little a station.
 * While it plays on the player the rings travel outward, a step at a time like an iPod screen.
 */
object StationSleeve {
    /** Frames a ring's travel takes: the rings are periodic, so these are all there are. */
    const val FRAMES = 8
    private val BAYER = intArrayOf(0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5)
    /**
     * A station's own colour (it has no cover; 2026-10-29): one of a dozen vivid ones,
     * the same for it always, its rings dithered in it on black.
     */
    private val COLORS = longArrayOf(0xFFE8502A, 0xFFF2A93B, 0xFFE9D65B, 0xFF7BC86C, 0xFF3FB8AF, 0xFF4AA3F0,
        0xFF7B6CF6, 0xFFC86DD7, 0xFFF26FA8, 0xFF9AD0EC, 0xFFEF7D57, 0xFF5BD6A0).map { it.toInt() }
    fun colorOf(id: String): Int = COLORS[Math.floorMod(id.hashCode() * 31 + 7, COLORS.size)]

    /** Dots a side for a sleeve `px` across: a dither dot each (Looks.DOT), 56 to 160. */
    fun cells(px: Float, density: Float) = (px / Looks.cell(density)).roundToInt().coerceIn(56, 160)

    /**
     * The rings, `cells` px a side (drawn up unfiltered). `clear` is how far down (0 to 1) the
     * name's strip starts: it's left black, the rings starting just above it.
     */
    fun rings(id: String, cells: Int, clear: Float, frame: Int = 0): Bitmap {
        val dot = colorOf(id)
        val v = levels(id, cells, clear, frame)
        val out = IntArray(cells * cells) { k -> val j = k / cells; val i = k % cells
            if (v[k] > (BAYER[(j and 3) * 4 + (i and 3)] + .5f) / 16) dot else 0xFF000000.toInt() }
        return Bitmap.createBitmap(out, cells, cells, Bitmap.Config.ARGB_8888)
    }

    /** How lit each of `cells` x `cells` is (0 to about 1.25): the rings, before the dither (DOT MATRIX draws them as dots). */
    fun levels(id: String, cells: Int, clear: Float, frame: Int = 0): FloatArray {
        val s = id.hashCode()
        fun r(k: Int) = ((s ushr (k * 4)) and 15) / 15f
        val ox = .09f + .08f * r(0)
        val oy = clear - .02f
        val lambda = .085f + .035f * r(1)
        val phase = frame.toFloat() / FRAMES
        val out = FloatArray(cells * cells)
        for (j in 0 until cells) {
            val y = (j + .5f) / cells
            val open = 1 - smooth(clear - .1f, clear, y)
            if (open <= 0f) continue
            for (i in 0 until cells) {
                val x = (i + .5f) / cells
                val d = hypot(x - ox, y - oy)
                val band = (.5f + .5f * cos(2 * PI * (d / lambda - phase)).toFloat()).pow(1.6f)
                val fall = (1 - d / 1.15f).coerceAtLeast(0f).pow(.8f)
                out[j * cells + i] = band * fall * open * smooth(.03f, .09f, d) * 1.25f
            }
        }
        return out
    }

    private fun smooth(a: Float, b: Float, x: Float): Float { val t = ((x - a) / (b - a)).coerceIn(0f, 1f); return t * t * (3 - 2 * t) }

    /** The sleeve whole, `px` square, the name drawn in (for what's shown outside: the notification, the lock screen, the car). */
    fun draw(c: Context, id: String, name: String, px: Int): Bitmap {
        val pad = px / 11f
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = ResourcesCompat.getFont(c, R.font.archivo_black); textSize = px / 7f; color = Ink.ink.toArgb(); letterSpacing = -0.02f
        }
        val text = name.uppercase()
        val words = StaticLayout.Builder.obtain(text, 0, text.length, paint, (px - 2 * pad).toInt())
            .setAlignment(Layout.Alignment.ALIGN_NORMAL).setMaxLines(4).setEllipsize(TextUtils.TruncateAt.END)
            .setLineSpacing(0f, .95f).setIncludePad(false).build()
        val top = px - pad - words.height
        val out = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(0xFF000000.toInt())
        val n = cells(px.toFloat(), px / 360f)
        canvas.drawBitmap(Bitmap.createScaledBitmap(rings(id, n, (top - pad * .4f) / px), px, px, false), 0f, 0f, null)
        canvas.save(); canvas.translate(pad, top); words.draw(canvas); canvas.restore()
        return out
    }
}

/** A station's sleeve on screen; `moving`, its rings travel (the player's, while it plays). */
@Composable
fun StationCover(station: Song, modifier: Modifier = Modifier, moving: Boolean = false) {
    // a white frame round it, the rings filling it all, the name big on a black tab at its lower left, over the rings
    // where they begin (2026-10-28, the name "spilling into" it)
    // its size read as it's placed, not with a layout pass of its own (BoxWithConstraints in each of a grid's sleeves:
    // radio scrolled at 29 ms a frame on the onn, 2026-11-10)
    var sidePx by remember { mutableIntStateOf(0) }
    Box(modifier.soft().background(androidx.compose.ui.graphics.Color.Black).border(1.dp, Ink.line, androidx.compose.foundation.shape.RoundedCornerShape(Soft.COVER)).onSizeChanged { sidePx = it.width }) {
        if (sidePx == 0) return@Box
        val density = LocalDensity.current.density
        val side = (sidePx / density).dp
        val px = sidePx.toFloat()
        // DOT MATRIX: the station as one lit dot in a halftone field, its neighbors answering and a ripple going out while it plays
        if (Hand.dots) DotMap(station, moving) else {
            val frames by produceState<List<ImageBitmap>?>(null, station.id, px, moving) {
                val n = StationSleeve.cells(px, density)
                value = withContext(Dispatchers.Default) {
                    (0 until if (moving) StationSleeve.FRAMES else 1).map { StationSleeve.rings(station.id, n, .96f, it).asImageBitmap() }
                }
            }
            var frame by remember { mutableIntStateOf(0) }
            LaunchedEffect(moving, frames) {
                val count = frames?.size ?: return@LaunchedEffect
                while (moving && count > 1) { delay(220); frame = (frame + 1) % count }
            }
            frames?.let { f ->
                Image(f[frame % f.size], null, Modifier.fillMaxSize().padding(1.dp), contentScale = ContentScale.FillBounds, filterQuality = FilterQuality.None)
            }
        }
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomStart) {
            // as big as the sleeve allows, but its longest word whole on a line (CASHMERE broke as CASHME / RE)
            val longest = station.title.split(' ').maxOfOrNull { it.length } ?: 1
            val size = minOf(side.value / 5.6f, side.value * .84f / (longest * .74f))
            BasicText(
                station.title.head(), style = headline(size.sp, androidx.compose.ui.graphics.Color(0xFFF1F0EC)).copy(lineHeight = (size * 1.02f).sp),
                maxLines = 3, overflow = TextOverflow.Ellipsis,
                // one solid banner across the foot (2026-12-04), not a cutout
                modifier = Modifier.fillMaxWidth().background(androidx.compose.ui.graphics.Color.Black).padding(start = maxOf(side / 14, 9.dp), end = side / 20, top = maxOf(side / 30, 3.dp), bottom = maxOf(side / 30, 6.dp)),
            )
        }
    }
}

/**
 * The sleeve in DOT MATRIX: every station one dot in a field of 18 by 18, this one's place from its id, lit in its
 * own colour with its neighbors warming toward it; playing, they pulse outward and a ripple goes out from it (2026-12-04).
 */
@Composable
private fun DotMap(station: Song, moving: Boolean) {
    val colour = androidx.compose.ui.graphics.Color(StationSleeve.colorOf(station.id))
    val paper = androidx.compose.ui.graphics.Color(0xFFF1F0EC)
    val at = Math.floorMod(station.id.hashCode(), 324)
    // kept above the name tab (the lower third), and off the edge
    val hx = 2 + at % 14; val hy = 2 + (at / 14) % 9
    val t = if (moving) androidx.compose.animation.core.rememberInfiniteTransition(label = "map").let { it.animateFloat(0f, 1f,
        androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(2400, easing = androidx.compose.animation.core.LinearEasing)), label = "t") }.value else 0f
    androidx.compose.foundation.Canvas(Modifier.fillMaxSize().padding(1.dp)) {
        val step = size.width / 18f
        for (j in 0 until 18) for (i in 0 until 18) {
            if (i == hx && j == hy) continue
            val d = kotlin.math.hypot((i - hx).toFloat(), (j - hy).toFloat())
            val near = (1f - d / 5f).coerceAtLeast(0f)
            val alpha = if (moving && d < 6f) {
                val p = .5f + .5f * kotlin.math.sin(2 * Math.PI.toFloat() * (t - d * .075f))
                (.25f + near * .3f) + (.9f - .25f - near * .3f) * p
            } else .22f + near * .5f
            drawCircle((if (near > 0f) colour else paper).copy(alpha = alpha), step * (.1f + .13f * near),
                androidx.compose.ui.geometry.Offset((i + .5f) * step, (j + .5f) * step))
        }
        val c = androidx.compose.ui.geometry.Offset((hx + .5f) * step, (hy + .5f) * step)
        drawCircle(colour, step * .4f, c)
        if (moving) for (k in 0..1) {
            val u = (t + k * .5f) % 1f
            drawCircle(colour.copy(alpha = .9f * (1f - u)), step * (.4f + 5.2f * u), c, style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx()))
        }
    }
}
