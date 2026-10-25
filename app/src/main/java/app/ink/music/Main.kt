package app.ink.music

import android.Manifest
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class Main : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { App() }
    }

    override fun onStart() {
        super.onStart()
        Playback.connect(this)
    }

    override fun onStop() {
        Playback.release()
        super.onStop()
    }
}

/** Clear of the status bar and every cutout, upright or sideways (ink's rule 6). */
private val bars @Composable get() = WindowInsets.statusBars.union(WindowInsets.displayCutout)

@Composable
private fun App() {
    val ctx = LocalContext.current
    var allowed by remember { mutableStateOf(Library.allowed(ctx)) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        allowed = Library.allowed(ctx)
    }
    LaunchedEffect(allowed) { if (allowed) Library.start(ctx) }

    // the pages over the library: a record (pushed in from the right, the iPod's), the player (up)
    var album by rememberSaveable { mutableStateOf<Long?>(null) }
    var playerUp by rememberSaveable { mutableStateOf(false) }
    BackHandler(playerUp) { playerUp = false }
    BackHandler(album != null && !playerUp) { album = null }

    Box(Modifier.fillMaxSize().background(Ink.black)) {
        if (!allowed) {
            Ask { ask.launch(arrayOf(Manifest.permission.READ_MEDIA_AUDIO, Manifest.permission.POST_NOTIFICATIONS)) }
            return@Box
        }
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                LibraryPage(onAlbum = { album = it })
                // the record keeps showing while it slides away
                val last = remember { arrayOf<Long?>(null) }
                androidx.compose.animation.AnimatedVisibility(
                    album != null,
                    enter = slideInHorizontally(tween(Motion.ENTER, easing = Motion.expo)) { (it * .2f).toInt() } + fadeIn(tween(Motion.ENTER, easing = Motion.expo)),
                    exit = slideOutHorizontally(tween(Motion.EXIT, easing = Motion.expo)) { (it * .1f).toInt() } + fadeOut(tween(Motion.EXIT, easing = Motion.expo)),
                ) {
                    (album ?: last[0])?.let { id -> last[0] = id; AlbumPage(id) }
                }
            }
            MiniPlayer(onOpen = { playerUp = true })
        }
        AnimatedVisibility(
            playerUp,
            enter = slideInVertically(tween(Motion.ENTER, easing = Motion.expo)) { (it * .06f).toInt() } + fadeIn(tween(Motion.ENTER, easing = Motion.expo)),
            exit = slideOutVertically(tween(Motion.EXIT, easing = Motion.expo)) { (it * .04f).toInt() } + fadeOut(tween(Motion.EXIT, easing = Motion.expo)),
        ) { PlayerPage(onClose = { playerUp = false }) }
    }
}

/** First run: why ink music asks, then the ask. */
@Composable
private fun Ask(onAllow: () -> Unit) {
    Column(Modifier.fillMaxSize().windowInsetsPadding(bars).navigationBarsPadding().padding(horizontal = 28.dp, vertical = 24.dp)) {
        BasicText("INK MUSIC", style = headline(56.sp))
        Spacer(Modifier.height(18.dp))
        BasicText("your music, the files on this phone. ink music reads them to play them, and nothing leaves the phone.", style = pixel(13.sp, Ink.mid))
        Spacer(Modifier.weight(1f))
        Word("ALLOW", headline(72.sp), touch = 12.dp, onClick = onAllow)
    }
}

/** The library: records as covers (the only colour), or every song as words. */
@Composable
private fun LibraryPage(onAlbum: (Long) -> Unit) {
    val albums by Library.albums.collectAsState()
    val songs by Library.songs.collectAsState()
    val read by Library.read.collectAsState()
    var tab by rememberSaveable { mutableStateOf("albums") }
    val grid = rememberLazyGridState()
    val list = rememberLazyListState()
    Column(Modifier.fillMaxSize().windowInsetsPadding(bars)) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            listOf("albums", "songs").forEach { t ->
                Word(t, pixel(14.sp, if (t == tab) Ink.ink else Ink.dim), Modifier.padding(end = 22.dp), touch = 8.dp) { tab = t }
            }
            Spacer(Modifier.weight(1f))
            BasicText(if (tab == "albums") "${albums.size} records" else "${songs.size} songs", style = pixel(11.sp, Ink.dim))
        }
        when {
            read && songs.isEmpty() -> Column(Modifier.padding(20.dp)) {
                BasicText("NO MUSIC HERE YET", style = headline(32.sp))
                Spacer(Modifier.height(10.dp))
                BasicText("put music in the phone's music folder and it shows here", style = pixel(12.sp, Ink.mid))
            }
            tab == "albums" -> LazyVerticalGrid(
                GridCells.Adaptive(150.dp), state = grid,
                contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(22.dp),
            ) {
                items(albums, key = { it.id }) { a ->
                    Column(Modifier.clickable(remember { MutableInteractionSource() }, indication = null, onClick = felt { onAlbum(a.id) })) {
                        CoverOf(a.songs.first(), a.title, Modifier.fillMaxWidth().aspectRatio(1f))
                        Spacer(Modifier.height(8.dp))
                        BasicText(a.title.uppercase(), style = headline(15.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.height(3.dp))
                        BasicText(a.artist.lowercase(), style = pixel(10.sp, Ink.mid), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            else -> LazyColumn(state = list, contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp)) {
                itemsIndexed(songs, key = { _, s -> s.id }) { i, s -> SongRow(s, onClick = { Playback.play(songs, i) }) }
            }
        }
    }
}

@Composable
private fun SongRow(s: Song, number: String? = null, onClick: () -> Unit) {
    val now by Playback.now.collectAsState()
    val on = now?.song?.id == s.id
    Row(
        Modifier.fillMaxWidth().clickable(remember { MutableInteractionSource() }, indication = null, onClick = felt(then = onClick)).padding(vertical = 9.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        number?.let { BasicText(it, style = pixel(11.sp, if (on) Ink.ink else Ink.dim), modifier = Modifier.width(30.dp).padding(bottom = 3.dp)) }
        Column(Modifier.weight(1f)) {
            BasicText(s.title.uppercase(), style = headline(19.sp, if (on || now == null) Ink.ink else Ink.mid), maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (number == null) BasicText(s.artist.lowercase(), style = pixel(10.sp, Ink.mid), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (s.duration > 0) BasicText(clock(s.duration), style = pixel(11.sp, Ink.dim), modifier = Modifier.padding(start = 12.dp, bottom = 3.dp))
    }
}

/** A record's page: its cover, its name, its songs as words; a tap plays from there. */
@Composable
private fun AlbumPage(id: Long) {
    val albums by Library.albums.collectAsState()
    val a = albums.firstOrNull { it.id == id } ?: return
    LazyColumn(
        Modifier.fillMaxSize().background(Ink.black).windowInsetsPadding(bars),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 24.dp),
    ) {
        item {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                CoverOf(a.songs.first(), a.title, Modifier.size(minOf(maxWidth, 360.dp)))
            }
            Spacer(Modifier.height(18.dp))
            BasicText(a.title.uppercase(), style = headline(36.sp), maxLines = 3, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(8.dp))
            BasicText(a.artist.lowercase(), style = pixel(13.sp, Ink.mid))
            Spacer(Modifier.height(4.dp))
            BasicText(
                listOfNotNull(a.year.takeIf { it > 0 }?.toString(), "${a.songs.size} ${if (a.songs.size == 1) "song" else "songs"}",
                    a.length.takeIf { it > 0 }?.let { "${(it / 60_000).coerceAtLeast(1)} min" }).joinToString("   "),
                style = pixel(11.sp, Ink.dim),
            )
            Spacer(Modifier.height(16.dp))
            Row {
                Word("play", pixel(14.sp), Modifier.padding(end = 26.dp), touch = 8.dp) { Playback.play(a.songs, 0) }
                Word("shuffle", pixel(14.sp, Ink.mid), touch = 8.dp) { Playback.play(a.songs.shuffled(), 0) }
            }
            Spacer(Modifier.height(14.dp))
        }
        itemsIndexed(a.songs, key = { _, s -> s.id }) { i, s -> SongRow(s, number = s.track.takeIf { it > 0 }?.toString() ?: "${i + 1}") { Playback.play(a.songs, i) } }
    }
}

/** A record's cover, or ink's own sleeve with its name when the files carry none. */
@Composable
private fun CoverOf(song: Song?, name: String, modifier: Modifier) {
    val cover = rememberCover(song)
    BoxWithConstraints(modifier) {
        if (cover != null) Image(cover.image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else NameCover(name, maxWidth)
    }
}

/**
 * What's playing, along the foot of the library: the line along the cover's top edge filling
 * with the song in its colour, the cover, the song, play / pause. A tap opens the player.
 */
@Composable
private fun MiniPlayer(onOpen: () -> Unit) {
    val now by Playback.now.collectAsState()
    val n = now ?: return
    val cover = rememberCover(n.song)
    Column(Modifier.fillMaxWidth().background(Ink.black).navigationBarsPadding().padding(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 12.dp)) {
        Line(n, cover?.accent ?: Ink.ink)
        Row(
            Modifier.fillMaxWidth().clickable(remember { MutableInteractionSource() }, indication = null, onClick = felt(then = onOpen)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CoverOf(n.song, n.album.ifEmpty { n.title }, Modifier.size(48.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                BasicText(n.title.uppercase(), style = headline(16.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                BasicText(n.artist.lowercase(), style = pixel(10.sp, Ink.mid), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Word(if (n.playing) "pause" else "play", pixel(14.sp), Modifier.padding(start = 12.dp), touch = 10.dp) { Playback.toggle() }
        }
    }
}

/** The 1 px line filling with the song in the cover's colour (no times: the player has them). */
@Composable
private fun Line(n: Now, accent: androidx.compose.ui.graphics.Color) {
    val pos by androidx.compose.runtime.produceState(n.positionNow(), n) {
        while (true) { value = n.positionNow(); if (!n.moving) break; kotlinx.coroutines.delay(500) }
    }
    val frac = if (n.duration > 0) (pos.toFloat() / n.duration).coerceIn(0f, 1f) else 0f
    Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.line)) {
        Box(Modifier.fillMaxWidth(frac).height(1.dp).background(accent))
    }
}
