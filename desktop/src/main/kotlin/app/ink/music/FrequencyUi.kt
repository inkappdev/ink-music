@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package app.ink.music

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** A dot not lit, and Nothing's red for live (DOT MATRIX's one interrupt). */
private val OFF get() = if (Ink.paper) Color(0xFFD9D8D3) else Color(0xFF262626)
private val LIVE = Color(0xFFD71921)

/**
 * Its two hands (the phone's): in DOT MATRIX, Nothing's (Doto, Space Grotesk, Space Mono in capitals, round dots, a pill,
 * a red live); else ink's own (Archivo Black, Silkscreen, square pixels, a big word).
 */
private fun label(color: Color = Ink.mid) = pixel(13.sp, color)   // the soft look: small words in the small face, sentence case (the Space Mono capitals were Nothing's)
private fun said(word: String) = word
private fun grotesk(size: TextUnit, color: Color = Ink.ink) =
    if (Hand.dots) TextStyle(fontFamily = DotMatrix.Grotesk, fontSize = size, color = color, letterSpacing = (-.01).em)
    else if (size.value >= 20f) headline(size, color) else pixel(12.sp, color)
private fun hero(size: TextUnit) = if (Hand.dots) TextStyle(fontFamily = DotMatrix.Doto, fontSize = size, color = Ink.ink, letterSpacing = (-.02).em) else headline(size)
private fun figure(size: TextUnit) = if (Hand.dots) TextStyle(fontFamily = DotMatrix.Mono, fontSize = size, color = Ink.ink) else headline(size)

/**
 * FREQUENCY on listen, the phone's card in ink's own hand (2026-11-27; the phone's since 2026-11-25, #16): your mix as a
 * field of pixels that is also the dial. The needle, a column of the playing cover's colour, is dragged or clicked
 * anywhere along it, tuning between yours, near and new; it reads as a frequency, 20 Hz (all yours) to 20 kHz (all new).
 * Under it: where it's tuned in words and what that means, each share as a figure and a ten-segment bar, the mood if one's
 * on (picked on the moods page), and PLAY. Half the page wide at most, as the computer's pages are.
 */
@Composable
fun FrequencyCard() {
    val d by YourFrequency.dials.collectAsState()
    val starting by YourFrequency.starting.collectAsState()
    val first by YourFrequency.first.collectAsState()
    val queue by Player.queue.collectAsState()
    val now by Player.now.collectAsState()
    val on = first != null && queue.any { it.id == first }
    val playing = on && now?.playing == true
    // the needle while it's moved (kept to the dials once let go: each turn finds its songs again)
    var tuned by remember(d.tuned) { mutableFloatStateOf(d.tuned.toFloat()) }
    val cover = if (on) now?.song?.let { Covers.accentOf(it) } else null
    fun let(t: Float) {
        // let go at concert A: DOT MATRIX turns (the phone's easter egg), the needle left where it is
        if (DotMatrix.isA(FrequencyMix.hzOf(t.toDouble()))) DotMatrix.set(!DotMatrix.on.value)
        YourFrequency.turn(d.copy(tuned = t.toDouble().coerceIn(0.0, 1.0)))
    }
    // the mouse over the dial (2026-11-27, Bronson): the needle, the readout, the words and the shares follow it, a click
    // sets it; the wheel moves the needle a step a notch, kept once it rests. Heard as it goes: a tick a column (Tick)
    var hover by remember { androidx.compose.runtime.mutableStateOf<Float?>(null) }
    var wide by remember { mutableIntStateOf(1) }
    val lastCol = remember { intArrayOf(-1) }
    fun heard(x: Float) {
        val col = (x * 26).toInt().coerceIn(0, 25)
        if (col == lastCol[0]) return
        lastCol[0] = col
        if (x == DotMatrix.A_AT) Tick.a() else Tick.tick()
    }
    var wheeled by remember { mutableIntStateOf(0) }
    LaunchedEffect(wheeled) { if (wheeled > 0) { kotlinx.coroutines.delay(700); let(tuned) } }
    val shown = hover ?: tuned
    val t = shown.toDouble()
    // near concert A the readout settles on 440, a notch to find
    val (hz, unit) = if (DotMatrix.isA(FrequencyMix.hzOf(t))) "440" to "Hz" else FrequencyMix.hz(t)

    // a wide window (2026-11-29, Bronson: blank to its right): the dial at its width, what's coming up beside it
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
    val two = maxWidth >= 1080.dp
    // the soft look: the dial a raised card (2026-12-07)
    // the card stops at 1480 dp and its two halves share it (the dial a little wider), not a dial of 620 with black beside it (2026-12-07, Bronson: "too much empty space")
    Row(Modifier.widthIn(max = 1480.dp).card(28.dp).padding(26.dp)) {
    Column(if (two) Modifier.weight(1.25f) else Modifier.widthIn(max = 620.dp).fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            BasicText("Frequency", style = headline(32.sp))
            if (playing && Hand.dots) Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(6.dp).background(LIVE, CircleShape))
                BasicText("live", style = label(), modifier = Modifier.padding(start = 6.dp))
            } else BasicText(said(when { playing -> "playing"; starting -> "finding"; on -> "paused"; else -> "your music, never ends" }),
                style = label(if (playing) Ink.ink else Ink.dim))
        }
        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.Bottom) {
            BasicText(hz, style = hero(64.sp))
            BasicText(said(unit.lowercase()), style = label(), modifier = Modifier.padding(start = 6.dp, bottom = 12.dp))
        }
        Pixels(shown, playing, if (on && cover != null) cover else Ink.ink, cover ?: Ink.dim, hover, Modifier.fillMaxWidth().padding(top = 12.dp).height(150.dp)
            .onSizeChanged { wide = it.width.coerceAtLeast(1) }
            .pointerHoverIcon(PointerIcon.Hand)
            .onPointerEvent(PointerEventType.Move) { val x = DotMatrix.detent((it.changes.first().position.x / wide).coerceIn(0f, 1f)); heard(x); hover = x }
            .onPointerEvent(PointerEventType.Exit) { hover = null; lastCol[0] = -1 }
            .onPointerEvent(PointerEventType.Scroll) { e ->
                val dl = e.changes.first().scrollDelta
                val step = if (kotlin.math.abs(dl.x) > kotlin.math.abs(dl.y)) dl.x else -dl.y
                if (step == 0f) return@onPointerEvent
                tuned = DotMatrix.detent((tuned + kotlin.math.sign(step) / 26f).coerceIn(0f, 1f))
                hover = null; heard(tuned); wheeled++
                e.changes.forEach { it.consume() }
            }
            .pointerInput(d) { detectTapGestures { tuned = DotMatrix.detent((it.x / size.width).coerceIn(0f, 1f)); let(tuned) } }
            .pointerInput(d) {
                detectHorizontalDragGestures(onDragEnd = { let(tuned) }) { change, _ ->
                    change.consume()
                    // 440 is a notch: the needle snaps to it near it
                    tuned = DotMatrix.detent((change.position.x / size.width).coerceIn(0f, 1f))
                }
            })
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf("yours", "near", "new").forEach { BasicText(said(it), style = label(Ink.dim)) }
        }
        BasicText(FrequencyMix.said(t).let { if (Hand.dots) it.replaceFirstChar { c -> c.uppercase() } else it.uppercase() }, style = grotesk(24.sp), modifier = Modifier.padding(top = 18.dp))
        BasicText(FrequencyMix.meaning(t), style = grotesk(14.sp, Ink.mid), modifier = Modifier.padding(top = 4.dp))
        // each share: its figure and a ten-segment bar, live while the needle's dragged
        val mix = remember(shown) { FrequencyMix.shares(FrequencyMix.Dials(t)) }
        val y = Math.round(mix.getValue(FrequencyMix.YOURS) * 100).toInt(); val n = Math.round(mix.getValue(FrequencyMix.NEAR) * 100).toInt()
        Row(Modifier.fillMaxWidth().padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            listOf(Triple("yours", y, Ink.ink), Triple("near", n, Ink.mid), Triple("new", 100 - y - n, if (on && cover != null) cover else Ink.mid)).forEach { (word, pct, colour) ->
                Column(Modifier.weight(1f)) {
                    BasicText(said(word), style = label())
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
        if (!two) FrequencySide(on, coming = false)
        // a mood's picked on the moods page (ink's twelve, each playing this in it): here only said, and put away in a click
        InkMoods.ALL.firstOrNull { it.key == d.mood }?.let { m ->
            Row(Modifier.padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                BasicText(said("in ${m.name.lowercase()}"), style = label())
                BasicText(said("off"), style = label(Ink.ink), modifier = Modifier.clickable(remember { MutableInteractionSource() }, indication = null,
                    onClick = felt { YourFrequency.turn(d.copy(mood = "")) }))
            }
        }
        // play: in ink's own hand a big word, as ink's buttons are; Nothing's pill in DOT MATRIX, the one round button here
        Pill(when { starting -> "Finding"; playing -> "Pause"; else -> "Play" }, Modifier.padding(top = 22.dp), filled = true, off = starting) {
            if (!starting) { if (!on) YourFrequency.start() else Player.toggle() }
        }
        // under it, where the card was blank: what's been played this sitting, and what it let go by
        if (two && on) { SoFar(); PassedBy(true) }
    }
    if (two) Column(Modifier.weight(1f).padding(start = 64.dp)) { FrequencySide(on, coming = true) }
    }
    }
}

/**
 * Beside the dial on a wide window (under it on a narrow one, without what's coming): what it plays next, each said as
 * yours, near or new, a click playing it; then what stuck, and what it passed by.
 */
@Composable
private fun FrequencySide(on: Boolean, coming: Boolean) {
    val first by YourFrequency.first.collectAsState()
    if (coming) {
        val queue by Player.queue.collectAsState()
        val now by Player.now.collectAsState()
        BasicText("Coming up", style = headline(20.sp))
        val at = now?.index ?: -1
        val next = if (on && at >= 0) queue.drop(at + 1).take(8) else emptyList()
        val starting by YourFrequency.starting.collectAsState()
        if (next.isEmpty() && (on || starting)) Finding()
        else if (next.isEmpty()) BasicText(said("play, and what it finds shows here"), style = label(Ink.dim), modifier = Modifier.padding(top = 14.dp))
        next.forEachIndexed { k, s ->
            Row(Modifier.fillMaxWidth().padding(top = 14.dp).pointerHoverIcon(PointerIcon.Hand)
                .clickable(remember { MutableInteractionSource() }, indication = null, onClick = felt { Player.jump(at + 1 + k) }),
                verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    BasicText(s.title.uppercase(), style = headline(18.sp), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    BasicText(said(s.artist.lowercase()), style = label(Ink.mid), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                }
                // the lane in the dial's own colours (yours white, near grey, new the cover's), a dot and its word
                YourFrequency.laneOf(s)?.let { lane ->
                    val dot = when (lane) { "yours" -> Ink.ink; "near" -> Ink.mid; else -> now?.song?.let { c -> rememberCover(c, 300)?.accent } ?: Ink.ink }
                    Row(Modifier.padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(7.dp).background(dot, CircleShape))
                        BasicText(said(lane), style = label(if (lane == "yours") Ink.ink else Ink.mid), modifier = Modifier.padding(start = 8.dp))
                    }
                }
            }
        }
    }
    // what stuck (FrequencyMemory): the artists it brought you that you've since loved or played away from it
    val stuck by androidx.compose.runtime.produceState<List<String>>(emptyList(), first) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching { YourFrequency.stuck() }.getOrDefault(emptyList()) }
    }
    // each a record of theirs, small, developing in one after another (2026-11-29, Bronson: "more visual"): dots first,
    // then the cover itself over them; a click, their page
    if (stuck.isNotEmpty()) Column(Modifier.padding(top = if (coming) 32.dp else 18.dp)) {
        BasicText("Found here, now yours", style = headline(20.sp))
        val shown = if (coming) 6 else 5
        if (coming) {
            // three across, each a third of the side less the gaps, so a row fills it (the tiles stood at one end with black beside them)
            androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 10.dp)) {
                val side = (maxWidth - 32.dp) / 3
                @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
                androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    stuck.take(shown).forEachIndexed { k, name -> FoundTile(name, k, side) }
                }
            }
        } else Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            stuck.take(shown).forEachIndexed { k, name -> FoundTile(name, k, 64.dp) }
        }
        if (stuck.size > shown) BasicText(said("and ${stuck.size - shown} more"), style = label(Ink.mid), modifier = Modifier.padding(top = 8.dp))
    }
    if (!coming) PassedBy(false)
}

/** Passed by: what it found and let go unplayed, a click plays one (YourFrequency.passed); on the dial's side under Pause when there's two. */
@Composable
private fun PassedBy(wide: Boolean) {
    val passed by YourFrequency.passed.collectAsState()
    if (passed.isNotEmpty()) Column(Modifier.padding(top = if (wide) 30.dp else 26.dp)) {
        BasicText("Passed by", style = headline(20.sp))
        passed.take(if (wide) 6 else 8).forEach { s ->
            Row(Modifier.fillMaxWidth().padding(top = 10.dp).pointerHoverIcon(PointerIcon.Hand)
                .clickable(remember { MutableInteractionSource() }, indication = null, onClick = felt { YourFrequency.playPassed(s) }), verticalAlignment = Alignment.CenterVertically) {
                BasicText(said(s.title.lowercase()), style = label(Ink.ink), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                BasicText(said(s.artist.lowercase()), style = label(Ink.dim), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.padding(start = 10.dp))
            }
        }
    }
}

/**
 * The pixels: 26 columns of 13, lit by the mix the needle makes (as many columns white as its share is yours, then 70% for
 * near, then the cover's colour for new), the needle a whole column of the cover's colour. While playing the columns rise
 * and fall seven times a second; at rest they hold a quiet shape.
 */
@Composable
private fun Pixels(tuned: Float, moving: Boolean, needle: Color, newColour: Color, hover: Float?, modifier: Modifier) {
    val cols = 26; val rows = 13
    var tick by remember { mutableIntStateOf(0) }
    // still with less motion (Moves)
    val less by Moves.less.collectAsState()
    // on the beat when the song's is known (automix's measure, else the tempo read: the bar's), else the old seven a second
    val now by Player.now.collectAsState()
    val songId = now?.song?.id
    val period by androidx.compose.runtime.produceState(0.0, songId) {
        value = 0.0
        val id = songId ?: return@produceState
        while (value == 0.0) {
            value = Crossfade.endsOf(id)?.let { e -> (e.head ?: e.tail)?.takeIf { it.sure >= Beat.SURE }?.period } ?: Tempos.kept(id)?.takeIf { it.bpm > 0 }?.let { 60_000 / it.bpm } ?: 0.0
            if (value == 0.0) kotlinx.coroutines.delay(2_000)
        }
    }
    val beating = period > 0
    LaunchedEffect(moving, less, beating) { if (moving && !less) while (true) { kotlinx.coroutines.delay(if (beating) 33 else 140); tick++ } }
    // drawn again through its first second: arriving with listen's cascade (faded in from nothing), its first drawing
    // could be kept empty and the dial stayed blank till a click (2026-11-27, Bronson)
    var settle by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { repeat(12) { kotlinx.coroutines.delay(100); settle++ } }
    Canvas(modifier) {
        if (settle < 0 || tick < 0) return@Canvas
        val sx = size.width / cols; val sy = size.height / rows
        val mix = FrequencyMix.shares(FrequencyMix.Dials(tuned.toDouble()))
        val yours = mix.getValue(FrequencyMix.YOURS).toFloat(); val near = mix.getValue(FrequencyMix.NEAR).toFloat()
        val at = (tuned * cols).toInt().coerceIn(0, cols - 1)
        val rnd = java.util.Random(if (beating) 0L else tick * 7919L)
        // the beat's phase from the play position: a hit at each beat falling away fast (low columns most), the rest gently moving
        val phase = if (beating) (Player.position.value / period).let { it - Math.floor(it) } else 0.0
        val hit = if (beating && moving) Math.pow(1.0 - phase, 3.0) else 0.0
        for (i in 0 until cols) {
            val x = (i + .5f) / cols
            val colour = when { x < yours -> Ink.ink; x < yours + near -> Ink.mid; else -> newColour }
            // under the mouse the columns swell, highest where it is, falling away either side
            val swell = hover?.let { h -> val d = (x - h) * cols; 6.0 * kotlin.math.exp(-d * d / 6.0) } ?: 0.0
            val lit = (4 + kotlin.math.sin(i / 3.2 + (if (beating) 0 else tick) * .15) * 3 + (if (i < cols / 4) 3 else 0) + (if (beating && moving) (hit * (6 - 4.0 * i / cols) + rnd.nextInt(2)).toInt() + 1 else if (moving) rnd.nextInt(6) else 2) + swell).toInt().coerceIn(1, rows)
            for (k in 0 until rows) {
                val c = when { i == at -> needle; k < lit -> colour; else -> OFF }
                // round dots in DOT MATRIX, ink's square pixels otherwise
                if (Hand.dots) drawCircle(c, minOf(sx, sy) * .32f, Offset((i + .5f) * sx, size.height - (k + .5f) * sy))
                else drawRect(c, Offset(i * sx + sx * .12f, size.height - (k + 1) * sy + sy * .12f), androidx.compose.ui.geometry.Size(sx * .76f, sy * .76f))
            }
        }
    }
}

/** One artist it found that stuck: a record of theirs you have, the dots developing first and the cover over them; their name under it. */
@Composable
private fun FoundTile(name: String, k: Int, side: androidx.compose.ui.unit.Dp) {
    val own = remember(name) {
        val loved = Loved.ids.value
        (Library.songs.value + TubeAccount.liked.value).filter { it.artist.substringBefore(", ").equals(name, true) }
            .let { l -> l.firstOrNull { it.id in loved } ?: l.firstOrNull() }
    }
    // none of theirs in the library (an artist found on YouTube): their photo from their page, read as it's needed, not a name on a plate for good
    val page by androidx.compose.runtime.produceState<ArtistInfo?>(null, name, own == null) {
        if (own == null) Artists.of(name).collect { if (it != null) value = it }
    }
    val song = own ?: page?.photo?.let { remember(it) { faceSong(name, it, photo = true) } }
    val less by Moves.less.collectAsState()
    // its turn: one after another, a beat apart
    var shown by remember { androidx.compose.runtime.mutableStateOf(less) }
    val clear = remember { androidx.compose.animation.core.Animatable(if (less) 1f else 0f) }
    val cover = rememberCover(song, 320)
    LaunchedEffect(cover) {
        if (less || cover == null) return@LaunchedEffect
        kotlinx.coroutines.delay(k * 160L); shown = true
        // the dots develop (450 ms), hold a moment, then the cover comes up through them
        kotlinx.coroutines.delay(900)
        clear.animateTo(1f, androidx.compose.animation.core.tween(700, easing = Motion.expo))
    }
    Column(Modifier.width(side).pointerHoverIcon(PointerIcon.Hand)
        .clickable(remember { MutableInteractionSource() }, indication = null, onClick = felt { Nav.open(Page.Artist(name)) })) {
        Box(Modifier.size(side).background(Ink.black)) {
            if (song == null) NameCover(name, side)
            else {
                if (shown && clear.value < 1f) Dithered(song, Modifier.fillMaxSize(), px = 320, print = Print.DITHER, own = true)
                cover?.let { androidx.compose.foundation.Image(it.image, null, Modifier.fillMaxSize().graphicsLayer { alpha = clear.value },
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop) }
            }
        }
        BasicText(said(name.lowercase()), style = label(Ink.mid), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp))
    }
}

/**
 * What's coming up while it's being found (2026-11-29, Bronson: a cooler wait): rows in the dial's pixels, each a cover of
 * static and its words as bars of dots changing length, a brighter sweep going down them as a tuner scanning. Still with
 * less motion (Moves).
 */
@Composable
private fun Finding(rows: Int = 5) {
    val less by Moves.less.collectAsState()
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(less) { if (!less) while (true) { kotlinx.coroutines.delay(90); tick++ } }
    Column {
        repeat(rows) { r ->
            // the sweep: a row a step brighter as it passes, a row every 4 ticks, a pause after the last
            val lit = !less && (tick / 4) % (rows + 2) == r
            val on = if (lit) Ink.mid else OFF
            Row(Modifier.padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Canvas(Modifier.size(36.dp)) {
                    val n = 6; val c = size.width / n
                    val rnd = java.util.Random(tick * 31L + r * 7L)
                    for (i in 0 until n) for (j in 0 until n) {
                        val dot = if (rnd.nextInt(3) == 0) (if (lit) Ink.ink else Ink.mid) else OFF
                        drawRect(dot, Offset(i * c + c * .12f, j * c + c * .12f), androidx.compose.ui.geometry.Size(c * .76f, c * .76f))
                    }
                }
                Column(Modifier.padding(start = 14.dp)) {
                    // the title and artist as bars of dots, their lengths wandering as names come and go
                    listOf(18 to 10, 11 to 6).forEachIndexed { line, (most, least) ->
                        val wander = if (less) 0 else ((kotlin.math.sin(tick * .21 + r * 1.7 + line * 2.3) + 1) * (most - least) / 2).toInt()
                        Row(Modifier.padding(top = if (line == 0) 0.dp else 6.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            repeat(least + wander) { Box(Modifier.size(if (line == 0) 6.dp else 4.dp).background(if (line == 0) on else OFF)) }
                        }
                    }
                }
            }
        }
        BasicText(said("finding the next ones"), style = label(Ink.dim), modifier = Modifier.padding(top = 14.dp))
    }
}

/** The sitting so far (2026-12-07, Bronson: blank space under Pause): what's played since it began, newest first, each its lane. */
@Composable
private fun SoFar() {
    val queue by Player.queue.collectAsState()
    val now by Player.now.collectAsState()
    val at = now?.index ?: -1
    val played = if (at > 0) queue.take(at).reversed().take(5) else emptyList()
    if (played.isEmpty()) return
    Column(Modifier.padding(top = 30.dp)) {
        BasicText("So far", style = headline(20.sp))
        played.forEach { s ->
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                val lane = YourFrequency.laneOf(s)
                Box(Modifier.size(7.dp).background(when (lane) { "yours" -> Ink.ink; "near" -> Ink.mid; else -> now?.song?.let { c -> rememberCover(c, 300)?.accent } ?: Ink.dim }, CircleShape))
                BasicText(said(s.title.lowercase()), style = label(Ink.ink), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.padding(start = 12.dp).weight(1f, fill = false))
                BasicText(said(s.artist.lowercase()), style = label(Ink.dim), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.padding(start = 10.dp))
            }
        }
    }
}
