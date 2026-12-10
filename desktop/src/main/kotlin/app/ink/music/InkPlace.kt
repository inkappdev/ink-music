package app.ink.music

import kotlinx.coroutines.launch
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * ink weekly as INK's front cover (2026-10-29): its four covers
 * in the dither, big; the week's name huge beside them, its note, play the week; the week's artists running across the
 * page in the giant marquee, as the player's do; its songs as a chart in columns; the volumes before, small, a click
 * putting one on the cover.
 */
@Composable
fun InkWeekly() {
    val weeks by Weekly.weeks.collectAsState()
    LaunchedEffect(Unit) { Weekly.load() }
    var chosen by remember { mutableStateOf<Int?>(null) }
    val issue = weeks.firstOrNull { it.week == chosen } ?: weeks.firstOrNull() ?: return Section("INK WEEKLY", "reading this week's")
    // the issue as it's played and shown here, the blocked left out
    val shownSongs = issue.songs.unblocked { it.title to it.artist }
    val w = remember(issue, shownSongs) { issue.copy(songs = shownSongs) }
    val latest = w.week == weeks.firstOrNull()?.week
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val room = maxWidth
        // a cover still, a notch down: at full screen the mosaic was ~540 dp and the block the whole first screen ("the top
        // ink block is too big", 2026-11-08)
        val side = minOf(room * .36f, 360.dp)
        val wide = room >= 820.dp
        Column {
            Row(verticalAlignment = Alignment.Bottom) {
                Column(Modifier.width(if (wide) side else room)) {
                    Box(Modifier.size(if (wide) side else room)) { WeekCover(w, Modifier.fillMaxSize()) }
                    // its name under its covers (2026-12-09, Bronson: nothing over them); the tape has its own band
                    if (!w.tape) BasicText(w.title.head(), style = headline(30.sp), maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 14.dp))
                }
                if (wide) {
                    Spacer(Modifier.width(40.dp))
                    Column(Modifier.weight(1f)) { WeekWords(w, latest, big = true) { chosen = null } }
                }
            }
            if (!wide) { Spacer(Modifier.height(18.dp)); WeekWords(w, latest, big = false) { chosen = null } }
            Spacer(Modifier.height(26.dp))
            // who's on it, running off both edges (still under less motion)
            val names = remember(w) { w.songs.map { it.artist.substringBefore(",").trim() }.distinct().joinToString("  ·  ") }
            Marquee(names, Marquees.on.collectAsState().value, Modifier.fillMaxWidth(), size = 60.sp)
            Spacer(Modifier.height(22.dp))
            // the songs as a chart: three columns wide, the place big beside each
            val across = if (room >= 1100.dp) 3 else if (wide) 2 else 1
            val per = (w.songs.size + across - 1) / across
            Row(Modifier.widthIn(max = 1500.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(36.dp)) {
                w.songs.chunked(per.coerceAtLeast(1)).forEachIndexed { c, col ->
                    Column(Modifier.weight(1f)) {
                        col.forEachIndexed { r, s ->
                            val n = c * per + r
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                BasicText("${n + 1}".padStart(2, '0'), style = headline(20.sp, Ink.mid), modifier = Modifier.width(40.dp))
                                CoverOf(s, s.album.ifEmpty { s.title }, Modifier.size(44.dp), px = 120)
                                Spacer(Modifier.width(12.dp))
                                Box(Modifier.weight(1f)) { SongRow(s, said = s.artist.lowercase()) { Player.play(w.songs, n) } }
                            }
                        }
                    }
                }
                repeat(across - w.songs.chunked(per.coerceAtLeast(1)).size) { Spacer(Modifier.weight(1f)) }
            }
            // the volumes before, small
            val before = weeks.filter { it.week != w.week }
            if (before.isNotEmpty()) {
                Spacer(Modifier.height(26.dp))
                Label(if (latest) "the volumes before" else "every volume")
                Shelf(gap = 16.dp) {
                    items(before, key = { it.week }) { b ->
                        Column(Modifier.width(120.dp).clickable(remember { MutableInteractionSource() }, indication = null, onClick = felt { chosen = b.week })) {
                            WeekCover(b, Modifier.fillMaxWidth().aspectRatio(1f))
                            Spacer(Modifier.height(6.dp))
                            UnderCover(b.title, "vol ${b.week}")
                        }
                    }
                }
            }
        }
    }
}

/** A week's words: ink weekly, its volume and day; its name huge; its note; play the week, shuffle, how long. */
@Composable
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
private fun WeekWords(w: Weekly.Week, latest: Boolean, big: Boolean, onLatest: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        BasicText(w.heading.uppercase(), style = headline(18.sp))
        Spacer(Modifier.width(14.dp))
        BasicText(listOf("vol ${w.week}", Weekly.day(w.date), if (latest) "this week" else "").filter { it.isNotEmpty() }.joinToString("  ·  "),
            style = pixel(12.sp, Ink.mid))
        if (!latest) { Spacer(Modifier.width(18.dp)); Word("this week's", pixel(12.sp), touch = 6.dp, onClick = onLatest) }
    }
    if (w.note.isNotEmpty()) {
        Spacer(Modifier.height(14.dp))
        BasicText(w.note.lowercase(), style = pixel(14.sp, Ink.ink.copy(alpha = .75f)).copy(lineHeight = 23.sp), maxLines = 5, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = READ))
    }
    Spacer(Modifier.height(20.dp))
    // the words wrap where the room runs out, and how long it is goes under them (2026-11-23: at half width "copy link"
    // was cut and the count squeezed to a letter a line)
    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(28.dp), verticalArrangement = Arrangement.spacedBy(6.dp),
        itemVerticalAlignment = Alignment.CenterVertically) {
        Pill("PLAY THE WEEK", filled = true) { Player.play(w.songs) }
        Pill("Shuffle", small = true) { Player.play(w.songs.shuffled()) }
        MixWord("ink weekly", w.songs)
        // the issue's page on inkhome.app, copied to send (the phone's send, 2026-11-23)
        val scope = androidx.compose.runtime.rememberCoroutineScope()
        var copied by remember(w.week) { mutableStateOf(false) }
        Word(if (copied) "link copied" else "copy link", pixel(14.sp, Ink.mid), touch = 8.dp) { scope.launch { SongLink.clip("https://inkhome.app/weekly/${w.week}"); copied = true } }
    }
    BasicText("${w.songs.size} songs  ·  ${w.songs.sumOf { it.duration } / 60_000} min", style = pixel(12.sp, Ink.mid), modifier = Modifier.padding(top = 6.dp))
    MixProgress("ink weekly")
}

/** Ink radio on INK: the stations we keep, a kind chosen in a row of words (all, the stars first), each what it's playing now. */
@Composable
fun InkRadio(air: List<Curation.Aired>) {
    var kind by remember { mutableStateOf<String?>(null) }
    val stations = remember(kind) { Stations.curated().filter { kind == null || kindOf(it) == kind }.sortedByDescending { it.star } }
    Column {
        Section("INK RADIO", "the stations we keep: real djs, picked by people")
        Shelf(Modifier.padding(bottom = 14.dp)) {
            item { Word("all", pixel(13.sp, if (kind == null) Ink.ink else Ink.dim), touch = 8.dp) { kind = null } }
            items(RADIO_KINDS, key = { it.key }) { k -> Word(k.name.lowercase(), pixel(13.sp, if (kind == k.key) Ink.ink else Ink.dim), touch = 8.dp) { kind = k.key } }
        }
        androidx.compose.runtime.key(kind) {
            Shelf {
                items(stations, key = { it.song.id }) { c -> StationTile(c, air.firstOrNull { it.station == c.song.id }) { Player.play(stations.dropWhile { it != c }.map { it.song }) } }
            }
        }
    }
}

/** A kind of station ink radio keeps: its name, a line on it, and the genres (the first one a station's filed under) in it. */
private class RadioKind(val key: String, val name: String, val line: String, val genres: Set<String>)

private val RADIO_KINDS = listOf(
    RadioKind("djs", "REAL DJS", "public music stations: new indie, picked by people", setOf("indie", "americana", "rock", "college", "alternative", "local", "texas")),
    RadioKind("free", "FREEFORM", "community and underground stations, anything at all", setOf("eclectic", "freeform", "community", "underground")),
    RadioKind("club", "THE CLUB", "house, techno, italo, drum and bass, live from the booth", setOf("electronic", "club", "italo", "drum and bass")),
    RadioKind("world", "JAZZ, SOUL AND THE WORLD", "from paris, accra, bethlehem and london", setOf("jazz", "soul", "world")),
    RadioKind("out", "OUT THERE", "ambient, experimental, sound art", setOf("experimental", "ambient", "art")),
)

private fun kindOf(c: Stations.Curated): String {
    val first = c.genre.split(",").first().trim().lowercase()
    return RADIO_KINDS.firstOrNull { first in it.genres }?.key ?: "free"
}

/** A station: its sleeve (its name on it, so not again under it), its city, and what it's playing now, else its line. */
@Composable
private fun StationTile(c: Stations.Curated, aired: Curation.Aired?, onClick: () -> Unit) {
    WithMenu({ listOf(listOf("play" to onClick, "copy name" to { copyText(c.song.title) })) }) {
    val now by Player.now.collectAsState()
    val on = now?.song?.id == c.song.id
    Column(Modifier.width(200.dp).clickable(remember { MutableInteractionSource() }, indication = null, onClick = felt(then = onClick))) {
        StationCover(c.song, Modifier.fillMaxWidth().aspectRatio(1f), moving = on && now?.playing == true)
        Spacer(Modifier.height(8.dp))
        BasicText((if (on) "on now · " else "") + c.city.lowercase(), style = pixel(12.sp, if (on) Ink.ink else Ink.mid), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(2.dp))
        if (aired != null) BasicText("playing ${aired.title} by ${aired.artist}".lowercase(), style = pixel(12.sp, Ink.dim), maxLines = 2, overflow = TextOverflow.Ellipsis)
        else BasicText(c.line.lowercase(), style = pixel(12.sp, Ink.dim), maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
    }
}

/**
 * A week's cover: the tape where it asks for one ([Tape]), else its four covers ([Mosaic]).
 */
@Composable
fun WeekCover(w: Weekly.Week, modifier: Modifier) = modifier.dotShadow().soft().let { m -> if (w.tape) Tape(w, m) else Mosaic(w.songs, m) }

/**
 * The tape (2026-11-18, the GTA mix, Bronson's pick of three): every one of a week's covers in the dither, each in its
 * own record's colour, five across and five down (the first again where there are fewer, and under the band), and its name
 * on a black band across the middle like a cassette's label, its `sides` small under it.
 */
@Composable
fun Tape(w: Weekly.Week, modifier: Modifier) {
    BoxWithConstraints(modifier.background(androidx.compose.ui.graphics.Color.Black)) {
        val side = maxWidth
        val cell = side / 5
        val px = with(androidx.compose.ui.platform.LocalDensity.current) { cell.roundToPx() }
        val all = remember(w.songs) { w.songs.distinctBy { it.art ?: it.albumId } }
        if (all.isNotEmpty()) Column {
            // the middle row is under the band: there the first five again, so twenty all show above and below it
            for (r in 0 until 5) Row { for (c in 0 until 5) Dithered(all[(if (r == 2) c else (if (r < 2) r else r - 1) * 5 + c) % all.size], Modifier.size(cell), px = px, own = true) }
        }
        val k = with(androidx.compose.ui.platform.LocalDensity.current) { 1.dp.toSp().value }
        val big = (side.value * .15f * k).sp
        Column(Modifier.align(Alignment.Center).fillMaxWidth().background(Ink.black).padding(horizontal = side * .05f, vertical = side * .032f)) {
            BasicText(w.title.uppercase(), style = headline(big).copy(lineHeight = big * .86f), maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (w.sides.isNotEmpty()) Row(Modifier.fillMaxWidth().padding(top = side * .024f), horizontalArrangement = Arrangement.SpaceBetween) {
                w.sides.take(2).forEach { BasicText(it.lowercase(), style = pixel(12.sp, Ink.mid), maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
        }
    }
}

/** Four of a week's covers, as they are, two by two, each a rounded tile with a small gap: ink weekly's own cover (the phone's; no effects since 2026-12-09). */
@Composable
fun Mosaic(songs: List<Song>, modifier: Modifier) {
    BoxWithConstraints(modifier.soft().background(androidx.compose.ui.graphics.Color.Black)) {
        val cell = maxWidth / 2
        val px = with(androidx.compose.ui.platform.LocalDensity.current) { cell.roundToPx() }
        val four = songs.distinctBy { it.art ?: it.albumId }.take(4)
        Column {
            for (r in 0..1) Row {
                for (c in 0..1) four.getOrNull(r * 2 + c)?.let {
                    Box(Modifier.size(cell).padding(2.dp).soft()) { CoverOf(it, it.album.ifEmpty { it.title }, Modifier.fillMaxSize(), px = px) }
                } ?: Spacer(Modifier.size(cell))
            }
        }
    }
}
