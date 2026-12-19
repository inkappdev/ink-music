package app.ink.music
import androidx.compose.runtime.DisposableEffect

import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.flow.first
import androidx.compose.foundation.combinedClickable
import kotlinx.coroutines.flow.firstOrNull
import android.content.Context
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.WindowInsetsSides
import dev.chrisbanes.haze.hazeSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar

/**
 * What the listen page shows, read once a run (and again when your artists change): your
 * artists' best-known songs (each a mix's start) and records, the week on indie radio, the
 * server's newest records, and radio. Each shelf shows once it has something.
 */
/**
 * A listen row that moves when one arrives above it (what's new since you were here, read a moment after it opens):
 * slid down on ink's curve, not jumped; under less motion, no animation.
 */
@Composable
private fun Modifier.moving(scope: androidx.compose.foundation.lazy.LazyItemScope): Modifier =
    if (Moves.less.collectAsState().value) this
    else with(scope) { this@moving.animateItem(fadeInSpec = null, placementSpec = tween(Motion.ENTER, easing = Motion.expo), fadeOutSpec = null) }

/** Listen's shelves in their usual order (Fresh.order moves them for the moment). */
// listen is you, INK is the world (2026-11-12, Bronson): live sets, ink radio, the indie chart and stations are INK's;
// your mix (your own music at a tempo) is here
val LISTEN_SHELVES = listOf("fromYours", "monday", "friday", "videos", "forYou", "spotifyMine", "spotify", "dialedIn", "madeForYou", "jumpBack", "kept", "episodes", "tubeMixes", "mixes", "yourMix", "because", "newToYou",
    "onRepeat", "fresh", "forgotten", "uploads", "tubeLists", "tubeArtists", "tubeRecords", "records", "newest", "yours")

/** Each shelf's name, as its title says it, for holding it and for settings' list of them (#38). */
val SHELF_NAMES = mapOf(
    "fromYours" to "new from your artists", "monday" to "monday finds", "friday" to "friday drops", "videos" to "new videos",
    "forYou" to "picked for you", "spotifyMine" to "your spotify playlists", "spotify" to "spotify", "dialedIn" to "dialed in",
    "madeForYou" to "made for you", "jumpBack" to "jump back in", "kept" to "kept on this phone", "episodes" to "new episodes",
    "tubeMixes" to "your mixes on youtube music", "mixes" to "mixes for you", "yourMix" to "your mix", "because" to "because you loved",
    "newToYou" to "new to you", "onRepeat" to "on repeat", "fresh" to "new from your artists on youtube music",
    "forgotten" to "forgotten favorites", "uploads" to "your uploads on youtube music", "tubeLists" to "your playlists",
    "tubeArtists" to "your artists on youtube music", "tubeRecords" to "your records on youtube music",
    "records" to "from artists you love", "newest" to "new on your server", "yours" to "from your records",
)

/**
 * Listen's shelves as you'd have them (#38): the pinned first, in the order pinned, the hidden gone; the rest in the
 * moment's order (Fresh.order), as before. Kept by [Arranged] (core), so the computer's listen has the same; only
 * this phone's own shelves shown here (a computer's own are kept for it).
 */
object ShelfChoices {
    val pinned = MutableStateFlow<List<String>>(emptyList())
    val hidden = MutableStateFlow<Set<String>>(emptySet())
    private var started = false

    fun start(c: Context) {
        if (started) return
        started = true
        if (Arranged.dir == null) Arranged.dir = c.filesDir
        read()
        Arranged.onChange { read() }
    }

    private fun read() {
        pinned.value = Arranged.shelvesPinned().filter { it in SHELF_NAMES }
        hidden.value = Arranged.shelvesHidden().filter { it in SHELF_NAMES }.toSet()
    }

    // the computer told soon (SyncPhone)
    fun pin(k: String, on: Boolean) { Arranged.pinShelf(k, on); SyncPhone.soon(2_000) }
    fun hide(k: String, on: Boolean) { Arranged.hideShelf(k, on); SyncPhone.soon(2_000) }

    fun arrange(order: List<String>, pins: List<String>, gone: Set<String>) =
        pins.filter { it in order } + order.filter { it !in pins && it !in gone }
}

/** The shelves made of yours alone: all listen shows with just your music (JustYours). */
val JUST_YOURS_SHELVES = setOf("dialedIn", "madeForYou", "jumpBack", "kept", "yourMix", "onRepeat", "forgotten", "newest", "yours")

object Listen {
    /** Each time ink music is opened again after a while: the shelves' order is made anew for it. */
    var visit by androidx.compose.runtime.mutableStateOf(0)
    /** When the listen page was first shown this run (its shelves cascade only then). */
    var shownAt = 0L
    val indie = MutableStateFlow<List<IndieChart.Entry>>(emptyList())
    val records = MutableStateFlow<List<TubeAlbum>>(emptyList())
    val newest = MutableStateFlow<List<String>>(emptyList())
    val radio = MutableStateFlow<List<Pair<String, String>>>(emptyList())
    /** The genres you like, each with its stations (the play build's home has no YouTube to fill it). */
    val stations = MutableStateFlow<List<Pair<String, List<Song>>>>(emptyList())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var loaded = false
    private var forArtists: List<String> = emptyList()

    fun load(c: Context) {
        val artists = Seeds.artists.value.map { it.name }
        if (loaded && artists == forArtists) return
        val first = !loaded
        loaded = true; forArtists = artists
        if (first) {
            scope.launch { newest.value = Server.newest(12) }
            if (!JustYours.on) scope.launch { indie.value = IndieChart.week(c) }
        }
        // just your music: your server's newest only; no stations, nor your artists looked for on youtube music
        if (JustYours.on) return
        // the genres you like first, then the rest
        val liked = Seeds.genres.value
        radio.value = Stations.genres.sortedBy { (word, _) -> if (word in liked) 0 else 1 }
        scope.launch {
            val shown = liked.ifEmpty { if (YouTubeMusic.available) emptyList() else listOf("lofi", "jazz") }.take(3)
            stations.value = shown.mapNotNull { word -> Stations.genres.firstOrNull { it.first == word }?.let { (w, tag) -> w to Stations.top(c, tag) } }
                .filter { it.second.isNotEmpty() }
        }
        scope.launch {
            // each artist's best-known song (their mix starts from it), found once and kept: looked for side by side,
            // written down one at a time
            Seeds.artists.value.filter { it.hit == null }.map { a -> async { a.name to YouTubeMusic.hit(a.name) } }.awaitAll()
                .forEach { (name, hit) -> hit?.let { Seeds.found(name, it) } }
        }
        scope.launch {
            // their records: as they were last time at once, then read again side by side
            if (records.value.isEmpty()) records.value = keptRecords(c)
            val found = Seeds.artists.value.take(8).map { a -> async { YouTubeMusic.records(a.name).take(2) } }.awaitAll().flatten()
            if (found.isNotEmpty()) { records.value = found; keepRecords(c, found) }
        }
    }

    private fun recordsFile(c: Context) = java.io.File(c.filesDir, "listen-records.json")

    private fun keptRecords(c: Context): List<TubeAlbum> = runCatching {
        val a = org.json.JSONArray(recordsFile(c).readText())
        (0 until a.length()).map { a.getJSONObject(it) }.map { TubeAlbum(it.getString("url"), it.getString("title"), it.getString("artist"), it.optString("art").ifEmpty { null }) }
    }.getOrDefault(emptyList())

    private fun keepRecords(c: Context, list: List<TubeAlbum>) = runCatching {
        recordsFile(c).writeText(org.json.JSONArray(list.map { org.json.JSONObject().put("url", it.url).put("title", it.title).put("artist", it.artist).put("art", it.art.orEmpty()) }).toString())
    }

    /**
     * An artist's mix: their song at once, and YouTube Music's radio from it behind it once it's read
     * (a second or two; a speaker takes the whole queue, so it waits for it).
     */
    suspend fun mix(hit: Song) {
        if (Casting.on.value != null) return Playback.play(listOf(hit) + withContext(Dispatchers.IO) { YouTubeMusic.related(hit.id) }, 0)
        Playback.play(listOf(hit), 0)
        Playback.follow(hit, withContext(Dispatchers.IO) { YouTubeMusic.related(hit.id) })
    }

    fun greeting(): String = Eggs.greeting() ?: when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
        in 5..11 -> "GOOD MORNING"
        in 12..16 -> "GOOD AFTERNOON"
        in 17..21 -> "GOOD EVENING"
        else -> "LATE NIGHT"
    }
}

/**
 * The listen page, the library's first: something to play the moment ink music opens, whatever
 * the phone holds. The greeting and the cog; then, each once it has something: jump back in (what
 * you played lately), your mixes on youtube music, mixes for you, on repeat, new from your artists,
 * ink radio, the week on indie radio, forgotten favorites, your playlists, your artists and records
 * on youtube music, from artists you love, new on your server, from your records, and radio.
 */
@Composable
fun ListenPage(pages: Pages, pad: PaddingValues, state: LazyListState) {
    val ctx = LocalContext.current
    val launcherTip by InkLauncher.offer.collectAsState()
    if (launcherTip) {
        val visible by remember(state) { androidx.compose.runtime.derivedStateOf {
            state.layoutInfo.visibleItemsInfo.any { it.key == "launcher-tip" }
        } }
        if (visible) DisposableEffect(ctx) {
            InkLauncher.shown(ctx)
            onDispose { InkLauncher.offer.value = false }
        }
    }
    val seeds by Seeds.artists.collectAsState()
    // suggestions from outside your library: what's blocked left out (Blocked), at once as it changes
    val indie = Listen.indie.collectAsState().value.unblocked { it.title to it.artist }
    val records = Listen.records.collectAsState().value.unblocked { it.title to it.artist }
    val newestIds by Listen.newest.collectAsState()
    val radio by Listen.radio.collectAsState()
    val stations by Listen.stations.collectAsState()
    val albums by Library.albums.collectAsState()
    val seed by Order.seed.collectAsState()
    val scope = rememberCoroutineScope()
    LaunchedEffect(seeds.map { it.name }) { Listen.load(ctx); Weekly.load(ctx) }
    LaunchedEffect(Unit) { Picks.start(ctx); Picks.startFriday(); Picks.startElectronic(); Updates.check(ctx) }
    val update by Updates.offer.collectAsState()
    // the computer's offer: newer than what played here, and nothing playing here
    val offer by SyncPhone.theirs.collectAsState()
    val nowHere by Playback.now.collectAsState()
    val putAside by SyncPhone.dismissed.collectAsState()
    val firstHeard by EggsNow.first.collectAsState()
    // The live bar already offers play here. The last sync can still be a song behind.
    val remote by Everywhere.remote.collectAsState()
    val landscape = sideways()
    val continued = offer?.takeUnless {
        it.at <= SyncPhone.playedAt || it.at <= putAside || nowHere?.playing == true ||
            remote?.replacesOffer(it.peer, nowHere, landscape) == true
    }
    val pickedRecordsAll by Picks.records.collectAsState()
    val pickedRecords = pickedRecordsAll.unblocked { it.pick.title to it.pick.artist }
    val pickedSongsAll by Picks.songs.collectAsState()
    val pickedSongs = pickedSongsAll.unblocked { it.pick.title to it.pick.artist }
    val friday by Picks.friday.collectAsState()
    val electronic = Picks.electronic.collectAsState().value.unblocked { it.title to it.artist }
    val freshReleases by Picks.fresh.collectAsState()
    val listened by Listened.now.collectAsState()
    val allSongs by Library.songs.collectAsState()
    val brought by Fresh.brought.collectAsState()
    var knowMeShut by remember { mutableStateOf(java.io.File(ctx.filesDir, "know-me-shut").exists()) }
    val fromYours = remember(pickedRecords, pickedSongs, friday, electronic, freshReleases, listened, allSongs, brought) { Picks.yours(listened, allSongs, brought) }
    // your server's records kept on the phone: with no signal they come first, "no data? no problem"
    val kept by Offline.kept.collectAsState()
    val keptRecords = remember(kept, albums) { albums.filter { a -> a.songs.any { it.id in kept } } }
    val online = remember(kept) { Quality.online(ctx) }
    val episodes by Pods.fresh.collectAsState()
    LaunchedEffect(Unit) { if (!JustYours.on) Pods.refresh(ctx) }
    val heard by androidx.compose.runtime.produceState<List<History.Heard>>(emptyList()) {
        value = withContext(Dispatchers.IO) { History.read(ctx) }
    }
    // what you played lately: a record each (newest first), as songs to play from; then, signed in
    // to youtube music, what you played there (the ones this phone hasn't just said)
    val recent = remember(heard) { heard.asReversed().distinctBy { it.album.ifEmpty { it.id } }.take(10) }
    // youtube's history, none of the blocked (their listens count for nothing)
    val tubeHeardAll by YouTubeAccount.history.collectAsState()
    val blockedNow by Blocked.kept.collectAsState()
    val tubeHeard = remember(tubeHeardAll, blockedNow) { tubeHeardAll.filter { !Blocked.hides(it) } }
    val tubeRecent = remember(tubeHeard, recent) {
        val said = recent.map { it.id }.toSet()
        tubeHeard.filter { it.id !in said }.distinctBy { it.album.ifEmpty { it.id } }.take((16 - recent.size).coerceAtLeast(6))
    }
    val tubeRecords by YouTubeAccount.records.collectAsState()
    val tubeArtists by YouTubeAccount.artists.collectAsState()
    val tubeMixes by YouTubeAccount.mixes.collectAsState()
    // Spotify's home (signed in to it): shown as last read, read again when it's due (SpotifyShelves)
    val spotifyHome by SpotifyHome.sections.collectAsState()
    androidx.compose.runtime.LaunchedEffect(Listen.visit) { SpotifyShelves.refresh(ctx) }
    val fresh = YouTubeAccount.fresh.collectAsState().value.unblocked { it.title to it.artist }
    val tubeLists by YouTubeAccount.playlists.collectAsState()
    val uploads by YouTubeAccount.uploads.collectAsState()
    val liked by YouTubeAccount.liked.collectAsState()
    val lovedIds by Loved.ids.collectAsState()
    val lovedTube by Loved.tube.collectAsState()
    val songs by Library.songs.collectAsState()
    val recentSongs = remember(recent, songs) { recent.mapNotNull { Library.song(it.id) } }
    LaunchedEffect(songs.isNotEmpty()) { Discover.start(ctx, songs) }
    // your taste made again once the library's read (what you keep and love counts)
    LaunchedEffect(songs.isNotEmpty()) { if (songs.isNotEmpty()) Fresh.build(ctx) }
    // a played song as one to play again: the library's, else a YouTube song this run knows (liked, heard there, loved)
    val known = remember(liked, tubeHeard, lovedTube) { (liked + tubeHeard + lovedTube).associateBy { it.id } }
    fun songOf(id: String) = Library.song(id) ?: known[id] ?: YouTubeMusic.known(id)
    // on repeat: what this phone played most these 30 days, twice or more
    val onRepeat = remember(heard, known, songs) {
        val since = System.currentTimeMillis() - 30L * 86_400_000
        heard.filter { it.at > since }.groupingBy { it.id }.eachCount().filter { it.value >= 2 }
            .entries.sortedByDescending { it.value }.mapNotNull { songOf(it.key) }.take(12)
    }
    // forgotten favorites: songs you love or liked, not heard these three months (here or on youtube music),
    // nor loved this last month; a different handful each day
    val forgotten = remember(heard, tubeHeard, liked, lovedIds, lovedTube, songs) {
        val now = System.currentTimeMillis()
        val lately = heard.filter { it.at > now - 90L * 86_400_000 }.map { it.id }.toSet() + tubeHeard.map { it.id }
        (liked + lovedTube + songs.filter { it.id in lovedIds }).distinctBy { it.id }
            .filter { it.id !in lately && (Loved.lovedAt(it) ?: 0L) < now - 30L * 86_400_000 }
            .shuffled(kotlin.random.Random(now / 86_400_000)).take(15)
    }
    val newest = remember(newestIds, albums) { newestIds.mapNotNull { id -> albums.firstOrNull { it.id == id } } }
    val yours = remember(albums, seed) { Order.of(albums, seed) { it.id }.take(12) }
    val mixes = seeds.filter { it.hit != null && !Blocked.artist(it.name) }

    // ---- keeping it fresh (Fresh): your taste, what's new since you were here, three of ten from INK ----
    val taste by Fresh.taste.collectAsState()
    val since by Fresh.since.collectAsState()
    // new from your artists, the ones you've passed over stepping back (said not for you, gone)
    val fromYoursNow = remember(fromYours, taste, blockedNow) {
        fromYours.filter { !taste.refused(it.pick.artist) && !Blocked.hides(it.pick.title, it.pick.artist) && (!Fresh.ready || Fresh.seen.fresh(Fresh.key(it.pick)) > .1) }
            .sortedByDescending { if (Fresh.ready) Fresh.seen.fresh(Fresh.key(it.pick)) else 1.0 }
    }
    // from INK, for you: the critics' and djs' picks not already above, in your order, each saying why
    val forYou = remember(pickedRecords, pickedSongs, electronic, fromYours, taste) {
        val above = fromYours.map { Curation.key(it.pick) }.toSet()
        val all = pickedRecords + pickedSongs + electronic.map { Picks.Shown(it, it.art, listOf(it.from)) }
        Fresh.rank(all.filter { Curation.key(it.pick) !in above }, taste).take(16)
    }
    fun openPick(s: Picks.Shown) = scope.launch {
        val a = if (s.pick.record) Picks.record(s.pick) else null
        a?.let { pages.open(Page.Tube(it)) } ?: Picks.song(s.pick.title, s.pick.artist)?.let { Playback.play(listOf(it), 0) }
    }
    // a record begun lately and left partway (this phone's, three days): to pick up
    val pickUp = remember(heard, albums) {
        val lately = heard.filter { it.at > System.currentTimeMillis() - 3 * 86_400_000L && it.record.isNotEmpty() }
        lately.asReversed().map { it.record }.distinct().firstNotNullOfOrNull { rec ->
            val a = albums.firstOrNull { it.id == rec } ?: return@firstNotNullOfOrNull null
            val got = lately.filter { it.record == rec }.map { it.id }.distinct().size
            a.takeIf { it.songs.size >= 4 && got in 1 until (it.songs.size * 6 / 10) }
        }
    }
    val sinceLines = remember(fromYoursNow, forYou, newest, episodes, pickUp, since) {
        if (!Fresh.ready) return@remember emptyList<NewLine>()
        fun new(key: String) = Fresh.seen.first(key).let { it == null || (since != null && it > since!!) }
        val out = ArrayList<NewLine>()
        pickUp?.let { a -> if (Fresh.seen.fresh("pickup:${a.id}") > .3) out += NewLine("pickup:${a.id}", a.title, "${a.artist.lowercase()}, left partway") { pages.open(Page.Record(a.id)) } }
        fromYoursNow.filter { new(Fresh.key(it.pick)) }.take(2).forEach { y ->
            out += NewLine(Fresh.key(y.pick), y.pick.title, "${y.pick.artist.lowercase()}, new") { openPick(y) }
        }
        forYou.firstOrNull { !it.stretch && new(Fresh.key(it.item.pick)) }?.let { p ->
            out += NewLine(Fresh.key(p.item.pick), p.item.pick.title, p.item.pick.artist.lowercase() + (Fresh.reason(p.item, false, taste)?.let { ", $it" } ?: "")) { openPick(p.item) }
        }
        newest.filter { new("server:${it.id}") }.let { n -> n.firstOrNull()?.let { a ->
            out += NewLine("server:${a.id}", a.title, if (n.size > 1) "${a.artist.lowercase()}, on your server, and ${n.size - 1} more" else "${a.artist.lowercase()}, on your server") { pages.open(Page.Record(a.id)) }
            n.drop(1).forEach { Fresh.seen.shown("server:${it.id}") }
        } }
        episodes.filter { new("ep:${it.id}") }.let { n -> n.firstOrNull()?.let { e ->
            out += NewLine("ep:${e.id}", e.title, if (n.size > 1) "${e.album.lowercase()}, and ${n.size - 1} more episodes" else "${e.album.lowercase()}, new episode") { Playback.play(listOf(e), 0) }
            n.drop(1).forEach { Fresh.seen.shown("ep:${it.id}") }
        } }
        out.take(4)
    }
    // the shelves' order for this visit (held: a shelf doesn't move under your thumb)
    val moment = remember(Listen.visit) { Fresh.order(LISTEN_SHELVES) }
    // yours over it: the pinned first, the hidden gone (#38)
    val pins by ShelfChoices.pinned.collectAsState()
    val gone by ShelfChoices.hidden.collectAsState()
    val order = remember(moment, pins, gone) { ShelfChoices.arrange(moment, pins, gone) }
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    var allShelves by remember { mutableStateOf(false) }
    // one of each on the page (Unique): the shelves in the order shown, each a record only once, the higher shelf
    // keeping it; on a shelf, an artist never twice in a row
    val one = remember(order, fromYoursNow, forYou, recentSongs, tubeRecent, onRepeat, forgotten, indie, records, tubeRecords, newest, yours, fresh, uploads) {
        val taken = HashSet<String>()
        val m = HashMap<String, List<Any?>>()
        for (k in order) when (k) {
            "fromYours" -> m[k] = Unique.shelf(fromYoursNow, taken, { Unique.of(it) }, perArtist = true) { it.pick.artist }
            "forYou" -> m[k] = Unique.shelf(forYou, taken, { Unique.of(it.item) }, perArtist = true) { it.item.pick.artist }
            "jumpBack" -> { m[k] = Unique.shelf(recentSongs, taken, { Unique.of(it) }) { it.artist }; m["jumpBackTube"] = Unique.shelf(tubeRecent, taken, { Unique.of(it) }) { it.artist } }
            "onRepeat" -> m[k] = Unique.shelf(onRepeat, taken, { Unique.of(it) }) { it.artist }
            "forgotten" -> m[k] = Unique.shelf(forgotten, taken, { Unique.of(it) }) { it.artist }
            "indie" -> m[k] = Unique.shelf(indie, taken, { e -> e.song?.let { Unique.of(it) } ?: Unique.record(null, e.artist, e.title) }) { it.artist }
            "uploads" -> m[k] = Unique.shelf(uploads, taken, { Unique.of(it) }) { it.artist }
            "fresh" -> m[k] = Unique.shelf(fresh, taken, { Unique.of(it) }) { it.artist }
            "tubeRecords" -> m[k] = Unique.shelf(tubeRecords, taken, { Unique.of(it) }) { it.artist }
            "records" -> m[k] = Unique.shelf(records, taken, { Unique.of(it) }) { it.artist }
            "newest" -> m[k] = Unique.shelf(newest, taken, { Unique.of(it) }) { it.artist }
            "yours" -> m[k] = Unique.shelf(yours, taken, { Unique.of(it) }) { it.artist }
        }
        m
    }
    @Suppress("UNCHECKED_CAST") fun <T> one(k: String): List<T> = (one[k] ?: emptyList<Any?>()) as List<T>
    val uFromYours = one<Picks.Shown>("fromYours"); val uForYou = one<ForYou.Placed<Picks.Shown>>("forYou")
    val uRecent = one<Song>("jumpBack"); val uTubeRecent = one<Song>("jumpBackTube")
    val uOnRepeat = one<Song>("onRepeat"); val uForgotten = one<Song>("forgotten"); val uIndie = one<IndieChart.Entry>("indie")
    val uUploads = one<Song>("uploads"); val uFresh = one<TubeAlbum>("fresh"); val uTubeRecords = one<TubeAlbum>("tubeRecords")
    val uRecords = one<TubeAlbum>("records"); val uNewest = one<Album>("newest"); val uYours = one<Album>("yours")
    val sections = LinkedHashMap<String, @Composable () -> Unit>()
    // their new music videos (MusicVideos, the full build's), once some are found
    val videosAll by MusicVideos.clips.collectAsState()
    val videos = videosAll.unblocked { it.title to it.artist }
    LaunchedEffect(Unit) { MusicVideos.start(ctx) }
    val songsOnly by SongsOnly.on.collectAsState()
    if (videos.isNotEmpty() && !songsOnly) sections["videos"] = { NewVideosShelf(videos, pages) }
    // monday finds and friday drops: your two weekly lists from Spotify, in ink's words (Finds), each till the next
    val finds by Finds.weeks.collectAsState()
    finds[Finds.Kind.MONDAY]?.let { w -> sections["monday"] = { FindsShelf(Finds.Kind.MONDAY, w) } }
    finds[Finds.Kind.FRIDAY]?.let { w -> sections["friday"] = { FindsShelf(Finds.Kind.FRIDAY, w) } }
    // live DJ sets from four channels that film them (LiveSets, the full build's)
    LaunchedEffect(Unit) { LiveSets.start(ctx) }
    // new from your artists: out this week or picked lately, by artists you play (where ink weekly was: it's INK's cover now)
    if (uFromYours.isNotEmpty()) sections["fromYours"] = {
        Heading("new from your artists")
        Carousel(uFromYours) { s ->
            val art by androidx.compose.runtime.produceState(s.art, s) { value = Picks.artOf(s, s.pick.record) }
            PickTile(remember(s, art) { s.copy(pick = s.pick.copy(art = art), art = art) }, pages)
        }
    }
    // three of every ten from INK: the critics' and djs' picks, near your taste first, a stretch now and then
    if (uForYou.isNotEmpty()) sections["forYou"] = {
        Heading("picked for you", "by critics and djs")
        Carousel(uForYou) { p ->
            val s = p.item
            val art by androidx.compose.runtime.produceState(s.art, s) { value = Picks.artOf(s, s.pick.record) }
            PickTile(remember(s, art) { s.copy(pick = s.pick.copy(art = art), art = art) }, pages, Fresh.reason(s, p.stretch, taste), near = !p.stretch)
        }
    }
    // dialed in: the nine you go back to at this hour, a shelf the moment moves like the rest (2026-11-25, Bronson: it was
    // pinned on top, a second "tap to play yours" under FREQUENCY)
    if (!Device.tv) sections["dialedIn"] = { Column(Modifier.padding(bottom = 10.dp)) { DialedInSheet(heard, ::songOf, pages) } }
    // made from your listening (Discover): fresh finds, deep cuts and the rest
    sections["madeForYou"] = { MadeForYouShelf() }
    if (uRecent.isNotEmpty() || uTubeRecent.isNotEmpty()) sections["jumpBack"] = {
        Label("jump back in")
        LazyRow(Modifier.tvShelf(), state = tvRowState(), contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            // the library's songs only, found first: one skipped inside the row left its gap, pushing the row right
            items(uRecent) { s ->
                Tile(s, s.album.ifEmpty { s.title }, s.artist) {
                    val record = albums.firstOrNull { it.id == s.albumId }
                    if (record != null) pages.open(Page.Record(record.id)) else Playback.play(listOf(s), 0)
                }
            }
            // youtube music's: played from there on, back through what you played before it
            itemsIndexed(uTubeRecent) { i, s -> Tile(s, s.title, s.artist) { Playback.play(uTubeRecent, i) } }
        }
        Spacer(Modifier.height(10.dp))
    }
    if (online && keptRecords.isNotEmpty()) sections["kept"] = { KeptShelf(keptRecords, "kept on this ${Device.word}", pages) }
    // the shows you follow, their newest episodes not yet heard through: a tap plays from where you stopped
    if (episodes.isNotEmpty()) sections["episodes"] = {
        Label("new episodes")
        LazyRow(Modifier.tvShelf(), state = tvRowState(), contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            items(episodes.take(10), key = { it.id }) { e -> Tile(e, e.title, e.album) { Playback.play(listOf(e), 0) } }
        }
        Spacer(Modifier.height(10.dp))
    }
    // youtube music's own mixes for you (signed in): supermix, discover, new release, replay
    if (tubeMixes.isNotEmpty()) sections["tubeMixes"] = {
        Label("your mixes on youtube music")
        Carousel(tubeMixes) { l -> MixTile(l) { pages.open(Page.TubeList(l)) } }
    }
    if (spotifyHome.isNotEmpty()) sections["spotify"] = { SpotifyShelvesShown(SpotifyHome.shelves(spotifyHome)) { pages.open(it) } }
    // your own playlists on Spotify (liked songs first), once signed in and read (2026-12-04)
    val spotifyMine by SpotifyShelves.mine.collectAsState()
    if (spotifyMine.isNotEmpty()) sections["spotifyMine"] = { SpotifyMineShelf(spotifyMine) { pages.open(it) } }
    if (mixes.isNotEmpty()) sections["mixes"] = {
        Label("mixes for you")
        Carousel(mixes) { a -> Tile(a.hit, a.name, "mix", face = a.face, dither = true) { scope.launch { Listen.mix(a.hit!!) } } }
    }
    // your own music at a tempo, from INK (2026-11-12): made from yours, so it's listen's
    if (!Device.tv) sections["yourMix"] = { YourMix() }
    // (NTS's mixtapes moved to INK, 2026-12-04: they're the world's, not yours: NtsShelf)
    sections["because"] = { BecauseYouLovedShelf() }
    sections["newToYou"] = { NewToYouShelf(pages) }
    if (uOnRepeat.size >= 3) sections["onRepeat"] = {
        Label("on repeat")
        ShelfIndexed(uOnRepeat) { i, s -> Tile(s, s.title, s.artist) { Playback.play(uOnRepeat, i) } }
    }
    // what your youtube music artists put out this year, newest first (none, no row)
    if (uFresh.isNotEmpty()) sections["fresh"] = {
        Label("new from your artists on youtube music")
        Carousel(uFresh) { a -> TubeTile(a, Modifier.fillMaxWidth()) { pages.open(Page.Tube(a)) } }
    }
    if (uForgotten.size >= 4) sections["forgotten"] = {
        Label("forgotten favorites")
        ShelfIndexed(uForgotten) { i, s -> Tile(s, s.title, s.artist) { Playback.play(uForgotten, i) } }
    }
    // the songs you've uploaded to youtube music yourself (they play signed in)
    if (uUploads.isNotEmpty()) sections["uploads"] = {
        Label("your uploads on youtube music")
        ShelfIndexed(uUploads) { i, s -> Tile(s, s.title, s.artist) { Playback.play(uUploads, i) } }
    }
    if (tubeLists.isNotEmpty()) sections["tubeLists"] = {
        Label("your playlists")
        Shelf(tubeLists) { l -> Tile(null, l.name, "playlist", face = l.art, dither = true, held = { Held.list(tubeListHeld(l, pages, hide = false)) }) { pages.open(Page.TubeList(l)) } }
    }
    if (tubeArtists.isNotEmpty()) sections["tubeArtists"] = {
        Label("your artists on youtube music")
        Shelf(tubeArtists) { a -> Tile(null, a.name, "artist", face = a.face, lookup = true, held = { Held.artist(a.name, a.face?.let { faceSong(a.name, it) }) }) { pages.open(Page.TubeArtist(a)) } }
    }
    if (uTubeRecords.isNotEmpty()) sections["tubeRecords"] = {
        Label("your records on youtube music")
        Shelf(uTubeRecords) { a -> TubeTile(a, Modifier.width(140.dp)) { pages.open(Page.Tube(a)) } }
    }
    if (uRecords.isNotEmpty()) sections["records"] = {
        Label("from artists you love")
        Shelf(uRecords) { a -> TubeTile(a, Modifier.width(140.dp)) { pages.open(Page.Tube(a)) } }
    }
    if (uNewest.isNotEmpty()) sections["newest"] = {
        Label("new on your server")
        Shelf(uNewest) { a -> RecordTile(a, Modifier.width(140.dp)) { pages.open(Page.Record(a.id)) } }
    }
    if (uYours.isNotEmpty()) sections["yours"] = {
        Label("from your records")
        Shelf(uYours) { a -> RecordTile(a, Modifier.width(140.dp)) { pages.open(Page.Record(a.id)) } }
    }

    // the shelves arrive in turn once, as ink music opens (a tab, not a page: its own time, kept for the run)
    if (Listen.shownAt == 0L) Listen.shownAt = android.os.SystemClock.uptimeMillis()
    androidx.compose.runtime.CompositionLocalProvider(LocalOpened provides Listen.shownAt) {
    val inkDoor = MenuStyle.bottom.collectAsState().value && !Device.tv && !JustYours.on && "ink" !in Places.hidden.collectAsState().value
    LazyColumn(state = state, contentPadding = PaddingValues(top = pad.calculateTopPadding(), bottom = pad.calculateBottomPadding())) {
        item { Column(Modifier.cascade(0)) {
            Row(Modifier.padding(horizontal = 20.dp).padding(top = 6.dp, bottom = 10.dp), verticalAlignment = Alignment.Top) {
                // the greeting shrinks toward the corner as the page is pulled up, its date going first (2026-12-04)
                val less by Moves.less.collectAsState()
                val gone = if (less || state.firstVisibleItemIndex > 0) 1f else (state.firstVisibleItemScrollOffset / 360f).coerceIn(0f, 1f)
                Column(Modifier.weight(1f).graphicsLayer { scaleX = 1f - .4f * gone; scaleY = 1f - .4f * gone; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0f) }) {
                    BasicText(Listen.greeting(), style = headline(40.sp), maxLines = 2)
                    BasicText(java.text.SimpleDateFormat("EEEE d MMMM", java.util.Locale.getDefault()).format(java.util.Date()).lowercase(),
                        style = pixel(12.sp, Ink.mid), modifier = Modifier.padding(top = 6.dp).graphicsLayer { alpha = 1f - (gone * 2.5f).coerceAtMost(1f) })
                    // private listening on: said here, so it isn't left on unawares
                    if (Private.on(ctx)) BasicText("private listening: nothing kept", style = pixel(12.sp), modifier = Modifier.padding(top = 4.dp))
                }
                if (!inkDoor) Cog { pages.open(Page.Settings) }
            }
        }}
        // six tiles, the same size, right under the greeting (the redesign, 2026-12-04; they were three ways in below)
        if (!Device.tv && !JustYours.on) item(key = "doors") { Column(Modifier.cascade(1)) { Shortcuts(pages) } }
        if (launcherTip && !Device.tv && !JustYours.on) item(key = "launcher-tip") {
            LauncherTip()
        }
        if (inkDoor) item(key = "ink-door") { Column(Modifier.cascade(1)) { InkDoor(pages) } }
        // a newer ink music (the full build: GitHub's), first after the greeting
        update?.let { u -> item(key = "update") { Column(Modifier.cascade(1)) { UpdateCard(u) } } }
        // a year in (or two...): your first song here, on the day (an easter egg)
        firstHeard?.takeIf { Eggs.anniversary(it.at) > 0 }?.let { f -> item(key = "anniversary") { Column(Modifier.cascade(1)) { Anniversary(f) } } }
        // what the computer was playing, to carry on with here (Sync)
        continued?.let { o -> item(key = "continue") { Column(Modifier.cascade(1)) { ContinueHere(o) } } }
        if (!online && keptRecords.isNotEmpty()) item { Column(Modifier.cascade(1)) { KeptShelf(keptRecords, "no data? no problem", pages) }}
        // what's new since you were here, a line each (Fresh)
        // knowing nothing of you yet (little played here, nothing brought in, no artists picked): your listening on
        // Last.fm or ListenBrainz asked for, as the computer's listen does (2026-11-11); "not now" puts it away
        if (YouTubeMusic.available && LastFm.available && brought.isEmpty() && heard.size < 40 && !knowMeShut)
            item(key = "know-me") { Column(Modifier.cascade(1).padding(horizontal = 20.dp).padding(bottom = 14.dp)) { KnowMeCard { knowMeShut = true } } }
        if (sinceLines.isNotEmpty()) item(key = "since") { Column(Modifier.cascade(1).moving(this)) { SinceYouWereHere(since, sinceLines) } }
        // your frequency: one endless station made from you, steered as it plays (#16)
        if (!Device.tv) item(key = "frequency") { Column(Modifier.cascade(1)) { FrequencyCard() } }
        // three ways in, small: charts, new releases, moods & genres (2026-11-17, Bronson)
        // the shelves, in the moment's order (Fresh.order): each shown, and its taps counted, so the unopened sink
        // four shelves, the rest behind "more shelves" (the redesign, 2026-12-04: fewer on the page at first)
        val shelves = order.filter { k -> (!JustYours.on || k in JUST_YOURS_SHELVES) && sections[k] != null }
        shelves.forEachIndexed { i, k ->
            if (i >= 4 && !allShelves) return@forEachIndexed
            val body = sections[k] ?: return@forEachIndexed
            item(key = k) { Column(Modifier.cascade(2 + i).moving(this).shelf(k, if (Device.tv) null else ({ haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress); Held.shelf(k) }))) { ShelfShown(k); body() } }
        }
        if (shelves.size > 4 && !allShelves) item(key = "more-shelves") {
            Pill("MORE SHELVES", Modifier.padding(horizontal = 20.dp, vertical = 10.dp)) { allShelves = true }
        }
    }
    }
}

/**
 * A kind of radio: no cover, so a word, as ink does where a word works: the genre big in the
 * pixel face on black in a hairline frame, and a little equaliser of pixels that moves while it plays.
 */
@Composable
internal fun RadioTile(word: String, on: Boolean, moving: Boolean, said: String? = null, onClick: () -> Unit) {
    Column(Modifier.width(140.dp).clickable(remember { MutableInteractionSource() }, indication = null, onClick = felt(then = onClick))) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f).background(Ink.black).border(1.dp, if (on) Ink.mid else Ink.line)) {
            BasicText(word, style = pixel(fit(word), if (on) Ink.ink else Ink.mid), maxLines = 4,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.align(Alignment.TopStart).padding(14.dp))
            Bars(on && moving, if (on) Ink.ink else Ink.dim, Modifier.align(Alignment.BottomStart).padding(14.dp))
        }
        Spacer(Modifier.height(8.dp))
        BasicText(word.head(), style = headline(15.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
        BasicText(if (on) "on now" else said ?: "stations", style = pixel(12.sp, Ink.mid), maxLines = 1)
    }
}

/** A station as a tile: its sleeve (framed, its rings moving while it plays), its name, where or what's on. */
@Composable
internal fun StationTile(station: Song, on: Boolean, moving: Boolean, said: String, onClick: () -> Unit) {
    // held: play, keep or let go (Held)
    val tv = onTv()
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    Column(Modifier.width(140.dp).combinedClickable(remember { MutableInteractionSource() }, indication = null, hapticFeedbackEnabled = false,
        onLongClick = { if (!tv) { haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress); Held.station(station, said) } },
        onClick = felt(then = onClick))) {
        StationCover(station, Modifier.fillMaxWidth().aspectRatio(1f), moving = on && moving)
        Spacer(Modifier.height(8.dp))
        BasicText(station.title.head(), style = headline(15.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
        BasicText(said.lowercase(), style = pixel(12.sp, if (on) Ink.ink else Ink.mid), maxLines = 1)
    }
}

/**
 * A tile's word as big as fits its 112 dp across (a Silkscreen letter is about 0.55 of its size
 * wide), 26 sp at most: "classical" and "electronic" broke mid-word at 26. A station's long name wraps.
 */
private fun fit(word: String) = (112f / (word.substringBefore(' ').length * .55f)).coerceIn(16f, 26f).sp

/** Seven bars of pixels, still at rest, rising and falling while the radio plays. */
@Composable
internal fun Bars(moving: Boolean, colour: androidx.compose.ui.graphics.Color, modifier: Modifier) {
    val rest = listOf(2, 4, 3, 5, 2, 4, 3)
    val t = rememberInfiniteTransition(label = "bars")
    val beat by t.animateFloat(0f, 1f, infiniteRepeatable(tween(900, easing = LinearEasing)), label = "beat")
    Row(modifier.height(30.dp), horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.Bottom) {
        rest.forEachIndexed { i, r ->
            val h = if (!moving) r else 1 + ((kotlin.math.sin((beat * 2 + i * .37f) * kotlin.math.PI * 2).toFloat() + 1f) * 2.5f).toInt()
            // round dots in DOT MATRIX, ink's pixels otherwise
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) { repeat(h) { Box(if (Hand.dots) Modifier.size(4.dp).background(colour, androidx.compose.foundation.shape.CircleShape) else Modifier.size(5.dp, 3.dp).background(colour)) } }
        }
    }
}

/**
 * ink radio, all of it: each station's name, the line on it, its city and kind; a tap plays from
 * there (next is the next station).
 */
@Composable
fun InkRadioPage(pages: Pages) {
    val ctx = LocalContext.current
    val all = remember { Stations.curated(ctx) }
    val now by Playback.now.collectAsState()
    val list = pageList()
    FrostedPage(onClose = { pages.close() }) { frost, top -> LazyColumn(
        state = list,
        modifier = Modifier.fillMaxSize().frostSource(frost).windowInsetsPadding(bars.only(WindowInsetsSides.Horizontal)),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = top + 14.dp, bottom = LocalFoot.current + 24.dp),
    ) {
        item {
            BasicText("INK RADIO", style = headline(44.sp))
            Spacer(Modifier.height(8.dp))
            BasicText("${all.size} stations chosen by hand: independent, listener-powered and community radio, from seattle to tbilisi",
                style = pixel(12.sp, Ink.mid))
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Act("Play", filled = true, first = true) { Playback.play(all.map { it.song }, 0) }
                Act("Shuffle") { Playback.play(all.map { it.song }.shuffled(), 0) }
            }
            Spacer(Modifier.height(14.dp))
        }
        itemsIndexed(all, key = { _, st -> st.song.id }) { i, st ->
            val on = now?.song?.id == st.song.id
            Column(Modifier.fillMaxWidth().clickable(remember { MutableInteractionSource() }, indication = null,
                onClick = felt { Playback.play(all.map { it.song }, i) }).padding(vertical = 10.dp)) {
                BasicText(st.song.title.head(), style = headline(22.sp, if (on || now == null) Ink.ink else Ink.mid), maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (st.line.isNotEmpty()) BasicText(st.line, style = pixel(12.sp, Ink.mid), modifier = Modifier.padding(top = 3.dp))
                BasicText(if (on) "on now" else listOf(st.city, st.genre).filter { it.isNotEmpty() }.joinToString("   "),
                    style = pixel(12.sp, if (on) Ink.ink else Ink.mid), modifier = Modifier.padding(top = 3.dp))
            }
        }
    } }
}

/** A shelf: a row of tiles, sliding sideways, the page's margins at its ends. */
@Composable
internal fun <T> Shelf(items: List<T>, tile: @Composable (T) -> Unit) {
    LazyRow(Modifier.tvShelf(), state = tvRowState(), contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        items(items) { tile(it) }
    }
    Spacer(Modifier.height(10.dp))
}

/** A tile's width while it's a card in a [Carousel] (else its own, 140 dp). */
internal val LocalCardWidth = androidx.compose.runtime.compositionLocalOf<androidx.compose.ui.unit.Dp?> { null }

/**
 * A shelf with one in focus at a time (2026-12-09, Bronson, after YouTube Music's): the cards swipe and snap, the one in focus
 * whole at the heading's edge, the next peeking beside it, dimmer (selection is brightness); a dot a card (a few, mapped, past twelve)
 * under them. A TV keeps its row.
 */
@Composable
internal fun <T> Carousel(items: List<T>, tile: @Composable (T) -> Unit) {
    if (onTv()) return Shelf(items, tile)
    val screen = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.dp
    val card = (screen - 120.dp).coerceIn(170.dp, 280.dp)
    val state = androidx.compose.foundation.pager.rememberPagerState { items.size }
    androidx.compose.foundation.pager.HorizontalPager(state, contentPadding = PaddingValues(horizontal = 20.dp),
        pageSpacing = 14.dp, pageSize = androidx.compose.foundation.pager.PageSize.Fixed(card), beyondViewportPageCount = 1) { page ->
        // how far this card is from the middle, 0 (in it) to 1 (a card away or more)
        val away = ((state.currentPage - page) + state.currentPageOffsetFraction).let { if (it < 0) -it else it }.coerceAtMost(1f)
        androidx.compose.runtime.CompositionLocalProvider(LocalCardWidth provides card) {
            Box(Modifier.graphicsLayer { alpha = 1f - .45f * away; val k = 1f - .06f * away; scaleX = k; scaleY = k }) { tile(items[page]) }
        }
    }
    val view = androidx.compose.ui.platform.LocalView.current
    LaunchedEffect(state) { androidx.compose.runtime.snapshotFlow { state.settledPage }.collect { view.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK) } }
    val dots = items.size.coerceAtMost(12)
    if (dots > 1) Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.Center) {
        val lit = if (items.size <= 12) state.currentPage else state.currentPage * dots / items.size
        for (i in 0 until dots) Box(Modifier.padding(horizontal = 4.dp).size(5.dp).clip(Ink.shape(50))
            .background(if (i == lit) Ink.ink else Ink.line))
    }
    Spacer(Modifier.height(10.dp))
}

@Composable
internal fun <T> ShelfIndexed(items: List<T>, tile: @Composable (Int, T) -> Unit) {
    LazyRow(Modifier.tvShelf(), state = tvRowState(), contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        itemsIndexed(items) { i, it -> tile(i, it) }
    }
    Spacer(Modifier.height(10.dp))
}

/** Your server's records kept on the phone, as covers: each opens its page (and plays from the phone). */
@Composable
private fun KeptShelf(records: List<Album>, label: String, pages: Pages) {
    Label(label)
    LazyRow(Modifier.tvShelf(), state = tvRowState(), contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        items(records, key = { it.id }) { a -> RecordTile(a, Modifier.width(140.dp)) { pages.open(Page.Record(a.id)) } }
    }
    Spacer(Modifier.height(10.dp))
}

/** A year of ink music (or more), on the day: the first song you played here, to play again. */
@Composable
private fun Anniversary(f: History.Heard) {
    val years = Eggs.anniversary(f.at)
    val song = remember(f) { Library.song(f.id) ?: Library.songs.value.firstOrNull { it.title.equals(f.title, true) && it.artist.equals(f.artist, true) } }
    val day = remember(f) { java.text.SimpleDateFormat("d MMMM yyyy", java.util.Locale.ENGLISH).format(java.util.Date(f.at)).lowercase() }
    Heading(if (years == 1) "a year of ink music" else "$years years of ink music", "the first song you played here, $day")
    Row(Modifier.padding(horizontal = 20.dp).padding(bottom = 18.dp), verticalAlignment = Alignment.CenterVertically) {
        CoverOf(song, f.album.ifEmpty { f.title }, Modifier.size(80.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            BasicText(f.title.head(), style = headline(22.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
            BasicText(f.artist.lowercase(), style = pixel(12.sp, Ink.mid))
            song?.let { s -> Word("PLAY IT AGAIN", headline(14.sp), Modifier.padding(top = 4.dp), touch = 8.dp) { Playback.play(listOf(s), 0) } }
        }
    }
}

/** What the computer was playing: its cover, "on <computer>", the song; continue here (where it was), or not now. */
@Composable
private fun ContinueHere(o: SyncPhone.Offer) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 18.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(64.dp).clickable(remember { MutableInteractionSource() }, indication = null, onClick = felt { SyncPhone.take(o) })) {
            CoverOf(o.song, o.song.album.ifEmpty { o.song.title }, Modifier.fillMaxSize())
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            BasicText((if (o.playing) "playing on " else "on ") + o.from, style = pixel(12.sp, Ink.mid), maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicText(o.song.title.head(), style = headline(18.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill("CONTINUE HERE", filled = true) { SyncPhone.take(o) }
                Chip("not now", false, act = true) { SyncPhone.dismissed.value = o.at }
            }
        }
    }
}

/**
 * One of YouTube Music's mixes (2026-11-17, Bronson's pick of four mocked): its lead artist's photo in black and white with
 * grain ([Mono]), the mix's own mark big at its top left (its number as YouTube numbers it, SUPER, DISCOVER...:
 * [TubeMixes.mark]) and its name along its foot, the artists under it. Ink's own mixes stay in the dither: dither says
 * ink's, black and white says a photo.
 */
@Composable
private fun MixTile(l: TubeList, onClick: () -> Unit) {
    // the photo of the first artist it names who has one, from their page (kept); none (yet), black under the words:
    // never the mix's own picture, YouTube's lettering on it (2026-11-17, Bronson: YouTube's own lettering showed
    // through under ink's). Each artist read once, in turn, till one has a photo (only the first was tried: a mix led
    // by someone with none stayed black, 2026-11-27)
    val face by androidx.compose.runtime.produceState<Song?>(null, l) {
        for (who in TubeMixes.leads(l.said).take(5)) {
            val info = runCatching { kotlinx.coroutines.withTimeoutOrNull(10_000) { YouTubeAccount.artist(who).firstOrNull { it != null } } }.getOrNull()
            // (an artist with no page ends with nothing: none, and on to the next; it threw and took the app down, 2026-11-27)
            info?.photo?.let { value = photoSong(who, it); return@produceState }
        }
    }
    val mark = remember(l) { TubeMixes.mark(l.name, l.art) }
    Column(Modifier.width(LocalCardWidth.current ?: 140.dp).clickable(remember { MutableInteractionSource() }, indication = null, onClick = felt(then = onClick))) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f).soft().background(Ink.black)) {
            // the lighter grain: just a trace of it (it was film heavy)
            face?.let { Mono(it, Modifier.fillMaxSize(), grain = Grain.tile) }
            BasicText(mark, style = headline(when { mark.length <= 2 -> 56.sp; mark.length <= 5 -> 30.sp; mark.length <= 7 -> 22.sp; else -> 18.sp }),
                modifier = Modifier.padding(start = 8.dp, top = 6.dp))
            BasicText(l.name.head(), style = headline(14.sp), maxLines = 3, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(androidx.compose.ui.Alignment.BottomStart).padding(8.dp))
        }
        Spacer(Modifier.height(8.dp))
        BasicText(l.said.ifEmpty { "mix" }.lowercase(), style = pixel(12.sp, Ink.mid), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** A tile: a cover (or an artist's photo), a name big, a word small; numbered on a chart. */
@Composable
internal fun Tile(song: Song?, name: String, said: String, face: String? = null, number: Int? = null, dither: Boolean = false,
                  held: (() -> Unit)? = null, lookup: Boolean = false,
                  /** A cover drawn here in place of one found (liked songs: no picture on Spotify). */ plate: (@Composable (Modifier) -> Unit)? = null, onClick: () -> Unit) {
    // an artist with no face given (`lookup`): their photo read from their page as it's needed, not a name on a plate for good
    val found by androidx.compose.runtime.produceState<String?>(null, name, face, lookup) {
        if (lookup && face == null && song == null) YouTubeAccount.artist(name).collect { p -> p?.photo?.let { value = it } }
    }
    // the whole song, not its id: one whose cover arrives later keeps its id (INK's club tracks stayed gray, found)
    val shown = remember(song, face, found) { (face ?: found)?.let { faceSong(name, it) } ?: song }
    // held: a song's or an artist's options from the foot (Held); a station, nothing
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val tv = onTv()
    // held as asked (an artist's face), else a song's own (not a mix's or a list's face, not a station)
    val hold = held ?: song?.takeIf { face == null && !it.station }?.let { s -> { Held.song(s) } }
    Column(Modifier.width(LocalCardWidth.current ?: 140.dp).pressScale().warmOnRest(song).combinedClickable(remember { MutableInteractionSource() }, indication = null, hapticFeedbackEnabled = false,
        onLongClick = if (hold != null && !tv) ({ haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress); hold() }) else null,
        onClick = felt(then = onClick))) {
        // a mix or a playlist: its picture in the dither (YouTube's lettering on it made ink's)
        if (plate != null) plate(Modifier.fillMaxWidth().aspectRatio(1f).soft())
        else if (dither && shown?.art != null) Covered(shown, Modifier.fillMaxWidth().aspectRatio(1f), px = 400)
        else CoverOf(shown, name, Modifier.fillMaxWidth().aspectRatio(1f), px = TILE_PX)
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.Top) {
            number?.let { BasicText("$it", style = pixel(12.sp, Ink.mid), modifier = Modifier.width(26.dp).padding(top = 2.dp)) }
            UnderCover(name, said, pixel(12.sp, Ink.mid))
        }
    }
}

/** An artist's photo as a song-shaped face, so it loads and is kept as covers are. */
fun faceSong(name: String, face: String, photo: Boolean = false) = Song(
    id = (if (photo) "yphoto:" else "yface:") + name, uri = android.net.Uri.EMPTY, title = name, artist = name, album = name,
    albumId = (if (photo) "photo:" else "face:") + name,
    albumArtist = name, duration = 0, disc = 1, track = 0, year = 0, art = face,
)


/**
 * Listen on a TV (2026-11-10, light for slow boxes, after Prism's TV): a greeting, then five rows of covers all one size,
 * asked for at that size: jump back in, new from your artists, live DJ sets, ink radio and your records. No shelves
 * coming and going by the hour, no moving covers, nothing animating while it scrolls.
 */
@Composable
fun TvListenPage(pages: Pages, state: LazyListState, onPlayer: () -> Unit = {}) {
    val ctx = LocalContext.current
    val albums by Library.albums.collectAsState()
    val seed by Order.seed.collectAsState()
    val heard by androidx.compose.runtime.produceState<List<History.Heard>>(emptyList()) {
        value = withContext(Dispatchers.IO) { History.read(ctx) }
    }
    val recent = remember(heard) { heard.asReversed().distinctBy { it.album.ifEmpty { it.id } }.take(12).mapNotNull { Library.song(it.id) } }
    // youtube's history, none of the blocked (their listens count for nothing)
    val tubeHeardAll by YouTubeAccount.history.collectAsState()
    val blockedNow by Blocked.kept.collectAsState()
    val tubeHeard = remember(tubeHeardAll, blockedNow) { tubeHeardAll.filter { !Blocked.hides(it) } }
    val tubeRecent = remember(tubeHeard, recent) { val said = recent.map { it.id }.toSet(); tubeHeard.filter { it.id !in said }.distinctBy { it.album.ifEmpty { it.id } }.take(10) }
    val listened by Listened.now.collectAsState()
    val allSongs by Library.songs.collectAsState()
    val pickedRecordsAll by Picks.records.collectAsState()
    val pickedRecords = pickedRecordsAll.unblocked { it.pick.title to it.pick.artist }
    val broughtIn by Fresh.brought.collectAsState()
    val freshReleases by Picks.fresh.collectAsState()
    val fromYours = remember(pickedRecords, freshReleases, listened, allSongs, broughtIn) { Picks.yours(listened, allSongs, broughtIn) }.unblocked { it.pick.title to it.pick.artist }
    LaunchedEffect(Unit) { LiveSets.start(ctx) }
    // both live shelves shuffled each time the page is shown (the sets read newest first, the sessions one of each artist)
    val setsAll by LiveSets.clips.collectAsState()
    val sets = remember(setsAll) { setsAll.shuffled() }
    val sessionsAll by LiveSessions.all.collectAsState()
    LaunchedEffect(Unit) { LiveSessions.start(ctx) }
    val sessionsOpen = sessionsAll.unblocked { "" to it.artist }
    val sessionClips = remember(sessionsOpen) {
        sessionsOpen.distinctBy { it.artist.lowercase() }.shuffled().take(24)
            .map { MusicVideos.Clip(it.id, if (it.what == "full session") "live" else it.what, it.artist, it.at) to it.says }
    }
    val yours = remember(albums, seed) { Order.of(albums, seed) { it.id }.take(16) }
    val now by Playback.now.collectAsState()
    @Composable
    fun Row(title: String, line: String = "", content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit) {
        Column(Modifier.padding(bottom = 26.dp)) {
            BasicText(title.head(), style = headline(20.sp), modifier = Modifier.padding(start = 20.dp))
            BasicText(line, style = pixel(12.sp, Ink.mid), modifier = Modifier.padding(start = 20.dp, top = 3.dp, bottom = 10.dp))
            // nothing drawn in the row's leading 12 dp (2026-12-05: as the row glides, the cover before the lit one showed there,
            // a sliver at its left); the lit one pinned just past it
            TvGlide { LazyRow(Modifier.tvShelf().clipLead(12.dp),
                state = tvRowState(), contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(2.dp), content = content) }
        }
    }
    @Composable
    fun Cover(song: Song?, name: String, said: String, first: Boolean = false, hold: (() -> Unit)? = song?.let { { Held.song(it) } }, onClick: () -> Unit) {
        // 8 dp inside what the remote lights, so its ring stands off the cover and the words under it
        Column(Modifier.width(TV_TILE + 16.dp).then(if (first) Modifier.bootFirst() else Modifier).then(hold?.let { Modifier.tvHold(it) } ?: Modifier).tvArt(1f).clickable(remember { MutableInteractionSource() }, indication = null, onClick = felt(then = onClick)).padding(8.dp)) {
            CoverOf(song, name, Modifier.size(TV_TILE), px = 320)
            Spacer(Modifier.height(8.dp))
            UnderCover(name, said, pixel(12.sp, Ink.mid))
        }
    }
    LazyColumn(state = state, contentPadding = PaddingValues(top = 6.dp, bottom = 40.dp)) {
        // the top: what plays as a raised card (its cover with the dotted shadow under it, its place in dots along the foot),
        // or the greeting and the day; either way your frequency one press away, the remote's first stop (Prism's TV opens on its hero)
        item(key = "hello") {
            val n = now?.song
            val playing = now?.playing == true
            val freq by YourFrequency.starting.collectAsState()
            LaunchedEffect(Unit) { YourFrequency.load(ctx) }
            val card = Ink.shape(26.dp)
            if (n == null) {
                Column(Modifier.padding(start = 20.dp, bottom = 6.dp)) {
                    BasicText(Listen.greeting(), style = headline(40.sp))
                    BasicText(java.text.SimpleDateFormat("EEEE d MMMM", java.util.Locale.getDefault()).format(java.util.Date()).lowercase(), style = pixel(12.sp, Ink.mid), modifier = Modifier.padding(top = 6.dp))
                }
                Box(Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 26.dp).fillMaxWidth().clip(card).background(Ink.raised).border(1.dp, Ink.line, card)) {
                FrequencyBackdrop(Modifier.matchParentSize())
                Row(Modifier.padding(horizontal = 24.dp, vertical = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        BasicText("YOUR FREQUENCY", style = pixel(12.sp, Ink.mid))
                        BasicText("Your music, never ends".head(), style = headline(30.sp), modifier = Modifier.padding(top = 6.dp))
                        BasicText("songs you'll like, one after another, tuned to what you play", style = pixel(14.sp, Ink.mid), modifier = Modifier.padding(top = 4.dp))
                    }
                    Spacer(Modifier.width(20.dp))
                    Pill(if (freq) "FINDING" else "PLAY", filled = !freq, off = freq, modifier = Modifier.bootFirst()) { if (!freq) YourFrequency.start(ctx) }
                }
                }
            } else {
                val accent = rememberCover(n, 200)?.accent ?: Ink.ink
                Box(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 26.dp).fillMaxWidth().clip(card).background(Ink.raised).border(1.dp, Ink.line, card)) {
                FrequencyBackdrop(Modifier.matchParentSize())
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.padding(bottom = 10.dp).dotShadow()) { CoverOf(n, n.album.ifEmpty { n.title }, Modifier.size(132.dp).soft(), px = 320) }
                        Spacer(Modifier.width(20.dp))
                        Column(Modifier.weight(1f)) {
                            BasicText(if (playing) "NOW PLAYING" else "PAUSED", style = pixel(12.sp, Ink.mid))
                            BasicText(n.title.head(), style = headline(30.sp), maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                            BasicText(n.artist.lowercase(), style = pixel(14.sp, Ink.mid), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
                        }
                        Spacer(Modifier.width(20.dp))
                        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Pill("OPEN", filled = true, modifier = Modifier.bootFirst(), onClick = onPlayer)
                            Pill(if (freq) "FINDING" else "FREQUENCY", off = freq) { if (!freq) YourFrequency.start(ctx) }
                        }
                    }
                    Box(Modifier.fillMaxWidth().padding(horizontal = 4.dp).padding(top = 6.dp)) { Line(now!!, accent) }
                }
                }
            }
        }
        // jump back in first, under the top card (Bronson, 2026-12-05)
        if (recent.isNotEmpty() || tubeRecent.isNotEmpty()) item(key = "back") {
            Row("jump back in", "what you played lately") {
                itemsIndexed(recent, key = { _, s -> "r" + s.id }) { i, s ->
                    Cover(s, s.album.ifEmpty { s.title }, s.artist, first = false) {
                        val record = albums.firstOrNull { it.id == s.albumId }
                        if (record != null) pages.open(Page.Record(record.id)) else Playback.play(listOf(s), 0)
                    }
                }
                itemsIndexed(tubeRecent, key = { _, s -> "t" + s.id }) { i, s -> Cover(s, s.title, s.artist, first = false) { Playback.play(tubeRecent, i) } }
            }
        }
        if (sets.isNotEmpty()) item(key = "sets") {
            Row("live dj sets", "full sets to put on, played from the dance floor") {
                items(sets, key = { "s" + it.id }) { c ->
                    Column(Modifier.width(TV_FEATURE * 16 / 9 + 16.dp).tvArt(16 / 9f).clickable(remember { MutableInteractionSource() }, indication = null,
                        onClick = felt { pages.open(Page.Watch(c, sets)) }).padding(8.dp)) {
                        ClipFrame(c, Modifier.width(TV_FEATURE * 16 / 9).height(TV_FEATURE))
                        Spacer(Modifier.height(8.dp))
                        UnderCover(c.title, "${c.artist}  ·  ${agoOf(c.at)}", pixel(12.sp, Ink.mid))
                    }
                }
            }
        }
        if (sessionClips.isNotEmpty()) item(key = "sessions") {
            Row("live sessions", "kexp, tiny desk, colors and more") {
                items(sessionClips, key = { "ls" + it.first.id }) { (c, says) ->
                    Column(Modifier.width(TV_FEATURE * 16 / 9 + 16.dp).tvArt(16 / 9f).clickable(remember { MutableInteractionSource() }, indication = null,
                        onClick = felt { pages.open(Page.Watch(c, sessionClips.map { it.first })) }).padding(8.dp)) {
                        ClipFrame(c, Modifier.width(TV_FEATURE * 16 / 9).height(TV_FEATURE))
                        Spacer(Modifier.height(8.dp))
                        UnderCover(c.title, "${c.artist}  ·  $says", pixel(12.sp, Ink.mid))
                    }
                }
            }
        }
        if (fromYours.isNotEmpty()) item(key = "yours-new") {
            Row("new from your artists", "fresh out, from the ones you keep") {
                items(fromYours, key = { "n" + Curation.key(it.pick) }) { y ->
                    Cover(y.face, y.pick.title, y.pick.artist, hold = { Held.pick(y) }) { pages.open(Page.Find); pages.query = "${y.pick.artist} ${y.pick.title}" }
                }
            }
        }
        if (yours.isNotEmpty()) item(key = "records") {
            Row("your records", "a few to go back to") {
                items(yours, key = { "a" + it.id }) { a -> Cover(a.songs.firstOrNull(), a.title, a.artist, hold = { Held.record(a) }) { pages.open(Page.Record(a.id)) } }
            }
        }
    }
}

/** A TV row's covers: one size, for the sofa. */
private val TV_TILE = 168.dp

/** The live dj sets, the one thing a TV is for: bigger than the covers. */
private val TV_FEATURE = 210.dp


/** How many pixels a shelf's cover is read at: a TV's tiles at their own size (a 640 px read, four times the pixels, was memory and decoding a slow box hasn't got), a phone's as it was. */
val TILE_PX: Int get() = if (Device.tv) 320 else 640


/** Know me, on listen: your Last.fm or ListenBrainz name, your listening brought in ([Brought]); or not now, for good. */
@Composable
private fun KnowMeCard(shut: () -> Unit) {
    val ctx = LocalContext.current
    var where by remember { mutableStateOf("last.fm") }
    var name by remember { mutableStateOf("") }
    var bringing by remember { mutableStateOf(false) }
    var said by remember { mutableStateOf<String?>(null) }
    BasicText("DO YOU SCROBBLE?", style = headline(22.sp))
    Spacer(Modifier.height(6.dp))
    BasicText("your listening on last.fm or listenbrainz, brought in by your name, so ink music knows you from today. nothing's sent, no password",
        style = pixel(12.sp, Ink.mid))
    Spacer(Modifier.height(10.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (w in listOf("last.fm", "listenbrainz")) Chip(w, where == w) { where = w }
    }
    Spacer(Modifier.height(10.dp))
    Field("your $where name", name, { name = it }, "", androidx.compose.ui.text.input.KeyboardType.Text)
    said?.let { BasicText(it, style = pixel(12.sp, Ink.ink)); Spacer(Modifier.height(8.dp)) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Word(if (bringing) "BRINGING IT IN" else "BRING IT IN", headline(26.sp, if (name.isBlank() || bringing) Ink.dim else Ink.ink), Modifier.padding(end = 28.dp), touch = 8.dp) {
            if (bringing || name.isBlank()) return@Word
            bringing = true; said = null
            Fresh.bringIn(ctx, name, brainz = where == "listenbrainz") { b -> bringing = false; if (b == null) said = "$where has no listening under that name" }
        }
        Chip("not now", false, act = true) { runCatching { java.io.File(ctx.filesDir, "know-me-shut").writeText("") }; shut() }
    }
}

/** A week's monday finds or friday drops: its name, when it came out, play all, then its songs. */
@Composable
private fun FindsShelf(k: Finds.Kind, w: Finds.Week) {
    Heading(k.title, "${k.line}. this one ${Finds.dated(k, w)}") {
        Chip("play all", false, act = true) { Playback.play(w.songs.filterNot(Blocked::hides), 0) }
    }
    val songs = w.songs.unblocked { it.title to it.artist }
    ShelfIndexed(songs) { i, s -> Tile(s, s.title, s.artist) { Playback.play(songs, i) } }
}


/** Nothing drawn in a row's leading [lead] (the TV's shelves: what's scrolled past it hidden, not left as a sliver). */
private fun Modifier.clipLead(lead: androidx.compose.ui.unit.Dp) = drawWithContent {
    clipRect(left = lead.toPx(), top = -size.height, right = size.width * 2, bottom = size.height * 2) { this@drawWithContent.drawContent() }
}
