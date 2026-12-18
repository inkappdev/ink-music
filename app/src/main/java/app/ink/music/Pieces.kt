package app.ink.music

// From ink (the launcher): the marquee, the word you press, the coverless sleeve. Kept as ink has
// them, so the two read as one family.

import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.collectAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

fun clock(ms: Long): String {
    val s = (ms.coerceAtLeast(0) / 1000).toInt()
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60)
    else "%d:%02d".format(s / 60, s % 60)
}

/** The giant artist running off both edges; still while paused. A new artist drops and rises. */
@Composable
fun Marquee(artist: String, playing: Boolean, modifier: Modifier, size: androidx.compose.ui.unit.TextUnit = 150.sp, color: androidx.compose.ui.graphics.Color = Ink.ink) {
    AnimatedContent(
        targetState = artist.uppercase(),
        transitionSpec = {
            // no size animation: the lane is the same size whatever the name (resizing re-laid
            // the 230 px name out every frame of the change on the onn)
            (slideInVertically(tween(Motion.ENTER, easing = Motion.expo)) { it } togetherWith
                slideOutVertically(tween(Motion.EXIT, easing = Motion.expo)) { it }) using null
        },
        modifier = modifier,
        label = "marquee",
    ) { shown -> Drift(shown, headline(size, color).let { s -> Hand.display?.let { s.copy(fontFamily = it) } ?: s }, playing, Modifier.fillMaxWidth().padding(bottom = 4.dp)) }
}

/**
 * Text wider than the screen, sliding left in a seamless loop (the name, a gap, the name again).
 * Pausing eases it to a stop where it is and playing eases it back up from there: it never
 * jumps to the start or waits at it. Still, it asks for no frames.
 */
@Composable
private fun Drift(text: String, style: TextStyle, moving: Boolean, modifier: Modifier) {
    // as the desktop's (eww/scripts/marquee.py): the name and a gap (0.7 of the type's size, so
    // the repeats read apart) as one tile, repeated across, sliding a tile a loop at a screen
    // width every 22 seconds, endlessly, whether the name fits or not
    val measurer = rememberTextMeasurer()
    // measured once a name (the TV's warm-up measured it already: laying out 230 px type in the
    // frame the name changed was a 57 ms frame on the onn)
    val density = LocalDensity.current
    val key = Drawn.key(text, style, density)
    val laid = remember(key) { Drawn.laid(key) ?: measurer.measure(text, style, maxLines = 1, softWrap = false) }
    val gap = with(LocalDensity.current) { style.fontSize.toPx() * .7f }
    val tile = laid.size.width + gap
    var offset by remember { mutableFloatStateOf(0f) }
    val width = remember { FloatArray(1) }             // the page's width, px, for the speed
    val speed = remember { Animatable(if (moving) 1f else 0f) }

    LaunchedEffect(moving, tile) {
        coroutineScope {
            launch { speed.animateTo(if (moving) 1f else 0f, tween(Motion.ENTER, easing = Motion.expo)) }
            var last = -1L
            while (moving || speed.value > 0f) {
                withFrameNanos { now ->
                    if (last >= 0 && tile > 0f) offset = (offset + (now - last) / 1e9f * width[0] / 22f * speed.value) % tile
                    last = now
                }
            }
        }
    }

    // the name drawn once into a bitmap: type this big is past the glyph cache, so drawn as text
    // every frame each letter was a path again (20 ms a frame on the onn, over a 60 Hz frame);
    // a bitmap slides for nothing, and at fractions of a pixel (filtered), so it never steps
    // Drawn off the main thread (a 230 px name took frames to draw on the onn, a hitch every time
    // the marquee changed), and the last few kept, so a name come back to costs nothing
    val dir = LocalLayoutDirection.current
    // the bitmap with the name and size it was drawn for: only that one is drawn at this tile. A
    // bitmap kept from before a change (the phone turned: 150 sp upright, 84 sp sideways) drawn at
    // the new tile's spacing overlapped itself
    val big = Drawn.tooBig(laid)
    val drawn by produceState(Drawn.get(key)?.let { key to it }, key) {
        if (value?.first == key || big) return@produceState
        value = key to (Drawn.get(key) ?: kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            val w = kotlin.math.ceil(laid.size.width.toFloat()).toInt().coerceAtLeast(1)
            val h = laid.size.height.coerceAtLeast(1)
            ImageBitmap(w, h).also { b ->
                CanvasDrawScope().draw(density, dir, androidx.compose.ui.graphics.Canvas(b), Size(w.toFloat(), h.toFloat())) { drawText(laid) }
            }
        }.also { Drawn.put(key, it) })
    }
    // clipped to its page: the copies waiting off the edge mustn't draw over the apps tab. The
    // tiles are drawn once; each frame only moves the layer they're on
    Box(
        modifier.clipToBounds().height(with(density) { laid.size.height.toDp() })
            .onSizeChanged { width[0] = it.width.toFloat() },
    ) {
        Canvas(Modifier.fillMaxSize().graphicsLayer { translationX = -offset }) {
            val b = drawn?.takeIf { it.first == key }?.second
            if (text.isEmpty() || tile <= 0f) return@Canvas
            if (big) {   // too big a bitmap to draw: as text, slower but there
                var x = 0f
                while (x < size.width + tile) { drawText(laid, topLeft = Offset(x, 0f)); x += tile }
                return@Canvas
            }
            if (b == null) return@Canvas
            var x = 0f
            while (x < size.width + tile) {
                drawImage(b, topLeft = Offset(x, 0f))
                x += tile
            }
        }
    }
}

/**
 * Wider than its parent by the cutout's side padding, on each side where the cutout itself isn't
 * at this height: sideways the punch-hole is mid-edge, so the marquee along the bottom runs off
 * the screen's edge as it does upright, instead of stopping short of the hole's whole margin. Where
 * the hole is beside it, that side stays clear (never under a cutout).
 */
fun Modifier.bleedPastCutout(): Modifier = composed {
    val view = androidx.compose.ui.platform.LocalView.current
    val density = LocalDensity.current
    val dir = LocalLayoutDirection.current
    val sides = androidx.compose.foundation.layout.WindowInsets.statusBars
        .union(androidx.compose.foundation.layout.WindowInsets.displayCutout)
    val left = sides.getLeft(density, dir)
    val right = sides.getRight(density, dir)
    var bleed by remember { mutableStateOf(0 to 0) }   // px out to the left, to the right
    this.onGloballyPositioned { c ->
        val b = c.boundsInWindow()
        val holes = view.rootWindowInsets?.displayCutout?.boundingRects.orEmpty()
        fun clear(leftEdge: Boolean) = holes.none { r ->
            r.bottom > b.top && r.top < b.bottom && (if (leftEdge) r.left <= left else r.right >= view.width - right)
        }
        val now = (if (left > 0 && clear(true)) left else 0) to (if (right > 0 && clear(false)) right else 0)
        if (now != bleed) bleed = now
    }.layout { m, c ->
        val extra = bleed.first + bleed.second
        if (extra == 0 || !c.hasBoundedWidth) {
            val p = m.measure(c)
            return@layout layout(p.width, p.height) { p.place(0, 0) }
        }
        val p = m.measure(c.copy(minWidth = c.maxWidth + extra, maxWidth = c.maxWidth + extra))
        layout(c.maxWidth, p.height) { p.place(-bleed.first, 0) }
    }
}

/** The marquee's names as drawn, the last few (a TV's reel comes back round to them). */
private object Drawn {
    /** A name as drawn: its words, size, colour and face, and the screen's density and font scale (the face since 2026-11-25:
     *  another hand's name was given the old face's picture). */
    fun key(text: String, style: TextStyle, d: androidx.compose.ui.unit.Density) =
        "$text|${style.fontSize}|${style.color}|${style.fontFamily.hashCode()}|${d.density}|${d.fontScale}"

    private val kept = object : android.util.LruCache<String, ImageBitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, b: ImageBitmap) = b.width * b.height * 4
    }
    fun get(key: String): ImageBitmap? = kept.get(key)
    /** A long list of artists at 150 sp passes what Android will draw as one bitmap (100 MB) and throws. */
    fun tooBig(l: androidx.compose.ui.text.TextLayoutResult) = l.size.width.toLong() * l.size.height * 4 > 48L * 1024 * 1024
    fun put(key: String, b: ImageBitmap) { kept.put(key, b) }

    // and how each was laid out, so the name it changes to isn't measured in that frame
    private val layouts = android.util.LruCache<String, androidx.compose.ui.text.TextLayoutResult>(8)
    fun laid(key: String): androidx.compose.ui.text.TextLayoutResult? = layouts.get(key)
    fun keepLaid(key: String, l: androidx.compose.ui.text.TextLayoutResult) { layouts.put(key, l) }
}

/** A word you can press: brightness is the feedback (ink, 55% while held). `touch`: its press reaches that far past it (half across). */
@Composable
fun Word(text: String, style: androidx.compose.ui.text.TextStyle, modifier: Modifier = Modifier, touch: Dp = 0.dp, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val c by animateColorAsState(if (pressed) Ink.mid else style.color, tween(Motion.FADE), label = "word")
    BasicText(
        text, style = style.copy(color = c), maxLines = 1, overflow = TextOverflow.Ellipsis,
        modifier = modifier.clickable(src, indication = null, onClick = felt(then = onClick)).padding(vertical = touch, horizontal = touch / 2),
    )
}

/**
 * A record with no cover anywhere: ink draws its own sleeve, the album's name (or the song's)
 * in Archivo at the bottom of the plate, as the recap shows a coverless album by its name.
 */
@Composable
fun NameCover(name: String, side: Dp, modifier: Modifier = Modifier) {
    Box(modifier.size(side).background(Ink.plate).padding(side / 11), contentAlignment = Alignment.BottomStart) {
        BasicText(
            name.head(), style = headline((side.value / 7f).sp, Ink.mid),
            maxLines = 4, overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * The feather: where content runs behind something (a list under the mini player, under the tab
 * row), it fades out over `topSize` / `bottomSize` instead of ending on a cut. Its own opacity
 * masked (ink tv's list over the marquee), never a colour painted over it. `top` / `bottom` say
 * how much of each edge's fade is on (0 to 1): only where something is behind, so a list at its
 * top doesn't fade its first row.
 */
fun Modifier.feather(
    top: () -> Float, bottom: () -> Float,
    // a short fade (2026-10-25: subtler than ink tv's): it softens the edge, not a band
    topSize: Dp = 20.dp, bottomSize: Dp = 32.dp,
): Modifier = if (Device.tv) featherOnBlack(top, bottom, topSize, bottomSize) else this
    .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val h = size.height
        if (h <= 0f) return@drawWithContent
        val t = (topSize.toPx() * top()).coerceIn(0f, h / 2) / h
        val b = (bottomSize.toPx() * bottom()).coerceIn(0f, h / 2) / h
        if (t <= 0f && b <= 0f) return@drawWithContent
        val stops = buildList {
            add(0f to if (t > 0f) androidx.compose.ui.graphics.Color.Transparent else Ink.black)
            if (t > 0f) add(t to Ink.black)
            if (b > 0f) add(1f - b to Ink.black)
            add(1f to if (b > 0f) androidx.compose.ui.graphics.Color.Transparent else Ink.black)
        }.toTypedArray()
        drawRect(androidx.compose.ui.graphics.Brush.verticalGradient(*stops), blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
    }

/**
 * The feather on a TV: black drawn over the edges, fading in, rather than the list's own opacity masked (2026-11-10).
 * On black it looks the same, and it needs no copy of the list in a layer of its own each frame (the onn's scrolling).
 */
private fun Modifier.featherOnBlack(top: () -> Float, bottom: () -> Float, topSize: Dp, bottomSize: Dp): Modifier = drawWithContent {
    drawContent()
    val h = size.height
    if (h <= 0f) return@drawWithContent
    val t = (topSize.toPx() * top()).coerceIn(0f, h / 2)
    val b = (bottomSize.toPx() * bottom()).coerceIn(0f, h / 2)
    val black = Ink.black
    val clear = androidx.compose.ui.graphics.Color.Transparent
    if (t > 0f) drawRect(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(black, clear), startY = 0f, endY = t), size = androidx.compose.ui.geometry.Size(size.width, t))
    if (b > 0f) drawRect(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(clear, black), startY = h - b, endY = h),
        topLeft = androidx.compose.ui.geometry.Offset(0f, h - b), size = androidx.compose.ui.geometry.Size(size.width, b))
}

/** A scrolling list's feather: each edge on while there's more of the list that way, easing on and off. */
@Composable
fun Modifier.feather(state: androidx.compose.foundation.gestures.ScrollableState, topSize: Dp = 20.dp, bottomSize: Dp = 32.dp): Modifier {
    val top by androidx.compose.animation.core.animateFloatAsState(if (state.canScrollBackward) 1f else 0f, tween(Motion.FADE), label = "top")
    val bottom by androidx.compose.animation.core.animateFloatAsState(if (state.canScrollForward) 1f else 0f, tween(Motion.FADE), label = "bottom")
    return feather({ top }, { bottom }, topSize, bottomSize)
}

/** A page's list on a TV softened where it runs out of view, as its places' lists are (a page's cards were cut hard under its close row,
 * 2026-12-18); elsewhere as it is (a phone's pages soften at their frosted bar). */
@Composable
fun Modifier.tvFeather(state: androidx.compose.foundation.gestures.ScrollableState): Modifier = if (Device.tv) feather(state, 28.dp, 44.dp) else this


/**
 * The soft try (2026-12-04): covers and controls with rounded corners. A cover's corners are a percent of its side, so a
 * thumbnail and a full-width cover are rounded alike.
 */
object Soft { val COVER get() = if (Ink.square) 0 else 7 }
fun Modifier.soft(): Modifier = this.clip(Ink.shape(Soft.COVER))

/** A control as a pill: filled (ink, black word) for the one thing a page wants done, else a hairline round it; `off`, dimmed (a switch that is off). */
@Composable
fun Pill(text: String, modifier: Modifier = Modifier, filled: Boolean = false, off: Boolean = false, onClick: () -> Unit) {
    val shape = Ink.shape(50)
    val src = remember { MutableInteractionSource() }
    // a TV: the pill the remote's on has a ring round it, off its edge (a filled one showed no change)
    var on by remember { mutableStateOf(false) }
    BasicText(
        // the hand's case: as written in dot matrix, ink's capitals in original ink (its "Play" stood mixed-case among capitals)
        text.head(), maxLines = 1, overflow = TextOverflow.Ellipsis,
        // centred: a pill given a share of a row's width (play, shuffle and mix, one size each) has its word in the middle
        style = (if (filled) headline(14.sp, Ink.black) else headline(14.sp, if (off) Ink.dim else Ink.ink)).copy(textAlign = androidx.compose.ui.text.style.TextAlign.Center),
        modifier = modifier.then(if (!Device.tv) Modifier else Modifier.onFocusChanged { on = it.hasFocus }
            .drawBehind { if (on) { val g = 5.dp.toPx(); drawRoundRect(Ink.ink, androidx.compose.ui.geometry.Offset(-g, -g),
                androidx.compose.ui.geometry.Size(size.width + 2 * g, size.height + 2 * g),
                androidx.compose.ui.geometry.CornerRadius(if (Ink.square) 0f else size.height / 2 + g), style = androidx.compose.ui.graphics.drawscope.Stroke(2.5.dp.toPx())) } })
            .pressScale().clip(shape).then(if (filled) Modifier.background(Ink.ink) else Modifier.background(Ink.raised).border(1.dp, if (off) Ink.line else Ink.mid, shape))
            .clickable(src, indication = null, onClick = felt(then = onClick)).padding(horizontal = 20.dp, vertical = 11.dp),
    )
}

/** A choice as a small hairline pill, the chosen one lit (brighter word and border); `act`, a thing to do rather than a choice, at 70% when not lit. */
@Composable
fun Chip(text: String, lit: Boolean, modifier: Modifier = Modifier, act: Boolean = false, centred: Boolean = false, onClick: () -> Unit) {
    val shape = Ink.shape(50)
    // `centred`: its word in the middle of the width it's given (a row of them sharing it)
    BasicText(text, maxLines = 1, style = pixel(14.sp, if (lit) Ink.ink else if (act) Ink.mid else Ink.dim)
        .let { if (centred) it.copy(textAlign = androidx.compose.ui.text.style.TextAlign.Center) else it },
        modifier = modifier.pressScale().clip(shape).border(1.dp, if (lit) Ink.mid else Ink.line, shape)
            .clickable(remember { MutableInteractionSource() }, indication = null, onClick = felt(then = onClick)).padding(horizontal = 14.dp, vertical = 11.dp))
}

/**
 * A halftone shadow: two rows of round dots under a cover, fading and thinning down (the DOT MATRIX's own dot as depth,
 * no blur). Only under covers wide enough to float (a thumbnail would only be noisy). Drawn before the clip, so outside it.
 */
fun Modifier.dotShadow(): Modifier = this.drawBehind {
    if (Ink.square || size.width < 110.dp.toPx()) return@drawBehind
    val pitch = 5.dp.toPx()
    // two rows, inside the 8 dp a cover leaves above its name
    for (row in 0 until 2) {
        val y = size.height + (2.5f + row * 4f).dp.toPx()
        val inset = (row + 1) * pitch                 // each row a step narrower: a shadow's taper
        val a = .30f - row * .14f
        val r = (1.4f - row * .4f).dp.toPx()
        var x = inset
        while (x <= size.width - inset) { drawCircle(Ink.ink.copy(alpha = a), r, androidx.compose.ui.geometry.Offset(x, y)); x += pitch }
    }
}

/**
 * A press felt in the picture (the soft look, 2026-12-04): the thing shrinks 3% under a finger and eases back on ink's
 * curve; it lets go the moment a finger turns into a scroll. Only watches (the first pass), so every tap works as before.
 * Not with less motion.
 */
fun Modifier.pressScale(): Modifier = composed {
    var down by remember { mutableStateOf(false) }
    val less by Moves.less.collectAsState()
    val scale by animateFloatAsState(if (down && !less) .97f else 1f, tween(if (down) Motion.EXIT else Motion.ENTER, easing = Motion.expo), label = "press")
    this.pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                val e = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                val c = e.changes.firstOrNull() ?: continue
                if (!c.pressed) down = false
                else if (!c.previousPressed) down = true
                // a finger that has travelled is a scroll's
                else if (kotlin.math.abs(c.position.x - c.previousPosition.x) + kotlin.math.abs(c.position.y - c.previousPosition.y) > 6f) down = false
            }
        }
    }.graphicsLayer { scaleX = scale; scaleY = scale }
}

/**
 * A cover on its way (the soft look, 2026-12-04): a grid of faint dots lit in a slow ripple across it, in place of plain
 * black. Not under 80 dp (a thumbnail would only flicker), and still with less motion.
 */
@Composable
fun DotLoading(modifier: Modifier = Modifier) {
    val less by Moves.less.collectAsState()
    val t = androidx.compose.animation.core.rememberInfiniteTransition(label = "loading").animateFloat(
        0f, 1f, androidx.compose.animation.core.infiniteRepeatable(tween(1_600, easing = androidx.compose.animation.core.LinearEasing)), label = "ripple",
    )
    androidx.compose.foundation.Canvas(modifier.fillMaxSize()) {
        if (size.minDimension < 80.dp.toPx()) return@Canvas
        val pitch = 12.dp.toPx(); val r = 1.6.dp.toPx()
        val reach = size.width + size.height
        var y = pitch / 2
        while (y < size.height) {
            var x = pitch / 2
            while (x < size.width) {
                val wave = if (less) .5f else (kotlin.math.sin((t.value - (x + y) / reach) * 2 * Math.PI.toFloat()) * .5f + .5f)
                drawCircle(Ink.ink.copy(alpha = .06f + .16f * wave), r, androidx.compose.ui.geometry.Offset(x, y))
                x += pitch
            }
            y += pitch
        }
    }
}
