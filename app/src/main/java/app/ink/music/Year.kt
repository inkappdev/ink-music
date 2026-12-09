package app.ink.music

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar

/**
 * Your year, any day of it: what this phone has heard since the year began (or since ink music
 * started keeping it), summed: the minutes, the songs, artists and records heard most, the hours you
 * listen at; and from your server, the records played most there, ever (every app's plays).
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
    val listens: List<History.Heard> = emptyList(),   // this year's, for what it sounded like
    val habits: Habits? = null,
) {
    companion object {
        fun of(all: List<History.Heard>, year: Int = Calendar.getInstance().get(Calendar.YEAR)): Year {
            val start = Calendar.getInstance().apply { clear(); set(year, Calendar.JANUARY, 1) }.timeInMillis
            val end = Calendar.getInstance().apply { clear(); set(year + 1, Calendar.JANUARY, 1) }.timeInMillis
            val these = all.filter { it.at in start until end }
            fun who(h: History.Heard) = h.artist.substringBefore(", ").ifEmpty { "unknown" }
            // the same song from two places (the phone, the server) is one song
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
    id = id, uri = android.net.Uri.EMPTY, title = title, artist = artist, album = album, albumId = record.ifEmpty { "h$id" },
    albumArtist = artist, duration = 0, disc = 1, track = 0, year = 0,
)

/** What a year's listening sounded like: shares of the minutes, and the format heard most. */
private class Sound(val hiRes: Float, val lossless: Float, val lossy: Float, val top: String)

/**
 * Each listen's format, as the library knows the song (your files', your server's) or as YouTube's streams are (lossy);
 * a song no longer known is left out. Shares are of the minutes heard.
 */
private fun soundOf(listens: List<History.Heard>): Sound? {
    var hi = 0L; var ll = 0L; var ly = 0L
    val words = HashMap<String, Long>()
    for (h in listens) {
        val s = Library.song(h.id)
        when {
            s != null && s.format in Heard.LOSSLESS -> { if (s.hiRes) hi += h.ms else ll += h.ms; s.quality.takeIf { it.isNotEmpty() }?.let { words[it] = (words[it] ?: 0) + h.ms } }
            // a YouTube song the library knows says "youtube" for its format: its streams
            s != null && s.format.isNotEmpty() -> { val w = if (s.tube) "youtube's streams" else s.format; ly += h.ms; words[w] = (words[w] ?: 0) + h.ms }
            h.id.startsWith("y") -> { ly += h.ms; words["youtube's streams"] = (words["youtube's streams"] ?: 0) + h.ms }
        }
    }
    val all = (hi + ll + ly).toFloat().takeIf { it > 0 } ?: return null
    return Sound(hi / all, ll / all, ly / all, words.maxByOrNull { it.value }?.key.orEmpty())
}

/** Rows of a page arriving one after another as it's swiped to (once it's the page shown). */
@Composable
private fun Modifier.coming(i: Int, shown: Boolean): Modifier {
    if (Moves.less.collectAsState().value) return this
    return this.arrive(i, shown)
}

/**
 * Your year's pages, one a screen, swiped up through: the year and its minutes; your artist; your songs; your
 * records; when you listen; how it sounded; your server's all time. "share" makes the year a poster.
 */
@Composable
fun YearPage(pages: Pages) {
    val ctx = LocalContext.current
    val year by produceState<Year?>(null) { value = withContext(Dispatchers.IO) { Year.of(History.read(ctx)) } }
    val ever by produceState<List<Server.Played>>(emptyList()) { value = Server.mostPlayed(6) }
    val scope = rememberCoroutineScope()
    val y = year
    val some = y != null && y.minutes > 0
    val ages = remember(y) { if (some) agesOf(y!!.listens) else null }
    // the pages, in the order they're swiped through
    val parts = ArrayList<@Composable (Boolean) -> Unit>()
    if (y != null) {
        parts += { shown -> Opening(y, some, more = some || ever.isNotEmpty(), shown) }
        if (some) {
            parts += { shown -> EveryDay(y, shown) }
            parts += { shown -> TopArtist(y, shown) }
            parts += { shown -> TopSongs(y, shown) }
            parts += { shown -> Records("YOUR RECORDS", y.records.map { (h, n) -> h.song() to n }, "", shown) }
            parts += { shown -> Hours(y, shown) }
            parts += { shown -> Marathons(y, shown) }
            ages?.let { a -> parts += { shown -> AgeOfMusic(y, a, shown) } }
            parts += { shown -> Sounded(y, shown) }
        }
        if (ever.isNotEmpty()) parts += { shown -> Records("ALL TIME ON YOUR SERVER", ever.map { it.face to it.plays }, ", every app", shown) }
    }
    val count = parts.size.coerceAtLeast(1)
    val pager = rememberPagerState { count }
    Column(Modifier.fillMaxSize().background(Ink.black).windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout)).navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(22.dp)) {
            BasicText("${pager.currentPage + 1} of $count", style = pixel(12.sp, Ink.mid), modifier = Modifier.padding(vertical = 10.dp))
            Spacer(Modifier.weight(1f))
            if (some) Chip("share", false, act = true) { scope.launch { ShareCard.shareYear(ctx, y!!) } }
            CloseArrow { pages.close() }
        }
        if (y == null) return@Column
        VerticalPager(pager, Modifier.weight(1f).fillMaxWidth()) { i ->
            val shown = pager.currentPage == i
            // clear of the mini player along the foot
            Box(Modifier.fillMaxSize().padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = LocalFoot.current + 12.dp)) {
                parts.getOrNull(i)?.invoke(shown)
            }
        }
    }
}

/** A page's head: what it is, small and dim, as every page of the year starts. */
@Composable
private fun Head(title: String) = BasicText(title, style = headline(22.sp, Ink.mid))

/**
 * The year edge to edge, the year's line under it (how far it's gone, filling in the colour of your top record), the
 * minutes counting up to what they are, then the songs, artists and days.
 */
@Composable
private fun Opening(y: Year, some: Boolean, more: Boolean, shown: Boolean) {
    val top = y.records.firstOrNull()?.first?.song()
    val accent = rememberCover(top, 320)?.accent ?: Ink.ink
    val now = remember { Calendar.getInstance() }
    val gone = (now.get(Calendar.DAY_OF_YEAR) - 1f) / now.getActualMaximum(Calendar.DAY_OF_YEAR)
    Column(Modifier.fillMaxSize()) {
        Head("YOUR YEAR")
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val size = with(LocalDensity.current) { (maxWidth * .33f).toSp() }
            BasicText(y.year.toString(), style = headline(size).copy(lineHeight = size), maxLines = 1)
        }
        // the year's line: as far as it's gone
        val line = remember { Animatable(0f) }
        LaunchedEffect(shown) { if (shown) { line.snapTo(0f); line.animateTo(gone, tween(1_200, easing = Motion.expo)) } }
        if (Hand.dots) Canvas(Modifier.fillMaxWidth().height(7.dp)) {
            val r = size.height / 2; var x = r
            while (x < size.width) { drawCircle(if (x / size.width <= line.value) accent else Ink.line, r, Offset(x, r)); x += r * 3.8f }
        } else Box(Modifier.fillMaxWidth().height(2.dp).background(Ink.line)) { Box(Modifier.fillMaxWidth(line.value).fillMaxHeight().background(accent)) }
        BasicText("${Math.round(gone * 100)}% of the year gone", style = pixel(12.sp, Ink.mid), modifier = Modifier.padding(top = 8.dp))
        Spacer(Modifier.height(36.dp))
        if (some) {
            // the minutes counting up as the page comes
            val counted = remember { Animatable(0f) }
            LaunchedEffect(shown) { if (shown) { counted.snapTo(0f); counted.animateTo(y.minutes.toFloat(), tween(1_400, easing = Motion.expo)) } }
            BasicText("%,d".format(counted.value.toLong()), style = numeral(headline(88.sp)), modifier = Modifier.coming(0, shown))
            BasicText("minutes", style = pixel(14.sp, Ink.mid), modifier = Modifier.coming(1, shown))
            Spacer(Modifier.height(20.dp))
            BasicText("${y.heard} songs   ${y.artistCount} artists", style = pixel(13.sp), modifier = Modifier.coming(2, shown))
            // the days you listened, of the days since you began (this year, or since ink music began keeping it)
            val first = Calendar.getInstance().apply { timeInMillis = y.since }
            val span = ((now.timeInMillis - y.since) / 86_400_000L + 1).toInt().coerceAtLeast(y.days)
            val since = if (first.get(Calendar.DAY_OF_YEAR) > 7) " since " + java.text.SimpleDateFormat("d MMM", java.util.Locale.getDefault()).format(first.time).lowercase() else " this year"
            BasicText("listened on ${y.days} of $span days$since", style = pixel(12.sp, Ink.mid), modifier = Modifier.padding(top = 6.dp).coming(3, shown))
            // what that comes to, in things you can feel
            BasicText(inWords(y.minutes), style = pixel(13.sp), modifier = Modifier.padding(top = 22.dp).coming(4, shown))
        } else {
            BasicText("STARTS NOW", style = headline(44.sp))
            Spacer(Modifier.height(12.dp))
            BasicText("ink music keeps what you play on this phone, from today: come back in a while and your year is here. it stays on the phone.",
                style = pixel(12.sp, Ink.mid))
        }
        Spacer(Modifier.weight(1f))
        if (more) BasicText("swipe up", style = pixel(12.sp, Ink.mid))
    }
}

/**
 * Your artist: their photo (YouTube Music's) across the page in the dither, their name running across it in the giant
 * marquee; the next four under it, big words.
 */
@Composable
private fun TopArtist(y: Year, shown: Boolean) {
    val (name, n) = y.artists.firstOrNull() ?: return
    val info by produceState<ArtistInfo?>(null, name) { YouTubeAccount.artist(name).collect { if (it != null) value = it } }
    // no photo: their record you played most, in the same dither
    val face = info?.photo?.let { remember(it) { photoSong(name, it) } }
        ?: y.records.firstOrNull { it.first.artist.substringBefore(", ").equals(name, true) }?.first?.song()
    Column(Modifier.fillMaxSize()) {
        Head("YOUR ARTIST")
        Spacer(Modifier.height(14.dp))
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            // room left for the name and the four under it
            val side = minOf(maxWidth, maxHeight - 290.dp, 380.dp).coerceAtLeast(120.dp)
            Box(Modifier.size(side)) {
                if (face != null) Dithered(face, Modifier.fillMaxSize().soft(), px = 720)
            }
        }
        // the name across the whole width, past the page's margins, moving
        Marquee(name, shown, Modifier.requiredWidth(LocalContext.current.resources.displayMetrics.let { (it.widthPixels / it.density).dp }), size = 96.sp)
        BasicText("$n plays, more than anyone", style = pixel(12.sp, Ink.mid), modifier = Modifier.coming(0, shown))
        // how much of the year they were
        val mine = remember(y, name) { y.listens.filter { it.artist.substringBefore(", ").equals(name, true) } }
        if (mine.isNotEmpty()) {
            val share = Math.round(mine.sumOf { it.ms } * 100f / y.listens.sumOf { it.ms }.coerceAtLeast(1))
            val days = mine.map { yrDay(it.at) }.distinct().size
            BasicText("$share% of everything you played, on $days days, first heard ${yrDate(mine.minOf { it.at })}",
                style = pixel(12.sp, Ink.mid), modifier = Modifier.padding(top = 4.dp).coming(1, shown))
        }
        Spacer(Modifier.height(16.dp))
        y.artists.drop(1).forEachIndexed { i, (a, c) ->
            Row(Modifier.padding(vertical = 5.dp).coming(i + 1, shown), verticalAlignment = Alignment.Bottom) {
                BasicText("${i + 2}", style = pixel(12.sp, Ink.mid), modifier = Modifier.width(30.dp).padding(bottom = 4.dp))
                BasicText(a.head(), style = headline(24.sp), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                BasicText("$c", style = pixel(12.sp, Ink.mid), modifier = Modifier.padding(start = 12.dp, bottom = 4.dp))
            }
        }
    }
}

/** The song as it plays: the library's, else one YouTube's that this phone knows (heard there, liked). */
@Composable
private fun playable(): (History.Heard) -> Song? {
    val historyAll by YouTubeAccount.history.collectAsState()
    val blockedNow by Blocked.kept.collectAsState()
    val history = androidx.compose.runtime.remember(historyAll, blockedNow) { historyAll.filter { !Blocked.hides(it) } }
    val liked by YouTubeAccount.liked.collectAsState()
    val known = remember(history, liked) { (history + liked).associateBy { it.id } }
    return { h -> Library.song(h.id) ?: known[h.id] }
}

/** Your songs: the first's cover big and its name huge; the next four with their covers small; a tap plays one. */
@Composable
private fun TopSongs(y: Year, shown: Boolean) {
    val find = playable()
    val rows = y.songs
    val (first, n) = rows.firstOrNull() ?: return
    Column(Modifier.fillMaxSize()) {
        Head("YOUR SONGS")
        Spacer(Modifier.height(14.dp))
        val hero = first.song()
        Column(Modifier.clickable(remember { MutableInteractionSource() }, indication = null, onClick = felt { find(first)?.let { Playback.play(listOf(it), 0) } })) {
            BoxWithConstraints(Modifier.fillMaxWidth()) { CoverOf(hero, hero.album.ifEmpty { first.title }, Modifier.size(minOf(maxWidth, 260.dp)), px = 640) }
            Spacer(Modifier.height(12.dp))
            BasicText(first.title.head(), style = headline(34.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
            BasicText("${first.artist.lowercase()}   $n ${if (n == 1) "play" else "plays"}", style = pixel(12.sp, Ink.mid), maxLines = 1, overflow = TextOverflow.Ellipsis)
            val key = Radio.key(first.title, first.artist)
            val mine = remember(y, key) { y.listens.filter { Radio.key(it.title, it.artist) == key } }
            if (mine.isNotEmpty()) BasicText("on ${mine.map { yrDay(it.at) }.distinct().size} days, first heard ${yrDate(mine.minOf { it.at })}",
                style = pixel(12.sp, Ink.mid), modifier = Modifier.padding(top = 2.dp).coming(0, shown))
        }
        Spacer(Modifier.height(18.dp))
        rows.drop(1).forEachIndexed { i, (h, c) ->
            val s = h.song()
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp).coming(i, shown)
                .clickable(remember { MutableInteractionSource() }, indication = null, onClick = felt { find(h)?.let { Playback.play(listOf(it), 0) } }),
                verticalAlignment = Alignment.CenterVertically) {
                CoverOf(s, s.album.ifEmpty { h.title }, Modifier.size(44.dp), px = 160)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    BasicText(h.title.head(), style = headline(18.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    BasicText(h.artist.lowercase(), style = pixel(12.sp, Ink.mid), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                BasicText("$c", style = pixel(12.sp, Ink.mid), modifier = Modifier.padding(start = 12.dp))
            }
        }
    }
}

/** Records with their covers: the first big, the next four two by two under it, each with its plays. */
@Composable
private fun Records(title: String, rows: List<Pair<Song, Int>>, said: String, shown: Boolean) {   // said: after "n plays"
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // sized to the page: the big cover and the four under it fit without scrolling
        val hero = minOf(maxWidth, maxHeight * .32f, 300.dp)
        val tile = minOf((maxWidth - 12.dp) / 2, ((maxHeight - hero - 120.dp) / 2 - 38.dp).coerceAtLeast(60.dp))
        Column(Modifier.fillMaxSize()) {
            Head(title)
            Spacer(Modifier.height(14.dp))
            rows.firstOrNull()?.let { (s, n) ->
                CoverOf(s, s.album, Modifier.size(hero), px = 640)
                Spacer(Modifier.height(10.dp))
                BasicText(s.album.head(), style = headline(26.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                BasicText("${s.albumArtist.lowercase()}   $n ${if (n == 1) "play" else "plays"}$said", style = pixel(12.sp, Ink.mid), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(16.dp))
            rows.drop(1).take(4).chunked(2).forEachIndexed { r, pair ->
                Row(Modifier.padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    pair.forEachIndexed { c, (s, n) ->
                        Column(Modifier.width(tile).coming(r * 2 + c, shown)) {
                            CoverOf(s, s.album, Modifier.size(tile), px = 320)
                            BasicText(s.album.head(), style = headline(12.sp), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 5.dp))
                            BasicText("$n ${if (n == 1) "play" else "plays"}", style = pixel(12.sp, Ink.mid))
                        }
                    }
                }
            }
        }
    }
}

/** What a day's hours say of you: where most of the minutes fall. */
private fun listener(hours: List<Long>): String {
    fun sum(vararg h: Int) = h.sumOf { hours[it] }
    val parts = listOf(
        "MORNINGS, MOSTLY" to sum(5, 6, 7, 8, 9, 10, 11),
        "AFTERNOONS, MOSTLY" to sum(12, 13, 14, 15, 16),
        "EVENINGS, MOSTLY" to sum(17, 18, 19, 20, 21),
        "A NIGHT LISTENER" to sum(22, 23, 0, 1, 2, 3, 4),
    )
    return parts.maxBy { it.second }.first
}

private fun hourSaid(h: Int) = when (h) { 0 -> "midnight"; 12 -> "noon"; in 1..11 -> "$h am"; else -> "${h - 12} pm" }

/**
 * When you listen: a bar of pixels for each hour of the day, as tall as the minutes heard in it (the most, lit in the
 * colour of your top song), growing up as the page comes; what that makes you, said big.
 */
@Composable
private fun Hours(y: Year, shown: Boolean) {
    val top = y.songs.firstOrNull()?.first?.song()
    val accent = rememberCover(top, 320)?.accent ?: Ink.ink
    val most = y.hours.maxOrNull()?.coerceAtLeast(1) ?: 1
    val peak = y.hours.indexOf(most)
    val grow = remember { Animatable(0f) }
    LaunchedEffect(shown) { if (shown) { grow.snapTo(0f); grow.animateTo(1f, tween(900, easing = Motion.expo)) } }
    Column(Modifier.fillMaxSize()) {
        Head("WHEN YOU LISTEN")
        Spacer(Modifier.height(14.dp))
        BasicText(listener(y.hours), style = headline(44.sp).copy(lineHeight = 44.sp), modifier = Modifier.coming(0, shown))
        BasicText("most at ${hourSaid(peak)}", style = pixel(12.sp, Ink.mid), modifier = Modifier.padding(top = 8.dp).coming(1, shown))
        Spacer(Modifier.weight(1f))
        // the bars: whole cells of pixels, a cell 1 in 12 of the most, from the foot up
        val cells = 12
        Row(Modifier.fillMaxWidth().height(220.dp), horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.Bottom) {
            y.hours.forEachIndexed { h, m ->
                val lit = Math.round(m.toFloat() / most * cells * grow.value).let { if (m > 0) it.coerceAtLeast(1) else 0 }
                Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.Bottom)) {
                    repeat(lit) { Box(Modifier.fillMaxWidth().weight(1f, fill = false).aspectRatio(1f).background(if (h == peak) accent else Ink.mid)) }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth()) {
            listOf("12 am", "6 am", "noon", "6 pm").forEach { BasicText(it, style = pixel(12.sp, Ink.mid), modifier = Modifier.weight(1f)) }
        }
        // and the week: a column for each day, the busiest in the colour
        y.habits?.weekdays?.takeIf { w -> w.any { it > 0 } }?.let { w ->
            Spacer(Modifier.height(26.dp))
            val tall = w.max().coerceAtLeast(1)
            val busiest = w.indexOf(tall)
            Row(Modifier.fillMaxWidth().coming(2, shown), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("m", "t", "w", "t", "f", "s", "s").forEachIndexed { d, name ->
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.fillMaxWidth().height(44.dp), contentAlignment = Alignment.BottomCenter) {
                            Box(Modifier.width(14.dp).height((44 * w[d].toFloat() / tall * grow.value).dp.coerceAtLeast(4.dp)).clip(RoundedCornerShape(50)).background(if (d == busiest) accent else Ink.dim))
                        }
                        BasicText(name, style = pixel(12.sp, if (d == busiest) Ink.ink else Ink.mid), modifier = Modifier.padding(top = 4.dp))
                    }
                }
            }
            BasicText("${listOf("mondays", "tuesdays", "wednesdays", "thursdays", "fridays", "saturdays", "sundays")[busiest]} are yours",
                style = pixel(12.sp, Ink.mid), modifier = Modifier.padding(top = 8.dp).coming(3, shown))
        }
        Spacer(Modifier.height(12.dp))
    }
}

/**
 * How it sounded: the share of your minutes heard lossless (hi-res and CD) and lossy, the lossless share big; a line
 * cut in three in those parts (in the colour of your top record, its brightness each part's); the format heard most.
 */
@Composable
private fun Sounded(y: Year, shown: Boolean) {
    val sound = remember(y) { soundOf(y.listens) }
    val top = y.records.firstOrNull()?.first?.song()
    val accent = rememberCover(top, 320)?.accent ?: Ink.ink
    Column(Modifier.fillMaxSize()) {
        Head("HOW IT SOUNDED")
        Spacer(Modifier.height(14.dp))
        if (sound == null) { BasicText("nothing heard that ink music knows the format of", style = pixel(12.sp, Ink.mid)); return@Column }
        val lossless = sound.hiRes + sound.lossless
        val counted = remember { Animatable(0f) }
        LaunchedEffect(shown) { if (shown) { counted.snapTo(0f); counted.animateTo(lossless * 100, tween(1_200, easing = Motion.expo)) } }
        // the dotted face's own % reads as a ×: the number dotted, the sign in the plain face beside it
        Row(verticalAlignment = Alignment.Bottom) {
            BasicText("${counted.value.toInt()}", style = numeral(headline(120.sp).copy(lineHeight = 120.sp)))
            BasicText("%", style = headline(44.sp, Ink.mid), modifier = Modifier.padding(start = 10.dp, bottom = 22.dp))
        }
        BasicText("of it lossless", style = pixel(14.sp, Ink.mid))
        Spacer(Modifier.height(28.dp))
        // the three parts, side by side along one line
        Row(Modifier.fillMaxWidth().height(10.dp).coming(0, shown)) {
            if (sound.hiRes > 0) Box(Modifier.weight(sound.hiRes).fillMaxHeight().background(accent))
            if (sound.lossless > 0) Box(Modifier.weight(sound.lossless).fillMaxHeight().background(accent.copy(alpha = .55f)))
            if (sound.lossy > 0) Box(Modifier.weight(sound.lossy).fillMaxHeight().background(Ink.dim))
        }
        Spacer(Modifier.height(18.dp))
        @Composable fun part(i: Int, color: Color, word: String, share: Float, said: String) = Row(Modifier.padding(vertical = 5.dp).coming(i, shown), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).background(color, if (Hand.dots) androidx.compose.foundation.shape.CircleShape else androidx.compose.ui.graphics.RectangleShape))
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
            BasicText("HEARD MOST AS", style = headline(16.sp, Ink.mid), modifier = Modifier.coming(4, shown))
            BasicText(sound.top.head(), style = headline(34.sp), modifier = Modifier.coming(5, shown))
        }
    }
}

/**
 * Every day: the year as a field of dots, a row a month and a dot a day, each lit as bright as the minutes of that day
 * (the busiest in the colour of your top record), filling in from January as the page comes; the days to come stay
 * faint. Under it, the days you listened on and the longest run of them.
 */
@Composable
private fun EveryDay(y: Year, shown: Boolean) {
    val h = y.habits ?: return
    val top = y.records.firstOrNull()?.first?.song()
    val accent = rememberCover(top, 320)?.accent ?: Ink.ink
    val fill = remember { Animatable(0f) }
    LaunchedEffect(shown) { if (shown) { fill.snapTo(0f); fill.animateTo(1f, tween(2_000, easing = Motion.expo)) } }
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
    Column(Modifier.fillMaxSize()) {
        Head("EVERY DAY")
        Spacer(Modifier.height(14.dp))
        BasicText("${y.days}", style = numeral(headline(88.sp)), modifier = Modifier.coming(0, shown))
        BasicText("days with music, of the $last so far", style = pixel(14.sp, Ink.mid), modifier = Modifier.coming(1, shown))
        Spacer(Modifier.height(26.dp))
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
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
        BasicText("busiest day, ${yrDate(h.dayAt[h.busyDay] ?: 0L)}: ${yrSpan(h.busyMinutes)}", style = pixel(13.sp), modifier = Modifier.coming(2, shown))
        if (h.streak > 1) BasicText("longest run: ${h.streak} days in a row, to ${yrDate(h.dayAt[h.streakEnd] ?: 0L)}", style = pixel(12.sp, Ink.mid), modifier = Modifier.padding(top = 4.dp).coming(3, shown))
    }
}

/**
 * Marathons: the year's records, each on a raised card: the longest run of days, the longest sitting, the busiest day,
 * the song played over and over in a day, and what was played after midnight.
 */
@Composable
private fun Marathons(y: Year, shown: Boolean) {
    val h = y.habits ?: return
    Column(Modifier.fillMaxSize()) {
        Head("MARATHONS")
        Spacer(Modifier.height(14.dp))
        var i = 0
        // `unit`: said after a number (in the dotted face, as the page's other numbers: the headline face would lift the
        // first letter after it); none: `big` is a title, in the headline face
        @Composable fun stat(label: String, big: String, small: String, unit: String? = null) {
            Column(Modifier.fillMaxWidth().padding(bottom = 10.dp).coming(i++, shown).clip(RoundedCornerShape(26.dp)).background(Ink.raised).padding(horizontal = 20.dp, vertical = 14.dp)) {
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
private fun AgeOfMusic(y: Year, a: Ages, shown: Boolean) {
    val top = y.records.firstOrNull()?.first?.song()
    val accent = rememberCover(top, 320)?.accent ?: Ink.ink
    val fill = remember { Animatable(0f) }
    LaunchedEffect(shown) { if (shown) { fill.snapTo(0f); fill.animateTo(1f, tween(1_100, easing = Motion.expo)) } }
    val now = Calendar.getInstance().get(Calendar.YEAR)
    val most = a.decades.maxOf { it.second }.coerceAtLeast(1)
    val all = a.decades.sumOf { it.second }.coerceAtLeast(1)
    Column(Modifier.fillMaxSize()) {
        Head("AGE OF YOUR MUSIC")
        Spacer(Modifier.height(14.dp))
        BasicText("${a.average}", style = numeral(headline(96.sp)), modifier = Modifier.coming(0, shown))
        BasicText(
            when {
                now - a.average <= 1 -> "your average song is brand new"
                now - a.average < 6 -> "your average song is ${now - a.average} years old: you live in the present"
                else -> "your average song is ${now - a.average} years old: an old soul"
            },
            style = pixel(13.sp, Ink.mid), modifier = Modifier.padding(top = 4.dp).coming(1, shown))
        Spacer(Modifier.height(30.dp))
        a.decades.take(7).forEachIndexed { i, (d, ms) ->
            val lit = Math.round(24 * ms.toFloat() / most * fill.value)
            Row(Modifier.padding(vertical = 6.dp).coming(i, shown), verticalAlignment = Alignment.CenterVertically) {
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
        Spacer(Modifier.weight(1f))
        BasicText("OLDEST", style = headline(14.sp, Ink.mid), modifier = Modifier.coming(7, shown))
        BasicText("${a.oldest.first.title.head()}, ${a.oldest.second}", style = headline(22.sp), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.coming(7, shown))
        BasicText(a.oldest.first.artist.lowercase(), style = pixel(12.sp, Ink.mid), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.coming(7, shown))
        if (a.newest.first.title != a.oldest.first.title) {
            Spacer(Modifier.height(14.dp))
            BasicText("NEWEST", style = headline(14.sp, Ink.mid), modifier = Modifier.coming(8, shown))
            BasicText("${a.newest.first.title.head()}, ${a.newest.second}", style = headline(22.sp), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.coming(8, shown))
            BasicText(a.newest.first.artist.lowercase(), style = pixel(12.sp, Ink.mid), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.coming(8, shown))
        }
    }
}
