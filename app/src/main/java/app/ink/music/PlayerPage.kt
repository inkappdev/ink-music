package app.ink.music

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/**
 * The player, the whole screen: the times over the line, the line ruled along the cover's top
 * edge filling in its colour (drag or tap it to scrub), the cover, the song, back / pause / next,
 * and the artist as the giant marquee along the foot, as on ink's home. A new song is the
 * iPod's push. Pull down (or back) to close.
 */
@Composable
fun PlayerPage(onClose: () -> Unit) {
    val now by Playback.now.collectAsState()
    val n = now
    var dir by remember { mutableIntStateOf(1) }   // the push's way: next in from the right, back from the left
    val close by rememberUpdatedState(onClose)
    Box(
        Modifier.fillMaxSize().background(Ink.black)
            .clickable(remember { MutableInteractionSource() }, indication = null) {}   // nothing under it takes a tap
            .pointerInput(Unit) {
                var pulled = 0f
                detectVerticalDragGestures(onDragStart = { pulled = 0f }, onDragEnd = { if (pulled > 120.dp.toPx()) close() }) { c, dy ->
                    pulled += dy; c.consume()
                }
            },
    ) {
        if (n == null) {
            Column(Modifier.windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout)).padding(20.dp)) {
                BasicText("NOTHING PLAYING", style = headline(32.sp))
            }
            return@Box
        }
        val cover = rememberCover(n.song)
        val accent by animateColorAsState(cover?.accent ?: Ink.ink, tween(Motion.ENTER), label = "accent")
        Column(
            Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout)).navigationBarsPadding(),
        ) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp)) {
                BasicText(if (n.count > 1) "${n.index + 1} of ${n.count}" else "", style = pixel(11.sp, Ink.dim), modifier = Modifier.weight(1f))
                Word("close", pixel(13.sp, Ink.mid), touch = 10.dp, onClick = onClose)
            }
            Spacer(Modifier.weight(1f))
            Column(Modifier.padding(horizontal = 20.dp)) {
                Scrubber(n, accent)
                AnimatedContent(
                    targetState = n,
                    contentKey = { it.song?.id ?: (it.title + it.artist) },
                    transitionSpec = {
                        ContentTransform(
                            slideInHorizontally(tween(Motion.ENTER, easing = Motion.expo)) { it / 3 * dir } + fadeIn(tween(Motion.ENTER, easing = Motion.expo)),
                            slideOutHorizontally(tween(Motion.EXIT, easing = Motion.expo)) { -it / 3 * dir } + fadeOut(tween(Motion.EXIT)),
                        )
                    },
                    label = "push",
                ) { t ->
                    Column {
                        BoxWithConstraints(Modifier.fillMaxWidth()) {
                            val side = minOf(maxWidth, 420.dp)
                            val c = rememberCover(t.song)
                            Box(Modifier.size(side).pointerInput(Unit) { detectTapGestures(onTap = { Playback.toggle() }) }) {
                                if (c != null) Image(c.image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                                else NameCover(t.album.ifEmpty { t.title }, side)
                            }
                        }
                        Spacer(Modifier.height(20.dp))
                        FadeText(t.title.uppercase(), headline(32.sp), maxLines = 3, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.height(8.dp))
                        FadeText(listOf(t.artist, t.album).filter { it.isNotBlank() }.joinToString("  ").lowercase(), pixel(12.sp, Ink.mid), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Spacer(Modifier.height(22.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(30.dp)) {
                    Word("back", pixel(16.sp), touch = 10.dp) { dir = -1; Playback.previous() }
                    Word(if (n.playing) "pause" else "play", pixel(16.sp), touch = 10.dp) { Playback.toggle() }
                    Word("next", pixel(16.sp), touch = 10.dp) { dir = 1; Playback.next() }
                }
            }
            Spacer(Modifier.weight(1f))
            Marquee(n.artist, n.moving, Modifier.fillMaxWidth().bleedPastCutout(), size = 120.sp)
        }
    }
}

/**
 * The times, then the 1 px line filling with the song in the cover's colour, ruled straight onto
 * the cover's top edge. Drag along it, or tap, to scrub: the times light while the finger is
 * down, the song jumps there on letting go.
 */
@Composable
private fun Scrubber(n: Now, accent: androidx.compose.ui.graphics.Color) {
    var pos by remember { mutableLongStateOf(n.positionNow()) }
    LaunchedEffect(n) {
        while (true) { pos = n.positionNow(); if (!n.moving) break; delay(250) }
    }
    var at by remember { mutableStateOf<Long?>(null) }
    val shown = at ?: pos
    val frac = if (n.duration > 0) (shown.toFloat() / n.duration).coerceIn(0f, 1f) else 0f
    val times by animateColorAsState(if (at != null) Ink.ink else Ink.dim, tween(Motion.FADE), label = "times")
    val duration by rememberUpdatedState(n.duration)
    fun where(x: Float, width: Int) = ((x / width).coerceIn(0f, 1f) * duration).toLong()
    Column(
        Modifier
            .pointerInput(Unit) {
                detectTapGestures(onPress = { o ->
                    if (duration <= 0) return@detectTapGestures
                    at = where(o.x, size.width)
                    if (tryAwaitRelease()) at?.let(Playback::seek)
                    at = null
                })
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { o -> if (duration > 0) at = where(o.x, size.width) },
                    onDragEnd = { at?.let(Playback::seek); at = null },
                    onDragCancel = { at = null },
                ) { c, _ -> c.consume(); if (duration > 0) at = where(c.position.x, size.width) }
            },
    ) {
        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            BasicText(clock(shown), style = pixel(11.sp, times))
            BasicText(if (n.duration > 0) "-" + clock(n.duration - shown) else "", style = pixel(11.sp, times))
        }
        // the line sits on the cover's top edge: nothing between them
        Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.line)) {
            Box(Modifier.fillMaxWidth(frac).height(1.dp).background(accent))
        }
    }
}
