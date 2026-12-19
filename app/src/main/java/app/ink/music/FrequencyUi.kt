package app.ink.music

import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/**
 * FREQUENCY's own faces (2026-11-25, Bronson: Nothing's dot matrix, "a deliberate exception" to ink's two): Doto for its
 * one hero number, Space Grotesk for its words, Space Mono in capitals for its labels and figures. Only this block.
 */
private val Doto = DotMatrix.Doto
private val Grotesk = DotMatrix.Grotesk
private val Mono = DotMatrix.Mono
/**
 * Its two hands (2026-11-25, Bronson: an ink FREQUENCY too): in DOT MATRIX, Nothing's (Doto, Space Grotesk, Space Mono,
 * round dots, a pill, a red live); else ink's own (Archivo Black, Silkscreen, square pixels, a big word).
 */
// small words: lowercase in the soft hand (its own small face), uppercase pixels in ink's
private fun String.small() = if (Hand.dots) lowercase() else this
private fun label(color: Color = Ink.mid) = pixel(12.sp, color)
private fun grotesk(size: TextUnit, color: Color = Ink.ink) =
    if (Hand.dots) TextStyle(fontFamily = Grotesk, fontSize = size, color = color, letterSpacing = (-.01).em)
    else if (size.value >= 20f) headline(size, color) else pixel(12.sp, color)
/** The hero number: Doto in DOT MATRIX, Archivo Black in ink's. */
private fun hero(size: TextUnit) = if (Hand.dots) TextStyle(fontFamily = Doto, fontSize = size, color = Ink.ink, letterSpacing = (-.02).em) else headline(size)
/** A share's figure: Space Mono in DOT MATRIX, Archivo Black in ink's. */
private fun figure(size: TextUnit) = if (Hand.dots) TextStyle(fontFamily = Mono, fontSize = size, color = Ink.ink) else headline(size)
/** A dot not lit, and Nothing's red for live (the one interrupt). */
private val OFF get() = if (Ink.paper) Color(0xFFD9D8D3) else Color(0xFF262626)   // unlit dots: a step off the page either way
private val LIVE = Color(0xFFD71921)

/**
 * FREQUENCY on listen (2026-11-25, #16; designed with Bronson: no radio props, it isn't a station; then Nothing's dot
 * matrix): your mix as a field of dots that is also the dial. The needle, a column of the playing cover's colour, is
 * dragged or tapped anywhere along it, tuning between yours, near and new; it reads as a frequency, 20 Hz (all yours) to
 * 20 kHz (all new), so every place on it is its own. The dots are lit by the mix it makes (white yours, 70% near, the
 * cover's colour new) and rise and fall while it plays. Under it: where it's tuned in words (nine steps) and what that
 * means, each share as a figure and a segmented bar, the mood if one's on (picked on the moods page), and PLAY.
 */
@Composable
fun FrequencyCard() {
    val ctx = LocalContext.current
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    LaunchedEffect(Unit) { YourFrequency.load(ctx) }
    val d by YourFrequency.dials.collectAsState()
    val starting by YourFrequency.starting.collectAsState()
    val first by YourFrequency.first.collectAsState()
    val queue by Playback.queue.collectAsState()
    val now by Playback.now.collectAsState()
    val on = first != null && queue.firstOrNull()?.song?.id == first
    val playing = on && now?.playing == true
    // the needle while it's moved (kept to the dials once let go: each turn finds its songs again)
    var tuned by remember(d.tuned) { mutableFloatStateOf(d.tuned.toFloat()) }
    val cover = rememberCover(if (on) now?.song else null, 200)?.accent
    val newColour = cover ?: Ink.dim
    // where the spectrum is on the screen, so the flip starts from the needle
    var spectrumAt by remember { androidx.compose.runtime.mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    fun let(t: Float) {
        // (concert A used to turn DOT MATRIX on and off: it's always on since 2026-12-09; the readout still settles on 440)
        YourFrequency.turn(ctx, d.copy(tuned = t.toDouble().coerceIn(0.0, 1.0)))
    }
    val t = tuned.toDouble()
    // near concert A the readout settles on 440, a detent to find
    val (hz, unit) = if (DotMatrix.isA(FrequencyMix.hzOf(t))) "440" to "Hz" else FrequencyMix.hz(t)

    Column(Modifier.padding(horizontal = 20.dp).padding(top = 6.dp, bottom = 22.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            BasicText("Frequency".head(), style = if (Hand.dots) headline(20.sp) else label())
            // live: Nothing's red dot in DOT MATRIX; ink keeps red for the loved heart, so a word
            if (playing && Hand.dots) Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(6.dp).background(LIVE, CircleShape))
                BasicText("LIVE".small(), style = label(), modifier = Modifier.padding(start = 6.dp))
            } else if (playing) BasicText("PLAYING".small(), style = label(Ink.ink)) else BasicText((if (starting) "[FINDING]" else if (on) "PAUSED" else "YOUR MUSIC, NEVER ENDS").small(), style = label(Ink.dim))
        }
        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.Bottom) {
            BasicText(hz, style = hero(64.sp))
            BasicText(unit.small(), style = label(), modifier = Modifier.padding(start = 6.dp, bottom = 10.dp))
        }
        DotSpectrum(tuned, playing, if (on && cover != null) cover else Ink.ink, newColour, Modifier.fillMaxWidth().padding(top = 12.dp).height(150.dp)
            .onGloballyPositioned { spectrumAt = it.boundsInWindow() }
            .pointerInput(d) { detectTapGestures { tuned = DotMatrix.detent((it.x / size.width).coerceIn(0f, 1f)); let(tuned) } }
            .pointerInput(d) {
                detectHorizontalDragGestures(onDragEnd = { let(tuned) }) { change, _ ->
                    change.consume()
                    // 440 is a notch: the needle snaps to it near it, a tick as it lands in it
                    val next = DotMatrix.detent((change.position.x / size.width).coerceIn(0f, 1f))
                    if (next == DotMatrix.A_AT && tuned != DotMatrix.A_AT) haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                    tuned = next
                }
            })
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            BasicText("YOURS".small(), style = label(Ink.dim)); BasicText("NEAR".small(), style = label(Ink.dim)); BasicText("NEW".small(), style = label(Ink.dim))
        }
        BasicText(FrequencyMix.said(t).let { if (Hand.dots) it.replaceFirstChar { c -> c.uppercase() } else it.uppercase() }, style = grotesk(24.sp), modifier = Modifier.padding(top = 18.dp))
        BasicText(FrequencyMix.meaning(t), style = grotesk(14.sp, Ink.mid), modifier = Modifier.padding(top = 4.dp))
        // each share: its figure and a ten-segment bar, live while the needle's dragged
        val mix = remember(tuned) { FrequencyMix.shares(FrequencyMix.Dials(t)) }
        val y = Math.round(mix.getValue(FrequencyMix.YOURS) * 100).toInt(); val n = Math.round(mix.getValue(FrequencyMix.NEAR) * 100).toInt()
        Row(Modifier.fillMaxWidth().padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            listOf(Triple("YOURS".small(), y, Ink.ink), Triple("NEAR".small(), n, Ink.mid), Triple("NEW".small(), 100 - y - n, if (on && cover != null) cover else Ink.mid)).forEach { (word, pct, colour) ->
                Column(Modifier.weight(1f)) {
                    BasicText(word, style = label())
                    Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.Bottom) {
                        BasicText("$pct", style = figure(28.sp))
                        BasicText("%", style = label(), modifier = Modifier.padding(start = 3.dp, bottom = 5.dp))
                    }
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp).height(6.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        val lit = Math.round(pct / 10.0).toInt()
                        repeat(10) { k -> Box(Modifier.weight(1f).height(6.dp).background(if (k < lit) colour else OFF)) }
                    }
                }
            }
        }
        // what stuck (FrequencyMemory): the artists it brought you that you've since loved or played away from it
        val stuck by androidx.compose.runtime.produceState<List<String>>(emptyList(), first) {
            value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching { YourFrequency.stuck(ctx).first }.getOrDefault(emptyList()) }
        }
        if (stuck.isNotEmpty()) BasicText("found here, now yours: " +
            stuck.take(3).joinToString(", ").lowercase() + if (stuck.size > 3) " and ${stuck.size - 3} more" else "",
            style = label(Ink.ink), modifier = Modifier.padding(top = 18.dp))
        // a mood's picked on the moods page (ink's twelve, each playing this in it): here only said, and put away in a tap
        InkMoods.ALL.firstOrNull { it.key == d.mood }?.let { m ->
            Row(Modifier.padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                BasicText("IN ${m.name.uppercase()}".small(), style = label())
                BasicText("OFF".small(), style = label(Ink.ink), modifier = Modifier.clickable(remember { MutableInteractionSource() }, indication = null,
                    onClick = felt { YourFrequency.turn(ctx, d.copy(mood = "")) }))
            }
        }
        // play: in ink's own hand a big word, as ink's buttons are
        if (!Hand.dots) Word(when { starting -> "FINDING"; playing -> "PAUSE"; else -> "PLAY" }, headline(40.sp, if (starting) Ink.dim else Ink.ink),
            Modifier.padding(top = 20.dp), touch = 8.dp) {
            if (!starting) { if (!on) YourFrequency.start(ctx) else Playback.toggle() }
        }
        // play: the page's one thing, a filled pill
        else Pill(when { starting -> "Finding"; playing -> "Pause"; else -> "Play" }, Modifier.padding(top = 24.dp), filled = !starting, off = starting) {
            if (!starting) { if (!on) YourFrequency.start(ctx) else Playback.toggle() }
        }
    }
}

/**
 * The dots: 26 columns of 13, lit by the mix the needle makes (as many columns white as its share is yours, then 70% for
 * near, then the cover's colour for new), the needle a whole column of the cover's colour. While playing the columns rise
 * and fall (seven times a second; still with less motion); at rest they hold a quiet shape.
 */
/** The frequency's face behind a card (the TV's listen top): the dot spectrum moving across it, its Hz big, all dimmed. */
@Composable
fun FrequencyBackdrop(modifier: Modifier = Modifier) {
    val d by YourFrequency.dials.collectAsState()
    val (hz, unit) = FrequencyMix.hz(d.tuned)
    val playing = Playback.now.collectAsState().value?.playing == true
    val starting by YourFrequency.starting.collectAsState()
    Box(modifier.alpha(.22f)) {
        // moving while music plays (a TV's "less" motion included: this is the card's life), still when it's paused
        DotSpectrum(d.tuned.toFloat(), playing || starting, Ink.ink, Ink.dim, Modifier.fillMaxSize(), always = true)
        // the number behind in DOT MATRIX alone: Doto's dots read as texture, Archivo's solid face a grey slab across the card's
        // title (original ink on the TV, 2026-12-18); in ink's hand the square pixels are the texture
        if (Hand.dots) Row(Modifier.align(Alignment.CenterEnd).padding(end = 28.dp), verticalAlignment = Alignment.Bottom) {
            BasicText(hz, style = hero(120.sp))
            BasicText(unit.small(), style = label(), modifier = Modifier.padding(start = 8.dp, bottom = 18.dp))
        }
    }
}

@Composable
private fun DotSpectrum(tuned: Float, moving: Boolean, needle: Color, newColour: Color, modifier: Modifier, always: Boolean = false) {
    val cols = 26; val rows = 13
    var tick by remember { mutableIntStateOf(0) }
    val less by Moves.less.collectAsState()
    LaunchedEffect(moving, less) { if (moving && (!less || always)) while (true) { kotlinx.coroutines.delay(140); tick++ } }
    Canvas(modifier) {
        val sx = size.width / cols; val sy = size.height / rows
        val r = minOf(sx, sy) * .32f
        val mix = FrequencyMix.shares(FrequencyMix.Dials(tuned.toDouble()))
        val yours = mix.getValue(FrequencyMix.YOURS).toFloat(); val near = mix.getValue(FrequencyMix.NEAR).toFloat()
        val at = (tuned * cols).toInt().coerceIn(0, cols - 1)
        val rnd = java.util.Random(tick * 7919L)
        for (i in 0 until cols) {
            val x = (i + .5f) / cols
            val colour = when { x < yours -> Ink.ink; x < yours + near -> Ink.mid; else -> newColour }
            val lit = (4 + kotlin.math.sin(i / 3.2 + tick * .15) * 3 + (if (i < cols / 4) 3 else 0) + (if (moving) rnd.nextInt(6) else 2)).toInt().coerceIn(1, rows)
            for (k in 0 until rows) {
                val c = when { i == at -> needle; k < lit -> colour; else -> OFF }
                // round dots in DOT MATRIX, ink's square pixels otherwise
                if (Hand.dots) drawCircle(c, r, Offset((i + .5f) * sx, size.height - (k + .5f) * sy))
                else drawRect(c, Offset(i * sx + sx * .12f, size.height - (k + 1) * sy + sy * .12f), androidx.compose.ui.geometry.Size(sx * .76f, sy * .76f))
            }
        }
    }
}
