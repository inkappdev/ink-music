package app.ink.music

import androidx.compose.ui.draw.drawWithContent
import androidx.compose.animation.core.VectorConverter
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.draw.drawBehind
import android.content.Context
import android.net.ConnectivityManager
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import androidx.compose.animation.core.animateRectAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.onFocusedBoundsChanged
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusTarget
import androidx.compose.foundation.focusGroup
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.key
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.net.Inet4Address
import java.net.ServerSocket
import java.net.Socket

/** What this device is called in what's shown: "phone", or "tv" on a TV ("kept on this tv", "this tv, its own sound"). */
object Device {
    @Volatile var tv = false
    val word: String get() = if (tv) "tv" else "phone"
}

/** On a TV (Android TV / Google TV): always sideways, steered by a remote. */
fun isTv(c: Context) = c.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_LEANBACK)

@Composable
fun onTv() = isTv(LocalContext.current)

/**
 * On a TV, a screen that lights its own controls ([tvLit]): the player, whose look behind showed the screen-wide dim's
 * lit place as a lighter square over the controls (2026-11-03: harsh, and out of place). While one is up the dim is off.
 */
val LocalTvOwnLight = androidx.compose.runtime.staticCompositionLocalOf { false }

/**
 * Selection as brightness on the control itself, inside a screen that lights its own ([LocalTvOwnLight]): at 55% till
 * the remote is on it, then whole, on ink's curve. No square, nothing drawn round it. Before the control's own
 * clickable, so it hears that one's focus.
 */
@Composable
fun Modifier.tvLit(): Modifier {
    if (!LocalTvOwnLight.current) return this
    var on by remember { mutableStateOf(false) }
    val f by androidx.compose.animation.core.animateFloatAsState(if (on) 1f else 0f, tween(Motion.ENTER, easing = Motion.expo), label = "lit")
    // dim at rest, full and in the ring every lit thing has when the remote's on it (a lighter plate till 2026-12-05: the
    // one place lit another way)
    return this.graphicsLayer { alpha = 0.4f + 0.6f * f }
        // on its own edge, not 3 dp out (the player's rows clip to their height: only the ring's corners showed, 2026-12-05)
        .drawWithContent { drawContent(); if (f > 0f) tvRing(f, androidx.compose.ui.geometry.Offset.Zero, size, minOf(size.height / 2, 28.dp.toPx()), gap = (-1).dp) }
        .onFocusChanged { on = it.hasFocus }
}

/** The remote with nothing focused (a page just opened, focus let go): the first thing on screen takes it. */
object TvKeys {
    /** Screens lighting their own controls, up now ([LocalTvOwnLight]): the screen-wide dim waits. */
    var ownLight by mutableStateOf(0)
    /** The mini player's height, px: the ring stops above it (a shelf scrolling under the bar drew it over the player). */
    var footPx by mutableStateOf(0f)
    /** How tall the mini player in the rail's foot is (the rail's card ends above it). */
    var railFoot by mutableStateOf(0.dp)
    var wake: (() -> Boolean)? = null
    /** What the ring should hug on the lit thing: a cover or video inset in its focus node (its aspect, and the inset), or a card's own corner. */
    class Hug(val aspect: Float, val inset: androidx.compose.ui.unit.Dp, val round: androidx.compose.ui.unit.Dp)
    var hug by mutableStateOf<Hug?>(null)
    /** The remote's on the mini player's card or its button. */
    var onMini by mutableStateOf(false)
    /** The mini player takes the remote only from the rail, or when asked (left from the bottom shelf), never from a press down. */
    var miniAllowed = false
    /** What OK held does on the lit thing ([tvHold]): its options (Held). */
    var hold: (() -> Unit)? = null
    val miniReq = androidx.compose.ui.focus.FocusRequester()
    /** Whether anything has the remote now. */
    @Volatile var lit = false
    /**
     * The library's top row on a TV, in order (the place's word, "now playing", find): the remote steps along it by
     * these, left and right, and stays on it going up. Compose's own search went from the place's word down to a cover
     * peeking in at the screen's left edge, and up from the right of the page past "now playing" (2026-11-03).
     */
    val topRow = arrayOfNulls<androidx.compose.ui.focus.FocusRequester>(3)
    /** Which of the top row has the remote (-1: none). */
    var topAt by mutableStateOf(-1)
    /**
     * The library's rail on a TV (2026-11-10, ink tv's stacked words down the left in place of the place's word and its
     * menu): the remote steps up and down it by these, right goes into the place, left from the place's edge comes back
     * to the place it's on ([railHome]).
     */
    val rail = arrayOfNulls<androidx.compose.ui.focus.FocusRequester>(16)
    /** Which of the rail has the remote (-1: none). */
    var railAt by mutableStateOf(-1)
    /** The shelf the remote was last on in the place: where right from the rail goes back to, on its cover. */
    var lastShelf: androidx.compose.ui.focus.FocusRequester? = null
    /** The place's own first thing ([placeFirst]), where it has one. */
    var placeFirst: androidx.compose.ui.focus.FocusRequester? = null
    /** The place shown beside the rail: where right from the rail goes, its first thing (2026-11-10). */
    var placeIn: androidx.compose.ui.focus.FocusRequester? = null
    /** The rail's word for the place shown: where left from the place lands. */
    var railHome: androidx.compose.ui.focus.FocusRequester? = null
    /** A page side by side ([TvBeside]) with the remote in its list: left goes to its side's first press (play). */
    var besideLeft: (() -> Boolean)? = null
}

/**
 * OK held on this thing opens [act] (its options, Held's sheet): the remote's long press, the phone's hold. Put before its
 * press, so it sees the press's focus.
 */
fun Modifier.tvHold(act: () -> Unit): Modifier = composed {
    if (!Device.tv) return@composed Modifier
    val now = androidx.compose.runtime.rememberUpdatedState(act)
    val mine = remember { { now.value() } }
    onFocusChanged { f -> if (f.hasFocus) TvKeys.hold = mine else if (TvKeys.hold === mine) TvKeys.hold = null }
}

/** The ring round this thing hugs its cover (a cover or video of the given aspect, inset in the node): same corner for all. */
fun Modifier.tvArt(aspect: Float, inset: androidx.compose.ui.unit.Dp = 8.dp): Modifier = tvHug { TvKeys.Hug(aspect, inset, 12.dp) }

/** The ring round this thing is its own size with a corner of [round] (a card). */
fun Modifier.tvCard(round: androidx.compose.ui.unit.Dp): Modifier = tvHug { TvKeys.Hug(0f, 0.dp, round) }

private fun Modifier.tvHug(make: () -> TvKeys.Hug): Modifier = composed {
    if (!Device.tv) return@composed Modifier
    val h = remember { make() }
    var on by remember { mutableStateOf(false) }
    // a cover lit lifts a little and draws its own ring, hugging it (2026-12-05, after NuvioTV: the card's own border
    // and a small grow, read only while drawing, so a move recomposes nothing; a ring laid over the screen lagged behind)
    val lift = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(0f) }
    androidx.compose.runtime.LaunchedEffect(on) {
        lift.animateTo(if (on) 1f else 0f, tween(if (on) 300 else 150, easing = TvEase))
    }
    onFocusChanged { f ->
        on = f.hasFocus
        if (f.hasFocus) TvKeys.hug = h else if (TvKeys.hug === h) TvKeys.hug = null
    }.then(if (h.aspect > 0f) Modifier.graphicsLayer {
        val s = 1f + .03f * lift.value
        scaleX = s; scaleY = s
        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(.5f, .4f)
    }.drawWithContent {
        drawContent()
        val a = lift.value
        if (a > 0f) {
            val i = h.inset.toPx(); val w = size.width - 2 * i
            tvRing(a, androidx.compose.ui.geometry.Offset(i, i), androidx.compose.ui.geometry.Size(w, w / h.aspect), h.round.toPx())
        }
    } else Modifier)
}

/**
 * A TV's library pages: scrolled only as far as the lit thing needs to be seen (2026-12-05: Android TV's own way holds the
 * lit thing at a fixed height, so going along the order and filter pills, two rows of them, moved the page up and down
 * with each press).
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun TvSteady(content: @Composable () -> Unit) {
    val default = androidx.compose.foundation.gestures.LocalBringIntoViewSpec.current
    val spec = remember(default) {
        @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
        object : androidx.compose.foundation.gestures.BringIntoViewSpec {
            override val scrollAnimationSpec = default.scrollAnimationSpec
            override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
                val end = offset + size
                return when {
                    offset >= 0f && end <= containerSize -> 0f
                    offset < 0f && end > containerSize -> 0f
                    kotlin.math.abs(offset) < kotlin.math.abs(end - containerSize) -> offset
                    else -> end - containerSize
                }
            }
        }
    }
    androidx.compose.runtime.CompositionLocalProvider(androidx.compose.foundation.gestures.LocalBringIntoViewSpec provides spec, content = content)
}

/**
 * The one ring for whatever the remote's on, everywhere (2026-12-05, Bronson: the same everywhere): 2 dp, 3 dp off the
 * thing's edge, its corner the thing's own plus that gap. Covers draw it themselves ([tvArt]), lit words and the player's
 * controls too ([tvLit]), everything else the screen's overlay ([TvFocus]).
 */
fun androidx.compose.ui.graphics.drawscope.DrawScope.tvRing(alpha: Float, topLeft: androidx.compose.ui.geometry.Offset, size: androidx.compose.ui.geometry.Size, round: Float, gap: androidx.compose.ui.unit.Dp = 3.dp) {
    val g = gap.toPx()
    drawRoundRect(Ink.ink.copy(alpha = alpha), androidx.compose.ui.geometry.Offset(topLeft.x - g, topLeft.y - g),
        // square in original ink, as everything it rings is (2026-12-18)
        androidx.compose.ui.geometry.Size(size.width + 2 * g, size.height + 2 * g), androidx.compose.ui.geometry.CornerRadius(if (Ink.square) 0f else round + g),
        style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
}

/** NuvioTV's focus curve: out, quick to start, settling softly. */
private val TvEase = androidx.compose.animation.core.CubicBezierEasing(0f, 0f, .2f, 1f)

/** One of the library's rail ([TvKeys.rail]): its place in it, and whether it has the remote. */
@Composable
fun Modifier.railItem(i: Int, home: Boolean = false): Modifier {
    if (!Device.tv) return this
    val r = remember { androidx.compose.ui.focus.FocusRequester() }
    // kept by place, and moved when the place changes (2026-11-10: the library's places come a moment after the rest,
    // pushing find and settings down; kept where they first were, down from lists went straight to settings)
    DisposableEffect(r, i) {
        TvKeys.rail[i] = r
        onDispose { if (TvKeys.rail[i] === r) TvKeys.rail[i] = null; if (TvKeys.railAt == i) TvKeys.railAt = -1 }
    }
    if (home) TvKeys.railHome = r
    return focusRequester(r).onFocusChanged { f -> if (f.isFocused) TvKeys.railAt = i else if (TvKeys.railAt == i) TvKeys.railAt = -1 }
}

/**
 * Where the remote is, on a TV: selection is brightness, as in ink tv (its list's lit word, the reel at 55% till the
 * cursor lands there). What has focus stays as it is; everything else steps down to 55%, and the lit place glides to
 * the next on ink's curve. One treatment for every screen (each word and cover is focusable already, being
 * clickable; what was missing was seeing which), drawn over everything and taking no touches. Elsewhere the content
 * alone. A line under it was tried first (2026-11-03) and turned down: a rule, and a giant one under the place's word.
 */
@OptIn(ExperimentalFoundationApi::class, androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
fun TvFocus(content: @Composable () -> Unit) {
    if (!onTv()) { content(); return }
    var root by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var at by remember { mutableStateOf<Rect?>(null) }
    var focused by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var lastRepeat by remember { androidx.compose.runtime.mutableLongStateOf(0L) }
    var okHeld by remember { mutableStateOf(false) }
    fun where(c: LayoutCoordinates?) = c?.takeIf { it.isAttached }?.let { f -> root?.takeIf { it.isAttached }?.localBoundingBoxOf(f, false) }
    val fm = androidx.compose.ui.platform.LocalFocusManager.current
    // measured again while it's lit: a page's slide or a row filling moves the thing without telling us. On SDMC's
    // slow box (2026-12-03) jump back in filled after the remote landed on its first cover: the songs coming in ahead
    // pushed that cover off the right edge, the lit place with it, and the whole screen stayed dim. Off screen over
    // half a second: the first thing on screen takes the remote, as when nothing has it.
    androidx.compose.runtime.LaunchedEffect(Unit) {
        var off = 0
        while (true) {
            kotlinx.coroutines.delay(120)
            val r = where(focused)
            if (r != at) { at = r; TvKeys.lit = r != null }
            val sz = root?.size
            off = if (r != null && sz != null && (r.right <= 0f || r.bottom <= 0f || r.left >= sz.width || r.top >= sz.height)) off + 1 else 0
            if (off >= 5) {
                off = 0
                android.util.Log.i("ink-tvfocus", "the remote was off screen at $r: back to the first thing")
                fm.clearFocus(force = true)
                TvKeys.wake?.invoke()
            }
        }
    }
    // where the lit thing is now, read from the keys (the handler's own `at` is the top row's)
    val litTop = { at?.top }
    val tall = { root?.size?.height?.toFloat() ?: 0f }
    DisposableEffect(fm) {
        TvKeys.wake = { fm.moveFocus(androidx.compose.ui.focus.FocusDirection.Down) || fm.moveFocus(androidx.compose.ui.focus.FocusDirection.Next) }
        onDispose { TvKeys.wake = null }
    }
    // Prism's way (2026-12-05): Compose's own focus search moves the remote, with no keys taken over here; each place and
    // the rail are focus groups that remember where the remote was (focusRestorer) and say where it goes on leaving
    // (focusProperties). What's lit is a ring round it, not the rest of the screen dimmed.
    Box(
        Modifier.fillMaxSize().onGloballyPositioned { root = it }
            // a d-pad held: one move each 80 ms sideways, 112 up and down (NuvioTV's gates), so a held key steps
            // evenly instead of flooding the slow box with moves it draws late
            .onPreviewKeyEvent { e ->
                val n = e.nativeKeyEvent
                // OK held: the lit thing's options once (its repeats were presses, again and again), and its letting go
                // isn't a press too
                val ok = n.keyCode == android.view.KeyEvent.KEYCODE_DPAD_CENTER || n.keyCode == android.view.KeyEvent.KEYCODE_ENTER
                if (ok && n.action == android.view.KeyEvent.ACTION_DOWN && n.repeatCount > 0) {
                    if (!okHeld) { okHeld = true; TvKeys.hold?.invoke() }
                    return@onPreviewKeyEvent true
                }
                if (ok && n.action == android.view.KeyEvent.ACTION_UP && okHeld) { okHeld = false; return@onPreviewKeyEvent true }
                val vertical = n.keyCode == android.view.KeyEvent.KEYCODE_DPAD_UP || n.keyCode == android.view.KeyEvent.KEYCODE_DPAD_DOWN
                val horizontal = n.keyCode == android.view.KeyEvent.KEYCODE_DPAD_LEFT || n.keyCode == android.view.KeyEvent.KEYCODE_DPAD_RIGHT
                if (n.action != android.view.KeyEvent.ACTION_DOWN || n.repeatCount == 0 || !(vertical || horizontal)) return@onPreviewKeyEvent false
                val now = android.os.SystemClock.uptimeMillis()
                if (now - lastRepeat < if (vertical) 112L else 80L) true else { lastRepeat = now; false }
            }
            // a direction nothing answers stays where it is: unhandled, the bottom shelf's down went on to the right
            .onKeyEvent { e ->
                val dir = when (e.key) {
                    androidx.compose.ui.input.key.Key.DirectionDown -> androidx.compose.ui.focus.FocusDirection.Down
                    androidx.compose.ui.input.key.Key.DirectionUp -> androidx.compose.ui.focus.FocusDirection.Up
                    androidx.compose.ui.input.key.Key.DirectionLeft -> androidx.compose.ui.focus.FocusDirection.Left
                    androidx.compose.ui.input.key.Key.DirectionRight -> androidx.compose.ui.focus.FocusDirection.Right
                    else -> return@onKeyEvent false
                }
                // left from the bottom shelf's edge goes to the mini player in the rail's foot, not the rail's word
                val from = at
                val bottomShelf = from != null && TabBarState.miniUp && from.bottom > (root?.size?.height ?: 0) * .62f
                val moved = e.type == androidx.compose.ui.input.key.KeyEventType.KeyDown && fm.moveFocus(dir)
                if (moved && bottomShelf && dir == androidx.compose.ui.focus.FocusDirection.Left && TvKeys.railAt >= 0) {
                    TvKeys.miniAllowed = true
                    runCatching { TvKeys.miniReq.requestFocus() }
                    TvKeys.miniAllowed = false
                }
                if (e.type == androidx.compose.ui.input.key.KeyEventType.KeyDown && !moved && dir == androidx.compose.ui.focus.FocusDirection.Up) {
                    // up from the mini player found nothing: back into the shelf the remote came down from
                    TvKeys.lastShelf?.let { sh -> runCatching { sh.restoreFocusedChild() || sh.requestFocus() } }
                }
                true
            }
            .onFocusedBoundsChanged { c ->
                focused = c
                at = where(c)
                TvKeys.lit = at != null
            },
    ) {
        content()
        val r = at
        val ring by androidx.compose.animation.core.animateFloatAsState(if (r != null && r.width > 0f && TvKeys.ownLight == 0) 1f else 0f,
            tween(Motion.ENTER, easing = Motion.expo), label = "ring")
        if (r != null && r.width > 0f || ring > 0f) {
            // (where it was while it fades, not the screen's corner)
            var last by remember { mutableStateOf(Rect.Zero) }
            if (r != null) last = r
            val moving = r ?: last
            val density = androidx.compose.ui.platform.LocalDensity.current
            // (a cover the remote just left, its hug gone with it, still isn't drawn round while the ring fades: its hug is
            // kept for that fade, or the fade read a hug that was null and the app closed, 3.0.1 on the onn)
            var lastHug by remember { mutableStateOf<TvKeys.Hug?>(null) }
            if (r != null) lastHug = TvKeys.hug?.takeIf { it.aspect > 0f }
            val hug = TvKeys.hug ?: if (r == null) lastHug else null
            val cover = hug != null && hug.aspect > 0f
            // the lit thing's own size, a capsule round a small one (a pill, a word), the cover itself (inset in what has the
            // remote, the ring a hair off its edge), a card's own corner
            val target = with(density) {
                if (cover) {
                    val i = hug!!.inset.toPx(); val w = moving.width - 2 * i; val g = 3.dp.toPx()
                    Rect(moving.left + i - g, moving.top + i - g, moving.left + i + w + g, moving.top + i + w / hug.aspect + g)
                } else moving
            }
            val round = with(density) {
                when {
                    cover -> hug!!.round.toPx() + 3.dp.toPx()
                    hug != null -> hug.round.toPx()
                    target.height < 56.dp.toPx() -> target.height / 2
                    else -> 12.dp.toPx()
                }
            }
            val lit = target
            Canvas(Modifier.fillMaxSize()) {
              clipRect(bottom = if (moving.top >= size.height - TvKeys.footPx - 4.dp.toPx()) size.height else size.height - TvKeys.footPx) {
                // a cover's or video's ring stays in the page, off the rail and the mini player (moving fast it was drawn big and
                // across them), and a node too wide to be a cover (a whole row passing the remote) draws none
                // a cover draws its own ring ([tvArt]); this one is for everything else
                if (!cover) tvRing(ring, lit.topLeft, lit.size, round)
              }
            }
        }
    }
}

/**
 * A TV shelf's scroll (2026-12-05, the focus styles): the lit cover brought to a fifth of the way in on the one curve,
 * so the shelf glides under a steady place rather than nudging the last cover just into view.
 */
/**
 * A TV's shelves (rows of covers): the lit cover held at the row's start ([start], its padding), on Compose's own
 * spring, which a next press takes up mid-way (2026-12-05, NuvioTV's rows); elsewhere as they are.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun TvGlide(start: androidx.compose.ui.unit.Dp = 12.dp, content: @Composable () -> Unit) {
    if (!Device.tv) { content(); return }
    val default = androidx.compose.foundation.gestures.LocalBringIntoViewSpec.current
    val px = with(androidx.compose.ui.platform.LocalDensity.current) { start.toPx() }
    val spec = remember(default, px) {
        @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
        object : androidx.compose.foundation.gestures.BringIntoViewSpec {
            override val scrollAnimationSpec = default.scrollAnimationSpec
            override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
                val lead = if (size <= containerSize && containerSize - px < size) containerSize - size else px
                return offset - lead
            }
        }
    }
    androidx.compose.runtime.CompositionLocalProvider(androidx.compose.foundation.gestures.LocalBringIntoViewSpec provides spec, content = content)
}

/**
 * On a TV, something opened over what's here (a page, the menu, the queue) or closed from over it: focus let go,
 * then the first thing in front takes it once it has come in. Without it the remote stayed on what was covered.
 */
@Composable
fun TvRefocus(vararg keys: Any?, after: Long = Motion.ENTER + 80L, into: (() -> TvStart?)? = null) {
    if (!onTv()) return
    val fm = androidx.compose.ui.platform.LocalFocusManager.current
    androidx.compose.runtime.LaunchedEffect(*keys) {
        fm.clearFocus(force = true)
        kotlinx.coroutines.delay(after)
        // something in what came in took the remote already (a page's own start, the player's play): left there
        if (TvKeys.lit) return@LaunchedEffect
        // what came in, by name (its first word or cover takes it), else the first thing found from the top; a
        // search from nothing found the mini player first over a page that runs under it (settings, 2026-11-03)
        if (into == null) TvKeys.wake?.invoke()
        else into()?.enter(fm)
    }
}

/**
 * Where the remote starts in something that has just come in (a page, the menu, the library again): the thing in it
 * meant to be first ([tvFirst]: a page's play, the menu's place, settings' first part) claims it. Compose's own ways in
 * (a group asked for focus, Enter, Next, Down from nothing) all missed, landing on the mini player or nowhere (the
 * onn, 2026-11-03); with nothing claimed, the search from nothing is what's left.
 */
class TvStart {
    internal val asked = androidx.compose.ui.focus.FocusRequester()
    internal var open by mutableStateOf(false)
    internal var first: androidx.compose.ui.focus.FocusRequester? = null

    suspend fun enter(fm: androidx.compose.ui.focus.FocusManager) {
        val claimed = first?.let { runCatching { it.requestFocus(); true }.getOrDefault(false) } == true
        if (!claimed) TvKeys.wake?.invoke()
    }
}

/** The [TvStart] what's composed here belongs to, for [tvFirst] to claim. */
val LocalTvStart = androidx.compose.runtime.staticCompositionLocalOf<TvStart?> { null }

/** On a TV, the first thing the remote is on when what it's in comes in (the first one composed claims it). */
@Composable
fun Modifier.tvFirst(): Modifier {
    val start = LocalTvStart.current ?: return this
    if (!Device.tv) return this
    val r = remember { androidx.compose.ui.focus.FocusRequester() }
    DisposableEffect(start) {
        if (start.first == null) start.first = r
        onDispose { if (start.first === r) start.first = null }
    }
    return focusRequester(r)
}

@Composable
fun rememberTvStart() = remember { TvStart() }

/** Where a [TvStart] begins: a group, focusable only while it passes focus in. */
fun Modifier.tvStart(start: TvStart): Modifier =
    focusRequester(start.asked).focusProperties { canFocus = start.open }.focusTarget()

/**
 * A tap catcher (a page's "nothing under it takes a tap", "a tap off them folds the options"): never the remote's
 * focus. One across a whole page took focus as one big lit thing, and its words under it went unreachable.
 */
fun Modifier.noFocus(): Modifier = focusProperties { canFocus = false }

/** One of the library's top row ([TvKeys.topRow]): its place in the row, and whether it has the remote. */
@Composable
fun Modifier.topRow(i: Int): Modifier {
    if (!Device.tv) return this
    val r = remember { androidx.compose.ui.focus.FocusRequester() }
    DisposableEffect(r) {
        TvKeys.topRow[i] = r
        onDispose { if (TvKeys.topRow[i] === r) TvKeys.topRow[i] = null; if (TvKeys.topAt == i) TvKeys.topAt = -1 }
    }
    return focusRequester(r).onFocusChanged { f -> if (f.isFocused) TvKeys.topAt = i else if (TvKeys.topAt == i) TvKeys.topAt = -1 }
}

/** On a TV, what's under a page (the library) takes no focus while covered: the remote stays on what's in front. */
fun Modifier.covered(covered: Boolean, start: TvStart? = null): Modifier =
    (if (start != null) focusRequester(start.asked) else this)
        .focusProperties { canFocus = start?.open == true; onEnter = { if (covered) cancelFocusChange() } }.focusTarget()

/**
 * The TV as the phone's "computer" ([Sync]): the phone pairs with it from "sync with a computer" (the TV shows the
 * code, as the computer does: [Handover]), and from then on calls it on the wifi and hands it what it has: your server,
 * YouTube Music, ListenBrainz and Last.fm signed in, what you've heard and love, what you were playing. Nothing typed
 * with a remote. Phones from before the TV need nothing new: to them it's a computer.
 */
object TvHub {
    private var app: Context? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    /** While waiting for a phone: the code to type there; null when not. */
    val code = MutableStateFlow<String?>(null)
    /** Where the phone can reach it by hand, if the wifi doesn't list it ("192.168.1.128:41234"). */
    val at = MutableStateFlow<String?>(null)
    /** What happened, said ("paired with ..."). */
    val said = MutableStateFlow<String?>(null)
    private var pairing: ServerSocket? = null
    private var pairAd: NsdManager.RegistrationListener? = null
    private var syncing: ServerSocket? = null
    private var syncAd: NsdManager.RegistrationListener? = null
    /** Woken when the TV carries on with what a phone plays, so the phone's waiting call answers at once. */
    private val handing = Object()

    /**
     * The TV as the phone lists it: "ink music on" its own name (settings, device). Not the name alone: the TV's own
     * services are announced by it, and Android 14 refuses a second under the same name (the onn, 2026-11-03).
     */
    val name: String get() = "ink music on " + (app?.let { SyncPhone.deviceName(it) } ?: "this tv").lowercase()

    /** Opened on a TV: paired phones listened for. */
    fun start(c: Context) {
        if (app == null) { app = c.applicationContext; SyncPhone.start(c); Everywhere.start(c) }
        if (SyncPhone.kept.peers().isNotEmpty()) listen()
    }

    /** The TV carried on with a phone's playing ([SyncPhone.take]): its waiting call told now. */
    fun nudge() = synchronized(handing) { handing.notifyAll() }

    /** A press made here for a phone's player ("play", "pause", "next", "previous", "seek"), given on its waiting call. */
    private val asked = java.util.concurrent.ConcurrentHashMap<String, Pair<String, Long>>()

    /** A phone's playing steered from here ([Everywhere.steer]): told it at once, on the call it's waiting on. */
    fun ask(peer: String, what: String, ms: Long) { asked[peer] = what to ms; nudge() }

    /** Ready for a phone: a key and its code shown, announced on the wifi, till [stopAwait]. */
    @Synchronized fun await() {
        val c = app ?: return
        if (pairing != null) return
        said.value = null
        val keys = Handover.keys()
        code.value = Handover.code(keys.public)
        val s = runCatching { ServerSocket(0) }.getOrNull() ?: return
        pairing = s
        Thread({
            while (!s.isClosed) {
                val k = runCatching { s.accept() }.getOrNull() ?: break
                runCatching { serve(k, 64 * 1024) { method, path, body -> pair(method, path, body, keys) } }
                runCatching { k.close() }
            }
        }, "tv-pair").apply { isDaemon = true }.start()
        at.value = address(c)?.let { "$it:${s.localPort}" }
        pairAd = announce(c, Handover.SERVICE, s.localPort)
    }

    @Synchronized fun stopAwait() {
        runCatching { pairing?.close() }; pairing = null
        unannounce(pairAd); pairAd = null
        code.value = null; at.value = null
    }

    fun forget(id: String) = SyncPhone.forget(id)

    /** The pairing's two asks: GET /hello (the key and the name), POST /pair (who the phone is, sealed). */
    private fun pair(method: String, path: String, body: String, keys: java.security.KeyPair): Pair<Int, String> = when (method to path) {
        "GET" to "/hello" -> 200 to JSONObject().put("key", Handover.encode(keys.public)).put("name", name).put("app", "ink music").toString()
        "POST" to "/pair" -> runCatching {
            val o = JSONObject(body)
            val theirs = Handover.decode(o.getString("key"))
            val hello = JSONObject(runCatching { Handover.open(keys, theirs, o.getString("iv"), o.getString("data")) }
                .getOrElse { error("it couldn't be opened here, so it wasn't for this tv") })
            val phone = hello.optString("name", "your phone")
            SyncPhone.paired(Sync.Peer(hello.getString("id"), phone, Handover.kept(keys, theirs), seen = System.currentTimeMillis(), at = "paired"))
            // listening before the phone's first call, which comes the moment it has the answer
            listen()
            hello.optJSONObject("youtube")?.let { a -> scope.launch { app?.let { YouTubeAccount.take(it, a) } } }
            said.value = "paired with ${phone.lowercase()}. signing in to what it is"
            scope.launch { kotlinx.coroutines.delay(500); stopAwait() }
            200 to JSONObject().put("ok", true).put("name", name).put("id", SyncPhone.kept.id()).toString()
        }.getOrElse { e -> said.value = "that didn't work: ${e.message?.lowercase()}"; 400 to JSONObject().put("ok", false).put("why", e.message.orEmpty()).toString() }
        else -> 404 to "{}"
    }

    /** Listening for paired phones' calls ([Sync.PORT], announced as [Sync.SERVICE]). */
    @Synchronized private fun listen() {
        val c = app ?: return
        if (syncing != null) return
        val s = runCatching { ServerSocket(Sync.PORT) }.getOrNull() ?: runCatching { ServerSocket(0) }.getOrNull() ?: return
        syncing = s
        Thread({
            while (!s.isClosed) {
                val k = runCatching { s.accept() }.getOrNull() ?: break
                scope.launch {
                    runCatching { serve(k, 64 shl 20) { method, path, body -> sync(method, path, body, k) } }
                        .onFailure { android.util.Log.d("ink-sync", "tv: $it") }
                    runCatching { k.close() }
                }
            }
        }, "tv-sync").apply { isDaemon = true }.start()
        syncAd = announce(c, Sync.SERVICE, s.localPort)
    }

    /** A phone's call: in step (`/sync`), what it plays now (`/now`), or waiting to be told the TV carried on with it (`/wait`). */
    private fun sync(method: String, path: String, body: String, k: Socket): Pair<Int, String> {
        val kept = SyncPhone.kept
        if (method != "POST") return 404 to "{}"
        return when (path) {
            "/sync" -> runCatching {
                val side = SyncPhone.hubSide() ?: return 503 to "{}"
                val r = Sync.answer(side, kept, body, k.inetAddress.hostAddress + ":" + (syncing?.localPort ?: Sync.PORT))
                SyncPhone.peers.value = kept.peers()
                android.util.Log.d("ink-sync", "tv: in step with ${k.inetAddress.hostAddress}: " +
                    Sync.SIGNINS.entries.joinToString { (what, f) -> what + if (java.io.File(side.dir, f).exists()) " in" else " out" })
                if (r == null) 403 to "{}" else 200 to r
            }.getOrElse { android.util.Log.d("ink-sync", "tv sync: $it"); 400 to "{}" }
            // what another plays now (a phone's player, a computer), as it changes: shown here, and kept for a
            // phone's /watch
            "/now" -> runCatching {
                val (peer, m) = Sync.unsealed(kept, body) ?: return 403 to "{}"
                // (the mini player's place shows it, live: no "continue here" card on listen as well)
                Everywhere.household.put(peer.id, peer.name.removePrefix("ink music on "), m.optJSONObject("now"))
                SyncPhone.peers.value = kept.peers()   // heard from: in step (settings says how lately)
                200 to Sync.reply(peer, JSONObject().put("handed", kept.handedAt(peer.id)))
            }.getOrElse { 400 to "{}" }
            // a phone waiting for the next change anywhere: answered the moment one comes (or in 25 s, unchanged)
            "/watch" -> runCatching {
                val (peer, m) = Sync.unsealed(kept, body) ?: return 403 to "{}"
                val v = Everywhere.household.await(m.optLong("since"), 25_000)
                200 to Sync.reply(peer, JSONObject().put("version", v).put("devices", Everywhere.household.snapshot()))
            }.getOrElse { 400 to "{}" }
            // steered from another: done here
            "/do" -> runCatching {
                val (peer, m) = Sync.unsealed(kept, body) ?: return 403 to "{}"
                val what = m.optString("do"); val ms = m.optLong("ms")
                kotlinx.coroutines.runBlocking(Dispatchers.Main) {
                    val on = Playback.now.value?.playing == true
                    when (what) {
                        "play" -> if (!on) Playback.toggle()
                        "pause" -> if (on) Playback.toggle()
                        "next" -> Playback.next()
                        "previous" -> Playback.previous()
                        "seek" -> Playback.seek(ms)
                        // its volume from the phone (#18), a step each way, as the remote's buttons
                        // a phone's playing moved here (its play on, #18): carried on from where it was
                        "take" -> m.optJSONObject("now")?.let { o ->
                            val q = o.optJSONArray("queue") ?: return@let
                            val songs = ArrayList<Song>(); var at = -1
                            for (i in 0 until q.length()) { val s = q.optJSONObject(i)?.let(SyncPhone::resolve) ?: continue; if (i == o.optInt("index")) at = songs.size; songs += s }
                            if (at >= 0) Playback.play(songs, at, o.optLong("position"))
                        }
                        "louder", "quieter" -> app?.getSystemService(android.media.AudioManager::class.java)?.adjustStreamVolume(android.media.AudioManager.STREAM_MUSIC,
                            if (what == "louder") android.media.AudioManager.ADJUST_RAISE else android.media.AudioManager.ADJUST_LOWER, android.media.AudioManager.FLAG_SHOW_UI)
                    }
                }
                Everywhere.publish()
                200 to Sync.reply(peer, JSONObject().put("ok", true))
            }.getOrElse { 400 to "{}" }
            "/wait" -> runCatching {
                val (peer, m) = Sync.unsealed(kept, body) ?: return 403 to "{}"
                val since = m.optLong("since")
                val until = System.currentTimeMillis() + 25_000
                synchronized(handing) {
                    while (kept.handedAt(peer.id) <= since && asked[peer.id] == null && System.currentTimeMillis() < until) handing.wait(maxOf(1L, until - System.currentTimeMillis()))
                }
                val d = asked.remove(peer.id)
                200 to Sync.reply(peer, JSONObject().put("handed", kept.handedAt(peer.id)).put("do", d?.first ?: "").put("ms", d?.second ?: 0L))
            }.getOrElse { 400 to "{}" }
            else -> 404 to "{}"
        }
    }

    /** One plain HTTP request read off the socket, answered with what `answer` gives (status, JSON). */
    private fun serve(k: Socket, most: Int, answer: (String, String, String) -> Pair<Int, String>) {
        k.soTimeout = 30_000
        val input = k.getInputStream().buffered()
        fun line(): String { val b = StringBuilder(); while (true) { val c = input.read(); if (c < 0 || c == '\n'.code) break; if (c != '\r'.code) b.append(c.toChar()) }; return b.toString() }
        val first = line().split(" ")
        var length = 0
        while (true) { val h = line(); if (h.isEmpty()) break; if (h.lowercase().startsWith("content-length:")) length = h.substringAfter(":").trim().toIntOrNull() ?: 0 }
        val body = String(ByteArray(length.coerceIn(0, most)).also { b -> var n = 0; while (n < b.size) { val r = input.read(b, n, b.size - n); if (r < 0) break; n += r } })
        val (status, reply) = answer(first.getOrNull(0).orEmpty(), first.getOrNull(1).orEmpty(), body)
        val out = reply.toByteArray()
        k.getOutputStream().apply {
            write("HTTP/1.1 $status ${if (status == 200) "OK" else "No"}\r\nContent-Type: application/json\r\nContent-Length: ${out.size}\r\nConnection: close\r\n\r\n".toByteArray())
            write(out); flush()
        }
    }

    private fun announce(c: Context, type: String, port: Int): NsdManager.RegistrationListener? {
        val m = c.getSystemService(NsdManager::class.java) ?: return null
        val info = NsdServiceInfo().apply { serviceName = name; serviceType = type; this.port = port }
        val l = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(info: NsdServiceInfo) {}
            override fun onServiceUnregistered(info: NsdServiceInfo) {}
            override fun onRegistrationFailed(info: NsdServiceInfo, code: Int) { android.util.Log.d("ink-sync", "tv: $type not announced ($code)") }
            override fun onUnregistrationFailed(info: NsdServiceInfo, code: Int) {}
        }
        return runCatching { m.registerService(info, NsdManager.PROTOCOL_DNS_SD, l); l }.getOrNull()
    }

    private fun unannounce(l: NsdManager.RegistrationListener?) {
        val c = app ?: return
        l ?: return
        runCatching { c.getSystemService(NsdManager::class.java)?.unregisterService(l) }
    }

    /** The TV's address on the wifi (IPv4), for a phone that doesn't see it listed. */
    private fun address(c: Context): String? {
        val cm = c.getSystemService(ConnectivityManager::class.java) ?: return null
        val lp = cm.getLinkProperties(cm.activeNetwork) ?: return null
        return lp.linkAddresses.map { it.address }.firstOrNull { it is Inet4Address && !it.isLoopbackAddress }?.hostAddress
    }
}

/**
 * Signing a TV in from the phone: what to do there, and the code big enough to read across the room; waiting (and
 * announced on the wifi) while it's shown.
 */
@Composable
fun PairPhone() {
    val ctx = LocalContext.current
    DisposableEffect(Unit) { TvHub.start(ctx); TvHub.await(); onDispose { TvHub.stopAwait() } }
    val code by TvHub.code.collectAsState()
    val at by TvHub.at.collectAsState()
    val said by TvHub.said.collectAsState()
    Column {
        BasicText("on your phone: ink music, settings, your music, sync with a computer. pick ${TvHub.name.lowercase()}, then type this code there",
            style = pixel(13.sp, Ink.mid))
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            BasicText(code ?: "", style = headline(72.sp))
            Spacer(Modifier.width(28.dp))
            at?.let { BasicText("not listed there? this tv's address: $it", style = pixel(12.sp, Ink.mid), modifier = Modifier.padding(bottom = 12.dp)) }
        }
        said?.let { Spacer(Modifier.height(8.dp)); BasicText(it, style = pixel(13.sp)) }
    }
}

/** Settings on a TV: the phones it's paired with, how lately in step, and pairing another. */
@Composable
fun TvPhoneSetting() {
    val ctx = LocalContext.current
    SyncPhone.start(ctx)
    val peers by SyncPhone.peers.collectAsState()
    var pairing by remember { mutableStateOf(false) }
    // only the phones it's linked to and itself (2026-11-10): the computers in step through the phone, and forgetting,
    // are the phone's to show and do
    val phones = peers.filter { !it.hub }
    BasicText("YOUR PHONE".head(), style = headline(26.sp))
    Spacer(Modifier.height(12.dp))
    val tick by androidx.compose.runtime.produceState(System.currentTimeMillis()) { while (true) { kotlinx.coroutines.delay(30_000); value = System.currentTimeMillis() } }
    phones.forEach { p ->
        BasicText(p.name.head(), style = headline(22.sp))
        BasicText(if (p.seen == 0L) "linked, not in step yet" else "linked, in step " + ago(tick - p.seen), style = pixel(12.sp, Ink.mid))
        Spacer(Modifier.height(10.dp))
    }
    BasicText("this tv: ${TvHub.name.removePrefix("ink music on ")}", style = pixel(13.sp, Ink.mid))
    Spacer(Modifier.height(14.dp))
    if (pairing) PairPhone()
    else Pill(if (phones.isEmpty()) "Sign in from your phone" else "Link another phone") { pairing = true }
}

/**
 * On a TV, a YouTube song the remote rests on (a moment, not passing through) has its stream found now, in the player:
 * signing a song's link took the onn about two seconds, the wait after OK (2026-11-10). By then it's there.
 */
@Composable
fun Modifier.warmOnRest(song: Song?): Modifier {
    if (!Device.tv || song?.tube != true) return this
    var on by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(on, song.id) { if (on) { kotlinx.coroutines.delay(450); Playback.warm(song) } }
    return onFocusChanged { on = it.hasFocus }
}

/**
 * A shelf on a TV: down or up into it lands on its first cover in view, never the one under where the remote was
 * (2026-11-10: down from a shelf landed on the next one's second or third). Along it, as ever.
 */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
fun Modifier.tvShelf(): Modifier {
    if (!Device.tv) return this
    val r = remember { androidx.compose.ui.focus.FocusRequester() }
    DisposableEffect(r) { onDispose { if (TvKeys.lastShelf === r) TvKeys.lastShelf = null } }
    // the cover it was on, kept as the remote leaves it: up, back into it, lands there again (the way it came);
    // down into it, its first in view
    return focusRequester(r).focusProperties {
        onExit = { r.saveFocusedChild() }
        onEnter = {
            when (requestedFocusDirection) {
                androidx.compose.ui.focus.FocusDirection.Up -> if (!r.restoreFocusedChild()) r.requestFocus()
                androidx.compose.ui.focus.FocusDirection.Down -> r.requestFocus()
                else -> {}
            }
        }
    }.focusGroup().onFocusChanged { if (it.hasFocus) TvKeys.lastShelf = r }
}

/**
 * A place's own first thing on a TV (INK's play the week): where right or a press from the rail goes into it when it
 * hasn't been gone into (2026-11-10: Compose's own pick, by place on the screen, was the week's first song below it).
 */
@Composable
fun Modifier.placeFirst(): Modifier {
    if (!Device.tv) return this
    val r = remember { androidx.compose.ui.focus.FocusRequester() }
    DisposableEffect(r) { TvKeys.placeFirst = r; onDispose { if (TvKeys.placeFirst === r) TvKeys.placeFirst = null } }
    return focusRequester(r)
}

/** Into the place beside the rail: its shelf and cover come from, else its own first thing, else the first found. */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
fun intoPlace() {
    val back = TvKeys.lastShelf?.let { sh -> runCatching { sh.restoreFocusedChild() || sh.requestFocus() }.getOrDefault(false) } == true
    if (back) return
    val own = TvKeys.placeFirst?.let { runCatching { it.requestFocus() }.getOrDefault(false) } == true
    if (!own) runCatching { TvKeys.placeIn?.requestFocus() }
}

/**
 * A shelf's place along it on a TV: from its start each time its page comes in, never remembered (2026-11-10: jump back
 * in opened far along). The phone keeps its place.
 */
@Composable
fun tvRowState(): androidx.compose.foundation.lazy.LazyListState {
    if (!Device.tv) return androidx.compose.foundation.lazy.rememberLazyListState()
    val state = remember { androidx.compose.foundation.lazy.LazyListState() }
    // and back to its start when what's on it changes: a list held its place on the cover it showed, so songs coming in
    // ahead of it (jump back in filling) left the newest off to the left
    androidx.compose.runtime.LaunchedEffect(state) {
        // (not once the remote's moved along it: a move is the place changing with the count the same)
        var count = -1
        var moved = false
        androidx.compose.runtime.snapshotFlow { state.layoutInfo.totalItemsCount to state.firstVisibleItemIndex }.collect { (n, at) ->
            if (n != count) { count = n; if (at > 0 && !moved) state.scrollToItem(0) }
            else moved = at > 0
        }
    }
    return state
}

/** Whether the app's first start has put the remote somewhere yet ([bootFirst]). */
object TvBoot { @Volatile var done = false }

/**
 * Where the remote starts when the app opens on a TV: jump back in's first cover (2026-11-10), once it's come in, unless
 * the remote has been moved off the rail's word already. Only the first time; it's listen's own first thing too.
 */
@Composable
fun Modifier.bootFirst(): Modifier {
    if (!Device.tv) return this
    val r = remember { androidx.compose.ui.focus.FocusRequester() }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        if (TvBoot.done) return@LaunchedEffect
        // a moment for jump back in to finish filling (songs come in ahead of the first a little after it shows)
        kotlinx.coroutines.delay(1_200)
        if (TvBoot.done) return@LaunchedEffect
        // still on the rail's word (or nowhere): taken there; moved on into a place: left be
        if (TvKeys.railAt >= 0 || !TvKeys.lit) runCatching { r.requestFocus() }
        TvBoot.done = true
    }
    DisposableEffect(r) { TvKeys.placeFirst = r; onDispose { if (TvKeys.placeFirst === r) TvKeys.placeFirst = null } }
    return focusRequester(r)
}
