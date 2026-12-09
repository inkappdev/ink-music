package app.ink.music

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.Calendar

/**
 * Your year, any day of it (the phone's Year): what this computer has heard since the year began (or since ink music
 * started keeping it), summed: the minutes, the songs, artists and records heard most, the hours you listen at; and
 * from your server, the records played most there, ever (every app's plays, so it's never empty).
 */
data class Year(
    val year: Int,
    val since: Long,                          // the first heard this year (wall clock ms), 0 if none
    val minutes: Long,
    val songs: List<Pair<History.Heard, Int>>, // the most heard, with how often
    val artists: List<Pair<String, Int>>,
    val records: List<Pair<History.Heard, Int>>, // a song off each record (for its cover), with the record's plays
    val heard: Int,                           // how many songs, how many artists
    val artistCount: Int,
    val hours: List<Long> = List(24) { 0L },  // minutes heard starting in each hour of the day
    val days: Int = 0,                        // the days anything was heard
    val listens: List<History.Heard> = emptyList(),
    val habits: Habits? = null,
) {
    companion object {
        fun of(all: List<History.Heard>, year: Int = Calendar.getInstance().get(Calendar.YEAR)): Year {
            val start = Calendar.getInstance().apply { clear(); set(year, Calendar.JANUARY, 1) }.timeInMillis
            val end = Calendar.getInstance().apply { clear(); set(year + 1, Calendar.JANUARY, 1) }.timeInMillis
            val these = all.filter { it.at in start until end }
            fun who(h: History.Heard) = h.artist.substringBefore(", ").ifEmpty { "unknown" }
            // the same song from two places (the computer, the server) is one song
            val bySong = these.groupBy { Radio.key(it.title, it.artist) }
            val byRecord = these.filter { it.album.isNotEmpty() }.groupBy { it.album.lowercase() + "/" + who(it).lowercase() }
            val byArtist = these.groupBy(::who)
            val cal = Calendar.getInstance()
            val hours = LongArray(24)
            val days = HashSet<Int>()
            these.forEach { h -> cal.timeInMillis = h.at; hours[cal.get(Calendar.HOUR_OF_DAY)] += h.ms / 60_000; days += cal.get(Calendar.DAY_OF_YEAR) }
            return Year(
                year = year,
                since = these.minOfOrNull { it.at } ?: 0L,
                minutes = these.sumOf { it.ms } / 60_000,
                songs = bySong.values.map { it.last() to it.size }.sortedByDescending { it.second }.take(5),
                artists = byArtist.map { (k, v) -> k to v.size }.filter { it.first != "unknown" }.sortedByDescending { it.second }.take(5),
                records = byRecord.values.map { it.last() to it.size }.sortedByDescending { it.second }.take(5),
                heard = bySong.size,
                artistCount = byArtist.size,
                hours = hours.toList(),
                days = days.size,
                listens = these,
                habits = habitsOf(these),
            )
        }
    }
}

/** The year's habits, read off its listens: which days, the longest runs, what was played over and over. */
class Habits(
    val dayMinutes: Map<Int, Long>,   // day of the year → minutes heard
    val dayAt: Map<Int, Long>,        // day of the year → a time in it
    val weekdays: List<Long>,         // minutes heard on Monday … Sunday
    val streak: Int, val streakEnd: Int,        // the most days in a row, and the day it ended
    val busyDay: Int, val busyMinutes: Long,
    val sittingMs: Long, val sittingAt: Long,   // the longest stretch with no gap over ten minutes
    val repeatTitle: String, val repeatTimes: Int, val repeatDay: Int,   // one song, most often in one day
    val nightMinutes: Long,                      // heard from midnight to 5 am
)

private fun yrDay(ms: Long): Int = Calendar.getInstance().apply { timeInMillis = ms }.get(Calendar.DAY_OF_YEAR)
internal fun yrDate(ms: Long): String = java.text.SimpleDateFormat("d MMM", java.util.Locale.getDefault()).format(java.util.Date(ms)).lowercase()
private fun yrDateLong(ms: Long): String = java.text.SimpleDateFormat("EEEE d MMM", java.util.Locale.getDefault()).format(java.util.Date(ms)).lowercase()
internal fun yrSpan(minutes: Long): String = if (minutes >= 60) "${minutes / 60}h ${minutes % 60}m" else "${minutes}m"

private fun habitsOf(these: List<History.Heard>): Habits? {
    if (these.isEmpty()) return null
    val cal = Calendar.getInstance()
    val day = HashMap<Int, Long>(); val dayAt = HashMap<Int, Long>()
    val week = LongArray(7); var night = 0L
    these.forEach { h ->
        cal.timeInMillis = h.at
        val d = cal.get(Calendar.DAY_OF_YEAR)
        day[d] = (day[d] ?: 0L) + h.ms / 60_000; dayAt.putIfAbsent(d, h.at)
        week[(cal.get(Calendar.DAY_OF_WEEK) + 5) % 7] += h.ms / 60_000   // Monday first
        if (cal.get(Calendar.HOUR_OF_DAY) < 5) night += h.ms / 60_000
    }
    var best = 0; var bestEnd = 0; var run = 0; var prev = -2
    for (d in day.keys.sorted()) { run = if (d == prev + 1) run + 1 else 1; if (run > best) { best = run; bestEnd = d }; prev = d }
    val busy = day.maxByOrNull { it.value }!!
    var start = 0L; var end = 0L; var sitting = 0L; var sittingAt = 0L
    for (h in these.sortedBy { it.at }) {
        if (end == 0L || h.at - end > 10 * 60_000L) start = h.at
        end = h.at + h.ms
        if (end - start > sitting) { sitting = end - start; sittingAt = start }
    }
    val again = these.groupBy { Radio.key(it.title, it.artist) to yrDay(it.at) }.maxByOrNull { it.value.size }!!
    return Habits(day, dayAt, week.toList(), best, bestEnd, busy.key, busy.value, sitting, sittingAt,
        again.value.first().title, again.value.size, again.key.second, night)
}

/** How old what you played is: the minutes in each decade the songs came out in, and the year they average to. */
private class Ages(val decades: List<Pair<Int, Long>>, val average: Int, val oldest: Pair<History.Heard, Int>, val newest: Pair<History.Heard, Int>)

private fun agesOf(listens: List<History.Heard>): Ages? {
    val dated = listens.mapNotNull { h -> Library.song(h.id)?.year?.takeIf { it in 1900..2100 }?.let { h to it } }
    if (dated.map { Radio.key(it.first.title, it.first.artist) }.distinct().size < 8) return null
    val total = dated.sumOf { it.first.ms }.coerceAtLeast(1)
    return Ages(
        decades = dated.groupBy { it.second / 10 * 10 }.map { (d, v) -> d to v.sumOf { it.first.ms } }.sortedByDescending { it.first },
        average = (dated.sumOf { it.second * it.first.ms.toDouble() } / total).toInt(),
        oldest = dated.minBy { it.second }, newest = dated.maxBy { it.second },
    )
}

/** What the minutes come to, in things people can feel. */
private fun inWords(minutes: Long): String = when {
    minutes >= 2_880 -> "that's %.1f days of music with no sleep, about %d albums front to back".format(minutes / 1440.0, minutes / 42)
    minutes >= 1_440 -> "that's a whole day of music, nonstop: about ${minutes / 42} albums front to back"
    minutes >= 120 -> "that's %.1f hours of music, about %d albums".format(minutes / 60.0, minutes / 42)
    else -> "a start: the year's still warming up"
}

/** A heard song as a song (for its cover): the library's, else enough of one to name it. */
private fun History.Heard.song(): Song = Library.song(id) ?: Song(
    id = id, path = "", title = title, artist = artist, album = album, albumId = record.ifEmpty { "h$id" },
    albumArtist = artist, duration = 0, disc = 1, track = 0, year = 0,
)

/** What a year's listening sounded like: shares of the minutes, and the format heard most. */
private class Sound(val hiRes: Float, val lossless: Float, val lossy: Float, val top: String)

private fun soundOf(listens: List<History.Heard>): Sound? {
    var hi = 0L; var ll = 0L; var ly = 0L
    val words = HashMap<String, Long>()
    for (h in listens) {
        val s = Library.song(h.id)
        when {
            s != null && s.format in Heard.LOSSLESS -> { if (s.hiRes) hi += h.ms else ll += h.ms; s.quality.takeIf { it.isNotEmpty() }?.let { words[it] = (words[it] ?: 0) + h.ms } }
            s != null && s.format.isNotEmpty() -> { val w = if (s.tube) "youtube's streams" else s.format; ly += h.ms; words[w] = (words[w] ?: 0) + h.ms }
            h.id.startsWith("y") -> { ly += h.ms; words["youtube's streams"] = (words["youtube's streams"] ?: 0) + h.ms }
        }
    }
    val all = (hi + ll + ly).toFloat().takeIf { it > 0 } ?: return null
    return Sound(hi / all, ll / all, ly / all, words.maxByOrNull { it.value }?.key.orEmpty())
}

/** A section's rows arriving one after another as the page opens. */
@Composable
private fun Modifier.coming(i: Int): Modifier {
    val t = remember { Animatable(0f) }
    LaunchedEffect(Unit) { delay(60L * i); t.animateTo(1f, tween(Motion.ENTER, easing = Motion.expo)) }
    return this.graphicsLayer { alpha = t.value; translationY = (1f - t.value) * 8.dp.toPx() }
}

@Composable
private fun Head(title: String) = BasicText(title, style = headline(22.sp, Ink.mid))

/**
 * Your year on one page (the phone's seven, laid out across a wide window): the year over its line and the minutes;
 * your artist; your songs and records side by side; when you listen and how it sounded side by side; your server's
 * all time.
 */
@Composable
fun YearPage(open: (Page) -> Unit, onClose: () -> Unit) {
    val year by produceState<Year?>(null) { value = withContext(Dispatchers.IO) { Year.of(History.read()) } }
    val ever by produceState<List<Server.Played>>(emptyList()) { value = Server.mostPlayed(6) }
    val y = year
    Column(Modifier.fillMaxSize()) {
        Close(onClose)
        if (y == null) return@Column
        val some = y.minutes > 0
        val ages = remember(y) { if (some) agesOf(y.listens) else null }
        val down = rememberScrollState()
        Column(Modifier.fillMaxSize().feather(down as androidx.compose.foundation.gestures.ScrollableState, TOP_FADE).verticalScroll(down).padding(start = SIDE, end = SIDE, top = 8.dp, bottom = PLAYER_ROOM)) {
            Opening(y, some)
            if (some) {
                Spacer(Modifier.height(64.dp))
                TopArtist(y, open)
                Spacer(Modifier.height(64.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(56.dp)) {
                    TopSongs(y, Modifier.weight(1f))
                    Records("YOUR RECORDS", y.records.map { (h, n) -> h.song() to n }, "", open, Modifier.weight(1f))
                }
                Spacer(Modifier.height(64.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(56.dp)) {
                    Hours(y, Modifier.weight(1f))
                    EveryDay(y, Modifier.weight(1f))
                }
                Spacer(Modifier.height(64.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(56.dp)) {
                    Marathons(y, Modifier.weight(1f))
                    Column(Modifier.weight(1f)) {
                        ages?.let { AgeOfMusic(y, it, Modifier) }
                        if (ages != null) Spacer(Modifier.height(56.dp))
                        Sounded(y, Modifier)
                    }
                }
            }
            if (ever.isNotEmpty()) {
                Spacer(Modifier.height(64.dp))
                Records("ALL TIME ON YOUR SERVER", ever.map { it.face to it.plays }, ", every app", open, Modifier.fillMaxWidth(.5f))
            }
        }
    }
}

/** The year big over its line (how far it's gone, in your top record's colour); the minutes counting up beside. */
@Composable
private fun Opening(y: Year, some: Boolean) {
    val top = y.records.firstOrNull()?.first?.song()
    val accent = rememberCover(top, 320)?.accent ?: Ink.ink
    val now = remember { Calendar.getInstance() }
    val gone = (now.get(Calendar.DAY_OF_YEAR) - 1f) / now.getActualMaximum(Calendar.DAY_OF_YEAR)
    val computer = if (Home.mac) "mac" else "computer"
    Head("YOUR YEAR")
    // flows: a narrow window takes the minutes under the year, never "5,69 / 7"
    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(64.dp), itemVerticalAlignment = Alignment.Bottom) {
        Column(Modifier.width(560.dp)) {
            BasicText(y.year.toString(), style = headline(180.sp).copy(lineHeight = 180.sp), maxLines = 1)
            val line = remember { Animatable(0f) }
            LaunchedEffect(Unit) { line.animateTo(gone, tween(1_200, easing = Motion.expo)) }
            Box(Modifier.fillMaxWidth().height(2.dp).background(Ink.line)) { Box(Modifier.fillMaxWidth(line.value).fillMaxHeight().background(accent)) }
            BasicText("${Math.round(gone * 100)}% of the year gone", style = pixel(12.sp, Ink.mid), modifier = Modifier.padding(top = 8.dp))
        }
        if (some) Column(Modifier.padding(bottom = 26.dp)) {
            val counted = remember { Animatable(0f) }
            LaunchedEffect(Unit) { counted.animateTo(y.minutes.toFloat(), tween(1_400, easing = Motion.expo)) }
            BasicText("%,d".format(counted.value.toLong()), style = headline(96.sp).copy(lineHeight = 96.sp))
            BasicText("minutes", style = pixel(14.sp, Ink.mid))
            Spacer(Modifier.height(14.dp))
            BasicText("${y.heard} songs   ${y.artistCount} artists", style = pixel(13.sp), modifier = Modifier.coming(1))
            BasicText(inWords(y.minutes), style = pixel(12.sp, Ink.mid), modifier = Modifier.padding(top = 6.dp).coming(1))
            val first = Calendar.getInstance().apply { timeInMillis = y.since }
            val span = ((now.timeInMillis - y.since) / 86_400_000L + 1).toInt().coerceAtLeast(y.days)
            val since = if (first.get(Calendar.DAY_OF_YEAR) > 7) " since " + java.text.SimpleDateFormat("d MMMM", java.util.Locale.getDefault()).format(first.time).lowercase() else " this year"
            BasicText("listened on ${y.days} of $span days$since", style = pixel(12.sp, Ink.mid), modifier = Modifier.padding(top = 6.dp).coming(2))
        } else Column(Modifier.padding(bottom = 26.dp)) {
            BasicText("STARTS NOW", style = headline(44.sp))
            Spacer(Modifier.height(12.dp))
            BasicText("ink music keeps what you play on this $computer, from today: come back in a while and your year is here. it stays on the $computer.",
                style = pixel(12.sp, Ink.mid))
        }
    }
}

/** Your artist: their photo in the dither, their name running across the page in the giant marquee, the next four beside. */
@Composable
private fun TopArtist(y: Year, open: (Page) -> Unit) {
    val (name, n) = y.artists.firstOrNull() ?: return
    val info by produceState<ArtistInfo?>(null, name) { Artists.of(name).collect { if (it != null) value = it } }
    val face = info?.photo?.let { remember(it) { faceSong(name, it, photo = true) } }
        ?: y.records.firstOrNull { it.first.artist.substringBefore(", ").equals(name, true) }?.first?.song()
    Head("YOUR ARTIST")
    Spacer(Modifier.height(16.dp))
    Row(verticalAlignment = Alignment.Bottom) {
        Box(Modifier.size(360.dp).dotShadow().soft().clickable(remember { MutableInteractionSource() }, indication = null) { open(Page.Artist(name)) }) {
            if (face != null) Dithered(face, Modifier.fillMaxSize(), px = 720)
        }
        Spacer(Modifier.width(48.dp))
        Column(Modifier.weight(1f)) {
            BasicText("$n plays, more than anyone", style = pixel(12.sp, Ink.mid), modifier = Modifier.coming(0))
            val mine = remember(y, name) { y.listens.filter { it.artist.substringBefore(", ").equals(name, true) } }
            if (mine.isNotEmpty()) {
                val share = Math.round(mine.sumOf { it.ms } * 100f / y.listens.sumOf { it.ms }.coerceAtLeast(1))
                BasicText("$share% of everything you played, on ${mine.map { yrDay(it.at) }.distinct().size} days, first heard ${yrDate(mine.minOf { it.at })}",
                    style = pixel(12.sp, Ink.mid), modifier = Modifier.padding(top = 4.dp).coming(1))
            }
            Spacer(Modifier.height(14.dp))
            y.artists.drop(1).forEachIndexed { i, (a, c) ->
                Row(Modifier.padding(vertical = 6.dp).coming(i + 1), verticalAlignment = Alignment.Bottom) {
                    BasicText("${i + 2}", style = pixel(12.sp, Ink.mid), modifier = Modifier.width(30.dp).padding(bottom = 4.dp))
                    Word(a.uppercase(), headline(28.sp), Modifier.weight(1f, fill = false)) { open(Page.Artist(a)) }
                    BasicText("$c", style = pixel(12.sp, Ink.mid), modifier = Modifier.padding(start = 12.dp, bottom = 4.dp))
                }
            }
        }
    }
    Marquee(name, true, Modifier.fillMaxWidth(), size = 120.sp)
}

/** Your songs: the first's cover big and its name huge; the next four with covers small; a click plays one. */
@Composable
private fun TopSongs(y: Year, modifier: Modifier) {
    val (first, n) = y.songs.firstOrNull() ?: return
    val all = remember(y) { y.songs.map { it.first.song() } }
    Column(modifier) {
        Head("YOUR SONGS")
        Spacer(Modifier.height(16.dp))
        Column(Modifier.clickable(remember { MutableInteractionSource() }, indication = null) { Player.play(all, 0) }) {
            CoverOf(all[0], all[0].album.ifEmpty { first.title }, Modifier.size(260.dp), px = 640)
            Spacer(Modifier.height(12.dp))
            BasicText(first.title.uppercase(), style = headline(34.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
            BasicText("${first.artist.lowercase()}   $n ${if (n == 1) "play" else "plays"}", style = pixel(12.sp, Ink.mid), maxLines = 1, overflow = TextOverflow.Ellipsis)
            val key = Radio.key(first.title, first.artist)
            val mine = remember(y, key) { y.listens.filter { Radio.key(it.title, it.artist) == key } }
            if (mine.isNotEmpty()) BasicText("on ${mine.map { yrDay(it.at) }.distinct().size} days, first heard ${yrDate(mine.minOf { it.at })}",
                style = pixel(12.sp, Ink.mid), modifier = Modifier.padding(top = 2.dp))
        }
        Spacer(Modifier.height(18.dp))
        y.songs.drop(1).forEachIndexed { i, (h, c) ->
            val s = all[i + 1]
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp).coming(i).clickable(remember { MutableInteractionSource() }, indication = null) { Player.play(all, i + 1) },
                verticalAlignment = Alignment.CenterVertically) {
                CoverOf(s, s.album.ifEmpty { h.title }, Modifier.size(44.dp), px = 160)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    BasicText(h.title.uppercase(), style = headline(17.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    BasicText(h.artist.lowercase(), style = pixel(12.sp, Ink.mid), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                BasicText("$c", style = pixel(12.sp, Ink.mid), modifier = Modifier.padding(start = 12.dp))
            }
        }
    }
}

/** Records with their covers: the first big, the next four two by two beside it; a click opens one of yours. */
@Composable
private fun Records(title: String, rows: List<Pair<Song, Int>>, said: String, open: (Page) -> Unit, modifier: Modifier) {   // said: after "n plays"
    fun Modifier.opens(s: Song) = if (Library.albums.value.any { it.id == s.albumId }) clickable(MutableInteractionSource(), indication = null) { open(Page.Record(s.albumId)) } else this
    Column(modifier) {
        Head(title)
        Spacer(Modifier.height(16.dp))
        rows.firstOrNull()?.let { (s, n) ->
            Column(Modifier.opens(s)) {
                CoverOf(s, s.album, Modifier.size(260.dp), px = 640)
                Spacer(Modifier.height(12.dp))
                BasicText(s.album.uppercase(), style = headline(30.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
                BasicText("${s.albumArtist.lowercase()}   $n ${if (n == 1) "play" else "plays"}$said", style = pixel(12.sp, Ink.mid), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.height(18.dp))
        rows.drop(1).take(4).chunked(2).forEachIndexed { r, pair ->
            Row(Modifier.padding(bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                pair.forEachIndexed { c, (s, n) ->
                    Column(Modifier.width(150.dp).coming(r * 2 + c).opens(s)) {
                        CoverOf(s, s.album, Modifier.size(150.dp), px = 320)
                        BasicText(s.album.uppercase(), style = headline(13.sp), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                        BasicText("$n ${if (n == 1) "play" else "plays"}", style = pixel(12.sp, Ink.mid))
                    }
                }
            }
        }
    }
}

private fun listener(hours: List<Long>): String {
    fun sum(vararg h: Int) = h.sumOf { hours[it] }
    return listOf(
        "MORNINGS, MOSTLY" to sum(5, 6, 7, 8, 9, 10, 11),
        "AFTERNOONS, MOSTLY" to sum(12, 13, 14, 15, 16),
        "EVENINGS, MOSTLY" to sum(17, 18, 19, 20, 21),
        "A NIGHT LISTENER" to sum(22, 23, 0, 1, 2, 3, 4),
    ).maxBy { it.second }.first
}

private fun hourSaid(h: Int) = when (h) { 0 -> "midnight"; 12 -> "noon"; in 1..11 -> "$h am"; else -> "${h - 12} pm" }

/** When you listen: a bar of pixels each hour, as tall as its minutes (the most in your top song's colour), growing up. */
@Composable
private fun Hours(y: Year, modifier: Modifier) {
    val accent = rememberCover(y.songs.firstOrNull()?.first?.song(), 320)?.accent ?: Ink.ink
    val most = y.hours.maxOrNull()?.coerceAtLeast(1) ?: 1
    val peak = y.hours.indexOf(most)
    val grow = remember { Animatable(0f) }
    LaunchedEffect(Unit) { delay(300); grow.animateTo(1f, tween(900, easing = Motion.expo)) }
    Column(modifier) {
        Head("WHEN YOU LISTEN")
        Spacer(Modifier.height(16.dp))
        BasicText(listener(y.hours), style = headline(48.sp).copy(lineHeight = 48.sp))
        BasicText("most at ${hourSaid(peak)}", style = pixel(12.sp, Ink.mid), modifier = Modifier.padding(top = 8.dp))
        Spacer(Modifier.height(28.dp))
        val cells = 12
        Row(Modifier.fillMaxWidth().height(240.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.Bottom) {
            y.hours.forEachIndexed { h, m ->
                val lit = Math.round(m.toFloat() / most * cells * grow.value).let { if (m > 0) it.coerceAtLeast(1) else 0 }
                Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.Bottom)) {
                    repeat(lit) { Box(Modifier.fillMaxWidth().aspectRatio(1f).background(if (h == peak) accent else Ink.mid)) }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth()) {
            listOf("12 am", "6 am", "noon", "6 pm").forEach { BasicText(it, style = pixel(12.sp, Ink.mid), modifier = Modifier.weight(1f)) }
        }
        // and the week: a bar for each day, the busiest in the colour
        y.habits?.weekdays?.takeIf { w -> w.any { it > 0 } }?.let { w ->
            val tall = w.max().coerceAtLeast(1); val busiest = w.indexOf(tall)
            Spacer(Modifier.height(28.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                "mtwtfss".forEachIndexed { k, name ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.height(44.dp), contentAlignment = Alignment.BottomCenter) {
                            Box(Modifier.width(14.dp).height((44 * w[k].toFloat() / tall * grow.value).dp.coerceAtLeast(4.dp)).clip(RoundedCornerShape(50)).background(if (k == busiest) accent else Ink.dim))
                        }
                        BasicText(name.toString(), style = pixel(12.sp, if (k == busiest) Ink.ink else Ink.mid), modifier = Modifier.padding(top = 4.dp))
                    }
                }
            }
            BasicText("${listOf("mondays", "tuesdays", "wednesdays", "thursdays", "fridays", "saturdays", "sundays")[busiest]} are yours", style = pixel(12.sp, Ink.mid), modifier = Modifier.padding(top = 8.dp))
        }
    }
}

/** How it sounded: the lossless share big, a line in three parts (hi-res, lossless, lossy), the format heard most. */
@Composable
private fun Sounded(y: Year, modifier: Modifier) {
    val sound = remember(y) { soundOf(y.listens) }
    val accent = rememberCover(y.records.firstOrNull()?.first?.song(), 320)?.accent ?: Ink.ink
    Column(modifier) {
        Head("HOW IT SOUNDED")
        Spacer(Modifier.height(16.dp))
        if (sound == null) { BasicText("nothing heard that ink music knows the format of", style = pixel(12.sp, Ink.mid)); return@Column }
        val lossless = sound.hiRes + sound.lossless
        val counted = remember { Animatable(0f) }
        LaunchedEffect(Unit) { counted.animateTo(lossless * 100, tween(1_200, easing = Motion.expo)) }
        BasicText("${counted.value.toInt()}%", style = headline(120.sp).copy(lineHeight = 120.sp))
        BasicText("of it lossless", style = pixel(14.sp, Ink.mid))
        Spacer(Modifier.height(28.dp))
        Row(Modifier.fillMaxWidth().height(10.dp)) {
            if (sound.hiRes > 0) Box(Modifier.weight(sound.hiRes).fillMaxHeight().background(accent))
            if (sound.lossless > 0) Box(Modifier.weight(sound.lossless).fillMaxHeight().background(accent.copy(alpha = .55f)))
            if (sound.lossy > 0) Box(Modifier.weight(sound.lossy).fillMaxHeight().background(Ink.dim))
        }
        Spacer(Modifier.height(18.dp))
        @Composable fun part(i: Int, color: Color, word: String, share: Float, said: String) = Row(Modifier.padding(vertical = 5.dp).coming(i), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).background(color))
            Spacer(Modifier.width(12.dp))
            BasicText(word, style = pixel(13.sp), modifier = Modifier.width(110.dp))
            BasicText("${Math.round(share * 100)}%", style = pixel(13.sp), modifier = Modifier.width(56.dp))
            BasicText(said, style = pixel(12.sp, Ink.mid))
        }
        part(1, accent, "hi-res", sound.hiRes, "past cd: more bits, or more khz")
        part(2, accent.copy(alpha = .55f), "lossless", sound.lossless, "cd quality, as recorded")
        part(3, Ink.dim, "lossy", sound.lossy, "made smaller: streams, mp3s")
        Spacer(Modifier.height(24.dp))
        if (sound.top.isNotEmpty()) {
            BasicText("HEARD MOST AS", style = headline(16.sp, Ink.mid))
            BasicText(sound.top.uppercase(), style = headline(34.sp))
        }
    }
}

/**
 * Every day: the year as a field of dots, a row a month and a dot a day, each lit as bright as the minutes of that day
 * (the busiest in the colour of your top record), filling in from January as the page comes; the days to come stay
 * faint. Under it, the days you listened on and the longest run of them.
 */
@Composable
private fun EveryDay(y: Year, modifier: Modifier) {
    val h = y.habits ?: return
    val top = y.records.firstOrNull()?.first?.song()
    val accent = rememberCover(top, 320)?.accent ?: Ink.ink
    val fill = remember { Animatable(0f) }
    LaunchedEffect(Unit) { delay(300); fill.animateTo(1f, tween(2_000, easing = Motion.expo)) }
    val most = h.dayMinutes.values.max().coerceAtLeast(1)
    val today = remember { Calendar.getInstance() }
    val last = if (today.get(Calendar.YEAR) == y.year) today.get(Calendar.DAY_OF_YEAR) else 366
    // the day of the year of every dot
    val months = remember(y.year) {
        Array(12) { m ->
            val c = Calendar.getInstance().apply { clear(); set(y.year, m, 1) }
            IntArray(c.getActualMaximum(Calendar.DAY_OF_MONTH)) { d -> c.apply { set(Calendar.DAY_OF_MONTH, d + 1) }.get(Calendar.DAY_OF_YEAR) }
        }
    }
    val total = months.sumOf { it.size }
    Column(modifier) {
        Head("EVERY DAY")
        Spacer(Modifier.height(14.dp))
        BasicText("${y.days}", style = numeral(headline(88.sp)), modifier = Modifier.coming(0))
        BasicText("days with music, of the $last so far", style = pixel(14.sp, Ink.mid), modifier = Modifier.coming(1))
        Spacer(Modifier.height(26.dp))
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val label = 20.dp
            val step = (maxWidth - label) / 31
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                months.forEachIndexed { m, days ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        BasicText("jfmamjjasond"[m].toString(), style = pixel(12.sp, Ink.dim), modifier = Modifier.width(label))
                        Canvas(Modifier.width(step * 31).height(step)) {
                            val s = size.height
                            days.forEachIndexed { d, doy ->
                                val order = (months.take(m).sumOf { it.size } + d) / total.toFloat()
                                if (order > fill.value) return@forEachIndexed
                                val min = h.dayMinutes[doy] ?: 0L
                                val c = when {
                                    doy > last -> Ink.line.copy(alpha = .5f)
                                    min == 0L -> Ink.line
                                    doy == h.busyDay -> accent
                                    else -> lerp(Ink.dim, Ink.ink, Math.pow(min.toDouble() / most, .6).toFloat())
                                }
                                val at = Offset(d * s + s / 2, s / 2)
                                val r = s * (if (doy == h.busyDay) .46f else .34f)
                                if (Hand.dots) drawCircle(c, r, at) else drawRect(c, Offset(at.x - r, at.y - r), androidx.compose.ui.geometry.Size(r * 2, r * 2))
                            }
                        }
                    }
                }
            }
        }
        BasicText("busiest day, ${yrDate(h.dayAt[h.busyDay] ?: 0L)}: ${yrSpan(h.busyMinutes)}", style = pixel(13.sp), modifier = Modifier.coming(2))
        if (h.streak > 1) BasicText("longest run: ${h.streak} days in a row, to ${yrDate(h.dayAt[h.streakEnd] ?: 0L)}", style = pixel(12.sp, Ink.mid), modifier = Modifier.padding(top = 4.dp).coming(3))
    }
}

/**
 * Marathons: the year's records, each on a raised card: the longest run of days, the longest sitting, the busiest day,
 * the song played over and over in a day, and what was played after midnight.
 */
@Composable
private fun Marathons(y: Year, modifier: Modifier) {
    val h = y.habits ?: return
    Column(modifier) {
        Head("MARATHONS")
        Spacer(Modifier.height(14.dp))
        var i = 0
        // `unit`: said after a number (in the dotted face, as the page's other numbers: the headline face would lift the
        // first letter after it); none: `big` is a title, in the headline face
        @Composable fun stat(label: String, big: String, small: String, unit: String? = null) {
            Column(Modifier.fillMaxWidth().padding(bottom = 10.dp).coming(i++).clip(RoundedCornerShape(26.dp)).background(Ink.raised).padding(horizontal = 20.dp, vertical = 14.dp)) {
                BasicText(label, style = pixel(12.sp, Ink.dim))
                if (unit == null) BasicText(big, style = headline(30.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                else Row(verticalAlignment = Alignment.Bottom) {
                    BasicText(big, style = numeral(headline(38.sp)), maxLines = 1)
                    if (unit.isNotEmpty()) BasicText(unit, style = pixel(14.sp, Ink.mid), modifier = Modifier.padding(start = 10.dp, bottom = 6.dp))
                }
                BasicText(small, style = pixel(12.sp, Ink.mid), maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        if (h.streak > 1) stat("LONGEST RUN", "${h.streak}", "ending ${yrDate(h.dayAt[h.streakEnd] ?: 0L)}: music every one of them", unit = "days in a row")
        stat("LONGEST SITTING", yrSpan(h.sittingMs / 60_000), unit = "", small = "from ${java.text.SimpleDateFormat("h:mm a", java.util.Locale.getDefault()).format(java.util.Date(h.sittingAt)).lowercase()} on ${yrDate(h.sittingAt)}, no break over ten minutes")
        stat("BUSIEST DAY", yrSpan(h.busyMinutes), yrDateLong(h.dayAt[h.busyDay] ?: 0L), unit = "")
        if (h.repeatTimes >= 3) stat("ON REPEAT", h.repeatTitle.head(), "${h.repeatTimes} times on ${yrDate(h.dayAt[h.repeatDay] ?: 0L)}: that's a lot")
        if (h.nightMinutes > 0) stat("AFTER MIDNIGHT", yrSpan(h.nightMinutes), "heard between midnight and 5 am", unit = "")
    }
}

/**
 * The age of your music: the year the songs came out, averaged over the minutes you heard them, said big; the decades
 * as rows of dots, the biggest the fullest; the oldest and the newest song you played.
 */
@Composable
private fun AgeOfMusic(y: Year, a: Ages, modifier: Modifier) {
    val top = y.records.firstOrNull()?.first?.song()
    val accent = rememberCover(top, 320)?.accent ?: Ink.ink
    val fill = remember { Animatable(0f) }
    LaunchedEffect(Unit) { delay(300); fill.animateTo(1f, tween(1_100, easing = Motion.expo)) }
    val now = Calendar.getInstance().get(Calendar.YEAR)
    val most = a.decades.maxOf { it.second }.coerceAtLeast(1)
    val all = a.decades.sumOf { it.second }.coerceAtLeast(1)
    Column(modifier) {
        Head("AGE OF YOUR MUSIC")
        Spacer(Modifier.height(14.dp))
        BasicText("${a.average}", style = numeral(headline(96.sp)), modifier = Modifier.coming(0))
        BasicText(
            when {
                now - a.average <= 1 -> "your average song is brand new"
                now - a.average < 6 -> "your average song is ${now - a.average} years old: you live in the present"
                else -> "your average song is ${now - a.average} years old: an old soul"
            },
            style = pixel(13.sp, Ink.mid), modifier = Modifier.padding(top = 4.dp).coming(1))
        Spacer(Modifier.height(30.dp))
        a.decades.take(7).forEachIndexed { i, (d, ms) ->
            val lit = Math.round(24 * ms.toFloat() / most * fill.value)
            Row(Modifier.padding(vertical = 6.dp).coming(i), verticalAlignment = Alignment.CenterVertically) {
                BasicText("${d}s", style = pixel(13.sp), modifier = Modifier.width(54.dp))
                Canvas(Modifier.weight(1f).height(12.dp)) {
                    val n = 24; val step = size.width / n; val r = minOf(step * .36f, size.height / 2)
                    for (k in 0 until n) {
                        val c = if (k < lit) accent else Ink.line
                        val at = Offset(k * step + step / 2, size.height / 2)
                        if (Hand.dots) drawCircle(c, r, at) else drawRect(c, Offset(at.x - r, at.y - r), androidx.compose.ui.geometry.Size(r * 2, r * 2))
                    }
                }
                BasicText("${Math.round(ms * 100f / all)}%", style = pixel(12.sp, Ink.mid), modifier = Modifier.width(44.dp).padding(start = 8.dp))
            }
        }
        Spacer(Modifier.height(28.dp))
        BasicText("OLDEST", style = headline(14.sp, Ink.mid), modifier = Modifier.coming(7))
        BasicText("${a.oldest.first.title.head()}, ${a.oldest.second}", style = headline(22.sp), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.coming(7))
        BasicText(a.oldest.first.artist.lowercase(), style = pixel(12.sp, Ink.mid), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.coming(7))
        if (a.newest.first.title != a.oldest.first.title) {
            Spacer(Modifier.height(14.dp))
            BasicText("NEWEST", style = headline(14.sp, Ink.mid), modifier = Modifier.coming(8))
            BasicText("${a.newest.first.title.head()}, ${a.newest.second}", style = headline(22.sp), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.coming(8))
            BasicText(a.newest.first.artist.lowercase(), style = pixel(12.sp, Ink.mid), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.coming(8))
        }
    }
}
