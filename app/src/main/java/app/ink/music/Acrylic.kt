package app.ink.music

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.hazeBlur
import dev.chrisbanes.haze.hazeSource

/**
 * A made-for-you mix's cover as clear acrylic (the soft look, 2026-12-04; Nothing's clear plastic, Y2K's tinted
 * sheets, kept to one gesture): the lead cover whole, two translucent sheets in its colour crossing it, a frosted tag
 * holding the name and the count in dots, and an LED in the cover's colour in the corner (lit as far as the mix
 * is long, in a row of fifteen). The frost is the tag's alone (a slower phone: a plain tint, no blur).
 */
@Composable
fun AcrylicCover(mix: Discover.Mix, modifier: Modifier = Modifier) {
    // the first song whose cover has a picture (one with none is a name on grey); the first, till one is found
    val lead by androidx.compose.runtime.produceState(mix.songs.firstOrNull(), mix) {
        repeat(40) {
            mix.songs.take(12).firstOrNull { Covers.kept(it.albumId) != null }?.let { value = it; return@produceState }
            kotlinx.coroutines.delay(250)
        }
    }
    val accent = rememberCover(lead, 320)?.accent ?: Ink.mid
    val haze = remember { HazeState() }
    val less by Moves.less.collectAsState()
    BoxWithConstraints(modifier.aspectRatio(1f).clip(RoundedCornerShape(22.dp)).background(Ink.raised)) {
        val side = maxWidth
        CoverOf(lead, mix.title, Modifier.fillMaxSize().hazeSource(haze), px = 480)
        // two sheets, crossed, each a tint with a hairline edge
        Box(Modifier.size(side).offset(x = side * .34f, y = -side * .08f).rotate(-14f).clip(RoundedCornerShape(22.dp)).background(accent.copy(alpha = .30f)).border(1.dp, Color.White.copy(alpha = .45f), RoundedCornerShape(22.dp)))
        Box(Modifier.size(side).offset(x = -side * .40f, y = side * .36f).rotate(9f).clip(RoundedCornerShape(22.dp)).background(accent.copy(alpha = .22f)).border(1.dp, Color.White.copy(alpha = .35f), RoundedCornerShape(22.dp)))
        // the dots: how long the mix is, in fifteen
        val lit = (mix.songs.size / 4).coerceIn(1, 15)
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            repeat(3) { r -> Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) { repeat(5) { c -> Box(Modifier.size(3.dp).clip(CircleShape).background(Color.White.copy(alpha = if (r * 5 + c < lit) .85f else .25f))) } } }
        }
        // the LED
        Box(Modifier.align(Alignment.TopEnd).padding(14.dp).size(9.dp).drawBehind {
            drawCircle(accent.copy(alpha = .22f), size.minDimension * 1.1f)
            drawCircle(accent.copy(alpha = .5f), size.minDimension * .8f, style = Stroke(1.dp.toPx()))
            drawCircle(accent)
        })
        // the tag
        val tag = RoundedCornerShape(15.dp)
        Column(
            Modifier.align(Alignment.BottomCenter).padding(10.dp).fillMaxWidth().height(side * .4f).clip(tag)
                .then(if (less) Modifier.background(Color.Black.copy(alpha = .45f)) else Modifier.hazeBlur(HazeInput.Sources(haze), TAG_BLUR).background(Color.White.copy(alpha = .12f)))
                .border(1.dp, Color.White.copy(alpha = .34f), tag)
                .drawBehind { drawLine(Color.White.copy(alpha = .6f), Offset(12.dp.toPx(), .5.dp.toPx()), Offset(size.width - 12.dp.toPx(), .5.dp.toPx()), 1.dp.toPx()) }
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            BasicText(mix.title, style = headline(17.sp, Color.White), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.SpaceBetween) {
                BasicText("${mix.songs.size}", style = androidx.compose.ui.text.TextStyle(fontFamily = DotMatrix.Doto, fontSize = (side.value * .15f).sp, color = Color.White))
                BasicText("songs", style = pixel(12.sp, Color.White.copy(alpha = .8f)))
            }
        }
    }
}

private val TAG_BLUR = HazeBlurStyle { blurRadius(14.dp); noiseFactor(0f) }
