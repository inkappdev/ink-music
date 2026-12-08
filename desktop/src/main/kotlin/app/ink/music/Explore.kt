package app.ink.music

import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.clickable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.lazy.items
import kotlinx.coroutines.launch
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import kotlinx.coroutines.async
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.runtime.key
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.withPermit

/**
 * INK (explore and ink's own place, one since 2026-10-29), what isn't yours yet, picked by people: ink weekly
 * on top, ink radio after what's on the air; (2026-10-28): the record of the day; what DJs are playing this minute;
 * right now's moods and every mood and genre;
 * new records the critics picked; an artist of the week from the indie chart; the songs the critics picked beside the
 * chart, each song's move over the week; YouTube Music's own new records and shelves only as you, signed in (signed
 * out they're mostly made by AI).
 */
/** INK's sections as last read this run, so the page comes back as it was ([ExplorePage]). */
internal object ExploreKept {
    @Volatile var chart: List<IndieChart.Entry>? = null
    @Volatile var fresh: List<TubeAlbum>? = null
    @Volatile var shelves: List<Pair<String, List<TubeAlbum>>>? = null
}

@Composable
fun ExplorePage(open: (Page) -> Unit) {
    // the picks' artists tagged ahead, so a genre's page has its picks when it opens (GenrePicks)
    val picked = Picks.records.shown { it.pick.title to it.pick.artist }
    LaunchedEffect(picked.size) { if (picked.isNotEmpty()) GenrePicks.tag() }
    // YouTube's cool lists read as INK opens, once the critics' picks are in to score them by
    LaunchedEffect(picked.isNotEmpty()) { if (picked.isNotEmpty()) CoolLists.read() }
    // each section as it was last read, at once, then read again: back from a page opened from here (a festival's), the
    // page is as it was and stays where it was left; it had read them all again from nothing, the page short and its
    // place kept pointing at another section, so it began at the top (2026-11-10, Bronson)
    val chartAll by produceState(ExploreKept.chart) { value = IndieChart.week().also { if (it.isNotEmpty()) ExploreKept.chart = it } }
    // what INK suggests, the blocked left out (Blocked; the phone's), at once as it changes
    val chart = chartAll.orEmpty().unblocked { it.title to it.artist }
    val before = remember(chart) { IndieChart.before() }
    val who by TubeAccount.who.collectAsState()
    val fresh by produceState(ExploreKept.fresh, who) {
        val t = TubeAccount.tube() ?: run { value = emptyList(); return@produceState }
        value = withContext(Dispatchers.IO) { runCatching { t.items("FEmusic_new_releases_albums", 24).mapNotNull(::tubeAlbum) }.getOrDefault(emptyList()) }
            .also { if (it.isNotEmpty()) ExploreKept.fresh = it }
    }
    val shelves by produceState(ExploreKept.shelves, who) {
        val t = TubeAccount.tube() ?: run { value = emptyList(); return@produceState }
        value = withContext(Dispatchers.IO) {
            runCatching { t.home(12).map { it.title to it.items.mapNotNull(::tubeAlbum) }.filter { it.first.isNotEmpty() && it.second.size >= 3 } }
                .getOrDefault(emptyList())
        }.also { if (it.isNotEmpty()) ExploreKept.shelves = it }
    }
    val moods by produceState<List<InnerTube.Mood>?>(Moods.kept()) { value = Moods.read() ?: value }
    LaunchedEffect(Unit) { Picks.start(); Picks.startFriday(); Picks.startElectronic() }
    val electronic = Picks.electronic.shown { it.title to it.artist }
    val fridayAll by Picks.friday.collectAsState()
    val fridayReleases = fridayAll?.releases.orEmpty().unblocked { it.title to it.artist }
    val friday = remember(fridayAll, fridayReleases) { fridayAll?.copy(releases = fridayReleases) }
    // what's on the air, asked again each minute while explore is up
    LaunchedEffect(Unit) { while (true) { Picks.air(); kotlinx.coroutines.delay(60_000) } }
    val records = Picks.records.shown { it.pick.title to it.pick.artist }
    val songs = Picks.songs.shown { it.pick.title to it.pick.artist }
    val blockedNow by Blocked.kept.collectAsState()
    val todayAll by Picks.today.collectAsState()
    val today = remember(todayAll, blockedNow) { todayAll?.takeUnless { Blocked.hides(it.pick.title, it.pick.artist) } }
    val air = Picks.onAir.shown { it.title to it.artist }
    val list = pageList()
    // the record of the day arriving above: the page stays at its top (it had opened partway down)
    LaunchedEffect(today != null) { if (list.firstVisibleItemIndex <= 2) list.scrollToItem(0) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val across = ((maxWidth - SIDE * 2) / 170.dp).toInt().coerceAtLeast(2)
        val wide = maxWidth >= 860.dp
        val cool by CoolLists.lists.collectAsState()
        // one rhythm down the page: the same room between every section (2026-10-29)
        LazyColumn(Modifier.fillMaxSize().feather(list), list, contentPadding = PaddingValues(start = SIDE, end = SIDE, top = 6.dp, bottom = PLAYER_ROOM),
            verticalArrangement = Arrangement.spacedBy(GAP)) { cascading {
            // the issue: its number, the day, and the day's line, yours then the world's (DayNote; the phone's)
            item(key = "issue") { Issue(records, chart, friday, air) }
            // ink weekly, the cover: ours, new each Friday
            item(key = "weekly") { InkWeekly() }
            today?.let { d -> item(key = "today") { RecordOfTheDay(d, open) } }
            // the rest of the day's, under it (the phone's since 2026-11-07; here since 2026-11-18, Bronson asked)
            // record club: one record a week, start to finish (the phone's since 2026-11-18); on a wide window the two
            // short ones share a row rather than leave the far half of it black (2026-12-08, Bronson)
            if (maxWidth >= 1500.dp) item(key = "of-the-day") {
                Row(horizontalArrangement = Arrangement.spacedBy(GAP)) {
                    Box(Modifier.weight(1f)) { OfTheDay(songs) }
                    Box(Modifier.weight(1f)) { RecordClubCard(today, open) }
                }
            } else {
                item(key = "of-the-day") { OfTheDay(songs) }
                item(key = "club") { RecordClubCard(today, open) }
            }
            if (air.isNotEmpty()) item(key = "air") { OnTheAir(air) }
            // live DJ sets beside what's on the air: the live things together (from listen, 2026-11-12)
            // live sessions (KEXP, Tiny Desk, COLORS...), beside the DJ sets: the live things together (the phone's)
            item(key = "live-sessions") { LiveSessionsShelf(open) }
            item(key = "live-sets") { LiveSetsShelf(open) }
            item(key = "radio") { InkRadio(air) }
            item(key = "festivals") { FestivalsShelf(open) }
            // your artists playing near the city you chose (OnTour)
            item(key = "tours") { OnTourShelf() }
            item(key = "moods") { InkMoodsShelf() }
            if (!moods.isNullOrEmpty()) item(key = "genres") { Genres(moods.orEmpty(), open) }
            // YouTube Music's own lists, the cool ones only (CoolLists): the ones with your artists, or the critics', in them
            if (cool.isNotEmpty()) item(key = "coollists") {
                Column {
                    Section("PLAYLISTS", "youtube music's own, the ones with your artists in them")
                    cool.take(across * 2).chunked(across).forEach { row -> TileRow(row, across) { c -> TubeTile(c.list, Modifier.fillMaxWidth()) { open(Page.Tube(c.list)) } } }
                }
            }
            if (records.isNotEmpty()) item(key = "picked") {
                // in your order (Fresh): seven near you and three a stretch of every ten, each saying why
                val taste by Fresh.taste.collectAsState()
                val ranked = remember(records, taste) { Fresh.rank(records, taste) }
                Column {
                    Section("NEW RECORDS, PICKED BY CRITICS", if (taste.empty) "the critics' favorites lately" else "the critics' favorites lately, in your order")
                    ranked.take(across * 2).chunked(across).forEach { row -> TileRow(row, across) { p -> PickTile(p.item, open, why = Fresh.reason(p.item, p.stretch, taste)) } }
                }
            }
            friday?.let { w -> item(key = "friday") { OutThisFriday(w, open) } }
            if (electronic.isNotEmpty()) item(key = "electronic") { Electronic(electronic, open, wide) }
            chart.orEmpty().takeIf { it.isNotEmpty() }?.let { c -> item(key = "artist") { ArtistOfTheWeek(c, open) } }
            item(key = "songs") {
                // the songs the critics picked, beside the stations' chart: side by side wide, one above the other narrow
                val picked = @Composable { m: Modifier -> PickedSongs(songs, m) }
                val charted = @Composable { m: Modifier -> Chart(chart, before, open, m) }
                if (wide) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(56.dp)) {
                    charted(Modifier.weight(1f)); picked(Modifier.weight(1f))
                } else Column(verticalArrangement = Arrangement.spacedBy(GAP)) { charted(Modifier.fillMaxWidth()); picked(Modifier.fillMaxWidth()) }
            }
            // yours from YouTube Music, signed in
            if (!fresh.isNullOrEmpty()) item(key = "fresh") {
                Column {
                    Section("NEW RECORDS ON YOUTUBE MUSIC", "this week, for you")
                    fresh.orEmpty().take(across * 2).chunked(across).forEach { row ->
                        TileRow(row, across) { a -> TubeTile(a, Modifier.fillMaxWidth()) { open(Page.Tube(a)) } }
                    }
                }
            }
            shelves.orEmpty().forEach { (title, items) ->
                item(key = "s$title") {
                    Column {
                        Section(title.uppercase(), "on youtube music, for you")
                        Shelf {
                            items(items.take(16), key = { it.url }) { a -> TubeTile(a, Modifier.width(170.dp)) { open(Page.Tube(a)) } }
                        }
                    }
                }
            }
        }}
    }
}

/** The room between a page's sections, the same everywhere. */
val GAP = 52.dp

/** A section's head: its name big, a short line under it, a word at its right (play all). */
@Composable
fun Section(title: String, line: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(bottom = 16.dp), verticalAlignment = Alignment.Bottom) {
        Column(Modifier.weight(1f)) {
            BasicText(title, style = headline(30.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(2.dp))
            BasicText(line, style = pixel(12.sp, Ink.mid), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        action?.let { Box(Modifier.padding(start = 20.dp)) { it() } }
    }
}

/** A row of tiles, `across` to it, the last row's room kept so tiles are one width. */
@Composable
private fun <T> TileRow(row: List<T>, across: Int, tile: @Composable (T) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(bottom = 22.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
        row.forEach { Box(Modifier.weight(1f)) { tile(it) } }
        repeat(across - row.size) { Spacer(Modifier.weight(1f)) }
    }
}

/**
 * A feature's cover (the record of the day, the artist of the week), `across` the room for cover and words together:
 * whatever the words don't need ([READ] and the gap), from 380 dp up to 640 dp and never taller than 60% of the window, so
 * a wide window's room goes to the art and the words keep their width (2026-11-10); a narrow one's as before, 42% across.
 */
@Composable
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
private fun featureSide(across: androidx.compose.ui.unit.Dp): androidx.compose.ui.unit.Dp {
    val tall = with(androidx.compose.ui.platform.LocalDensity.current) {
        androidx.compose.ui.platform.LocalWindowInfo.current.containerSize.height.toDp()
    }
    val least = minOf(across * .42f, 380.dp)
    return (across - READ - 32.dp).coerceIn(least, maxOf(least, minOf(640.dp, tall * .6f)))
}

/** The record of the day: its cover big, its name, what was said of it and by whom; play, or its page. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun RecordOfTheDay(d: Picks.Shown, open: (Page) -> Unit) {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var said by remember { mutableStateOf<String?>(null) }
    fun go(play: Boolean) = scope.launch {
        said = "finding it on youtube music"
        val a = Picks.record(d.pick)
        if (a == null) { said = "not on youtube music"; return@launch }
        said = null
        if (play) Player.play(YouTube.album(a)) else open(Page.Tube(a))
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val side = featureSide(maxWidth)
        Row(verticalAlignment = Alignment.Bottom) {
            Box(Modifier.size(side).clickable(remember { MutableInteractionSource() }, indication = null) { go(false) }) {
                CoverOf(d.face, d.pick.title, Modifier.fillMaxSize(), px = 800)
            }
            Spacer(Modifier.width(32.dp))
            Column(Modifier.weight(1f)) {
                BasicText("RECORD OF THE DAY", style = headline(18.sp, Ink.mid))
                BasicText("picked by ${d.by.joinToString(", ")}", style = pixel(12.sp, Ink.mid))
                Spacer(Modifier.height(14.dp))
                BasicText(d.pick.title.uppercase(), style = headline(48.sp), maxLines = 3, overflow = TextOverflow.Ellipsis)
                BasicText(d.pick.artist.lowercase(), style = pixel(16.sp))
                if (d.pick.said.isNotBlank()) {
                    Spacer(Modifier.height(16.dp))
                    BasicText("“${d.pick.said}”".uppercase(), style = headline(20.sp).copy(lineHeight = 26.sp), maxLines = 5, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = READ))
                    BasicText("— ${d.pick.from}", style = pixel(12.sp, Ink.mid), modifier = Modifier.padding(top = 6.dp))
                }
                Spacer(Modifier.height(18.dp))
                // wrapping where the room runs out (a half-width window: 2026-11-23)
                androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(26.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Pill("Play", filled = true, small = true) { go(true) }
                    Word("its page", pixel(14.sp, Ink.mid), touch = 8.dp) { go(false) }
                    if (d.pick.link.isNotBlank()) Word("read it", pixel(14.sp, Ink.mid), touch = 8.dp) { browse(d.pick.link) }
                    // its page on inkhome.app, copied to send (the phone's send, 2026-11-23)
                    Word("copy link", pixel(14.sp, Ink.mid), touch = 8.dp) { scope.launch { said = if (SongLink.copyPick(d.pick.title, d.pick.artist, d.pick.record)) "link copied" else "no link found" } }
                }
                said?.let { BasicText(it, style = pixel(12.sp, Ink.mid), modifier = Modifier.padding(top = 8.dp)) }
            }
        }
    }
}

/**
 * The rest of the day's, under the record of the day, as the phone's: a song the critics picked (the nearest to you
 * not shown in the last month, by no one shown in the last fortnight), a station of ink radio (in turn, not one of the
 * last week's), and one of your own you've never played, by an artist near you. Each chosen once an issue and kept all
 * day; a click plays.
 */
@Composable
private fun OfTheDay(songs: List<Picks.Shown>) {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val taste by Fresh.taste.collectAsState()
    val library by Library.songs.collectAsState()
    val song = remember(songs, taste) {
        if (songs.isEmpty()) return@remember null
        val key = Fresh.ofTheDay("song") { past ->
            val near = Fresh.rank(songs, taste).filter { !it.stretch }.map { Curation.key(it.item.pick) }
            val lately = past.take(14).map { it.substringBefore('/') }.toSet()
            near.firstOrNull { it !in past && it.substringBefore('/') !in lately }
                ?: near.firstOrNull { it !in past } ?: near.firstOrNull { it != past.firstOrNull() } ?: near.firstOrNull()
        }
        songs.firstOrNull { Curation.key(it.pick) == key }
    }
    val station = remember {
        val all = Stations.curated()
        val id = Fresh.ofTheDay("station") { past ->
            val from = Moment.issue() % all.size.coerceAtLeast(1)
            val turned = all.drop(from) + all.take(from)
            (turned.firstOrNull { it.song.id !in past.take(7) } ?: turned.firstOrNull())?.song?.id
        }
        all.firstOrNull { it.song.id == id }
    }
    val deep by produceState<Song?>(null, library, taste) {
        if (library.isEmpty() || taste.empty) return@produceState
        value = withContext(Dispatchers.IO) {
            val id = Fresh.ofTheDay("deep") { _ ->
                val heard = History.read().map { it.id }.toHashSet()
                library.filter { !it.tube && !it.station && it.id !in heard && !Blocked.hides(it) && taste.of(it.albumArtist.ifBlank { it.artist }) >= .3 }
                    .shuffled(java.util.Random(Moment.issue().toLong())).firstOrNull()?.id
            }
            id?.let { Library.song(it) }
        }
    }
    // the song's cover: the feed's, else looked for as a pick's is
    val songArt by produceState(song?.art, song) { val s = song; if (value == null && s != null) value = Picks.art(s.pick.title, s.pick.artist, s.pick.link, false) }
    if (song == null && station == null && deep == null) return
    Column {
        Section("TODAY", "a song the critics picked, a station, one of yours never played")
        Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            @Composable
            fun Block(kind: String, title: String, said: String, art: @Composable (Modifier) -> Unit, go: () -> Unit) {
                Column(Modifier.width(220.dp).clickable(remember { MutableInteractionSource() }, indication = null, onClick = felt(then = go))) {
                    art(Modifier.fillMaxWidth().aspectRatio(1f))
                    Spacer(Modifier.height(10.dp))
                    BasicText(kind, style = pixel(12.sp, Ink.mid), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    BasicText(title.uppercase(), style = headline(16.sp), maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
                    BasicText(said, style = pixel(12.sp, Ink.mid), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            song?.let { s ->
                val face = remember(s, songArt) { if (songArt == s.art) s.face else s.copy(art = songArt).face }
                Block("song", s.pick.title, s.pick.artist.lowercase(), { m -> CoverOf(face, s.pick.title, m) }) {
                    Fresh.tapped(Fresh.key(s.pick)); scope.launch { Picks.song(s.pick.title, s.pick.artist)?.let { Player.play(listOf(it)) } }
                }
            }
            station?.let { st -> Block("station", st.song.title, st.city.lowercase(), { m -> StationCover(st.song, m) }) { Player.play(listOf(st.song)) } }
            deep?.let { d -> Block("never played", d.title, d.artist.lowercase(), { m -> CoverOf(d, d.album.ifEmpty { d.title }, m) }) { Player.play(listOf(d)) } }
        }
    }
}

/** On the air now: what each station is playing this minute, its cover, where; the song, or the station itself. */
@Composable
private fun OnTheAir(air: List<Curation.Aired>) {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    Column {
        Section("ON THE AIR NOW", "what the djs are playing this minute: a click tunes in")
        Shelf(air.size, 170.dp) { each ->
            items(air, key = { it.station }) { a ->
                var said by remember(a) { mutableStateOf<String?>(null) }
                Column(Modifier.width(each)) {
                    // the station's cover, else iTunes' (asked aside, never while drawing)
                    val art by produceState(a.art, a) { if (value == null) value = withContext(Dispatchers.IO) { Curation.cover(a.title, a.artist, false) } }
                    val face = remember(a, art) { Song(id = "yair:" + a.station + a.title, path = "", title = a.title, artist = a.artist, album = a.title,
                        albumId = "air:" + a.station + a.title + (art ?: ""), albumArtist = a.artist, duration = 0, disc = 1, track = 0, year = 0, art = art) }
                    // a click tunes in to the station (its song, if the station's not one ink keeps)
                    val station = remember(a) { Stations.known(a.station) }
                    Box(Modifier.fillMaxWidth().aspectRatio(1f).clickable(remember { MutableInteractionSource() }, indication = null) {
                        if (station != null) Player.play(listOf(station))
                        else scope.launch { said = "finding it"; val s = Picks.song(a.title, a.artist); said = if (s == null) "not on youtube music" else null; s?.let { Player.play(listOf(it)) } }
                    }) { CoverOf(face, a.title, Modifier.fillMaxSize(), px = (each.value * 2).toInt()) }
                    Spacer(Modifier.height(8.dp))
                    UnderCover(a.title, a.artist)
                    BasicText("on ${a.name}", style = pixel(12.sp, Ink.mid))
                    said?.let { BasicText(it, style = pixel(12.sp, Ink.dim)) }
                }
            }
        }
    }
}

/**
 * Out this Friday: every record out this week (r/indieheads' New Music Friday thread, typed up by one of them each
 * Friday), filtered by kind, in two rows to slide through; each cover found as it comes into sight.
 */
@Composable
private fun OutThisFriday(w: Curation.Week, open: (Page) -> Unit) {
    val kinds = remember(w) { Curation.kinds(w.releases) }
    var kind by remember(w) { mutableStateOf<String?>(null) }
    val shown = kind?.let { k -> kinds.firstOrNull { it.first == k }?.second } ?: w.releases
    Column {
        Section("OUT THIS FRIDAY", "every record out ${w.day}, ${w.releases.size} of them, from r/indieheads") {
            Word("the thread", pixel(14.sp, Ink.mid), touch = 8.dp) { browse(w.thread) }
        }
        Shelf(Modifier.padding(bottom = 14.dp)) {
            item { Word("all", pixel(13.sp, if (kind == null) Ink.ink else Ink.dim), touch = 8.dp) { kind = null } }
            items(kinds, key = { it.first }) { (k, l) -> Word("$k ${l.size}", pixel(13.sp, if (kind == k) Ink.ink else Ink.dim), touch = 8.dp) { kind = k } }
        }
        key(kind) {
            val grid = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
            Turned(grid) {
                androidx.compose.foundation.lazy.grid.LazyHorizontalGrid(androidx.compose.foundation.lazy.grid.GridCells.Fixed(2), Modifier.height(492.dp),
                    state = grid, horizontalArrangement = Arrangement.spacedBy(20.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                    items(shown, key = { it.artist + "/" + it.title }) { r ->
                        val art by produceState<String?>(null, r) { value = Picks.art(r) }
                        Box(Modifier.width(160.dp)) { PickTile(remember(r, art) { Picks.shown(r, art) }, open) }
                    }
                }
            }
        }
    }
}

/**
 * Electronic, picked by its own writers: their records in turn (Bandcamp Daily's columns, A Closer Listen, Igloo,
 * Headphone Commute), and the tracks premiered for headphones (Inverted Audio's, Headphone Commute's) beside them.
 */
@Composable
private fun Electronic(all: List<Curation.Pick>, open: (Page) -> Unit, wide: Boolean) {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var said by remember { mutableStateOf<String?>(null) }
    val records = remember(all) { Curation.fair(all.filter { it.record }) { it.from }.take(24) }
    val tracks = remember(all) { all.filter { !it.record }.take(8) }
    Column {
        Section("ELECTRONIC", said ?: "picked by bandcamp daily, a closer listen, igloo and headphone commute")
        Shelf {
            items(records, key = { it.from + it.artist + it.title }) { p ->
                val art by produceState<String?>(null, p) { value = Picks.art(p.title, p.artist, p.link, true) }
                Box(Modifier.width(170.dp)) { PickTile(remember(p, art) { Picks.Shown(p.copy(art = art), art, listOf(p.from)) }, open) }
            }
        }
        if (tracks.isNotEmpty()) {
            Spacer(Modifier.height(26.dp))
            // named for how they sound, ambient and the edges of it, not for a club (2026-11-09: "not clubby at all")
            Section("FOR HEADPHONES", "ambient and the edges of it, premiered by inverted audio and headphone commute") {
                Word("play all", pixel(14.sp), touch = 8.dp) {
                    scope.launch { said = "finding them on youtube music"; Picks.playSongs(tracks.map { Picks.Shown(it, null, listOf(it.from)) }); said = null }
                }
            }
            val rows = @Composable { l: List<Curation.Pick>, m: Modifier ->
                Column(m) {
                    l.forEach { p ->
                        val art by produceState<String?>(null, p) { value = Picks.art(p.title, p.artist, p.link, false) }
                        PickedRow(null, "", Picks.Shown(p, art, emptyList()).face, p.title, p.artist, p.from) {
                            scope.launch { Picks.song(p.title, p.artist)?.let { Player.play(listOf(it)) } ?: run { said = "${p.title.lowercase()}: not on youtube music yet" } }
                        }
                    }
                }
            }
            if (wide) Row(horizontalArrangement = Arrangement.spacedBy(56.dp)) {
                rows(tracks.take((tracks.size + 1) / 2), Modifier.weight(1f)); rows(tracks.drop((tracks.size + 1) / 2), Modifier.weight(1f))
            } else rows(tracks, Modifier.fillMaxWidth())
        }
    }
}

/** A record or song someone picked: its cover, its name, who picked it; a click opens the record or plays the song. */
@Composable
internal fun PickTile(s: Picks.Shown, open: (Page) -> Unit, from: List<Picks.Shown>? = null, why: String? = null) {
    val menuScope = androidx.compose.runtime.rememberCoroutineScope()
    WithMenu({ listOf(listOf("artist" to { open(Page.Artist(s.pick.artist.substringBefore(", "))) }, "copy title" to { copyText("${s.pick.artist} - ${s.pick.title}") },
        "copy link" to { menuScope.launch { SongLink.copyPick(s.pick.title, s.pick.artist, s.pick.record) } }),
        // never suggested again (Blocked)
        listOf("block artist" to { Blocked.blockArtist(s.pick.artist) })) }) {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var said by remember(s) { mutableStateOf<String?>(null) }
    // shown, for Seen: one passed over a while steps back (Fresh)
    androidx.compose.runtime.LaunchedEffect(s) { Fresh.seen.shown(Fresh.key(s.pick)) }
    // never out to the review (2026-10-29: The War on Drugs' "Who's That", a song, sent you to Pitchfork
    // while YouTube Music had it): a song picked plays; a record opens, and one not there yet plays its song of the
    // same name (its single) where there is one
    Column(Modifier.clickable(remember { MutableInteractionSource() }, indication = null) {
        Fresh.tapped(Fresh.key(s.pick))
        scope.launch {
            said = "finding it"
            // a shelf to play from (a genre page's songs): this one and the ones after it
            if (from != null && !s.pick.record) { said = if (Picks.playFrom(from)) null else "not on youtube music yet"; return@launch }
            val a = if (s.pick.record) Picks.record(s.pick) else null
            val song = if (a == null) Picks.song(s.pick.title, s.pick.artist) else null
            said = if (a == null && song == null) "not on youtube music yet" else null
            a?.let { open(Page.Tube(it)) } ?: song?.let { Player.play(listOf(it)) }
        }
    }) {
        // a cover the read didn't find (it asks for forty), asked for as the tile comes into sight
        val art by androidx.compose.runtime.produceState(s.art, s) { value = Picks.artOf(s, s.pick.record) }
        CoverOf(remember(s, art) { if (art == s.art) s.face else s.copy(art = art).face }, s.pick.title, Modifier.fillMaxWidth().aspectRatio(1f), px = 400)
        Spacer(Modifier.height(8.dp))
        UnderCover(s.pick.title, s.pick.artist)
        BasicText(said ?: s.by.joinToString(" · "), style = pixel(12.sp, if (s.by.size > 1) Ink.ink else Ink.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
        // why it's here, for you (a stretch, you love them, if you like ..., from your last.fm)
        why?.let { BasicText(it, style = pixel(12.sp, Ink.mid), maxLines = 1, overflow = TextOverflow.Ellipsis) }
    }
    }
}

/**
 * A song's name without what crowds a row ("[From GTAVI]", "(feat. ...)", "(with ...)"): the featured are on its
 * page, and a chart reads best as names.
 */
fun plain(title: String) = title.replace(Regex("""\s*[\[(](feat\.?|ft\.?|with|from|prod\.?)\b[^\])]*[\])]""", RegexOption.IGNORE_CASE), "")
    .replace(Regex("""\s*\[[^\]]*\]"""), "").trim().ifEmpty { title }

/**
 * A row of a list of songs picked by others (the chart, the critics'): a place or nothing, its cover, its name big,
 * who under it, and dim at its right who chose it; room above and below so a column of them reads
 * (2026-10-29).
 */
@Composable
private fun PickedRow(place: Int?, move: String, face: Song?, title: String, artist: String, by: String, onClick: () -> Unit) {
    WithMenu({ listOf(listOf("open" to onClick, "copy title" to { copyText("$artist - $title") })) }) {
    val src = remember { MutableInteractionSource() }
    val over by src.collectIsHoveredAsState()
    Row(Modifier.fillMaxWidth().hoverable(src).clickable(src, indication = null, onClick = felt(then = onClick)).padding(vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically) {
        if (place != null) Column(Modifier.width(52.dp)) {
            BasicText("$place", style = headline(24.sp, if (over) Ink.ink else Ink.mid))
            if (move.isNotEmpty()) BasicText(move, style = pixel(12.sp, if (move == "new" || move.startsWith("↑")) Ink.ink else Ink.dim))
        }
        CoverOf(face, title, Modifier.size(56.dp), px = 140)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            BasicText(plain(title).uppercase(), style = headline(17.sp, if (over) brighter(Ink.ink) else Ink.ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(3.dp))
            BasicText(artist.lowercase(), style = pixel(13.sp, Ink.mid), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (by.isNotEmpty()) BasicText(by, style = pixel(12.sp, Ink.dim), maxLines = 1, modifier = Modifier.padding(start = 16.dp))
    }
    }
}

/** The songs the critics picked: ten, who picked each, play all. */
@Composable
private fun PickedSongs(all: List<Picks.Shown>, modifier: Modifier) {
    if (all.isEmpty()) return
    // in your order (Fresh)
    val taste by Fresh.taste.collectAsState()
    val songs = remember(all, taste) { Fresh.rank(all, taste).map { it.item } }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var said by remember { mutableStateOf<String?>(null) }
    Column(modifier) {
        Section("PICKED BY CRITICS", said ?: "the newest from pitchfork, the fader, stereofox and gorilla vs. bear") {
            Word("play all", pixel(14.sp), touch = 8.dp) { scope.launch { said = "finding them on youtube music"; Picks.playSongs(songs); said = null } }
        }
        songs.take(10).forEach { s ->
            val art by androidx.compose.runtime.produceState(s.art, s) { value = Picks.artOf(s, false) }
            PickedRow(null, "", remember(s, art) { if (art == s.art) s.face else s.copy(art = art).face }, s.pick.title, s.pick.artist, s.by.joinToString(" · ").lowercase()) {
                scope.launch { Picks.song(s.pick.title, s.pick.artist)?.let { Player.play(listOf(it)) } ?: run { said = "${s.pick.title.lowercase()}: not on youtube music" } }
            }
        }
    }
}

/** The indie chart's ten: the place, how it moved this week (new, up, down), the song; the stations in the line above. */
@Composable
private fun Chart(chart: List<IndieChart.Entry>?, before: Map<String, Int?>?, open: (Page) -> Unit, modifier: Modifier) {
    val songs = chart.orEmpty().mapNotNull { it.song }
    Column(modifier) {
        Section("THE INDIE CHART", if (chart == null) "counting this week's plays" else "what kexp, kcrw and wxpn played most this week")
        chart.orEmpty().take(10).forEachIndexed { i, e ->
            val s = e.song ?: return@forEachIndexed
            // how it moved: new this week, up or down so many, or where it was
            val was = before?.let { b -> if (IndieChart.key(e) in b) b[IndieChart.key(e)] else null }
            val move = when {
                before == null -> ""
                was == null -> "new"
                was > i + 1 -> "↑${was - i - 1}"
                was < i + 1 -> "↓${i + 1 - was}"
                else -> ""
            }
            PickedRow(i + 1, move, s, s.title, s.artist, "") { Player.play(songs, songs.indexOf(s).coerceAtLeast(0)) }
        }
    }
}

/**
 * The artist of the week: one from the indie chart's top, the same all week, their photo big as artist pages draw it, their
 * name, what's said of them; their best known songs, a station from them, their page.
 */
@Composable
private fun ArtistOfTheWeek(chart: List<IndieChart.Entry>, open: (Page) -> Unit) {
    // the week's turn through the chart's top fifteen, passing over the very famous (a discovery, not the Rolling Stones)
    // the chart's artists and the critics' picks', the week's turn through them; someone with under a million and a half
    // listeners a month (2026-10-28), with a photo to show
    val picked = Picks.records.shown { it.pick.title to it.pick.artist }
    val names = remember(chart, picked) {
        (chart.map { it.artist } + picked.map { it.pick.artist }).map { it.substringBefore(",").substringBefore(" & ").trim() }
            .filter { it.isNotBlank() && !it.equals("various artists", true) && !Blocked.artist(it) }.distinctBy { it.lowercase() }
    }
    val week = java.time.LocalDate.now().with(java.time.temporal.TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY)).toEpochDay() / 7
    val info by produceState<ArtistInfo?>(null, names) {
        if (names.isEmpty()) return@produceState
        val from = (week % names.size).toInt()
        for (k in 0 until minOf(names.size, 20)) {
            val name = names[(from + k) % names.size]
            val a = withContext(Dispatchers.IO) { kotlinx.coroutines.withTimeoutOrNull(8_000) { Artists.of(name, "").firstOrNull { it != null } } } ?: continue
            val n = audience(a.audience)
            // and new-ish: a bio whose story starts before 2005 ("born 1948", "formed in 1968") is a legend's, small page or not
            val veteran = Regex("\\b(19\\d\\d|200[0-4])\\b").containsMatchIn(a.about.take(400))
            if (n in 1..1_500_000 && a.photo != null && !veteran) { value = a; return@produceState }
        }
    }
    val i = info ?: return
    val past by produceState(emptyList<ArtistWeeks.Past>(), i) { value = ArtistWeeks.before(week, i, names) }
    Column {
        Section("ARTIST OF THE WEEK", "someone the djs and critics are into, a new one each monday")
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val side = featureSide(maxWidth)
            val room = maxWidth
            Row(verticalAlignment = Alignment.Bottom) {
                Box(Modifier.size(side).dotShadow().soft(), contentAlignment = Alignment.BottomStart) {
                    i.photo?.let { ArtistPhoto(remember(it) { faceSong(i.name, it, photo = true) }, Modifier.fillMaxSize()) }
                }
                Spacer(Modifier.width(32.dp))
                Column(Modifier.weight(1f)) {
                    BasicText(i.name.uppercase(), style = headline(56.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (i.audience.isNotEmpty()) BasicText(i.audience.lowercase().replace("monthly audience", "a month"), style = pixel(12.sp, Ink.mid))
                    val (said, _) = remember(i.about) { Artists.pullQuote(i.about) }
                    said?.let {
                        Spacer(Modifier.height(14.dp))
                        BasicText(it.uppercase(), style = headline(20.sp).copy(lineHeight = 26.sp), maxLines = 5, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = READ))
                    }
                    Spacer(Modifier.height(18.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(26.dp)) {
                        if (i.top.isNotEmpty()) Pill("Play", filled = true, small = true) { Player.play(i.top) }
                        if (i.top.isNotEmpty()) Word("station", pixel(14.sp, Ink.mid), touch = 8.dp) { Player.radioFrom(i.top.first()) }
                        Word("their page", pixel(14.sp, Ink.mid), touch = 8.dp) { open(Page.Artist(i.name, i.id)) }
                    }
                }
                // their top songs, each one a click, and the weeks before, in the room beside (a wide window only)
                if (room >= 1100.dp && (i.top.isNotEmpty() || past.isNotEmpty())) {
                    Spacer(Modifier.width(40.dp))
                    Column(Modifier.weight(1f).padding(bottom = 6.dp), verticalArrangement = Arrangement.spacedBy(28.dp)) {
                        if (i.top.isNotEmpty()) TopOfArtist(i.top.take(5))
                        if (past.isNotEmpty()) PastArtists(past, Modifier, open)
                    }
                }
            }
        }
    }
}

/** A record or playlist YouTube Music shows, as one to open: its page, its name, who (from what's said under it). */
internal fun tubeAlbum(it: InnerTube.Item): TubeAlbum? = when (it.kind) {
    InnerTube.Kind.RECORD -> TubeAlbum("${InnerTube.BASE}/browse/${it.id}", it.title, who(it.subtitle), it.art)
    InnerTube.Kind.PLAYLIST -> TubeAlbum("${InnerTube.BASE}/playlist?list=${it.id.removePrefix("VL")}", it.title, who(it.subtitle), it.art)
    else -> null
}

/** "Album • Fcukers • 2026" as who: the part that isn't the kind or the year. */
private fun who(subtitle: String) = subtitle.split(" • ").map { it.trim() }
    .firstOrNull { it.isNotEmpty() && it !in setOf("Album", "Single", "EP", "Playlist") && !it.matches(Regex("\\d{4}")) }.orEmpty()

/**
 * Moods and genres, YouTube Music's own (chill, focus, sleep...; african to soundtracks), each a page of "flavors": its
 * playlists in shelves. Right now picks three for the hour, the day and the season; the genres you open most come first.
 * A station from a mood: a playlist from each of its first flavors, mixed, radio after.
 */
object Moods {
    /** ink's own order for the genres (2026-10-28: alphabetical put the odd ones first): the ones you open most still lead. */
    val GENRES = listOf("Indie & alternative", "Dance & electronic", "Hip-hop", "R&B & soul", "Jazz", "Rock", "Folk & acoustic", "Pop",
        "Soundtracks & musicals", "Reggae & caribbean", "Blues", "Latin", "Brazilian", "African", "Classical", "Metal", "Country & Americana",
        "K-Pop", "J-Pop", "Decades", "Songwriters & producers")
    fun rank(title: String) = GENRES.indexOfFirst { it.equals(title, true) }.let { if (it < 0) GENRES.size else it }
    /** Flavors for one region or language: after the rest on a mood's page, unless you open that genre. */
    val REGIONAL = listOf("latin", "bollywood", "indian", "k-pop", "kpop", "j-pop", "arab", "turk", "african", "brazil", "mandopop", "cantopop", "opm",
        "punjabi", "tamil", "telugu", "desi", "afro", "reggaeton", "mexican", "french", "german", "italian", "spanish", "korean", "japanese", "chinese")

    private val file = java.io.File(Home.cache, "moods.json")
    private val opened = java.io.File(Home.dir, "moods-opened.json")
    val counts = kotlinx.coroutines.flow.MutableStateFlow(runCatching {
        org.json.JSONObject(opened.readText()).let { o -> o.keys().asSequence().associateWith { o.getInt(it) } }
    }.getOrDefault(emptyMap()))

    fun kept(): List<InnerTube.Mood>? = runCatching {
        val a = org.json.JSONArray(file.readText())
        (0 until a.length()).map { a.getJSONObject(it) }.map { InnerTube.Mood(it.getString("title"), it.getString("params"), it.getBoolean("genre")) }
    }.getOrNull()

    suspend fun read(): List<InnerTube.Mood>? = withContext(Dispatchers.IO) {
        InnerTube().moods().takeIf { it.isNotEmpty() }?.also { list ->
            runCatching { Home.write(file, org.json.JSONArray(list.map { org.json.JSONObject().put("title", it.title).put("params", it.params).put("genre", it.genre) }).toString()) }
        }
    }

    /** A genre picked as liked (the welcome): counted as opened a few times, so it leads among the genres. */
    fun lean(title: String) {
        counts.value = counts.value + (title to (counts.value[title] ?: 0) + 3)
        runCatching { Home.write(opened, org.json.JSONObject(counts.value).toString()) }
    }

    fun open(m: InnerTube.Mood) {
        counts.value = counts.value + (m.title to (counts.value[m.title] ?: 0) + 1)
        runCatching { Home.write(opened, org.json.JSONObject(counts.value).toString()) }
    }

    /** Three moods for now: the hour, weekday or weekend, and the season's own (halloween, late october). */
    fun now(all: List<InnerTube.Mood>): List<InnerTube.Mood> {
        val t = java.time.LocalDateTime.now()
        val weekend = t.dayOfWeek == java.time.DayOfWeek.SATURDAY || t.dayOfWeek == java.time.DayOfWeek.SUNDAY
        val going = t.dayOfWeek == java.time.DayOfWeek.FRIDAY || t.dayOfWeek == java.time.DayOfWeek.SATURDAY
        val picks = when (t.hour) {
            in 5..8 -> if (weekend) listOf("Feel good", "Chill", "Romance") else listOf("Commute", "Energize", "Feel good")
            in 9..16 -> if (weekend) listOf("Feel good", "Chill", "Energize") else listOf("Focus", "Feel good", "Chill")
            in 17..20 -> if (going) listOf("Party", "Feel good", "Chill") else listOf("Chill", "Feel good", "Romance")
            in 21..23 -> if (going) listOf("Party", "Romance", "Chill") else listOf("Chill", "Romance", "Sleep")
            else -> listOf("Sleep", "Chill", "Sad")
        }.toMutableList()
        all.firstOrNull { !it.genre && it.title !in setOf("Chill", "Commute", "Energize", "Feel good", "Focus", "Gaming", "Party", "Romance", "Sad", "Sleep", "Workout") }
            ?.let { seasonal -> picks.add(0, seasonal.title) }
        return picks.mapNotNull { p -> all.firstOrNull { it.title.equals(p, true) } }.take(3)
    }

    /** "a wednesday evening in autumn". */
    fun said(): String {
        val t = java.time.LocalDateTime.now()
        val part = when (t.hour) { in 5..11 -> "morning"; in 12..16 -> "afternoon"; in 17..20 -> "evening"; else -> "night" }
        val season = when (t.monthValue) { 12, 1, 2 -> "winter"; 3, 4, 5 -> "spring"; 6, 7, 8 -> "summer"; else -> "autumn" }
        return "a ${t.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.ENGLISH).lowercase()} $part in $season"
    }

    /**
     * A station from a mood or a genre: its page's picks found on YouTube Music leading, your songs that fit the genre,
     * YouTube Music's own playlists a quarter of it (the first playlist of each of its first four flavors, in turn:
     * [GenreStation]); radio after.
     */
    suspend fun station(m: InnerTube.Mood, picked: List<Picks.Shown> = emptyList()) = kotlinx.coroutines.coroutineScope {
        val theirs = async(Dispatchers.IO) {
            runCatching {
                val lists = InnerTube().mood(m.params).take(4).mapNotNull { it.items.firstOrNull { i -> i.kind == InnerTube.Kind.PLAYLIST } }
                val each = lists.map { runCatching { InnerTube().tracks(it.id, 30).map(YouTube::song).shuffled() }.getOrDefault(emptyList()) }
                (0 until (each.maxOfOrNull { it.size } ?: 0)).flatMap { i -> each.mapNotNull { it.getOrNull(i) } }
            }.getOrDefault(emptyList())
        }
        val finds = picked.shuffled().take(30).map { s -> async(Dispatchers.IO) { YouTube.find(s.pick.title, s.pick.artist) } }
        val yours = if (m.genre) Library.songs.value.filter { Genres.fits(it.artist, m.title) }.shuffled().take(24) else emptyList()
        val songs = GenreStation.blend(finds.map { it.await() }.filterNotNull(), yours, theirs.await(), { "${it.title}|${it.artist}".lowercase() })
        if (songs.isEmpty()) return@coroutineScope
        if (!Player.radio.value) Player.radio(true)
        Player.play(songs)
    }
}

/**
 * The genres (YouTube Music's own, its editors' playlists), the ones you open most first: a heading of their own
 * and two rows of tiles to slide through (2026-10-29: as a wall of words under the moods they had none).
 */
@Composable
private fun Genres(all: List<InnerTube.Mood>, open: (Page) -> Unit) {
    val counts by Moods.counts.collectAsState()
    val genres = remember(all, counts) {
        all.filter { it.genre }.sortedWith(compareByDescending<InnerTube.Mood> { counts[it.title] ?: 0 }.thenBy { Moods.rank(it.title) })
    }
    Column {
        Section("GENRES", "youtube music's editors' playlists, the ones you open most first")
        val grid = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
        Turned(grid) {
            androidx.compose.foundation.lazy.grid.LazyHorizontalGrid(androidx.compose.foundation.lazy.grid.GridCells.Fixed(2), Modifier.height(GENRE * 2 + 14.dp),
                state = grid, horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                items(genres, key = { it.params }) { m -> GenreTile(m.title, (counts[m.title] ?: 0) > 0, m.params) { Moods.open(m); open(Page.Mood(m)) } }
            }
        }
    }
}

private val GENRE = 84.dp

/** A genre as a tile: its name in a hairline frame (as the phone's), lit if it's yours, brighter under the mouse. */
@Composable
internal fun GenreTile(name: String, yours: Boolean, params: String? = null, onClick: () -> Unit) {
    WithMenu({ listOf(listOf("open" to onClick)) }) {
    val src = remember { MutableInteractionSource() }
    val over by src.collectIsHoveredAsState()
    // its picture: the cover of its first YouTube Music playlist in the dither (GenreArt; the phone's since 2026-11-23, a
    // Reddit ask: "a pixelated or dithered version of moods"), its name on a black tab over it; a hairline till it comes
    val art by produceState(GenreArt.kept(name), name, params) { if (value == null && params != null) value = GenreArt.of(name, params) }
    Box(Modifier.width(186.dp).height(GENRE).clip(androidx.compose.foundation.shape.RoundedCornerShape(18.dp)).then(if (art == null) Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(18.dp)).background(Ink.raised).border(1.dp, if (yours || over) Ink.mid else Ink.line, androidx.compose.foundation.shape.RoundedCornerShape(18.dp)) else Modifier)
        .hoverable(src).clickable(src, indication = null, onClick = felt(then = onClick)), contentAlignment = Alignment.BottomStart) {
        art?.let { a -> Covered(remember(a) { faceSong("genre " + name, a) }, Modifier.matchParentSize(), px = 400) }
        BasicText(name.uppercase(), style = headline(15.sp, if (yours || over || art != null) Ink.ink else Ink.mid).copy(lineHeight = 17.sp), maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(if (art == null) 14.dp else 8.dp).then(if (art != null) Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(50)).background(Ink.black).padding(horizontal = 12.dp, vertical = 6.dp) else Modifier))
    }
    }
}

/**
 * Each mood's and genre's picture: the cover of the first playlist on its YouTube Music page, read once a tile's in sight
 * (two at a time) and kept by name in the cache; none found (offline), asked again next time.
 */
object GenreArt {
    private val known = java.util.concurrent.ConcurrentHashMap<String, String>()
    private val asking = kotlinx.coroutines.sync.Semaphore(2)
    private val file = java.io.File(Home.cache, "genre-art.json")
    init { runCatching { org.json.JSONObject(file.readText()).let { o -> o.keys().forEach { k -> known[k] = o.getString(k) } } } }

    fun kept(name: String): String? = known[name]

    suspend fun of(name: String, params: String): String? = withContext(Dispatchers.IO) {
        known[name]?.let { return@withContext it }
        asking.withPermit {
            known[name]?.let { return@withPermit it }
            val art = runCatching { InnerTube().mood(params) }.getOrDefault(emptyList())
                .firstNotNullOfOrNull { s -> s.items.firstNotNullOfOrNull { it.art } } ?: return@withPermit null
            known[name] = art
            runCatching { file.parentFile?.mkdirs(); file.writeText(org.json.JSONObject(known as Map<*, *>).toString()) }
            art
        }
    }
}

/** A mood's page: its flavors, each a row of YouTube Music's playlists for it; a station from all of it. */
/**
 * A genre's page (made over 2026-11-07, as the phone's: "a little bare", only YouTube Music's playlists): INK's picks
 * in it first (the critics' and curators' songs and records whose artists Last.fm's listeners tag so: [GenrePicks]),
 * the artists on those lists as words, then YouTube Music's own flavors; a station from all of it. A mood, or a genre
 * ink has no tags for, keeps YouTube's alone.
 */
@Composable
fun MoodPage(m: InnerTube.Mood, open: (Page) -> Unit, onClose: () -> Unit) {
    val counts by Moods.counts.collectAsState()
    // a region's or a language's flavors after the rest, unless it's a genre you open (2026-10-28: all of it picked-feeling)
    val shelves by produceState<List<InnerTube.Shelf>?>(null, m.params, counts) {
        val all = withContext(Dispatchers.IO) { InnerTube().mood(m.params) }
        val opened = counts.filterValues { it > 0 }.keys.joinToString(" ").lowercase()
        value = all.sortedBy { s -> Moods.REGIONAL.any { w -> w in s.title.lowercase() && w !in opened } }
    }
    // the genre's editors' lists (GenreLists: Spotify's and Apple Music's public ones, the phone's, 2026-11-08, in place
    // of Last.fm's tags); the critics' records by the lists' artists. A genre with no lists: INK's picks by tag, as before
    val listed = m.genre && GenreLists.known(m.title)
    // what's kept shows in the first frame (no block arriving after the page); asked for, or freshened, behind it
    val listSongsAll by produceState(if (listed) Picks.genreNow(m.title) else emptyList(), m.title) { if (listed) value = Picks.genre(m.title) }
    val listSongs = listSongsAll.unblocked { it.pick.title to it.pick.artist }
    val ours = !listed && m.genre && Genres.known(m.title)
    val tagged by GenrePicks.tagged.collectAsState()
    val records = Picks.records.shown { it.pick.title to it.pick.artist }
    val songs = Picks.songs.shown { it.pick.title to it.pick.artist }
    LaunchedEffect(ours, records.size + songs.size) { if (ours) GenrePicks.tag() }
    val picks = remember(ours, tagged, records, songs) { if (!ours) emptyList() else GenrePicks.all().filter { Genres.fits(it.pick.artist, m.title) && !Blocked.hides(it.pick.title, it.pick.artist) } }
    val listArtists = remember(listSongs) { listSongs.flatMap { it.pick.artist.split(", ") }.map { Curation.folded(it.trim()) }.filter { it.length >= 2 }.toSet() }
    val pickedSongs = remember(picks, listSongs) { if (listed) listSongs.take(40) else Curation.fair(picks.filter { !it.pick.record }) { it.pick.from }.take(30) }
    val pickedRecords = remember(picks, listArtists, records) {
        if (listed) records.filter { r -> r.pick.artist.split(", ").any { Curation.folded(it.trim()) in listArtists } }.take(20)
        else Curation.fair(picks.filter { it.pick.record }) { it.pick.from }.take(20)
    }
    val artists = remember(picks, listSongs) { (if (listed) listSongs else picks).map { it.pick.artist.substringBefore(", ").trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }.take(40) }
    val from = remember(picks, listSongs) { (if (listed) listSongs else picks).flatMap { it.by }.distinct() }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val list = pageList()
    Column(Modifier.fillMaxSize()) {
        Close(onClose)
        LazyColumn(Modifier.fillMaxSize().feather(list), list, contentPadding = PaddingValues(start = SIDE, end = SIDE, top = 10.dp, bottom = PLAYER_ROOM)) { cascading {
            item {
                BasicText(m.title.uppercase(), style = headline(80.sp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BasicText(
                        listOfNotNull(
                            if (listed) listSongs.size.takeIf { it > 0 }?.let { "$it from ${from.size} editors' ${if (from.size == 1) "list" else "lists"}" }
                            else picks.size.takeIf { it > 0 }?.let { "$it picked by ${from.size} ${if (from.size == 1) "critic or curator" else "critics and curators"}" },
                        ).joinToString("   ").ifEmpty { if (shelves == null) "reading youtube music" else "" },
                        style = pixel(12.sp, Ink.mid), modifier = Modifier.weight(1f),
                    )
                    // finding the page's picks takes a moment: said meanwhile
                    var finding by remember(m.params) { mutableStateOf(false) }
                    Word(if (finding) "finding songs" else "start station", pixel(14.sp, if (finding) Ink.mid else Ink.ink), touch = 8.dp) {
                        if (!finding) scope.launch { finding = true; try { Moods.station(m, pickedSongs) } finally { finding = false } }
                    }
                }
                Spacer(Modifier.height(GAP / 2))
            }
            // a genre at a tempo, mixed (TempoMixes.genre)
            if (listed) item(key = "mix") {
                MixAt(m.title, "MIX IT", "a tempo, and its songs at it, each into the next on the beat") { TempoMixes.genre(m.title, it) }
                Spacer(Modifier.height(GAP / 2))
            }
            if (pickedSongs.isNotEmpty()) item(key = "songs") {
                Section("PICKED FOR ${m.title.uppercase()}", if (listed) from.take(4).joinToString(", ") + if (from.size > 4) " and more" else "" else "the critics' and curators' songs, the newest first")
                Shelf {
                    // a song clicked plays the shelf from there, so what follows is the genre's too
                    itemsIndexed(pickedSongs, key = { _, it -> Curation.key(it.pick) }) { i, s -> Box(Modifier.width(170.dp)) { PickTile(s, open, from = if (listed) pickedSongs.drop(i) else null) } }
                }
                Spacer(Modifier.height(GAP / 2))
            }
            if (pickedRecords.isNotEmpty()) item(key = "records") {
                Section("NEW RECORDS", "the ones the critics wrote about")
                Shelf {
                    items(pickedRecords, key = { Curation.key(it.pick) }) { s -> Box(Modifier.width(200.dp)) { PickTile(s, open) } }
                }
                Spacer(Modifier.height(GAP / 2))
            }
            if (artists.isNotEmpty()) item(key = "artists") {
                Section("ON THEIR LISTS", if (listed) "the artists on them" else "the artists they picked")
                // the artists as words, big: each opens their page
                androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    artists.forEachIndexed { i, a ->
                        Word(a.uppercase(), headline(if (i < 8) 34.sp else 22.sp, if (i < 8) Ink.ink else Ink.mid), touch = 4.dp) { open(Page.Artist(a)) }
                    }
                }
                Spacer(Modifier.height(GAP / 2))
            }
            shelves.orEmpty().forEach { shelf ->
                item(key = shelf.title) {
                    Label(shelf.title.lowercase())
                    Shelf {
                        items(shelf.items.mapNotNull(::tubeAlbum), key = { it.url }) { a -> TubeTile(a, Modifier.width(160.dp)) { open(Page.Tube(a)) } }
                    }
                    Spacer(Modifier.height(14.dp))
                }
            }
        }}
    }
}

/** "50.5M monthly audience" as a number (0: not said). */
private fun audience(said: String): Long {
    val m = Regex("([\\d.]+)\\s*([KMB]?)").find(said.uppercase()) ?: return 0
    val n = m.groupValues[1].toDoubleOrNull() ?: return 0
    return (n * when (m.groupValues[2]) { "K" -> 1e3; "M" -> 1e6; "B" -> 1e9; else -> 1.0 }).toLong()
}

/** INK's issue up top (the phone's): its number and the day, the day's line under them, kept all day once the picks are in. */
@Composable
private fun Issue(records: List<Picks.Shown>, chart: List<IndieChart.Entry>, friday: Curation.Week?, air: List<Curation.Aired>) {
    val taste by Fresh.taste.collectAsState()
    val since by Fresh.since.collectAsState()
    val note by produceState<String?>(null, records, chart, friday, taste, air.isNotEmpty()) {
        value = withContext(Dispatchers.IO) { runCatching { DayNote.of(records, chart, friday, air, Fests.all, since, taste) }.getOrNull() }
    }
    val day = remember { java.time.format.DateTimeFormatter.ofPattern("EEEE d MMMM", java.util.Locale.ENGLISH).format(Moment.issueDay().let { java.time.LocalDate.of(it.year, it.monthNumber, it.dayOfMonth) }).lowercase() }
    Column(Modifier.widthIn(max = 640.dp)) {
        BasicText("no. ${Moment.issue()}   $day", style = pixel(12.sp, Ink.mid))
        note?.let { BasicText(it, style = pixel(13.sp, Ink.ink).copy(lineHeight = 21.sp), modifier = Modifier.padding(top = 6.dp)) }
    }
}
