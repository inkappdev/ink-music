package app.ink.music

import androidx.compose.ui.draw.clip
import kotlinx.coroutines.flow.first
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.lazy.LazyColumn
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.runtime.remember
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isMetaPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Calendar

/**
 * Listen, the home (the phone's listen tab, with room): first and big, what you play at this hour on this kind of
 * day (one big cover, three beside it, and play this hour); then the records you've played lately, the favorites
 * you've let go quiet, what's new on your server, ink weekly, ink radio's stars, your lists. With no listening yet,
 * records from your shelves where this hour's would be.
 */
@Composable
fun ListenPage(open: (Page) -> Unit) {
    val albums by Library.albums.collectAsState()
    val songs by Library.songs.collectAsState()
    val heard by Listened.now.collectAsState()
    val seed by Order.seed.collectAsState()
    val account by Server.account.collectAsState()
    val weeks by Weekly.weeks.collectAsState()
    val lists by Server.playlists.collectAsState()
    LaunchedEffect(Unit) { Weekly.load() }
    val now = remember(heard) { System.currentTimeMillis() }
    val byId = remember(albums) { albums.associateBy { it.id } }
    // this hour: the songs you play now, and their records in that order
    val hourSongs = remember(songs, heard) {
        val minute = Listening.minuteOfWeek(now)
        songs.mapNotNull { s -> heard.hour(s.id, minute)?.let { s to it } }.sortedByDescending { it.second }.map { it.first }.take(60)
    }
    val hourRecords = remember(hourSongs, byId) { hourSongs.mapNotNull { byId[it.albumId] }.distinctBy { it.id }.take(21) }
    val shelf = remember(albums, seed) { Order.of(albums, seed) { it.id }.take(21) }
    // what you play at this hour, topped up from your shelves (one record played at this hour once showed a shelf of
    // one, 2026-10-30); as many as the width has room for (below)
    val first = remember(hourRecords, shelf) { (hourRecords + shelf).distinctBy { it.id }.take(21) }
    val lately = remember(albums, heard) { albums.mapNotNull { a -> heard.lately("r:" + a.id)?.let { a to it } }.sortedByDescending { it.second }.map { it.first }.take(16) }
    val forgotten = remember(albums, heard) { albums.mapNotNull { a -> heard.forgotten("r:" + a.id, now)?.let { a to it } }.sortedByDescending { it.second }.map { it.first }.take(16) }
    val newest by produceState(emptyList<Album>(), account, albums) { value = Server.newest(16).mapNotNull { byId[it] } }
    val stars = remember { Stations.curated().filter { it.star } }
    // your artists' mixes: who you play most, each their best-known song and YouTube Music's radio from it
    val mixesAll by produceState(emptyList<Mixes.Mix>(), songs.size > 0) { Mixes.of(songs).collect { value = it } }
    val mixes = mixesAll.unblocked { "" to it.name }
    val mixScope = androidx.compose.runtime.rememberCoroutineScope()
    val tubeMixes by TubeAccount.mixes.collectAsState()
    // Spotify's home (signed in on the phone, its passes handed over): shown as last read, read again when it's due
    val spotifyHome by SpotifyHome.sections.collectAsState()
    val spotifyPass by SpotifyHanded.pass.collectAsState()
    val spotifyMine by SpotifyShelves.mine.collectAsState()
    androidx.compose.runtime.LaunchedEffect(spotifyPass != null) { SpotifyHanded.pass.value?.let(SpotifyShelves::refresh) }
    val uploads = TubeAccount.uploads.shown { it.title to it.artist }
    val tubeLists by TubeAccount.playlists.collectAsState()
    val liked by TubeAccount.liked.collectAsState()
    val tubeRecords by TubeAccount.records.collectAsState()
    val tubeArtists by TubeAccount.artists.collectAsState()
    // what your youtube music artists put out this year: suggestions, so the blocked left out
    val tubeFresh = TubeAccount.fresh.shown { it.title to it.artist }
    val keptIds by Offline.kept.collectAsState()
    val keptRecords = remember(keptIds, albums) { albums.filter { a -> a.songs.any { it.id in keptIds } }.take(16) }
    // on repeat: the songs played most these 30 days, twice or more (the phone's)
    val onRepeat by produceState(emptyList<Song>(), heard, liked) {
        value = withContext(Dispatchers.IO) {
            val since = System.currentTimeMillis() - 30L * 86_400_000
            val tube = liked.associateBy { it.id }
            History.read().filter { it.at > since }.groupingBy { it.id }.eachCount().filter { it.value >= 2 }
                .entries.sortedByDescending { it.value }.mapNotNull { Library.song(it.key) ?: tube[it.key] }.take(12)
        }
    }
    LaunchedEffect(songs.isNotEmpty()) { Discover.start(songs) }
    val list = pageList()
    LaunchedEffect(Unit) { Picks.start(); Picks.startFriday(); Picks.startElectronic(); Updates.check() }
    val update by Updates.offer.collectAsState()
    val shut by Server.shut.collectAsState()
    val pickedRecords = Picks.records.shown { it.pick.title to it.pick.artist }
    val pickedSongs = Picks.songs.shown { it.pick.title to it.pick.artist }
    val friday by Picks.friday.collectAsState()
    val electronic = Picks.electronic.shown { it.title to it.artist }
    val freshReleases by Picks.fresh.collectAsState()
    val brought by Fresh.brought.collectAsState()
    // monday finds and friday drops: your two weekly lists from Spotify, in ink's words (Finds), each till the next
    val finds by Finds.weeks.collectAsState()
    LaunchedEffect(Unit) { Finds.start() }
    var knowMeShut by remember { mutableStateOf(java.io.File(Home.dir, "know-me-shut").exists()) }
    val fromYours = remember(pickedRecords, pickedSongs, friday, electronic, freshReleases, heard, songs, brought) { Picks.yours(heard, songs, brought) }.unblocked { it.pick.title to it.pick.artist }
    val taste by Fresh.taste.collectAsState()
    val visit by Fresh.visit.collectAsState()
    val sinceAt by Fresh.since.collectAsState()
    // the moment's order, held for the visit; the ones you've pinned first and the ones you've hidden gone (#38, the phone's)
    val moment = remember(visit) { Fresh.order(LISTEN_SHELVES) }
    val shelfPins by ShelfChoices.pinned.collectAsState()
    val shelfGone by ShelfChoices.hidden.collectAsState()
    val order = remember(moment, shelfPins, shelfGone) { ShelfChoices.arrange(moment, shelfPins, shelfGone) }
    val pickedForYou = remember(pickedRecords, pickedSongs, fromYours, taste) {
        val above = fromYours.map { Curation.key(it.pick) }.toSet()
        Fresh.rank((pickedRecords + pickedSongs).filter { Curation.key(it.pick) !in above }, taste).take(16)
    }
    val continued = continueOffer()
    val firstHeard by EggsNow.first.collectAsState()
    val made by Discover.mixes.collectAsState()
    val because by Discover.because.collectAsState()
    val newTo = Discover.newToYou.shown { "" to it.artist.name }
    // the shows you follow: their newest episodes not yet heard (read again from their feeds each hour)
    val episodes by Pods.fresh.collectAsState()
    LaunchedEffect(Unit) { Pods.refresh() }
    // NTS's infinite mixtapes (2026-11-24): as kept at once, then read again once a day
    val mixtapes by produceState(remember { Stations.mixtapes() }) { value = Stations.freshMixtapes().ifEmpty { value } }
    fun openPick(p: Picks.Shown) = mixScope.launch {
        val a = if (p.pick.record) Picks.record(p.pick) else null
        a?.let { open(Page.Tube(it)) } ?: Picks.song(p.pick.title, p.pick.artist)?.let { Player.play(listOf(it)) }
    }
    val sinceLines = remember(fromYours, pickedForYou, newest, episodes, sinceAt) {
        val at = sinceAt ?: return@remember emptyList<NewLine>()
        fun new(key: String) = Fresh.seen.first(key).let { it == null || it > at }
        val out = ArrayList<NewLine>()
        fromYours.filter { new(Fresh.key(it.pick)) }.take(2).forEach { y -> out += NewLine(Fresh.key(y.pick), y.pick.title, "${y.pick.artist.lowercase()}, new") { openPick(y) } }
        pickedForYou.firstOrNull { !it.stretch && new(Fresh.key(it.item.pick)) }?.let { p ->
            out += NewLine(Fresh.key(p.item.pick), p.item.pick.title, p.item.pick.artist.lowercase() + (Fresh.reason(p.item, false, taste)?.let { ", $it" } ?: "")) { openPick(p.item) }
        }
        newest.filter { new("server:${it.id}") }.let { n -> n.firstOrNull()?.let { a ->
            out += NewLine("server:${a.id}", a.title, "${a.artist.lowercase()}, on your server" + if (n.size > 1) ", and ${n.size - 1} more" else "") { open(Page.Record(a.id)) }
        } }
        episodes.filter { new("ep:${it.id}") }.let { n -> n.firstOrNull()?.let { e ->
            out += NewLine("ep:${e.id}", e.title, "${e.album.lowercase()}, " + if (n.size > 1) "and ${n.size - 1} more episodes" else "new episode") { Player.play(listOf(e)) }
        } }
        // what's said is seen: not new the next time
        newest.forEach { Fresh.seen.shown("server:${it.id}") }; episodes.forEach { Fresh.seen.shown("ep:${it.id}") }
        out.take(4)
    }
    // one rhythm down the page: the same room between every shelf, each with a head of its own (2026-10-29)
    LazyColumn(Modifier.fillMaxSize().feather(list), list, contentPadding = PaddingValues(start = SIDE, end = SIDE, top = 6.dp, bottom = PLAYER_ROOM),
        verticalArrangement = Arrangement.spacedBy(GAP)) { cascading {
        // macOS keeping it off the network: why nothing from the server shows
        if (shut) item(key = "shut") { NetworkShut() }
        // a newer ink music, first of all (Updates)
        update?.let { u -> item(key = "update") { UpdateCard(u) } }
        // what the phone was playing, to carry on with here
        continued?.let { o -> item(key = "continue") { ContinueHere(o) } }
        // a year in (or two...): your first song here, on the day (an easter egg)
        firstHeard?.takeIf { Eggs.anniversary(it.at) > 0 }?.let { f -> item(key = "anniversary") { Anniversary(f) } }
        // new from your artists: out this week or picked lately, by artists you play (where ink weekly was: that's INK's)
        // knowing nothing of you yet (little played here, nothing brought in): your listening elsewhere asked for
        if (!Local.on && brought.isEmpty() && heard.plays.size < 40 && !knowMeShut) item(key = "know-me") { KnowMe { knowMeShut = true } }
        // since you were here: back after a while, what's new since then, four lines at most (Fresh.since)
        if (sinceAt != null && sinceLines.isNotEmpty()) item(key = "since") { SinceYouWereHere(sinceAt!!, sinceLines) }
        // your frequency: one endless station made from you, steered as it plays (#16; the phone's)
        item(key = "frequency") { FrequencyCard() }
        // three ways in, small: charts, new releases, moods & genres (2026-11-17, Bronson)
        item(key = "doors") { Doors(open) }
        // the shelves in the moment's order (Fresh.order: the time of day, the kind of day, what you open and what you
        // pass over; held for the visit), as the phone's listen (2026-11-11)
        val shelf = LinkedHashMap<String, androidx.compose.foundation.lazy.LazyListScope.() -> Unit>()
        // dialed in: the nine you go back to at this hour, a shelf the moment moves like the rest (the phone's since
        // 2026-11-25: pinned on top, it was a second "tap to play yours" under FREQUENCY)
        shelf["dialedIn"] = { item(key = "dialedIn") { DialedInSheet(open) } }
        // on repeat: what this computer played most these 30 days, twice or more
        shelf["onRepeat"] = { if (onRepeat.size >= 3) item(key = "onRepeat") { SongsShelf("ON REPEAT", "what you've played most this month", onRepeat) } }
        // the songs you've uploaded to youtube music yourself, and your playlists there (signed in)
        shelf["uploads"] = { if (uploads.isNotEmpty()) item(key = "uploads") { SongsShelf("YOUR UPLOADS", "on youtube music", uploads) } }
        shelf["tubeLists"] = {
            if (tubeLists.isNotEmpty()) item(key = "tubeLists") {
                Column {
                    Section("YOUR PLAYLISTS", "on youtube music")
                    Shelf { items(tubeLists, key = { it.url }) { a -> TubeTile(a, Modifier.width(170.dp), "playlist") { open(Page.Tube(a)) } } }
                }
            }
        }
        // your records, your artists and what they put out this year, on youtube music (signed in; the phone's)
        shelf["tubeRecords"] = {
            if (tubeRecords.isNotEmpty()) item(key = "tubeRecords") {
                Column {
                    Section("YOUR RECORDS", "on youtube music")
                    Shelf { items(tubeRecords, key = { it.url }) { a -> TubeTile(a, Modifier.width(170.dp)) { open(Page.Tube(a)) } } }
                }
            }
        }
        shelf["fresh"] = {
            if (tubeFresh.isNotEmpty()) item(key = "tubeFresh") {
                Column {
                    Section("NEW FROM YOUR ARTISTS", "on youtube music, this year")
                    Shelf { items(tubeFresh, key = { it.url }) { a -> TubeTile(a, Modifier.width(170.dp)) { open(Page.Tube(a)) } } }
                }
            }
        }
        shelf["tubeArtists"] = {
            if (tubeArtists.isNotEmpty()) item(key = "tubeArtists") {
                Column {
                    Section("YOUR ARTISTS", "on youtube music")
                    Shelf {
                        items(tubeArtists, key = { "f" + it.id.ifEmpty { it.name } }) { a ->
                            Column(Modifier.width(150.dp).clickable(remember { MutableInteractionSource() }, indication = null, onClick = felt { open(Page.Artist(a.name, a.id)) })) {
                                CoverOf(remember(a.face) { a.face?.let { faceSong(a.name, it) } }, a.name, Modifier.fillMaxWidth().aspectRatio(1f), px = 300)
                                Spacer(Modifier.height(8.dp))
                                UnderCover(a.name, "artist")
                            }
                        }
                    }
                }
            }
        }
        // your server's records kept on this computer
        shelf["kept"] = { records("kept on this ${if (Home.mac) "mac" else "computer"}", "there with no signal", keptRecords, open) }
        shelf["fromYours"] = {
            if (fromYours.isNotEmpty()) item { NewFromYours(fromYours, open) }
        }
        finds[Finds.Kind.MONDAY]?.let { w -> shelf["monday"] = { item(key = "monday") { FindsShelf(Finds.Kind.MONDAY, w) } } }
        finds[Finds.Kind.FRIDAY]?.let { w -> shelf["friday"] = { item(key = "friday") { FindsShelf(Finds.Kind.FRIDAY, w) } } }
        shelf["forYou"] = {
            // picked for you: the critics' records and songs in your order, seven near and three a stretch (Fresh), once
            // there's a taste to order them by
            if (!taste.empty && pickedForYou.isNotEmpty()) item(key = "for-you") { PickedForYou(pickedForYou, open) }
        }
        // their new music videos (MusicVideos.kt), shown once some are found; none set to songs only (SongsOnly)
        if (!SongsOnly.on.value) shelf["videos"] = {
            item(key = "videos") { NewVideos(open) }
        }
        // your own music at a tempo (TempoMixes.yours), once there's enough of it: from INK (2026-11-12), made from yours
        shelf["yourMix"] = {
            if (TempoMixes.yoursSize() >= 20) item(key = "yourmix") {
                MixAt("your music", "MIX YOUR MUSIC", "what you play, love and keep, at a tempo, each into the next on the beat") { TempoMixes.yours(it) }
            }
        }
        shelf["yours"] = {
            if (first.isNotEmpty()) item {
                Column {
                val play = hourSongs.ifEmpty { first.flatMap { it.songs } }
                Section(Eggs.greeting() ?: if (hourRecords.isNotEmpty()) partOfDay(now) else "FROM YOUR SHELVES",
                    if (hourRecords.isNotEmpty()) "what you play at this hour" else "a few of yours, a new few each day") {
                    Word(if (hourRecords.isNotEmpty()) "play this hour" else "play these", pixel(14.sp), touch = 8.dp) { Player.play(play) }
                }
                // one big, the rest beside it in two rows: covers about the size of every other shelf's, a wider window more
                // of them, not bigger ones (sized by the window's share, a full screen's big one was ~590 dp and the shelf
                // the whole first screen: "some of the albums feel huge", 2026-11-08). The big one two covers and the gap.
                androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val gap = 20.dp
                    val cols = ((maxWidth + gap) / (160.dp + gap)).toInt().coerceAtLeast(5)
                    val beside = cols - 2
                    // the big cover from the first row's cover tops to the second row's cover feet (2026-11-28, Bronson: it
                    // stopped short of them): two covers, the gap and a row's words tall, the small ones a little smaller
                    // to make it room. The words' height (two-line title and its line) measured off a small tile
                    val density = androidx.compose.ui.platform.LocalDensity.current
                    var words by remember { mutableStateOf(64.dp) }
                    val tile = (maxWidth - gap * (beside + 1) - words) / (beside + 2)
                    val big = tile * 2 + gap + words
                    Row(horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = Alignment.Top) {
                        first.firstOrNull()?.let { a -> RecordTile(a, Modifier.width(big)) { open(Page.Record(a.id)) } }
                        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                            first.drop(1).take(beside * 2).chunked(beside).forEach { row ->
                                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                                    row.forEach { a -> RecordTile(a, Modifier.width(tile).onSizeChanged { sz ->
                                        with(density) { (sz.height - sz.width).toDp() }.takeIf { it > 0.dp && it != words }?.let { words = it }
                                    }) { open(Page.Record(a.id)) } }
                                }
                            }
                        }
                    }
                }
                }
            }
        }
        shelf["madeForYou"] = {
            // made from your listening: fresh finds, deep cuts and the rest (Discover.kt)
            if (made.isNotEmpty()) item { MadeForYou() }
        }
        shelf["spotify"] = { if (spotifyPass != null) spotifyShelves(SpotifyHome.shelves(spotifyHome), open) }
        shelf["spotifyMine"] = { if (spotifyPass != null && spotifyMine.isNotEmpty()) spotifyMineShelf(spotifyMine, open) }
        shelf["tubeMixes"] = {
            // YouTube Music's own mixes for you (signed in): supermix, discover, new release, replay
            if (tubeMixes.isNotEmpty()) item {
                Column {
                Section("YOUR MIXES", "youtube music's, made for you")
                Shelf {
                    items(tubeMixes, key = { it.url }) { a -> MixTile(a) { open(Page.Tube(a)) } }
                }
                }
            }
        }
        shelf["episodes"] = {
            if (episodes.isNotEmpty()) item {
                Column {
                Section("NEW EPISODES", "from the shows you follow") { Word("podcasts", pixel(14.sp, Ink.mid), touch = 8.dp) { Nav.go("podcasts") } }
                Shelf {
                    items(episodes.take(16), key = { it.id }) { e ->
                        Column(Modifier.width(170.dp).clickable(remember { MutableInteractionSource() }, indication = null, onClick = felt { Player.play(listOf(e)) })) {
                            CoverOf(e, e.album, Modifier.fillMaxWidth().aspectRatio(1f), px = 340)
                            Spacer(Modifier.height(8.dp))
                            UnderCover(e.title, e.album)
                        }
                    }
                }
                }
            }
        }
        shelf["mixes"] = {
            if (mixes.isNotEmpty()) item {
                Column {
                Section("YOUR ARTISTS' MIXES", "who you play most, and more like them")
                Shelf {
                    itemsIndexed(mixes, key = { _, m -> m.name }) { _, m ->
                        Column(Modifier.width(170.dp).clickable(remember { MutableInteractionSource() }, indication = null, onClick = felt { mixScope.launch { Mixes.play(m) } })) {
                            Covered(m.face, Modifier.fillMaxWidth().aspectRatio(1f).soft(), px = 340)
                            Spacer(Modifier.height(8.dp))
                            UnderCover(m.name, "mix")
                        }
                    }
                }
                }
            }
        }
        shelf["nts"] = {
            // each a signal tile: a click plays it and the ones after it, as stations
            if (mixtapes.isNotEmpty()) item(key = "nts") {
                Column {
                Section("NTS MIXTAPES", "endless, themed, from nts")
                Shelf {
                    itemsIndexed(mixtapes, key = { _, m -> m.first.id }) { i, (s, said) ->
                        SignalTile(s, said, Modifier.width(170.dp)) { Player.play(mixtapes.drop(i).map { it.first }) }
                    }
                }
                }
            }
        }
        shelf["because"] = {
            if (because != null) item { BecauseYouLoved(open) }
        }
        shelf["newToYou"] = {
            if (newTo.isNotEmpty()) item { NewToYou(open) }
        }
        shelf["jumpBack"] = {
            records("lately", "the records you've played lately", lately, open)
        }
        shelf["forgotten"] = {
            records("forgotten favorites", "ones you loved, quiet for a while", forgotten, open)
        }
        shelf["newest"] = {
            records("new on your server", "the newest there", newest, open)
        }
        shelf["lists"] = {
            if (lists.isNotEmpty()) item {
                Column {
                    Section("YOUR LISTS", "on your server")
                    lists.take(8).forEach { p -> ListRow(p) { open(Page.List(p.id, p.name)) } }
                }
            }
        }
        // each shelf's right click (where what's in it has none of its own): pin it to the top, hide it
        for (k in order) shelf[k]?.invoke(ShelfMenus(this, k))
    }}
}

/**
 * One of YouTube Music's mixes (2026-11-17, Bronson's pick of four mocked; the phone's): its lead artist's photo in black
 * and white with grain ([Mono]), the mix's own mark big at its top left (its number as YouTube numbers it, SUPER,
 * DISCOVER...: [TubeMixes.mark]) and its name along its foot, the artists under it. Your artists' mixes stay in the
 * dither: dither says ink's, black and white says a photo.
 */
@Composable
private fun MixTile(a: TubeAlbum, onClick: () -> Unit) {
    // the photo of the first artist it names who has one, from their page (kept); none (yet), black under the words:
    // never the mix's own picture, YouTube's lettering on it (2026-11-17, Bronson). Each artist read once, in turn, till
    // one has a photo (only the first was tried: a mix led by someone with none stayed black, 2026-11-27)
    val pic by androidx.compose.runtime.produceState<Song?>(null, a) {
        for (who in TubeMixes.leads(a.artist).take(5)) {
            val info = runCatching { kotlinx.coroutines.withTimeoutOrNull(10_000) { Artists.of(who).firstOrNull { it != null } } }.getOrNull()
            // (an artist with no page ends with nothing: none, and on to the next; it threw and took the app down, 2026-11-27)
            info?.photo?.let { value = faceSong(who, it, photo = true); return@produceState }
        }
    }
    val mark = remember(a) { TubeMixes.mark(a.title, a.art) }
    WithMenu({ listOf(listOf("open" to onClick, "play" to { playTube(a); Unit }, "shuffle" to { playTube(a, shuffle = true); Unit })) }) {
        Column(Modifier.width(170.dp).clickable(remember { MutableInteractionSource() }, indication = null, onClick = felt(then = onClick))) {
            // art, in the white look too: black behind it and its words light (a cover is as it is)
            Box(Modifier.fillMaxWidth().aspectRatio(1f).background(androidx.compose.ui.graphics.Color.Black)) {
                pic?.let { Mono(it, Modifier.fillMaxSize()) }
                BasicText(mark, style = headline(when { mark.length <= 2 -> 68.sp; mark.length <= 5 -> 36.sp; mark.length <= 7 -> 26.sp; else -> 22.sp }, ON_ART),
                    modifier = Modifier.padding(start = 10.dp, top = 8.dp))
                BasicText(a.title.uppercase(), style = headline(16.sp, ON_ART), maxLines = 3, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.align(Alignment.BottomStart).padding(10.dp))
            }
            Spacer(Modifier.height(8.dp))
            BasicText(a.artist.ifEmpty { "mix" }.lowercase(), style = pixel(12.sp, Ink.mid), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** A line of what's new since you were here: what it is, a word on it, where it goes. */
class NewLine(val key: String, val title: String, val said: String, val go: () -> Unit)

/** Since you were here: the time said ("since this morning"), what's new under it, each a line to open. */
@Composable
private fun SinceYouWereHere(since: Long, lines: List<NewLine>) {
    Column(Modifier.widthIn(max = 640.dp)) {
        BasicText(Moment.since(since).uppercase(), style = headline(24.sp))
        Spacer(Modifier.height(8.dp))
        lines.forEach { l ->
            val src = remember { MutableInteractionSource() }
            val over by src.collectIsHoveredAsState()
            Row(Modifier.fillMaxWidth().hoverable(src).clickable(src, indication = null, onClick = felt { Fresh.tapped(l.key); l.go() }).padding(vertical = 8.dp),
                verticalAlignment = Alignment.Top) {
                BasicText("+", style = pixel(14.sp), modifier = Modifier.width(24.dp))
                Column(Modifier.weight(1f)) {
                    BasicText(l.title.uppercase(), style = headline(17.sp, if (over) brighter(Ink.ink) else Ink.ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    BasicText(l.said, style = pixel(12.sp, Ink.mid), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** Listen's shelves by name, for their right click and settings (the phone's, where shared). */
val SHELF_NAMES = mapOf(
    "fromYours" to "new from your artists", "monday" to "monday finds", "friday" to "friday drops", "forYou" to "picked for you",
    "videos" to "new videos", "yourMix" to "mix your music", "dialedIn" to "dialed in", "yours" to "from your shelves",
    "madeForYou" to "made for you", "kept" to "kept on this computer", "tubeMixes" to "your mixes on youtube music",
    "spotify" to "spotify", "spotifyMine" to "your spotify playlists", "episodes" to "new episodes", "mixes" to "your artists' mixes",
    "nts" to "nts mixtapes", "because" to "because you loved", "newToYou" to "new to you", "onRepeat" to "on repeat",
    "fresh" to "new from your artists on youtube music", "jumpBack" to "lately", "forgotten" to "forgotten favorites",
    "uploads" to "your uploads on youtube music", "tubeLists" to "your playlists on youtube music",
    "tubeArtists" to "your artists on youtube music", "tubeRecords" to "your records on youtube music",
    "newest" to "new on your server", "lists" to "your lists",
)

/**
 * Listen's shelves as you'd have them (#38, the phone's): the pinned first, in the order pinned, the hidden gone; the
 * rest in the moment's order (Fresh.order), as before. Kept by [Arranged] (core) and carried by sync, so the phone's
 * listen has the same; only this computer's own shelves shown here (the phone's own are kept for it).
 */
object ShelfChoices {
    val pinned = kotlinx.coroutines.flow.MutableStateFlow(emptyList<String>())
    val hidden = kotlinx.coroutines.flow.MutableStateFlow(emptySet<String>())
    init { read(); Arranged.onChange { read() } }

    private fun read() {
        pinned.value = Arranged.shelvesPinned().filter { it in SHELF_NAMES }
        hidden.value = Arranged.shelvesHidden().filter { it in SHELF_NAMES }.toSet()
    }

    fun pin(k: String, on: Boolean) = Arranged.pinShelf(k, on)
    fun hide(k: String, on: Boolean) = Arranged.hideShelf(k, on)

    fun arrange(order: List<String>, pins: List<String>, gone: Set<String>) =
        pins.filter { it in order } + order.filter { it !in pins && it !in gone }
}

/** A shelf's rows, each with the shelf's right click: pin it to the top (or unpin), hide it, your shelves in settings. */
private class ShelfMenus(private val scope: androidx.compose.foundation.lazy.LazyListScope, private val key: String) : androidx.compose.foundation.lazy.LazyListScope by scope {
    private fun groups(): List<List<Pair<String, () -> Unit>>> {
        val name = SHELF_NAMES[key] ?: key
        val pinned = key in ShelfChoices.pinned.value
        return listOf(
            listOf((if (pinned) "unpin $name" else "pin $name to the top") to { ShelfChoices.pin(key, !pinned) }, "hide $name" to { ShelfChoices.hide(key, true) }),
            listOf("your shelves…" to { Nav.open(Page.Shelves) }),
        )
    }
    override fun item(key: Any?, contentType: Any?, content: @Composable androidx.compose.foundation.lazy.LazyItemScope.() -> Unit) =
        scope.item(key, contentType) { val row = this; val g = this@ShelfMenus::groups; WithMenu(g) { row.content() } }
    override fun items(count: Int, key: ((index: Int) -> Any)?, contentType: (index: Int) -> Any?,
                       itemContent: @Composable androidx.compose.foundation.lazy.LazyItemScope.(index: Int) -> Unit) =
        scope.items(count, key, contentType) { at -> val row = this; val g = this@ShelfMenus::groups; WithMenu(g) { row.itemContent(at) } }
}

/** Listen's shelves in their usual order (Fresh.order moves them for the moment); the phone's keys, where shared. */
// listen is you, INK is the world (2026-11-12, Bronson): live sets and ink radio are INK's; your mix is here
val LISTEN_SHELVES = listOf("fromYours", "monday", "friday", "forYou", "videos", "yourMix", "dialedIn", "yours", "madeForYou", "kept", "tubeMixes", "spotify", "spotifyMine", "episodes", "mixes", "nts", "because",
    "newToYou", "onRepeat", "fresh", "jumpBack", "forgotten", "uploads", "tubeLists", "tubeArtists", "tubeRecords", "newest", "lists")

/**
 * Know me (2026-11-11): your listening on Last.fm or ListenBrainz, brought in by name, so INK, listen and the mixes
 * know you from today; "not now" puts it away for good (settings has it too).
 */
@Composable
private fun KnowMe(shut: () -> Unit) {
    var where by remember { mutableStateOf("last.fm") }
    var name by remember { mutableStateOf("") }
    var bringing by remember { mutableStateOf(false) }
    var said by remember { mutableStateOf<String?>(null) }
    fun go() {
        if (bringing || name.isBlank()) return
        bringing = true; said = null
        Fresh.bringIn(name, brainz = where == "listenbrainz") { b -> bringing = false; if (b == null) said = "$where has no listening under that name" }
    }
    Column(Modifier.widthIn(max = 560.dp)) {
        Section("DO YOU SCROBBLE?", "your listening on last.fm or listenbrainz, brought in by your name, so ink music knows you from today. nothing's sent, no password")
        Row {
            for (w in listOf("last.fm", "listenbrainz"))
                Word(w, pixel(14.sp, if (where == w) Ink.ink else Ink.dim), Modifier.padding(end = 26.dp), touch = 8.dp) { where = w }
        }
        Spacer(Modifier.height(10.dp))
        Field("your $where name", name, { name = it }, "", onEnter = ::go)
        said?.let { BasicText(it, style = pixel(12.sp, Ink.ink)); Spacer(Modifier.height(8.dp)) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Word(if (bringing) "BRINGING IT IN" else "BRING IT IN", headline(28.sp, if (name.isBlank() || bringing) Ink.dim else Ink.ink), Modifier.padding(end = 28.dp), touch = 8.dp) { go() }
            Word("not now", pixel(13.sp, Ink.mid), touch = 8.dp) { runCatching { java.io.File(Home.dir, "know-me-shut").writeText("") }; shut() }
        }
    }
}

/** New from your artists: each pick by someone you play, its cover, why it's here (out friday, or who picked it, and how often you've played them). */
@Composable
private fun NewFromYours(list: List<Picks.Shown>, open: (Page) -> Unit) {
    Column {
        Section("NEW FROM YOUR ARTISTS", "out this week or picked by critics, by artists you play")
        Shelf {
            items(list, key = { it.pick.from + it.pick.artist + it.pick.title }) { s ->
                val art by produceState(s.art, s) { value = Picks.artOf(s, s.pick.record) }
                Box(Modifier.width(176.dp)) { PickTile(remember(s, art) { s.copy(pick = s.pick.copy(art = art), art = art) }, open) }
            }
        }
    }
}

/** Picked for you: the critics' picks in your order, each saying why (a stretch, you love them, from your last.fm). */
@Composable
private fun PickedForYou(list: List<ForYou.Placed<Picks.Shown>>, open: (Page) -> Unit) {
    val taste by Fresh.taste.collectAsState()
    Column {
        Section("PICKED FOR YOU", "the critics' favorites, nearest you first, with a few stretches")
        Shelf {
            items(list, key = { "fy" + Curation.key(it.item.pick) }) { p ->
                Box(Modifier.width(176.dp)) { PickTile(p.item, open, why = Fresh.reason(p.item, p.stretch, taste)) }
            }
        }
    }
}

/** A shelf of records, sliding sideways. */
private fun androidx.compose.foundation.lazy.LazyListScope.records(label: String, line: String, albums: List<Album>, open: (Page) -> Unit) {
    if (albums.isEmpty()) return
    item {
        Column {
            Section(label.uppercase(), line)
            Shelf {
                items(albums, key = { it.id }) { a -> RecordTile(a, Modifier.width(176.dp)) { open(Page.Record(a.id)) } }
            }
        }
    }
}

/** "WEDNESDAY NIGHT": the day and its part, as listen's first shelf is named. */
private fun partOfDay(at: Long): String {
    val c = Calendar.getInstance().apply { timeInMillis = at }
    val day = c.getDisplayName(Calendar.DAY_OF_WEEK, Calendar.LONG, java.util.Locale.ENGLISH).orEmpty()
    val part = when (c.get(Calendar.HOUR_OF_DAY)) { in 5..11 -> "morning"; in 12..16 -> "afternoon"; in 17..20 -> "evening"; else -> "night" }
    return "$day $part".uppercase()
}

/**
 * Lists of yours picked with ctrl (cmd) or shift and a click, as songs are (2026-11-17, a tester: to save many at once and
 * delete the ones piling up): saved or deleted together from the words over them.
 */
object ListPicking {
    val picked = kotlinx.coroutines.flow.MutableStateFlow<Set<String>>(emptySet())
    @Volatile var anchor: String? = null
    fun ctrl(id: String) { picked.value = if (id in picked.value) picked.value - id else picked.value + id; anchor = id }
    /** Every list in `order` from the last clicked to this one. */
    fun shift(order: List<String>, id: String) {
        val a = order.indexOf(anchor ?: id); val b = order.indexOf(id)
        if (a < 0 || b < 0) return ctrl(id)
        picked.value = picked.value + order.subList(minOf(a, b), maxOf(a, b) + 1)
    }
    fun clear() { picked.value = emptySet() }
}

/** A list (yours, your server's) copied as a list of yours, kept here, just after it. */
private fun duplicateAsYours(p: Server.Playlist) = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
    val songs = if (p.id.startsWith(HereLists.PREFIX)) HereLists.of(p.id)?.songs.orEmpty() else Server.playlist(p.id).orEmpty()
    HereLists.duplicate(p.name, songs, p.id)
}

/**
 * A list as words: its name, how many songs. Its right click its own (2026-11-17, a tester: the lists page's new list
 * and the rest came up over it): open, play, shuffle; a list of yours renamed in place, duplicated, saved as a file,
 * deleted; anyone's copied as yours. `order` given, ctrl or shift and a click picks it among them (ListPicking).
 */
@Composable
fun ListRow(p: Server.Playlist, said: String? = null, order: List<String>? = null, pin: String? = null, pinned: Boolean = false,
            art: (@Composable () -> Unit)? = null, onClick: () -> Unit) {
    val here = p.id.startsWith(HereLists.PREFIX)
    // a playlist of yours on your server: renamed there too (2026-11-24, a tester)
    val served = !here && p.mine && Server.playlists.collectAsState().value.any { it.id == p.id }
    var renaming by remember(p.id) { mutableStateOf(false) }
    val picked by ListPicking.picked.collectAsState()
    val handled = remember { longArrayOf(0L) }
    WithMenu({ listOf(
        listOf("open" to onClick, "play" to { playList(p.id); Unit }, "shuffle" to { playList(p.id, shuffle = true); Unit }),
        if (here) listOf(
            "rename" to { renaming = true },
            "duplicate" to { duplicateAsYours(p); Unit },
            "save as .inkmusic" to { HereLists.of(p.id)?.let { ListOut.save(it.name, "inkmusic", ListOut.inkmusic(it.name, it.songs)) }; Unit },
        ) else listOfNotNull(("rename" to { renaming = true }).takeIf { served }, "duplicate as your list" to { duplicateAsYours(p); Unit }),
        if (here) listOf("delete list" to { HereLists.delete(p.id); ListPicking.picked.value -= p.id }) else emptyList(),
        // pinned to the top of lists (#40; the phone's too, Arranged)
        pin?.let(::pinOption) ?: emptyList(),
    ) }) {
    Row(Modifier.fillMaxWidth().padding(vertical = if (art != null) 4.dp else 0.dp), verticalAlignment = Alignment.CenterVertically) {
    // its cover beside it, covers chosen (#41)
    art?.let { Box(Modifier.size(56.dp).clip(Ink.shape(6.dp)).background(Ink.black)) { it() }; Spacer(Modifier.width(16.dp)) }
    Column(Modifier.fillMaxWidth()
        .then(if (here && order != null) Modifier.pointerInput(p.id, order) {
            awaitPointerEventScope {
                while (true) {
                    val e = awaitPointerEvent()
                    if (e.type != androidx.compose.ui.input.pointer.PointerEventType.Press || !e.buttons.isPrimaryPressed) continue
                    val m = e.keyboardModifiers
                    if (m.isCtrlPressed || m.isMetaPressed) ListPicking.ctrl(p.id)
                    else if (m.isShiftPressed) ListPicking.shift(order, p.id)
                    else { ListPicking.anchor = p.id; continue }
                    handled[0] = System.currentTimeMillis(); e.changes.forEach { it.consume() }
                }
            }
        } else Modifier)
        .clickable(remember { MutableInteractionSource() }, indication = null, onClick = felt {
            // a plain click opens it (any picking let go); one that picked doesn't
            if (renaming || System.currentTimeMillis() - handled[0] < 400) return@felt
            ListPicking.clear(); onClick()
        }).padding(vertical = 8.dp)) {
        if (renaming) RenameField(p.name, { renameList(p.id, it); renaming = false }) { renaming = false }
        else BasicText(p.name.uppercase(), style = headline(20.sp, if (picked.isEmpty() || p.id in picked) Ink.ink else Ink.mid), maxLines = 1, overflow = TextOverflow.Ellipsis)
        BasicText(said ?: ("${p.count} ${if (p.count == 1) "song" else "songs"}" + (if (p.mine) "" else "   shared with you") + (if (p.id in picked) "   picked" else "")) + if (pinned) "  ·  pinned" else "",
            style = pixel(12.sp, Ink.mid))
    }
    }
    }
}

/** A list of yours renamed: kept here, or on your server. */
private fun renameList(id: String, name: String) {
    if (id.startsWith(HereLists.PREFIX)) HereLists.rename(id, name)
    else kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch { Server.renamePlaylist(id, name) }
}

/** A list's name typed over, in place: enter keeps it, esc (or nothing typed) leaves it as it was, a click away keeps it. */
@Composable
private fun RenameField(name: String, onDone: (String) -> Unit, size: androidx.compose.ui.unit.TextUnit = 20.sp, onCancel: () -> Unit) {
    var value by remember { mutableStateOf(androidx.compose.ui.text.input.TextFieldValue(name, androidx.compose.ui.text.TextRange(0, name.length))) }
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    var had by remember { mutableStateOf(false) }
    var over by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    fun done() { if (over) return; over = true; val n = value.text.trim(); if (n.isEmpty() || n == name) onCancel() else onDone(n) }
    fun cancel() { if (over) return; over = true; onCancel() }
    androidx.compose.foundation.text.BasicTextField(
        value, { value = it }, singleLine = true, textStyle = headline(size), cursorBrush = androidx.compose.ui.graphics.SolidColor(Ink.ink),
        modifier = Modifier.fillMaxWidth().focusRequester(focus).typing()
            .onFocusChanged { f -> if (f.isFocused) had = true else if (had) done() }
            .onPreviewKeyEvent { k ->
                if (k.type != androidx.compose.ui.input.key.KeyEventType.KeyDown) false
                else if (k.key == androidx.compose.ui.input.key.Key.Enter) { done(); true }
                else if (k.key == androidx.compose.ui.input.key.Key.Escape) { cancel(); true }
                else false
            },
    )
}

/** Over your lists while some are picked: how many, saved as files together, deleted together (a second click), done. */
@Composable
private fun PickedLists() {
    val picked by ListPicking.picked.collectAsState()
    val here by HereLists.all.collectAsState()
    val lists = here.filter { it.id in picked }
    if (lists.isEmpty()) return
    var sure by remember(picked) { mutableStateOf(false) }
    LaunchedEffect(sure) { if (sure) { kotlinx.coroutines.delay(3_000); sure = false } }
    Row(Modifier.padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.CenterVertically) {
        BasicText("${lists.size} ${if (lists.size == 1) "list" else "lists"} picked", style = pixel(14.sp))
        Word("save as .inkmusic files", pixel(14.sp, Ink.mid), touch = 8.dp) { ListOut.saveAll(lists) }
        Word(if (sure) "delete ${lists.size}: sure?" else "delete", pixel(14.sp, if (sure) Ink.ink else Ink.mid), touch = 8.dp) {
            if (!sure) sure = true else { lists.forEach { HereLists.delete(it.id) }; ListPicking.clear() }
        }
        Word("done", pixel(14.sp, Ink.mid), touch = 8.dp) { ListPicking.clear() }
    }
}

/**
 * A list on the lists page, any kind, as the phone's (2026-12-15): its key the same on the phone ([Arranged], pinned
 * ones kept in step), its name, what it holds, its art (covers and grid), its own right-click options; `playlist`, one
 * of yours or your server's, drawn by [ListRow] (renamed in place, picked with ctrl and shift); `part`, the words over
 * where its kind begins, in the list.
 */
class ListEntry(val key: String, val name: String, val said: String, val open: () -> Unit,
                val more: List<List<Pair<String, () -> Unit>>> = emptyList(), val rename: ((String) -> Unit)? = null,
                val playlist: Server.Playlist? = null, val part: String = "", val art: @Composable () -> Unit)

/** Every list there is, in the page's order (loved, your year, kept, smart, yours, your server's, followed, youtube's). */
@Composable
private fun listEntries(open: (Page) -> Unit): List<ListEntry> {
    val lists by Server.playlists.collectAsState()
    val loved = lovedSongs()
    val keptIds by Offline.kept.collectAsState()
    val kept by produceState(emptyList<Song>(), keptIds) { value = Offline.songs() }
    val tubeLists by TubeAccount.playlists.collectAsState()
    val hiddenIds by HiddenLists.ids.collectAsState()
    val followed by FollowedLists.lists.collectAsState()
    val here by HereLists.all.collectAsState()
    val smart by Smart.lists.collectAsState()
    val spotifyPass by SpotifyHanded.pass.collectAsState()
    val spotifyMine by SpotifyShelves.mine.collectAsState()
    val minutes by produceState(0L) { value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { Year.of(History.read()).minutes.toLong() } }
    fun n(k: Int) = "$k ${if (k == 1) "song" else "songs"}"
    val out = ArrayList<ListEntry>()
    if (loved.isNotEmpty()) out += ListEntry("loved", "loved", n(loved.size), { open(Page.List(LOVED, "loved")) },
        playlist = Server.Playlist(LOVED, "loved", loved.size, true)) { Mosaic(loved, "loved") }
    out += ListEntry("year", "your year", if (minutes > 0) "%,d minutes so far".format(minutes) else "starts now", { open(Page.Year) }) { YearArt(minutes) }
    // what's on the computer to play with no signal (your server's, YouTube's)
    if (keptIds.isNotEmpty()) out += ListEntry("kept", "kept on this computer", n(keptIds.size), { open(Page.List(KEPT, "kept on this computer")) },
        playlist = Server.Playlist(KEPT, "kept on this computer", keptIds.size, true)) { Mosaic(kept, "kept") }
    // lists that fill themselves from rules (SmartLists)
    smart.forEach { l ->
        out += ListEntry("smart:" + l.id, l.name, "smart · ${SmartLists.said(l)}", { open(Page.Smart(l.id)) },
            listOf(listOf("change it" to { open(Page.SmartEdit(l.id)) })), part = "smart") { Lettered(l.name) }
    }
    // lists kept here, on this computer (HereLists): no account needed; the phone's "mine:", the same ids (ListsSync)
    here.forEach { m ->
        val p = Server.Playlist(m.id, m.name, m.songs.size, true)
        out += ListEntry("mine:" + m.id, m.name, n(m.songs.size), { open(Page.List(m.id, m.name)) }, listOf(
            listOf("play" to { playList(m.id); Unit }, "shuffle" to { playList(m.id, shuffle = true); Unit }),
            listOf("duplicate" to { duplicateAsYours(p); Unit }, "save as .inkmusic" to { ListOut.save(m.name, "inkmusic", ListOut.inkmusic(m.name, m.songs)) }),
            listOf("delete list" to { HereLists.delete(m.id) }),
        ), rename = { renameList(m.id, it) }, playlist = p, part = "here") { if (m.songs.isEmpty()) Lettered(m.name) else Mosaic(m.songs, m.id) }
    }
    lists.forEach { p ->
        out += ListEntry("server:" + p.id, p.name, n(p.count) + if (p.mine) "" else "   shared with you", { open(Page.List(p.id, p.name)) },
            rename = if (p.mine) ({ renameList(p.id, it) }) else null, playlist = p, part = "server") {
            // the server's own art for it (Navidrome's mosaic of its songs), by a song-shaped stand-in
            val face = remember(p.id, p.art) { p.art?.let { Song("npl" + p.id, "", p.name, "", p.name, "npl" + p.id, "", 0, 1, 0, 0, art = it) } }
            if (face != null) CoverOf(face, p.name, Modifier.fillMaxSize(), px = 480) else Lettered(p.name)
        }
    }
    @Composable fun tubeArt(t: TubeAlbum) {
        if (t.art == null) Lettered(t.title)
        else if (t.branded) Covered(face(t), Modifier.fillMaxSize().soft(), px = 400)
        else CoverOf(face(t), t.title, Modifier.fillMaxSize(), px = 480)
    }
    // YouTube Music playlists you follow (FollowedLists), but those already among yours there
    followed.filter { f -> tubeLists.none { TubeAccount.listId(it) == TubeAccount.listId(f) } }.forEach { t ->
        out += ListEntry("follow:" + t.url, t.title, listOf("following", t.artist.lowercase()).filter { it.isNotEmpty() }.joinToString("  ·  "),
            { open(Page.Tube(t)) }, part = "following") { tubeArt(t) }
    }
    // yours on YouTube Music (signed in from the phone), but the ones you've hidden; the phone's "tube:" its id
    tubeLists.filter { TubeAccount.listId(it) !in hiddenIds }.forEach { t ->
        out += ListEntry("tube:" + TubeAccount.listId(t), t.title, listOf("youtube music", t.artist.lowercase()).filter { it.isNotEmpty() }.joinToString("  ·  "),
            { open(Page.Tube(t)) }, listOf(listOf("hide" to { HiddenLists.set(TubeAccount.listId(t), true) })), part = "youtube") { tubeArt(t) }
    }
    // your own on Spotify (with the phone's sign-in), played from YouTube Music as listen's shelf plays them (2026-12-17, Bronson:
    // "when signed in to spotify can spotify playlists have their own tab")
    if (spotifyPass != null) spotifyMine.forEach { l ->
        val item = SpotifyHome.Item(SpotifyHome.Kind.PLAYLIST, "spotify:playlist:${l.id}", l.name,
            if (l.id == SpotifyLibrary.LIKED_ID) "yours" else l.by.lowercase().let { if (it.isEmpty()) "playlist" else "by $it" }, l.art)
        out += ListEntry("spotify:" + l.id, l.name, listOf("spotify", l.by.lowercase()).filter { it.isNotEmpty() }.joinToString("  ·  "),
            { open(Page.SpotifyList(item)) },
            listOf(listOf("play" to { SpotifyShelves.play(item) }, "shuffle" to { SpotifyShelves.play(item, shuffle = true) },
                "keep as a list" to { SpotifyShelves.keep(item) })), part = "spotify") {
            val face = remember(item) { item.face() }
            if (l.id == SpotifyLibrary.LIKED_ID) Box(Modifier.fillMaxSize().background(Ink.raised), Alignment.Center) { Sprite(HEART, RED, 6.dp) }
            else if (face != null) Covered(face, Modifier.fillMaxSize(), px = 480) else Lettered(l.name)
        }
    }
    return out
}

/**
 * The playlists page's tabs (2026-12-17): every list, or those of one place. Yours (loved, your year, kept, smart, made
 * here), your server's, YouTube Music's (yours there and followed), Spotify's (signed in); a tab shows only when it has lists.
 */
object ListsTab {
    val now = kotlinx.coroutines.flow.MutableStateFlow("all")
    val WORDS = listOf("all" to "all", "yours" to "yours", "server" to "your server", "youtube" to "youtube music", "spotify" to "spotify")
    fun of(part: String) = when (part) { "", "smart", "here" -> "yours"; "following", "youtube" -> "youtube"; else -> part }
}

/** The pinned first, in the order pinned (Arranged: the phone's too), then the rest as they come. */
@Composable
private fun pinnedFirst(all: List<ListEntry>): Pair<List<ListEntry>, List<ListEntry>> {
    val pins by PinnedLists.keys.collectAsState()
    val pinned = pins.mapNotNull { k -> all.firstOrNull { it.key == k } }
    return pinned to all.filter { it.key !in pins }
}

/** A list's right click, pin or unpin: one more kind under its own. */
private fun pinOption(key: String) = listOf((if (key in PinnedLists.keys.value) "unpin" else "pin to the top") to { PinnedLists.flip(key) })

/**
 * Playlists pinned to the top of lists (#40), the first pinned first: their keys ([ListEntry]), kept by [Arranged]
 * (core) and carried by sync, so the phone's are the same.
 */
object PinnedLists {
    val keys = kotlinx.coroutines.flow.MutableStateFlow(Arranged.lists())
    init { Arranged.onChange { keys.value = Arranged.lists() } }
    fun flip(key: String) = Arranged.pinList(key, key !in keys.value)
}

private val PART_WORDS = mapOf("here" to "here, on this computer", "following" to "following", "youtube" to "on youtube music", "spotify" to "on spotify")

/** Lists: the songs you love, then your server's playlists. */
@Composable
fun ListsPage(open: (Page) -> Unit) {
    val account by Server.account.collectAsState()
    val tubeListsNow by TubeAccount.playlists.collectAsState()
    val hiddenIds by HiddenLists.ids.collectAsState()
    val shownHidden by HiddenLists.shown.collectAsState()
    val hereLists by HereLists.all.collectAsState()
    val serverLists by Server.playlists.collectAsState()
    LaunchedEffect(account) { Server.readPlaylists() }
    val gridded by ListsGrid.on.collectAsState()
    val covers by ListsGrid.covers.collectAsState()
    val every = listEntries(open)
    val tabs = remember(every.map { it.part }.toSet()) { ListsTab.WORDS.map { it.first }.filter { t -> t == "all" || every.any { ListsTab.of(it.part) == t } } }
    val tabNow by ListsTab.now.collectAsState()
    val tab = tabNow.takeIf { it in tabs } ?: "all"
    LaunchedEffect(Unit) { SpotifyHanded.pass.value?.let(SpotifyShelves::refresh) }
    val (pinned, rest) = pinnedFirst(if (tab == "all") every else every.filter { ListsTab.of(it.part) == tab })
    val list = pageList()
    // a right click anywhere: a new list, empty or from files (2026-11-12, a tester: the way it's done everywhere)
    var menuAt by remember { mutableStateOf<androidx.compose.ui.geometry.Offset?>(null) }
    fun fresh(): String { var n = 1; while (hereLists.any { it.name == if (n == 1) "new list" else "new list $n" }) n++; return if (n == 1) "new list" else "new list $n" }
    Box(Modifier.fillMaxSize().rightClick { menuAt = it }) {
    menuAt?.let { at ->
        MenuAt(at, Ink.ink, listOf(listOf(
            "new list" to { val m = HereLists.make(fresh(), emptyList()); open(Page.List(m.id, m.name)) },
            "open an .inkmusic file" to { chooseFiles { files -> kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                files.filter { it.name.endsWith(".inkmusic") }.mapNotNull { ListOut.open(it) }.lastOrNull()?.let { m -> javax.swing.SwingUtilities.invokeLater { open(Page.List(m.id, m.name)) } }
            } } },
            "new list from files" to { chooseFiles { files -> kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                val songs = Dropped.songsOf(files)
                if (songs.isNotEmpty()) { val m = HereLists.make(fresh(), songs); javax.swing.SwingUtilities.invokeLater { open(Page.List(m.id, m.name)) } }
            } } },
        ))) { menuAt = null }
    }
    // as a grid, the same right click over it (2026-11-12: the grid had none)
    if (gridded) { ListsTiles(open, pinned, rest, tabs, tab); return@Box }
    val order = hereLists.map { it.id }
    @Composable fun Row1(e: ListEntry, isPinned: Boolean) {
        val art: (@Composable () -> Unit)? = if (covers) e.art else null
        val p = e.playlist
        if (p != null) ListRow(p, e.said, order = if (e.key.startsWith("mine:")) order else null, pin = e.key, pinned = isPinned, art = art, onClick = e.open)
        else WithMenu({ listOf(listOf("open" to e.open)) + e.more + listOf(pinOption(e.key)) }) {
            EntryRow(e.name, e.said + if (isPinned) "  ·  pinned" else "", art, e.open)
        }
    }
    LazyColumn(Modifier.fillMaxSize().feather(list), list, contentPadding = PaddingValues(start = SIDE, end = SIDE, top = 14.dp, bottom = PLAYER_ROOM)) { cascading {
        item { ListsView(open, tabs, tab) }
        if (tab == "all" || tab == "yours") item { PickedLists() }
        items(pinned, key = { "pin:" + it.key }) { e -> Row1(e, true) }
        // each kind under its own words, as it was: new smart playlist after the smart ones, a new list of yours after yours
        val parts = listOf("", "smart", "here", "server", "following", "youtube", "spotify").filter { tab == "all" || ListsTab.of(it) == tab }
        for (part in parts) {
            val these = rest.filter { it.part == part }
            PART_WORDS[part]?.let { w -> if (these.isNotEmpty() || part == "here") item(key = "label:$part") { Label(w) } }
            items(these, key = { it.key }) { e -> Row1(e, false) }
            when (part) {
                "smart" -> item(key = "new-smart") { Word("new smart playlist", pixel(13.sp, Ink.mid), Modifier.padding(vertical = 8.dp), touch = 8.dp) { open(Page.SmartEdit(null)) } }
                "here" -> item(key = "new-list") { NewList { name -> val m = HereLists.make(name, emptyList()); open(Page.List(m.id, m.name)) } }
                "server" -> if (serverLists.isEmpty()) item(key = "no-server") {
                    BasicText(if (account == null) "your server's playlists show here once you're signed in to it" else "no playlists on your server yet",
                        style = pixel(12.sp, Ink.mid))
                }
            }
        }
        // the YouTube ones you've hidden after the rest, dim, once asked for
        val hiddenLists = tubeListsNow.filter { TubeAccount.listId(it) in hiddenIds && (tab == "all" || tab == "youtube") }
        if (hiddenLists.isNotEmpty()) item {
            Word(if (shownHidden) "hide them again" else "${hiddenLists.size} hidden", pixel(12.sp, Ink.dim), Modifier.padding(vertical = 12.dp), touch = 8.dp) { HiddenLists.shown.value = !shownHidden }
        }
        if (shownHidden) items(hiddenLists, key = { "h" + it.url }) { t ->
            WithMenu({ listOf(listOf("show in ink music" to { HiddenLists.set(TubeAccount.listId(t), false) })) }) {
            androidx.compose.foundation.layout.Column(Modifier.fillMaxWidth().alpha(.5f).clickable(remember { MutableInteractionSource() }, indication = null, onClick = felt { open(Page.Tube(t)) }).padding(vertical = 8.dp)) {
                BasicText(t.title.uppercase(), style = headline(20.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                BasicText("hidden  ·  right-click to show it", style = pixel(12.sp, Ink.mid), maxLines = 1)
            }
            }
        }
    }}
    }
}

/** A list as words (its art beside them, covers chosen): a smart one, a followed one, YouTube's, your year. */
@Composable
private fun EntryRow(name: String, said: String, art: (@Composable () -> Unit)?, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(remember { MutableInteractionSource() }, indication = null, onClick = felt(then = onClick)).padding(vertical = if (art != null) 12.dp else 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        art?.let { Box(Modifier.size(56.dp).clip(Ink.shape(6.dp)).background(Ink.black)) { it() }; Spacer(Modifier.width(16.dp)) }
        Column {
            BasicText(name.uppercase(), style = headline(20.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicText(said, style = pixel(12.sp, Ink.mid), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/**
 * The playlists page's top: its tabs (every list, or one place's: [ListsTab]) as words, the one shown lit; then as a list,
 * the list with covers (#41, the phone's) or a grid; and importing one from its link.
 */
@Composable
private fun ListsView(open: (Page) -> Unit, tabs: List<String>, tab: String) {
    // in one column: a grid's item lays what it holds over each other (2026-12-17, the tabs drawn over the chips in the grid)
    Column {
        val grid by ListsGrid.on.collectAsState()
        val covers by ListsGrid.covers.collectAsState()
        // one row (2026-12-17, Bronson: the tabs on a line of their own were drawn over the view's chips): the tabs at the left,
        // then the view's three words together and bringing a playlist in, a button at the far end
        // spotify's sign-in lent by the phone has lapsed (it was here once): how to have its tab back; never said to someone who's never used it
        val pass by SpotifyHanded.pass.collectAsState()
        if (pass == null && SpotifyHanded.handedAt > 0) BasicText("your spotify playlists show again once ink music is open on your phone, paired with this computer",
            style = pixel(12.sp, Ink.mid), modifier = Modifier.padding(bottom = 12.dp))
        Row(Modifier.fillMaxWidth().padding(bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            if (tabs.size > 1) Row(horizontalArrangement = Arrangement.spacedBy(22.dp), verticalAlignment = Alignment.CenterVertically) {
                ListsTab.WORDS.filter { it.first in tabs }.forEach { (k, w) -> Word(w, pixel(14.sp, if (k == tab) Ink.ink else Ink.dim), touch = 6.dp) { ListsTab.now.value = k } }
            }
            Spacer(Modifier.weight(1f))
            Row(Modifier.padding(start = 20.dp, end = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Chip("list", !grid && !covers) { ListsGrid.choose(0) }
                Chip("covers", !grid && covers) { ListsGrid.choose(1) }
                Chip("grid", grid) { ListsGrid.choose(2) }
            }
            // a playlist brought in from its link (Import)
            Pill("Import playlist") { open(Page.Import) }
        }
    }
}

/** A list as a tile: its art square, its name and what it holds under it. */
@Composable
private fun ListTile(name: String, said: String, onClick: () -> Unit, more: List<List<Pair<String, () -> Unit>>> = emptyList(),
                     rename: ((String) -> Unit)? = null, art: @Composable () -> Unit) {
    // a list of yours renamed from its right click, its name typed over under the art (2026-11-24, a tester: the grid had no rename)
    var renaming by remember(name) { mutableStateOf(false) }
    WithMenu({ listOf(listOf("open" to onClick) + listOfNotNull(("rename" to { renaming = true }).takeIf { rename != null })) + more }) {
    Column(Modifier.clickable(remember { MutableInteractionSource() }, indication = null, onClick = felt { if (!renaming) onClick() })) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f).background(Ink.black)) { art() }
        Spacer(Modifier.height(8.dp))
        if (renaming && rename != null) RenameField(name, { rename(it); renaming = false }, 15.sp) { renaming = false }
        else UnderCover(name, said)
    }
    }
}

/** A list's art from its songs: four of its records' covers, two by two; fewer records, the first; none, its name. */
@Composable
private fun Mosaic(songs: List<Song>, name: String) {
    // DOT MATRIX: its own cover, the name in Doto over its records' colours in dots (the phone's)
    if (Hand.dots) return DotListCover(songs, name)
    val four = remember(songs) { songs.distinctBy { it.albumId }.take(4) }
    when {
        four.size == 4 -> Column(Modifier.fillMaxSize()) {
            four.chunked(2).forEach { row -> Row(Modifier.weight(1f)) { row.forEach { s -> CoverOf(s, s.album, Modifier.weight(1f).aspectRatio(1f), px = 320, square = true) } } }
        }
        four.isNotEmpty() -> CoverOf(four[0], four[0].album, Modifier.fillMaxSize(), px = 480)
        else -> Lettered(name)
    }
}

/**
 * Lists as a grid (the phone's, 2026-10-30): loved and kept as mosaics of their records; your server's playlists
 * their own art (Navidrome's mosaic); YouTube's lists theirs (YouTube's own made ink's, dithered). The pinned first.
 */
@Composable
private fun ListsTiles(open: (Page) -> Unit, pinned: List<ListEntry>, rest: List<ListEntry>, tabs: List<String>, tab: String) {
    val tubeLists by TubeAccount.playlists.collectAsState()
    val hiddenIds by HiddenLists.ids.collectAsState()
    val shownHidden by HiddenLists.shown.collectAsState()
    val grid = pageGrid()
    @Composable fun Tile(e: ListEntry, isPinned: Boolean) =
        ListTile(e.name, e.said + if (isPinned) "  ·  pinned" else "", e.open, e.more + listOf(pinOption(e.key)), rename = e.rename) { e.art() }
    androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
        androidx.compose.foundation.lazy.grid.GridCells.Adaptive(176.dp), Modifier.fillMaxSize().feather(grid), grid,
        contentPadding = PaddingValues(start = SIDE, end = SIDE, top = 14.dp, bottom = PLAYER_ROOM),
        horizontalArrangement = Arrangement.spacedBy(20.dp), verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }, key = "view") { ListsView(open, tabs, tab) }
        gridItems(pinned, key = { "pin:" + it.key }) { e -> Tile(e, true) }
        // a new one by name after yours, as the list view has it (2026-11-24, a tester: only the list view had it)
        val upToYours = rest.indexOfLast { it.part == "here" || it.part == "smart" || it.part == "" } + 1
        gridItems(rest.take(upToYours), key = { it.key }) { e -> Tile(e, false) }
        if (tab == "all" || tab == "yours") item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }, key = "new") {
            NewList { name -> val m = HereLists.make(name, emptyList()); open(Page.List(m.id, m.name)) }
        }
        gridItems(rest.drop(upToYours), key = { it.key }) { e -> Tile(e, false) }
        // the ones you've hidden, as the list view has them: a dim word at the foot, then them, dim, once asked for
        val hiddenLists = tubeLists.filter { TubeAccount.listId(it) in hiddenIds && (tab == "all" || tab == "youtube") }
        if (hiddenLists.isNotEmpty()) item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }, key = "hidden") {
            Word(if (shownHidden) "hide them again" else "${hiddenLists.size} hidden", pixel(12.sp, Ink.dim), Modifier.padding(vertical = 12.dp), touch = 8.dp) { HiddenLists.shown.value = !shownHidden }
        }
        if (shownHidden) gridItems(hiddenLists, key = { "h" + it.url }) { t ->
            Box(Modifier.alpha(.5f)) {
                ListTile(t.title, "hidden  ·  youtube music", { open(Page.Tube(t)) }, listOf(listOf("show in ink music" to { HiddenLists.set(TubeAccount.listId(t), false) }))) {
                    if (t.art == null) Lettered(t.title) else CoverOf(face(t), t.title, Modifier.fillMaxSize(), px = 480)
                }
            }
        }
    }
}

/** A playlist: its name, its songs in its order, played from there. */
@Composable
fun ListPage(id: String, name: String, open: (Page) -> Unit, onClose: () -> Unit) {
    val covers by ListCovers.on.collectAsState()
    val loved = lovedSongs()
    val keptNow by Offline.kept.collectAsState()
    val here by HereLists.all.collectAsState()
    // bumped when a song is taken out of a server list: read again
    var reread by remember { mutableStateOf(0) }
    val served = Server.playlists.collectAsState().value.any { it.id == id && it.mine }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val songs by produceState<List<Song>?>(null, id, loved, keptNow, here, reread) {
        value = when {
            id == LOVED -> loved
            id == KEPT -> Offline.songs()
            id.startsWith(HereLists.PREFIX) -> HereLists.of(id)?.songs.orEmpty()
            else -> Server.playlist(id)
        }
    }
    // a song found in it (ListFind)
    var find by remember { mutableStateOf("") }
    var sort by remember { mutableStateOf(ListSort.ADDED) }
    val list = pageList()
    // a list of yours: files dropped on the window go into it (Dropped), and files can be added from a folder
    val mine = id.startsWith(HereLists.PREFIX)
    androidx.compose.runtime.DisposableEffect(id) { if (mine) Dropped.into = id; onDispose { if (Dropped.into == id) Dropped.into = null } }
    Column(Modifier.fillMaxSize()) {
        Close(onClose)
        LazyColumn(Modifier.fillMaxSize().feather(list, topSize = 0.dp), list, contentPadding = PaddingValues(start = SIDE, end = SIDE, top = 14.dp, bottom = PLAYER_ROOM)) { cascading {
            item {
                // the traditional header: the cover (a mosaic of four) at the left, the name, its line and the pills at its right
                val s = songs
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(26.dp)) {
                    val faces = s.orEmpty().distinctBy { it.albumId.ifEmpty { it.id } }.take(4)
                    Box(Modifier.size(190.dp).dotShadow().soft()) {
                        if (faces.size >= 4) Column { for (r in 0..1) Row(Modifier.weight(1f)) { for (c in 0..1) Box(Modifier.weight(1f).fillMaxSize()) { faces[r * 2 + c].let { f -> CoverOf(f, f.album.ifEmpty { f.title }, Modifier.fillMaxSize(), px = 300, square = true) } } } }
                        else faces.firstOrNull()?.let { f -> CoverOf(f, f.album.ifEmpty { f.title }, Modifier.fillMaxSize(), px = 400) }
                    }
                    Column(Modifier.weight(1f).height(190.dp), verticalArrangement = Arrangement.SpaceBetween) {
                        Column {
                // loved: ink's red heart beside its name, beating, as the phone's (2026-11-10)
                if (id == LOVED) Row(verticalAlignment = Alignment.CenterVertically) {
                    BasicText(name, style = headline(44.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.width(18.dp))
                    Heartbeat { Sprite(HEART, RED, 6.dp) }
                } else BasicText(name, style = headline(44.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(8.dp))
                // kept on this computer: how much room they take too (and each one's right click lets it go)
                val room = remember(keptNow) { if (id == KEPT) " · ${Offline.bytes() / 1_048_576} mb" else "" }
                BasicText(s?.let { "${it.size} ${if (it.size == 1) "song" else "songs"} · ${clock(it.sumOf { x -> x.duration })}$room" } ?: "reading", style = pixel(12.sp, Ink.mid))
                                        }
                        if (!s.isNullOrEmpty()) {
                    // mix beside play and shuffle, as big (2026-11-17, a tester: it was down among the small words)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PlayShuffle(s)
                        MixWord(name, s, Modifier.padding(start = 10.dp), bold = true)
                    }
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
                if (!s.isNullOrEmpty()) {
                    // a copy of a Spotify playlist, here or on your server: kept in step with it (InStep)
                    if (id.startsWith(HereLists.PREFIX)) InStepLine("here", id, name)
                    else if (Server.playlists.collectAsState().value.any { it.id == id && it.mine }) InStepLine("server", id, name)
                    var copied by remember { mutableStateOf(false) }
                    HeadWords {
                        KeepOffline(s)
                        // the list written out: as words, as a spreadsheet, as a page, a file to share (2026-11-11); one
                        // word with its kinds dropped down (they were five words in a row of their own)
                        DropWord("save as", true, chip = true, rows = listOf(
                            DropRow("text", null, false) { ListOut.save(name, "txt", ListOut.text(s)) },
                            DropRow("a spreadsheet (csv)", null, false) { ListOut.save(name, "csv", ListOut.csv(s)) },
                            DropRow("a page", null, false) { ListOut.save(name, "html", ListOut.html(name, s)) },
                            DropRow("a page with every service", null, false) { ListOut.save("$name, everywhere", "html", ListOut.htmlAll(name, s)) },
                            DropRow("an .inkmusic file", null, false) { ListOut.save(name, "inkmusic", ListOut.inkmusic(name, s)) },
                        ))
                        Chip(if (copied) "links copied" else "copy links", copied) { ListOut.copy(ListOut.links(s)); copied = true }
                        // a list here: let it go (a second click, as remove all's)
                        if (id.startsWith(HereLists.PREFIX)) {
                            var sure by remember { mutableStateOf(false) }
                            LaunchedEffect(sure) { if (sure) { kotlinx.coroutines.delay(3_000); sure = false } }
                            Chip(if (sure) "delete it" else "delete list", sure) {
                                if (!sure) sure = true else { HereLists.delete(id); onClose() }
                            }
                        }
                    }
                }
                // yours: songs from the computer into it, chosen or dropped (2026-11-12, a tester)
                if (mine) Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(26.dp), verticalAlignment = Alignment.CenterVertically) {
                    Word("add files", pixel(13.sp), touch = 8.dp) { chooseFiles { files -> kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch { HereLists.add(id, Dropped.songsOf(files)) } } }
                    BasicText("or drop them here", style = pixel(12.sp, Ink.mid))
                }
                MixProgress(name)
                if (!s.isNullOrEmpty() && s.size > 12) TopArtists(s, find, { find = it })
                Spacer(Modifier.height(14.dp))
            }
            val s = songs.orEmpty()
            // found in it: each song keeps its own place in the list (taking one out is by its place)
            val shown = s.withIndex().filter { matches(it.value, find) }.let { w -> if (sort == ListSort.ADDED) w else when (sort) { ListSort.TITLE -> w.sortedBy { it.value.title.lowercase() }; ListSort.ARTIST -> w.sortedBy { it.value.artist.lowercase() }; ListSort.TIME -> w.sortedByDescending { it.value.duration }; else -> w } }
            val order = shown.map { it.value }
            if (shown.isNotEmpty() || s.size > 8) stickyHeader(key = "head") {
                androidx.compose.foundation.layout.Column(Modifier.blackBleed()) {
                    if (s.size > 8) ListBar(find, { find = it }, shown.size, s.size, sort, { sort = it })
                    if (shown.isNotEmpty()) TableHead()
                }
            }
            itemsIndexed(shown, key = { _, (i, x) -> "$i" + x.id }) { k, (i, x) ->
                SongRow(x, said = "${x.artist}  ·  ${x.album}".lowercase(), open = open, cover = covers, table = true,
                    onRemove = when {
                        id == KEPT -> ({ Offline.remove(listOf(x.id)) })
                        id.startsWith(HereLists.PREFIX) -> ({ HereLists.remove(id, i) })
                        served -> ({ scope.launch { Server.removeFrom(id, i); reread++ } })
                        else -> null
                    }, order = order,
                    onRemoveMany = when {
                        id == KEPT -> ({ many -> Offline.remove(many.map { it.id }) })
                        id.startsWith(HereLists.PREFIX) -> ({ many -> HereLists.removeAll(id, many.map { it.id }) })
                        // from the end, so each place is still where it was counted
                        served -> ({ many -> scope.launch { val ids = many.map { it.id }.toSet(); s.withIndex().filter { it.value.id in ids }.map { it.index }.sortedDescending().forEach { Server.removeFrom(id, it) }; reread++ } })
                        else -> null
                    }) { Player.play(order, k) }
            }
        }}
    }
}

/** The loved list's id among the lists (none of the server's look like it). */
const val LOVED = "~loved"

/** The songs you love, the latest loved first: your library's and the YouTube songs kept with their words. */
@Composable
fun lovedSongs(): List<Song> {
    val ids by Loved.ids.collectAsState()
    val songs by Library.songs.collectAsState()
    val tube by Loved.tube.collectAsState()
    val liked by TubeAccount.liked.collectAsState()
    return remember(ids, songs, tube, liked) {
        (songs.filter { it.id in ids } + tube.filter { it.id in ids } + liked.filter { it.id in ids }).distinctBy { it.id }
            .sortedByDescending { Loved.lovedAt(it) ?: 0L }
    }
}

/**
 * Mixes for you (the phone's, the way it auto-DJs): the artists you play most (else the ones you have most of), each
 * their best-known song on YouTube Music and its radio behind it, the queue's end bringing more as radio does.
 */
object Mixes {
    data class Mix(val name: String, val face: Song, val hit: Song)

    /** Up to eight, each as its artist page is read (kept on disk: at once after the first time). */
    fun of(songs: List<Song>): kotlinx.coroutines.flow.Flow<List<Mix>> = kotlinx.coroutines.flow.flow {
        val since = System.currentTimeMillis() - 90L * 86_400_000
        val played = History.read().filter { it.at >= since }.groupingBy { it.artist.substringBefore(", ").lowercase() }.eachCount()
        val names = songs.filter { !it.station }.groupBy { it.albumArtist.ifBlank { it.artist.substringBefore(", ") } }
            .filterKeys { it.isNotBlank() && it != "unknown" && !it.equals("various artists", true) }
            .entries.sortedByDescending { (name, list) -> (played[name.lowercase()] ?: 0) * 1000 + list.size }.map { it.key }
            // whom you follow first, then whom you play most
            .let { mine -> (Follows.all.value.map { it.name } + mine).distinctBy { it.lowercase() } }.take(8)
        val found = ArrayList<Mix>()
        val t0 = System.nanoTime()
        for (name in names) {
            val t = System.nanoTime()
            val info = kotlinx.coroutines.withTimeoutOrNull(8_000) { Artists.of(name, "").firstOrNull { it != null } }
            if (Log.on) Log.d("mixes: $name ${(System.nanoTime() - t) / 1_000_000} ms (${(System.nanoTime() - t0) / 1_000_000} ms in)${if (info == null) ", none" else ""}")
            info ?: continue
            val hit = info.top.firstOrNull { it.tube } ?: continue
            val face = info.photo?.let { faceSong(name, it, photo = true) } ?: hit
            found += Mix(info.name, face, hit)
            emit(found.toList())
        }
    }.flowOn(kotlinx.coroutines.Dispatchers.IO)

    /** Their song at once, the mix's songs behind it once they're read (a speaker takes the whole queue, so it waits). */
    suspend fun play(m: Mix) {
        if (Casting.on.value != null) {
            val more = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { YouTube.related(m.hit.id) }
            return Player.play(listOf(m.hit) + more)
        }
        Player.play(listOf(m.hit))
        val more = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { YouTube.related(m.hit.id) }
        Player.follow(m.hit, more)
    }
}

/** A year of ink music (or more), on the day: the first song you played here, to play again. */
@Composable
private fun Anniversary(f: History.Heard) {
    val years = Eggs.anniversary(f.at)
    val song = remember(f) { Library.song(f.id) ?: Library.songs.value.firstOrNull { it.title.equals(f.title, true) && it.artist.equals(f.artist, true) } }
    val day = remember(f) { java.text.SimpleDateFormat("d MMMM yyyy", java.util.Locale.ENGLISH).format(java.util.Date(f.at)).lowercase() }
    Column {
        Section(if (years == 1) "A YEAR OF INK MUSIC" else "$years YEARS OF INK MUSIC", "the first song you played here, $day")
        Row(verticalAlignment = Alignment.CenterVertically) {
            CoverOf(song, f.album.ifEmpty { f.title }, Modifier.size(96.dp), px = 300)
            Spacer(Modifier.width(20.dp))
            Column(Modifier.weight(1f)) {
                BasicText(f.title.uppercase(), style = headline(28.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
                BasicText(f.artist.lowercase(), style = pixel(13.sp, Ink.mid))
            }
            song?.let { s -> Pill("PLAY IT AGAIN", filled = true) { Player.play(listOf(s)) } }
        }
    }
}

/** The list of what's kept on the computer ([Offline]), as a list's id. */
const val KEPT = "ink:kept"

/**
 * Songs kept on the computer, to play with no signal: "keep offline"; while they come, "keeping 4 of 12" filling in;
 * all here, "offline" (a click then "remove it", a second lets them go). Nothing for songs that can't be kept.
 */
@Composable
fun KeepOffline(songs: List<Song>) {
    val keepable = remember(songs) { songs.filter { Offline.keepable(it) } }
    if (keepable.isEmpty()) return
    val kept by Offline.kept.collectAsState()
    val keeping by Offline.keeping.collectAsState()
    val here = keepable.count { it.id in kept }
    val coming = keepable.filter { it.id in keeping }
    var sure by remember { mutableStateOf(false) }
    LaunchedEffect(sure) { if (sure) { kotlinx.coroutines.delay(3_000); sure = false } }
    when {
        coming.isNotEmpty() -> {
            val done = (here + coming.sumOf { (keeping[it.id] ?: 0f).toDouble() }.toFloat()) / keepable.size
            Box {
                val text = "keeping $here of ${keepable.size}"
                BasicText(text, style = pixel(14.sp, Ink.dim))
                BasicText(text, style = pixel(14.sp), modifier = Modifier.drawWithContent { clipRect(right = size.width * done) { this@drawWithContent.drawContent() } })
            }
        }
        here == keepable.size -> Chip(if (sure) "remove it" else "offline", true) {
            if (!sure) sure = true else { sure = false; Offline.remove(keepable.map { it.id }) }
        }
        else -> Chip("keep offline", false, act = true) { Offline.keep(keepable) }
    }
}

/**
 * A list with no picture of its own: its name set big in ink's headline on black, from the foot up, a hairline round
 * it (the grey name cover read as a missing picture).
 */
@Composable
private fun Lettered(name: String) {
    if (Hand.dots) return DotListCover(emptyList(), name)
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize().clip(Ink.shape(18.dp)).background(Ink.raised).border(1.dp, Ink.line, Ink.shape(18.dp))) {
        val size = with(androidx.compose.ui.platform.LocalDensity.current) { (maxWidth * .15f).toSp() }
        BasicText(name.uppercase(), style = headline(size).copy(lineHeight = size * 1.02f), maxLines = 4, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.BottomStart).padding(12.dp))
    }
}

/**
 * Your year as a tile: the year big (the minutes under the tile), and along the top edge the line of how far the year
 * has gone, filling as the progress line does.
 */
@Composable
private fun YearArt(minutes: Long) {
    val now = remember { java.time.LocalDate.now() }
    val gone = (now.dayOfYear - 1f) / now.lengthOfYear()
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize().clip(Ink.shape(18.dp)).background(Ink.raised).border(1.dp, Ink.line, Ink.shape(18.dp))) {
        Box(Modifier.fillMaxWidth().height(2.dp).background(Ink.line)) { Box(Modifier.fillMaxWidth(gone).fillMaxSize().background(Ink.ink)) }
        // small (a list's row, covers chosen, #41): its margin and figure in step with it, or the year was cut to "20"
        val small = maxWidth < 120.dp
        val size = with(androidx.compose.ui.platform.LocalDensity.current) { (maxWidth * if (small) .22f else .3f).toSp() }
        Column(Modifier.align(Alignment.BottomStart).padding(if (small) maxWidth * .08f else 12.dp)) {
            BasicText("${now.year}", style = headline(size).copy(lineHeight = size), maxLines = 1, softWrap = false)
        }
    }
}

/** A subtle heartbeat, the phone's: a quick double thump every second and a half, its content gently swelling. */
@Composable
private fun Heartbeat(content: @Composable () -> Unit) {
    val t = androidx.compose.animation.core.rememberInfiniteTransition(label = "beat")
    val scale by t.animateFloat(1f, 1f, androidx.compose.animation.core.infiniteRepeatable(
        androidx.compose.animation.core.keyframes { durationMillis = 1500; 1f at 0; 1.07f at 120; 1f at 250; 1.04f at 360; 1f at 520 }), label = "beat")
    Box(Modifier.graphicsLayer { scaleX = scale; scaleY = scale }) { content() }
}

/**
 * YouTube Music playlists you've hidden (the phone's since 2026-10-30, #1): out of ink music's lists, YouTube untouched;
 * a right-click hides one, and at the lists' foot "N hidden" shows them, dim, to bring one back. Kept by the list's id.
 */
object HiddenLists {
    private val file get() = java.io.File(Home.dir, "youtube-hidden.json")
    val ids = kotlinx.coroutines.flow.MutableStateFlow<Set<String>>(
        runCatching { org.json.JSONArray(file.readText()).let { a -> (0 until a.length()).map { a.getString(it) }.toSet() } }.getOrDefault(emptySet()))
    /** The hidden ones shown at the foot just now (asked for). */
    val shown = kotlinx.coroutines.flow.MutableStateFlow(false)

    fun set(id: String, hidden: Boolean) {
        ids.value = if (hidden) ids.value + id else ids.value - id
        runCatching { file.writeText(org.json.JSONArray(ids.value.toList()).toString()) }
    }
}

/**
 * Finding a song in a list (the phone's since 2026-11-23, asked on r/INKmusic): "find in it" opens a field; the list shows
 * only the songs whose title, artist or record hold every word typed; "clear" brings them all back.
 */
@Composable
fun ListFind(query: String, onQuery: (String) -> Unit) {
    // always open (2026-12-07, Bronson: the search not behind a click)
    androidx.compose.foundation.layout.Column(Modifier.width(420.dp)) {
        val pill = Ink.shape(28.dp)
        Box(Modifier.fillMaxWidth().clip(pill).border(1.dp, Ink.line, pill).padding(horizontal = 20.dp, vertical = 6.dp)) {
            Field("find in it", query, onQuery, "a song, an artist, a record") {}
        }
        if (query.isNotEmpty()) Word("clear", pixel(12.sp, Ink.mid), touch = 6.dp) { onQuery("") }
    }
}

/** The songs holding every word of `query` in their title, artist or record (folded); all for none. */
fun matching(songs: List<Song>, query: String): List<Song> = songs.filter { matches(it, query) }

fun matches(s: Song, query: String): Boolean {
    val words = Search.fold(query).split(' ').filter { it.isNotEmpty() }
    return words.isEmpty() || Search.fold("${s.title} ${s.artist} ${s.album}").let { hay -> words.all { it in hay } }
}

/** How many a narrowed list holds ("3 of 210"). */
@Composable
fun Narrowed(shown: Int, of: Int, query: String) {
    if (query.isNotBlank()) BasicText(if (shown == 0) "none of $of" else "$shown of $of", style = pixel(12.sp, Ink.mid), modifier = Modifier.padding(top = 4.dp))
}

/** A shelf of songs: its name, a line, play all, then each song; a click plays from there. */
@Composable
private fun SongsShelf(title: String, line: String, songs: List<Song>) {
    Column {
        Section(title, line) { Word("play all", pixel(14.sp), touch = 8.dp) { Player.play(songs) } }
        Shelf(songs.size, 150.dp) { each ->
            itemsIndexed(songs, key = { _, s -> s.id }) { i, s ->
                Column(Modifier.width(each).clickable(remember { MutableInteractionSource() }, indication = null, onClick = felt { Player.play(songs, i) })) {
                    CoverOf(s, s.album.ifEmpty { s.title }, Modifier.width(each).aspectRatio(1f), px = 320)
                    Spacer(Modifier.height(8.dp))
                    UnderCover(s.title, s.artist)
                }
            }
        }
    }
}

/** A week's monday finds or friday drops (the phone's FindsShelf): its name, when it came out, play all, then its songs. */
@Composable
private fun FindsShelf(k: Finds.Kind, week: Finds.Week) {
    // the blocked left out (Blocked)
    val shownSongs = week.songs.unblocked { it.title to it.artist }
    val w = remember(week, shownSongs) { week.copy(songs = shownSongs) }
    Column {
        Section(k.title.uppercase(), "${k.line}. this one ${Finds.dated(k, w)}") {
            Word("play all", pixel(14.sp), touch = 8.dp) { Player.play(w.songs) }
        }
        Shelf(w.songs.size, 150.dp) { each ->
            itemsIndexed(w.songs, key = { _, s -> s.id }) { i, s ->
                Column(Modifier.width(each).clickable(remember { MutableInteractionSource() }, indication = null, onClick = felt { Player.play(w.songs, i) })) {
                    CoverOf(s, s.album.ifEmpty { s.title }, Modifier.width(each).aspectRatio(1f), px = 320)
                    Spacer(Modifier.height(8.dp))
                    UnderCover(s.title, s.artist)
                }
            }
        }
    }
}

/** Words over a cover: ink's own light, whatever the look. */
private val ON_ART = androidx.compose.ui.graphics.Color(0xFFF1F0EC)
