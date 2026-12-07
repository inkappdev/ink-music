package app.ink.music

import androidx.compose.foundation.background
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/** The places, as the rail says them (the phone's tabs, with explore). */
val PLACES = listOf("listen", "ink", "albums", "artists", "songs", "radio", "podcasts", "lists")

/**
 * The places the rail and the places menu show (2026-11-11, a tester: let people decide what they see; "there's no point
 * in overwhelming users with online features they can't even access"): the ones hidden in settings (the look, places)
 * left out. Just your music ([Local]) hides the ones that are all online as it's turned on, as the phone's does; each can
 * be shown again, and turning it off leaves them as they are. Kept in places-hidden, a place a line.
 */
object Places {
    private val file = java.io.File(Home.dir, "places-hidden")
    val hidden = kotlinx.coroutines.flow.MutableStateFlow(runCatching { file.readLines().map { it.trim() }.filter { it in PLACES }.toSet() }.getOrDefault(emptySet()))

    /** A place shown or hidden (never the last one shown, nor the last of listen, albums, artists and songs). */
    fun show(p: String, on: Boolean) {
        val now = if (on) hidden.value - p else hidden.value + p
        if (PLACES.none { it !in now } || listOf("listen", "albums", "artists", "songs").all { it in now }) return
        put(now)
    }

    private val ONLINE = setOf("ink", "radio", "podcasts")
    // once hidden for just your music (a run with it on from before 2026-11-24 had them left out of the rail outright)
    private val hiddenOnce = java.io.File(Home.dir, "places-online-hidden")

    init { if (Local.on && !hiddenOnce.exists()) hideOnline() }

    /** The places that are all online (INK, radio, podcasts) hidden: just your music turned on. */
    fun hideOnline() {
        put(hidden.value + ONLINE)
        runCatching { hiddenOnce.writeText("") }
    }

    private fun put(now: Set<String>) {
        hidden.value = now
        runCatching { file.writeText(now.joinToString("\n")) }
    }

    @androidx.compose.runtime.Composable
    fun shown(): List<String> {
        val h by hidden.collectAsState()
        return PLACES.filter { it !in h }
    }
}

/** How the window's laid out by its width: a rail, the page and the now column; a rail and the page; the phone's. */
enum class Frame { WIDE, MIDDLE, NARROW }

fun frameOf(width: Dp) = when {
    width >= 1300.dp -> Frame.WIDE
    width >= 960.dp -> Frame.MIDDLE
    else -> Frame.NARROW
}

/**
 * The sidebar (2026-12-07, the traditional layout): search and the first places on top, the library's places under their
 * own word, then playlists, one row each, scrolling by themselves; settings, pairing and made by ink at the foot. The
 * place you're on is a raised pill.
 */
@Composable
fun Rail(place: String, onPlace: (String) -> Unit, onFind: () -> Unit, onSettings: () -> Unit) {
    val lists by Server.playlists.collectAsState()
    val here by HereLists.all.collectAsState()
    val at = Nav.pages.lastOrNull()
    val tube by TubeAccount.playlists.collectAsState()
    val hiddenTube by HiddenLists.ids.collectAsState()
    val shown = Places.shown()
    @Composable fun Row1(word: String, lit: Boolean, onClick: () -> Unit) {
        val src = remember { MutableInteractionSource() }
        val over by src.collectIsHoveredAsState()
        BasicText(word, maxLines = 1, overflow = TextOverflow.Ellipsis, style = headline(15.sp, if (lit || over) Ink.ink else Ink.mid),
            modifier = Modifier.fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(10.dp))
                .background(if (lit) Ink.high else if (over) Ink.high.copy(alpha = .5f) else androidx.compose.ui.graphics.Color.Transparent).hoverable(src)
                .clickable(src, indication = null, onClick = felt(then = onClick)).padding(horizontal = 12.dp, vertical = 8.dp))
    }
    // a section's name: the headline face, smaller and a step dimmer than its rows, so it reads as theirs and doesn't sink among them
    @Composable fun Head(word: String) = BasicText(word, style = headline(12.sp, Ink.mid).copy(letterSpacing = .04.em), modifier = Modifier.padding(start = 12.dp, top = 20.dp, bottom = 6.dp))
    Column(Modifier.fillMaxHeight().width(RAIL - 20.dp).padding(start = 8.dp, end = 6.dp, top = 22.dp, bottom = 16.dp)) {
        Row(Modifier.padding(start = 12.dp, bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            BasicText("INK", style = headline(22.sp))
            Spacer(Modifier.weight(1f))
            // fold the sidebar in (⌘⇧\)
            Chevron('l', Ink.dim, Modifier.padding(end = 4.dp), size = 20.dp) { RailFold.set(true) }
        }
        Row1("search", false, onFind)
        shown.filter { it in setOf("listen", "ink") }.forEach { Row1(it, it == place, { onPlace(it) }) }
        Head("library")
        shown.filter { it !in setOf("listen", "ink", "lists") }.forEach { Row1(it, it == place, { onPlace(it) }) }
        if ("lists" in shown) {
            Head("playlists")
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                Row1("all playlists", place == "lists" && at == null) { onPlace("lists") }
                Row1("loved songs", at == Page.List(LOVED, "Loved songs")) { Nav.open(Page.List(LOVED, "Loved songs")) }
                here.forEach { l -> Row1(l.name, (at as? Page.List)?.id == l.id) { Nav.open(Page.List(l.id, l.name)) } }
                tube.filter { TubeAccount.listId(it) !in hiddenTube }.forEach { t -> Row1(t.title, (at as? Page.Tube)?.album?.url == t.url) { Nav.open(Page.Tube(t)) } }
                lists.forEach { l -> Row1(l.name, (at as? Page.List)?.id == l.id) { Nav.open(Page.List(l.id, l.name)) } }
            }
        } else Spacer(Modifier.weight(1f))
        Spacer(Modifier.height(10.dp))
        RailPairing()
        // a newer version out, said where it's always in sight: a click shows it on listen, its notes and UPDATE
        val offer by Updates.offer.collectAsState()
        offer?.let { u ->
            Column(Modifier.padding(start = 12.dp, bottom = 12.dp)) {
                BasicText("new ink music", style = pixel(12.sp, Ink.mid))
                Word(u.version, headline(18.sp), touch = 6.dp) { Nav.go("listen") }
            }
        }
        Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Word("settings", pixel(13.sp, Ink.mid), touch = 6.dp, onClick = onSettings)
            Spacer(Modifier.width(14.dp))
            Word("your year", pixel(13.sp, Ink.mid), touch = 6.dp) { Nav.open(Page.Year) }
        }
        // made by ink, a small pixel heart after it; ink its own website (the quiet funnel, never a nag)
        Row(Modifier.padding(start = 12.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            BasicText("made by ", style = pixel(12.sp, Ink.dim))
            Word("ink", pixel(12.sp, Ink.mid)) { browse("https://play.google.com/store/apps/details?id=app.ink.launcher") }
            Spacer(Modifier.width(6.dp))
            InkHeart(Ink.dim)
        }
    }
}

val RAIL = 232.dp
/**
 * Rising in as it first shows (the rail's words as it opens), all at once: 40 ms a word one after another till 2026-11-11
 * (a tester: "remove or shorten the animation delay when opening the side panel"; the last word came a third of a second late).
 */
@Composable
private fun Modifier.rising(@Suppress("UNUSED_PARAMETER") order: Int): Modifier {
    val shown = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(Unit) { shown.animateTo(1f, androidx.compose.animation.core.tween(Motion.ENTER, easing = Motion.expo)) }
    return graphicsLayer { alpha = shown.value; translationY = (1f - shown.value) * Motion.drift.toPx() * .6f }
}

/**
 * Pair your phone, at the rail's foot while no phone is (2026-11-12: pairing was found only in settings). The first time
 * ink music opens, its QR code is there already, for the phone's own camera; after, a word that shows it again. Gone
 * once a phone is paired, or for good with "not now".
 */
object RailPair {
    private val away = java.io.File(Home.dir, "rail-pair-away")
    private val shownOnce = java.io.File(Home.dir, "rail-pair-shown")
    val hidden = kotlinx.coroutines.flow.MutableStateFlow(away.exists())
    fun putAway() { hidden.value = true; runCatching { away.writeText("") }; TubeAccount.stop() }
    /** True the first time ever asked: the code shown at once on a first open. */
    fun first(): Boolean {
        if (shownOnce.exists()) return false
        runCatching { shownOnce.writeText("") }
        return true
    }
}

@Composable
private fun RailPairing() {
    val peers by SyncHub.peers.collectAsState()
    val hidden by RailPair.hidden.collectAsState()
    if (peers.isNotEmpty() || hidden) return
    val code by TubeAccount.code.collectAsState()
    val link by TubeAccount.link.collectAsState()
    LaunchedEffect(Unit) { if (RailPair.first() && TubeAccount.code.value == null) TubeAccount.await() }
    Column(Modifier.padding(bottom = 22.dp, end = 18.dp)) {
        val c = code
        if (c == null) {
            Pill("PAIR YOUR PHONE", small = true) { TubeAccount.await() }
            Word("not now", pixel(12.sp, Ink.mid), Modifier.padding(top = 6.dp), touch = 6.dp) { RailPair.putAway() }
        } else {
            BasicText("PAIR YOUR PHONE", style = headline(16.sp), modifier = Modifier.padding(bottom = 10.dp))
            link?.let { QrCode(it, Modifier.size(140.dp)) }
            BasicText(c, style = pixel(12.sp, Ink.mid), modifier = Modifier.padding(top = 8.dp))
            Word("hide", pixel(12.sp, Ink.mid), Modifier.padding(top = 6.dp), touch = 6.dp) { TubeAccount.stop() }
        }
    }
}

/** The rail folded in: INK (a click, the INK place) and the arrow by it that brings the rail back out. */
@Composable
fun FoldedRail(onInk: () -> Unit) {
    Column(Modifier.width(FOLDED).fillMaxHeight().padding(start = SIDE, top = TOP + 40.dp)) {
        // the arrow on the word's middle (it sat low, by the top of its box)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Word("INK", headline(22.sp), Modifier.padding(vertical = 2.dp), touch = 6.dp, onClick = onInk)
            Spacer(Modifier.width(10.dp))
            Chevron('r', Ink.dim, size = 20.dp) { RailFold.set(false) }
        }
    }
}

/** The rail folded in: as wide as INK and its arrow. */
val FOLDED = 112.dp
val FOLD_LEFT = listOf("..#", ".#.", "#..", ".#.", "..#")
val FOLD_RIGHT = listOf("#..", ".#.", "..#", ".#.", "#..")

/** The rail folded in (2026-11-10, kept): the page takes its room, the INK wordmark left with an arrow by it to bring it out. */
object RailFold {
    private val file = java.io.File(Home.dir, "rail-folded")
    val on = kotlinx.coroutines.flow.MutableStateFlow(file.exists())
    fun set(t: Boolean) { on.value = t; runCatching { if (t) file.writeText("") else file.delete() } }
}
/**
 * The widest a sentence or a paragraph runs (a quote, a note, notes): about 45 to 60 letters a line, the same at every
 * size. Lists, grids and shelves take the room there is; words to read wrap here, so a smaller size leaves black
 * beside them rather than one line across the screen (2026-11-10: the record of the day's quote at 80%).
 */
val READ = 640.dp
/** How narrow and how wide the now column can be dragged. */
val NOW_LEAST = 300.dp
val NOW_MOST = 620.dp
