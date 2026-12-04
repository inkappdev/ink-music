package app.ink.music

import androidx.compose.runtime.collectAsState
import androidx.compose.foundation.layout.width
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * How the places are got to (the bottom bar, 2026-12-04; a choice in settings, your music): a bar of words along the
 * bottom, or the place's word along the top that drops its menu down (as it was). Kept in the screens' prefs.
 */
object MenuStyle {
    val bottom = MutableStateFlow(true)
    /** The bar's places as dotted glyphs over small names, not words alone. */
    val glyphs = MutableStateFlow(true)
    private var prefs: android.content.SharedPreferences? = null

    fun start(c: Context) {
        prefs = c.getSharedPreferences("settings", Context.MODE_PRIVATE).also { bottom.value = it.getBoolean("menu-bottom", true); glyphs.value = it.getBoolean("menu-glyphs", true) }
    }

    /** 0 the bar of words, 1 the bar of glyphs, 2 the word along the top. */
    fun choose(i: Int) {
        bottom.value = i != 2; glyphs.value = i == 1
        prefs?.edit()?.putBoolean("menu-bottom", i != 2)?.putBoolean("menu-glyphs", i == 1)?.apply()
    }
    fun index() = if (!bottom.value) 2 else if (glyphs.value) 1 else 0
}

/**
 * What the library page tells the bar, which sits in the screen's foot under the mini player: the places it has
 * (hidden ones left out), the one it's on, how to go to one, and whether a scroll down has tucked the bar away.
 */
object TabBarState {
    var tabs by mutableStateOf<List<String>>(emptyList())
    var tab by mutableStateOf("listen")
    var away by mutableStateOf(false)
    var mode by mutableStateOf(false)     // the foot is laid out for a bar under the mini player
    var miniUp by mutableStateOf(false)   // a mini player stands over it
    var go: (String) -> Unit = {}

    /** The places that live under "library". */
    val LIBRARY = listOf("albums", "artists", "songs", "podcasts", "lists")
}

/**
 * The bar: listen, ink, library, radio, find, as words in a rounded bar (a hairline round it, a step up from the page);
 * the place you're on lit in a pill. Library opens a second row of what's in it (albums, artists, songs, podcasts, lists)
 * and closes again once one is chosen. Over it the mini player floats.
 */
@Composable
fun TabBar(frost: HazeState, pages: Pages) {
    val tabs = TabBarState.tabs
    val tab = TabBarState.tab
    val group = tabs.filter { it in TabBarState.LIBRARY }
    var open by remember { mutableStateOf(false) }
    LaunchedEffect(tab) { open = false }
    // a group of one is that place itself, no second row
    val first = listOf("listen", "ink").filter { it in tabs }
    val last = listOf("radio").filter { it in tabs }
    val middle = when (group.size) { 0 -> emptyList(); 1 -> group; else -> listOf("library") }
    val words = first + middle + last + "find"
    val shape = RoundedCornerShape(26.dp)
    val dotted by MenuStyle.glyphs.collectAsState()
    Column(Modifier.fillMaxWidth()) {
        // what scrolls toward it softens just above (as the mini player's own does), when no mini player stands there
        if (!TabBarState.miniUp) Box(Modifier.fillMaxWidth().height(BAND).softEdge(frost, towardBottom = true))
        Box(Modifier.fillMaxWidth().background(Ink.black).padding(start = 12.dp, end = 12.dp, top = if (TabBarState.miniUp) 0.dp else 0.dp, bottom = 6.dp)) {
            Column(Modifier.fillMaxWidth().clip(shape).background(Ink.raised).border(1.dp, Ink.line, shape).padding(horizontal = 6.dp, vertical = 6.dp)) {
                AnimatedVisibility(
                    open && group.size > 1,
                    enter = expandVertically(tween(Motion.ENTER, easing = Motion.expo)) + fadeIn(tween(Motion.ENTER, easing = Motion.expo)),
                    exit = shrinkVertically(tween(Motion.EXIT, easing = Motion.expo)) + fadeOut(tween(Motion.EXIT, easing = Motion.expo)),
                ) {
                    Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                        group.forEach { t -> BarWord(t, t == tab, Modifier.weight(1f)) { open = false; TabBarState.go(t) } }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    words.forEach { w ->
                        val lit = if (w == "library") tab in group || open else w == tab
                        BarWord(w, lit, Modifier.weight(1f), glyph = if (dotted) GLYPHS[w] ?: GLYPHS[group.firstOrNull { it == w }] ?: GLYPHS["library"] else null) {
                            when (w) {
                                "library" -> open = !open
                                "find" -> pages.open(Page.Find)
                                else -> { open = false; TabBarState.go(w) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BarWord(word: String, lit: Boolean, modifier: Modifier, glyph: List<String>? = null, onClick: () -> Unit) {
    Box(
        modifier.height(if (glyph != null) 56.dp else 40.dp).clip(RoundedCornerShape(if (glyph != null) 22.dp else 20.dp)).background(if (lit) Ink.high else Ink.raised)
            .clickable(remember { MutableInteractionSource() }, indication = null, onClick = felt(then = onClick)),
        contentAlignment = Alignment.Center,
    ) {
        val color = if (lit) Ink.ink else Ink.mid
        if (glyph == null) BasicText(word.place(), style = pixel(14.sp, color), maxLines = 1)
        // the glyph over its name, small (as Prism's bar has); the place you're on lit
        else Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Sprite(glyph, color, 3.dp)
            androidx.compose.foundation.layout.Spacer(Modifier.height(5.dp))
            BasicText(word.place(), style = pixel(12.sp, color), maxLines = 1)
        }
    }
}

/** The places as seven-dot glyphs: a house, an ink drop, a stack of records, a home radio set, a magnifier. */
private val GLYPHS = mapOf(
    "listen" to listOf("...#...", "..###..", ".#####.", "#######", ".#...#.", ".#.#.#.", ".#####."),
    "ink" to listOf("...#...", "...#...", "..###..", ".#####.", "#######", "#######", ".#####."),
    "library" to listOf("#######", "#.....#", "#######", ".......", "#######", "#.....#", "#######"),
    "radio" to listOf("..#.....", "...#....", "########", "#......#", "#.##.#.#", "#.##.#.#", "########"),
    "find" to listOf(".####..", "#....#.", "#....#.", "#....#.", ".####..", "....##.", ".....##"),
)
