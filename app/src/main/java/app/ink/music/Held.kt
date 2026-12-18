package app.ink.music

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.focusGroup
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/**
 * Held (2026-11-28, Bronson: most people hold a record or a song and expect its options to come up): a song, a record of
 * yours or a YouTube record held anywhere, its options in a sheet risen from the screen's foot, the page dimmed behind,
 * a tap outside or back puts it away. A song's are what its row's held words were (those opened in place till now). Not
 * on a TV: the remote's focus stays in the page, so a song held there opens its words in place as before.
 */
object Held {
    sealed interface What
    data class OfSong(val s: Song, val onRemove: (() -> Unit)? = null) : What
    data class OfRecord(val a: Album) : What
    data class OfTube(val a: TubeAlbum) : What
    /** One of INK's picks (new from your artists, the critics', a genre's): found on YouTube Music when asked for. */
    data class OfPick(val s: Picks.Shown) : What
    /** An artist: your songs by them. */
    data class OfArtist(val name: String, val face: Song?) : What
    /** A station: played, kept among yours or let go (`where` said beside it once kept). */
    data class OfStation(val s: Song, val where: String) : What
    /** A shelf on listen, by its title: pinned to the top, or hidden (#38). */
    data class OfShelf(val key: String) : What
    /** A list: opened, its songs read when asked for (null: none to read here), hidden (YouTube's, null otherwise). */
    data class OfList(val name: String, val said: String, val face: Song?, val open: () -> Unit,
                      val songs: (suspend () -> List<Song>)? = null, val hide: (() -> Unit)? = null,
                      /** Offers keeping its songs as a list of yours. */ val keep: Boolean = false,
                      /** Offers bringing it in and making it on YouTube Music (a Spotify playlist). */ val import: (() -> Unit)? = null,
                      /** Its key among the lists ([PinnedLists]): offers pinning it to the top of them. */ val pin: String? = null) : What

    val what = MutableStateFlow<What?>(null)
    /** A YouTube record's songs read after the sheet's gone (its own scope goes with it). */
    val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main)
    fun song(s: Song, onRemove: (() -> Unit)? = null) { what.value = OfSong(s, onRemove) }
    fun record(a: Album) { what.value = OfRecord(a) }
    fun tube(a: TubeAlbum) { what.value = OfTube(a) }
    fun pick(s: Picks.Shown) { what.value = OfPick(s) }
    fun artist(name: String, face: Song?) { what.value = OfArtist(name, face) }
    fun list(l: OfList) { what.value = l }
    fun station(s: Song, where: String) { what.value = OfStation(s, where) }
    fun shelf(key: String) { what.value = OfShelf(key) }
    fun close() { what.value = null }
}

@Composable
fun HeldSheet(pages: Pages) {
    val held by Held.what.collectAsState()
    // what was held kept while the sheet goes, so its words don't vanish before it does
    val shown = remember { arrayOfNulls<Held.What>(1) }
    held?.let { shown[0] = it }
    if (held != null) androidx.activity.compose.BackHandler { Held.close() }
    AnimatedVisibility(held != null, enter = fadeIn(tween(Motion.ENTER, easing = Motion.expo)), exit = fadeOut(tween(Motion.EXIT, easing = Motion.expo))) {
        Box(Modifier.fillMaxSize().background(Ink.black.copy(alpha = .6f))
            .clickable(remember { MutableInteractionSource() }, indication = null) { Held.close() })
    }
    // a TV: the options at the right, the screen's height, the remote kept in them till one is chosen or back
    if (Device.tv) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterEnd) {
            AnimatedVisibility(held != null,
                enter = androidx.compose.animation.slideInHorizontally(tween(Motion.ENTER, easing = Motion.expo)) { it / 3 } + fadeIn(tween(Motion.ENTER, easing = Motion.expo)),
                exit = androidx.compose.animation.slideOutHorizontally(tween(Motion.EXIT, easing = Motion.expo)) { it / 3 } + fadeOut(tween(Motion.EXIT, easing = Motion.expo))) {
                val w = shown[0] ?: return@AnimatedVisibility
                val into = remember { androidx.compose.ui.focus.FocusRequester() }
                androidx.compose.runtime.DisposableEffect(Unit) { TvKeys.ownLight++; onDispose { TvKeys.ownLight-- } }
                androidx.compose.runtime.LaunchedEffect(w) { kotlinx.coroutines.delay(Motion.ENTER.toLong()); runCatching { into.requestFocus() } }
                // back where the remote was once it's put away (the shelf it was on)
                androidx.compose.runtime.DisposableEffect(Unit) { onDispose { TvKeys.lastShelf?.let { sh -> runCatching { sh.restoreFocusedChild() || sh.requestFocus() } } } }
                Column(Modifier.width(440.dp).fillMaxHeight().padding(vertical = 24.dp).padding(end = 24.dp)
                    .background(Ink.high, Ink.shape(26.dp))
                    .focusRequester(into).focusProperties { onExit = { cancelFocusChange() } }.focusGroup()
                    .verticalScroll(rememberScrollState()).padding(24.dp)) {
                    when (w) {
                        is Held.OfSong -> SongHeld(w, pages)
                        is Held.OfRecord -> RecordHeld(w.a, pages)
                        is Held.OfTube -> TubeHeld(w.a, pages)
                        is Held.OfPick -> PickHeld(w.s, pages)
                        is Held.OfArtist -> ArtistHeld(w, pages)
                        is Held.OfList -> ListHeld(w)
                        is Held.OfStation -> StationHeld(w)
                        is Held.OfShelf -> ShelfHeld(w, pages)
                    }
                }
            }
        }
        return
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        AnimatedVisibility(held != null,
            enter = slideInVertically(tween(Motion.ENTER, easing = Motion.expo)) { it } + fadeIn(tween(Motion.ENTER, easing = Motion.expo)),
            exit = slideOutVertically(tween(Motion.EXIT, easing = Motion.expo)) { it } + fadeOut(tween(Motion.EXIT, easing = Motion.expo))) {
            val w = shown[0] ?: return@AnimatedVisibility
            Column(Modifier.fillMaxWidth().background(Ink.high, Ink.shape(22.dp, 22.dp))
                // the hairline follows the rounded top: the outline, drawn over the curve only
                .drawWithContent {
                    drawContent()
                    clipRect(bottom = 22.dp.toPx()) {
                        drawRoundRect(Ink.line, cornerRadius = androidx.compose.ui.geometry.CornerRadius(if (Ink.square) 0f else 22.dp.toPx()), style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
                    }
                }
                // a tap on the sheet itself isn't one outside it
                .clickable(remember { MutableInteractionSource() }, indication = null) {}
                .windowInsetsPadding(androidx.compose.foundation.layout.WindowInsets.systemBars.union(androidx.compose.foundation.layout.WindowInsets.displayCutout)
                    .only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))) {
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 16.dp)) {
                    when (w) {
                        is Held.OfSong -> SongHeld(w, pages)
                        is Held.OfRecord -> RecordHeld(w.a, pages)
                        is Held.OfTube -> TubeHeld(w.a, pages)
                        is Held.OfPick -> PickHeld(w.s, pages)
                        is Held.OfArtist -> ArtistHeld(w, pages)
                        is Held.OfList -> ListHeld(w)
                        is Held.OfStation -> StationHeld(w)
                        is Held.OfShelf -> ShelfHeld(w, pages)
                    }
                }
            }
        }
    }
}

/** The sheet's head: the cover small, the name, the word under it. */
@Composable
private fun HeldHead(face: Song?, name: String, said: String) {
    // a TV: the cover bigger, soft, on its dotted shadow, the name beside it
    if (Device.tv) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.dotShadow()) { CoverOf(face, name, Modifier.size(96.dp).soft(), px = 240) }
            Spacer(Modifier.width(18.dp))
            Column(Modifier.weight(1f)) {
                BasicText(name.head(), style = headline(24.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (said.isNotBlank()) BasicText(said.lowercase(), style = pixel(14.sp, Ink.mid), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 4.dp))
            }
        }
        Spacer(Modifier.height(20.dp))
        return
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        CoverOf(face, name, Modifier.size(56.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            BasicText(name.head(), style = headline(20.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (said.isNotBlank()) BasicText(said.lowercase(), style = pixel(12.sp, Ink.mid), maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 3.dp))
        }
    }
    Spacer(Modifier.height(14.dp))
}

/**
 * One option on a TV: the whole row the remote's on, lit as a filled pill (ink, the word black), the rest plain words;
 * the lesser ones (going somewhere, lyrics) smaller and dim (2026-12-05: raised boxes each with a ring round the word read
 * as a stack of buttons inside buttons).
 */
@Composable
private fun TvOption(word: String, dim: Boolean, act: () -> Unit) {
    var on by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    val shape = Ink.shape(50)
    // lit as everything is: the one ring (tvRing), the word full
    Box(Modifier.padding(vertical = 4.dp).fillMaxWidth().drawWithContent { drawContent(); if (on) tvRing(1f, androidx.compose.ui.geometry.Offset.Zero, size, size.height / 2) }
        .onFocusChanged { on = it.isFocused }
        .clickable(remember { MutableInteractionSource() }, indication = null) { Held.close(); act() }
        .padding(horizontal = 20.dp, vertical = if (dim) 8.dp else 10.dp)) {
        BasicText(word.head(), style = if (dim) headline(16.sp, if (on) Ink.ink else Ink.mid) else headline(19.sp, if (on) Ink.ink else Ink.mid))
    }
}

/** One option: a big word, the sheet put away as it's done. */
@Composable
private fun Option(word: String, dim: Boolean = false, act: () -> Unit) = if (Device.tv) TvOption(word, dim, act) else
    Box(Modifier.padding(vertical = 2.dp).fillMaxWidth().background(Ink.raised, Ink.shape(14.dp)).padding(horizontal = 16.dp)) {
        Word(word.head(), headline(17.sp, if (dim) Ink.mid else Ink.ink), Modifier.fillMaxWidth().padding(vertical = 5.dp), touch = 6.dp) { Held.close(); act() }
    }

@Composable
private fun SongHeld(h: Held.OfSong, pages: Pages) {
    val s = h.s
    val ctx = LocalContext.current
    HeldHead(s, s.title, s.artist)
    // a TV's short list (2026-12-05): what a sofa does with a song, play it now or soon, more like it, love it, keep it in a
    // list, go to who and what it's from; the phone's keeping offline, paths, lyrics, blocking and its family left there
    if (Device.tv) {
        Option("play") { Playback.play(listOf(s), 0) }
        Option("play next") { Playback.playNext(s) }
        Option("add to queue") { Playback.add(s) }
        if (!s.station && !s.episode) Option("start radio") { Playback.startRadio(s) }
        val lovedIds by Loved.ids.collectAsState()
        if (!s.station && !s.episode) Option(if (s.id in lovedIds) "unlove" else "love") { Loved.toggle(s) }
        if (MyLists.fits(s)) Option("add to playlist") { pages.open(Page.AddTo(s)) }
        h.onRemove?.let { Option("remove") { it() } }
        if (!s.station) Option("go to artist", dim = true) { pages.open(Page.Artist(s.albumArtist.ifBlank { s.artist.substringBefore(", ") })) }
        if (s.album.isNotEmpty() && !s.tube) Option("go to record", dim = true) { pages.open(Page.Record(s.albumId)) }
        return
    }
    Option("play next") { Playback.playNext(s) }
    Option("add to queue") { Playback.add(s) }
    Option("start radio") { Playback.startRadio(s) }
    val lovedIds by Loved.ids.collectAsState()
    Option(if (s.id in lovedIds) "unlove" else "love") { Loved.toggle(s) }
    // any song: your own playlists on the phone take every kind (MyLists)
    if (MyLists.fits(s)) Option("add to playlist") { pages.open(Page.AddTo(s)) }
    // this one picked, and then any others tapped: all of them at once from the bar along the foot (PickBar)
    if (!Device.tv) Option("pick more") { Picking.toggle(s) }
    val account by Server.account.collectAsState()
    val sonic by Server.sonic.collectAsState()
    if (sonic && account != null && Server.idOf(s) != null) Option("path to") { pages.open(Page.Path(s)) }
    if (Offline.keepable(s)) {
        if ((s.server || s.tube) && !s.episode && !s.station) Option("download FLAC") { DownloadSong.save(ctx, s) }
        val kept by Offline.kept.collectAsState()
        if (s.id in kept) Option("not offline", dim = true) { Offline.remove(ctx, listOf(s.id)) }
        else Option("keep offline") { Offline.keep(ctx, listOf(s)) }
    }
    h.onRemove?.let { Option("remove") { it() } }
    if (s.album.isNotEmpty() && !s.tube) Option("go to record", dim = true) { pages.open(Page.Record(s.albumId)) }
    if (!s.station) Option("go to artist", dim = true) { pages.open(Page.Artist(s.albumArtist.ifBlank { s.artist.substringBefore(", ") })) }
    // its words found or typed by hand (WordsPage)
    if (!s.station && !s.episode) Option("lyrics", dim = true) { pages.open(Page.Words(s.title, s.artist)) }
    // the wrong YouTube version playing (a live take, the video): the right one's link pasted in (Versions)
    if (s.tube && YouTubeMusic.available && !Device.tv) Option("youtube version", dim = true) { pages.open(Page.Version(s)) }
    // never suggested again (Blocked), a YouTube song's, last
    if (s.tube && !s.station && !s.episode) {
        if (s.artist.isNotBlank() && s.artist != "unknown") Option("block artist", dim = true) { Blocked.blockArtist(ctx, s.artist) }
        Option("block song", dim = true) { Blocked.blockSong(ctx, s) }
    }
    // its family (the original, its covers, samples, remixes), as its row showed it held
    if (!s.station && !s.episode) SongFamily(s, pages, Modifier.padding(top = 8.dp))
}

@Composable
private fun RecordHeld(a: Album, pages: Pages) {
    HeldHead(a.songs.firstOrNull(), a.title, a.artist)
    Option("play") { Playback.play(a.songs, 0) }
    a.songs.firstOrNull()?.let { first -> Option("start radio") { Playback.startRadio(first) } }
    Option("play next") { Whole.next(a.songs) }
    Option("add to queue") { Whole.queue(a.songs) }
    Option("go to record", dim = true) { pages.open(Page.Record(a.id)) }
    Option("go to artist", dim = true) { pages.open(Page.Artist(a.artist)) }
}

@Composable
private fun TubeHeld(a: TubeAlbum, pages: Pages) {
    HeldHead(remember(a.url) { tubeFace(a) }, a.title, a.artist)
    // its songs read when asked for (as its page reads them)
    fun songs(then: (List<Song>) -> Unit) = Held.scope.launch { YouTubeMusic.album(a).takeIf { it.isNotEmpty() }?.let(then) }
    if (YouTubeMusic.available) {
        Option("play") { songs { Playback.play(it, 0) } }
        Option("start radio") { songs { Playback.startRadio(it.first()) } }
        Option("play next") { songs { Whole.next(it) } }
        Option("add to queue") { songs { Whole.queue(it) } }
    }
    Option("open", dim = true) { pages.open(Page.Tube(a)) }
    if (a.artist.isNotBlank()) Option("go to artist", dim = true) { pages.open(Page.Artist(a.artist.substringBefore(", "))) }
}

@Composable
private fun PickHeld(s: Picks.Shown, pages: Pages) {
    val ctx = LocalContext.current
    val p = s.pick
    HeldHead(s.face, p.title, p.artist)
    // a record picked: its songs; a song: it (found on YouTube Music as the tile's tap finds them)
    fun songs(then: (List<Song>) -> Unit) = Held.scope.launch {
        val found = if (p.record) Picks.record(p)?.let { YouTubeMusic.album(it) } else Picks.song(p.title, p.artist)?.let { listOf(it) }
        found?.takeIf { it.isNotEmpty() }?.let(then)
    }
    if (YouTubeMusic.available) {
        Option("play") { songs { Playback.play(it, 0) } }
        Option("start radio") { songs { Playback.startRadio(it.first()) } }
        Option("play next") { songs { Whole.next(it) } }
        Option("add to queue") { songs { Whole.queue(it) } }
        if (p.record) Option("open", dim = true) { Held.scope.launch { Picks.record(p)?.let { pages.open(Page.Tube(it)) } } }
    }
    if (p.artist.isNotBlank()) Option("go to artist", dim = true) { pages.open(Page.Artist(p.artist.substringBefore(", "))) }
    // its page on inkhome.app (2026-11-23); never shown again, its artist further from you (Fresh)
    if (!Device.tv) Option("send", dim = true) { Held.scope.launch { ShareCard.sendPick(ctx, p.title, p.artist, p.record) } }
    Option("not for me", dim = true) { Fresh.notForMe(ctx, p.artist, Fresh.key(p)) }
}

@Composable
private fun ArtistHeld(h: Held.OfArtist, pages: Pages) {
    HeldHead(h.face, h.name, "")
    val all by Library.songs.collectAsState()
    val theirs = remember(all, h.name) { all.filter { it.albumArtist == h.name || it.artist.substringBefore(", ") == h.name } }
    if (theirs.isNotEmpty()) {
        Option("play") { Playback.play(theirs, 0) }
        Option("shuffle") { Playback.play(theirs.shuffled(), 0) }
        Option("start radio") { Playback.startRadio(theirs.random()) }
        Option("play next") { Whole.next(theirs) }
        Option("add to queue") { Whole.queue(theirs) }
    }
    Option("go to artist", dim = true) { pages.open(Page.Artist(h.name)) }
}

@Composable
private fun ListHeld(h: Held.OfList) {
    HeldHead(h.face, h.name, h.said)
    h.songs?.let { read ->
        fun songs(then: (List<Song>) -> Unit) = Held.scope.launch { runCatching { read() }.getOrNull()?.takeIf { it.isNotEmpty() }?.let(then) }
        Option("play") { songs { Playback.play(it, 0) } }
        Option("shuffle") { songs { Playback.play(it.shuffled(), 0) } }
        Option("play next") { songs { Whole.next(it) } }
        Option("add to queue") { songs { Whole.queue(it) } }
        if (h.keep) Option("keep as a list") { songs { MyLists.make(h.name, it) } }
    }
    if (!Device.tv) h.import?.let { Option("import") { it() } }
    Option("open", dim = true) { h.open() }
    h.pin?.let { k ->
        val pinned = k in PinnedLists.keys.collectAsState().value
        Option(if (pinned) "unpin" else "pin to the top", dim = true) { PinnedLists.flip(k) }
    }
    h.hide?.let { Option("hide", dim = true) { it() } }
}

@Composable
private fun ShelfHeld(h: Held.OfShelf, pages: Pages) {
    val pinned = h.key in ShelfChoices.pinned.collectAsState().value
    BasicText((SHELF_NAMES[h.key] ?: h.key).head(), style = headline(20.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
    BasicText("a shelf on listen", style = pixel(12.sp, Ink.mid), modifier = Modifier.padding(top = 3.dp))
    Spacer(Modifier.height(14.dp))
    Option(if (pinned) "unpin" else "pin to the top") { ShelfChoices.pin(h.key, !pinned) }
    Option("hide") { ShelfChoices.hide(h.key, true) }
    Option("your shelves", dim = true) { pages.open(Page.SettingsPart("music")) }
}

@Composable
private fun StationHeld(h: Held.OfStation) {
    val ctx = LocalContext.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        StationCover(h.s, Modifier.size(56.dp), moving = false)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            BasicText(h.s.title.head(), style = headline(20.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (h.where.isNotBlank()) BasicText(h.where.lowercase(), style = pixel(12.sp, Ink.mid), maxLines = 1, modifier = Modifier.padding(top = 3.dp))
        }
    }
    Spacer(Modifier.height(14.dp))
    Option("play") { Playback.play(listOf(h.s), 0) }
    val kept by KeptStations.all.collectAsState()
    val has = kept.any { it.song.id == h.s.id }
    // kept: among yours on radio (it was a hold till now, with nothing said)
    Option(if (has) "let go" else "keep", dim = has) { KeptStations.toggle(ctx, h.s, h.where) }
}
