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
    val shown = Places.shown()
    @Composable fun Row1(word: String, lit: Boolean, onClick: () -> Unit) {
        val src = remember { MutableInteractionSource() }
        val over by src.collectIsHoveredAsState()
        BasicText(word, maxLines = 1, overflow = TextOverflow.Ellipsis, style = pixel(14.sp, if (lit || over) Ink.ink else Ink.mid),
            modifier = Modifier.fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(10.dp))
                .background(if (lit) Ink.high else if (over) Ink.raised else Ink.black).hoverable(src)
                .clickable(src, indication = null, onClick = felt(then = onClick)).padding(horizontal = 12.dp, vertical = 8.dp))
    }
    @Composable fun Head(word: String) = BasicText(word, style = pixel(12.sp, Ink.dim), modifier = Modifier.padding(start = 12.dp, top = 18.dp, bottom = 6.dp))
    Column(Modifier.width(RAIL).fillMaxHeight().padding(start = 10.dp, end = 6.dp, top = TOP, bottom = 14.dp)) {
        Row(Modifier.padding(start = 12.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            BasicText("INK", style = headline(22.sp))
            Spacer(Modifier.weight(1f))
            // fold the sidebar in (⌘⇧\)
            Pixel(FOLD_LEFT, "fold the places away", Ink.dim, Modifier.padding(end = 8.dp), cell = 2.dp) { RailFold.set(true) }
        }
        Row1("search", false, onFind)
        shown.filter { it in setOf("listen", "ink") }.forEach { Row1(it, it == place, { onPlace(it) }) }
        Head("library")
        shown.filter { it !in setOf("listen", "ink", "lists") }.forEach { Row1(it, it == place, { onPlace(it) }) }
        if ("lists" in shown) {
            Head("playlists")
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                Row1("all playlists", place == "lists") { onPlace("lists") }
                Row1("loved songs", false) { Nav.open(Page.List(LOVED, "Loved songs")) }
                here.forEach { l -> Row1(l.name, false) { Nav.open(Page.List(l.id, l.name)) } }
                lists.forEach { l -> Row1(l.name, false) { Nav.open(Page.List(l.id, l.name)) } }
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

val RAIL = 210.dp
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
            Pixel(FOLD_RIGHT, "the places beside", Ink.dim, cell = 2.dp) { RailFold.set(false) }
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
val NOW = 360.dp
/**
 * The widest a sentence or a paragraph runs (a quote, a note, notes): about 45 to 60 letters a line, the same at every
 * size. Lists, grids and shelves take the room there is; words to read wrap here, so a smaller size leaves black
 * beside them rather than one line across the screen (2026-11-10: the record of the day's quote at 80%).
 */
val READ = 640.dp
/** How narrow and how wide the now column can be dragged. */
val NOW_LEAST = 300.dp
val NOW_MOST = 620.dp

/**
 * The now column: what's playing kept beside whatever's browsed (the phone's player, small). The cover with the
 * line along its top and the times over it, the song, its artist and record, the controls; then up next, the
 * lyrics or where it plays, chosen by a word. The cover opens the player, the whole window.
 */
@Composable
fun NowColumn(onTuck: () -> Unit, open: (Page) -> Unit) {
    val now by Player.now.collectAsState()
    val trouble by Player.trouble.collectAsState()
    var shows by remember { mutableStateOf("up next") }
    val wide by Tuck.width.collectAsState()
    Row(Modifier.fillMaxHeight()) {
    // its left edge, dragged: the column wider or narrower (kept); a hairline under the mouse says it can be
    val edge = remember { MutableInteractionSource() }
    val over by edge.collectIsHoveredAsState()
    var dragging by remember { mutableStateOf(false) }
    val density = androidx.compose.ui.platform.LocalDensity.current
    Box(
        Modifier.width(12.dp).fillMaxHeight().hoverable(edge)
            .pointerHoverIcon(androidx.compose.ui.input.pointer.PointerIcon(java.awt.Cursor(java.awt.Cursor.E_RESIZE_CURSOR)))
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { dragging = true }, onDragEnd = { dragging = false; Tuck.keepWidth() }, onDragCancel = { dragging = false },
                ) { c, dx -> c.consume(); Tuck.width.value = (Tuck.width.value - with(density) { dx.toDp() }).coerceIn(NOW_LEAST, NOW_MOST) }
            },
        contentAlignment = Alignment.Center,
    ) { if (over || dragging) Box(Modifier.width(1.dp).fillMaxHeight().padding(vertical = TOP + 40.dp).background(if (dragging) Ink.mid else Ink.line)) }
    // the soft look: the column a raised card beside the page (depth by surface, 2026-12-05)
    Column(Modifier.width(wide).fillMaxHeight().padding(end = (SIDE - 12.dp).coerceAtLeast(8.dp), top = (TOP - 8.dp).coerceAtLeast(12.dp), bottom = 16.dp).card(24.dp).padding(start = 18.dp, end = 18.dp, top = 6.dp, bottom = 14.dp)) {
        // tucked away, down into the bar along the foot (it shows what's playing instead; its ↑ brings this back)
        Box(Modifier.fillMaxWidth().height(36.dp)) {
            Pixel(TUCK, "down into the bar", Ink.mid, Modifier.align(Alignment.CenterEnd).offset(x = 8.dp), onClick = onTuck)
        }
        val n = now
        if (n == null) {
            BasicText("NOTHING PLAYING", style = headline(22.sp, Ink.dim))
            Spacer(Modifier.height(6.dp))
            trouble?.let { NoSound(it) } ?: BasicText("a record, a song or a station: what you play shows here", style = pixel(12.sp, Ink.mid))
            return@Column
        }
        val cover = rememberCover(n.song, 720)
        val pos by Player.position.collectAsState()
        val heard by Player.heard.collectAsState()
        val on by Casting.on.collectAsState()
        // the times, what's heard between them (a click drops the signal path down over the column, again takes it
        // away; it opened the whole player, the path a second click there), the line along the cover's top
        val hh = heard?.takeIf { it.id == n.song.id && on == null }
        var pathDown by remember { mutableStateOf(false) }
        Scrubber(n, cover?.accent ?: Ink.ink) {
            hh?.let { h -> Word(h.word, pixel(12.sp, if (h.lossless || pathDown) Ink.ink else Ink.mid)) { pathDown = !pathDown } }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
        Column(Modifier.fillMaxSize()) {
        // the song small, so up next and the lyrics have the column (2026-10-28): the cover
        // under the line, its words beside it; the cover opens the player, the big one; a right click its options
        var menuAt by remember { mutableStateOf<androidx.compose.ui.geometry.Offset?>(null) }
        Row(Modifier.rightClick { menuAt = it }, verticalAlignment = Alignment.Top) {
            // inside what was clicked, so the menu opens from the click
            menuAt?.let { SongMenu(n.song, open, null, it, playing = true) { menuAt = null } }
            Opens(Modifier.size(112.dp), { open(Page.Playing) }, left = true) {
                CoverOf(n.song, n.song.album.ifEmpty { n.song.title }, Modifier.fillMaxSize(), px = 720, moving = n.playing)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f).padding(top = 2.dp)) {
                val (title, artist) = said(n)
                // a station's song, as it says it (OnAirSong): its title opens find with it typed, its artist their page; the
                // song found, a heart to love it and "add" to put it in a list
                val aired = rememberAired(n)
                val airedSong = rememberAiredSong(n)
                Row(verticalAlignment = Alignment.Top) {
                    WholeWords(title.uppercase(), headline(19.sp), 3, Modifier.weight(1f).then(
                        if (aired != null) Modifier.clickable(remember { MutableInteractionSource() }, indication = null,
                            onClick = felt { OnAirSong.find(aired.title, aired.artist!!) })
                        // the song's own name: a click goes to it (in the songs list, or its record)
                        else Modifier.clickable(remember { MutableInteractionSource() }, indication = null, onClick = felt { GoToPlaying.go(n.song) })))
                    Heart(airedSong ?: n.song, 2.dp, Modifier.offset(x = 8.dp, y = (-6).dp))
                }
                Spacer(Modifier.height(4.dp))
                Word(artist.lowercase(), pixel(13.sp)) {
                    if (n.song.episode) Pods.page(n.song)?.let(open)
                    else if (aired != null) open(Page.Artist(aired.artist!!.substringBefore(", ")))
                    else if (!n.song.station) open(Page.Artist(n.song.albumArtist.ifBlank { n.song.artist.substringBefore(", ") }))
                }
                airedSong?.let { s -> Word("add to a list", pixel(12.sp, Ink.mid), touch = 6.dp) { open(Page.AddTo(s)) } }
                if (n.song.album.isNotEmpty()) Word(n.song.album.lowercase(), pixel(12.sp, Ink.mid)) { open(Page.Record(n.song.albumId, n.song)) }
                on?.let { BasicText("on ${it.name.lowercase()}", style = pixel(12.sp, Ink.mid)) }
            }
        }
        Spacer(Modifier.height(10.dp))
        Controls(n, Modifier.fillMaxWidth())
        // the volume, and at its end the mini player (over every window) and the player, the whole screen: here, as the
        // words below filled their row once sleep joined them and squeezed these two over each other (2026-11-10)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Volume(Modifier.weight(1f).offset(x = (-8).dp), line = 200.dp, shrinks = true)
            // how one song turns into the next, beside the volume as in the bar (TransitionWord)
            TransitionWord(Modifier.padding(horizontal = 10.dp), 13.sp)
            Row(Modifier.offset(x = 8.dp)) {
                Pixel(SHRINK, "mini player", Ink.mid) { Mini.open() }
                Pixel(FULL, "full screen", Ink.mid) { Win.full(true); open(Page.Playing) }
            }
        }
        Spacer(Modifier.height(8.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.line))
        Spacer(Modifier.height(10.dp))
        // across the column, as the controls are; sleep's "song's end" just "end" in the narrowest (it ran past the edge)
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
        val tight = maxWidth < 300.dp
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            // the lyrics are the player's (2026-10-28)
            for (w in listOf("up next", "play on")) Chip(w, w == shows) { shows = w }
            // stop: the music over, the queue let go, this column gone (the phone's)
            Chip("stop", false, act = true) { Player.stop() }
            // sleep: each click the next (15, 30, 60 minutes, the song's end, off), lit while it's set, the minutes left
            val sleep by Sleep.at.collectAsState()
            val tick by androidx.compose.runtime.produceState(0L, sleep) { while (sleep > 0) { value = System.currentTimeMillis(); kotlinx.coroutines.delay(20_000) } }
            remember(sleep, tick, tight) {
                if (sleep == 0L) "sleep" else Sleep.said().removePrefix("sleep · ").let { if (tight && it == "song's end") "end" else it }
            }.let { w -> Chip(w, sleep != 0L, act = true) { Sleep.next() } }
        }
        }
        Spacer(Modifier.height(8.dp))
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (shows) {
                "up next" -> {
                    val list = rememberLazyListState()
                    // the song playing near the top as the song changes
                    LaunchedEffect(n.index) { if (n.index > 1) list.animateScrollToItem(n.index - 1) }
                    Column {
                        RadioWord()
                        QueueList(open, list, PaddingValues(bottom = 16.dp), Modifier.fillMaxSize())
                    }
                }
                else -> Column(Modifier.verticalScroll(rememberScrollState())) { PlayOnList(small = true) }
            }
        }
        }
        // the signal path, unrolling down from the line over the song and up next
        androidx.compose.animation.AnimatedVisibility(
            pathDown && hh != null,
            enter = androidx.compose.animation.expandVertically(androidx.compose.animation.core.tween(Motion.ENTER * 2, easing = Motion.expo), expandFrom = Alignment.Top) +
                androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(Motion.ENTER, easing = Motion.expo)),
            exit = androidx.compose.animation.shrinkVertically(androidx.compose.animation.core.tween(Motion.ENTER, easing = Motion.expo), shrinkTowards = Alignment.Top) +
                androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(Motion.EXIT, easing = Motion.expo)),
        ) { SignalColumn(hh, { pathDown = false }) }
        }
    }
}
}

/** The now column tucked away (kept): the window's foot bar shows what's playing instead. */
object Tuck {
    private val file = java.io.File(Home.dir, "now-tucked")
    private val wideFile = java.io.File(Home.dir, "now-width")
    /** The now column's width, as dragged (kept). */
    val width = kotlinx.coroutines.flow.MutableStateFlow(runCatching { wideFile.readText().trim().toFloat().dp }.getOrDefault(NOW).coerceIn(NOW_LEAST, NOW_MOST))
    fun keepWidth() { runCatching { wideFile.writeText(width.value.value.toString()) } }
    val on = kotlinx.coroutines.flow.MutableStateFlow(file.exists())
    fun set(t: Boolean) { on.value = t; runCatching { if (t) file.writeText("") else file.delete() } }
}
