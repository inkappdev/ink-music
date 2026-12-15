package app.ink.music

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * The soft look on the computer (2026-12-05, the phone's of 2026-12-04 brought over; Bronson: "a desktop redesign to match
 * our new look"): covers' corners a percent of their side, so a thumbnail and a hero curve alike; controls as pills, filled
 * for the page's one thing, a hairline round the rest; depth by surface ([Ink.raised] for cards, [Ink.high] for sheets and
 * the bar), never a drop shadow; a halftone of dots under a cover wide enough to float. The mouse brightens what it's over,
 * as every word here does.
 */
object Soft { val COVER get() = if (Ink.square) 0 else 7 }

fun Modifier.soft(): Modifier = this.clip(Ink.shape(Soft.COVER))

/**
 * A halftone shadow: two rows of round dots under a cover, fading and thinning down (the dot as depth, no blur). Only under
 * covers wide enough to float (a thumbnail would only be noisy). Drawn before the clip, so outside it.
 */
fun Modifier.dotShadow(): Modifier = this.drawBehind {
    if (Ink.square || size.width < 110.dp.toPx()) return@drawBehind
    val pitch = 5.dp.toPx()
    for (row in 0 until 2) {
        val y = size.height + (2.5f + row * 4f).dp.toPx()
        val inset = (row + 1) * pitch                 // each row a step narrower: a shadow's taper
        val a = .30f - row * .14f
        val r = (1.4f - row * .4f).dp.toPx()
        var x = inset
        while (x <= size.width - inset) { drawCircle(Ink.ink.copy(alpha = a), r, androidx.compose.ui.geometry.Offset(x, y)); x += pitch }
    }
}

/** A press felt in the picture: the thing shrinks 3% under the mouse button and eases back on ink's curve. Not with less motion. */
fun Modifier.pressScale(src: MutableInteractionSource): Modifier = composed {
    val down by src.collectIsPressedAsState()
    val less by Moves.less.collectAsState()
    val scale by animateFloatAsState(if (down && !less) .97f else 1f, tween(if (down) Motion.EXIT else Motion.ENTER, easing = Motion.expo), label = "press")
    graphicsLayer { scaleX = scale; scaleY = scale }
}

/** A control as a pill: filled (ink, black word) for the one thing a page wants done, else a hairline round it; `off`, dimmed (a switch that is off). */
@Composable
fun Pill(text: String, modifier: Modifier = Modifier, filled: Boolean = false, off: Boolean = false, small: Boolean = false, onClick: () -> Unit) {
    val shape = Ink.shape(50)
    val src = remember { MutableInteractionSource() }
    val over by src.collectIsHoveredAsState()
    val edge by animateColorAsState(if (over) Ink.mid else if (off) Ink.line else Ink.line.copy(alpha = .22f), tween(Motion.FADE), label = "edge")
    val word by animateColorAsState(if (filled) Ink.black else if (over) Ink.ink else if (off) Ink.dim else Ink.ink, tween(Motion.FADE), label = "word")
    BasicText(
        text, maxLines = 1, overflow = TextOverflow.Ellipsis,
        style = headline(if (small) 13.sp else 15.sp, word),
        modifier = modifier.pressScale(src).clip(shape)
            .then(if (filled) Modifier.background(if (over) Ink.ink else Ink.ink.copy(alpha = .92f)) else Modifier.background(Ink.raised).border(1.dp, edge, shape))
            .hoverable(src).clickable(src, indication = null, onClick = felt(then = onClick))
            .padding(horizontal = if (small) 16.dp else 22.dp, vertical = if (small) 8.dp else 11.dp),
    )
}

/** A choice as a small hairline pill, the chosen one lit (brighter word and border); `act`, a thing to do rather than a choice, at 70% when not lit. */
@Composable
fun Chip(text: String, lit: Boolean, modifier: Modifier = Modifier, act: Boolean = false, onClick: () -> Unit) {
    val shape = Ink.shape(50)
    val src = remember { MutableInteractionSource() }
    val over by src.collectIsHoveredAsState()
    val word by animateColorAsState(if (lit || over) Ink.ink else if (act) Ink.mid else Ink.dim, tween(Motion.FADE), label = "chip")
    BasicText(text, maxLines = 1, style = pixel(13.sp, word),
        modifier = modifier.pressScale(src).clip(shape).border(1.dp, if (lit) Ink.mid else if (over) Ink.dim else Ink.line, shape)
            .hoverable(src).clickable(src, indication = null, onClick = felt(then = onClick)).padding(horizontal = 14.dp, vertical = 8.dp))
}

/** A raised card: one step up from the page, a hairline round it, the soft corner. */
fun Modifier.card(round: Dp = 28.dp, surface: androidx.compose.ui.graphics.Color? = null): Modifier =
    composed { clip(Ink.shape(round)).then(if (surface != null) Modifier.background(surface) else Modifier).border(1.dp, Ink.line, Ink.shape(round)) }

/** A card with room inside: a hairline round it on black (a fill only where a surface is given); the sidebar, the side panel and the player pill are the filled ones. */
@Composable
fun Card(modifier: Modifier = Modifier, round: Dp = 28.dp, pad: Dp = 22.dp, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.card(round).padding(pad), content = content)

/** A smooth chevron (a stroke with round ends) pointing left, right or down: the arrows of the soft look, in place of the pixel ones. */
@Composable
fun Chevron(dir: Char, colour: androidx.compose.ui.graphics.Color, modifier: Modifier = Modifier, size: Dp = 16.dp, onClick: (() -> Unit)? = null) {
    val src = remember { MutableInteractionSource() }
    val over by src.collectIsHoveredAsState()
    val c by animateColorAsState(if (over && onClick != null) Ink.ink else colour, tween(Motion.FADE), label = "chevron")
    androidx.compose.foundation.Canvas(
        modifier.size(size).then(if (onClick != null) Modifier.pressScale(src).hoverable(src).clickable(src, indication = null, onClick = felt(then = onClick)) else Modifier),
    ) {
        val w = this.size.width; val h = this.size.height
        val p = androidx.compose.ui.graphics.Path().apply {
            when (dir) {
                'l' -> { moveTo(w * .62f, h * .2f); lineTo(w * .32f, h * .5f); lineTo(w * .62f, h * .8f) }
                'r' -> { moveTo(w * .38f, h * .2f); lineTo(w * .68f, h * .5f); lineTo(w * .38f, h * .8f) }
                'u' -> { moveTo(w * .2f, h * .62f); lineTo(w * .5f, h * .32f); lineTo(w * .8f, h * .62f) }
                else -> { moveTo(w * .2f, h * .38f); lineTo(w * .5f, h * .68f); lineTo(w * .8f, h * .38f) }
            }
        }
        drawPath(p, c, style = androidx.compose.ui.graphics.drawscope.Stroke(1.8.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
    }
}

/** The song table's Time column: room for "10:00" in either face (32 dp cut the original's times short, "3:3"). */
val TIME_COLUMN = 44.dp

/** The song table's head: Song, Artist, Album and Time over the columns [SongRow] lays out (its cover and, if numbered, its number first), a hairline under. */
@Composable
fun TableHead(numbered: Boolean = false, end: Dp = 0.dp) {
    Column(Modifier.widthIn(max = 1100.dp + end).fillMaxWidth().padding(bottom = 4.dp)) {
        androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 8.dp, end = end)) {
            androidx.compose.foundation.layout.Spacer(Modifier.width(if (numbered) 88.dp else 52.dp))
            BasicText("Song", style = pixel(12.sp, Ink.dim), modifier = Modifier.weight(1f))
            BasicText("Artist", style = pixel(12.sp, Ink.dim), modifier = Modifier.weight(.7f).padding(end = 12.dp))
            BasicText("Album", style = pixel(12.sp, Ink.dim), modifier = Modifier.weight(.6f).padding(end = 12.dp))
            BasicText("Time", style = pixel(12.sp, Ink.dim), maxLines = 1, softWrap = false, modifier = Modifier.padding(start = 16.dp).width(TIME_COLUMN))
        }
        androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.line))
    }
}

/** Three small bars rising and falling out of step: what's playing, in the row of its song. Still, at a low shape, while paused or with less motion. */
@Composable
fun PlayingBars(playing: Boolean, colour: androidx.compose.ui.graphics.Color = Ink.ink) {
    val less by Moves.less.collectAsState()
    val t = androidx.compose.animation.core.rememberInfiniteTransition(label = "bars")
    val a by t.animateFloat(.35f, 1f, androidx.compose.animation.core.infiniteRepeatable(tween(520, easing = androidx.compose.animation.core.LinearEasing), androidx.compose.animation.core.RepeatMode.Reverse), label = "a")
    val b by t.animateFloat(1f, .3f, androidx.compose.animation.core.infiniteRepeatable(tween(380, easing = androidx.compose.animation.core.LinearEasing), androidx.compose.animation.core.RepeatMode.Reverse), label = "b")
    val c by t.animateFloat(.5f, 1f, androidx.compose.animation.core.infiniteRepeatable(tween(610, easing = androidx.compose.animation.core.LinearEasing), androidx.compose.animation.core.RepeatMode.Reverse), label = "c")
    val moving = playing && !less
    androidx.compose.foundation.layout.Row(Modifier.height(14.dp), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(2.dp), verticalAlignment = androidx.compose.ui.Alignment.Bottom) {
        listOf(a to .55f, b to .85f, c to .4f).forEach { (live, still) ->
            androidx.compose.foundation.layout.Box(Modifier.width(3.dp).height((14 * (if (moving) live else still)).dp).clip(Ink.shape(50)).background(colour))
        }
    }
}

/**
 * An empty or waiting place in dots (2026-12-07, ink's own): a small field of round dots in a slow wave, a headline and a
 * line under it, where a page had one dim word. `moving`: the wave goes (a wait); still for a place that is simply empty.
 */
@Composable
fun DotEmpty(title: String, line: String = "", moving: Boolean = false, modifier: Modifier = Modifier) {
    val t by androidx.compose.animation.core.rememberInfiniteTransition(label = "empty").animateFloat(0f, 1f,
        androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(2400, easing = androidx.compose.animation.core.LinearEasing)), label = "wave")
    val less by Moves.less.collectAsState()
    androidx.compose.foundation.layout.Column(modifier.padding(vertical = 18.dp)) {
        androidx.compose.foundation.Canvas(Modifier.size(width = 132.dp, height = 60.dp)) {
            val cols = 11; val rows = 5
            val gap = size.width / cols
            for (j in 0 until rows) for (i in 0 until cols) {
                // a ridge of dots rising and falling across, the wave moving with `t`
                val phase = if (moving && !less) t * 2 * Math.PI else 0.0
                val h = (kotlin.math.sin(i * .7 - phase) * .5 + .5) * (rows - 1)
                val lit = j >= rows - 1 - h
                drawCircle(Ink.ink.copy(alpha = if (lit) .75f else .14f), 3.dp.toPx(), androidx.compose.ui.geometry.Offset(gap * (i + .5f), size.height * (j + .5f) / rows))
            }
        }
        BasicText(title, style = headline(22.sp), modifier = Modifier.padding(top = 12.dp))
        if (line.isNotEmpty()) BasicText(line, style = pixel(13.sp, Ink.mid), modifier = Modifier.padding(top = 4.dp))
    }
}

/** A black backing wider than its box by [by] each side: a pinned header over rows whose highlight reaches past the list's text (its hairline showed beside it). */
fun Modifier.blackBleed(by: androidx.compose.ui.unit.Dp = 20.dp): Modifier = drawBehind {
    val b = by.toPx()
    drawRect(Ink.black, topLeft = androidx.compose.ui.geometry.Offset(-b, 0f), size = androidx.compose.ui.geometry.Size(size.width + 2 * b, size.height))
}
