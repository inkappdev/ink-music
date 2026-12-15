package app.ink.music

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.hoverable
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What's typed in find a show, kept while you look at one and come back. */
private var showQuery by mutableStateOf("")

/**
 * Podcasts, a place on the rail beside radio (the phone's, 2026-10-31): find a show (Apple's directory, or its feed's
 * link pasted), the newest episodes of the shows you follow, your shows, and what's listened to most now. What you
 * follow and where you stopped come over from the phone by sync, and go back to it.
 */
@Composable
fun PodcastsTab(open: (Page) -> Unit) {
    val following by Pods.following.collectAsState()
    val fresh by Pods.fresh.collectAsState()
    val places by Pods.places.collectAsState()
    val now by Player.now.collectAsState()
    LaunchedEffect(Unit) { Pods.refresh() }
    // what plays moved on: where you stopped, read again
    LaunchedEffect(now?.song?.id, now?.playing) { Pods.load() }
    val top by produceState<List<Podcasts.Show>?>(null) { value = withContext(Dispatchers.IO) { Podcasts.top() } }
    // typed: shows by that name, after a moment's pause; a feed's link pasted: that show
    val found by produceState<List<Podcasts.Show>?>(null, showQuery) {
        val q = showQuery.trim()
        if (q.length < 2) { value = null; return@produceState }
        delay(450)
        value = withContext(Dispatchers.IO) { if (q.startsWith("http")) listOfNotNull(Podcasts.fetch(q)?.first) else Podcasts.search(q) }
    }
    val grid = pageGrid()
    LazyVerticalGrid(
        GridCells.Adaptive(176.dp), Modifier.fillMaxSize().feather(grid), grid,
        contentPadding = PaddingValues(start = SIDE, end = SIDE, top = 6.dp, bottom = PLAYER_ROOM),
        horizontalArrangement = Arrangement.spacedBy(20.dp), verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }, key = "find") { FindShow() }
        if (showQuery.trim().length < 2) item(span = { GridItemSpan(maxLineSpan) }, key = "hero") { InkPicksHero(open) }
        if (showQuery.trim().length >= 2) {
            val f = found
            if (f == null) item(span = { GridItemSpan(maxLineSpan) }) { BasicText("finding shows", style = pixel(12.sp, Ink.mid)) }
            else if (f.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) { BasicText("no shows by that name", style = pixel(12.sp, Ink.mid)) }
            else items(f, key = { "f" + it.feed }) { s -> ShowTile(s) { open(Page.Show(s.feed, s)) } }
            return@LazyVerticalGrid
        }
        if (fresh.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "freshHead") {
                Section("NEW EPISODES", "from the shows you follow", Modifier.padding(top = 20.dp)) {
                    Pill("play them", filled = true, small = true) { Player.play(fresh.take(8)) }
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }, key = "fresh") {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    fresh.take(8).forEach { e -> EpisodeRow(e, places[e.id] ?: 0L, withShow = true, on = now?.song?.id == e.id, open = open) }
                }
            }
        }
        if (following.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "yoursHead") { Section("YOUR SHOWS", "${following.size} followed", Modifier.padding(top = 20.dp)) }
            items(following, key = { "y" + it.feed }) { s -> ShowTile(s) { open(Page.Show(s.feed, s)) } }
        }
        item(span = { GridItemSpan(maxLineSpan) }, key = "topHead") {
            Section("LISTENED TO MOST", if (following.isEmpty()) "follow a show and its new episodes are here first" else "right now, everywhere",
                Modifier.padding(top = 20.dp))
        }
        val t = top
        if (t == null) item(span = { GridItemSpan(maxLineSpan) }) { BasicText("finding shows", style = pixel(12.sp, Ink.mid)) }
        else items(t, key = { "t" + it.feed }) { s -> ShowTile(s) { open(Page.Show(s.feed, s)) } }
    }
}

/** "find a show", typed as typed (its case kept), or a feed's link pasted. */
@Composable
private fun FindShow() {
    // a grid item is handed its width whole: a box lets the row take less of it
    Box(Modifier.fillMaxWidth()) {
    Row(Modifier.widthIn(max = 1100.dp).fillMaxWidth().padding(top = 4.dp).clip(Ink.shape(50)).background(Ink.raised).padding(horizontal = 24.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) {
            if (showQuery.isEmpty()) BasicText("Find a show, or paste its feed", style = headline(24.sp, Ink.dim))
            BasicTextField(showQuery, { showQuery = it }, singleLine = true, textStyle = headline(24.sp), cursorBrush = SolidColor(Ink.ink),
                modifier = Modifier.fillMaxWidth().typing())
        }
        if (showQuery.isNotEmpty()) Word("clear", pixel(13.sp, Ink.mid), Modifier.padding(start = 16.dp), touch = 8.dp) { showQuery = "" }
    }
    }
}

/** A show as a tile: its cover, its name, who makes it. */
@Composable
private fun ShowTile(s: Podcasts.Show, onClick: () -> Unit) {
    WithMenu({ listOf(listOf("open" to onClick, "copy feed" to { copyText(s.feed) })) }) {
    Column(Modifier.clickable(remember { MutableInteractionSource() }, indication = null, onClick = felt(then = onClick))) {
        CoverOf(remember(s.feed, s.art) { Pods.face(s) }, s.title, Modifier.fillMaxWidth().aspectRatio(1f), px = 400)
        Spacer(Modifier.height(8.dp))
        UnderCover(s.title, s.author)
    }
    }
}

/**
 * An episode as words: its title (35% once heard through), its date and length or what's left, and its show (a click
 * opens it) where the list is many shows'. A click plays it from where you stopped; the one playing lit; play next and
 * add to queue beside it.
 */
@Composable
private fun EpisodeRow(e: Song, place: Long, withShow: Boolean, on: Boolean, open: (Page) -> Unit) {
    val heard = place < 0
    var menuAt by remember { mutableStateOf<androidx.compose.ui.geometry.Offset?>(null) }
    Row(
        Modifier.widthIn(max = 1100.dp).fillMaxWidth().clickable(remember { MutableInteractionSource() }, indication = null, onClick = felt { Player.play(listOf(e)) })
            .rightClick { menuAt = it },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        menuAt?.let { SongMenu(e, open, null, it, playing = on) { menuAt = null } }
        if (withShow) {
            CoverOf(e, e.album, Modifier.size(56.dp), px = 160)
            Spacer(Modifier.width(16.dp))
        }
        Column(Modifier.weight(1f)) {
            BasicText(e.title.uppercase(), style = headline(17.sp, if (heard && !on) Ink.dim else Ink.ink), maxLines = 2, overflow = TextOverflow.Ellipsis)
            Row(Modifier.padding(top = 4.dp)) {
                if (withShow) Word(e.album.lowercase() + " · ", pixel(12.sp, Ink.mid)) { Pods.page(e)?.let(open) }
                BasicText(if (on) "playing" else Pods.said(e, place), style = pixel(12.sp, if (on) Ink.ink else Ink.mid), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Word("play next", pixel(12.sp, Ink.dim), Modifier.padding(start = 16.dp), touch = 8.dp) { Player.playNext(e) }
        Word("add to queue", pixel(12.sp, Ink.dim), Modifier.padding(start = 16.dp), touch = 8.dp) { Player.add(e) }
        // kept on the computer for no signal (the phone's): "keep", then how far it's come, then "kept" (lit; a click lets it go)
        val kept by Offline.kept.collectAsState()
        val keeping by Offline.keeping.collectAsState()
        val coming = keeping[e.id]
        Word(when { e.id in kept -> "kept"; coming != null -> "${(coming * 100).toInt()}%"; else -> "keep" },
            pixel(12.sp, if (e.id in kept) Ink.ink else Ink.dim), Modifier.padding(start = 16.dp), touch = 8.dp) {
            if (e.id in kept || coming != null) Offline.remove(listOf(e.id)) else Offline.keep(listOf(e))
        }
    }
}

/** A show: its cover and name, follow, what it's about beside every episode newest first. */
@Composable
fun ShowPage(feed: String, first: Podcasts.Show?, open: (Page) -> Unit, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    // as kept at once, then read again from its feed
    var show by remember(feed) { mutableStateOf(first) }
    var episodes by remember(feed) { mutableStateOf<List<Song>?>(null) }
    var failed by remember(feed) { mutableStateOf(false) }
    LaunchedEffect(feed) {
        withContext(Dispatchers.IO) { Podcasts.kept(feed) }?.let { (s, list) -> show = s; episodes = list.map { Pods.song(s, it) } }
        val read = withContext(Dispatchers.IO) { Podcasts.fetch(feed) }
        if (read != null) { show = read.first; episodes = read.second.map { Pods.song(read.first, it) } } else if (episodes == null) failed = true
    }
    val following by Pods.following.collectAsState()
    val followed = following.any { it.feed == feed }
    val places by Pods.places.collectAsState()
    val now by Player.now.collectAsState()
    LaunchedEffect(now?.song?.id, now?.playing) { Pods.load() }
    var shown by remember(feed) { mutableStateOf(60) }
    Column(Modifier.fillMaxSize()) {
        Close(onClose)
        Row(Modifier.fillMaxSize().padding(start = SIDE, end = SIDE, top = 16.dp)) {
            val s = show
            Column(Modifier.width(320.dp).fillMaxHeight().scrollFaded()) {
                if (s != null) CoverOf(remember(s.feed, s.art) { Pods.face(s) }, s.title, Modifier.size(320.dp), px = 800)
                Spacer(Modifier.height(16.dp))
                BasicText((s?.title ?: "").uppercase(), style = headline(30.sp), maxLines = 4, overflow = TextOverflow.Ellipsis)
                if (!s?.author.isNullOrBlank()) BasicText(s!!.author.lowercase(), style = pixel(14.sp), modifier = Modifier.padding(top = 8.dp))
                episodes?.let { BasicText("${it.size} episodes", style = pixel(12.sp, Ink.mid), modifier = Modifier.padding(top = 4.dp)) }
                Spacer(Modifier.height(16.dp))
                // lit is followed
                if (s != null) Word(if (followed) "FOLLOWING" else "FOLLOW", headline(22.sp, if (followed) Ink.ink else Ink.mid), touch = 8.dp) {
                    scope.launch { Pods.follow(s, !followed) }
                }
                val newest = episodes?.firstOrNull { (places[it.id] ?: 0L) >= 0 }
                if (newest != null) Word("play the newest", pixel(14.sp), Modifier.padding(top = 8.dp), touch = 8.dp) { Player.play(listOf(newest)) }
                val about = s?.about.orEmpty()
                if (about.isNotBlank()) BasicText(about.lowercase(), style = pixel(12.sp, Ink.mid).copy(lineHeight = 19.sp),
                    modifier = Modifier.padding(top = 18.dp, bottom = 32.dp))
            }
            Spacer(Modifier.width(40.dp))
            val list = pageList()
            LazyColumn(Modifier.weight(1f).fillMaxHeight().feather(list), list, contentPadding = PaddingValues(bottom = PLAYER_ROOM),
                verticalArrangement = Arrangement.spacedBy(16.dp)) { cascading {
                if (failed) item { BasicText("couldn't read this show's feed", style = pixel(12.sp, Ink.mid)) }
                if (episodes == null && !failed) item { BasicText("reading its episodes", style = pixel(12.sp, Ink.mid)) }
                val all = episodes.orEmpty()
                items(all.take(shown), key = { it.id }) { e -> EpisodeRow(e, places[e.id] ?: 0L, withShow = false, on = now?.song?.id == e.id, open = open) }
                if (all.size > shown) item(key = "more") { Word("older episodes", pixel(14.sp, Ink.mid), touch = 8.dp) { shown += 60 } }
            }}
        }
    }
}

/**
 * An episode's controls in the player, where a song's are: its speed (a click steps it: 1, 1.2, 1.5, 1.8, 2, .8;
 * kept for every episode), back 15 s, play, on 30 s.
 */
@Composable
fun EpisodeControls(n: Player.Now, modifier: Modifier = Modifier) {
    var speed by remember { mutableStateOf(Podcasts.speed) }
    val speeds = listOf(1f, 1.2f, 1.5f, 1.8f, 2f, .8f)
    Row(modifier, horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Word(speedSaid(speed), headline(20.sp, if (speed != 1f) Ink.ink else Ink.dim), touch = 10.dp) {
            speed = speeds[(speeds.indexOfFirst { kotlin.math.abs(it - speed) < .01f } + 1) % speeds.size]
            Player.speed(speed)
        }
        Word("-15", headline(22.sp), touch = 10.dp) { Player.seek((Player.position.value - 15_000).coerceAtLeast(0)) }
        Pixel(if (n.playing) PAUSE else PLAY, if (n.playing) "pause" else "play", Ink.ink, cell = 3.dp) { Player.toggle() }
        Word("+30", headline(22.sp), touch = 10.dp) {
            Player.seek((Player.position.value + 30_000).let { if (n.duration > 0) it.coerceAtMost(n.duration - 1_000) else it })
        }
        Pixel(NEXT, "next", Ink.ink, cell = 3.dp) { Player.next() }
    }
}

private fun speedSaid(v: Float) = (if (v % 1f == 0f) v.toInt().toString() else "%.1f".format(java.util.Locale.US, v)) + "×"

/** An episode's notes, in the lyrics' place: plain text, scrolled, feathered at the foot. */
@Composable
fun EpisodeNotes(id: String, modifier: Modifier = Modifier) {
    val text = remember(id) { Pods.notes(id) }
    if (text.isBlank()) return BasicText("no notes with this episode", style = pixel(13.sp, Ink.mid), modifier = modifier)
    val scroll = rememberScrollState()
    Box(modifier.feather(scroll)) {
        BasicText(text.lowercase(), style = pixel(13.sp, Ink.ink).copy(lineHeight = 21.sp),
            modifier = Modifier.widthIn(max = READ).fillMaxWidth().feather(scroll as androidx.compose.foundation.gestures.ScrollableState, TOP_FADE).verticalScroll(scroll).padding(bottom = PLAYER_ROOM))
    }
}

/**
 * What ink recommends (2026-12-07, Bronson curates): a hero at the top, one show big with its note and the others as a
 * strip of covers to switch to. The list is inkhome.app/podcasts.json (edited and deployed with the site, no release
 * needed), the copy in the app's resources if it can't be reached; each pick is found by its name in Apple's directory.
 */
@Composable
private fun InkPicksHero(open: (Page) -> Unit) {
    val picks by produceState<List<Pair<Podcasts.Show, String>>?>(null) {
        value = withContext(Dispatchers.IO) {
            val raw = runCatching { java.net.URI("https://inkhome.app/podcasts.json").toURL().openConnection().apply { connectTimeout = 4000; readTimeout = 4000 }.getInputStream().readBytes().decodeToString() }.getOrNull()
                ?: object {}.javaClass.getResourceAsStream("/ink-podcasts.json")?.readBytes()?.decodeToString() ?: return@withContext emptyList()
            val a = org.json.JSONObject(raw).optJSONArray("picks") ?: return@withContext emptyList()
            (0 until a.length()).mapNotNull { a.optJSONObject(it) }.mapNotNull { o ->
                val name = o.optString("title")
                val shows = Podcasts.search(name)
                (shows.firstOrNull { it.title.equals(name, true) } ?: shows.firstOrNull())?.let { it to o.optString("note") }
            }
        }
    }
    val list = picks?.takeIf { it.isNotEmpty() } ?: return
    var at by remember { mutableStateOf(0) }
    val (show, note) = list[at.coerceIn(0, list.lastIndex)]
    // the card's words on the left, the picks as a grid on the right (over half): dim, each lighting under the mouse and
    // bringing its show up as the main one; they come in one after another and stay inside the card
    // the lit show's cover color, dimly, behind the whole card, easing from one to the next
    val tint by androidx.compose.animation.animateColorAsState(
        rememberCover(remember(show.feed, show.art) { Pods.face(show) }, 300)?.accent?.copy(alpha = .2f) ?: Color.Transparent,
        tween(Motion.ENTER * 2, easing = Motion.expo), label = "pick tint")
    androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth().padding(top = 24.dp).card(28.dp).clip(Ink.shape(28.dp)).background(tint).padding(24.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 28.dp)) {
            BasicText("ink recommends", style = pixel(12.sp, Ink.mid))
            Spacer(Modifier.height(8.dp))
            androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
                val size = (maxWidth.value / 6.5f).coerceIn(24f, 40f).sp
                BasicText(show.title, style = headline(size), maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
            if (show.author.isNotBlank()) BasicText(show.author.lowercase(), style = pixel(13.sp, Ink.mid), modifier = Modifier.padding(top = 6.dp))
            if (note.isNotBlank()) BasicText(note, style = pixel(15.sp), modifier = Modifier.padding(top = 14.dp))
            Spacer(Modifier.height(18.dp))
            Pill("Open", filled = true) { open(Page.Show(show.feed, show)) }
        }
        val cols = 6
        Column(Modifier.weight(1.4f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            list.chunked(cols).forEachIndexed { r, row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEachIndexed { c, (s, _) ->
                        val i = r * cols + c
                        val src = remember { MutableInteractionSource() }
                        val over by src.collectIsHoveredAsState()
                        LaunchedEffect(over) { if (over) at = i }
                        val shown = remember { androidx.compose.animation.core.Animatable(0f) }
                        LaunchedEffect(Unit) { kotlinx.coroutines.delay(60L * i); shown.animateTo(1f, tween(Motion.ENTER, easing = Motion.expo)) }
                        val lit by androidx.compose.animation.core.animateFloatAsState(if (i == at) 1f else .32f, tween(Motion.ENTER, easing = Motion.expo), label = "pick")
                        Box(Modifier.weight(1f).aspectRatio(1f).graphicsLayer { alpha = lit * shown.value; translationY = (1f - shown.value) * 12.dp.toPx() }
                            .hoverable(src).clickable(remember { MutableInteractionSource() }, indication = null, onClick = felt { open(Page.Show(s.feed, s)) })) {
                            CoverOf(remember(s.feed, s.art) { Pods.face(s) }, s.title, Modifier.fillMaxSize(), px = 300)
                        }
                    }
                    // a short last row keeps its tiles the grid's size
                    repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}
