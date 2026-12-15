package app.ink.music

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.draw.clip
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.size
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Close, wherever there's one: the down chevron, as the phone's (PlayerPage's CLOSE). */
private val CLOSE = listOf("##...##", ".##.##.", "..###..", "...#...")
/** Back: close's chevron turned to the left. */
val BACK_ARROW = listOf("...#", "..##", ".##.", "##..", ".##.", "..##", "...#")

/** The player's controls as pixels, the phone's: play and pause nine high, back and next seven (at 3 dp). */
val BACK = listOf("#...#", "#..##", "#.###", "#####", "#.###", "#..##", "#...#")
val PLAY = listOf("#....", "##...", "###..", "####.", "#####", "####.", "###..", "##...", "#....")
val PAUSE = listOf("##.##", "##.##", "##.##", "##.##", "##.##", "##.##", "##.##", "##.##", "##.##")
/** The volume's knob: a pixel pill, 4 wide, 7 tall. */
private val KNOB = listOf(".##.", "####", "####", "####", "####", "####", ".##.")
/** Open (the player, the whole window): close's chevron turned up. */
val OPEN_UP = listOf("...#...", "..###..", ".##.##.", "##...##")
/** Open's chevron turned to the left: the player opening out of the now column, across the page beside it. */
val OPEN_LEFT = listOf("...#", "..##", ".##.", "##..", ".##.", "..##", "...#")
/** And to the right: the player, opened out of the now column, going back into it. */
val BACK_RIGHT = listOf("#...", "##..", ".##.", "..##", ".##.", "##..", "#...")

/**
 * A cover that opens the player: under the mouse a pixel arrow on a black tab, and the hand, so it's plain a click makes
 * it the whole window (2026-10-29). An arrow points where its thing goes (2026-11-10): ↑ at its foot, the player rising
 * over the page; [left], the now column's cover on the window's right, ← at its left edge sliding in right to left, the
 * player opening out across the page (and going back by →).
 */
@Composable
fun Opens(modifier: Modifier, onOpen: () -> Unit, left: Boolean = false, content: @Composable () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val over by src.collectIsHoveredAsState()
    Box(modifier.hoverable(src).pointerHoverIcon(androidx.compose.ui.input.pointer.PointerIcon(java.awt.Cursor(java.awt.Cursor.HAND_CURSOR)))
        .clickable(src, indication = null, onClick = felt(then = onOpen))) {
        content()
        // the soft look (2026-12-07): the cover dims a little and a round pill with a smooth arrow fades up in its middle
        // (the black tab and pixel arrow were the old look)
        androidx.compose.animation.AnimatedVisibility(over, Modifier.matchParentSize(),
            enter = androidx.compose.animation.fadeIn(tween(Motion.ENTER, easing = Motion.expo)), exit = androidx.compose.animation.fadeOut(tween(Motion.EXIT, easing = Motion.expo))) {
            Box(Modifier.fillMaxSize().background(Ink.black.copy(alpha = .35f)), contentAlignment = Alignment.Center) {
                Box(Modifier.size(30.dp).clip(androidx.compose.foundation.shape.CircleShape).background(Ink.black.copy(alpha = .7f))
                    .border(1.dp, Ink.ink.copy(alpha = .25f), androidx.compose.foundation.shape.CircleShape), contentAlignment = Alignment.Center) {
                    Chevron(if (left) 'l' else 'u', Ink.ink, size = 20.dp)
                }
            }
        }
    }
}

/** A pixel chevron, its rows drawn across `w` by `h`. */
@Composable
fun Chevron(rows: List<String>, w: Dp, h: Dp, colour: Color = Ink.ink) {
    androidx.compose.foundation.Canvas(Modifier.size(w, h)) {
        val cell = size.width / rows[0].length
        rows.forEachIndexed { r, row -> row.forEachIndexed { c, ch ->
            if (ch == '#') drawRect(colour, androidx.compose.ui.geometry.Offset(c * cell, r * cell), androidx.compose.ui.geometry.Size(cell, cell))
        } }
    }
}

val NEXT = listOf("#...#", "##..#", "###.#", "#####", "###.#", "##..#", "#...#")
/** Shuffle and repeat (at 2 dp): two crossing ways; a loop, a lit pixel in it for repeat one. */
private val SHUFFLE = listOf("........#..", "##....#####", "..#..#..#..", "...##......", "..#..#..#..", "##....#####", "........#..")
private val REPEAT = listOf("..#........", ".##########", "#.#.......#", "#.........#", "#.......#.#", "##########.", "........#..")
private val REPEAT_ONE = listOf("..#........", ".##########", "#.#.......#", "#....#....#", "#.......#.#", "##########.", "........#..")
/** The pixel speaker (the phone's): a cabinet, its tweeter over its woofer. */
val SPEAKER = listOf(
    "##########", "#........#", "#...##...#", "#...##...#", "#........#", "#..####..#", "#.#....#.#",
    "#.#.##.#.#", "#.#.##.#.#", "#.#....#.#", "#..####..#", "#........#", "##########",
)
/** Volume's: a small speaker, sounding (or muted, a cross where its sound would be). */
private val PLUS_PX = listOf("..#..", "..#..", "#####", "..#..", "..#..")
private val STOP_PX = listOf("#####", "#####", "#####", "#####", "#####")
private val LOUD = listOf("...#.....", "..##..#..", "####...#.", "####.#.#.", "####...#.", "..##..#..", "...#.....")
private val MUTED = listOf("...#.....", "..##.....", "####.#.#.", "####..#..", "####.#.#.", "..##.....", "...#.....")
/** Find: a lens and its handle. */
val SEARCH = listOf(".###...", "#...#..", "#...#..", "#...#..", ".####..", ".....#.", "......#")
/** The whole screen: four corners out; and back in. */
val FULL = listOf("###.###", "#.....#", "#.....#", ".......", "#.....#", "#.....#", "###.###")
val UNFULL = listOf("#.....#", "##...##", ".......", ".......", ".......", "##...##", "#.....#")

/**
 * Tuck the now column away, down into the bar along the foot; and bring it back up (2026-11-10, Bronson: they were
 * > and <, which also meant back, slide a row and the player's way). An arrow points where its thing goes.
 */
val TUCK = listOf("##...##", ".##.##.", "..###..", "...#...")
val UNTUCK = listOf("...#...", "..###..", ".##.##.", "##...##")


/**
 * A control drawn smooth (the soft look, 2026-12-07; the pixel sprites above are the older hand's): play and pause on a filled
 * ink disc, the rest as round-ended strokes and soft triangles. `kind` is prev, next, play, pause, shuffle, repeat, repeat1,
 * loud or muted; the mouse brightens it a step, a press shrinks it, a tooltip says what it does as [Pixel]'s does.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun Glyph(kind: String, name: String, colour: Color, modifier: Modifier = Modifier, size: Dp = 20.dp, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val over by src.collectIsHoveredAsState()
    val c by animateColorAsState(if (over) brighter(colour) else colour, tween(Motion.FADE), label = name)
    val disc = kind == "play" || kind == "pause"
    // the original look (square and flat): the pixel sprites, as ink's first controls were and the phone's original player is
    // (2026-12-15, Bronson: the player's page in original ink); the rest, no sprite of their own, drawn smooth as ever
    val sprite = if (!Ink.square) null else when (kind) {
        "play" -> PLAY; "pause" -> PAUSE; "prev" -> BACK; "next" -> NEXT; "shuffle" -> SHUFFLE; "repeat" -> REPEAT
        "repeat1" -> REPEAT_ONE; "loud" -> LOUD; "muted" -> MUTED; "stop" -> STOP_PX; "full" -> FULL; "unfull" -> UNFULL; "plus" -> PLUS_PX
        else -> null
    }
    if (sprite != null) {
        val most = maxOf(sprite.size, sprite.maxOf { it.length })
        val cell = maxOf(1, kotlin.math.round(size.value * .8f / most).toInt()).dp
        androidx.compose.foundation.TooltipArea(
            tooltip = { Said(name) }, modifier = modifier, delayMillis = 500,
            tooltipPlacement = androidx.compose.foundation.TooltipPlacement.CursorPoint(offset = androidx.compose.ui.unit.DpOffset(0.dp, 20.dp)),
        ) {
            Box(Modifier.semantics { contentDescription = name; role = androidx.compose.ui.semantics.Role.Button }
                .pressScale(src).hoverable(src).clickable(src, indication = null, onClick = felt(then = onClick)).padding(6.dp).size(size),
                contentAlignment = Alignment.Center) { Sprite(sprite, c, cell) }
        }
        return
    }
    androidx.compose.foundation.TooltipArea(
        tooltip = { Said(name) }, modifier = modifier, delayMillis = 500,
        tooltipPlacement = androidx.compose.foundation.TooltipPlacement.CursorPoint(offset = androidx.compose.ui.unit.DpOffset(0.dp, 20.dp)),
    ) {
        androidx.compose.foundation.Canvas(
            Modifier.semantics { contentDescription = name; role = androidx.compose.ui.semantics.Role.Button }
                .pressScale(src).hoverable(src).clickable(src, indication = null, onClick = felt(then = onClick)).padding(6.dp).size(size),
        ) {
            val w = this.size.width; val h = this.size.height
            val stroke = androidx.compose.ui.graphics.drawscope.Stroke(1.7.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round)
            fun tri(x0: Float, x1: Float, fill: Color) = drawPath(androidx.compose.ui.graphics.Path().apply {
                moveTo(x0, h * .18f); lineTo(x1, h * .5f); lineTo(x0, h * .82f); close()
            }, fill)
            fun line(x0: Float, y0: Float, x1: Float, y1: Float) = drawLine(c, androidx.compose.ui.geometry.Offset(x0, y0), androidx.compose.ui.geometry.Offset(x1, y1), stroke.width, androidx.compose.ui.graphics.StrokeCap.Round)
            when (kind) {
                "play", "pause" -> {
                    drawCircle(c, w / 2)
                    val k = Ink.black
                    if (kind == "play") drawPath(androidx.compose.ui.graphics.Path().apply {
                        moveTo(w * .42f, h * .3f); lineTo(w * .72f, h * .5f); lineTo(w * .42f, h * .7f); close()
                    }, k)
                    else { drawRoundRect(k, androidx.compose.ui.geometry.Offset(w * .35f, h * .3f), androidx.compose.ui.geometry.Size(w * .1f, h * .4f), androidx.compose.ui.geometry.CornerRadius(w * .04f))
                        drawRoundRect(k, androidx.compose.ui.geometry.Offset(w * .55f, h * .3f), androidx.compose.ui.geometry.Size(w * .1f, h * .4f), androidx.compose.ui.geometry.CornerRadius(w * .04f)) }
                }
                "plus" -> { line(w * .5f, h * .15f, w * .5f, h * .85f); line(w * .15f, h * .5f, w * .85f, h * .5f) }
                "stop" -> drawRoundRect(c, androidx.compose.ui.geometry.Offset(w * .22f, h * .22f), androidx.compose.ui.geometry.Size(w * .56f, h * .56f), androidx.compose.ui.geometry.CornerRadius(w * .1f))
                "prev" -> { tri(w * .9f, w * .3f, c); line(w * .12f, h * .22f, w * .12f, h * .78f) }
                "next" -> { tri(w * .1f, w * .7f, c); line(w * .88f, h * .22f, w * .88f, h * .78f) }
                "shuffle" -> {
                    drawPath(androidx.compose.ui.graphics.Path().apply { moveTo(w * .05f, h * .3f); lineTo(w * .3f, h * .3f); cubicTo(w * .55f, h * .3f, w * .45f, h * .7f, w * .7f, h * .7f); lineTo(w * .88f, h * .7f) }, c, style = stroke)
                    drawPath(androidx.compose.ui.graphics.Path().apply { moveTo(w * .05f, h * .7f); lineTo(w * .3f, h * .7f); cubicTo(w * .55f, h * .7f, w * .45f, h * .3f, w * .7f, h * .3f); lineTo(w * .88f, h * .3f) }, c, style = stroke)
                    line(w * .76f, h * .2f, w * .9f, h * .3f); line(w * .76f, h * .4f, w * .9f, h * .3f)
                    line(w * .76f, h * .6f, w * .9f, h * .7f); line(w * .76f, h * .8f, w * .9f, h * .7f)
                }
                "repeat", "repeat1" -> {
                    // the loop open at the top right, where the arrow ends it (a black patch over a closed loop showed as a
                    // square on the bar's tinted card)
                    val l = w * .08f; val r = w * .92f; val t = h * .24f; val bt = h * .76f; val rad = h * .26f
                    fun box(x: Float, y: Float) = androidx.compose.ui.geometry.Rect(x, y, x + 2 * rad, y + 2 * rad)
                    drawPath(androidx.compose.ui.graphics.Path().apply {
                        moveTo(w * .82f, t); lineTo(r - rad, t); arcTo(box(r - 2 * rad, t), -90f, 90f, false)
                        lineTo(r, bt - rad); arcTo(box(r - 2 * rad, bt - 2 * rad), 0f, 90f, false)
                        lineTo(l + rad, bt); arcTo(box(l, bt - 2 * rad), 90f, 90f, false)
                        lineTo(l, t + rad); arcTo(box(l, t), 180f, 90f, false)
                        lineTo(w * .74f, t)
                    }, c, style = stroke)
                    line(w * .6f, h * .1f, w * .74f, h * .24f); line(w * .6f, h * .38f, w * .74f, h * .24f)
                    if (kind == "repeat1") drawCircle(c, 1.6.dp.toPx(), androidx.compose.ui.geometry.Offset(w * .5f, h * .5f))
                }
                "cast" -> {
                    drawRoundRect(c, androidx.compose.ui.geometry.Offset(w * .22f, h * .08f), androidx.compose.ui.geometry.Size(w * .56f, h * .84f), androidx.compose.ui.geometry.CornerRadius(w * .1f), style = stroke)
                    drawCircle(c, w * .1f, androidx.compose.ui.geometry.Offset(w * .5f, h * .62f), style = stroke)
                    drawCircle(c, w * .035f, androidx.compose.ui.geometry.Offset(w * .5f, h * .26f))
                }
                // the sidebar, as Finder's and Music's: a chevron there read as a second back button
                "sidebar" -> {
                    drawRoundRect(c, androidx.compose.ui.geometry.Offset(w * .06f, h * .14f), androidx.compose.ui.geometry.Size(w * .88f, h * .72f), androidx.compose.ui.geometry.CornerRadius(w * .14f), style = stroke)
                    line(w * .38f, h * .14f, w * .38f, h * .86f)
                }
                "mini" -> {
                    drawRoundRect(c, androidx.compose.ui.geometry.Offset(w * .06f, h * .16f), androidx.compose.ui.geometry.Size(w * .88f, h * .68f), androidx.compose.ui.geometry.CornerRadius(w * .1f), style = stroke)
                    drawRoundRect(c, androidx.compose.ui.geometry.Offset(w * .5f, h * .5f), androidx.compose.ui.geometry.Size(w * .34f, h * .24f), androidx.compose.ui.geometry.CornerRadius(w * .04f))
                }
                "full", "unfull" -> {
                    val a = if (kind == "full") 0f else .2f   // corners out, or in
                    for ((sx, sy) in listOf(0 to 0, 1 to 0, 0 to 1, 1 to 1)) {
                        val x = if (sx == 0) w * (.1f + a) else w * (.9f - a); val y = if (sy == 0) h * (.1f + a) else h * (.9f - a)
                        val dx = if (sx == 0) w * .24f else -w * .24f; val dy = if (sy == 0) h * .24f else -h * .24f
                        val sign = if (kind == "full") 1f else -1f
                        line(x, y, x + dx * sign, y); line(x, y, x, y + dy * sign)
                    }
                }
                "loud", "muted" -> {
                    drawPath(androidx.compose.ui.graphics.Path().apply { moveTo(w * .08f, h * .4f); lineTo(w * .28f, h * .4f); lineTo(w * .5f, h * .2f); lineTo(w * .5f, h * .8f); lineTo(w * .28f, h * .6f); lineTo(w * .08f, h * .6f); close() }, c)
                    if (kind == "loud") {
                        drawArc(c, -45f, 90f, false, androidx.compose.ui.geometry.Offset(w * .35f, h * .3f), androidx.compose.ui.geometry.Size(w * .3f, h * .4f), style = stroke)
                        drawArc(c, -50f, 100f, false, androidx.compose.ui.geometry.Offset(w * .4f, h * .12f), androidx.compose.ui.geometry.Size(w * .5f, h * .76f), style = stroke)
                    } else { line(w * .66f, h * .38f, w * .9f, h * .62f); line(w * .66f, h * .62f, w * .9f, h * .38f) }
                }
            }
        }
    }
}

/** The off things' brightness among the controls (shuffle, repeat off). */
private val OFF get() = Ink.dim

/**
 * What's played with, drawn (the phone's row): play in the middle, the biggest; back and next either side; shuffle
 * and repeat a size smaller at the ends, lit when on. `small`: back, play and next alone (the foot bar).
 */
@Composable
fun Controls(n: Player.Now, modifier: Modifier = Modifier, small: Boolean = false, both: Boolean = !small) {
    val shuffle by Player.shuffle.collectAsState()
    val repeat by Player.repeat.collectAsState()
    val side = if (small) 20.dp else 24.dp
    Row(modifier, horizontalArrangement = if (small) Arrangement.spacedBy(6.dp) else Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        // the bar's play button in the middle of the card: stop sits to its right alone, so the same room at the left
        if (small) Spacer(Modifier.width(30.dp))
        // shuffle and repeat too where there's room (the bar too since 2026-11-12, a tester: shuffle a click away)
        if (both) Glyph("shuffle", if (shuffle) "shuffle, on" else "shuffle, off", if (shuffle) Ink.ink else OFF, Modifier.padding(end = if (small) 6.dp else 0.dp), side) { Player.shuffle() }
        Glyph("prev", "back", Ink.ink, size = side) { Player.previous() }
        Glyph(if (n.playing) "pause" else "play", if (n.playing) "pause" else "play", Ink.ink, size = if (small) 34.dp else 46.dp) { Player.toggle() }
        Glyph("next", "next", Ink.ink, size = side) { Player.next() }
        // stop: the queue emptied and the bar gone (2026-12-07, Bronson)
        Glyph("stop", "stop", Ink.mid, Modifier.padding(start = if (small) 2.dp else 0.dp), side - 4.dp) { Player.stop() }
        if (both) Glyph(
            if (repeat == 2) "repeat1" else "repeat",
            when (repeat) { 2 -> "repeat one"; 0 -> "repeat, off"; else -> "repeat, on" },
            if (repeat != 0) Ink.ink else OFF, Modifier.padding(start = if (small) 6.dp else 0.dp), side,
        ) { Player.repeat() }
    }
}

/**
 * Volume: the small speaker (a click mutes), and a line filling to the level as the song's line fills (click or
 * drag along it), the level beside it. On a speaker, the speaker's own. ↑ and ↓ step it too. [shrinks]: the line
 * gives up width, rather than what's beside the volume being squeezed, where the row hasn't [line]'s room. The wheel
 * anywhere over it steps it, 2 a notch, up or right louder (2026-11-10).
 */
@Composable
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
fun Volume(modifier: Modifier = Modifier, line: Dp = 120.dp, shrinks: Boolean = false) {
    val mine by Player.volume.collectAsState()
    val muted by Player.muted.collectAsState()
    val speaker by Casting.volume.collectAsState()
    val on by Casting.on.collectAsState()
    val level = if (on != null) ((speaker ?: 0f) * 100).toInt() else mine
    var dragging by remember { mutableStateOf<Int?>(null) }
    val shown = dragging ?: level
    val quiet = on == null && muted
    // the wheel's aim (a fraction, so a trackpad's small steps add up) and when, so quick notches add up while the
    // level catches up with them
    val aim = remember { floatArrayOf(0f) }
    val last = remember { longArrayOf(0L) }
    Row(modifier.onPointerEvent(PointerEventType.Scroll) { e ->
        val d = e.changes.first().scrollDelta
        val step = if (kotlin.math.abs(d.x) > kotlin.math.abs(d.y)) d.x else -d.y
        if (step == 0f) return@onPointerEvent
        val now = System.currentTimeMillis()
        val from = if (now - last[0] < 700) aim[0] else (if (quiet) 0 else level).toFloat()
        aim[0] = (from + step * 2).coerceIn(0f, 100f); last[0] = now
        val to = aim[0].toInt()
        if (to != level || quiet) Player.volume(to)
        e.changes.forEach { it.consume() }
    }, verticalAlignment = Alignment.CenterVertically) {
        Glyph(if (quiet || shown == 0) "muted" else "loud", if (quiet) "unmute" else "mute", if (quiet) OFF else Ink.mid, size = 18.dp) {
            if (on == null) Player.mute() else Player.volume(0)
        }
        val src = remember { MutableInteractionSource() }
        val over by src.collectIsHoveredAsState()
        androidx.compose.foundation.layout.BoxWithConstraints(
            (if (shrinks) Modifier.weight(1f, fill = false) else Modifier).width(line).height(17.dp).hoverable(src)
                .pointerHoverIcon(androidx.compose.ui.input.pointer.PointerIcon(java.awt.Cursor(java.awt.Cursor.HAND_CURSOR)))
                .pointerInput(Unit) { detectTapGestures { Player.volume((it.x / size.width * 100).toInt()) } }
                .pointerInput(Unit) {
                    // heard as it's dragged (the player's own glide between), kept once let go
                    fun at(x: Float) = (x / size.width * 100).toInt().coerceIn(0, 100)
                    detectHorizontalDragGestures(
                        onDragStart = { dragging = at(it.x).also { v -> Player.volume(v, keep = false) } },
                        onDragEnd = { dragging?.let { Player.volume(it) }; dragging = null },
                        onDragCancel = { dragging?.let { Player.volume(it) }; dragging = null },
                    ) { c, _ -> c.consume(); val v = at(c.position.x); if (v != dragging) { dragging = v; Player.volume(v, keep = false) } }
                },
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.line)) {
                Box(Modifier.fillMaxWidth(if (quiet) 0f else shown / 100f).height(1.dp).background(if (dragging != null) Ink.ink else Ink.mid))
            }
            // the knob to take hold of (2026-10-29), on Silkscreen's grid like the
            // controls: a pixel pill at the line's end, a step brighter under the mouse, ink while dragged
            val at = if (quiet) 0f else shown / 100f
            val knob = if (dragging != null) Ink.ink else if (over) brighter(Ink.mid) else Ink.mid
            androidx.compose.foundation.Canvas(Modifier.offset(x = maxWidth * at - 6.dp).size(12.dp)) { if (Ink.square) drawRect(knob) else drawCircle(knob) }
        }
        Spacer(Modifier.width(10.dp))
        // on one line whatever the room (2026-11-17, Bronson: at half the screen "100" stood as 1, 0, 0 down the knob)
        BasicText(if (quiet) "muted" else "$shown", style = pixel(12.sp, if (dragging != null) Ink.ink else Ink.mid), maxLines = 1, softWrap = false)
    }
}

/**
 * The way out of what rose over the page (a page and its trail, the player, the signal band): ↓, at its top right, lit
 * so it's found at once (2026-11-10, the arrows made one rule: an arrow points where its thing goes).
 */
@Composable
fun CloseArrow(modifier: Modifier = Modifier, onClick: () -> Unit) = Chevron('d', Ink.ink, modifier, 24.dp, onClick)

/**
 * A pixel control: a step brighter under the mouse, dimmer while pressed (as a word is), its name for a screen reader,
 * and that name said beside the mouse when it rests there a moment (2026-11-12, Bronson: a drawn control should say
 * what it does): a black box on a hairline, the pixel font, as ink says everything.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun Pixel(rows: List<String>, name: String, colour: Color, modifier: Modifier = Modifier, cell: Dp = 2.dp, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val over by src.collectIsHoveredAsState()
    val c by animateColorAsState(if (pressed) Ink.mid else if (over) brighter(colour) else colour, tween(Motion.FADE), label = name)
    androidx.compose.foundation.TooltipArea(
        tooltip = { Said(name) },
        modifier = modifier,
        delayMillis = 500,
        tooltipPlacement = androidx.compose.foundation.TooltipPlacement.CursorPoint(offset = androidx.compose.ui.unit.DpOffset(0.dp, 20.dp)),
    ) {
        Box(
            Modifier.semantics { contentDescription = name; role = androidx.compose.ui.semantics.Role.Button }
                .hoverable(src).clickable(src, indication = null, onClick = felt(then = onClick)).padding(horizontal = cell * 4, vertical = cell * 6),
        ) { Sprite(rows, c, cell) }
    }
}

/** What a control does, said beside the mouse ([Pixel]). */
@Composable
private fun Said(name: String) = Box(
    Modifier.clip(Ink.shape(18.dp)).background(Ink.high).border(1.dp, Ink.line, Ink.shape(18.dp)).padding(horizontal = 8.dp, vertical = 5.dp),
) { BasicText(name.lowercase(), style = pixel(12.sp, Ink.ink)) }

/** One step up ink's brightness: off (35%) to 70%, 70% to ink. */
fun brighter(c: Color): Color = when {
    c.alpha < Ink.mid.alpha - .01f -> c.copy(alpha = Ink.mid.alpha)
    else -> c.copy(alpha = 1f)
}
