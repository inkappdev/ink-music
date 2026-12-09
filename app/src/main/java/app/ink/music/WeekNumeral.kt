package app.ink.music

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext

/** Digits five dots wide and seven tall: the issue number's glyphs. */
private val GLYPH = mapOf(
    '0' to listOf("01110", "10001", "10001", "10001", "10001", "10001", "01110"),
    '1' to listOf("00100", "01100", "00100", "00100", "00100", "00100", "01110"),
    '2' to listOf("01110", "10001", "00001", "00010", "00100", "01000", "11111"),
    '3' to listOf("01110", "10001", "00001", "00110", "00001", "10001", "01110"),
    '4' to listOf("00010", "00110", "01010", "10010", "11111", "00010", "00010"),
    '5' to listOf("11111", "10000", "11110", "00001", "00001", "10001", "01110"),
    '6' to listOf("00110", "01000", "10000", "11110", "10001", "10001", "01110"),
    '7' to listOf("11111", "00001", "00010", "00100", "01000", "01000", "01000"),
    '8' to listOf("01110", "10001", "10001", "01110", "10001", "10001", "01110"),
    '9' to listOf("01110", "10001", "10001", "01111", "00001", "00010", "01100"),
)

/**
 * ink weekly's cover (2026-12-09, Bronson's pick of two mocked): the issue's number in dots, each dot the colour of the
 * nearest of the week's four covers, in a shade of it. No album edges, so no cover can look a different size from the next;
 * the dots develop across it as a wave (at once under less motion).
 */
@Composable
fun WeekNumeral(w: Weekly.Week, modifier: Modifier) {
    val ctx = LocalContext.current
    val four = remember(w.songs) { w.songs.filter { it.art != null }.distinctBy { it.art }.take(4) }
    val colors by produceState(emptyList<Color>(), four) { value = four.map { Covers.of(ctx, it, 160)?.accent ?: Ink.mid } }
    val less by Moves.less.collectAsState()
    val grown = remember(w.week) { Animatable(if (less) 1f else 0f) }
    LaunchedEffect(w.week, less) { if (less) grown.snapTo(1f) else grown.animateTo(1f, tween(1_600, easing = Motion.expo)) }
    val digits = "%02d".format(w.week)
    val k = 4   // dots to a glyph's dot
    val cols = (digits.length * 6 - 1) * k; val rows = 7 * k
    val dots = remember(digits) {
        buildList { var ox = 0; for (ch in digits) { val g = GLYPH[ch] ?: GLYPH['0']!!
            for (r in 0 until 7) for (c in 0 until 5) if (g[r][c] == '1') for (j in 0 until k) for (i in 0 until k) add((ox + c) * k + i to r * k + j)
            ox += 6 } }
    }
    val seeds = listOf(.25f to .25f, .75f to .25f, .25f to .75f, .75f to .75f)
    Box(modifier.background(Ink.black)) {
        Canvas(Modifier.fillMaxSize()) {
            val sp = size.width / cols
            val top = size.height * (if (saysOnlyNumber(w.title)) .5f else .4f) - rows * sp / 2
            val grow = grown.value
            dots.forEachIndexed { n, (x, y) ->
                val nx = x / cols.toFloat(); val ny = y / rows.toFloat()
                // the nearest cover's colour (the numeral is wider than tall: x counts for its share)
                val near = seeds.indices.minByOrNull { i -> val dx = (nx - seeds[i].first) * cols / rows; val dy = ny - seeds[i].second; dx * dx + dy * dy } ?: 0
                val base = colors.takeIf { it.isNotEmpty() }?.get(near % colors.size) ?: Ink.ink
                val r = (Math.sin(n * 127.1) * 43758.5453).let { it - Math.floor(it) }.toFloat()
                val col = when { r < .33f -> lerp(base, Color.Black, .3f); r < .66f -> base; else -> lerp(base, Color.White, .22f) }
                // a wave from the top left: this dot's turn, then its growth
                val start = (nx * .5f + ny * .3f) * .8f
                val e = ((grow * 1.3f - start) / .5f).coerceIn(0f, 1f)
                drawCircle(col, sp * .42f * e, Offset(x * sp + sp / 2, top + y * sp + sp / 2))
            }
        }
    }
}

/** A title that only says the number ("Vol 3"): the numeral says it already, so its name tab is left off. */
fun saysOnlyNumber(title: String) = Regex("""(?i)\s*(vol\.?|volume|no\.?|#)?\s*\d+\s*""").matches(title)
