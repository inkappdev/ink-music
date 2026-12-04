package app.ink.music

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.runtime.Composable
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

/**
 * A made-for-you mix's cover as a see-through case (the soft look, 2026-12-04: Nothing's clear plastic, Y2K's tinted
 * shells): a dark clear body whose lead cover shows through as a dot-matrix display, a thick double edge, a screw in each
 * corner, an LED in the cover's colour, three of the mix's covers as small chips on its floor and its song count in
 * dotted numerals. No gradient, blur or shadow: the glass is edges and a tint. The only colour is the art's.
 */
@Composable
fun MixCover(mix: Discover.Mix, modifier: Modifier = Modifier) {
    val three = remember(mix) { mix.songs.distinctBy { it.albumId }.take(3) }
    val led = (rememberCover(three.firstOrNull(), 320)?.accent ?: Ink.mid)
    val shape = RoundedCornerShape(22.dp)
    BoxWithConstraints(modifier.aspectRatio(1f).clip(shape).background(Ink.raised)) {
        // the display behind the glass
        three.firstOrNull()?.let { DotPrint(it, Modifier.fillMaxSize().graphicsLayer { alpha = .5f }, px = 320, soft = true) }
        // the case: a tint of the art's colour, a thick double edge, screws, the LED
        Canvas(Modifier.fillMaxSize()) {
            drawRect(led.copy(alpha = .10f))
            val glass = Ink.ink
            drawRoundRect(glass.copy(alpha = .34f), Offset.Zero, size, CornerRadius(22.dp.toPx()), Stroke(1.2.dp.toPx()))
            val i = 4.dp.toPx()
            drawRoundRect(glass.copy(alpha = .12f), Offset(i, i), Size(size.width - 2 * i, size.height - 2 * i), CornerRadius(18.dp.toPx()), Stroke(1.dp.toPx()))
            val s = 12.dp.toPx(); val r = 2.6.dp.toPx()
            for (x in listOf(s, size.width - s)) for (y in listOf(s, size.height - s)) {
                drawCircle(glass.copy(alpha = .4f), r, Offset(x, y), style = Stroke(1.dp.toPx()))
                drawLine(glass.copy(alpha = .4f), Offset(x - r * .6f, y - r * .6f), Offset(x + r * .6f, y + r * .6f), 1.dp.toPx())
            }
            // the LED, lit, with its ring
            drawCircle(led, 3.4.dp.toPx(), Offset(size.width / 2, s))
            drawCircle(led.copy(alpha = .45f), 6.dp.toPx(), Offset(size.width / 2, s), style = Stroke(1.dp.toPx()))
        }
        // chips on the floor
        Row(Modifier.align(Alignment.BottomStart).padding(start = 14.dp, bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            three.forEach { s ->
                CoverOf(s, s.album.ifEmpty { s.title }, Modifier.size(25.dp).clip(RoundedCornerShape(7.dp)).border(1.dp, Ink.ink.copy(alpha = .4f), RoundedCornerShape(7.dp)), px = 120)
            }
        }
        BasicText(
            "${mix.songs.size}", style = headline(30.sp, Ink.ink).let { st -> Hand.display?.let { st.copy(fontFamily = it) } ?: st }, maxLines = 1,
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 15.dp, bottom = 12.dp),
        )
    }
}
