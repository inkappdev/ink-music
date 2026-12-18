package app.ink.music

import kotlinx.coroutines.launch
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.async
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.MutableStateFlow

/** Asked to find (⌘F, from anywhere): the find tab, its field ready to type in. */
object Finding {
    val asked = MutableStateFlow(0)
    /** What was typed, kept while the app runs (back from a result, it's there). */
    var query by mutableStateOf("")

    /** What was looked for lately, the latest first (kept as find closes, and as enter plays), eight at most. */
    private val file = java.io.File(Home.dir, "searches.json")
    val recent = MutableStateFlow(runCatching { org.json.JSONArray(file.readText()).let { a -> (0 until a.length()).map { a.getString(it) } } }.getOrDefault(emptyList()))

    fun keep(q: String) {
        val t = q.trim()
        if (t.length < 2) return
        recent.value = (listOf(t) + recent.value.filterNot { it.equals(t, true) }).take(8)
        runCatching { Home.write(file, org.json.JSONArray(recent.value).toString()) }
    }

    fun forget() { recent.value = emptyList(); file.delete() }
}

/**
 * Find, as the phone's: what's typed, among the library's artists, records and songs, your playlists, radio's stations
 * and all YouTube Music has (its artists, records, playlists and songs). Forgiving ([Search]): accents, "&", words in
 * any order. Enter plays the songs found (yours, else YouTube Music's).
 */
@Composable
fun FindTab(open: (Page) -> Unit) {
    val albums by Library.albums.collectAsState()
    val songs by Library.songs.collectAsState()
    val serverLists by Server.playlists.collectAsState()
    val tubeLists by TubeAccount.playlists.collectAsState()
    val asked by Finding.asked.collectAsState()
    val raw = Finding.query.trim()
    // a link from another service pasted (PastedLink: Spotify, Apple Music, Deezer, YouTube): read, then found here by its
    // words, the song or record it was at the top (2026-11-16: Song.link's free API closed, so read here)
    val pasted = PastedLink.isLink(raw)
    val link by androidx.compose.runtime.produceState<PastedLink.Found?>(null, raw) {
        value = null
        if (!pasted) return@produceState
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            PastedLink.read(raw)?.let { f -> f.tubeId?.let { id -> YouTube.byId(id)?.let { s -> f.copy(title = s.title, artist = s.artist) } } ?: f }
        }
    }
    // what it found: its song to play, its record to open; "reading" while it's read, "none" where YouTube Music hasn't it
    val linked by androidx.compose.runtime.produceState<Any>("reading", link, pasted) {
        val f = link ?: run { value = if (pasted) "reading" else "none"; return@produceState }
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val artist = f.artist.substringBefore(", ")
            when {
                f.tubeId != null -> f.tubeId?.let(YouTube::byId)
                f.kind == PastedLink.Kind.SONG -> YouTube.find(f.title, artist)
                else -> YouTube.search("$artist ${f.title}")?.albums?.firstOrNull { Pipe.same(it.title, it.artist, f.title, artist) }
            } ?: "none"
        }
    }
    // searched as its words once read (nothing while it's read: a link's letters find nothing)
    val typed = when { link != null && link!!.title.isNotEmpty() -> "${link!!.artist.substringBefore(", ")} ${link!!.title}"; pasted -> ""; else -> raw }
    val q = Search.fold(typed)
    val artists = remember(albums, songs) { artistsOf(albums, songs) }
    val sorts by Server.artistSort.collectAsState()
    // the library folded once as it changes (accents, symbols: the slow part), then ranked off the main thread at each
    // key, a ranking let go as the next key comes stopping there (2026-12-18: every key folded every song's four fields
    // again on the main thread, the typing itself waiting on it in a big library)
    val folded by androidx.compose.runtime.produceState(Folded(), artists, albums, songs, sorts) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { Folded.of(artists, albums, songs, sorts) }
    }
    val foundArtists by androidx.compose.runtime.produceState(emptyList<ArtistEntry>(), q, folded) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { if (q.isEmpty()) emptyList() else folded.artists.mapNotNull { (a, f) -> ensureActive(); Search.ranked(q, f)?.let { it to a } }.sortedBy { it.first }.map { it.second }.take(8) }
    }
    val foundRecords by androidx.compose.runtime.produceState(emptyList<Album>(), q, folded) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { if (q.isEmpty()) emptyList() else folded.albums.mapNotNull { (a, f) -> ensureActive(); Search.ranked(q, f)?.let { it to a } }.sortedBy { it.first }.map { it.second }.take(16) }
    }
    val foundSongs by androidx.compose.runtime.produceState(emptyList<Song>(), q, folded) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { if (q.isEmpty()) emptyList() else folded.songs.mapNotNull { (s, f) -> ensureActive(); Search.ranked(q, f)?.let { it to s } }.sortedBy { it.first }.map { it.second }.take(60) }
    }
    // your playlists: the server's, and YouTube Music's (signed in)
    val foundLists = remember(q, serverLists) { if (q.isEmpty()) emptyList() else serverLists.mapNotNull { l -> Search.rank(l.name, q)?.let { it to l } }.sortedBy { it.first }.map { it.second }.take(8) }
    val foundTubeLists = remember(q, tubeLists) { if (q.isEmpty()) emptyList() else tubeLists.mapNotNull { l -> Search.rank(l.title, q)?.let { it to l } }.sortedBy { it.first }.map { it.second }.take(8) }
    // asked online as typed (Search.online: the folded words made two titles one, and "愛℃" too short to ask, 2026-11-17),
    // once the typing rests, or at once on enter (asked again, the same words too)
    var forced by remember { mutableStateOf(0) }
    val online = Search.online(typed)
    val seen = remember { intArrayOf(0) }
    val ask by androidx.compose.runtime.produceState<Asked?>(null, online, forced) {
        if (!Search.enough(online)) { value = null; return@produceState }
        if (forced == seen[0]) kotlinx.coroutines.delay(300)
        seen[0] = forced
        value = Asked(online, forced)
    }
    // YouTube Music too; null: it didn't answer (said, so its silence isn't taken for nothing found)
    val tube by androidx.compose.runtime.produceState<TubeFound?>(TubeFound(), ask) {
        value = ask?.let { a -> Asking.tube.one(a, null) { tubeFound(a.text) } } ?: TubeFound()
    }
    // Spotify's songs too, signed in on the phone (its passes handed over): its cleaner answer, each played from YouTube
    // Music (SpotifyFind)
    val spotifyPass by SpotifyHanded.pass.collectAsState()
    val spotify by androidx.compose.runtime.produceState(emptyList<Song>(), ask, spotifyPass != null) {
        value = emptyList()
        val p = spotifyPass ?: return@produceState
        value = ask?.let { a -> Asking.spotify.one(a, emptyList()) { SpotifyFind.songs(a.text, p).orEmpty() } }.orEmpty()
    }
    // radio's stations by that name (ink radio's own first)
    val stations by androidx.compose.runtime.produceState(emptyList<Song>(), ask) {
        value = ask?.let { a -> Asking.stations.one(a, emptyList()) { Stations.search(a.text) } }.orEmpty()
    }
    // youtube.com's own videos (YouTube.videos): songs never put on YouTube Music, apart from its songs; none it already gave
    // (none, set to songs only: SongsOnly)
    val songsOnly by SongsOnly.on.collectAsState()
    val tubeVideosAll by androidx.compose.runtime.produceState(emptyList<Song>(), ask, songsOnly) {
        value = if (songsOnly) emptyList() else ask?.let { a -> Asking.videos.one(a, emptyList()) { tubeVideos(a.text) } }.orEmpty()
    }
    // a YouTube video's id in what's typed ("[VDvX1hzGZN4]", as a file downloaded from YouTube is often named): that video
    val tubeId = if (pasted) null else Search.tubeId(raw)
    val byId by androidx.compose.runtime.produceState<Song?>(null, tubeId) {
        value = tubeId?.let { id -> kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { YouTube.byId(id) } }
    }
    // a stream's own link pasted: played as a station, kept as yours
    val streamed = remember(raw) { if (!pasted && RadioBrowser.isStream(raw)) Stations.of(RadioBrowser.pasted(raw)) else null }
    val found = tube ?: TubeFound()
    // YouTube Music's songs, less those Spotify's found already (the same song shown once, as Spotify said it)
    val tubeSongs = remember(found, byId, spotify) { val shown = spotify.map { it.id }.toSet(); found.songs.filter { it.id != byId?.id && it.id !in shown } }
    val tubeVideos = remember(tubeVideosAll, tubeSongs, byId) {
        val have = (tubeSongs.flatMap { listOf(it.id, Radio.key(it.title, it.artist)) } + listOfNotNull(byId?.id)).toSet()
        tubeVideosAll.filter { it.id !in have && Radio.key(it.title, it.artist) !in have }.take(12)
    }
    val tubeRecords = found.albums
    // its artists, their faces (any you have already shown as yours); else whose its songs and records are
    // (2026-10-29: Mac DeMarco found, no page of his to open)
    val tubeArtists = remember(q, found, foundArtists) {
        if (q.isEmpty()) emptyList()
        else (found.artists.ifEmpty { (found.songs.flatMap { it.artist.split(", ") } + found.albums.map { it.artist }).map { TubeArtist(it.trim(), null) } })
            .filter { a -> a.name.isNotEmpty() && Search.rank(a.name, q) != null && foundArtists.none { it.name.equals(a.name, true) } }
            .distinctBy { it.name.lowercase() }.take(8)
    }
    val tubePlaylists = found.lists
    val focus = remember { FocusRequester() }
    // enter plays what's found: your songs, else YouTube Music's
    val enter = (linked as? Song)?.let { listOf(it) } ?: foundSongs.ifEmpty { tubeSongs }
    // what was looked for, kept as find closes
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { Finding.keep(Finding.query) } }
    // what's typed, big, the cursor at the end of what's there (ready to type in: asked once it's laid out)
    val field = @Composable { big: Boolean ->
        LaunchedEffect(asked, big) { runCatching { focus.requestFocus() } }
        Row(Modifier.then(if (big) Modifier.widthIn(max = 1100.dp) else Modifier), verticalAlignment = Alignment.CenterVertically) {
            if (!big) BasicText("find > ", style = pixel(14.sp, Ink.dim))
            var value by remember { mutableStateOf(TextFieldValue(Finding.query, TextRange(Finding.query.length))) }
            // a recent search chosen: in the field, the cursor at its end
            LaunchedEffect(Finding.query) { if (value.text != Finding.query) value = TextFieldValue(Finding.query, TextRange(Finding.query.length)) }
            Box(Modifier.weight(1f).then(if (big) Modifier.clip(Ink.shape(32.dp)).background(Ink.raised).padding(horizontal = 28.dp, vertical = 18.dp) else Modifier)) {
                if (big && value.text.isEmpty()) BasicText("Find music, artists, stations", style = headline(30.sp, Ink.dim))
                BasicTextField(
                    value, { value = it; Finding.query = it.text }, singleLine = true,
                    textStyle = if (big) headline(30.sp) else pixel(14.sp), cursorBrush = SolidColor(Ink.ink),
                    
                    modifier = Modifier.fillMaxWidth().focusRequester(focus).typing().onPreviewKeyEvent { k ->
                        // esc leaves find from its field too (the field had kept it); a second esc with words in it clears them first
                        if (k.type == KeyEventType.KeyDown && k.key == Key.Escape) { if (Finding.query.isNotEmpty()) Finding.query = "" else Nav.back(); true } else
                        // enter looks now (again, the same words too: what was slow or missed asked afresh); shift and
                        // enter plays what's found (2026-11-17, a tester: enter to search played the first song instead)
                        if (k.type == KeyEventType.KeyDown && k.key == Key.Enter) {
                            Finding.keep(Finding.query)
                            if (k.isShiftPressed) { if (enter.isNotEmpty()) Player.play(enter, 0) } else forced++
                            true
                        } else false
                    },
                )
            }
        }
        Spacer(Modifier.height(if (big) 14.dp else 18.dp))
        if (ask != null && tube == null) BasicText("couldn't reach youtube music; enter asks again", style = pixel(12.sp, Ink.mid))
        else if (ask != null && foundArtists.isEmpty() && foundRecords.isEmpty() && foundSongs.isEmpty() && foundLists.isEmpty() && byId == null && streamed == null &&
            foundTubeLists.isEmpty() && stations.isEmpty() && spotify.isEmpty() && tubeSongs.isEmpty() && tubeVideos.isEmpty() && tubeRecords.isEmpty() && tubeArtists.isEmpty() && tubePlaylists.isEmpty())
            DotEmpty("Nothing called that", "fewer words, or an artist's name")
        else if (big) BasicText(
            if (online.isEmpty()) "your library, radio and youtube music; enter looks, shift enter plays what's found, esc clears"
            else if (foundSongs.isEmpty() && tubeSongs.isNotEmpty()) "enter looks again; shift enter plays youtube music's songs found" else "enter looks again; shift enter plays your songs found",
            style = pixel(12.sp, Ink.mid))
        // what you looked for lately, a click to look again
        val recent by Finding.recent.collectAsState()
        if (q.isEmpty() && recent.isNotEmpty()) {
            Spacer(Modifier.height(14.dp))
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                BasicText("recent", style = pixel(12.sp, Ink.mid), modifier = Modifier.padding(top = 9.dp, end = 6.dp))
                recent.forEach { r -> Chip(r.lowercase(), false, act = true) { Finding.query = r } }
                Word("clear", pixel(12.sp, Ink.mid), Modifier.padding(top = 9.dp, start = 6.dp), touch = 4.dp) { Finding.forget() }
            }
        }
    }
    val records = @Composable { rs: List<Album>, ts: List<TubeAlbum> ->
        Shelf {
            items(rs, key = { it.id }) { a -> RecordTile(a, Modifier.width(160.dp)) { open(Page.Record(a.id)) } }
            items(ts, key = { "ta" + it.url }) { a -> TubeTile(a, Modifier.width(160.dp)) { open(Page.Tube(a)) } }
        }
        Spacer(Modifier.height(10.dp))
    }
    // YouTube Music's artists: their faces in a row, each opening their page
    val faces = @Composable {
        Shelf {
            items(tubeArtists, key = { "f" + it.id.ifEmpty { it.name } }) { a ->
                androidx.compose.foundation.layout.Column(Modifier.width(130.dp).clickable(
                    remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null,
                    onClick = felt { open(Page.Artist(a.name, a.id)) })) {
                    CoverOf(remember(a.face) { a.face?.let { faceSong(a.name, it) } }, a.name, Modifier.fillMaxWidth().aspectRatio(1f), px = 300)
                    Spacer(Modifier.height(8.dp))
                    BasicText(a.name.uppercase(), style = headline(14.sp), maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    BasicText("artist", style = pixel(12.sp, Ink.mid))
                }
            }
        }
        Spacer(Modifier.height(10.dp))
    }
    // your playlists found: the server's and YouTube Music's
    val lists = @Composable {
        foundLists.forEach { l -> ListRow(l) { open(Page.List(l.id, l.name)) } }
        foundTubeLists.forEach { l -> ListRow(Server.Playlist(l.url, l.title, 0, true), said = "on youtube music") { open(Page.Tube(l)) } }
    }
    // the pasted link's song or record, at the top
    val fromLink = @Composable {
        streamed?.let { x ->
            Label("a stream's link")
            SongRow(x, said = "play it as a station") { Player.play(listOf(x)) }
            val kept by KeptStations.all.collectAsState()
            val has = kept.any { it.song.id == x.id }
            Word(if (has) "kept in radio" else "keep it in radio", pixel(13.sp, if (has) Ink.ink else Ink.mid), Modifier.padding(bottom = 6.dp), touch = 8.dp) { KeptStations.toggle(x, "your link") }
        }
        // a video's id typed: that video, first
        byId?.let { x ->
            Label("youtube video $tubeId")
            SongRow(x, said = x.artist.lowercase(), open = open) { Player.play(listOf(x)) }
        }
        if (pasted) {
            Label("from your ${link?.service ?: "link"}")
            when (val x = linked) {
                is Song -> SongRow(x, said = x.artist.lowercase(), open = open) { Player.play(listOf(x)) }
                is TubeAlbum -> records(emptyList(), listOf(x))
                else -> BasicText(when {
                    x == "reading" -> "reading the link"
                    link == null -> "couldn't read that link"
                    else -> "${link!!.title.lowercase()} isn't on youtube music; what's like it, below"
                }, style = pixel(12.sp, Ink.mid), modifier = Modifier.padding(bottom = 10.dp))
            }
        }
    }
    // the first three stations, then the radio tab with these words looked for there, every way (2026-11-17)
    val radio = @Composable {
        stations.take(3).forEachIndexed { i, s -> SongRow(s, said = s.artist.lowercase()) { Player.play(stations.drop(i).take(1)) } }
        Word("more stations", pixel(13.sp, Ink.mid), Modifier.padding(top = 6.dp, bottom = 4.dp), touch = 8.dp) { RadioAsk.look(online) }
    }

    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
        // wide: yours in one column, YouTube Music's in the other, under the typing
        if (maxWidth >= 900.dp) androidx.compose.foundation.layout.Column(Modifier.fillMaxSize().padding(start = SIDE, end = SIDE, top = 6.dp)) {
            field(true)
            Spacer(Modifier.height(10.dp))
            fromLink()
            // nothing of yours found: YouTube Music's take the left, not a blank column beside them
            val noneMine = foundArtists.isEmpty() && foundRecords.isEmpty() && foundLists.isEmpty() && foundTubeLists.isEmpty() && stations.isEmpty() && foundSongs.isEmpty()
            Row(Modifier.fillMaxSize()) {
                val mine = rememberLazyListState()
                if (!noneMine) LazyColumn(Modifier.weight(1f).fillMaxHeight().feather(mine), mine, contentPadding = PaddingValues(bottom = PLAYER_ROOM)) {
                    if (foundArtists.isNotEmpty()) {
                        item { Label("artists") }
                        items(foundArtists, key = { "a" + it.name }) { a -> ArtistRow(a) { open(Page.Artist(a.name)) } }
                    }
                    if (foundRecords.isNotEmpty()) item { Label("records"); records(foundRecords, emptyList()) }
                    if (foundLists.isNotEmpty() || foundTubeLists.isNotEmpty()) item { Label("your playlists"); lists() }
                    if (stations.isNotEmpty()) item { Label("radio"); radio() }
                    if (foundSongs.isNotEmpty()) {
                        item { Label("songs") }
                        itemsIndexed(foundSongs, key = { _, s -> "s" + s.id }) { i, s ->
                            SongRow(s, said = "${s.artist}  ·  ${s.album}".lowercase(), open = open) { Player.play(foundSongs, i) }
                        }
                    }
                }
                if (!noneMine) Spacer(Modifier.width(40.dp))
                val theirs = rememberLazyListState()
                LazyColumn(Modifier.weight(1f).fillMaxHeight().feather(theirs).then(if (noneMine) Modifier.wrapContentWidth(Alignment.Start).width(720.dp) else Modifier), theirs, contentPadding = PaddingValues(bottom = PLAYER_ROOM)) {
                    if (spotify.isNotEmpty()) {
                        item { Label("songs on spotify") }
                        itemsIndexed(spotify, key = { _, s -> "p" + s.id }) { i, s -> SongRow(s, said = "${s.artist}  ·  ${s.album}".lowercase(), open = open) { Player.play(spotify, i) } }
                    }
                    if (tubeArtists.isNotEmpty()) item { Label("artists on youtube music"); faces() }
                    if (tubeRecords.isNotEmpty()) item { Label("records on youtube music"); records(emptyList(), tubeRecords) }
                    if (tubeSongs.isNotEmpty()) {
                        item { Label("songs on youtube music") }
                        itemsIndexed(tubeSongs, key = { _, s -> "t" + s.id }) { i, s -> SongRow(s, said = s.artist.lowercase(), open = open) { Player.play(tubeSongs, i) } }
                    }
                    if (tubePlaylists.isNotEmpty()) item { Label("playlists on youtube music"); records(emptyList(), tubePlaylists) }
                    if (tubeVideos.isNotEmpty()) {
                        item { Label("from youtube videos") }
                        itemsIndexed(tubeVideos, key = { _, s -> "v" + s.id }) { i, s -> SongRow(s, said = s.artist.lowercase(), open = open) { Player.play(tubeVideos, i) } }
                    }
                }
            }
        } else androidx.compose.foundation.layout.Column(Modifier.fillMaxSize()) {
            // the field stays where it is as the results scroll under it (2026-11-17, a tester: back to the top to type again)
            Box(Modifier.padding(start = SIDE, end = SIDE, top = 6.dp)) { field(false) }
            val list = rememberLazyListState()
            LazyColumn(Modifier.fillMaxSize().feather(list), list, contentPadding = PaddingValues(start = SIDE, end = SIDE, bottom = PLAYER_ROOM)) {
                if (pasted || byId != null || streamed != null) item { fromLink() }
                if (foundArtists.isNotEmpty()) {
                    item { Label("artists") }
                    items(foundArtists, key = { "a" + it.name }) { a -> ArtistRow(a) { open(Page.Artist(a.name)) } }
                }
                if (foundRecords.isNotEmpty()) item { Label("records"); records(foundRecords, emptyList()) }
                if (foundLists.isNotEmpty() || foundTubeLists.isNotEmpty()) item { Label("your playlists"); lists() }
                // your songs, the first few; then YouTube Music's (below a whole library's worth of songs, it went unseen);
                // then the rest of yours
                val (first, rest) = foundSongs.take(10) to foundSongs.drop(10)
                if (first.isNotEmpty()) {
                    item { Label("songs") }
                    itemsIndexed(first, key = { _, s -> "s" + s.id }) { i, s ->
                        SongRow(s, said = "${s.artist}  ·  ${s.album}".lowercase(), open = open) { Player.play(foundSongs, i) }
                    }
                }
                if (stations.isNotEmpty()) item { Label("radio"); radio() }
                // Spotify's songs (signed in), then what YouTube Music has: its artists, records, songs, then playlists
                if (spotify.isNotEmpty()) item { Label("songs on spotify") }
                itemsIndexed(spotify, key = { _, s -> "p" + s.id }) { i, s ->
                    SongRow(s, said = "${s.artist}  ·  ${s.album}".lowercase(), open = open) { Player.play(spotify, i) }
                }
                if (tubeArtists.isNotEmpty()) item { Label("artists on youtube music"); faces() }
                if (tubeRecords.isNotEmpty()) item { Label("records on youtube music"); records(emptyList(), tubeRecords) }
                if (tubeSongs.isNotEmpty()) item { Label("songs on youtube music") }
                itemsIndexed(tubeSongs, key = { _, s -> "t" + s.id }) { i, s ->
                    SongRow(s, said = s.artist.lowercase(), open = open) { Player.play(tubeSongs, i) }
                }
                if (tubePlaylists.isNotEmpty()) item { Label("playlists on youtube music"); records(emptyList(), tubePlaylists) }
                if (tubeVideos.isNotEmpty()) item { Label("from youtube videos") }
                itemsIndexed(tubeVideos, key = { _, s -> "v" + s.id }) { i, s ->
                    SongRow(s, said = s.artist.lowercase(), open = open) { Player.play(tubeVideos, i) }
                }
                if (rest.isNotEmpty()) {
                    item { Label("more of your songs") }
                    itemsIndexed(rest, key = { _, s -> "s" + s.id }) { i, s ->
                        SongRow(s, said = "${s.artist}  ·  ${s.album}".lowercase(), open = open) { Player.play(foundSongs, i + first.size) }
                    }
                }
            }
        }
    }
}

/** What find asked online: the words, and which enter (the same words asked again are a new ask). */
private data class Asked(val text: String, val n: Int)

/** The library as find ranks it: each artist, record and song beside its fields folded ([Search.fold]), folded once. */
private class Folded(
    val artists: List<Pair<ArtistEntry, List<String>>> = emptyList(),
    val albums: List<Pair<Album, List<String>>> = emptyList(),
    val songs: List<Pair<Song, List<String>>> = emptyList(),
) {
    companion object {
        fun of(artists: List<ArtistEntry>, albums: List<Album>, songs: List<Song>, sorts: Map<String, String>): Folded {
            // an artist's name folded once, however many songs carry it
            val names = HashMap<String, String>()
            fun f(s: String) = names.getOrPut(s) { Search.fold(s) }
            return Folded(
                artists.map { a -> a to listOfNotNull(f(a.name), sorts[a.name]?.let(::f)) },
                albums.map { a -> a to listOf(Search.fold(a.title), f(a.artist), f(Server.sortOf(a.artist))) },
                songs.map { s -> s to listOf(Search.fold(s.title), f(s.artist), Search.fold(s.album), f(Server.sortOf(s.artist))) },
            )
        }
    }
}

/**
 * Find's online asks, one of each kind out at a time, and each answer kept a while by its words (2026-12-18, the phone's
 * crash on find, an issue): each rest in the typing asked again, and an ask let go still ran to its end (NewPipe's and the
 * web's reads block, deaf to the coroutine's cancelling), so slow typing piled up YouTube searches, each a big page read
 * and parsed at once, against the window's 768 MB. Now a new ask waits on the last of its kind, one let go while it
 * waited never starts, and words asked lately (typed back to, or again) answer at once from what's kept. Enter asks
 * again (its count in the key). A failure is no answer, never the app's end.
 */
private class Asking<T> {
    private val lock = kotlinx.coroutines.sync.Mutex()
    private val kept = object : LinkedHashMap<String, Pair<Long, T>>(16, .75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Pair<Long, T>>) = size > 40
    }

    private fun held(key: String): T? = synchronized(kept) { kept[key]?.takeIf { System.currentTimeMillis() - it.first < KEEP }?.second }

    suspend fun one(asked: Asked, none: T, ask: suspend () -> T): T {
        val key = "${asked.n} ${asked.text}"
        held(key)?.let { return it }
        return lock.withLock {
            held(key)?.let { return@withLock it }
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            val got = try { ask() } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Throwable) { Log.d("find: $e"); return@withLock none }
            // kept only what's an answer: nothing found may be a moment's failure, asked again next time
            if (got != null && (got as? Collection<*>)?.isEmpty() != true) synchronized(kept) { kept[key] = System.currentTimeMillis() to got }
            got
        }
    }

    companion object {
        private const val KEEP = 10 * 60_000L
        val tube = Asking<TubeFound?>()
        val videos = Asking<List<Song>>()
        val spotify = Asking<List<Song>>()
        val stations = Asking<List<Song>>()
    }
}

/**
 * YouTube Music's answer to what's typed, and to its words alone where it has symbols (YouTube can answer a title's
 * symbols with nothing: "ピーナツ ⧸ 可不"), together; best answers first. Null when neither was answered.
 */
private suspend fun tubeFound(text: String): TubeFound? = kotlinx.coroutines.coroutineScope {
    val plain = Search.plain(text).takeIf { it != text && Search.enough(it) }
    val asked = async { YouTube.search(text, all = true) }
    val also = plain?.let { async { YouTube.search(it, all = true) } }
    val a = asked.await(); val b = also?.await()
    if (a == null && b == null) return@coroutineScope null
    TubeFound(
        Search.best(text, (a?.songs.orEmpty() + b?.songs.orEmpty()).distinctBy { it.id }, { it.title }, { it.artist }).take(20),
        Search.best(text, (a?.albums.orEmpty() + b?.albums.orEmpty()).distinctBy { it.url }, { it.title }, { it.artist }).take(12),
        (a?.artists.orEmpty() + b?.artists.orEmpty()).distinctBy { it.name.lowercase() }.take(8),
        (a?.lists.orEmpty() + b?.lists.orEmpty()).distinctBy { it.url }.take(12),
    )
}

/** youtube.com's videos for what's typed and its words alone, together, best answers first. */
private suspend fun tubeVideos(text: String): List<Song> = kotlinx.coroutines.coroutineScope {
    val plain = Search.plain(text).takeIf { it != text && Search.enough(it) }
    val asked = async { runCatching { YouTube.videos(text) }.getOrDefault(emptyList()) }
    val also = plain?.let { async { runCatching { YouTube.videos(it) }.getOrDefault(emptyList()) } }
    Search.best(text, (asked.await() + also?.await().orEmpty()).distinctBy { it.id }, { it.title }, { it.artist })
}

@Composable
fun Label(text: String) {
    // a section's title, read at a glance (2026-12-07, Bronson: "a lot of titles of sections are too small, you just read over them")
    BasicText(text.replaceFirstChar { it.uppercase() }, style = headline(22.sp), modifier = Modifier.padding(top = 22.dp, bottom = 10.dp))
}

/**
 * A playlist YouTube Music made (its mixes and its own playlists: an "RD..." list, or YouTube Music's name on it), not
 * a record's: its stock art stands apart from album art in the dither, as the phone shows them.
 */
val TubeAlbum.branded: Boolean get() = Curation.tubeBranded(url, artist)

/** A YouTube Music record as a tile: its cover (from its link), name and artist; YouTube's own playlists in the dither. */
@Composable
fun TubeTile(a: TubeAlbum, modifier: Modifier, said: String = a.artist, onClick: () -> Unit) {
    WithMenu({ listOf(listOf("open" to onClick, "play" to { playTube(a); Unit }, "shuffle" to { playTube(a, shuffle = true); Unit }, "play next" to { playTube(a, next = true); Unit }), listOf("keep as your list" to { keepTube(a); Unit }, "copy link" to { copyText(tubeLink(a.url)) })) }) {
    androidx.compose.foundation.layout.Column(modifier.clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null, onClick = felt(then = onClick))) {
        if (a.branded && a.art != null) Covered(face(a), Modifier.fillMaxWidth().aspectRatio(1f).soft(), px = 400)
        else CoverOf(face(a), a.title, Modifier.fillMaxWidth().aspectRatio(1f), px = 400)
        Spacer(Modifier.height(8.dp))
        UnderCover(a.title, said)
    }
    }
}

/** Enough of a song to show a YouTube record's cover by. */
fun face(a: TubeAlbum) = Song(id = "yface", path = "", title = a.title, artist = a.artist, album = a.title,
    albumId = "ya" + a.url.hashCode(), albumArtist = a.artist, duration = 0, disc = 1, track = 0, year = 0, art = a.art)

/** A YouTube Music record: its songs read from YouTube Music, played from there. */
@Composable
fun TubeRecordPage(a: TubeAlbum, open: (Page) -> Unit, onClose: () -> Unit) {
    val playlist = a.playlist
    // a song found in a playlist (ListFind)
    var find by remember { mutableStateOf("") }
    var sort by remember { mutableStateOf(ListSort.ADDED) }
    // songs taken out of a playlist of yours on YouTube Music: gone at once, back if it refuses
    var gone by remember(a.url) { mutableStateOf(setOf<String>()) }
    val removing = androidx.compose.runtime.rememberCoroutineScope()
    val ownedLists by TubeAccount.playlists.collectAsState()
    val covers by ListCovers.on.collectAsState()
    // as last read, at once, if it was ever read here; else the songs as each page comes. Read fresh every time, and
    // the fresh list put in once whole (a list grown or changed since). Its play words wait for it whole
    var whole by remember(a.url) { mutableStateOf(false) }
    val songs by androidx.compose.runtime.produceState<List<Song>?>(null, a.url) {
        val kept = YouTube.kept(a)
        if (kept != null) { value = kept; whole = true }
        val fresh = YouTube.read(a) { so -> if (kept == null && so.isNotEmpty()) value = so }
        value = fresh.ifEmpty { kept ?: emptyList() }
        whole = true
    }
    androidx.compose.foundation.layout.Column(Modifier.fillMaxSize()) {
        Close(onClose)
        BoxWithConstraints(Modifier.fillMaxSize().padding(start = SIDE, end = SIDE, top = 16.dp)) {
            // As on a library record, keep the songs full width when the cover would crowd them.
            val stacked = maxWidth < 680.dp
            val head = @Composable {
                val side = if (stacked) 112.dp else 320.dp
                val art = @Composable {
                    if (a.branded && a.art != null) Covered(face(a), Modifier.size(side).soft(), px = 640)
                    else CoverOf(face(a), a.title, Modifier.size(side))
                }
                val details = @Composable {
                    BasicText(a.title.uppercase(), style = headline(if (stacked) 30.sp else 40.sp), maxLines = 4, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    Spacer(Modifier.height(8.dp))
                    // a record's artists, each their own page (2026-11-09: the name was only words here); a playlist's byline
                    // (its maker, "auto playlist") stays words
                    // a playlist's byline only its count ("130 tracks", said again just under): youtube music in its place
                    val by = a.artist.takeUnless { Regex("""^[\d,.]+\s+(tracks?|songs?)$""", RegexOption.IGNORE_CASE).matches(it.trim()) } ?: "youtube music"
                    if (playlist || a.branded) BasicText(by.lowercase(), style = pixel(14.sp))
                    else Row {
                        val names = Artists.named(a.artist)
                        names.forEachIndexed { i, name ->
                            Chip(name.lowercase(), false, Modifier.padding(end = 8.dp)) { open(Page.Artist(name)) }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    BasicText(withDots(songs?.let { s -> if (!whole) "${s.size} songs, reading" else listOf("${s.size} ${if (s.size == 1) "song" else "songs"}", clock(s.sumOf { it.duration })).joinToString("  ·  ") } ?: "reading", 12.sp),
                        style = pixel(12.sp, Ink.mid))
                }
                if (stacked) Row(verticalAlignment = Alignment.CenterVertically) {
                    art()
                    Spacer(Modifier.width(18.dp))
                    androidx.compose.foundation.layout.Column(Modifier.weight(1f)) { details() }
                } else {
                    art()
                    Spacer(Modifier.height(16.dp))
                    details()
                }
                Spacer(Modifier.height(16.dp))
                songs?.takeIf { it.isNotEmpty() && whole }?.let { s ->
                    // a playlist's mix beside play and shuffle: a way to play it too
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PlayShuffle(s)
                        MixWord(a.title, s, Modifier.padding(start = 10.dp), bold = true)
                    }
                    // yours on YouTube Music, a copy of a Spotify playlist: kept in step with it (InStep)
                    if (playlist && TubeAccount.playlists.collectAsState().value.any { TubeAccount.listId(it) == TubeAccount.listId(a) }) InStepLine("youtube", TubeAccount.listId(a), a.title)
                    // the rest small under them, one row of four (2026-11-16, Bronson's screenshot: "the top controls of a
                    // playlist need some work it gets a little messy": seven words of three kinds wrapped onto two rows).
                    // Follow and keep offline, then more: the covers, a copy, its link. Closer than elsewhere, so the
                    // three fit the cover's width (24 dp put more on a line of its own)
                    HeadWords(gap = 16.dp) {
                        // a playlist followed: on your lists, itself, fresh each time (not one of yours on YouTube Music:
                        // those are on your lists already)
                        val tubeLists by TubeAccount.playlists.collectAsState()
                        val followed by FollowedLists.lists.collectAsState()
                        val yoursThere = playlist && tubeLists.any { TubeAccount.listId(it) == TubeAccount.listId(a) } &&
                            followed.none { TubeAccount.listId(it) == TubeAccount.listId(a) }
                        if (playlist && !yoursThere) {
                            val on = followed.any { TubeAccount.listId(it) == TubeAccount.listId(a) }
                            Chip(if (on) "following" else "follow", on) { FollowedLists.set(a, !on) }
                        }
                        KeepOffline(s)
                        // a copy as a list of yours, every song, kept here even if whoever made it takes theirs down
                        // (2026-11-12, a tester: a 300-song playlist found and lost when its owner deleted it); a playlist's
                        // songs' covers, if wanted; its link on YouTube Music onto the clipboard (2026-11-10)
                        val here by HereLists.all.collectAsState()
                        val copy = here.firstOrNull { it.name == a.title && it.songs.size == s.size }
                        var copied by remember(a.url) { mutableStateOf(false) }
                        LaunchedEffect(copied) { if (copied) { kotlinx.coroutines.delay(2_000); copied = false } }
                        DropWord(if (copied) "link copied" else "more", lit = copied, size = 14.sp, chip = true, rows = listOfNotNull(
                            DropRow(if (copy != null) "open your copy" else "keep a copy as your list", null, copy != null) {
                                if (copy != null) open(Page.List(copy.id, copy.name)) else HereLists.make(a.title, s)
                            },
                            DropRow("copy link", null, false) {
                                java.awt.Toolkit.getDefaultToolkit().systemClipboard.setContents(java.awt.datatransfer.StringSelection(tubeLink(a.url)), null)
                                copied = true
                            },
                        ))
                    }
                }
                // the mix as it's found: its tempo beating, the songs dropping in
                MixProgress(a.title)
                // a record's small print (2026-12-07), as the sleeve's
                if (!playlist && whole) songs?.takeIf { it.isNotEmpty() }?.let { sg ->
                    androidx.compose.foundation.layout.Column(Modifier.padding(top = 22.dp).fillMaxWidth().card(28.dp).padding(horizontal = 20.dp, vertical = 16.dp)) {
                        BasicText("About this record", style = headline(15.sp))
                        @Composable fun Fact(k: String, v: String) = Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            BasicText(k, style = pixel(12.sp, Ink.dim), modifier = Modifier.width(84.dp))
                            BasicText(withDots(v, 12.sp), style = pixel(12.sp, Ink.ink), modifier = Modifier.weight(1f))
                        }
                        if (a.year > 0) Fact("year", "${a.year}")
                        Fact("tracks", "${sg.size}")
                        Fact("length", clock(sg.sumOf { it.duration }))
                        Fact("from", "youtube music")
                    }
                }
                if (playlist && whole) songs?.let { TopArtists(it, find, { n -> find = n }) }
            }
            Row(Modifier.fillMaxSize()) {
                if (!stacked) {
                    androidx.compose.foundation.layout.Column(Modifier.width(320.dp).verticalScroll(rememberScrollState()).padding(bottom = PLAYER_ROOM)) { head() }
                    Spacer(Modifier.width(30.dp))
                }
                val list = pageList()
                val s = songs.orEmpty()
                // the songs in their own box, never past what critics said under them (a record's, not a playlist's)
                androidx.compose.foundation.layout.Column(Modifier.weight(1f).fillMaxHeight()) {
                    BoxWithConstraints(Modifier.weight(1f, fill = false).fillMaxWidth()) {
                        // Beside the cover in a small window, put the artist under the song.
                        val table = playlist && maxWidth >= 540.dp
                        LazyColumn(Modifier.fillMaxWidth().feather(list, topSize = if (playlist) 0.dp else TOP_FADE).wrapContentWidth(Alignment.Start).widthIn(max = 1100.dp), list, contentPadding = PaddingValues(start = 10.dp, end = 10.dp, bottom = PLAYER_ROOM)) {
                            if (stacked) item(key = "details") {
                                androidx.compose.foundation.layout.Column(Modifier.fillMaxWidth().padding(bottom = 18.dp)) { head() }
                            }
                            val shown = if (playlist) matching(s.filter { it.id !in gone }, find).inOrder(sort) else s
                            val at = if (playlist) s.withIndex().associate { (i, x) -> x.id to i + 1 } else emptyMap()
                            // the find bar and the table's head pinned together, one header (apart, the head slid under the bar as the list loaded)
                            // Keep the new cover in view at the top when the panel opens. Songs keep their keys.
                            if (playlist) stickyHeader(key = if (stacked) "stacked-head" else "head") {
                                androidx.compose.foundation.layout.Column(Modifier.blackBleed()) {
                                    if (s.size > 8) ListBar(find, { find = it }, shown.size, s.size, sort, { sort = it })
                                    if (table) TableHead(numbered = true)
                                }
                            }
                            itemsIndexed(shown, key = { _, x -> x.id }) { i, x ->
                                SongRow(x, number = if (find.isBlank() && sort == ListSort.ADDED) "${i + 1}" else "${at[x.id] ?: 0}", said = x.artist.takeIf { it != a.artist }?.lowercase(), cover = playlist && covers, table = table, open = open, order = shown,
                                    onRemove = if (playlist && ownedLists.any { TubeAccount.listId(it) == TubeAccount.listId(a) }) ({
                                        gone = gone + x.id
                                        removing.launch { if (!TubeAccount.removeFrom(a, x)) gone = gone - x.id }
                                    }) else null) { Player.play(shown, i) }
                            }
                            // a record's own shelves (2026-12-07, as the library record's): more by them, records like it or fans also like
                            if (!playlist) item(key = "around") { AroundOf(a.url, a.title, a.artist, Library.albums.collectAsState().value, open) }
                        }
                    }
                    if (!playlist) Critics(a.title, a.artist, across = true)
                }
            }
        }
    }
}

/** A record's or playlist's YouTube Music link, from however it was found (a link, its list id, its browse id). */
fun tubeLink(url: String): String {
    Regex("[?&]list=([^&]+)").find(url)?.let { return "https://music.youtube.com/playlist?list=" + it.groupValues[1] }
    if (url.startsWith("http")) return url.replace("://www.youtube.com", "://music.youtube.com").replace("://youtube.com", "://music.youtube.com")
    val id = url.removePrefix("VL")
    return if (id.startsWith("PL") || id.startsWith("OLAK") || id.startsWith("RD")) "https://music.youtube.com/playlist?list=$id"
        else "https://music.youtube.com/browse/$id"
}
