package app.ink.music

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.produceState
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.io.File

/**
 * Spotify's home on listen (SpotifyHome), with the passes the phone hands over: its sections as shelves, each thing a
 * tile. A playlist or record plays from YouTube Music (its songs found there as an import's are: yours first); an
 * artist opens their page here.
 */
object SpotifyShelves {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    /** The thing whose songs are being found, so its tile can say so. */
    val finding = MutableStateFlow<String?>(null)
    /** Your own playlists on Spotify, liked songs first (the shelf on listen), as the phone's: empty till read. */
    val mine = MutableStateFlow<List<SpotifyLibrary.Theirs>>(emptyList())

    fun start() {
        SpotifyHome.keepIn(File(Home.cache, "spotify-home.json"))
        SpotifyTaste.keepIn(Home.dir)
        // INK's whole long lists (a public page stops at 100 songs): read through the handed-over sign-in as Spotify's own player reads them,
        // as the phone's CuratorLists does; signed out, the whole lists inkhome.app keeps
        SpotifyLists.reader = { id -> SpotifyHanded.pass.value?.let { pass -> runCatching { SpotifyLibrary.songs(id, pass).map { it.title to it.artist } }.getOrNull() } }
    }

    /** Read again if it's due (home six hours, your taste for similar a day: SpotifyTaste), with the passes there are. */
    fun refresh(pass: SpotifyCanvas.Pass) = scope.launch {
        SpotifyHome.refresh(pass); SpotifyTaste.refresh(pass)
        runCatching { SpotifyLibrary.playlists(pass) }.onFailure { Log.d("spotify playlists: ${it.message}") }.getOrNull()
            ?.let { all -> mine.value = ordered(all.filter { it.name != "Your Episodes" }) }
    }

    /** The lists Spotify remakes on its own (daylist, Discover Weekly...), in this order, then liked songs, then the rest as they came. */
    private val dynamic = listOf("daylist", "discover weekly", "release radar", "on repeat", "repeat rewind", "time capsule")
    internal fun ordered(all: List<SpotifyLibrary.Theirs>): List<SpotifyLibrary.Theirs> {
        fun rank(l: SpotifyLibrary.Theirs): Int {
            val own = l.by.isEmpty() || l.by.equals("spotify", true)
            val d = if (own) dynamic.indexOfFirst { l.name.lowercase().startsWith(it) } else -1
            return when { d >= 0 -> d; l.id == SpotifyLibrary.LIKED_ID -> dynamic.size; else -> dynamic.size + 1 }
        }
        return all.sortedBy(::rank)
    }

    /** A playlist's or record's songs, found on YouTube Music, kept as a list of yours (named as it is). */
    fun keep(item: SpotifyHome.Item) {
        val pass = SpotifyHanded.pass.value ?: return
        scope.launch {
            val said = runCatching { SpotifyHome.songs(item, pass) }.getOrDefault(emptyList())
            val songs = Import.match(said).filterNotNull().distinctBy { it.id }
            if (songs.isNotEmpty()) HereLists.make(item.name, songs)
        }
    }

    /**
     * A playlist's or record's songs, found on YouTube Music, played (shuffled, or next). Played as soon as the first are
     * found (the first two looked for alone, so it starts in a moment, not once all fifty are), the rest added to the
     * queue in their order as they're found; something else played meanwhile, no more added. Next waits for them all
     * (they go in together, in order).
     */
    fun play(item: SpotifyHome.Item, shuffle: Boolean = false, next: Boolean = false, queue: Boolean = false, startAt: Int = 0) {
        val pass = SpotifyHanded.pass.value ?: return
        if (finding.value != null) return
        finding.value = item.uri
        scope.launch {
            try {
                val said = runCatching { SpotifyHome.songs(item, pass) }.onFailure { Log.d("spotify home: ${item.name}: ${it.message}") }
                    .getOrDefault(emptyList()).let { if (shuffle) it.shuffled() else it.drop(startAt) + it.take(startAt) }
                if (queue) {
                    val songs = Import.match(said).filterNotNull().distinctBy { it.id }
                    if (songs.isNotEmpty()) javax.swing.SwingUtilities.invokeLater { songs.forEach(Player::add) }
                    return@launch
                }
                if (next) {
                    val songs = Import.match(said).filterNotNull().distinctBy { it.id }
                    if (songs.isNotEmpty()) javax.swing.SwingUtilities.invokeLater { songs.reversed().forEach { Player.playNext(it) } }
                    return@launch
                }
                val seen = HashSet<String>()
                var first: String? = null
                for (part in listOf(said.take(2)) + said.drop(2).chunked(8)) {
                    val songs = Import.match(part).filterNotNull().filter { seen.add(it.id) }
                    if (songs.isEmpty()) continue
                    if (first == null) {
                        first = songs.first().id
                        javax.swing.SwingUtilities.invokeAndWait { Player.play(songs) }
                        finding.value = null
                    } else {
                        // you've played something else since: it isn't added to
                        Player.queue.value.let { q -> if (q.isNotEmpty() && q.none { it.id == first }) return@launch }
                        javax.swing.SwingUtilities.invokeLater { songs.forEach(Player::add) }
                    }
                }
            } finally { if (finding.value == item.uri) finding.value = null }
        }
    }
}

/** Spotify's sections, each a shelf of its own under listen's (signed in on the phone, and handed over). */
fun LazyListScope.spotifyShelves(sections: List<SpotifyHome.Section>, open: (Page) -> Unit) {
    sections.forEachIndexed { i, sec ->
        item(key = "spotify$i") {
            Column {
                Section(sec.title.uppercase(), if (i == 0) "spotify's, made for you, played from youtube music" else "on spotify")
                Shelf { items(sec.items, key = { it.uri }) { SpotifyTile(it, open) } }
            }
        }
    }
}

/** Your own Spotify playlists, liked songs among them, as a shelf (the phone's, 2026-12-04): a click opens one, a right click its options. */
fun LazyListScope.spotifyMineShelf(lists: List<SpotifyLibrary.Theirs>, open: (Page) -> Unit) {
    item(key = "spotifyMine") {
        Column {
            Section("YOUR SPOTIFY PLAYLISTS", "liked songs and every playlist, played from youtube music")
            Shelf { items(lists, key = { it.id }) { l ->
                SpotifyTile(SpotifyHome.Item(SpotifyHome.Kind.PLAYLIST, "spotify:playlist:${l.id}", l.name,
                    if (l.id == SpotifyLibrary.LIKED_ID) "yours" else l.by.lowercase().let { if (it.isEmpty()) "playlist" else "by $it" }, l.art), open)
            } }
        }
    }
}

/** One thing of Spotify's: its picture, name and a word under it; "finding it" while its songs are found. */
@Composable
private fun SpotifyTile(item: SpotifyHome.Item, open: (Page) -> Unit) {
    val finding by SpotifyShelves.finding.collectAsState()
    val face = remember(item) { item.face() }
    val go = { open(if (item.kind == SpotifyHome.Kind.ARTIST) Page.Artist(item.name) else Page.SpotifyList(item)) }
    WithMenu({
        if (item.kind == SpotifyHome.Kind.ARTIST) listOf(listOf("open" to { open(Page.Artist(item.name)) }))
        else listOf(listOf("play" to { SpotifyShelves.play(item) }, "shuffle" to { SpotifyShelves.play(item, shuffle = true) },
            "play next" to { SpotifyShelves.play(item, next = true) }, "add to queue" to { SpotifyShelves.play(item, queue = true) },
            "keep as a list" to { SpotifyShelves.keep(item) }, "open" to { open(Page.SpotifyList(item)) }))
    }) {
        Column(Modifier.width(170.dp).clickable(remember { MutableInteractionSource() }, indication = null, onClick = felt(then = go))) {
            // a playlist in the print chosen for lists, a record as it is
            // liked songs has no picture on Spotify: ink's own red pixel heart on a plate
            if (item.id == SpotifyLibrary.LIKED_ID) androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth().aspectRatio(1f).soft().background(Ink.raised), Alignment.Center) { Sprite(HEART, RED, 11.dp) }
            else if (item.kind == SpotifyHome.Kind.PLAYLIST && face != null) Covered(face, Modifier.fillMaxWidth().aspectRatio(1f).soft(), px = 400)
            else CoverOf(face, item.name, Modifier.fillMaxWidth().aspectRatio(1f), px = 400)
            Spacer(Modifier.height(8.dp))
            BasicText(item.name.uppercase(), style = headline(14.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
            BasicText(if (finding == item.uri) "finding it on youtube music" else item.said, style = pixel(12.sp, if (finding == item.uri) Ink.ink else Ink.mid),
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/**
 * One of Spotify's songs as a row of the song table ([TableHead]'s columns, as [SongRow] lays them): its record's cover,
 * looked up by its artist and record, its name, artist, record and time; brighter under the mouse, a click plays it.
 */
@Composable
private fun SpotifyRow(x: SpotifyLibrary.Said, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val over by src.collectIsHoveredAsState()
    val face = remember(x) { Song(id = "yspot:${x.artist}:${x.title}", path = "", title = x.title, artist = x.artist, album = x.album,
        albumId = "spot:${x.artist}:${x.album}", albumArtist = x.artist, duration = x.ms, disc = 1, track = 0, year = 0, art = x.art) }
    Row(Modifier.widthIn(max = 1100.dp).fillMaxWidth().hoverable(src)
        .clickable(src, indication = null, onClick = felt(then = onClick)).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        CoverOf(face, x.album.ifEmpty { x.title }, Modifier.size(38.dp).soft(), px = 160)
        Spacer(Modifier.width(14.dp))
        BasicText(x.title, style = pixel(15.sp, if (over) Ink.ink else Ink.mid), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        BasicText(x.artist, style = pixel(13.sp, Ink.mid), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(.7f).padding(end = 12.dp))
        BasicText(x.album, style = pixel(13.sp, Ink.dim), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(.6f).padding(end = 12.dp))
        BasicText(if (x.ms > 0) clock(x.ms) else "", style = pixel(12.sp, Ink.dim), maxLines = 1, softWrap = false, modifier = Modifier.padding(start = 16.dp).width(TIME_COLUMN))
    }
}

/** Its picture as a face (a link, never looked up in the catalogs by its name). */
fun SpotifyHome.Item.face(): Song? = art?.let {
    Song(id = "yface:$uri", path = "", title = name, artist = said, album = name, albumId = "face:$uri",
        albumArtist = said, duration = 0, disc = 1, track = 0, year = 0, art = it)
}

/** One of Spotify's playlists or records opened: its songs as Spotify says them, a click on one played from there. */
@Composable
fun SpotifyListPage(item: SpotifyHome.Item, onClose: () -> Unit) {
    val songs by produceState<List<SpotifyLibrary.Said>?>(null, item.uri) {
        value = withContext(Dispatchers.IO) {
            val pass = SpotifyHanded.pass.value
            if (pass == null) emptyList() else runCatching { SpotifyHome.songs(item, pass) }.getOrDefault(emptyList())
        }
    }
    val finding by SpotifyShelves.finding.collectAsState()
    val face = remember(item) { item.face() }
    val list = pageList()
    var find by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf("") }
    var sort by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(ListSort.ADDED) }
    Column(Modifier.fillMaxSize()) {
        Close(onClose)
        LazyColumn(Modifier.fillMaxSize().feather(list, topSize = 0.dp), list, contentPadding = PaddingValues(start = SIDE, end = SIDE, top = 14.dp, bottom = PLAYER_ROOM)) { cascading {
            item {
                Row(verticalAlignment = Alignment.Bottom) {
                    if (face != null) {
                        val m = Modifier.size(200.dp)
                        if (item.kind == SpotifyHome.Kind.PLAYLIST) Covered(face, m.soft(), px = 600) else CoverOf(face, item.name, m, px = 600)
                        Spacer(Modifier.width(24.dp))
                    }
                    BasicText(item.name.uppercase(), style = headline(56.sp), maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                }
                Spacer(Modifier.height(8.dp))
                val all = songs
                BasicText(
                    if (all == null) "reading it from spotify" else listOf(item.said.takeIf { it.isNotBlank() },
                        "${all.size} ${if (all.size == 1) "song" else "songs"}", "played from youtube music").filterNotNull().joinToString(" · "),
                    style = pixel(12.sp, Ink.mid),
                )
                Spacer(Modifier.height(14.dp))
                if (!all.isNullOrEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.CenterVertically) {
                    Pill("Play", filled = true, small = true) { SpotifyShelves.play(item) }
                    Pill("Shuffle", small = true) { SpotifyShelves.play(item, shuffle = true) }
                    Word("keep as a list", pixel(14.sp, Ink.mid), touch = 8.dp) { SpotifyShelves.keep(item) }
                    if (finding == item.uri) BasicText("finding it on youtube music", style = pixel(12.sp, Ink.ink))
                }
                Spacer(Modifier.height(14.dp))
            }
            // the same table as every other playlist's (2026-12-15, Bronson: "all playlist pages should have same view
            // options"): the find bar and the order pinned over it, then each song's cover, name, artist, record and time.
            // Spotify's songs aren't found on YouTube Music till played, so the rows are drawn here, not as SongRows (whose
            // menus would act on songs that don't exist yet); a click plays from that one
            val all = songs.orEmpty()
            val shown = all.withIndex().filter { (_, x) -> find.isBlank() || listOf(x.title, x.artist, x.album).any { it.contains(find.trim(), ignoreCase = true) } }
                .let { w -> when (sort) { ListSort.TITLE -> w.sortedBy { it.value.title.lowercase() }; ListSort.ARTIST -> w.sortedBy { it.value.artist.lowercase() }; ListSort.TIME -> w.sortedByDescending { it.value.ms }; else -> w } }
            if (shown.isNotEmpty() || all.size > 8) stickyHeader(key = "head") {
                Column(Modifier.blackBleed()) {
                    if (all.size > 8) ListBar(find, { find = it }, shown.size, all.size, sort, { sort = it })
                    if (shown.isNotEmpty()) TableHead()
                }
            }
            items(shown, key = { (i, x) -> "$i" + x.title }) { (i, x) -> SpotifyRow(x) { SpotifyShelves.play(item, startAt = i) } }
        }}
    }
}
