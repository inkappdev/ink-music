package app.ink.music

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.ui.draw.clip
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.unit.em
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * A mix as it's found (the phone's MixFinding): its tempo big, beating at itself, four squares stepping beside it (bar
 * one the brightest), the songs found dropping in as small covers, the newest first; how far it's read, small. A list
 * mixed has no tempo of its own: MIX, beating at 120.
 */
@Composable
fun MixFinding(st: TempoMixes.State) {
    val period = 60_000.0 / (if (st.bpm > 0) st.bpm else 120)
    var t by remember { mutableStateOf(0L) }
    LaunchedEffect(st.bpm) {
        val t0 = System.currentTimeMillis()
        while (true) paced(30) { t = System.currentTimeMillis() - t0 }
    }
    val beats = t / period
    val step = (Math.floor(beats).toLong() % 4).toInt()
    val within = (beats - Math.floor(beats)).toFloat()
    Row(verticalAlignment = Alignment.Bottom) {
        BasicText(if (st.bpm > 0) "${st.bpm}" else "MIX", style = headline(72.sp, lerp(Ink.mid, Ink.ink, 1f - within)))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.padding(bottom = 14.dp)) {
            Canvas(Modifier.width(52.dp).height(7.dp)) {
                val sq = 7.dp.toPx(); val gap = (size.width - 4 * sq) / 3
                for (i in 0 until 4) {
                    val lit = if (i == step) 1f - within * .7f else 0f
                    drawRect(lerp(if (i == 0) Ink.mid else Ink.dim, Ink.ink, lit), Offset(i * (sq + gap), 0f), Size(sq, sq))
                }
            }
            Spacer(Modifier.height(6.dp))
            BasicText(if (st.bpm > 0) "BPM" else "IN STEP", style = pixel(12.sp, Ink.mid))
        }
    }
    Spacer(Modifier.height(12.dp))
    if (st.songs.isNotEmpty()) {
        androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), userScrollEnabled = false) {
            items(st.songs.reversed().take(16), key = { it.id }) { s -> Box(Modifier.size(48.dp).animateItem()) { CoverOf(s, s.title, Modifier.fillMaxSize(), px = 160) } }
        }
        Spacer(Modifier.height(10.dp))
    }
    BasicText(
        when {
            st.bpm == 0 && st.done -> "${st.found} of ${st.of} in step, slowest to fastest, playing"
            st.bpm == 0 -> if (st.playing) "playing, building the set: ${st.read} of ${st.of} read" else "reading tempos: ${st.read} of ${st.of}"
            st.done && st.found == 0 -> "none at ${st.bpm} bpm here. another tempo?"
            st.done -> "${st.found} songs at ${st.bpm} bpm, mixing"
            st.playing -> "${st.found} found, playing. reading ${st.read} of ${st.of}"
            else -> "listening for ${st.bpm}: ${st.read} of ${st.of} read"
        },
        style = pixel(12.sp, Ink.mid),
    )
}

/**
 * A tempo chosen, and a mix begun at it (a genre's MIX IT, your music's): a card of its own (2026-12-07, Bronson: "a more fun
 * design, more prominent"): the tempo big in dots, a bar of dots that beats at it, the tempos as chips, START THE MIX as a
 * filled pill, the mix as it's found under.
 */
@Composable
fun MixAt(title: String, heading: String, line: String, start: (Int) -> Unit) {
    val st by TempoMixes.state.collectAsState()
    val ours = st?.takeIf { it.title.equals(title, true) && it.bpm > 0 }
    var bpm by remember(title) { mutableStateOf(ours?.bpm ?: 125) }
    // one bar (four beats) of dots going round at the chosen tempo
    val bar by androidx.compose.animation.core.rememberInfiniteTransition(label = "mix").animateFloat(0f, 1f,
        androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(4 * 60_000 / bpm, easing = androidx.compose.animation.core.LinearEasing)), label = "bar")
    val going = ours != null && !ours.done && ours.bpm == bpm
    Column(Modifier.widthIn(max = 1100.dp).fillMaxWidth().padding(bottom = 8.dp)) {
        Section(heading, line)
        Column(Modifier.fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(28.dp)).border(1.dp, Ink.line, androidx.compose.foundation.shape.RoundedCornerShape(28.dp)).padding(24.dp)) {
            Row(verticalAlignment = Alignment.Bottom) {
                BasicText("$bpm", style = if (Hand.dots) androidx.compose.ui.text.TextStyle(fontFamily = DotMatrix.Doto, fontSize = 96.sp, color = Ink.ink, letterSpacing = (-.02).em) else headline(96.sp))
                BasicText("bpm", style = pixel(14.sp, Ink.mid), modifier = Modifier.padding(start = 10.dp, bottom = 18.dp))
                Spacer(Modifier.weight(1f))
                Canvas(Modifier.width(360.dp).height(44.dp).padding(bottom = 10.dp)) {
                    val n = 16
                    val gap = size.width / n
                    val at = bar * n
                    for (i in 0 until n) {
                        val beat = i % 4 == 0
                        // the dot the bar is at, brightest; those just passed fading
                        val behind = ((at - i + n) % n)
                        val glow = if (behind < 3f) 1f - behind / 3f else 0f
                        val r = (if (beat) 6.dp else 3.5.dp).toPx() * (1f + .35f * glow)
                        drawCircle(Ink.ink.copy(alpha = (if (beat) .32f else .18f) + .68f * glow), r, Offset(gap * (i + .5f), size.height / 2))
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                for (t in TempoMixes.TEMPOS) Chip("$t", bpm == t, act = true) { bpm = t }
                Spacer(Modifier.weight(1f))
                Pill(if (going) "Mixing" else "Start the mix", filled = true) { start(bpm) }
            }
            ours?.let { Spacer(Modifier.height(18.dp)); MixFinding(it) }
        }
    }
}

/** "mix" beside play and shuffle (a list): played as a DJ's arc by tempo and key (TempoMixes.list). */
@Composable
fun MixWord(title: String, songs: List<Song>?, modifier: Modifier = Modifier, bold: Boolean = false) {
    if (songs.isNullOrEmpty() || songs.size < 3) return
    val st by TempoMixes.state.collectAsState()
    val going = st?.let { it.title == title && it.bpm == 0 && !it.done } == true
    // "mix" drops its shapes down under it, the last one chosen lit; one clicked starts it. A click anywhere else or esc
    // folds them away (2026-11-16, Bronson: "when you click mix and all the options open up theres no way to get rid of
    // them": they took the word's place in the row, with nothing to put it back)
    val shape by TempoMixes.shape.collectAsState()
    if (going) { if (bold) Pill("Mixing", modifier, off = true) {} else Word("mixing", pixel(14.sp, Ink.ink), modifier, touch = 8.dp) {}; return }
    Box(modifier) {
        DropWord(if (bold) "Mix" else "mix", lit = false, size = 14.sp, bold = bold, chip = bold, big = bold, rows = TempoMixes.Shape.entries.map { sh ->
            DropRow(sh.word, null, sh == shape) { TempoMixes.shape(sh); TempoMixes.list(title, songs, sh) }
        })
    }
}

/** Under a list's words while it's mixed: the mix as it's found. */
@Composable
fun MixProgress(title: String) {
    val st by TempoMixes.state.collectAsState()
    val s = st?.takeIf { it.title == title && it.bpm == 0 } ?: return
    Column(Modifier.padding(top = 16.dp)) { MixFinding(s) }
}
