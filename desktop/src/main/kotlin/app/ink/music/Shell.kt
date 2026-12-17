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

    // the place it opens on (#39, the phone's): listen unless chosen; one hidden since, the first shown
    private val firstFile = java.io.File(Home.dir, "places-first")
    val first = kotlinx.coroutines.flow.MutableStateFlow(runCatching { firstFile.readText().trim() }.getOrDefault("").takeIf { it in PLACES } ?: "listen")
    fun opensOn(p: String) { first.value = p; runCatching { firstFile.writeText(p) } }
    fun opening(): String = first.value.takeIf { it !in hidden.value } ?: PLACES.firstOrNull { it !in hidden.value } ?: "listen"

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
    if (RailStyle.words.collectAsState().value) { WordsRail(place, onPlace, onFind, onSettings); return }
    val lists by Server.playlists.collectAsState()
    val here by HereLists.all.collectAsState()
    val at = Nav.pages.lastOrNull()
    val tube by TubeAccount.playlists.collectAsState()
    val hiddenTube by HiddenLists.ids.collectAsState()
    val shown = Places.shown()
    // a row, one voice for all (the small face, 15 sp): ink when lit or under the mouse, 70% otherwise; a playlist's row has its
    // cover at the left, 30 dp rounded (`thumb`: the first song's or the list's own art; a letter when it has none)
    @Composable fun Row1(word: String, lit: Boolean, thumb: (@Composable () -> Unit)? = null, indent: androidx.compose.ui.unit.Dp = 0.dp, onClick: () -> Unit) {
        val src = remember { MutableInteractionSource() }
        val over by src.collectIsHoveredAsState()
        Row(Modifier.padding(start = indent).fillMaxWidth().clip(Ink.shape(12.dp))
            .background(if (lit) Ink.high else if (over) Ink.high.copy(alpha = .5f) else androidx.compose.ui.graphics.Color.Transparent).hoverable(src)
            .clickable(src, indication = null, onClick = felt(then = onClick)).padding(start = if (thumb != null) 6.dp else 12.dp, end = 12.dp, top = if (thumb != null) 4.dp else 8.dp, bottom = if (thumb != null) 4.dp else 8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            if (thumb != null) Box(Modifier.padding(end = 10.dp).size(30.dp).soft().background(Ink.raised)) { thumb() }
            BasicText(word.replaceFirstChar { it.uppercase() }, maxLines = 1, overflow = TextOverflow.Ellipsis, style = pixel(15.sp, if (lit || over) Ink.ink else Ink.mid), modifier = Modifier.weight(1f))
        }
    }
    // a section's name: bold and white (2026-12-07, Bronson: "Library and Playlists bolder, whiter"); Playlists is also the way to
    // the page of them all (smart ones, a new one), so there's no row for that
    @Composable fun Head(word: String, onClick: (() -> Unit)? = null, lit: Boolean = false) =
        Word(word, headline(15.sp, Ink.ink), Modifier.padding(start = 10.dp, top = 20.dp, bottom = 6.dp), touch = 4.dp) { onClick?.invoke() }
    val letter: @Composable (String) -> (@Composable () -> Unit) = { n -> { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { BasicText(n.take(1).uppercase(), style = headline(13.sp, Ink.mid)) } } }
    val cover: @Composable (Song?, String) -> (@Composable () -> Unit) = { song, n -> { if (song != null) CoverOf(song, n, Modifier.fillMaxSize(), px = 120) else letter(n)() } }
    Column(Modifier.fillMaxHeight().width(RAIL - 20.dp).padding(start = 8.dp, end = 6.dp, top = 22.dp, bottom = 16.dp)) {
        Row(Modifier.padding(start = 12.dp, bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            BasicText("INK", style = headline(22.sp))
            Spacer(Modifier.weight(1f))
            // fold the sidebar in (⌘⇧\)
            if (TOP == 0.dp) Glyph("sidebar", "hide the sidebar", Ink.dim, size = 18.dp) { RailFold.set(true) }
        }
        Row1("Search", false, onClick = onFind)
        shown.filter { it in setOf("listen", "ink") }.forEach { Row1(it, it == place, onClick = { onPlace(it) }) }
        Head("Library")
        shown.filter { it !in setOf("listen", "ink", "lists") }.forEach { Row1(it, it == place, onClick = { onPlace(it) }) }
        if ("lists" in shown) {
            Head("Playlists", onClick = { onPlace("lists") })
            // the sources as chips (kept in the session): one flat list narrowed, not a tree
            val visibleTube = tube.filter { TubeAccount.listId(it) !in hiddenTube }
            val sources = listOfNotNull("all", "here".takeIf { here.isNotEmpty() }, "youtube".takeIf { visibleTube.isNotEmpty() }, "server".takeIf { lists.isNotEmpty() })
            val pick by RailSource.now.collectAsState()
            val which = pick.takeIf { it in sources } ?: "all"
            // one word dropped down, not a chip a source wrapping in the narrow sidebar (2026-12-17, Bronson: "messy with all the blocks")
            if (sources.size > 2) Box(Modifier.padding(start = 8.dp, bottom = 8.dp)) {
                DropWord(which, which != "all", chip = true, rows = sources.map { DropRow(it, null, it == which) { RailSource.now.value = it } })
            }
            // fading at both ends, once there's more that way: a row was cut through the middle under "Playlists"
            val down = rememberScrollState()
            Column(Modifier.weight(1f).feather(down as androidx.compose.foundation.gestures.ScrollableState, 16.dp, 16.dp).verticalScroll(down)) {
                if (which == "all") {
                    Row1("Loved songs", at == Page.List(LOVED, "Loved songs"), thumb = { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Sprite(HEART, RED, 2.dp) } }) { Nav.open(Page.List(LOVED, "Loved songs")) }
                }
                // every playlist as one entry, then the ones a folder holds under it and the rest after (RailFolders)
                class Entry(val key: String, val name: String, val lit: Boolean, val thumb: @Composable () -> Unit, val open: () -> Unit)
                val entries = buildList {
                    if (which == "all" || which == "here") here.forEach { l -> add(Entry("here:" + l.id, l.name, (at as? Page.List)?.id == l.id, cover(l.songs.firstOrNull(), l.name)) { Nav.open(Page.List(l.id, l.name)) }) }
                    if (which == "all" || which == "youtube") visibleTube.forEach { t -> add(Entry("yt:" + t.url, t.title, (at as? Page.Tube)?.album?.url == t.url, cover(if (t.art == null) null else face(t), t.title)) { Nav.open(Page.Tube(t)) }) }
                    if (which == "all" || which == "server") lists.forEach { l -> add(Entry("srv:" + l.id, l.name, (at as? Page.List)?.id == l.id, cover(l.art?.let { Song("npl" + l.id, "", l.name, "", l.name, "npl" + l.id, "", 0, 1, 0, 0, art = it) }, l.name)) { Nav.open(Page.List(l.id, l.name)) }) }
                }
                val folders by RailFolders.of.collectAsState()
                val opened by RailFolders.open.collectAsState()
                val naming by RailFolders.naming.collectAsState()
                val inFolder = folders.values.flatten().toSet()
                @Composable fun Menu(e: Entry, content: @Composable () -> Unit) = WithMenu({
                    listOf(
                        folders.keys.filter { e.key !in (folders[it] ?: emptyList()) }.map { f -> "put in $f" to { RailFolders.put(e.key, f) } },
                        listOf("put in a new folder…" to { RailFolders.naming.value = e.key }) + (if (e.key in inFolder) listOf("take out of its folder" to { RailFolders.out(e.key) }) else emptyList()),
                    )
                }, content)
                folders.forEach { (f, keys) ->
                    val here1 = entries.filter { it.key in keys }
                    if (here1.isEmpty()) return@forEach
                    val on = f in opened
                    WithMenu({ listOf(listOf("take them out, remove the folder" to { RailFolders.remove(f) })) }) {
                        Row1(f + "  ·  " + here1.size, false, thumb = { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Chevron(if (on) 'd' else 'r', Ink.mid, size = 18.dp) } }) { RailFolders.toggle(f) }
                    }
                    if (on) here1.forEach { e -> Menu(e) { Row1(e.name, e.lit, thumb = e.thumb, indent = 14.dp, onClick = e.open) } }
                }
                naming?.let { k ->
                    var name by remember(k) { mutableStateOf("") }
                    Box(Modifier.padding(start = 12.dp, top = 6.dp)) { Field("new folder", name, { name = it }, "a name", onEnter = { RailFolders.put(k, name.trim()); RailFolders.naming.value = null }) }
                }
                entries.filter { it.key !in inFolder }.forEach { e -> Menu(e) { Row1(e.name, e.lit, thumb = e.thumb, onClick = e.open) } }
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

val RAIL = 256.dp

/**
 * The menu as it was before the sidebar (2026-12-15, Bronson: for the people who liked the old one): the places as big
 * words down the side, find's lens, your year and settings under them, nothing else. A choice in the look's MENU.
 */
object RailStyle {
    private val file = java.io.File(Home.dir, "rail-words")
    val words = kotlinx.coroutines.flow.MutableStateFlow(file.exists())
    fun set(on: Boolean) { words.value = on; runCatching { if (on) file.writeText("") else file.delete() } }
}

/** The places as words (the rail till 2026-12-07): the one you're on in ink, the rest dim, each rising in as it opens. */
@Composable
private fun WordsRail(place: String, onPlace: (String) -> Unit, onFind: () -> Unit, onSettings: () -> Unit) {
    val shown = Places.shown()
    Column(Modifier.fillMaxHeight().width(RAIL - 20.dp).padding(start = 20.dp, end = 6.dp, top = 22.dp + 40.dp, bottom = 16.dp)) {
        shown.forEachIndexed { i, p ->
            Row(Modifier.rising(i), verticalAlignment = Alignment.CenterVertically) {
                Word(p.place().uppercase(), headline(22.sp, if (p == place) Ink.ink else Ink.dim), Modifier.padding(vertical = 2.dp), touch = 6.dp) { onPlace(p) }
                Spacer(Modifier.weight(1f))
                // fold it in (⌘⇧\), where the window has no top strip to hold the button
                if (i == 0 && TOP == 0.dp) Glyph("sidebar", "hide the places", Ink.dim, size = 18.dp) { RailFold.set(true) }
            }
        }
        Spacer(Modifier.height(28.dp))
        Pixel(SEARCH, "find", Ink.mid, Modifier.rising(shown.size).offset(x = (-8).dp), cell = 3.dp, onClick = onFind)
        Word("your year", pixel(13.sp, Ink.mid), Modifier.rising(shown.size + 1), touch = 6.dp) { Nav.open(Page.Year) }
        Word("settings", pixel(13.sp, Ink.mid), Modifier.rising(shown.size + 2), touch = 6.dp, onClick = onSettings)
        Spacer(Modifier.weight(1f))
        RailPairing()
        val offer by Updates.offer.collectAsState()
        offer?.let { u ->
            Column(Modifier.padding(bottom = 18.dp, end = 18.dp)) {
                BasicText("new ink music", style = pixel(12.sp, Ink.mid))
                Word(u.version, headline(22.sp), touch = 6.dp) { Nav.go("listen") }
            }
        }
        Row(Modifier.rising(shown.size + 3), verticalAlignment = Alignment.CenterVertically) {
            BasicText("made by ", style = pixel(12.sp, Ink.dim))
            Word("ink", pixel(12.sp, Ink.mid)) { browse("https://play.google.com/store/apps/details?id=app.ink.launcher") }
            Spacer(Modifier.width(6.dp))
            InkHeart(Ink.dim)
        }
    }
}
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
            LetIn()
            Word("hide", pixel(12.sp, Ink.mid), Modifier.padding(top = 6.dp), touch = 6.dp) { TubeAccount.stop() }
        }
    }
}

/** The rail folded in: INK (a click, the INK place) and the arrow by it that brings the rail back out. */
@Composable
fun FoldedRail(onInk: () -> Unit) {
    // just a round button to bring the rail back out
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Glyph("sidebar", "show the sidebar", Ink.mid, size = 20.dp) { RailFold.set(false) } }
}

/** With a top strip the button is up there and folded takes no room; without, a column for the button. */
val FOLDED get() = if (TOP == 0.dp) 72.dp else 0.dp
val FOLD_LEFT = listOf("..#", ".#.", "#..", ".#.", "..#")
val FOLD_RIGHT = listOf("#..", ".#.", "..#", ".#.", "#..")

/** The rail folded in (2026-11-10, kept): the page takes its room, the INK wordmark left with an arrow by it to bring it out. */
object RailFold {
    /** Whether the window is wide enough for a sidebar at all. */
    var room by mutableStateOf(false)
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

/** The sidebar's playlists narrowed to a source: all, here, youtube or server. */
object RailSource { val now = kotlinx.coroutines.flow.MutableStateFlow("all") }

/**
 * Playlists nested in the sidebar (2026-12-07, Bronson: "a way to nest the playlists"): folders of your own, made by a right
 * click on a playlist ("put in a new folder…"), kept in rail-folders.json by each list's key (here:, yt:, srv:). One level.
 */
object RailFolders {
    private val file get() = java.io.File(Home.dir, "rail-folders.json")
    val of = kotlinx.coroutines.flow.MutableStateFlow<Map<String, List<String>>>(
        runCatching { org.json.JSONObject(file.readText()).let { o -> o.keys().asSequence().associateWith { k -> o.getJSONArray(k).let { a -> (0 until a.length()).map { a.getString(it) } } } } }.getOrDefault(emptyMap()))
    val open = kotlinx.coroutines.flow.MutableStateFlow<Set<String>>(emptySet())
    /** The list whose new folder is being named. */
    val naming = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)
    private fun save() { runCatching { file.writeText(org.json.JSONObject(of.value.mapValues { org.json.JSONArray(it.value) }).toString()) } }
    fun put(key: String, folder: String) {
        if (folder.isBlank()) return
        of.value = of.value.mapValues { it.value - key }.filterValues { it.isNotEmpty() } + (folder to ((of.value[folder] ?: emptyList()).filter { it != key } + key))
        open.value = open.value + folder; save()
    }
    fun out(key: String) { of.value = of.value.mapValues { it.value - key }.filterValues { it.isNotEmpty() }; save() }
    fun remove(folder: String) { of.value = of.value - folder; save() }
    fun toggle(folder: String) { open.value = if (folder in open.value) open.value - folder else open.value + folder }
}
