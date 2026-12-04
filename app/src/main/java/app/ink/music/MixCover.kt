package app.ink.music

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** A made-for-you mix's cover: the see-through case ([CaseCover]) with its song count. */
@Composable
fun MixCover(mix: Discover.Mix, modifier: Modifier = Modifier) = CaseCover(mix.songs, "${mix.songs.size}", modifier)

/**
 * A cover as a see-through case (the soft look, 2026-12-04: Nothing's clear plastic, Y2K's tinted shells), for a made-for-you
 * mix and for ink weekly: a dark clear body whose lead cover shows through as a dot-matrix display, a thick double
 * edge, a screw in each corner, an LED in the cover's colour, a few of the songs' covers as small chips (bottom left, or
 * top left where a title sits on the bottom) and a figure in dotted numerals. No gradient, blur or shadow: the glass is
 * edges and a tint. Everything scales with its side; the only colour is the art's.
 */
@Composable
fun CaseCover(songs: List<Song>, figure: String, modifier: Modifier = Modifier, chips: Int = 3, chipsOnTop: Boolean = false) {
    val few = remember(songs, chips) { songs.distinctBy { it.albumId }.take(chips) }
    // the display shows the first of the covers that has a picture (one with none is a name on black, nothing to print)
    val lead by androidx.compose.runtime.produceState<Song?>(null, few) {
        repeat(40) {
            value = few.firstOrNull { Covers.kept(it.albumId) != null }
            if (value != null) return@produceState
            kotlinx.coroutines.delay(250)
        }
    }
    val led = (rememberCover(lead, 320)?.accent ?: Ink.mid)
    BoxWithConstraints(modifier.aspectRatio(1f)) {
        val side = maxWidth
        val unit = side.value / 150f   // the design is drawn at 150 dp
        val corner = 22.dp * unit
        Box(Modifier.fillMaxSize().clip(RoundedCornerShape(corner)).background(Ink.raised)) {
            // the display behind the glass
            lead?.let { DotPrint(it, Modifier.fillMaxSize().graphicsLayer { alpha = .5f }, px = 320, soft = true) }
            // the case: a tint of the art's colour, a thick double edge, screws, the LED
            Canvas(Modifier.fillMaxSize()) {
                val u = size.minDimension / 150.dp.toPx() * 1f
                drawRect(led.copy(alpha = .10f))
                val glass = Ink.ink
                drawRoundRect(glass.copy(alpha = .34f), Offset.Zero, size, CornerRadius(22.dp.toPx() * u), Stroke(1.2.dp.toPx() * u.coerceAtLeast(.8f)))
                val i = 4.dp.toPx() * u
                drawRoundRect(glass.copy(alpha = .12f), Offset(i, i), Size(size.width - 2 * i, size.height - 2 * i), CornerRadius(18.dp.toPx() * u), Stroke(1.dp.toPx() * u.coerceAtLeast(.8f)))
                val s = 12.dp.toPx() * u; val r = 2.6.dp.toPx() * u
                for (x in listOf(s, size.width - s)) for (y in listOf(s, size.height - s)) {
                    drawCircle(glass.copy(alpha = .4f), r, Offset(x, y), style = Stroke(1.dp.toPx() * u.coerceAtLeast(.8f)))
                    drawLine(glass.copy(alpha = .4f), Offset(x - r * .6f, y - r * .6f), Offset(x + r * .6f, y + r * .6f), 1.dp.toPx() * u.coerceAtLeast(.8f))
                }
                // the LED, lit, with its ring
                drawCircle(led, 3.4.dp.toPx() * u, Offset(size.width / 2, s))
                drawCircle(led.copy(alpha = .45f), 6.dp.toPx() * u, Offset(size.width / 2, s), style = Stroke(1.dp.toPx() * u.coerceAtLeast(.8f)))
            }
            // chips (not on a small one: they'd only be dots)
            if (side >= 120.dp) Row(
                Modifier.align(if (chipsOnTop) Alignment.TopStart else Alignment.BottomStart)
                    .padding(start = 14.dp * unit, top = 24.dp * unit, bottom = 16.dp * unit),
                horizontalArrangement = Arrangement.spacedBy(5.dp * unit),
            ) {
                few.forEach { s ->
                    val shape = RoundedCornerShape(7.dp * unit)
                    CoverOf(s, s.album.ifEmpty { s.title }, Modifier.size(25.dp * unit).clip(shape).border(1.dp * unit.coerceAtLeast(.8f), Ink.ink.copy(alpha = .4f), shape), px = 160)
                }
            }
            if (side >= 80.dp) BasicText(
                figure, style = headline((30f * unit).coerceAtMost(96f).sp, Ink.ink).let { st -> Hand.display?.let { st.copy(fontFamily = it) } ?: st }, maxLines = 1,
                modifier = Modifier.align(Alignment.BottomEnd).padding(end = 15.dp * unit, bottom = 12.dp * unit),
            )
        }
    }
}
