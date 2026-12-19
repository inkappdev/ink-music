@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package app.ink.music

import androidx.compose.runtime.SideEffect
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.navigationBars
import kotlinx.coroutines.flow.first
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import android.Manifest
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.togetherWith
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.EnterTransition
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Velocity
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.async
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.withLock
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.foundation.background
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.clip
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.delay
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.layout.layout
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.animation.core.Animatable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.TextStyle
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.WindowInsetsSides
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.lifecycle.lifecycleScope
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState

/** The screens, by the name the manifest gives them: ".Main" is the default icon's alias to it (AppIcon). */
class Home : Main()

open class Main : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // just your music, read before anything goes online; the places shown
        JustYours.start(this)
        Places.start(this)
        ShelfChoices.start(this)
        lifecycle.addObserver(Sun(this))   // the dim words brighter in sunlight
        Moves.start(this)
        // DOT MATRIX, if it's been turned on: the hand set before anything's drawn
        DotMatrix.start(this)
        MenuStyle.start(this)
        ArtistLook.start(this)
        // a computer's QR code read by the camera: kept before anything, so even a Main closing itself below hands it on
        Computers.take(intent)
        // opened again (the home screen, the notification) over ink music's own screens: those stay
        // as they were (the YouTube sign-in, mid-way), not a second library over them
        if (!isTaskRoot) { finish(); return }
        // a TV never stands upright: the manifest's portrait is the phone's
        Device.tv = isTv(this)
        if (isTv(this)) requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        Paper.start(this)
        Corners.start(this)
        window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Ink.black.toArgb()))
        if (Ink.paper) enableEdgeToEdge(androidx.activity.SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT))
        else enableEdgeToEdge()
        Lyrics.start(this)
        Moments.start(this)
        Looks.start(this)
        Marquees.start(this)
        CoverPrint.start(this)
        ListCovers.start(this)
        ListsGrid.start(this)
        ArtistsGrid.start(this)
        ProviderDirectory.start(filesDir, JustYours.on)
        Loved.start(this)
        YouTubeMusic.attach(this)
        Server.start(this)
        YouTubeAccount.start(this)
        HiddenLists.load(this)
        PinnedLists.load(this)
        FollowedLists.load(this)
        Moving.start(this)
        Receiver.log = { android.util.Log.d("ink-receiver", it) }
        ListenBrainz.start(this)
        LastFm.start(this)
        Offline.start(this)
        KeepLoved.start(this)
        KeepMost.start(this)
        SongsFrom.start(this)
        MyLists.start(this)
        TubeInLibrary.start(this)
        // Spotify's query hashes as last read from its web player (SpotifyQueries); which YouTube song each of its
        // search's songs plays as (SpotifyFind)
        SpotifyQueries.keepIn(java.io.File(cacheDir, "spotify-queries.json"))
        SpotifyFind.start(this)
        // Spotify's home on listen, as last read (SpotifyShelves)
        SpotifyShelves.start(this)
        Placeholder.start(this)
        // INK's whole lists through a Spotify sign-in; the curator's phone given its key by adb (CuratorLists)
        CuratorLists.start(this)
        intent?.getStringExtra("curatorKey")?.let { CuratorLists.setKey(this, it) }
        SongsOnly.start(this)
        // copies of Spotify playlists brought up to date, once a day each, a moment after opening (InStep)
        applicationContext.let { app -> kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch { kotlinx.coroutines.delay(20_000); runCatching { InStep.catchUp(app) } } }
        Pods.start(this)
        Order.start(this)
        Seeds.start(this)
        Fresh.start(this)
        Hints.start(this)
        SetHeard.start(this)
        Stations.curated(this)
        setContent { TvFocus { Box(Modifier.fillMaxSize()) { App(); FlipLayer() } } }
        // the next song's cover (and the last's) ready before it plays (Covers.ahead)
        lifecycleScope.launch { Covers.ahead(this@Main) }
        lifecycleScope.launch { Covers.library(this@Main) }
        // the genres opened most, their editors' songs read ahead (their pages open with them there)
        lifecycleScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            Moods.kept(this@Main)
            GenreSongs.warm(this@Main, Moods.counts.value.entries.sortedByDescending { it.value }.map { it.key }.take(6))
        }
        // casting: the volume buttons, while ink music is open, go to the player's session, which turns the speaker
        // (Android gives them to a session only while it plays, and the phone's own player is paused under a speaker)
        lifecycleScope.launch {
            Casting.volume.map { it != null }.distinctUntilChanged().collect { on ->
                mediaController = Playback.token?.takeIf { on }?.let { android.media.session.MediaController(this@Main, it) }
            }
        }
    }

    /** Open already, and a computer's QR code read by the camera: the pairing page takes it (App). */
    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        Computers.take(intent)
    }

    /** A TV's remote pressed with nothing focused (Compose then hears nothing): the first thing on screen takes focus. */
    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        if (super.dispatchKeyEvent(event)) return true
        val dpad = event.keyCode in android.view.KeyEvent.KEYCODE_DPAD_UP..android.view.KeyEvent.KEYCODE_DPAD_CENTER
        return event.action == android.view.KeyEvent.ACTION_DOWN && dpad && isTv(this) && TvKeys.wake?.invoke() == true
    }

    override fun onStart() {
        super.onStart()
        if (!isTv(this) && !JustYours.on) InkLauncher.visit(this)
        // your listening read again for the orders (lately, most, this hour: what was played since counts)
        Listened.read(this)
        Colours.start(this)
        Levelled.keep(this)
        Playback.connect(this)
        Order.opened()
        // a TV: the phones paired with it listened for (it's their "computer")
        if (isTv(this)) TvHub.start(this)
        // a paired computer: in step now, and every minute while open
        SyncPhone.start(this)
        SyncPhone.open()
        // what's new is new since you were last here; your taste made again
        Fresh.opened(this)
        // this week's monday finds and friday drops (signed in to Spotify)
        Finds.start(this)
    }

    override fun onStop() {
        Fresh.left(this)
        SyncPhone.closed()
        Playback.release()
        Order.left()
        super.onStop()
    }
}

/**
 * The library's order: a to z, or shuffled (a setting). Shuffled, it's new each time the app is
 * opened (fresh, or back after 10 minutes away; not back from a moment in another app), and holds
 * still until then: each record, artist and song has its place by the run's seed, so one added
 * meanwhile slots in without moving the rest.
 */
object Order {
    private val _seed = MutableStateFlow(java.util.Random().nextLong())
    val seed: StateFlow<Long> = _seed
    private var away = 0L

    fun start(c: android.content.Context) { Sorts.start(c) }

    /** Shuffle tapped again: a new order. */
    fun reshuffle() { _seed.value = java.util.Random().nextLong() }

    fun left() { away = android.os.SystemClock.elapsedRealtime() }
    fun opened() {
        if (away != 0L && android.os.SystemClock.elapsedRealtime() - away > 10 * 60_000L) _seed.value = java.util.Random().nextLong()
        away = 0L
    }

    /** `list` in the run's order: each by its own key's place (splitmix64 of the key and the seed). */
    fun <T> of(list: List<T>, seed: Long, key: (T) -> String): List<T> = list.sortedBy { item ->
        var z = key(item).hashCode().toLong() xor seed
        z = (z xor (z ushr 30)) * -0x40a7b892e31b1a47L
        z = (z xor (z ushr 27)) * -0x6b2fb644ecceee15L
        z xor (z ushr 31)
    }
}

/** Clear of the status bar and every cutout, upright or sideways (ink's rule 6). */
val bars @Composable get() = WindowInsets.statusBars.union(WindowInsets.displayCutout)

/** A page over the library. */
sealed interface Page {
    /** A record of yours; [tube], YouTube Music's own of it where it's known (the artist page), for the songs you don't have. */
    data class Record(val id: String, val tube: TubeAlbum? = null) : Page
    data class Artist(val name: String) : Page
    data object Find : Page
    data object Settings : Page
    data class Playlist(val id: String, val name: String) : Page
    /** One of your own playlists, kept on the phone ([MyLists]). */
    data class Mine(val id: String) : Page
    data class Tube(val album: TubeAlbum) : Page
    /** One of Spotify's playlists or records from listen's shelves ([SpotifyListPage]). */
    data class SpotifyList(val item: SpotifyHome.Item) : Page
    data class AddTo(val song: Song) : Page
    /** Several songs picked (Picking), into a playlist. */
    data class AddToMany(val songs: List<Song>) : Page
    /** A music video, watched ([WatchPage]). */
    data class Watch(val clip: MusicVideos.Clip, val list: List<MusicVideos.Clip> = emptyList()) : Page
    /** A YouTube song's version chosen by hand ([VersionPage]). */
    data class Version(val song: Song) : Page
    data class Path(val song: Song) : Page
    data object Loved : Page
    data object Year : Page
    /** The charts (ChartsPage), and one of them. */
    data object ChartsAll : Page
    data class Chart(val chart: Charts.Chart) : Page
    /** New releases and moods & genres, from listen's three ways in (Doors). */
    data object NewReleases : Page
    data object AllMoods : Page
    data object Pick : Page
    data object InkRadio : Page
    data object Ink : Page
    data class TubeList(val list: app.ink.music.TubeList) : Page
    data class TubeArtist(val artist: app.ink.music.TubeArtist) : Page
    data class Weekly(val week: Int) : Page
    data object Kept : Page
    /** A smart playlist (SmartLists): its songs, filled from its rules as it opens. */
    data class Smart(val id: String) : Page
    /** A smart playlist made or changed: null, a new one. */
    data class SmartEdit(val id: String?) : Page
    data object Import : Page
    /** The import, one of your Spotify playlists already picked (its long-press menu, the shelf): read, found, made on YouTube Music. */
    data class ImportOf(val id: String, val name: String) : Page
    data object Equalizer : Page
    data object HandOver : Page
    /** A song's words found or typed by hand (WordsPage). */
    data class Words(val title: String, val artist: String) : Page
    /** Every song heard in the DJ sets you've played (FromSets). */
    data object FromSets : Page
    data class Mood(val mood: TubeMood) : Page
    data class Festival(val name: String) : Page
    data class SettingsPart(val part: String) : Page
    /** A podcast ([ShowPage]); `first`, the show as it was found, shown while its feed is read. */
    data class Show(val feed: String, val first: Podcasts.Show? = null) : Page {
        override fun equals(other: Any?) = other is Show && other.feed == feed
        override fun hashCode() = feed.hashCode()
    }
}

/** Where the library's pages go: pushed in from the right, back out to the right (the iPod's). */
class Pages(private val beforeOpen: () -> Unit = {}) {
    val stack = mutableStateListOf<Page>()
    var forward by mutableStateOf(true)
    /** What's typed in find: opened afresh it's empty; come back to it from a result and it's as you left it. */
    var query by mutableStateOf("")
    /** Opened: on top; a page of the browsing already in the stack is gone back to, not stacked again (going in circles). */
    fun open(p: Page) {
        beforeOpen()
        val at = stack.indexOf(p)
        if (at >= 0 && p.browsing()) { forward = false; while (stack.size > at + 1) stack.removeAt(stack.lastIndex); return }
        forward = true; if (p == Page.Find) query = ""; stack.add(p)
    }
    /** Back (Android's): one page. */
    fun back() { forward = false; stack.removeLastOrNull() }
    /**
     * Close (the arrow, or pulled down): the page and the browsing that led to it, artist to record to artist, back to
     * where it began (the library, find, a list; a tester got lost pages deep, closing one at a time). Any other page
     * (settings, add to a playlist) just itself.
     */
    fun close() {
        forward = false
        if (stack.lastOrNull()?.browsing() != true) { stack.removeLastOrNull(); return }
        while (stack.lastOrNull()?.browsing() == true) stack.removeAt(stack.lastIndex)
    }
}

/** A page of browsing: one music leads to another from (an artist, a record, a playlist, YouTube's). */
private fun Page.browsing() = this is Page.Artist || this is Page.TubeArtist || this is Page.Record || this is Page.Tube ||
    this is Page.Playlist || this is Page.TubeList || this is Page.Mine

@Composable
private fun App() {
    val ctx = LocalContext.current
    var allowed by remember { mutableStateOf(Library.allowed(ctx)) }
    val welcomed by Seeds.welcomed.collectAsState()
    LaunchedEffect(allowed) { if (allowed) Library.start(ctx) }
    // what plays found in the library once it's read (its cover, its record)
    val library by Library.songs.collectAsState()
    LaunchedEffect(library) { Playback.refresh() }

    var playerUp by rememberSaveable { mutableStateOf(false) }
    val pages = remember { Pages { playerUp = false } }
    // a computer's QR code read by the phone's own camera: its pairing page, on top (it pairs from there)
    val scanned by Computers.scanned.collectAsState()
    LaunchedEffect(scanned) { if (scanned != null && pages.stack.lastOrNull() != Page.HandOver) pages.open(Page.HandOver) }
    // what plays on another device, opened from its bar ([RemotePlayerPage])
    var remoteUp by remember { mutableStateOf(false) }
    BackHandler(playerUp) { playerUp = false }
    // a page asked for from inside the player (up next's record and artist): the player down, the page up
    val asked by Opening.asked.collectAsState()
    LaunchedEffect(asked) { asked?.let { playerUp = false; pages.open(it); Opening.asked.value = null } }
    // a TV: a song, a record, a mix begun from the sofa brings the player up (as ink tv shows what starts playing)
    if (onTv()) LaunchedEffect(Unit) {
        var seen = Playback.begun.value
        Playback.begun.collect { if (it != seen) { seen = it; playerUp = true } }
    }
    BackHandler(pages.stack.isNotEmpty() && !playerUp) { pages.back() }
    // songs being picked: back lets them go (before it closes the page they're on)
    val picking = Picking.picked.collectAsState().value.isNotEmpty()
    BackHandler(picking && !playerUp) { Picking.clear() }

    Box(Modifier.fillMaxSize().background(Ink.black)) {
        // the first open: ink music before anything is asked
        if (!welcomed) {
            Welcome(onAllowed = { allowed = true }, onDone = {})
            return@Box
        }
        // everything scrolls on under the mini player, which shows it frosted
        val frost = rememberHazeState()
        var foot by remember { mutableStateOf(0.dp) }
        val density = LocalDensity.current
        CompositionLocalProvider(LocalFoot provides foot) {
            Box(Modifier.fillMaxSize().hazeSource(frost)) {
                // the library stays built under the pages (never thrown away to show one)
                // a TV: the library under a page (or the player) takes no focus, and the remote starts afresh on what's
                // in front (its focus was left on the cover that opened it, under the page)
                val covered = pages.stack.isNotEmpty() || playerUp
                val tv = onTv()
                // (the player takes it itself, on play)
                val libraryFocus = rememberTvStart()
                val pageFocus = rememberTvStart()
                TvRefocus(pages.stack.size, playerUp, after = Motion.ENTER + 320L) { if (playerUp) null else if (pages.stack.isEmpty()) libraryFocus else pageFocus }
                Box(if (tv) Modifier.covered(covered, libraryFocus) else Modifier) {
                    CompositionLocalProvider(LocalTvStart provides libraryFocus) {
                        LibraryPage(pages, backHome = pages.stack.isEmpty() && !playerUp, onPlayer = { playerUp = true })
                    }
                }
                // the pages too, while the player is up over them
                androidx.compose.animation.SharedTransitionLayout(if (tv) Modifier.covered(playerUp, pageFocus) else Modifier) { val shared = this
                CompositionLocalProvider(LocalTvStart provides pageFocus) {
                // each page's scroll kept while it's under another (back from a list opened on a genre's page went to
                // the page's top, 2026-11-08: PageScroll), by its place in the stack; let go once it's closed
                LaunchedEffect(pages.stack.toList()) {
                    val now = pages.stack.mapIndexed { i, pg -> "$i:${pg.hashCode()}" }.toSet()
                    PageScroll.kept.keys.retainAll(now)
                }
                AnimatedContent(
                    targetState = pages.stack.lastOrNull(),
                    transitionSpec = {
                        val f = pages.forward
                        val pageToPage = initialState != null && targetState != null
                        when {
                            // moving less: a page just fades in, and out
                            Moves.less.value -> ContentTransform(fadeIn(tween(Motion.FADE)), fadeOut(tween(Motion.EXIT)))
                            // forward, page over page: the new one comes in on top (its rows then cascade), the old one
                            // stays whole under it till it's covered (both fading showed the library through them)
                            f && pageToPage -> ContentTransform(
                                // solid almost at once (a slower fade crossed its words with the old page's)
                                slideInHorizontally(tween(Motion.ENTER, easing = Motion.expo)) { (it * .12f).toInt() } + fadeIn(tween(90)),
                                fadeOut(tween(1, delayMillis = Motion.ENTER)),
                                targetContentZIndex = 1f,
                            )
                            // back, page from page: the one under is simply there, the one leaving slides off over it
                            !f && pageToPage -> ContentTransform(
                                EnterTransition.None,
                                slideOutHorizontally(tween(Motion.EXIT, easing = Motion.expo)) { (it * .12f).toInt() } + fadeOut(tween(Motion.EXIT)),
                                targetContentZIndex = -1f,
                            )
                            // to or from the library: as before, pushed in from the right and back to the right
                            else -> ContentTransform(
                                slideInHorizontally(tween(Motion.ENTER, easing = Motion.expo)) { if (f) (it * .2f).toInt() else -(it * .1f).toInt() } +
                                    fadeIn(tween(Motion.ENTER, easing = Motion.expo)),
                                slideOutHorizontally(tween(Motion.EXIT, easing = Motion.expo)) { if (f) -(it * .1f).toInt() else (it * .1f).toInt() } +
                                    fadeOut(tween(Motion.EXIT, easing = Motion.expo)),
                            )
                        }
                    },
                    label = "pages",
                ) { p ->
                    val opened = remember(p) { if (pages.forward) android.os.SystemClock.uptimeMillis() else 0L }
                    // back, one page, where close would take more: a page of browsing over another (2026-11-07: an
                    // artist's fans also like, then another, and only the down arrow, all the way out)
                    val at = pages.stack.indexOf(p)
                    val back: (() -> Unit)? = if (p != null && p.browsing() && at > 0 && pages.stack[at - 1].browsing()) ({ pages.back() }) else null
                    CompositionLocalProvider(LocalOpened provides opened, LocalShared provides shared, LocalPageScope provides this, LocalBack provides back,
                        LocalPageKey provides (if (at >= 0) "$at:${p.hashCode()}" else null)) {
                    when (p) {
                        null -> Box(Modifier.fillMaxSize())
                        is Page.Record -> RecordPage(p.id, pages, p.tube)
                        is Page.Artist -> ArtistPage(p.name, pages)
                        Page.Find -> FindPage(pages.query, { pages.query = it }, pages)
                        // a TV's settings: one short page (TvSettingsPage)
                        Page.Settings -> if (onTv()) TvSettingsPage(pages) else SettingsPage(pages)
                        is Page.Playlist -> PlaylistPage(p.id, p.name, pages)
                        is Page.Mine -> MinePage(p.id, pages)
                        is Page.Tube -> TubeAlbumPage(p.album, pages)
                        is Page.SpotifyList -> SpotifyListPage(p.item, pages)
                        is Page.AddTo -> AddToPage(p.song, pages)
                        is Page.AddToMany -> AddToList(p.songs, onDone = { pages.back(); Picking.clear() }, onClose = { pages.close() }, page = true)
                        is Page.Watch -> WatchPage(p.clip, p.list, pages)
                        is Page.Version -> VersionPage(p.song, pages)
                        is Page.Path -> PathPage(p.song, pages)
                        Page.Loved -> LovedPage(pages)
                        Page.Year -> YearPage(pages)
                        Page.ChartsAll -> ChartsPage(pages)
                        is Page.Chart -> ChartPage(p.chart, pages)
                        Page.NewReleases -> NewReleasesPage(pages)
                        Page.AllMoods -> AllMoodsPage(pages)
                        Page.Pick -> ArtistPicker("Your artists", skip = false) { pages.back() }
                        Page.InkRadio -> InkRadioPage(pages)
                        Page.Ink -> InkPage(pages)
                        is Page.TubeList -> TubeListPage(p.list, pages)
                        is Page.TubeArtist -> ArtistPage(p.artist.name, pages, p.artist.id)
                        is Page.Weekly -> WeeklyPage(p.week, pages)
                        Page.Kept -> KeptPage(pages)
                        Page.FromSets -> FromSetsPage(pages)
                        is Page.Smart -> SmartPage(p.id, pages)
                        is Page.SmartEdit -> SmartEditPage(p.id, pages)
                        Page.Import -> ImportPage(pages)
                        is Page.ImportOf -> ImportPage(pages, SpotifyLibrary.Theirs(p.id, p.name, ""))
                        Page.Equalizer -> EqualizerPage(pages)
                        Page.HandOver -> HandOverPage(pages)
                        is Page.Words -> WordsPage(p.title, p.artist, pages)
                        is Page.Mood -> MoodPage(p.mood, pages)
                        is Page.Festival -> FestivalPage(p.name, pages)
                        is Page.Show -> ShowPage(p.feed, p.first, pages)
                        is Page.SettingsPart -> if (p.part == "look") LookPage(pages) else SettingsPage(pages, p.part)
                    }
                    }
                }
                }
                }
            }
        }
        // stopped, the player sinks all the way off the screen as the music fades (a quarter second), the song and
        // the page going together; closed any other way, the quick fade. The mini player goes at once, under it
        // (left to go by itself it went a beat after the player had: two goings), and is back when something plays
        var stopping by remember { mutableStateOf(false) }
        // only for the sink itself: a second on, it's stopped and the mini player's own rule keeps it away (left till
        // playing was seen to start, a start not seen kept it hidden while a song played)
        LaunchedEffect(stopping) { if (stopping) { delay(1_000); stopping = false } }
        // the bar under the mini player, on the library's own page only (not a TV, not while songs are picked)
        val barMode = MenuStyle.bottom.collectAsState().value && !onTv() && TabBarState.tabs.isNotEmpty() && pages.stack.isEmpty() && !picking
        SideEffect { TabBarState.mode = barMode }
        // a TV: the mini player tucks into the rail's empty foot at the left, so the pages keep the whole height (no foot)
        // above that black, the page goes from sharp to a little out of focus over its last 28 dp, as it does under the top bars,
        // so it ends in a soft edge and not a cut (2026-12-09)
        if (!onTv()) Box(Modifier.align(Alignment.BottomCenter).padding(bottom = foot).fillMaxWidth().height(28.dp).softEdge(frost, towardBottom = true))
        // (2026-12-09) a phone: black behind the whole foot, so the page no longer shows through the gap between the mini player and the bar
        Column((if (onTv()) Modifier.align(Alignment.BottomStart).width(TV_RAIL) else Modifier.align(Alignment.BottomCenter).background(Ink.black))
            .onSizeChanged { if (!Device.tv) { foot = with(density) { it.height.toDp() }; TvKeys.footPx = it.height.toFloat() } }) {
        Box {
            // a TV: only while something plays; paused or stopped it was in the way (2026-11-03), and "now
            // playing" at the top is the way back to the player
            val here = Playback.now.collectAsState().value
            val playingNow = here?.playing == true
            // nothing playing here, something on another ink device: that, live, steered from here ([Everywhere])
            // (paused there: only while nothing waits here either, the mini player's own song, as it shows one)
            val landscape = sideways()
            val elsewhere = Everywhere.remote.collectAsState().value?.takeIf { it.showsInBar(here, landscape) }
            // songs picked: what to do with them all, in the mini player's place
            // a TV: a page opened over the library takes the whole screen, the rail and its foot too (2026-12-05: the
            // card sat over a record's buttons and songs); back on the library, it's there again
            val paged = onTv() && pages.stack.isNotEmpty()
            if (picking && !playerUp) PickBar(pages)
            else if (paged) Unit
            else if (!stopping && elsewhere != null) Box(if (onTv()) Modifier.covered(playerUp) else Modifier) { RemoteMini(frost, elsewhere, onOpen = { remoteUp = true }) }
            else if (!stopping && !landscape && (!onTv() || playingNow)) Box(if (onTv()) Modifier.covered(playerUp) else Modifier) { MiniPlayer(frost, onOpen = { playerUp = true }) }
        }
        if (barMode) {
            AnimatedVisibility(!TabBarState.away,
                enter = androidx.compose.animation.expandVertically(tween(Motion.ENTER, easing = Motion.expo), expandFrom = Alignment.Top) + fadeIn(tween(Motion.ENTER, easing = Motion.expo)),
                exit = androidx.compose.animation.shrinkVertically(tween(Motion.EXIT, easing = Motion.expo), shrinkTowards = Alignment.Top) + fadeOut(tween(Motion.EXIT, easing = Motion.expo)),
            ) { TabBar(frost, pages) }
            // the system's bar under it all, on black
            if (!TabBarState.away || TabBarState.miniUp) Spacer(Modifier.fillMaxWidth().background(Ink.black).windowInsetsBottomHeight(WindowInsets.navigationBars))
        }
        }
        // the mini player's card grows into the player and sinks back into it (the soft look, 2026-12-04): the page is
        // clipped to a rounded box that opens from the card's place to the whole screen, its words coming in as it goes
        val grow by androidx.compose.animation.core.animateFloatAsState(if (playerUp) 1f else 0f, tween(if (playerUp) Motion.ENTER + 80 else CLOSE_MS, easing = Motion.expo), label = "grow")
        val lessMotion by Moves.less.collectAsState()
        androidx.compose.animation.AnimatedVisibility(
            playerUp,
            enter = if (stopping || lessMotion) slideInVertically(tween(Motion.ENTER, easing = Motion.expo)) { (it * .06f).toInt() } + fadeIn(tween(Motion.ENTER, easing = Motion.expo)) else androidx.compose.animation.EnterTransition.None,
            exit = if (stopping) slideOutVertically(tween(STOP_MS, easing = Motion.expo)) { it } + fadeOut(tween(STOP_MS, delayMillis = STOP_MS / 2))
                else if (lessMotion) slideOutVertically(tween(Motion.EXIT, easing = Motion.expo)) { (it * .04f).toInt() } + fadeOut(tween(Motion.EXIT, easing = Motion.expo))
                else fadeOut(tween(40, delayMillis = CLOSE_MS), targetAlpha = 0f),
        ) {
            val morph = !lessMotion && !stopping
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val g = if (morph) grow else 1f
                val density = androidx.compose.ui.platform.LocalDensity.current
                // the card's place from the foot as it stands (the bar under it or not)
                val cardTop = (maxHeight - foot + BAND).coerceAtLeast(0.dp)
                val under = (foot - BAND - 100.dp).coerceAtLeast(0.dp)
                Box(Modifier
                    .padding(start = (12 * (1 - g)).dp, end = (12 * (1 - g)).dp, top = cardTop * (1 - g), bottom = under * (1 - g))
                    .clip(Ink.shape((28 * (1 - g)).dp))
                    // clear at first, so the card it grows from still shows (a black box over it was a blank frame)
                    .background(Ink.black.copy(alpha = if (morph) (g / .25f).coerceIn(0f, 1f) else 1f))
                ) {
                    Box(Modifier.fillMaxSize().graphicsLayer { alpha = if (morph) ((g - .04f) / .5f).coerceIn(0f, 1f) else 1f }) {
                        PlayerPage(onClose = { playerUp = false }, onOpen = { playerUp = false; pages.open(it); if (it == Page.Find) OnAirSong.take()?.let { q -> pages.query = q } }, onStop = { stopping = true; playerUp = false })
                    }
                }
            }
        }
        val remote = Everywhere.remote.collectAsState().value
        LaunchedEffect(remote == null) { if (remote == null) remoteUp = false }
        androidx.compose.animation.AnimatedVisibility(
            remoteUp && remote != null,
            enter = slideInVertically(tween(Motion.ENTER, easing = Motion.expo)) { (it * .06f).toInt() } + fadeIn(tween(Motion.ENTER, easing = Motion.expo)),
            exit = slideOutVertically(tween(Motion.EXIT, easing = Motion.expo)) { (it * .04f).toInt() } + fadeOut(tween(Motion.EXIT, easing = Motion.expo)),
        ) { remote?.let { RemotePlayerPage(it) { remoteUp = false } } }
        // a song or a record held anywhere: its options from the foot (Held)
        HeldSheet(pages)
    }
}

/**
 * The library: listen first (something to play whatever the phone holds), then records as covers
 * (the only colour), artists or every song as words, and lists; "find" at the row's end. With
 * nothing on the phone or a server, only listen and lists. A swipe across the page goes to the tab
 * beside, the songs' too (there a song's play next and add to queue are held, not swiped); a row of
 * covers scrolling keeps its own.
 */
@Composable
private fun LibraryPage(pages: Pages, backHome: Boolean = false, onPlayer: () -> Unit = {}) {
    val albums by Library.albums.collectAsState()
    val songs by Library.songs.collectAsState()
    val read by Library.read.collectAsState()
    var tab by rememberSaveable { mutableStateOf("listen") }
    // the place it opens on (Places.first, #39), gone to once it's among the places: albums, artists and songs only
    // once the library's been read. Waited for till then, or till another place is chosen
    val first by Places.first.collectAsState()
    var opening by rememberSaveable { mutableStateOf(Places.first.value.takeIf { it != "listen" }) }
    // nothing on the phone or a server: no records, artists or songs to show; but your uploads to YouTube Music are your
    // own music too, so they have songs (2026-11-17)
    // INK: ink weekly, ink radio and everything people picked, one place (explore till 2026-10-29)
    val uploaded by YouTubeAccount.uploads.collectAsState()
    val recordsFrom by SongsFrom.records.collectAsState()
    // your records saved on YouTube Music, after your own once asked for (TubeInLibrary; #4), those you have left out
    val tubeIn by TubeInLibrary.on.collectAsState()
    val tubeSaved by YouTubeAccount.records.collectAsState()
    val tubeRecords = remember(tubeIn, tubeSaved, albums, recordsFrom) {
        if (!tubeIn || recordsFrom !in listOf("all", "youtube")) emptyList()
        else tubeSaved.filter { t -> albums.none { plainName(it.title) == plainName(t.title) } }
    }
    // nor are the records you saved on YouTube Music, once asked for in albums: albums then, with nothing on the phone
    // (never with just your music)
    val tubeAlbums = tubeRecords.isNotEmpty() && !JustYours.on
    val every = if (songs.isNotEmpty()) listOf("listen", "ink", "albums", "artists", "songs", "radio", "podcasts", "lists")
        else listOf("listen", "ink") + (if (tubeAlbums) listOf("albums") else emptyList()) +
            (if (uploaded.isNotEmpty()) listOf("songs") else emptyList()) + listOf("radio", "podcasts", "lists")
    // the places hidden in settings left out (Places); listen back first if none of yours would be left (nothing read yet)
    val hiddenPlaces by Places.hidden.collectAsState()
    // with the bottom bar INK is a door on listen, not a place (InkDoor)
    val tvHere = onTv()   // no INK, radio or podcasts on a TV: kept simple (INK was slow on the box)
    val inkAsDoor = MenuStyle.bottom.collectAsState().value && !onTv()
    val tabs = remember(every, hiddenPlaces, inkAsDoor, tvHere) {
        every.filter { it !in hiddenPlaces && !(inkAsDoor && it == "ink") && !(tvHere && it in setOf("ink", "radio", "podcasts")) }.let { t -> if (t.none { it in setOf("listen", "albums", "artists", "songs") }) listOf("listen") + t else t }
    }
    // a TV: albums, artists, songs and playlists are one place in the rail, "library", opened where it was last
    val libraryTabs = remember(tabs) { tabs.filter { it in setOf("albums", "artists", "songs", "lists") } }
    val railTabs = remember(tabs, libraryTabs) { tabs.filter { it !in libraryTabs }.toMutableList().also { if (libraryTabs.isNotEmpty()) it.add(1.coerceAtMost(it.size), "library") } }
    var lastLibrary by remember(libraryTabs) { mutableStateOf(libraryTabs.firstOrNull() ?: "songs") }
    LaunchedEffect(tab) { if (tab in libraryTabs) lastLibrary = tab }
    val pager = rememberPagerState(tabs.indexOf(tab).coerceAtLeast(0)) { tabs.size }
    // the places' menu, dropped down from the place's word
    var menu by remember { mutableStateOf(false) }
    // the tab row follows a swipe; a tab tapped goes there on ink's curve
    LaunchedEffect(pager, tabs) { snapshotFlow { pager.currentPage }.collect { tab = tabs.getOrElse(it) { "listen" }; if (it != 0) opening = null } }
    LaunchedEffect(tabs, read) {
        opening?.let { o -> if (o in tabs) { tab = o; opening = null } else if (read) opening = null }
        pager.scrollToPage(tabs.indexOf(tab).coerceAtLeast(0))
    }
    // where back goes, as home: the place it opens on
    val home = tabs.indexOf(first).coerceAtLeast(0)
    // find's "more stations": radio, its words looked for there
    val toRadio by RadioAsk.go.collectAsState()
    LaunchedEffect(toRadio) {
        if (toRadio == RadioAsk.gone) return@LaunchedEffect
        RadioAsk.gone = toRadio
        val i = tabs.indexOf("radio").takeIf { it >= 0 } ?: return@LaunchedEffect
        tab = "radio"
        if (!Device.tv) pager.animateScrollToPage(i, animationSpec = tween(Motion.ENTER, easing = Motion.expo))
    }
    val scope = rememberCoroutineScope()
    // the bottom bar's places, and how to go to one (TabBar.kt)
    if (!onTv()) {
        SideEffect { TabBarState.tabs = tabs; TabBarState.tab = tab }
        TabBarState.go = { t -> tabs.indexOf(t).takeIf { it >= 0 }?.let { i -> scope.launch { pager.animateScrollToPage(i, animationSpec = tween(Motion.ENTER, easing = Motion.expo)) } } ?: Unit }
        androidx.compose.runtime.DisposableEffect(Unit) { onDispose { TabBarState.tabs = emptyList(); TabBarState.away = false } }
        LaunchedEffect(tab) { TabBarState.away = false }
    }
    // a scroll down tucks the bar away, a scroll up brings it back
    val tuck = remember { object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
        override fun onPreScroll(available: androidx.compose.ui.geometry.Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): androidx.compose.ui.geometry.Offset {
            if (available.y < -6f) TabBarState.away = true else if (available.y > 6f) TabBarState.away = false
            return androidx.compose.ui.geometry.Offset.Zero
        }
    } }
    val atBottom by MenuStyle.bottom.collectAsState()
    // back on another tab goes to listen, as a home; back on listen leaves (a tester's back left the app from albums)
    // a TV shows the place on its own, no pager: a remote doesn't swipe, and a pager's pages took no focus from the
    // place's word above them (the onn, 2026-11-03: down went nowhere); places change from the menu
    val tv = onTv()
    val placeIn = remember { androidx.compose.ui.focus.FocusRequester() }
    // a TV: the week read and its covers drawn as it starts, so INK has them at once
    if (tv) {
        val libCtx = LocalContext.current
        LaunchedEffect(Unit) { Weekly.load(libCtx) }
        val weeks by Weekly.weeks.collectAsState()
        LaunchedEffect(weeks.firstOrNull()?.week) { weeks.firstOrNull()?.let { w -> withContext(Dispatchers.IO) { TvMosaic.warm(libCtx, w.songs) } } }
    }
    if (tv) androidx.compose.runtime.DisposableEffect(placeIn) { TvKeys.placeIn = placeIn; onDispose { if (TvKeys.placeIn === placeIn) TvKeys.placeIn = null } }
    // a TV: back from deep in a place goes to the rail, on the place's own word (2026-11-10); from the rail, to listen
    BackHandler(backHome && (if (tv) TvKeys.railAt < 0 || tab != tabs[home] else pager.currentPage != home)) {
        if (tv && TvKeys.railAt < 0 && TvKeys.railHome != null) { runCatching { TvKeys.railHome?.requestFocus() } }
        else if (tv) tab = tabs[home]
        else scope.launch { pager.animateScrollToPage(home, animationSpec = tween(Motion.ENTER, easing = Motion.expo)) }
    }
    // a TV: two covers of the next shelf made ready as it comes near, so it scrolls in drawn (NuvioTV's nested prefetch)
    @OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
    val listenList = if (Device.tv) androidx.compose.runtime.saveable.rememberSaveable(saver = androidx.compose.foundation.lazy.LazyListState.Saver) {
        androidx.compose.foundation.lazy.LazyListState(prefetchStrategy = androidx.compose.foundation.lazy.LazyListPrefetchStrategy(nestedPrefetchItemCount = 2))
    } else rememberLazyListState()
    val exploreList = rememberLazyListState()
    val radioGrid = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    val podcastGrid = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    val grid = rememberLazyGridState()
    val artistList = rememberLazyListState()
    val artistGrid = rememberLazyGridState()
    val listsList = rememberLazyListState()
    val songList = rememberLazyListState()
    val seed by Order.seed.collectAsState()
    // each tab in its own order (Sorting.kt): a to z, by year, lately, most, forgotten, this hour, by colour, shuffled
    val chosen by Sorts.chosen.collectAsState()
    val heard by Listened.now.collectAsState()
    val colours by Colours.known.collectAsState()
    val ac = chosen["artists"] ?: Sorts.Chosen()
    val rc = chosen["albums"] ?: Sorts.Chosen()
    val sc = chosen["songs"] ?: Sorts.Chosen()
    val now = remember(chosen, heard) { System.currentTimeMillis() }
    val minute = remember(chosen, heard) { Listening.minuteOfWeek(now) }
    val lovedOnly by LovedOnly.tabs.collectAsState()
    val lovedNow by Loved.ids.collectAsState()
    val lovedArtists = remember(songs, lovedNow) { songs.filter { it.id in lovedNow }.flatMapTo(HashSet()) { listOf(it.artist, it.albumArtist) } }
    val artists = remember(albums, songs, ac, seed, heard, lovedOnly, lovedArtists) {
        Sorts.order(artistsOf(albums, songs).filter { "artists" !in lovedOnly || it.name in lovedArtists }, ac, seed, { it.name }) { a ->
            val k = "a:" + a.name.lowercase()
            when (ac.sort) { Sort.MOST -> heard.most(k); Sort.LATELY -> heard.lately(k); Sort.FORGOTTEN -> heard.forgotten(k, now); else -> null }
        }
    }
    // the artists you have most songs by, read ahead (wifi, once a day), so a first visit opens at once
    val ctx = LocalContext.current
    LaunchedEffect(albums, songs) {
        if (songs.isNotEmpty()) YouTubeAccount.warmLibrary(ctx, artistsOf(albums, songs).sortedByDescending { it.songs }.take(40).map { it.name })
    }
    // the colour order asks for the colours it doesn't know yet (worked out in the background, kept)
    LaunchedEffect(rc.sort, albums) { if (rc.sort == Sort.COLOUR) Colours.fill(ctx, albums) }
    val hiddenAlbums by Library.hiddenAlbums.collectAsState()
    var showHiddenRecords by remember { mutableStateOf(false) }
    // where the records come from (this phone, your server, kept offline), as the songs tab's
    val keptNow by Offline.kept.collectAsState()
    val recordCounts = remember(albums, keptNow) {
        albums.filter { it.songs.isNotEmpty() }.groupingBy { SongsFrom.of(it.songs.first()) }.eachCount() +
            (albums.count { a -> a.songs.any { it.id in keptNow } }.takeIf { it > 0 }?.let { mapOf("kept" to it) } ?: emptyMap())
    }
    val records = remember(albums, rc, seed, heard, colours, recordsFrom, keptNow, lovedOnly, lovedNow) {
        val from = if (recordsFrom == "all" || recordsFrom !in recordCounts) albums
            else albums.filter { a -> if (recordsFrom == "kept") a.songs.any { it.id in keptNow } else a.songs.firstOrNull()?.let(SongsFrom::of) == recordsFrom }
        val shown = if ("albums" in lovedOnly) from.filter { a -> a.songs.any { it.id in lovedNow } } else from
        // a to z by the record's own name (#43: the library's albums come by artist, and a-z kept that, the same as artist)
        Sorts.order(if (rc.sort == Sort.AZ) shown.sortedWith(compareBy({ Library.sortName(it.title) }, { Library.sortName(it.artist) })) else shown, rc, seed, { it.id },
            compareBy<Album>({ Library.sortName(it.artist) }, { it.year }, { Library.sortName(it.title) })) { a ->
            when (rc.sort) {
                // a timeline: the oldest first
                Sort.YEAR -> a.year.takeIf { it > 0 }?.let { -it.toDouble() }
                // newest in first: the phone's index's date added, a server song's when the server took it in
                Sort.ADDED -> a.songs.maxOf { it.added }.takeIf { it > 0 }?.toDouble()
                Sort.LATELY -> heard.lately("r:" + a.id)
                Sort.COLOUR -> Colours.place(colours[a.id])
                else -> null
            }
        }
    }
    // the songs tab's songs, as the computer's: the library's and every YouTube song you have (your uploads, liked there,
    // loved here, kept on the phone), each from where it comes (SongsFrom); and what's kept offline, from anywhere
    val liked by YouTubeAccount.liked.collectAsState()
    val uploads by YouTubeAccount.uploads.collectAsState()
    val lovedTube by Loved.tube.collectAsState()
    val keptIds by Offline.kept.collectAsState()
    val keptTube = remember(keptIds) { Offline.tubeSongs(ctx).filter { it.id in keptIds } }
    val pool = remember(songs, uploads, liked, lovedTube, keptTube) {
        val have = songs.mapTo(HashSet()) { it.id }
        (songs + (uploads + liked + lovedTube + keptTube).filter { it.id !in have }.distinctBy { it.id }).sortedBy { Library.sortName(it.title) }
    }
    val counts = remember(pool, keptIds) {
        pool.groupingBy(SongsFrom::of).eachCount() + (pool.count { it.id in keptIds }.takeIf { it > 0 }?.let { mapOf("kept" to it) } ?: emptyMap())
    }
    // the genres your songs are in (each artist's Last.fm tags, Genres), most first; tagged once the songs tab is open
    val tagged by GenrePicks.tagged.collectAsState()
    LaunchedEffect(tab, pool.size) { if (tab == "songs" && pool.isNotEmpty()) GenrePicks.tag(ctx, pool.map { it.artist }) }
    val genres = remember(pool, tagged, tab) {
        if (tab != "songs") emptyList()
        else Genres.names.map { g -> g to pool.count { Genres.fits(it.artist, g) } }.filter { it.second > 0 }.sortedByDescending { it.second }
    }
    val from by SongsFrom.chosen.collectAsState()
    val genre by SongsFrom.genre.collectAsState()
    val everySong = remember(pool, from, genre, keptIds, tagged, sc, seed, heard, minute, lovedOnly, lovedNow) {
        val shown = pool.filter { s ->
            ("songs" !in lovedOnly || s.id in lovedNow) &&
            (from == "all" || from !in counts || (if (from == "kept") s.id in keptIds else SongsFrom.of(s) == from)) &&
                (genre.isEmpty() || Genres.fits(s.artist, genre))
        }
        Sorts.order(shown, sc, seed, { it.id },
            compareBy<Song>({ Library.sortName(it.albumArtist.ifBlank { it.artist }) }, { it.year }, { Library.sortName(it.album) }, { it.disc }, { it.track })) { s ->
            when (sc.sort) {
                Sort.HOUR -> heard.hour(s.id, minute); Sort.LATELY -> heard.lately(s.id); Sort.MOST -> heard.most(s.id)
                Sort.FORGOTTEN -> heard.forgotten(s.id, now)
                // a timeline: the oldest first
                Sort.YEAR -> s.year.takeIf { it > 0 }?.let { -it.toDouble() }
                // newest in first: the phone's index's date added, a server song's when the server took it in
                Sort.ADDED -> s.added.takeIf { it > 0 }?.toDouble()
                Sort.LENGTH -> s.duration.takeIf { it > 0 }?.toDouble()
                else -> null
            }
        }
    }
    // a new order starts at the top
    LaunchedEffect(ac, seed) { artistList.scrollToItem(0) }
    LaunchedEffect(rc, seed) { grid.scrollToItem(0) }
    LaunchedEffect(sc, seed) { songList.scrollToItem(0) }
    val tabsFrost = rememberHazeState()
    var head by remember { mutableStateOf(0.dp) }
    // pull a list down past its top to find (Pull.kt), as ink's launcher does
    val (pull, pulling) = rememberPull { menu = false; Hints.did(Hints.PULL); pages.open(Page.Find) }
    // a place swiped to: the hint for swiping across is done
    val swiping by pager.interactionSource.collectIsDraggedAsState()
    LaunchedEffect(swiping) { if (swiping) Hints.did(Hints.ACROSS) }
    val density = LocalDensity.current
    val foot = LocalFoot.current
    val sides = bars.only(WindowInsetsSides.Horizontal)
    // the lists start under the tab row (not under its band) and leave room to scroll under the mini player
    val pad = if (tv) PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 24.dp)
        else PaddingValues(start = 20.dp, end = 20.dp, top = (head - BAND).coerceAtLeast(0.dp) + 6.dp, bottom = foot + 24.dp)
    Box(Modifier.fillMaxSize()) {
    // a TV: the place between the place's word and the mini player, not under them. Compose's remote looks for the
    // next thing down group by group, and a list running up under the word counted as above it, so down from the word
    // skipped the whole page (the onn, 2026-11-03). Only the soft strip of each bar overlaps it, so what runs out of
    // view still softens there, as on the phone
    // a TV: the place's list feathers into the place's word and the mini player (ink tv's fade, ink's sizes: 28 dp,
    // 44 at the foot), its top once scrolled, its foot while there's more; inside the blur's source, so the soft strip
    // over it shows the faded list too
    val placeList: androidx.compose.foundation.gestures.ScrollableState = when (tab) {
        "listen" -> listenList; "ink" -> exploreList; "radio" -> radioGrid; "podcasts" -> podcastGrid
        "albums" -> grid; "artists" -> artistList; "lists" -> listsList; else -> songList
    }
    // and while the places' menu is down over it, the place takes no focus: the remote is on the menu
    val menuFocus = rememberTvStart()
    // the menu folded, the remote back on the place's word (the library's own start)
    val placeFocus = LocalTvStart.current ?: rememberTvStart()
    TvRefocus(menu) { if (menu) menuFocus else placeFocus }
    Box(Modifier.fillMaxSize().then(if (tv) Modifier.padding(start = TV_RAIL, top = 24.dp, bottom = (foot - BAND).coerceAtLeast(0.dp)).covered(menu, placeFocus) else Modifier)
        .hazeSource(tabsFrost).then(if (tv) Modifier.feather(placeList, 28.dp, 44.dp) else Modifier.nestedScroll(tuck)).windowInsetsPadding(sides)) {
      val place: @Composable (Int) -> Unit = { page ->
       // what scrolls sideways inside a page (a row of covers) keeps its scroll: run to its end, it doesn't turn the page
       Box(Modifier.fillMaxSize().nestedScroll(keepSideways)) {
        when (tabs[page]) {
            // a TV: listen made light, five rows of covers (TvListenPage)
            "listen" -> if (tv) TvListenPage(pages, listenList, onPlayer) else ListenPage(pages, pad, listenList)
            "ink" -> ExplorePage(pages, pad, exploreList)
            // radio, a place of its own: the tower, what's on, every station
            "radio" -> RadioPlace(pages, pad, radioGrid)
            // podcasts, beside radio: find a show, the new episodes of yours, your shows
            "podcasts" -> PodcastsPlace(pages, pad, podcastGrid)
            "albums" -> {
              // a letter (or year) heading where each group begins, found once per order: the rail's way to them
              val byLetter = rc.sort == Sort.AZ || rc.sort == Sort.ARTIST
              // a to z by the record's own name, by artist by the artist's (#43), as the library sorts them: "the" and "a" left off
              val letterOf = { a: Album -> Library.sortName(if (rc.sort == Sort.AZ) a.title else a.artist).firstOrNull()?.uppercaseChar()?.takeIf { it.isLetter() }?.toString() ?: "#" }
              val heads = remember(records, rc.sort) {
                  if (!byLetter) emptyList() else {
                      val out = ArrayList<Pair<String, Int>>(); var at = 1; var last = ""
                      records.forEach { a -> val l = letterOf(a); if (l != last) { out += l to at; last = l; at++ }; at++ }
                      out
                  }
              }
              val scope = rememberCoroutineScope()
              Box(Modifier.fillMaxSize()) {
              // room at the right edge for the rail
              val room = if (heads.size > 1) PaddingValues(start = pad.calculateStartPadding(androidx.compose.ui.unit.LayoutDirection.Ltr), top = pad.calculateTopPadding(),
                  end = 38.dp, bottom = pad.calculateBottomPadding()) else pad
              LazyVerticalGrid(
                GridCells.Adaptive(150.dp), state = grid, contentPadding = room,
                horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }, key = "sort") { AlbumsHead(records.size, recordCounts) }
                if (rc.sort == Sort.YEAR) {
                    // by year: the year in dots where each begins, a timeline down the page
                    var at = 0
                    while (at < records.size) {
                        val year = records[at].year
                        var end = at
                        while (end < records.size && records[end].year == year) end++
                        val run = records.subList(at, end)
                        item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }, key = "year$year") { DotHead(if (year > 0) "$year" else "no year") }
                        items(run, key = { it.id }) { a -> RecordTile(a, Modifier.fillMaxWidth(), card = true) { pages.open(Page.Record(a.id)) } }
                        at = end
                    }
                } else if (byLetter) {
                    var last = ""
                    records.forEachIndexed { i, a ->
                        val l = letterOf(a)
                        // keyed by where its run starts: a letter met twice (the records in another order) crashed the grid (#36)
                        if (l != last) { last = l; item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }, key = "heading:$i") { DotHead(l) } }
                        item(key = a.id) { RecordTile(a, Modifier.fillMaxWidth(), card = true) { pages.open(Page.Record(a.id)) } }
                    }
                } else items(records, key = { it.id }) { a -> RecordTile(a, Modifier.fillMaxWidth(), card = true) { pages.open(Page.Record(a.id)) } }
                if (tubeRecords.isNotEmpty()) {
                    item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }, key = "tubeHead") {
                        BasicText("saved on youtube music", style = pixel(12.sp, Ink.mid), modifier = Modifier.padding(top = 6.dp))
                    }
                    items(tubeRecords, key = { "t" + it.url }) { t -> TubeTile(t, Modifier.fillMaxWidth()) { pages.open(Page.Tube(t)) } }
                }
                // the records you've hidden: a dim word at the foot, then them, dim, once asked for (#1)
                val hiddenRecords = hiddenAlbums
                if (hiddenRecords.isNotEmpty()) item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }, key = "hidden") {
                    Do(if (showHiddenRecords) "hide them again" else "${hiddenRecords.size} hidden", Modifier.padding(vertical = 12.dp)) {
                        showHiddenRecords = !showHiddenRecords
                    }
                }
                if (showHiddenRecords) items(hiddenRecords, key = { "h" + it.id }) { a ->
                    Box(Modifier.alpha(0.5f)) { RecordTile(a, Modifier.fillMaxWidth()) { pages.open(Page.Record(a.id)) } }
                }
             }
              if (heads.size > 1) LetterRail(heads.map { it.first }, Modifier.align(Alignment.CenterEnd)) { i -> scope.launch { grid.scrollToItem(heads[i].second) } }
              }
            }
            // names in a list, or their faces in a grid (2026-11-16): the list/grid words over the orders, as lists' are
            "artists" -> if (ArtistsGrid.on.collectAsState().value) {
                val songs by Library.songs.collectAsState()
                // a record of theirs for a face till their photo comes (or when none does)
                val firsts = remember(songs) { songs.groupBy { it.albumArtist.ifBlank { it.artist } }.mapValues { (_, l) -> l.firstOrNull { it.albumId.isNotEmpty() } } }
                LazyVerticalGrid(GridCells.Adaptive(150.dp), state = artistGrid, contentPadding = pad,
                    horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(22.dp)) {
                    item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }, key = "sort") {
                        ArtistsHead(artists.size)
                    }
                    items(artists, key = { it.name }) { a -> ArtistTile(a, firsts[a.name]) { pages.open(Page.Artist(a.name)) } }
                }
                // the next three rows' pictures read ahead as it scrolls (the first item is the orders)
                LaunchedEffect(artistGrid, artists) {
                    androidx.compose.runtime.snapshotFlow { artistGrid.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
                        .collectLatest { last -> kotlinx.coroutines.delay(250); YouTubeAccount.warmFaces(artists.drop(last).take(12).map { it.name }) }
                }
            } else LazyColumn(state = artistList, contentPadding = pad) {
                item(key = "sort") { ArtistsHead(artists.size) }
                items(artists, key = { it.name }) { a -> ArtistRow(a) { pages.open(Page.Artist(a.name)) } }
            }
            // lists: the songs you love, your year, then your playlists; the pinned ones first (#40)
            "lists" -> {
                val ctx = LocalContext.current
                val minutes by androidx.compose.runtime.produceState<Long?>(null) {
                    value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { Year.of(History.read(ctx)).minutes }
                }
                val gridded by ListsGrid.on.collectAsState()
                val covers by ListsGrid.covers.collectAsState()
                val (every, everyHidden) = listEntries(pages, minutes)
                LaunchedEffect(Unit) { SpotifyShelves.refresh(ctx) }
                val tabs = remember(every.map { it.tab }.toSet()) { ListsTab.WORDS.map { it.first }.filter { t -> t == "all" || every.any { it.tab == t } } }
                val tabNow by ListsTab.now.collectAsState()
                val listTab = tabNow.takeIf { it in tabs } ?: "all"
                val entries = if (listTab == "all") every else every.filter { it.tab == listTab }
                val hiddenLists = if (listTab == "all" || listTab == "youtube") everyHidden else emptyList()
                var showHidden by remember { mutableStateOf(false) }
                if (gridded) ListsTiles(pages, pad, entries, hiddenLists, tabs, listTab) else
                LazyColumn(state = listsList, contentPadding = pad) {
                    item(key = "view") { ListsView(pages, tabs, listTab) }
                    items(entries, key = { it.key }) { e ->
                        ListRow(e.name, e.said, heart = e.heart, held = e.held, pinned = e.pinned, art = if (covers) e.art else null, onClick = e.open)
                    }
                    if (hiddenLists.isNotEmpty()) item(key = "hidden") {
                        Do(if (showHidden) "hide them again" else "${hiddenLists.size} hidden", Modifier.padding(vertical = 12.dp)) { showHidden = !showHidden }
                    }
                    if (showHidden) items(hiddenLists, key = { "yh" + it.id }) { pl ->
                        Box(Modifier.alpha(0.5f)) { ListRow(pl.name, "hidden   youtube music", art = if (covers) ({ TubeListArt(pl) }) else null) { pages.open(Page.TubeList(pl)) } }
                    }
                }
            }
            else -> LazyColumn(state = songList, contentPadding = pad) {
                item(key = "sort") { LibraryHead("songs", Sorts.SONGS, everySong.size, songDrops(counts, genres)) }
                itemsIndexed(everySong, key = { _, s -> s.id }) { i, s -> SongRow(s, pages = pages, swipe = false, onClick = { Playback.play(everySong, i) }) }
            }
        }
       }
      }
      // (a TV: the place itself asked for, when its word in the rail is pressed)
      if (tv) Column(Modifier.fillMaxSize().focusRequester(placeIn).focusRestorer()) {
        // the library one place on a TV (as Prism's): its four, a row of chips over the list
        if (tab in libraryTabs) androidx.compose.foundation.layout.FlowRow(Modifier.padding(start = 20.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            libraryTabs.forEach { t -> Chip(t.place(), t == tab) { tab = t } }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) { if (tab in libraryTabs) TvSteady { place(tabs.indexOf(tab).coerceAtLeast(0)) } else place(tabs.indexOf(tab).coerceAtLeast(0)) }
      }
      else {
        // pulled, the page follows the finger down and the words under the tab row say what letting go does
        PullHint(pull, Modifier.padding(top = (head - BAND).coerceAtLeast(0.dp)))
        HorizontalPager(
          // no swiping between the places (2026-12-04): the bar, the words or the menu switch them, the pager only slides to the one chosen
          pager, Modifier.fillMaxSize().nestedScroll(pulling).graphicsLayer { translationY = pull.px }, key = { tabs[it] }, userScrollEnabled = false,
          flingBehavior = stillOnItsPage(pager, PagerDefaults.flingBehavior(pager, snapAnimationSpec = tween(Motion.ENTER, easing = Motion.expo))),
        ) { page -> place(page) }
      }
    }
    // a TV: the places as a rail down the left, ink tv's (2026-11-10, in place of the place's word and its menu)
    if (tv) TvRail(railTabs, if (tab in libraryTabs) "library" else tab, onPlace = { tab = if (it == "library") lastLibrary else it }, placeIn = placeIn, onFind = { pages.open(Page.Find) }, onPlayer = onPlayer,
        onSettings = { pages.open(Page.Settings) }, onYear = { pages.open(Page.Year) }, foot = foot)
    // the tab row on black; what scrolls up toward it softens just under it (not on a TV: the rail has the places)
    if (!tv) Column(Modifier.fillMaxWidth().onSizeChanged { head = with(density) { it.height.toDp() } }) {
      Column(Modifier.fillMaxWidth().background(Ink.black).windowInsetsPadding(bars)) {
        // the place you're on, one big word (2026-10-28: the row of words got crowded at six); a tap drops
        // every place down as big words, ink's menu (no hamburger: a word where an icon would go). Find stays put.
        // (on a TV, while the menu is down, the remote is on the menu: back folds it)
        Row(Modifier.fillMaxWidth().then(if (tv) Modifier.covered(menu) else Modifier).padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            // the whole row a tap on the phone; on a TV the word alone, so the remote's lit place is the word
            Row(Modifier.weight(1f).then(if (tv) Modifier.tvFirst() else if (atBottom) Modifier else Modifier.clickable(remember { MutableInteractionSource() }, indication = null, onClick = felt { menu = !menu; Hints.did(Hints.PLACES) })),
                verticalAlignment = Alignment.CenterVertically) {
              Row(if (tv) Modifier.topRow(0).clickable(remember { MutableInteractionSource() }, indication = null, onClick = felt { menu = !menu }) else Modifier,
                verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.animation.AnimatedContent(tab, label = "place",
                    transitionSpec = { androidx.compose.animation.fadeIn(tween(Motion.ENTER, easing = Motion.expo)) togetherWith androidx.compose.animation.fadeOut(tween(Motion.EXIT)) },
                ) { t -> BasicText(t.place().head(), style = headline(26.sp)) }
                // the menu's chevron: down while shut, up while open (none with the bar along the bottom)
                if (tv || !atBottom) {
                Spacer(Modifier.width(10.dp))
                val turn by androidx.compose.animation.core.animateFloatAsState(if (menu) 180f else 0f, tween(Motion.ENTER, easing = Motion.expo), label = "chevron")
                Sprite(listOf("##...##", ".##.##.", "..###..", "...#..."), Ink.mid, 2.dp, Modifier.graphicsLayer { rotationZ = turn })
                }
              }
            }
            // a TV: what's playing a word away at the top, not a scroll down to the mini player at the foot
            if (tv && Playback.now.collectAsState().value != null) Word("now playing", pixel(14.sp, Ink.mid), Modifier.padding(end = 28.dp).topRow(1), touch = 8.dp, onClick = onPlayer)
            // the bar has find; its place for settings, which the menu held, is the top's
            // a hairline pill on the phone (2026-12-04), as the player's top row; a TV keeps the word its remote lights
            val pillShape = Ink.shape(50)
            val pill = if (tv) Modifier else Modifier.clip(pillShape).border(1.dp, Ink.line, pillShape).padding(horizontal = 14.dp, vertical = 7.dp)
            if (!tv && atBottom) Word("settings", pixel(14.sp, Ink.mid), Modifier.topRow(2).then(pill), touch = if (tv) 8.dp else 0.dp) { pages.open(Page.Settings) }
            else Word("find", pixel(14.sp, Ink.mid), Modifier.topRow(2).then(pill), touch = if (tv) 8.dp else 0.dp) { menu = false; pages.open(Page.Find) }
        }
        // the first days: how to find, then the places, typed under the place's word till each is used (Hints)
        if (!tv) {
            val hinted by Hints.done.collectAsState()
            val hint = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 10.dp)
            // the gestures first, everywhere; then the tab's own; then, on listen, the two pointers (once each)
            val key = Hints.next(hinted, Hints.PULL, Hints.PLACES, Hints.ACROSS) ?: when (tab) {
                "albums" -> Hints.next(hinted, Hints.TURN, Hints.ORDER)
                "artists", "songs" -> Hints.next(hinted, Hints.ORDER)
                "listen" -> remember(hinted) { when {
                    Hints.due(hinted, Hints.LOOK, 3) -> Hints.LOOK
                    Hints.due(hinted, Hints.COMPUTER, 14) -> Hints.COMPUTER
                    else -> null
                } }
                else -> null
            }
            when (key) {
                Hints.PULL -> Typed("pull down to find anything", pixel(12.sp, Ink.mid), hint)
                Hints.PLACES -> Typed("tap ${tab.lowercase()} for every place", pixel(12.sp, Ink.mid), hint)
                Hints.ACROSS -> Typed("swipe across for the place beside", pixel(12.sp, Ink.mid), hint)
                Hints.TURN -> Typed("turn your phone sideways for a wall of covers", pixel(12.sp, Ink.mid), hint)
                Hints.ORDER -> Typed("tap an order to change it: year, color, lately", pixel(12.sp, Ink.mid), hint)
                // the pointers, a tap away from what they say
                Hints.LOOK -> Typed("make it yours: settings, the look", pixel(12.sp, Ink.mid), hint.clickable(remember { MutableInteractionSource() }, indication = null,
                    onClick = felt { Hints.did(Hints.LOOK); pages.open(Page.SettingsPart("look")) }))
                Hints.COMPUTER -> Typed("ink music for your computer, in step with this one", pixel(12.sp, Ink.mid), hint.clickable(remember { MutableInteractionSource() }, indication = null,
                    onClick = felt { Hints.did(Hints.COMPUTER); pages.open(Page.HandOver) }))
            }
        }
      }
      Box(Modifier.fillMaxWidth().height(BAND).softEdge(tabsFrost, towardBottom = false))
    }
    // the places, dropped down under the word: big, the one you're on lit, each arriving in turn; a tap goes there (on
    // ink's curve, as a swipe would), a tap anywhere else or back folds it away. Black, never a frosted panel.
    BackHandler(menu) { menu = false }
    androidx.compose.animation.AnimatedVisibility(
        menu, modifier = Modifier.padding(top = (head - BAND).coerceAtLeast(0.dp)),
        enter = androidx.compose.animation.expandVertically(tween(Motion.ENTER, easing = Motion.expo), expandFrom = Alignment.Top) +
            androidx.compose.animation.fadeIn(tween(Motion.ENTER, easing = Motion.expo)),
        exit = androidx.compose.animation.shrinkVertically(tween(Motion.EXIT, easing = Motion.expo), shrinkTowards = Alignment.Top) +
            androidx.compose.animation.fadeOut(tween(Motion.EXIT, easing = Motion.expo)),
    ) {
        Column(
            // a tap off the words folds it on the phone; a TV's back does that, and the remote lands on the words, not the panel
            Modifier.fillMaxSize().background(Ink.black)
                .then(if (tv) Modifier.padding(bottom = foot).tvStart(menuFocus).verticalScroll(rememberScrollState()) else Modifier.clickable(remember { MutableInteractionSource() }, indication = null) { menu = false })
                .windowInsetsPadding(sides).padding(start = 20.dp, end = 20.dp, top = 10.dp),
        ) {
            tabs.forEachIndexed { i, t ->
                // a TV's screen is short: the places a size smaller, so all of them and settings sit above the mini player
                Word(t.place().head(), headline(if (tv) 32.sp else 48.sp, if (t == tab) Ink.ink else Ink.mid), Modifier.arrive(i, menu).then(if (t == tab) Modifier.tvFirst() else Modifier), touch = 4.dp) {
                    menu = false
                    if (tv) tab = t
                    else scope.launch { pager.animateScrollToPage(i, animationSpec = tween(Motion.ENTER, easing = Motion.expo)) }
                }
            }
            Spacer(Modifier.height(24.dp))
            Word("settings", pixel(14.sp, Ink.mid), Modifier.arrive(tabs.size, menu), touch = 8.dp) { menu = false; pages.open(Page.Settings) }
            Word("your year", pixel(14.sp, Ink.mid), Modifier.arrive(tabs.size + 1, menu), touch = 8.dp) { menu = false; pages.open(Page.Year) }
            // pairing a computer a tap from anywhere, not deep in settings; once one's paired, its name opens its setting
            if (!tv) {
                val peers by SyncPhone.peers.collectAsState()
                Word(if (peers.isEmpty()) "pair a computer" else "your computer", pixel(14.sp, Ink.mid), Modifier.arrive(tabs.size + 3, menu), touch = 8.dp) {
                    menu = false; pages.open(if (peers.isEmpty()) Page.HandOver else Page.SettingsPart("music"))
                }
            }
            // made by ink, its heart (it beats; seven taps and hearts float up), ink its website: the quiet funnel
            Row(Modifier.arrive(tabs.size + 4, menu).padding(top = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                val ctx = LocalContext.current
                BasicText("made by ", style = pixel(12.sp, Ink.dim))
                // ink is the launcher: its page on google play (2026-11-23, there now)
                Word("ink", pixel(12.sp, Ink.mid), touch = 8.dp) {
                    runCatching { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(InkLauncher.PLAY)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
                }
                Spacer(Modifier.width(8.dp))
                InkHeart(Ink.dim)
            }
        }
    }
    // a swipe to another place folds the menu away
    LaunchedEffect(tab) { menu = false }
    // the records, with nothing open over them, follow the phone round (ink music is upright everywhere else, and
    // Android's rotation lock is kept): turned sideways they're the covers to flick through, the whole screen;
    // upright again, the grid as it was
    val activity = LocalContext.current as? android.app.Activity
    val onRecords = tab == "albums" && backHome
    if (!onTv()) androidx.compose.runtime.DisposableEffect(onRecords) {
        activity?.requestedOrientation = if (onRecords) android.content.pm.ActivityInfo.SCREEN_ORIENTATION_FULL_USER
            else android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        onDispose { activity?.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT }
    }
    if (onRecords && sideways()) {
        LaunchedEffect(Unit) { Hints.did(Hints.TURN) }
        RecordFlow(records) { pages.open(Page.Record(it.id)) }
    }
    }
}

/** The phone turned sideways (only the records can be: [RecordFlow]); a TV, always wide, never is. */
@Composable
fun sideways() = !onTv() && androidx.compose.ui.platform.LocalConfiguration.current.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE

/**
 * The pager's fling, but none when it's still and on its page. A row of covers flung to its end hands the
 * pager what's left (nothing, `keepSideways` took it), and the pager still ran its snap, moving nowhere for
 * a quarter second: "scrolling", so the next thumb on a row caught the pager instead (seen on the S26,
 * 2026-10-26: quick flicks along a row slid the page toward the next tab).
 */
@Composable
private fun stillOnItsPage(pager: androidx.compose.foundation.pager.PagerState, snap: androidx.compose.foundation.gestures.TargetedFlingBehavior) =
    remember(pager, snap) {
        object : androidx.compose.foundation.gestures.TargetedFlingBehavior {
            override suspend fun androidx.compose.foundation.gestures.ScrollScope.performFling(
                initialVelocity: Float, onRemainingDistanceUpdated: (Float) -> Unit,
            ): Float =
                if (initialVelocity == 0f && pager.currentPageOffsetFraction == 0f) 0f
                else with(snap) { performFling(initialVelocity, onRemainingDistanceUpdated) }
        }
    }

/** Takes what a page's sideways scrollers leave over, so running one to its end never turns the library's page. */
private val keepSideways = object : NestedScrollConnection {
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource) = Offset(available.x, 0f)
    override suspend fun onPostFling(consumed: Velocity, available: Velocity) = Velocity(available.x, 0f)
}

/** An artist as the library lists them: their name, how many records and songs. */
data class ArtistEntry(val name: String, val records: Int, val songs: Int)

/** Every artist: whose records they are, and who sings (each of "a, b" counts). */
fun artistsOf(albums: List<Album>, songs: List<Song>): List<ArtistEntry> {
    val records = albums.groupingBy { it.artist }.eachCount()
    // their songs: the ones they sing, and those on their records (a label filed as the album
    // artist sings none, and read "0 songs")
    val theirs = HashMap<String, MutableSet<String>>()
    songs.forEach { s -> (s.artist.split(", ") + s.albumArtist).forEach { theirs.getOrPut(it) { HashSet() } += s.id } }
    return (records.keys + theirs.keys).filter { it != "unknown" }.distinct()
        .map { ArtistEntry(it, records[it] ?: 0, theirs[it]?.size ?: 0) }
        .sortedBy { Library.sortName(it.name) }
}

@Composable
private fun ArtistRow(a: ArtistEntry, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val ctx = LocalContext.current
    // their page read from the finger landing, not from the page opening
    LaunchedEffect(src, a.name) {
        src.interactions.collect { if (it is androidx.compose.foundation.interaction.PressInteraction.Press) YouTubeAccount.warmNow(ctx, a.name) }
    }
    val tv = onTv()
    val haptic = LocalHapticFeedback.current
    Column(Modifier.fillMaxWidth().combinedClickable(src, indication = null, hapticFeedbackEnabled = false,
        onLongClick = { if (!tv) { haptic.performHapticFeedback(HapticFeedbackType.LongPress); Held.artist(a.name, null) } },
        onClick = felt(then = onClick)).padding(vertical = 9.dp)) {
        BasicText(a.name.head(), style = headline(22.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
        BasicText(
            // none of theirs here: one YouTube Music has (find)
            if (a.records == 0 && a.songs == 0) "on youtube music"
            else listOfNotNull(a.records.takeIf { it > 0 }?.let { "$it ${if (it == 1) "record" else "records"}" }, "${a.songs} ${if (a.songs == 1) "song" else "songs"}").joinToString("   "),
            style = pixel(12.sp, Ink.mid),
        )
    }
}

/**
 * A tile's words under its cover: the title (two lines at most) and a word under it, given a two-line
 * title's room whatever this one's is, so a row of covers keeps one height as it slides (a tile with a
 * one-line title beside one with two moved the rows under it up and down, 2026-10-26).
 */
@Composable
fun UnderCover(title: String, said: String, saidStyle: TextStyle, gap: Dp = 0.dp) {
    Box {
        Column(Modifier.alpha(0f)) {
            BasicText("I\nI", style = headline(15.sp))
            Spacer(Modifier.height(gap))
            BasicText("i", style = saidStyle)
        }
        Column {
            BasicText(title.head(), style = headline(15.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(gap))
            BasicText(said.lowercase(), style = saidStyle, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun RecordTile(a: Album, modifier: Modifier, said: String = a.artist, card: Boolean = false, onClick: () -> Unit) {
    // held, the whole record into the queue in its order (#4): play next, add to queue under the cover in place of its
    // name, a word the moment after; a tap, or five seconds, puts the name back
    var held by remember(a.id) { mutableStateOf(false) }
    var done by remember(a.id) { mutableStateOf<String?>(null) }
    LaunchedEffect(held, done) { if (done != null) { delay(1_400); done = null; held = false } else if (held) { delay(5_000); held = false } }
    val haptic = LocalHapticFeedback.current
    val tap = felt(then = onClick)
    val tv = onTv()
    // card: raised, a hairline round it, the cover and its words inside (the albums page)
    val shape = Ink.shape(22.dp)
    Column(modifier.pressScale().tvHold { Held.record(a) }.then(if (tv) Modifier.tvArt(1f, if (card) 9.dp else 8.dp) else Modifier).then(if (card) Modifier.clip(shape).background(Ink.raised).border(1.dp, Ink.line, shape).padding(8.dp) else Modifier)
        .combinedClickable(remember { MutableInteractionSource() }, indication = null, hapticFeedbackEnabled = false,
        onLongClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); if (tv) held = !held else Held.record(a) },
        onClick = { if (held) held = false else tap() }).then(if (tv && !card) Modifier.padding(8.dp) else Modifier)) {
        CoverOf(a.songs.first(), a.title, Modifier.fillMaxWidth().aspectRatio(1f))
        Spacer(Modifier.height(8.dp))
        if (!held) Box(Modifier.padding(horizontal = if (card) 4.dp else 0.dp).padding(bottom = if (card) 4.dp else 0.dp)) { UnderCover(a.title, said, pixel(12.sp, Ink.mid), gap = 3.dp) }
        else done?.let { BasicText(it, style = pixel(12.sp), modifier = Modifier.padding(vertical = 6.dp)) } ?: Column {
            Chip("play next", false, act = true) { Whole.next(a.songs); done = "playing next" }
            Chip("add to queue", false, Modifier.padding(top = 4.dp), act = true) { Whole.queue(a.songs); done = "queued" }
        }
    }
}

/**
 * A song as words. A tap plays (from there, in its list); held, its options open under it:
 * play next, add to queue, radio (it, then songs like it), love, add to a playlist (a song the server has), a path from it to
 * another (a server that finds them), its record, its artist;
 * in a playlist of yours, remove. Swiped right it plays next, left it goes to
 * the queue's end: the word shows under it as it slides, lit (and ticked) once far enough to count.
 * Not where a swipe turns the page (the library's songs): there, held is the way.
 */
@Composable
internal fun SongRow(s: Song, number: String? = null, pages: Pages? = null, onRemove: (() -> Unit)? = null, swipe: Boolean = true, yours: Boolean = true,
                    cover: Boolean = false, onClick: () -> Unit) {
    val now by Playback.now.collectAsState()
    val on = now?.song?.id == s.id
    var open by remember { mutableStateOf(false) }
    // songs being picked (held, "pick more"): a tap or a hold picks this one or lets it go
    val pickedNow by Picking.picked.collectAsState()
    val picking = pickedNow.isNotEmpty()
    val picked = picking && pickedNow.any { it.id == s.id }
    LaunchedEffect(picking) { if (picking) open = false }
    val tv = onTv()
    val haptic = LocalHapticFeedback.current
    val tap = felt(then = onClick)
    val scope = rememberCoroutineScope()
    val slid = remember { Animatable(0f) }
    var armed by remember { mutableIntStateOf(0) }    // 1: play next, -1: to the queue's end
    var done by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(done) { if (done != null) { delay(1_400); done = null } }
    val reach = with(LocalDensity.current) { SWIPE.toPx() }
    Box(Modifier.fillMaxWidth()) {
        if (slid.value != 0f) Row(Modifier.matchParentSize(), verticalAlignment = Alignment.CenterVertically) {
            if (slid.value > 0) BasicText("play next", style = pixel(13.sp, if (armed == 1) Ink.ink else Ink.dim))
            Spacer(Modifier.weight(1f))
            if (slid.value < 0) BasicText("add to queue", style = pixel(13.sp, if (armed == -1) Ink.ink else Ink.dim))
        }
    Column(
        Modifier.fillMaxWidth().offset { IntOffset(slid.value.roundToInt(), 0) }.background(Ink.black)
            // the playing one on a raised pill reaching 10 dp past the row's sides, so its words keep their place
            .drawBehind { if (on) drawRoundRect(Ink.raised, androidx.compose.ui.geometry.Offset(-10.dp.toPx(), 0f), androidx.compose.ui.geometry.Size(size.width + 20.dp.toPx(), size.height), androidx.compose.ui.geometry.CornerRadius(16.dp.toPx())) }
            .warmOnRest(s)
            .tvHold { Held.song(s, onRemove) }
            // a TV: the ring round the row's own rounded edge, as listen's hug their covers
            .then(if (tv) Modifier.tvCard(16.dp) else Modifier)
            // a tap and a hold the remote gives too (OK, OK held): a finger-only gesture left a TV's songs unreachable
            .combinedClickable(remember { MutableInteractionSource() }, indication = null, hapticFeedbackEnabled = false,
                onLongClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); if (picking) Picking.toggle(s) else if (pages != null && !tv) { Held.song(s, onRemove); Hints.did(Hints.SWIPE) } else { open = !open; Hints.did(Hints.SWIPE) } },
                onClick = { if (picking) { haptic.performHapticFeedback(HapticFeedbackType.SegmentTick); Picking.toggle(s) } else if (open) open = false else tap() })
            .then(if (!swipe || picking) Modifier else Modifier.pointerInput(s.id) {
            var pulled = 0f
            fun letGo(act: Boolean) {
                if (act) when (armed) {
                    1 -> { Playback.playNext(s); done = "next"; Hints.did(Hints.SWIPE) }
                    -1 -> { Playback.add(s); done = "queued"; Hints.did(Hints.SWIPE) }
                }
                armed = 0; pulled = 0f
                scope.launch { slid.animateTo(0f, tween(Motion.EXIT, easing = Motion.expo)) }
            }
            detectHorizontalDragGestures(onDragEnd = { letGo(true) }, onDragCancel = { letGo(false) }) { change, dx ->
                change.consume()
                pulled += dx
                // past the reach it slows, as if held
                val past = (kotlin.math.abs(pulled) - reach).coerceAtLeast(0f)
                scope.launch { slid.snapTo(kotlin.math.sign(pulled) * (kotlin.math.abs(pulled) - past * .7f)) }
                val at = when { pulled > reach -> 1; pulled < -reach -> -1; else -> 0 }
                if (at != armed) { armed = at; if (at != 0) haptic.performHapticFeedback(HapticFeedbackType.SegmentTick) }
            }
        }).padding(vertical = if (tv) 12.dp else 9.dp, horizontal = if (tv) 20.dp else 0.dp),   // a TV: the remote's ring stands off the words
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
        // picking: a square before it, filled once it's picked
        if (picking) {
            Box(Modifier.size(12.dp).then(if (picked) Modifier.background(Ink.ink) else Modifier.border(1.dp, Ink.mid)))
            Spacer(Modifier.width(14.dp))
        }
        // its record's cover beside it, small and square (a list's covers word)
        if (cover) { CoverOf(s, s.album.ifEmpty { s.title }, Modifier.size(44.dp), px = 160); Spacer(Modifier.width(14.dp)) }
        Row(Modifier.weight(1f), verticalAlignment = Alignment.Bottom) {
            number?.let { BasicText(it, style = pixel(12.sp, if (on) Ink.ink else Ink.dim), modifier = Modifier.width(30.dp).padding(bottom = 3.dp)) }
            Column(Modifier.weight(1f)) {
                BasicText(s.title.head(), style = headline(19.sp, when { on -> Ink.ink; !yours -> if (now == null) Ink.mid else Ink.dim; now == null -> Ink.ink; else -> Ink.mid }), maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (number == null) BasicText(s.artist.lowercase(), style = pixel(12.sp, Ink.mid), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            // a swipe's word stays a moment where the length was: it's done
            done?.let { BasicText(it, style = pixel(12.sp), modifier = Modifier.padding(start = 12.dp, bottom = 3.dp)) }
                ?: if (s.duration > 0) BasicText(clock(s.duration), style = pixel(12.sp, Ink.mid), modifier = Modifier.padding(start = 12.dp, bottom = 3.dp)) else Unit
        }
        }
        if (open) FlowRow(Modifier.padding(start = (if (cover) 58.dp else 0.dp) + (if (number != null) 30.dp else 0.dp), top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // this one picked, and then any others tapped: all of them at once from the bar along the foot (PickBar)
            Chip("pick more", false, act = true) { open = false; Picking.toggle(s) }
            Chip("play next", false, act = true) { open = false; Playback.playNext(s) }
            Chip("add to queue", false, act = true) { open = false; Playback.add(s) }
            Chip("start radio", false, act = true) { open = false; Playback.startRadio(s) }
            val lovedIds by Loved.ids.collectAsState()
            Chip(if (s.id in lovedIds) "unlove" else "love", false, act = true) { open = false; Loved.toggle(s) }
            val account by Server.account.collectAsState()
            // any song: your own playlists on the phone take every kind (MyLists)
            if (pages != null && MyLists.fits(s))
                Chip("add to playlist", false, act = true) { open = false; pages.open(Page.AddTo(s)) }
            val sonic by Server.sonic.collectAsState()
            if (pages != null && sonic && account != null && Server.idOf(s) != null)
                Chip("path to", false, act = true) { open = false; pages.open(Page.Path(s)) }
            if (Offline.keepable(s)) {
                val kept by Offline.kept.collectAsState()
                val ctx2 = LocalContext.current
                if ((s.server || s.tube) && !s.episode && !s.station) Chip("download FLAC", false, act = true) { open = false; DownloadSong.save(ctx2, s) }
                if (s.id in kept) Chip("not offline", false, act = true) { open = false; Offline.remove(ctx2, listOf(s.id)) }
                else Chip("keep offline", false, act = true) { open = false; Offline.keep(ctx2, listOf(s)) }
            }
            onRemove?.let { Chip("remove", false, act = true) { open = false; it() } }
            // the wrong YouTube version playing (a live take, the video): the right one's link pasted in (Versions)
            if (pages != null && s.tube && YouTubeMusic.available) Chip("youtube version", false, act = true) { open = false; pages.open(Page.Version(s)) }
            if (pages != null && number == null && s.album.isNotEmpty() && !s.tube) Chip("record", false, act = true) { open = false; pages.open(Page.Record(s.albumId)) }
            if (pages != null) Chip("artist", false, act = true) { open = false; pages.open(Page.Artist(s.albumArtist)) }
            // never suggested again (Blocked; the computer's, 2026-11-15, a tester): a YouTube song's, last
            if (s.tube && !s.station && !s.episode) {
                val ctxB = LocalContext.current
                if (s.artist.isNotBlank() && s.artist != "unknown") Chip("block artist", false, act = true) { open = false; Blocked.blockArtist(ctxB, s.artist) }
                Chip("block song", false, act = true) { open = false; Blocked.blockSong(ctxB, s) }
            }
        }
        // its family (the original, its covers, samples, remixes), asked once it's held (SongFamily)
        if (open && pages != null && !s.station && !s.episode)
            SongFamily(s, pages, Modifier.padding(start = (if (cover) 58.dp else 0.dp) + (if (number != null) 30.dp else 0.dp)))
    }}
}

/**
 * What critics said of a record, on its page (2026-11-09: "reviews from critics? cool little editorial snippets in
 * nice font?"): each publication that picked it (Picks.said), its first sentence as the record of the day says one,
 * big and in quotes, who said it under it and "read it" to their page. Two at most. Nothing where no critic picked it.
 */
@Composable
fun Critics(title: String, artist: String, most: Int = 2) {
    val tv = onTv()
    val all by Picks.said.collectAsState()
    val said = remember(all, title, artist) { Curation.saidOf(all, title, artist).take(most) }
    val ctx = LocalContext.current
    said.forEach { p ->
        Spacer(Modifier.height(22.dp))
        BasicText("\u201c${p.said}\u201d".head(), style = headline(18.sp).copy(lineHeight = 23.sp), maxLines = 6, overflow = TextOverflow.Ellipsis)
        Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            BasicText("\u2014 ${p.from.lowercase()}", style = pixel(12.sp, Ink.mid))
            // not on a TV: a review opened in a browser there is no place to read
            if (p.link.isNotBlank() && !tv) Do("read it", Modifier.padding(start = 16.dp)) {
                runCatching { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(p.link)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }
        }
    }
}

/** A record's page: its cover, its name, its songs as words; a tap plays from there. */
@Composable
private fun RecordPage(id: String, pages: Pages, tube: TubeAlbum? = null) {
    val albums by Library.albums.collectAsState()
    val hiddenAlbums by Library.hiddenAlbums.collectAsState()
    val off = albums.none { it.id == id }
    val a = albums.firstOrNull { it.id == id } ?: hiddenAlbums.firstOrNull { it.id == id } ?: return
    // the whole record, where YouTube Music has it: your songs in their places (they play from the phone or the
    // server), the ones you don't have from YouTube; a tester had one song of a record and saw only that
    val whole by androidx.compose.runtime.produceState(a.songs, a) {
        if (!YouTubeMusic.available || a.songs.any { it.tube }) return@produceState
        val record = tube ?: runCatching { YouTubeMusic.search("${a.artist} ${a.title}").albums }.getOrDefault(emptyList())
            .firstOrNull { plainName(it.title) == plainName(a.title) && plainName(it.artist).contains(plainName(a.artist).take(12)) }
            ?: return@produceState
        val tracks = runCatching { YouTubeMusic.album(record) }.getOrDefault(emptyList())
        if (tracks.size <= a.songs.size) return@produceState
        val mine = a.songs.toMutableList()
        val placed = tracks.map { t -> mine.firstOrNull { plainName(it.title) == plainName(t.title) }?.also { mine.remove(it) } ?: t }
        value = placed + mine   // any of yours YouTube's hasn't (a bonus track), after
    }
    val yours = remember(a) { a.songs.map { it.id }.toSet() }
    val list = pageList()
    // the cover, the record's name and its words: over the songs on the phone, beside them on a TV
    val head: @Composable (Dp?) -> Unit = { side -> Column(Modifier.cascade(0)) {
            // the words by the record's name: beside a small cover on the phone (the playlist pages' way, 2026-12-04: the
            // full-width cover took nearly half the screen), under the big one on a TV
            val words: @Composable (androidx.compose.ui.unit.TextUnit) -> Unit = { size ->
                BasicText(a.title.head(), style = headline(size), maxLines = 4, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(8.dp))
                Word(a.artist.lowercase(), pixel(13.sp, Ink.mid), Modifier.offset(x = (-3).dp), touch = 6.dp) { pages.open(Page.Artist(a.artist)) }
                Spacer(Modifier.height(4.dp))
                BasicText(
                    listOfNotNull(a.year.takeIf { it > 0 }?.toString(), "${whole.size} ${if (whole.size == 1) "song" else "songs"}",
                        "${a.songs.size} yours".takeIf { whole.size > a.songs.size },
                        whole.sumOf { it.duration }.takeIf { it > 0 }?.let { "${(it / 60_000).coerceAtLeast(1)} min" }).joinToString("   "),
                    style = pixel(12.sp, Ink.mid),
                )
            }
            if (side != null) { Box(Modifier.dotShadow()) { CoverOf(a.songs.first(), a.title, Modifier.size(side).soft(), px = 720) }; Spacer(Modifier.height(18.dp)); words(28.sp) }
            else Row(verticalAlignment = Alignment.CenterVertically) {
                CoverOf(a.songs.first(), a.title, Modifier.size(112.dp))
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) { words(26.sp) }
            }
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Act("Play", filled = true, first = true) { Playback.play(whole, 0) }
                Act("Shuffle") { Playback.play(whole.shuffled(), 0) }
                KeepOffline(a.songs)
            }
            // the whole record into the queue, in its order, or into a playlist (#4)
            // (under "more": a record's page began with three rows of them)
            val ctx = LocalContext.current
            val scopeM = rememberCoroutineScope()
            MoreWords {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 10.dp)) {
                    Chip("radio", false, act = true) { whole.firstOrNull()?.let { Playback.startRadio(it) } }
                    Chip("go to artist", false, act = true) { pages.open(Page.Artist(a.artist)) }
                    Chip("share", false, act = true) { scopeM.launch { ShareCard.sendPick(ctx, a.title, a.artist, true) } }
                }
                WholeWords(whole, pages)
                // out of ink music, the files untouched (#1); a hidden one's page says so and brings it back
                Chip(if (off) "hidden: show it again" else "hide", false, Modifier.padding(top = 10.dp), act = true) {
                    Library.hide(ctx, a.id, !off); if (!off) pages.back()
                }
            }
            // what critics said of it, where any picked it
            Critics(a.title, a.artist)
            Spacer(Modifier.height(14.dp))
        } }
    val songs: LazyListScope.() -> Unit = {
        // the first records opened: what a song does besides play, till a song's been swiped or held (Hints)
        item(key = "hint") {
            val hinted by Hints.done.collectAsState()
            if (Hints.SWIPE !in hinted && !onTv()) Typed("swipe a song right to play it next, left for the end of the queue. hold it for more",
                pixel(12.sp, Ink.mid), Modifier.padding(bottom = 12.dp))
        }
        itemsIndexed(whole, key = { _, s -> s.id }) { i, s -> Box(Modifier.cascade(i + 1)) {
            // numbered by place on the whole record; a song you don't have a step dimmer
            val number = if (whole.size > a.songs.size) "${i + 1}" else s.track.takeIf { it > 0 }?.toString() ?: "${i + 1}"
            SongRow(s, number = number, pages = pages, yours = s.id in yours) { Playback.play(whole, i) }
        }}
    }
    // the whole record arriving from YouTube: the list kept your first song at its top (a list holds to the row it
    // showed); on a TV, beside the cover, it starts at the record's first song again
    val tv = onTv()
    if (tv) LaunchedEffect(whole.size) { list.scrollToItem(0) }
    FrostedPage(onClose = { pages.close() }) { frost, top ->
        if (tv) TvBeside(frost, top, list, { head(it) }, songs)
        else LazyColumn(
            state = list,
            modifier = Modifier.fillMaxSize().hazeSource(frost).windowInsetsPadding(bars.only(WindowInsetsSides.Horizontal)),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = top + 14.dp, bottom = LocalFoot.current + 24.dp),
        ) {
            item { head(null) }
            songs()
        }
    }
}

/**
 * A list's page (a playlist's): on a phone its head over its rows in one list; on a TV the head held still on the left,
 * its rows on the right ([TvBeside]), so play and the rest are a press left, never scrolled away (2026-11-10: pressing up
 * to reach them on a TV closed the page instead).
 */
@Composable
fun ListPageBody(frost: HazeState, top: Dp, list: androidx.compose.foundation.lazy.LazyListState, head: @Composable () -> Unit, rows: LazyListScope.() -> Unit) {
    if (onTv()) TvBeside(frost, top, list, { head() }, rows)
    else LazyColumn(
        state = list,
        modifier = Modifier.fillMaxSize().hazeSource(frost).windowInsetsPadding(bars.only(WindowInsetsSides.Horizontal)),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = top + 14.dp, bottom = LocalFoot.current + 24.dp),
    ) {
        item { head() }
        rows()
    }
}

/**
 * A page on a TV: what it is on the left (a cover and its words, held still), its list on the right; the two side by
 * side on the wide screen, as the computer's are, rather than the phone's one column with the cover the screen's width.
 */
@Composable
fun TvBeside(frost: HazeState, top: Dp, list: androidx.compose.foundation.lazy.LazyListState, side: @Composable (Dp) -> Unit, rows: LazyListScope.() -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize().padding(start = 20.dp, end = 20.dp, top = top + 14.dp, bottom = (LocalFoot.current - BAND).coerceAtLeast(0.dp))) {
    // the cover as big as leaves its words room under it (a TV's screen is short): the side held still, whole
    val cover = (maxHeight - 250.dp).coerceIn(160.dp, 300.dp)
    // right from the side: the list's first row in view (its top, opened), not whichever row is level with the word
    // (2026-11-10: from radio it went to the fifth song)
    val first = remember { androidx.compose.ui.focus.FocusRequester() }
    Row(Modifier.fillMaxSize()) {
        // the side a group: right out of it goes straight to where the list was left (its restorer), never first to the
        // row level with the word (each trip back landed a little higher, 2026-11-10)
        Column(Modifier.width(300.dp).focusProperties {
            onExit = { if (requestedFocusDirection == androidx.compose.ui.focus.FocusDirection.Right) first.requestFocus() }
        }.focusGroup().verticalScroll(rememberScrollState())) { side(cover) }
        Spacer(Modifier.width(40.dp))
        // left from the list: the side's first press (play), not whichever word is level with the row (a playlist's
        // "delete from youtube", 2026-11-10)
        val start = LocalTvStart.current
        val go = remember(start) { { start?.first?.let { runCatching { it.requestFocus(); true }.getOrDefault(false) } ?: false } }
        androidx.compose.runtime.DisposableEffect(go) { onDispose { if (TvKeys.besideLeft === go) TvKeys.besideLeft = null } }
        // back from the side: to the row it was on (2026-11-10: from records, over to shuffle and back, it went to yours)
        LazyColumn(state = list, modifier = Modifier.weight(1f).focusRequester(first).focusRestorer().hazeSource(frost).feather(list, 28.dp, 44.dp)
            .onFocusChanged { f -> if (f.hasFocus) TvKeys.besideLeft = go else if (TvKeys.besideLeft === go) TvKeys.besideLeft = null },
            contentPadding = PaddingValues(top = 14.dp, bottom = 24.dp)) { rows() }
    }
    }
}

/** A subtle heartbeat: a quick double-thump every 1.5 s, gently scaling its content; still where the phone moves less. */
@Composable
private fun Heartbeat(content: @Composable () -> Unit) {
    val less by Moves.less.collectAsState()
    if (less) { content(); return }
    val t = androidx.compose.animation.core.rememberInfiniteTransition(label = "beat")
    val scale by t.animateFloat(1f, 1f, androidx.compose.animation.core.infiniteRepeatable(
        androidx.compose.animation.core.keyframes { durationMillis = 1500; 1f at 0; 1.07f at 120; 1f at 250; 1.04f at 360; 1f at 520 }), label = "beat")
    Box(Modifier.graphicsLayer { scaleX = scale; scaleY = scale }) { content() }
}

/** A row in "lists": its name big, a word on it small; `heart` sets ink's red pixel heart before the name (loved). */
@Composable
internal fun ListRow(name: String, said: String, heart: Boolean = false, held: Held.OfList? = null, pinned: Boolean = false,
                     art: (@Composable () -> Unit)? = null, onClick: () -> Unit) {
    val tv = onTv()
    val haptic = LocalHapticFeedback.current
    Row(Modifier.fillMaxWidth().then(if (tv) Modifier.tvCard(16.dp) else Modifier).combinedClickable(remember { MutableInteractionSource() }, indication = null, hapticFeedbackEnabled = false,
        onLongClick = if (held != null && !tv) ({ haptic.performHapticFeedback(HapticFeedbackType.LongPress); Held.list(held) }) else null,
        onClick = felt(then = onClick)).padding(vertical = if (art != null) 6.dp else 9.dp), verticalAlignment = Alignment.CenterVertically) {
        // its art at its left, as a song's row has its cover (#41)
        if (art != null) { Box(Modifier.size(56.dp).soft().background(Ink.black)) { art() }; Spacer(Modifier.width(14.dp)) }
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (pinned) { Sprite(PIN, Ink.mid, 2.dp); Spacer(Modifier.width(10.dp)) }
                if (heart) { Sprite(HEART, HeartRed, 3.dp); Spacer(Modifier.width(10.dp)) }
                BasicText(name.head(), style = headline(if (art != null) 19.sp else 22.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (said.isNotEmpty()) BasicText(said, style = pixel(12.sp, Ink.mid), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** A pinned list's mark, beside its name (#40). */
internal val PIN = listOf("..#..", ".###.", ".###.", "#####", "..#..", "..#..", "..#..")

/**
 * The songs you love: play and shuffle; the latest loved first (a tester's ask, 2026-10-26), or a to z.
 * Latest is by when each was loved where that's known (here, or a star's date on the server); the rest
 * after, YouTube's likes in YouTube's own order (its newest first).
 */
@Composable
private fun LovedPage(pages: Pages) {
    val covers by ListCovers.on.collectAsState()
    val songs by Library.songs.collectAsState()
    val lovedIds by Loved.ids.collectAsState()
    val tube by Loved.tube.collectAsState()
    val liked by YouTubeAccount.liked.collectAsState()
    val recent by Loved.recent.collectAsState()
    val who by YouTubeAccount.who.collectAsState()
    // your youtube likes live inside loved; this narrows to just them, so it's one list and not a redundant twin
    var onlyLiked by remember { mutableStateOf(false) }
    val only = onlyLiked && who != null && liked.isNotEmpty()
    val theirs = remember(songs, lovedIds, tube, liked, recent, only) {
        val all = if (only) liked else (liked + tube + songs.filter { it.id in lovedIds }).distinctBy { it.id }
        if (recent) all.sortedByDescending { Loved.lovedAt(it) ?: Long.MIN_VALUE }   // stable: the undated keep their order
        else all.sortedBy { Library.sortName(it.title) }
    }
    val mixKey = if (only) "liked" else "loved"
    // a song found in it (ListFind)
    var find by remember { mutableStateOf("") }
    val shown = remember(theirs, find) { matching(theirs, find) }
    val list = pageList()
    // a TV: the title and what to do held still at the left, the songs at the right (as a record's and an artist's)
    if (onTv()) {
        FrostedPage(onClose = { pages.close() }) { frost, top0 ->
            TvBeside(frost, top0, list, { _ ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BasicText("Loved", style = headline(44.sp))
                    Spacer(Modifier.width(14.dp)); Heartbeat { Sprite(HEART, HeartRed, 5.dp) }
                }
                Spacer(Modifier.height(8.dp))
                BasicText("${theirs.size} ${if (theirs.size == 1) "song" else "songs"}", style = pixel(12.sp, Ink.mid))
                Spacer(Modifier.height(22.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (theirs.isNotEmpty()) {
                        Act("Play", filled = true, first = true) { Playback.play(theirs, 0) }
                        Act("Shuffle") { Playback.play(theirs.shuffled(), 0) }
                        Chip("latest", recent, Modifier.padding(end = 12.dp)) { Loved.order(true) }
                        Chip("a to z", !recent, Modifier.padding(end = 12.dp)) { Loved.order(false) }
                    }
                    if (who != null && liked.isNotEmpty()) {
                        Chip("everything", !only, Modifier.padding(end = 12.dp)) { onlyLiked = false }
                        Chip("youtube likes", only, Modifier.padding(end = 12.dp)) { onlyLiked = true }
                    }
                    CoversWord()
                }
            }) {
                itemsIndexed(shown, key = { _, s -> s.id }) { i, s -> SongRow(s, pages = pages, cover = covers) { Playback.play(shown, i) } }
            }
        }
        return
    }
    FrostedPage(onClose = { pages.close() }) { frost, top -> LazyColumn(
        state = list,
        modifier = Modifier.fillMaxSize().hazeSource(frost).windowInsetsPadding(bars.only(WindowInsetsSides.Horizontal)),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = top + 14.dp, bottom = LocalFoot.current + 24.dp),
    ) {
        item { Column(Modifier.cascade(0)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BasicText("LOVED", style = headline(44.sp))
                Spacer(Modifier.width(14.dp)); Heartbeat { Sprite(HEART, HeartRed, 5.dp) }
            }
            Spacer(Modifier.height(8.dp))
            BasicText("${theirs.size} ${if (theirs.size == 1) "song" else "songs"}", style = pixel(12.sp, Ink.mid))
            Spacer(Modifier.height(18.dp))
            // in three tiers, each one kind (2026-12-15, Bronson: seven words over five ragged rows looked messy): what to do,
            // play, shuffle and mix, one size each across the page; the choices, each a segmented pill the page's width (as
            // playlists' list, covers, grid); then finding in it, with covers beside
            if (theirs.isNotEmpty()) {
                ListActions(theirs, mixKey, null)
                MixProgress(mixKey)
                Spacer(Modifier.height(10.dp))
                // the order; with a YouTube sign-in, narrowed to just your youtube likes (they live in loved: one list, not two)
                Segments(listOf("latest", "a to z"), if (recent) 0 else 1) { Loved.order(it == 0) }
                if (who != null && liked.isNotEmpty()) Segments(listOf("everything", "youtube likes"), if (only) 1 else 0) { onlyLiked = it == 1 }
                FindRow(find, { find = it }, shown.size, theirs.size, Modifier.padding(top = 10.dp))
            }
            Spacer(Modifier.height(14.dp))
        }}
        itemsIndexed(shown, key = { _, s -> s.id }) { i, s -> Box(Modifier.cascade(i + 1)) { SongRow(s, pages = pages, cover = covers) { Playback.play(shown, i) } }}
    } }
}

/**
 * Where to keep songs found here (a Spotify playlist brought in): on YouTube Music, on your server. Each made
 * once (a second tap made a second playlist), then "open it".
 */
@Composable
internal fun KeepIt(name: String, found: List<Song>, pages: Pages, spotify: String? = null, songs: List<SpotifyLibrary.Said> = emptyList(), auto: Boolean = false) {
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    // where it's being made ("youtube", "server"), and once made, the page that opens it
    var making by remember(name, found) { mutableStateOf<String?>(null) }
    val made = remember(name, found) { androidx.compose.runtime.mutableStateMapOf<String, Page?>() }
    var said by remember(name, found) { mutableStateOf<String?>(null) }
    val who by YouTubeAccount.who.collectAsState()
    val account by Server.account.collectAsState()
    @Composable
    fun Place(key: String, where: String, make: suspend () -> Pair<Boolean, Page?>) {
        Spacer(Modifier.height(10.dp))
        when {
            made.containsKey(key) -> Column {
                Row {
                    BasicText("made on $where", style = pixel(14.sp), modifier = Modifier.padding(end = 26.dp, top = 8.dp))
                    made[key]?.let { page -> Chip("open it", false, act = true) { pages.open(page) } }
                }
                // from Spotify, signed in: kept in step with it from now on (InStep), unless stopped
                val target = when (val p = made[key]) { is Page.TubeList -> p.list.id; is Page.Playlist -> p.id; else -> null }
                if (spotify != null && target != null) InStepLine(key, target, name)
            }
            making == key -> BasicText("making it on $where", style = pixel(14.sp, Ink.dim), modifier = Modifier.padding(top = 8.dp))
            else -> {
                val start = {
                    if (making == null) {
                        making = key
                        scope.launch {
                            val (ok, opened) = make()
                            if (ok) {
                                made[key] = opened
                                val target = when (opened) { is Page.TubeList -> opened.list.id; is Page.Playlist -> opened.id; else -> null }
                                if (spotify != null && target != null) InStep.link(ctx, spotify, name, key, target, songs)
                            }
                            making = null
                        }
                    }
                }
                // brought in from signed-in Spotify (the import pill): made at once, on YouTube Music if signed in, else on the server
                LaunchedEffect(auto) { if (auto && key == (if (who != null) "youtube" else "server")) start() }
                Word("make it on $where", pixel(14.sp, Ink.mid), touch = 8.dp) { start() }
            }
        }
    }
    if (who != null) Place("youtube", "youtube music") {
        YouTubeAccount.makePlaylistOf(name, found)?.let { (list, n) -> said = "$n songs on youtube music"; true to Page.TubeList(list) }
            ?: run { said = "youtube music didn't take it"; false to null }
    }
    if (account != null) Place("server", "your server") {
        val before = Server.playlists.value.filter { it.name == name }.map { it.id }.toSet()
        val there = found.count { Server.idOf(it) != null }
        if (Server.makePlaylist(name, found)) {
            said = "$there songs on your server (the ones it has)"
            true to Server.playlists.value.firstOrNull { it.name == name && it.id !in before }?.let { Page.Playlist(it.id, it.name) }
        } else { said = "the server didn't take it"; false to null }
    }
    said?.let { Spacer(Modifier.height(10.dp)); BasicText(it, style = pixel(12.sp, Ink.mid)) }
}

/**
 * Whether a copy of a Spotify playlist is kept in step with it (InStep): "in step with spotify" and stop; not yet, and
 * your Spotify playlists have one of its name, "keep in step with spotify". Nothing signed out of Spotify.
 */
@Composable
internal fun InStepLine(where: String, target: String, name: String) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { InStep.load(ctx) }
    val links by InStep.links.collectAsState()
    val link = links.firstOrNull { it.where == where && it.target == target }
    var said by remember(target) { mutableStateOf<String?>(null) }
    val theirs by androidx.compose.runtime.produceState<SpotifyLibrary.Theirs?>(null, target, link) {
        if (link == null && Spotify.signedIn()) value = runCatching { if (Spotify.fresh(ctx)) InStep.sameNamed(name) else null }.getOrNull()
    }
    when {
        link != null -> Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            BasicText("in step with spotify: its new songs come here too", style = pixel(12.sp, Ink.mid), modifier = Modifier.weight(1f, fill = false))
            Spacer(Modifier.width(16.dp))
            Word("stop", pixel(12.sp, Ink.mid), touch = 8.dp) { InStep.unlink(ctx, where, target) }
        }
        theirs != null -> Word("keep in step with spotify", pixel(13.sp, Ink.mid), Modifier.padding(top = 4.dp), touch = 8.dp) {
            val t = theirs ?: return@Word
            said = "reading it on spotify"
            scope.launch { said = if (InStep.linkExisting(ctx, t, where, target)) null else "spotify didn't say. try again" }
        }
    }
    said?.let { BasicText(it, style = pixel(12.sp, Ink.mid)) }
}

/** A playlist's page: its name big, play and shuffle, its songs in its order. */
@Composable
private fun PlaylistPage(id: String, name: String, pages: Pages) {
    val covers by ListCovers.on.collectAsState()
    val edited by Server.edited.collectAsState()
    var songs by remember { mutableStateOf<List<Song>?>(null) }
    LaunchedEffect(id, edited) { songs = Server.playlist(id) }
    val lists by Server.playlists.collectAsState()
    val mine = lists.firstOrNull { it.id == id }?.mine == true
    val scope = rememberCoroutineScope()
    var sure by remember { mutableStateOf(false) }
    LaunchedEffect(sure) { if (sure) { delay(3_000); sure = false } }
    // a song found in it (ListFind)
    var find by remember { mutableStateOf("") }
    val list = pageList()
    FrostedPage(onClose = { pages.close() }) { frost, top -> ListPageBody(frost, top, list, head = { Column(Modifier.cascade(0)) {
            ListTitle(name)
            Spacer(Modifier.height(10.dp))
            val all = songs
            ListFacts(all?.size, all?.sumOf { it.duration } ?: 0L)
            Spacer(Modifier.height(12.dp))
            if (!all.isNullOrEmpty()) ListActions(all, name, "server:$id" to name)
            MixProgress(name)
            // finding in it, covers, and the rest folded under "more", one row over the songs (2026-12-15)
            FindRow(find, { find = it }, all.orEmpty().count { matches(it, find) }, all.orEmpty().size, Modifier.padding(top = 10.dp),
                more = if (!all.isNullOrEmpty() || mine) ({
                    if (!all.isNullOrEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { Chip("radio", false, act = true) { Playback.startRadio(all.first()) }; KeepOffline(all, 12.sp) }
                    // a copy of a Spotify playlist: kept in step with it (InStep)
                    if (mine) InStepLine("server", id, name)
                    // deleting asks once more: the word says so, lit, for a moment
                    if (mine) Chip(if (sure) "delete it" else "delete", sure, Modifier.padding(top = 10.dp), act = true) {
                        if (!sure) sure = true else scope.launch { if (Server.deletePlaylist(id)) pages.back() }
                    }
                }) else null)
            Spacer(Modifier.height(4.dp))
        }}) {
        val all = songs.orEmpty()
        // found in it: each song keeps its own place in the list (taking one out is by its place)
        val shown = all.withIndex().filter { matches(it.value, find) }
        // no keys: a playlist can hold one song twice
        itemsIndexed(shown) { k, (i, s) -> Box(Modifier.cascade(k + 1)) {
            SongRow(s, pages = pages, cover = covers, onRemove = if (mine) ({
                songs = all.filterIndexed { j, _ -> j != i }    // gone at once; the server's answer reads it again
                scope.launch { Server.removeFrom(id, i) }
            }) else null) { Playback.play(shown.map { it.value }, k, from = "server:$id" to name) }
        }}
    } }
}

/** The playlists an artist is on at Spotify ("discovered on"), read once for the name; none signed out or in the play build. */
@Composable
private fun spotifyOnLists(artist: String): List<SpotifyHome.Item> {
    val ctx = LocalContext.current
    val lists by androidx.compose.runtime.produceState(emptyList<SpotifyHome.Item>(), artist) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val pass = runCatching { Spotify.passFor(ctx) }.getOrNull()
            if (pass == null) emptyList() else runCatching { SpotifyTaste.discoveredOn(artist, pass) }.getOrDefault(emptyList())
        }
    }
    return lists
}

/** An artist's page: the name big, their records as covers, every song they're on. */
@Composable
internal fun ArtistPage(name: String, pages: Pages, tubeId: String = "") {
    val albums by Library.albums.collectAsState()
    val songs by Library.songs.collectAsState()
    val records = remember(albums, name) { albums.filter { it.artist.equals(name, ignoreCase = true) } }
    val theirs = remember(songs, name) { songs.filter { s -> s.artist.split(", ").any { it.equals(name, ignoreCase = true) } || s.albumArtist.equals(name, ignoreCase = true) } }
    // YouTube Music's page for them (the full build): kept from last time at once, then read again
    val info by androidx.compose.runtime.produceState<ArtistInfo?>(null, name, tubeId) {
        YouTubeAccount.artist(name, tubeId).collect { if (it != null || value == null) value = it }
    }
    val i = info
    // who fans also like, read ahead (wifi), so the next tap opens at once
    val ctx = LocalContext.current
    LaunchedEffect(i?.id) { i?.like?.take(5)?.forEach { YouTubeAccount.warm(ctx, it.name, it.id) } }
    // fans also like as Last.fm's and ListenBrainz's listeners hear it too (FansAlsoLike): YouTube's at once, theirs when found
    val spotifyLists = spotifyOnLists(i?.name?.ifBlank { null } ?: name)
    val alsoLike by androidx.compose.runtime.produceState(i?.like.orEmpty(), i?.name, i?.like) {
        val like = i?.like.orEmpty()
        value = like
        if (i == null || like.isEmpty()) return@produceState
        value = withContext(Dispatchers.IO) { FansAlsoLike.of(ctx, i.name.ifBlank { name }, like) }
    }
    // their best-known songs, the library's own copy where there is one (it plays from the phone or the server)
    val top = remember(i, theirs) {
        i?.top.orEmpty().take(6).map { t -> theirs.firstOrNull { it.title.equals(t.title, ignoreCase = true) } ?: t }
    }
    val playable = remember(top, theirs) { (top + theirs).distinctBy { it.id } }
    LaunchedEffect(playable.firstOrNull()?.id) { Playback.warm(playable.firstOrNull()) }
    // their records: yours first, then YouTube's that you don't have
    val tubeAlbums = remember(i, records) { i?.albums.orEmpty().filter { t -> records.none { it.title.equals(t.title, ignoreCase = true) } } }
    // yours and YouTube's records as one shelf, the latest first, each with its year (2026-11-16, Bronson: "years of
    // release ... in albums singles and eps", "chronological order showing latest first"); the same year, yours first;
    // no year known, at the end. Singles and EPs the same way
    val shelf: List<Any> = remember(records, tubeAlbums) {
        (records.map { it to it.year } + tubeAlbums.map { it to it.year })
            .sortedWith(compareByDescending<Pair<Any, Int>> { it.second > 0 }.thenByDescending { it.second }.thenBy { it.first !is Album })
            .map { it.first }
    }
    val singlesNewest = remember(i) { i?.singles.orEmpty().sortedWith(compareByDescending<TubeAlbum> { it.year > 0 }.thenByDescending { it.year }) }
    @Composable fun ShelfTile(r: Any, width: androidx.compose.ui.unit.Dp) {
        if (r is Album) RecordTile(r, Modifier.width(width), said = if (r.year > 0) "${r.year}" else "yours") {
            pages.open(Page.Record(r.id, (i?.albums.orEmpty() + i?.singles.orEmpty()).firstOrNull { it.title.equals(r.title, ignoreCase = true) }))
        } else (r as TubeAlbum).let { t -> TubeTile(t, Modifier.width(width), said = t.dated.ifEmpty { "youtube music" }) { pages.open(Page.Tube(t)) } }
    }
    fun shelfKey(r: Any) = if (r is Album) r.id else (r as TubeAlbum).url
    var aboutOpen by remember(name) { mutableStateOf(false) }
    val list = pageList()
    // opened the first time (nothing kept): the photo's room held and the rest kept back till YouTube Music answers, a
    // second and a half at most, so it comes in once (it showed your songs, then pushed them down under all of it)
    var patient by remember(name, tubeId) { mutableStateOf(true) }
    LaunchedEffect(name, tubeId) { delay(1_500); patient = false }
    val waiting = YouTubeAccount.available && info == null && patient
    // a TV: who they are held still at the left, their music at the right (2026-11-10: the phone's photo, the screen's
    // width, put play far under it; the remote landing there scrolled the top away)
    if (onTv()) {
        FrostedPage(onClose = { pages.close() }) { frost, top0 ->
            TvBeside(frost, top0, list, { room -> TvArtistSide(name, i, room, records.size + tubeAlbums.size, theirs.size, playable, info == null) }) {
                if (top.isNotEmpty()) {
                    item { TvLabel("top songs") }
                    itemsIndexed(top, key = { _, s -> "t" + s.id }) { n, s ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            BasicText("${n + 1}", style = headline(26.sp, Ink.mid), modifier = Modifier.width(40.dp))
                            Box(Modifier.weight(1f)) { SongRow(s.copy(duration = 0), pages = pages) { Playback.play(top, n) } }
                        }
                    }
                }
                if (theirs.isNotEmpty()) {
                    item { TvLabel("yours") }
                    itemsIndexed(theirs.take(30), key = { _, s -> s.id }) { n, s -> SongRow(s, pages = pages) { Playback.play(theirs, n) } }
                }
                if (records.isNotEmpty() || tubeAlbums.isNotEmpty()) item(key = "records") {
                    TvLabel("records")
                    LazyRow(Modifier.focusRestorer(), horizontalArrangement = Arrangement.spacedBy(0.dp)) {
                        items(shelf, key = ::shelfKey) { r -> ShelfTile(r, 156.dp) }
                    }
                }
                singlesNewest.takeIf { it.isNotEmpty() }?.let { singles -> item(key = "singles") {
                    TvLabel("singles and eps")
                    LazyRow(Modifier.focusRestorer(), horizontalArrangement = Arrangement.spacedBy(0.dp)) {
                        items(singles, key = { it.url }) { r -> TubeTile(r, Modifier.width(136.dp), said = r.dated.ifEmpty { "single" }) { pages.open(Page.Tube(r)) } }
                    }
                } }
                alsoLike.takeIf { it.isNotEmpty() }?.let { like -> item(key = "like") {
                    TvLabel("fans also like")
                    LazyRow(Modifier.focusRestorer(), horizontalArrangement = Arrangement.spacedBy(0.dp)) {
                        items(like, key = { it.id.ifEmpty { it.name } }) { a ->
                            Column(Modifier.width(136.dp).tvArt(1f).clickable(remember { MutableInteractionSource() }, indication = null,
                                onClick = felt { pages.open(Page.TubeArtist(a)) }).padding(8.dp)) {
                                CoverOf(remember(a.face) { a.face?.let { faceSong(a.name, it) } }, a.name, Modifier.fillMaxWidth().aspectRatio(1f), px = 300)
                                Spacer(Modifier.height(8.dp))
                                UnderCover(a.name, "artist", pixel(12.sp, Ink.mid))
                            }
                        }
                    }
                } }
            }
        }
        return
    }
    FrostedPage(onClose = { pages.close() }) { frost, top0 -> LazyColumn(
        state = list,
        modifier = Modifier.fillMaxSize().hazeSource(frost).windowInsetsPadding(bars.only(WindowInsetsSides.Horizontal)),
        contentPadding = PaddingValues(top = top0, bottom = LocalFoot.current + 24.dp),
    ) {
        item { Column(Modifier.cascade(0)) {
            // their photo across the page, in the dither (the player's) developing as it opens or as it is (settings,
            // the look), their moving one over it where Apple Music has one, their name on it
            val photo = i?.photo
            val small by ArtistLook.small.collectAsState()
            // a small photo at the left, their name at its right (2026-12-04, Bronson: the record page's full-width cover took too much of the screen; the artist's the same)
            if (!small && (photo != null || waiting)) BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.BottomStart) {
                val side = headerSide(maxWidth)
                val xray by Moving.artistXray.collectAsState()
                val grain = Moving.artistGrain.collectAsState().value && !xray
                val dithered = Moving.artistDither.collectAsState().value && !grain && !xray
                if (photo != null) Box(Modifier.size(side).align(Alignment.Center).background(androidx.compose.ui.graphics.Color.Black)) {
                    val still = remember(photo) { photoSong(name, photo) }
                    val extra by ArtistLook.extra.collectAsState()
                    when {
                        extra == "tiles" -> Dithered(still, Modifier.fillMaxSize(), print0 = Print.TILES, own = true, chosen = true)
                        extra == "dots" -> DotPrint(still, Modifier.fillMaxSize())
                        extra == "soft dots" -> DotPrint(still, Modifier.fillMaxSize(), soft = true)
                        xray -> Xrayed(still, Modifier.fillMaxSize())
                        grain -> Grainy(still, Modifier.fillMaxSize())
                        dithered -> Dithered(still, Modifier.fillMaxSize(), own = true, chosen = true)
                        else -> AsItIs(still, Modifier.fillMaxSize())
                    }
                    val c = rememberCover(still, 1080)
                    val accent = c?.accent ?: Ink.ink
                    // in the grain look their clip moves under the grain, out of focus (the player's blur)
                    // the video in the same look as the photo under it (2026-11-25: tiles and dots had played it plain over them)
                    ArtistVideo(i.name.ifBlank { name }, accent, when (extra) {
                        "tiles" -> Look.PIXELS; "dots" -> Look.DOTS; "soft dots" -> Look.SOFTDOTS
                        else -> when { xray -> Look.XRAY; grain -> Look.BLUR; dithered -> Look.DITHER; else -> null }
                    }, Modifier.fillMaxSize())
                    if (grain) FilmGrain(Modifier.fillMaxSize(), moving = true)
                    // as it is (or in the grain), a light photo held down so the name on it reads (nameDim)
                    if (!dithered && !xray && c != null) {
                        val dim = remember(c) { nameDim(c.image) }
                        if (dim < 1f) Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 1f - dim)))
                    }
                }
                else Box(Modifier.size(side).align(Alignment.Center))
                NameOn(i?.name ?: name, Modifier.fillMaxWidth().padding(bottom = 6.dp))
            } else if (photo != null || waiting) BoxWithConstraints(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.CenterStart) {
                val side = 140.dp
                val xray by Moving.artistXray.collectAsState()
                val grain = Moving.artistGrain.collectAsState().value && !xray
                val dithered = Moving.artistDither.collectAsState().value && !grain && !xray
                if (photo != null) Box(Modifier.align(Alignment.CenterStart).padding(start = 20.dp).size(side).soft().background(androidx.compose.ui.graphics.Color.Black)) {
                    val still = remember(photo) { photoSong(name, photo) }
                    val extra by ArtistLook.extra.collectAsState()
                    when {
                        extra == "tiles" -> Dithered(still, Modifier.fillMaxSize(), print0 = Print.TILES, own = true, chosen = true)
                        extra == "dots" -> DotPrint(still, Modifier.fillMaxSize())
                        extra == "soft dots" -> DotPrint(still, Modifier.fillMaxSize(), soft = true)
                        xray -> Xrayed(still, Modifier.fillMaxSize())
                        grain -> Grainy(still, Modifier.fillMaxSize())
                        dithered -> Dithered(still, Modifier.fillMaxSize(), own = true, chosen = true)
                        else -> AsItIs(still, Modifier.fillMaxSize())
                    }
                    val c = rememberCover(still, 1080)
                    val accent = c?.accent ?: Ink.ink
                    // in the grain look their clip moves under the grain, out of focus (the player's blur)
                    // the video in the same look as the photo under it (2026-11-25: tiles and dots had played it plain over them)
                    ArtistVideo(i.name.ifBlank { name }, accent, when (extra) {
                        "tiles" -> Look.PIXELS; "dots" -> Look.DOTS; "soft dots" -> Look.SOFTDOTS
                        else -> when { xray -> Look.XRAY; grain -> Look.BLUR; dithered -> Look.DITHER; else -> null }
                    }, Modifier.fillMaxSize())
                    if (grain) FilmGrain(Modifier.fillMaxSize(), moving = true)
                    // as it is (or in the grain), a light photo held down so the name on it reads (nameDim)
                    if (!dithered && !xray && c != null) {
                        val dim = remember(c) { nameDim(c.image) }
                        if (dim < 1f) Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 1f - dim)))
                    }
                }
                else Box(Modifier.align(Alignment.CenterStart).padding(start = 20.dp).size(side))
                BasicText((i?.name ?: name).head(), style = headline(32.sp), maxLines = 3, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.align(Alignment.CenterStart).padding(start = 176.dp, end = 20.dp))
            } else Column(Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
                BasicText((i?.name ?: name).head(), style = headline(52.sp), maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
            Column(Modifier.padding(horizontal = 20.dp)) {
                Spacer(Modifier.height(14.dp))
                val count = records.size + tubeAlbums.size
                BasicText(
                    listOfNotNull(
                        i?.audience?.takeIf { it.isNotEmpty() }?.lowercase()?.replace("monthly audience", "a month"),
                        count.takeIf { it > 0 }?.let { "$it ${if (it == 1) "record" else "records"}" },
                        theirs.size.takeIf { it > 0 }?.let { "$it of yours" },
                    ).joinToString("   ").ifEmpty { if (info == null && YouTubeAccount.available) "reading it from youtube music" else "" },
                    style = pixel(12.sp, Ink.mid),
                )
                SupportLine(i?.name ?: name, i?.top.orEmpty().map { it.title }, Modifier.padding(top = 8.dp))
                Spacer(Modifier.height(16.dp))
                if (playable.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Act("Play", filled = true, first = true) { Playback.play(playable, 0) }
                    Act("Shuffle") { Playback.play(playable.shuffled(), 0) }
                    Act("Start radio") { Playback.startRadio(playable.first()) }
                    // signed in: followed there (lit), or not
                    val who by YouTubeAccount.who.collectAsState()
                    val followed by YouTubeAccount.followed.collectAsState()
                    val page = i
                    if (who != null && page != null && page.id.isNotEmpty()) {
                        val on = page.id in followed
                        val scope = rememberCoroutineScope()
                        Act(if (on) "Following" else "Follow", off = !on) {
                            scope.launch { YouTubeAccount.follow(TubeArtist(page.name, page.photo, page.id), !on) }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
        }}
        if (waiting) return@LazyColumn
        // the songs of theirs you have (the phone, your server) first, above all YouTube has: they're why you came
        if (theirs.isNotEmpty()) {
            item { Label("yours") }
            itemsIndexed(theirs, key = { _, s -> s.id }) { n, s -> Box(Modifier.cascade(n + 1)) {
                Box(Modifier.padding(horizontal = 20.dp)) { SongRow(s, pages = pages) { Playback.play(theirs, n) } }
            }}
            item { Spacer(Modifier.height(18.dp)) }
        }
        if (top.isNotEmpty()) {
            item(key = "top-label") { Box(rise()) { Label("top songs") } }
            // a chart: the place big beside each
            itemsIndexed(top, key = { _, s -> "t" + s.id }) { n, s -> Box(rise().cascade(n + 1)) {
                Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                    BasicText("${n + 1}", style = headline(34.sp), modifier = Modifier.width(48.dp))
                    // no times in the chart: YouTube's five come without one, the rest with (2026-11-09: only the sixth said)
                    Box(Modifier.weight(1f)) { SongRow(s.copy(duration = 0), pages = pages) { Playback.play(top, n) } }
                }
            }}
            item(key = "top-end") { Spacer(Modifier.height(10.dp)) }
        }
        if (records.isNotEmpty() || tubeAlbums.isNotEmpty()) item(key = "records") { Column(rise()) {
            Label("records")
            LazyRow(Modifier.tvShelf(), state = tvRowState(), contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                items(shelf, key = ::shelfKey) { r -> ShelfTile(r, 150.dp) }
            }
            Spacer(Modifier.height(18.dp))
        } }
        singlesNewest.takeIf { it.isNotEmpty() }?.let { singles ->
            item(key = "singles") { Column(rise()) {
                Label("singles and eps")
                LazyRow(Modifier.tvShelf(), state = tvRowState(), contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    items(singles, key = { it.url }) { r -> TubeTile(r, Modifier.width(130.dp), said = r.dated.ifEmpty { "single" }) { pages.open(Page.Tube(r)) } }
                }
                Spacer(Modifier.height(18.dp))
            } }
        }
        // their music videos (MusicVideos: the full build's), newest first
        if (i != null && i.id.startsWith("UC")) item(key = "videos") { Box(rise()) { ArtistVideos(name, i.id, pages) } }
        // what's said of them: four lines, a tap for the rest
        // with no bio anywhere, a line ink writes from what it knows (Bio.facts): never an empty space
        (i?.about?.let { Bio.of(it) }?.takeIf { it.first.isNotEmpty() } ?: i?.let { info ->
            val by = Picks.said.value.filter { Curation.folded(it.artist.substringBefore(", ")) == Curation.folded(info.name) }.map { it.from }.distinct()
            Bio.facts(records.size + tubeAlbums.size, info.singles.size, by, info.like.map { it.name }, info.audience)?.let { it to null }
        })?.let { (about, from) ->
            // its first sentence pulled out big, as a lyric is; the rest small under it; where it's from, quietly after
            item {
                val (said, rest) = remember(about) { pullQuote(about) }
                Label("about")
                said?.let {
                    BasicText(it.head(), style = headline(24.sp).copy(lineHeight = 28.sp), modifier = Modifier.padding(horizontal = 20.dp))
                    Spacer(Modifier.height(14.dp))
                }
                if (rest.isNotEmpty()) BasicText(
                    rest, style = pixel(13.sp, Ink.ink.copy(alpha = .75f)).copy(lineHeight = 22.sp),
                    maxLines = if (aboutOpen) Int.MAX_VALUE else 4, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 20.dp)
                        .clickable(remember { MutableInteractionSource() }, indication = null, onClick = felt { aboutOpen = !aboutOpen }),
                )
                if (!aboutOpen && rest.isNotEmpty()) Word("more", pixel(12.sp, Ink.mid), Modifier.padding(start = 20.dp, top = 6.dp), touch = 8.dp) { aboutOpen = true }
                // where it's from only with the whole of it open (2026-11-09: not on the page; the licence asks for a credit)
                if (aboutOpen) from?.let { BasicText("from $it", style = pixel(12.sp, Ink.mid), modifier = Modifier.padding(start = 20.dp, top = 10.dp)) }
                Spacer(Modifier.height(22.dp))
            }
        }
        // what they're playing on tour (setlist.fm's setlists: TheyrePlaying), the artist found as for their places
        item(key = "setlists") {
            val titles = remember(records, i) { records.map { it.title } + i?.albums.orEmpty().map { it.title } }
            TheyrePlaying(i?.name?.ifBlank { null } ?: name, titles, i != null || !waiting)
        }
        // their own places (Socials: Instagram, TikTok, Bandcamp, their site...), words that open them; read once the
        // page knows their records, which tell one of a shared name
        item(key = "socials") {
            val ready = i != null || !waiting
            val titles = remember(records, i) { records.map { it.title } + i?.albums.orEmpty().map { it.title } }
            val socials by androidx.compose.runtime.produceState(emptyList<Socials.Link>(), name, ready) {
                if (ready) value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { Socials.of(java.io.File(ctx.cacheDir, "socials"), name, titles) }
            }
            if (socials.isNotEmpty()) {
                androidx.compose.foundation.layout.FlowRow(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 22.dp),
                    horizontalArrangement = Arrangement.spacedBy(22.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    socials.forEach { l ->
                        Word(l.word, pixel(14.sp, Ink.mid), touch = 8.dp) {
                            runCatching { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(l.url)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
                        }
                    }
                }
            }
        }
        // the playlists they're on (YouTube Music's "featured on", and their own; Spotify's "discovered on" after, the
        // full build signed in to Spotify), each opening as any list
        val onLists = i?.featured.orEmpty()
        if (onLists.isNotEmpty() || spotifyLists.isNotEmpty()) item(key = "featured") {
            Label("on playlists")
            LazyRow(Modifier.tvShelf(), state = tvRowState(), contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                // one of each in turn (youtube first), so neither pushes the other off the first screen
                val both = buildList<Pair<TubeList?, SpotifyHome.Item?>> {
                    for (k in 0 until maxOf(onLists.size, spotifyLists.size)) { onLists.getOrNull(k)?.let { add(it to null) }; spotifyLists.getOrNull(k)?.let { add(null to it) } }
                }
                items(both, key = { (y, sp) -> y?.id ?: sp?.uri.orEmpty() }) { (y, sp) -> Box(Modifier.width(130.dp)) {
                    if (y != null) Tile(null, y.name, "youtube music", face = y.art, dither = true, held = { Held.list(tubeListHeld(y, pages, hide = false)) }) { pages.open(Page.TubeList(y)) }
                    else if (sp != null) SpotifyTile(sp) { pages.open(it) }
                } }
            }
            Spacer(Modifier.height(18.dp))
        }
        alsoLike.takeIf { it.isNotEmpty() }?.let { like ->
            item {
                Label("fans also like")
                LazyRow(Modifier.tvShelf(), state = tvRowState(), contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    items(like, key = { it.id.ifEmpty { it.name } }) { a ->
                        Column(Modifier.width(130.dp).clickable(remember { MutableInteractionSource() }, indication = null,
                            onClick = felt { pages.open(Page.TubeArtist(a)) })) {
                            CoverOf(remember(a.face) { a.face?.let { faceSong(a.name, it) } }, a.name, Modifier.fillMaxWidth().aspectRatio(1f))
                            Spacer(Modifier.height(8.dp))
                            UnderCover(a.name, "artist", pixel(12.sp, Ink.mid))
                        }
                    }
                }
            }
        }
    } }
}

/**
 * A list page's top: its cover small at the left, its name at the right. A playlist's own cover often carries its title,
 * so the name never goes over it (2026-12-03, Bronson: the page needed a new design; the name on the cover's foot read as one blur).
 */
@Composable
internal fun ListTitle(name: String, face: Song? = null, dither: Boolean = true) {
    if (face != null) {
        // a small cover at the left, the name at its right and down at its foot (2026-12-03, Bronson: the full-width cover
        // was too much for a list; the name never goes over a cover, which often carries its own title)
        Row(verticalAlignment = Alignment.Bottom) {
            val side = if (Device.tv) 168.dp else 112.dp
            Box(Modifier.size(side)) {
                // a playlist in the print chosen for lists, a record as it is
                if (dither) Covered(face, Modifier.fillMaxSize(), px = 600) else CoverOf(face, name, Modifier.fillMaxSize(), px = 600)
            }
            Spacer(Modifier.width(16.dp))
            BasicText(name.head(), style = headline(if (Device.tv) 26.sp else 28.sp), maxLines = 4, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        }
    } else BasicText(name.head(), style = headline(if (Device.tv) 30.sp else 36.sp), maxLines = 3, overflow = TextOverflow.Ellipsis)
}

/** A list's facts: its count in dots, then its running time and where it's from. */
@Composable
internal fun ListFacts(count: Int?, ms: Long, source: String = "") {
    if (count == null) { BasicText("reading it" + if (source.isNotEmpty()) " from $source" else "", style = pixel(12.sp, Ink.mid)); return }
    Row(verticalAlignment = Alignment.Bottom) {
        BasicText("$count", style = androidx.compose.ui.text.TextStyle(fontFamily = DotMatrix.Doto, fontSize = 48.sp, color = Ink.ink, lineHeight = 46.sp))
        BasicText(if (count == 1) "song" else "songs", style = pixel(12.sp, Ink.mid), modifier = Modifier.padding(start = 10.dp, bottom = 6.dp))
        val said = listOfNotNull(ms.takeIf { it > 0 }?.let { if (it >= 3_600_000) "${it / 3_600_000} h ${it / 60_000 % 60} min" else "${it / 60_000} min" }, source.takeIf { it.isNotEmpty() }).joinToString("  ·  ")
        if (said.isNotEmpty()) BasicText("  ·  $said", style = pixel(12.sp, Ink.dim), modifier = Modifier.padding(bottom = 6.dp))
    }
}

/** A list's three things to do: play (the one filled pill), shuffle (a hairline) and mix; words on a TV, where the remote focuses them. */
@Composable
internal fun ListActions(all: List<Song>, name: String, from: Pair<String, String>?, mix: Boolean = true) {
    if (onTv()) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Act("Play", filled = true, first = true) { Playback.play(all, 0, from = from) }
            Act("Shuffle") { Playback.play(all.shuffled(), 0, from = from) }
            MixWord(name, all, Modifier.padding(end = 26.dp))
        }
        return
    }
    // one size each across the page (2026-12-15, Bronson: loved's buttons looked messy; every list the same since)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Pill("Play", Modifier.weight(1f), filled = true) { Playback.play(all, 0, from = from) }
        Pill("Shuffle", Modifier.weight(1f)) { Playback.play(all.shuffled(), 0, from = from) }
        if (mix && all.size >= 3) MixWord(name, all, Modifier.weight(1f), pill = true)
    }
}

/** An action on a record, artist or loved page: a pill (the filled one is the page's one thing, `off` dims a switch that is off); a word on a TV. */
@Composable
internal fun Act(text: String, filled: Boolean = false, off: Boolean = false, first: Boolean = false, onClick: () -> Unit) {
    // a TV: the same pills, with room between for the ring the remote draws round the lit one
    if (onTv()) Pill(text, Modifier.padding(end = 12.dp).then(if (first) Modifier.tvFirst() else Modifier), filled = filled, off = off, onClick = onClick)
    else Pill(text, filled = filled, off = off, onClick = onClick)
}

/** A small thing to do: a hairline chip, a plain word on a TV. */
@Composable
internal fun Do(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Chip(text, false, if (onTv()) modifier.padding(end = 12.dp) else modifier, act = true, onClick = onClick)
}

/** The words a list page keeps out of the way (keep offline, covers, hide...): one small word that unfolds them. */
@Composable
internal fun MoreWords(content: @Composable () -> Unit) {
    var more by remember { mutableStateOf(false) }
    if (onTv()) {
        Chip(if (more) "less" else "more", false, Modifier.padding(top = 4.dp), act = true) { more = !more }
        if (more) { Spacer(Modifier.height(6.dp)); content() }
        return
    }
    val pill = Ink.shape(50)
    val card = Ink.shape(20.dp)
    Spacer(Modifier.height(8.dp))
    BasicText(if (more) "less" else "more", style = pixel(13.sp, Ink.mid), modifier = Modifier.clip(pill).border(1.dp, Ink.line, pill)
        .clickable(remember { MutableInteractionSource() }, indication = null, onClick = felt { more = !more }).padding(horizontal = 16.dp, vertical = 10.dp))
    if (more) Column(Modifier.padding(top = 8.dp).fillMaxWidth().clip(card).background(Ink.raised).border(1.dp, Ink.line, card).padding(14.dp)) { content() }
}

/** A heading over a TV page's list, at the list's own left. */
@Composable
private fun TvLabel(text: String) = BasicText(text.head(), style = headline(18.sp, Ink.mid), modifier = Modifier.padding(top = 22.dp, bottom = 10.dp))

/**
 * An artist on a TV, the left: their photo (still, in the dither or as it is), their name, how many listen and what
 * there is, play, shuffle and radio (the remote starts on play), and the first line said of them.
 */
@Composable
private fun TvArtistSide(name: String, i: ArtistInfo?, room: Dp, records: Int, yours: Int, playable: List<Song>, reading: Boolean) {
    val side = room.coerceAtMost(240.dp)
    Box(Modifier.size(side).dotShadow().soft()) {
        val photo = i?.photo
        if (photo != null) {
            val still = remember(photo) { photoSong(name, photo) }
            // as it is on a TV (2026-11-10), whatever the phone's set
            AsItIs(still, Modifier.fillMaxSize())
        } else Box(Modifier.fillMaxSize().background(Ink.black))
    }
    Spacer(Modifier.height(22.dp))
    BasicText((i?.name ?: name).head(), style = headline(30.sp).copy(lineHeight = 30.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
    Spacer(Modifier.height(6.dp))
    BasicText(listOfNotNull(
        i?.audience?.takeIf { it.isNotEmpty() }?.lowercase()?.replace("monthly audience", "a month"),
        records.takeIf { it > 0 }?.let { "$it ${if (it == 1) "record" else "records"}" },
        yours.takeIf { it > 0 }?.let { "$it of yours" },
    ).joinToString("  ·  ").ifEmpty { if (reading && YouTubeAccount.available) "reading it from youtube music" else "" }, style = pixel(12.sp, Ink.mid))
    SupportLine(i?.name ?: name, i?.top.orEmpty().map { it.title }, Modifier.padding(top = 8.dp))
    Spacer(Modifier.height(14.dp))
    if (playable.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Act("Play", filled = true, first = true) { Playback.play(playable, 0) }
        Act("Shuffle") { Playback.play(playable.shuffled(), 0) }
        Act("Start radio") { Playback.startRadio(playable.first()) }
    }
    i?.about?.let { Bio.of(it) }?.first?.takeIf { it.isNotEmpty() }?.let { about ->
        val said = remember(about) { pullQuote(about).first ?: about }
        Spacer(Modifier.height(16.dp))
        BasicText(said.lowercase(), style = pixel(12.sp, Ink.ink.copy(alpha = .75f)).copy(lineHeight = 18.sp), maxLines = 4, overflow = TextOverflow.Ellipsis)
    }
}

/** Every song heard in the DJ sets you've played (FromSets), the newest first: played, shuffled, mixed, like any list. */
@Composable
private fun FromSetsPage(pages: Pages) {
    val covers by ListCovers.on.collectAsState()
    val songs by FromSets.songs.collectAsState()
    val list = pageList()
    FrostedPage(onClose = { pages.close() }) { frost, top -> ListPageBody(frost, top, list, head = {
            Column {
                BasicText("FROM DJ SETS", style = headline(36.sp), maxLines = 2)
                Spacer(Modifier.height(6.dp))
                BasicText("${songs.size} songs heard in the sets you played, the newest first", style = pixel(12.sp, Ink.mid))
                Spacer(Modifier.height(14.dp))
                if (songs.isNotEmpty()) ListActions(songs, "from dj sets", null)
                MixProgress("from dj sets")
                Spacer(Modifier.height(14.dp))
            }
        }) {
        item(key = "find") { FindRow("", {}, songs.size, songs.size.coerceAtMost(8)) }
        itemsIndexed(songs, key = { _, s -> s.id }) { i, s -> Box { SongRow(s, pages = pages, cover = covers) { Playback.play(songs, i) } } }
    } }
}

/** The songs kept on the phone (your server's, YouTube Music's), to play with no signal; each let go from its options. */
@Composable
private fun KeptPage(pages: Pages) {
    val covers by ListCovers.on.collectAsState()
    val ctx = LocalContext.current
    val kept by Offline.kept.collectAsState()
    // a song once, your server's copy first, where one's kept twice (Offline.tidy makes it once; till then, shown once);
    // music only: a kept episode is the podcast's, listed with its show (2026-12-18, Bronson: episodes among the songs)
    val songs = remember(kept) { kept.mapNotNull { Library.song(it) }.filter { !it.episode } + Offline.tubeSongs(ctx).filter { it.id in kept } }
        .let { l -> remember(l) { l.distinctBy { it.id }.distinctBy(Offline::keyOf).sortedBy { Library.sortName(it.artist) + it.album + it.title } } }
    // a song found in it (ListFind)
    var find by remember { mutableStateOf("") }
    val shown = remember(songs, find) { matching(songs, find) }
    val list = pageList()
    FrostedPage(onClose = { pages.close() }) { frost, top -> ListPageBody(frost, top, list, head = {
            Column {
                BasicText("KEPT ON THIS PHONE", style = headline(36.sp), maxLines = 2)
                Spacer(Modifier.height(6.dp))
                BasicText("${songs.size} songs, to play with no signal · %.1f gb".format(java.util.Locale.ROOT, Offline.bytes(ctx) / 1e9), style = pixel(12.sp, Ink.mid))
                Spacer(Modifier.height(14.dp))
                if (songs.isNotEmpty()) ListActions(songs, "kept", null)
                MixProgress("kept")
                Spacer(Modifier.height(14.dp))
            }
        }) {
        item(key = "find") { FindRow(find, { find = it }, shown.size, songs.size) }
        itemsIndexed(shown, key = { _, s -> s.id }) { i, s -> Box { SongRow(s, pages = pages, cover = covers) { Playback.play(shown, i) } } }
    } }
}

/**
 * A week's cover: the tape where it asks for one ([Tape]), else its four covers ([Mosaic]).
 */
@Composable
fun WeekCover(w: Weekly.Week, modifier: Modifier) = if (w.tape) Tape(w, modifier) else Mosaic(w.songs, modifier)

/**
 * The tape (2026-11-18, the GTA mix, Bronson's pick of three): every one of a week's covers in the dither, each in its
 * own record's colour, five across and five down (the first again where there are fewer, and under the band), and its name
 * on a black band across the middle like a cassette's label, its `sides` small under it.
 */
@Composable
fun Tape(w: Weekly.Week, modifier: Modifier) {
    BoxWithConstraints(modifier.background(Ink.black)) {
        val side = maxWidth
        val cell = side / 5
        val px = with(LocalDensity.current) { cell.roundToPx() }
        val all = remember(w.songs) { w.songs.distinctBy { it.art ?: it.albumId } }
        if (all.isNotEmpty()) Column {
            // the middle row is under the band: there the first five again, so twenty all show above and below it
            for (r in 0 until 5) Row { for (c in 0 until 5) Dithered(all[(if (r == 2) c else (if (r < 2) r else r - 1) * 5 + c) % all.size], Modifier.size(cell), px = px, own = true, trim = true) }
        }
        val k = with(LocalDensity.current) { 1.dp.toSp().value }
        val big = (side.value * .15f * k).sp
        Column(Modifier.align(Alignment.Center).fillMaxWidth().background(Ink.black).padding(horizontal = side * .05f, vertical = side * .032f)) {
            BasicText(w.title.head(), style = headline(big).copy(lineHeight = big * .86f), maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (w.sides.isNotEmpty()) Row(Modifier.fillMaxWidth().padding(top = side * .024f), horizontalArrangement = Arrangement.SpaceBetween) {
                w.sides.take(2).forEach { BasicText(it.lowercase(), style = pixel(12.sp, Ink.mid), maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
        }
    }
}

/** Four of a week's covers in the dither, two by two, edge to edge: ink weekly's own cover. */
@Composable
fun Mosaic(songs: List<Song>, modifier: Modifier) {
    BoxWithConstraints(modifier.background(Ink.black)) {
        val cell = maxWidth / 2
        val px = with(LocalDensity.current) { cell.roundToPx() }
        // four with a picture first (a pick with none left a hole, only three showing), the rest only to fill
        val four = (songs.filter { it.art != null }.distinctBy { it.art } + songs.filter { it.art == null }.distinctBy { it.albumId }).take(4)
        Column {
            for (r in 0..1) Row {
                for (c in 0..1) four.getOrNull(r * 2 + c)?.let {
                    if (Device.tv) TvDithered(it, Modifier.size(cell), px)
                    // the albums' own covers, as they are (2026-12-09, Bronson: no effects), each a rounded tile with a small gap
                    else Box(Modifier.size(cell).padding(2.dp).clip(Ink.shape(Soft.COVER))) { CoverOf(it, it.album, Modifier.fillMaxSize(), px = px) }
                } ?: Spacer(Modifier.size(cell))
            }
        }
    }
}

/**
 * A TV's dithered cover, drawn once (no developing in: a dozen frames each on a slow box, every time INK opened, the
 * week's covers always late; 2026-11-10) and kept, so a page come back to has it at once; a short fade the first time.
 */
object TvMosaic {
    private val kept = android.util.LruCache<String, androidx.compose.ui.graphics.ImageBitmap>(12)
    private fun key(s: Song, px: Int) = (s.art ?: s.albumId) + ":" + px
    fun kept(s: Song, px: Int) = kept.get(key(s, px))

    suspend fun draw(c: android.content.Context, s: Song, px: Int, density: Float): androidx.compose.ui.graphics.ImageBitmap? {
        kept.get(key(s, px))?.let { return it }
        val cover = Covers.of(c, s, px) ?: return null
        return kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            Looks.draw(cover.image.asAndroidBitmap(), Look.DITHER, cover.accent, px.toFloat(), density)?.asImageBitmap()
        }?.also { kept.put(key(s, px), it) }
    }

    /** This week's four drawn ahead, at the size INK shows them on a TV (half a header: [headerSide]). */
    suspend fun warm(c: android.content.Context, songs: List<Song>) {
        val m = c.resources.displayMetrics
        val h = m.heightPixels / m.density
        val px = (minOf(420f, h * .55f) / 2f * m.density).roundToInt()
        songs.distinctBy { it.art ?: it.albumId }.take(4).forEach { runCatching { draw(c, it, px, m.density) } }
    }
}

@Composable
private fun TvDithered(s: Song, modifier: Modifier, px: Int) {
    val ctx = LocalContext.current
    val density = LocalDensity.current.density
    val had = remember(s, px) { TvMosaic.kept(s, px) }
    val img by androidx.compose.runtime.produceState(had, s, px) { if (value == null) value = TvMosaic.draw(ctx, s, px, density) }
    val shown = remember(s, px) { Animatable(if (had != null) 1f else 0f) }
    LaunchedEffect(img) { if (img != null) shown.animateTo(1f, tween(300)) }
    Box(modifier.background(Ink.black)) {
        img?.let { Image(it, null, Modifier.fillMaxSize().graphicsLayer { alpha = shown.value }, contentScale = ContentScale.Crop,
            filterQuality = androidx.compose.ui.graphics.FilterQuality.None) }
    }
}

/** A week of ink weekly: its mosaic across the page, its name and note, its songs as a chart, the weeks before. */
@Composable
private fun WeeklyPage(number: Int, pages: Pages) {
    val weeks by Weekly.weeks.collectAsState()
    val w = weeks.firstOrNull { it.week == number } ?: weeks.firstOrNull() ?: return
    val list = pageList()
    FrostedPage(onClose = { pages.close() }) { frost, top -> LazyColumn(
        state = list,
        modifier = Modifier.fillMaxSize().hazeSource(frost).windowInsetsPadding(bars.only(WindowInsetsSides.Horizontal)),
        contentPadding = PaddingValues(top = top, bottom = LocalFoot.current + 24.dp),
    ) {
        item { Column(Modifier.cascade(0)) {
            // its name under its covers (2026-12-09, Bronson: nothing over them), the tape its own band
            BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.BottomStart) {
                WeekCover(w, Modifier.size(headerSide(maxWidth)).align(Alignment.Center))
            }
            Column(Modifier.padding(horizontal = 20.dp)) {
                if (!w.tape) BasicText(w.title.head(), style = headline(40.sp), maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 16.dp))
                Spacer(Modifier.height(14.dp))
                BasicText(listOf(w.heading, Weekly.day(w.date)).filter { it.isNotEmpty() }.joinToString("   "), style = pixel(12.sp, Ink.mid))
                if (w.note.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    BasicText(w.note, style = pixel(13.sp, Ink.ink.copy(alpha = .75f)).copy(lineHeight = 22.sp))
                }
                Spacer(Modifier.height(12.dp))
                BasicText("${w.songs.size} songs   ${w.songs.sumOf { it.duration } / 60_000} min", style = pixel(12.sp, Ink.mid))
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Act("Play", filled = true, first = true) { Playback.play(w.songs, 0) }
                    Act("Shuffle") { Playback.play(w.songs.shuffled(), 0) }
                    MixWord("ink weekly $number", w.songs)
                }
                MixProgress("ink weekly $number")
                Spacer(Modifier.height(14.dp))
            }
        }}
        // the songs as a chart: the place big beside each (no keys: a song could be picked twice)
        itemsIndexed(w.songs) { n, s -> Box(Modifier.cascade(n + 1)) {
            Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                BasicText("${n + 1}", style = headline(30.sp), modifier = Modifier.width(52.dp))
                Box(Modifier.weight(1f)) { SongRow(s, pages = pages) { Playback.play(w.songs, n) } }
            }
        }}
        val before = weeks.filter { it.week != w.week }
        if (before.isNotEmpty()) {
            item { Spacer(Modifier.height(18.dp)); Label("the weeks before") }
            items(before, key = { it.week }) { b ->
                Row(Modifier.fillMaxWidth().clickable(remember { MutableInteractionSource() }, indication = null, onClick = felt { pages.open(Page.Weekly(b.week)) })
                    .padding(horizontal = 20.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    BasicText("${b.week}", style = headline(22.sp, Ink.mid), modifier = Modifier.width(52.dp))
                    Column(Modifier.weight(1f)) {
                        BasicText(b.title.head(), style = headline(18.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
                        BasicText(listOf(Weekly.day(b.date), "${b.songs.size} songs").filter { it.isNotEmpty() }.joinToString("   "), style = pixel(12.sp, Ink.mid))
                    }
                }
            }
        }
    } }
}

/**
 * Bringing a playlist in: its link pasted (Spotify's in the full build, Apple Music's, Deezer's: [LinkedPlaylist]; files and
 * Exportify gone 2026-12-17, Bronson: "simplify how people bring in playlists"), or signed in to Spotify (the full build:
 * your playlists listed, one picked); its songs matched (yours first, else YouTube Music's), then made where you keep
 * playlists (YouTube Music, your server), or played as it is. What wasn't found is listed, dim.
 */
@Composable
private fun ImportPage(pages: Pages, start: SpotifyLibrary.Theirs? = null) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var link by remember { mutableStateOf("") }
    var chosen by remember { mutableStateOf<SpotifyLibrary.Listed?>(null) }
    var progress by remember { mutableStateOf(0) }
    var matched by remember { mutableStateOf<List<Song?>?>(null) }
    var said by remember { mutableStateOf<String?>(null) }
    // the Spotify playlist it came from (signed in), so the copy made can be kept in step with it (InStep)
    var fromSpotify by remember { mutableStateOf<String?>(null) }
    // signed in to Spotify: your playlists, read once the sign-in comes back; one tapped, its songs read in
    val spotifyAt by Spotify.at.collectAsState()
    var theirs by remember { mutableStateOf<List<SpotifyLibrary.Theirs>?>(null) }
    var wanted by remember { mutableStateOf<SpotifyLibrary.Theirs?>(null) }
    var reading by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(spotifyAt) {
        if (!Spotify.ready()) return@LaunchedEffect
        if (theirs == null) theirs = Spotify.playlists() ?: run { said = "spotify didn't say. sign in again"; null }
        wanted?.let { w ->
            reading = 0
            val songs = Spotify.songs(w.id) { reading = it }
            reading = null; wanted = null
            if (songs.isNullOrEmpty()) said = "spotify didn't give that one's songs" else { chosen = SpotifyLibrary.Listed(w.name, songs); fromSpotify = w.id }
        }
    }
    fun open(w: SpotifyLibrary.Theirs) {
        wanted = w; said = null
        // the passes last an hour: an older one signs in again (straight through), then reads it
        if (Spotify.ready()) scope.launch {
            reading = 0
            val songs = Spotify.songs(w.id) { reading = it }
            reading = null; wanted = null
            if (songs.isNullOrEmpty()) said = "spotify didn't give that one's songs" else { chosen = SpotifyLibrary.Listed(w.name, songs); fromSpotify = w.id }
        } else Spotify.signIn(ctx)
    }
    // a playlist's link: read from the service's public page (Spotify's stops at 100 songs: signed in, every one)
    val services = if (Spotify.available) "spotify, apple music or deezer" else "apple music or deezer"
    fun paste() = scope.launch {
        val url = link.trim()
        if (url.isEmpty()) return@launch
        if (!LinkedPlaylist.isLink(url) || (!Spotify.available && "spotify.com" in url)) { said = "that isn't a playlist's link: copy one from $services (share, copy link)"; return@launch }
        reading = 0; said = null
        val read = withContext(Dispatchers.IO) { LinkedPlaylist.read(url) }
        val sid = read?.spotify
        val whole = if (sid != null && read.list.songs.size >= 100 && Spotify.ready()) Spotify.songs(sid) { reading = it }?.takeIf { it.size > read.list.songs.size } else null
        reading = null
        if (read == null) said = "couldn't read that playlist. is it public?"
        else {
            chosen = if (whole != null) read.list.copy(songs = whole) else read.list; fromSpotify = sid
            if (sid != null && whole == null && read.list.songs.size >= 100) said = "spotify's page gives the first 100 songs. sign in to spotify for all of them"
        }
    }
    // a long list shows after its first page of 40 and fills behind (2,000 liked songs made the page wait for every one)
    var finding by remember { mutableStateOf(false) }
    // opened with one picked: read at once, as if tapped
    LaunchedEffect(Unit) { start?.let { open(it) } }
    LaunchedEffect(chosen) {
        val c = chosen ?: return@LaunchedEffect
        progress = 0; matched = null; said = null; finding = true
        matched = Import.match(c.songs, { progress = it }) { part -> matched = part }
        finding = false
    }
    FrostedPage(onClose = { pages.close() }) { frost, top -> LazyColumn(
        modifier = Modifier.fillMaxSize().hazeSource(frost).windowInsetsPadding(bars.only(WindowInsetsSides.Horizontal)),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = top + 14.dp, bottom = LocalFoot.current + 24.dp),
    ) {
        val c = chosen
        val m = matched
        item {
            BasicText((c?.name ?: "IMPORT A PLAYLIST").head(), style = headline(40.sp), maxLines = 3, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(10.dp))
            when {
                c == null && reading != null -> BasicText(wanted?.let { "reading ${it.name.lowercase()}: $reading songs" } ?: if (reading == 0) "reading it" else "reading it: $reading songs", style = pixel(12.sp, Ink.mid))
                c == null -> {
                    val list = theirs
                    BasicText("paste a playlist's link from $services. each song is found here, yours first" +
                        (if (YouTubeMusic.available) ", else on youtube music" else "") + ".", style = pixel(12.sp, Ink.ink.copy(alpha = .75f)).copy(lineHeight = 20.sp))
                    Spacer(Modifier.height(16.dp))
                    Field("playlist link", link, { link = it; said = null }, "paste it here", androidx.compose.ui.text.input.KeyboardType.Uri)
                    Act("Import", filled = true, first = true) { paste() }
                    said?.let { Spacer(Modifier.height(12.dp)); BasicText(it, style = pixel(12.sp, Ink.mid)) }
                    // signed in to spotify (the full build): every playlist you have, liked songs too, listed under
                    if (Spotify.available) {
                        Spacer(Modifier.height(30.dp))
                        if (list == null) {
                            BasicText("or sign in to spotify to pick from your own playlists and liked songs. your sign-in stays on this phone.", style = pixel(12.sp, Ink.mid).copy(lineHeight = 20.sp))
                            Spacer(Modifier.height(6.dp))
                            Word("sign in to spotify", pixel(14.sp), touch = 8.dp) { said = null; if (Spotify.ready()) scope.launch { theirs = Spotify.playlists() } else Spotify.signIn(ctx) }
                        } else BasicText("or one of your spotify playlists", style = pixel(12.sp, Ink.mid))
                    }
                }
                m == null -> {
                    // a line filling as they're found, as the player's fills with the song
                    val filled by androidx.compose.animation.core.animateFloatAsState(
                        if (c.songs.isEmpty()) 0f else progress / c.songs.size.toFloat(), tween(Motion.ENTER, easing = Motion.expo), label = "found")
                    Box(Modifier.fillMaxWidth().height(2.dp).background(Ink.line)) {
                        Box(Modifier.fillMaxWidth(filled).height(2.dp).background(Ink.ink))
                    }
                    Spacer(Modifier.height(8.dp))
                    BasicText("finding ${progress} of ${c.songs.size}", style = pixel(12.sp, Ink.mid))
                }
                else -> {
                    val found = m.filterNotNull()
                    BasicText(if (finding) "finding ${progress} of ${c.songs.size}   ${found.size} found so far"
                        else "${found.size} of ${c.songs.size} found   ${found.count { !it.tube }} yours", style = pixel(12.sp, Ink.mid))
                    Spacer(Modifier.height(16.dp))
                    Word("play it", pixel(14.sp), touch = 8.dp) { Playback.play(found, 0) }
                    // kept only when every song's been looked for (the copy made is the whole list)
                    if (!finding) KeepIt(c.name, found, pages, spotify = fromSpotify, songs = c.songs, auto = fromSpotify != null)
                    said?.let { Spacer(Modifier.height(10.dp)); BasicText(it, style = pixel(12.sp, Ink.mid)) }
                    Spacer(Modifier.height(14.dp))
                }
            }
        }
        // your spotify playlists: one picked
        if (c == null && reading == null) theirs?.let { all ->
            items(all, key = { it.id }) { l ->
                Column(Modifier.fillMaxWidth().clickable(remember { MutableInteractionSource() }, indication = null, onClick = felt { open(l) }).padding(vertical = 9.dp)) {
                    BasicText(l.name.head(), style = headline(22.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (l.by.isNotBlank()) BasicText(l.by.lowercase(), style = pixel(12.sp, Ink.mid))
                }
            }
        }
        // the songs: found ones to play, the rest dim
        if (c != null && m != null) itemsIndexed(c.songs.take(m.size)) { i, s ->
            val song = m.getOrNull(i)
            if (song != null) SongRow(song, number = "${i + 1}", pages = pages) { Playback.play(m.filterNotNull(), m.subList(0, i).count { it != null }) }
            else Row(Modifier.padding(vertical = 8.dp)) {
                BasicText("${i + 1}", style = pixel(12.sp, Ink.dim), modifier = Modifier.width(30.dp))
                Column {
                    BasicText(s.title.head(), style = headline(19.sp, Ink.dim), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    BasicText("${s.artist.lowercase()}   not found", style = pixel(12.sp, Ink.dim))
                }
            }
        }
    } }
}

/**
 * Your server's songs here kept on the phone: "keep offline"; while they come, "keeping 4 of 12"; all here,
 * "offline" lit, and a tap then "remove it" lit a moment (a second tap lets them go). Nothing for songs not the server's.
 */
@Composable
fun KeepOffline(songs: List<Song>, size: androidx.compose.ui.unit.TextUnit = 14.sp) {
    val ctx = LocalContext.current
    // your server's and YouTube Music's (the full build)
    val server = remember(songs) { songs.filter { Offline.keepable(it) } }
    if (server.isEmpty()) return
    val kept by Offline.kept.collectAsState()
    val keeping by Offline.keeping.collectAsState()
    val here = server.count { it.id in kept }
    val coming = server.count { it.id in keeping }
    // while some are on their way: how far, every half second, and what's whole
    var done by remember { mutableStateOf(0f) }
    LaunchedEffect(coming > 0) {
        while (coming > 0) {
            done = withContext(Dispatchers.IO) { Offline.refresh(ctx); Offline.progress(ctx, server.map { it.id }) }
            kotlinx.coroutines.delay(500)
        }
    }
    var sure by remember { mutableStateOf(false) }
    LaunchedEffect(sure) { if (sure) { delay(3_000); sure = false } }
    when {
        coming > 0 -> Filling("keeping $here of ${server.size}", done, Modifier.padding(vertical = 8.dp), size)
        here == server.size -> Chip(if (sure) "remove it" else "offline", true) {
            if (!sure) sure = true else { sure = false; Offline.remove(ctx, server.map { it.id }) }
        }
        else -> Chip("keep offline", false, act = true) { Offline.keep(ctx, server) }
    }
}

/** Words filling with ink from the left as something comes (the rest dim): progress without a bar. */
@Composable
fun Filling(text: String, done: Float, modifier: Modifier = Modifier, textSize: androidx.compose.ui.unit.TextUnit = 14.sp) {
    val shown by androidx.compose.animation.core.animateFloatAsState(done.coerceIn(0f, 1f), tween(Motion.ENTER, easing = Motion.expo), label = "filling")
    Box(modifier) {
        BasicText(text, style = pixel(textSize, Ink.dim))
        BasicText(text, style = pixel(textSize), modifier = Modifier.drawWithContent {
            clipRect(right = size.width * shown) { this@drawWithContent.drawContent() }
        })
    }
}

/** A bio's first sentence (if it's one to pull out: not too long), and the rest. */
fun pullQuote(about: String): Pair<String?, String> = Bio.pullQuote(about)

/**
 * A picture in the dither (the player's), in its own colour, developing from black (the brightest dots first) once
 * it's read: an artist's photo, and YouTube's mixes and playlists (their own lettering made ink's, a colour to see), these
 * in the look chosen for them ([Covered]).
 */
@Composable
fun Dithered(photo: Song, modifier: Modifier, px: Int = 1080, print0: Print = Print.DITHER, own: Boolean = false, chosen: Boolean = false, trim: Boolean = false) {
    // pictures follow the look page's grid alone, DOT MATRIX or not (2026-11-25, Bronson: "split clean"; DOT MATRIX is the
    // type and the pixel pieces); `chosen` kept for who calls it so
    val print = print0
    // covers set to clear (settings, the look; 2026-11-17, Bronson: for whoever wants no dither, tiles or blur at all):
    // the picture as it is, wherever a print was only the look's; not where a setting of its own chose it (`own`: 1-bit
    // mode, an artist page's dithered)
    if (!own && CoverPrint.on.collectAsState().value == Print.CLEAR) return AsItIs(photo, modifier, px)
    // the grain look is a picture, not dots: drawn apart
    if (print == Print.GRAIN) return Grainy(photo, modifier, px)
    // dots: a halftone drawn as circles (DotPrint); x-ray: inside out in its colour
    if (print == Print.DOTS) return DotPrint(photo, modifier, px)
    if (print == Print.SOFTDOTS) return DotPrint(photo, modifier, px, soft = true)
    if (print == Print.XRAY) return Xrayed(photo, modifier, px)
    // clear: the cover as it is
    if (print == Print.CLEAR) return AsItIs(photo, modifier, px)
    val cover = rememberCover(photo, px)
    val density = LocalDensity.current
    BoxWithConstraints(modifier.background(androidx.compose.ui.graphics.Color.Black)) {
        val side = with(density) { maxWidth.toPx() }
        val frames by androidx.compose.runtime.produceState<List<androidx.compose.ui.graphics.ImageBitmap>?>(null, cover, print) {
            val c = cover ?: return@produceState
            value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                Looks.develop(c.image.asAndroidBitmap().let { if (trim) trimmed(it) else it }, c.accent, side, density.density, print = print)?.map { it.asImageBitmap() }
            }
        }
        val shown = remember(frames) { Animatable(0f) }
        LaunchedEffect(frames) { if (frames != null) { if (Moves.less.value) shown.snapTo(1f) else shown.animateTo(1f, tween(900, easing = Motion.expo)) } }
        frames?.let { f ->
            // the dots drawn as dots, each exactly a whole number of pixels (Looks.cell), the grid centered and cut by
            // the edges, never stretched to fit (2026-11-11: dots of two sizes where a dot came to 7.5 pixels)
            val cell = Looks.cellFor(side, density.density)
            val frame = f[((shown.value * f.size).toInt()).coerceIn(0, f.size - 1)]
            androidx.compose.foundation.Canvas(Modifier.fillMaxSize().clipToBounds()) {
                val w = frame.width * cell; val h = frame.height * cell
                drawImage(frame, srcOffset = androidx.compose.ui.unit.IntOffset.Zero, srcSize = androidx.compose.ui.unit.IntSize(frame.width, frame.height),
                    dstOffset = androidx.compose.ui.unit.IntOffset(((size.width - w) / 2).roundToInt(), ((size.height - h) / 2).roundToInt()),
                    dstSize = androidx.compose.ui.unit.IntSize(w, h), filterQuality = androidx.compose.ui.graphics.FilterQuality.None)
            }
        }
    }
}

/** A mix's or a list's picture in the look chosen for them (settings, the look, COVERS): the dither, tiles or grain. */
@Composable
fun Covered(photo: Song, modifier: Modifier, px: Int = 1080, trim: Boolean = false) = Dithered(photo, modifier.soft(), px, CoverPrint.on.collectAsState().value, chosen = true, trim = trim)

/**
 * An artist's photo as an x-ray in its own accent ([Xray]), developing in from black as covers do; black till it's
 * read. A light x-ray (a dark photo) held down at its foot so the name on it reads, as a clear photo is (nameDim).
 */
@Composable
private fun Xrayed(photo: Song, modifier: Modifier, px: Int = 1080) {
    val cover = rememberCover(photo, px)
    val pic by androidx.compose.runtime.produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, cover) {
        val c = cover ?: return@produceState
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            val img = c.image; val w = img.width; val h = img.height
            val pixels = IntArray(w * h).also { img.readPixels(it) }
            android.graphics.Bitmap.createBitmap(Xray.of(pixels, c.accent.toArgb()), w, h, android.graphics.Bitmap.Config.ARGB_8888).asImageBitmap()
        }
    }
    val shown = remember(photo.id) { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(pic) {
        if (pic != null) { if (Moves.less.value) shown.snapTo(1f) else shown.animateTo(1f, tween(600, easing = Motion.expo)) }
    }
    Box(modifier.background(androidx.compose.ui.graphics.Color.Black)) {
        pic?.let { p ->
            Image(p, null, Modifier.fillMaxSize().graphicsLayer { alpha = shown.value }, contentScale = ContentScale.Crop)
            val dim = remember(p) { nameDim(p) }
            if (dim < 1f) Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 1f - dim)))
        }
    }
}

/**
 * An artist's still photo as their page draws it (settings, the look, ARTIST PAGES: dithered, blur, x-ray or clear):
 * for wherever else their photo stands big (artist of the week, 2026-11-18, Bronson: "should go with what the person
 * chose for the artist page").
 */
@Composable
fun ArtistPhoto(photo: Song, modifier: Modifier) {
    // tiles and dots (2026-11-25), kept apart from the three flags
    when (ArtistLook.extra.collectAsState().value) {
        "tiles" -> return Dithered(photo, modifier, print0 = Print.TILES, own = true, chosen = true)
        "dots" -> return DotPrint(photo, modifier)
        "soft dots" -> return DotPrint(photo, modifier, soft = true)
    }
    val xray by Moving.artistXray.collectAsState()
    val grain = Moving.artistGrain.collectAsState().value && !xray
    val dithered = Moving.artistDither.collectAsState().value && !grain && !xray
    when {
        xray -> Xrayed(photo, modifier)
        grain -> Grainy(photo, modifier)
        dithered -> Dithered(photo, modifier, own = true, chosen = true)
        else -> AsItIs(photo, modifier)
    }
}

/** A picture as it is, filling its space (an artist's photo with the dither off). */
@Composable
private fun AsItIs(photo: Song, modifier: Modifier, px: Int = 1080) {
    val cover = rememberCover(photo, px)
    Box(modifier.background(androidx.compose.ui.graphics.Color.Black)) {
        cover?.let { Image(it.image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
    }
}

/** An artist's name on their photo: big and still when it fits the width, else running across it as the player's does. */
@Composable
private fun NameOn(name: String, modifier: Modifier) {
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val style = headline(64.sp, androidx.compose.ui.graphics.Color(0xFFF1F0EC))
    BoxWithConstraints(modifier) {
        val room = with(LocalDensity.current) { (maxWidth - 40.dp).toPx() }
        val wide = remember(name, room) { measurer.measure(name.uppercase(), style, maxLines = 1, softWrap = false).size.width > room }
        if (wide) Marquee(name, Marquees.on.collectAsState().value, Modifier.fillMaxWidth(), size = 96.sp, color = androidx.compose.ui.graphics.Color(0xFFF1F0EC))
        else BasicText(name.uppercase(), style = style, maxLines = 1, modifier = Modifier.padding(horizontal = 20.dp))
    }
}

/** An artist's wide photo as a song-shaped picture, kept apart from their small face. */
fun photoSong(name: String, photo: String) = faceSong(name, photo).copy(id = "yphoto:$name", albumId = "photo:$name")

/** What was looked for lately, the latest first, eight at most (as the computer's): kept as find closes, and as go plays. */
private object Searches {
    val recent = MutableStateFlow<List<String>>(emptyList())
    private var file: java.io.File? = null

    fun load(c: android.content.Context) {
        if (file != null) return
        val f = java.io.File(c.filesDir, "searches.json").also { file = it }
        recent.value = runCatching { org.json.JSONArray(f.readText()).let { a -> (0 until a.length()).map { a.getString(it) } } }.getOrDefault(emptyList())
    }

    fun keep(q: String) {
        val t = q.trim()
        if (t.length < 2) return
        recent.value = (listOf(t) + recent.value.filterNot { it.equals(t, true) }).take(8)
        runCatching { file?.writeText(org.json.JSONArray(recent.value).toString()) }
    }

    fun forget() { recent.value = emptyList(); file?.delete() }
}

/** The library as find ranks it: each artist, record and song beside its fields folded ([Search.fold]), folded once (the computer's). */
private class FoundIn(
    val artists: List<Pair<ArtistEntry, List<String>>> = emptyList(),
    val albums: List<Pair<Album, List<String>>> = emptyList(),
    val songs: List<Pair<Song, List<String>>> = emptyList(),
) {
    companion object {
        fun of(artists: List<ArtistEntry>, albums: List<Album>, songs: List<Song>, sorts: Map<String, String>): FoundIn {
            // an artist's name folded once, however many songs carry it
            val names = HashMap<String, String>()
            fun f(s: String) = names.getOrPut(s) { Search.fold(s) }
            return FoundIn(
                artists.map { a -> a to listOfNotNull(f(a.name), sorts[a.name]?.let(::f)) },
                albums.map { a -> a to listOf(Search.fold(a.title), f(a.artist), f(Server.sortOf(a.artist))) },
                songs.map { s -> s to listOf(Search.fold(s.title), f(s.artist), Search.fold(s.album), f(Server.sortOf(s.artist))) },
            )
        }
    }
}

/**
 * Find's online asks, one of each kind out at a time (an issue, 2026-12-17: the phone crashed on find unless the words
 * were typed fast). Each rest in the typing asked again, and an ask let go still ran to its end (NewPipe's and the
 * web's reads block, deaf to the coroutine's cancelling), so slow typing piled up dozens of YouTube searches, each a
 * big page read and parsed at once, till the memory ran out. Now a new ask waits on the last of its kind, and one let
 * go while it waited never starts. A failure is no answer, never the app's end (thrown in a produceState, it was).
 */
private object Asking {
    val tube = kotlinx.coroutines.sync.Mutex()
    val videos = kotlinx.coroutines.sync.Mutex()
    val spotify = kotlinx.coroutines.sync.Mutex()
    val stations = kotlinx.coroutines.sync.Mutex()

    suspend fun <T> one(gate: kotlinx.coroutines.sync.Mutex, none: T, ask: suspend () -> T): T = gate.withLock {
        kotlinx.coroutines.currentCoroutineContext().ensureActive()
        try { ask() } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Throwable) {
            android.util.Log.d("ink-youtube", "find: $e"); none
        }
    }
}

/**
 * YouTube Music's answer to what's typed, and to its words alone where it has symbols (YouTube can answer a title's
 * symbols with nothing: "ピーナツ ⧸ 可不"), together; best answers first (the computer's).
 */
private suspend fun tubeFound(text: String): TubeFound = kotlinx.coroutines.coroutineScope {
    val plain = Search.plain(text).takeIf { it != text && Search.enough(it) }
    val asked = async { YouTubeMusic.search(text, all = true) }
    val also = plain?.let { async { YouTubeMusic.search(it, all = true) } }
    val a = asked.await(); val b = also?.await() ?: TubeFound()
    TubeFound(
        Search.best(text, (a.songs + b.songs).distinctBy { it.id }, { it.title }, { it.artist }).take(20),
        Search.best(text, (a.albums + b.albums).distinctBy { it.url }, { it.title }, { it.artist }).take(12),
        (a.artists + b.artists).distinctBy { it.name.lowercase() }.take(8),
        (a.lists + b.lists).distinctBy { it.url }.take(12),
    )
}

/** youtube.com's videos for what's typed and its words alone, together, best answers first. */
private suspend fun tubeVideos(text: String): List<Song> = kotlinx.coroutines.coroutineScope {
    val plain = Search.plain(text).takeIf { it != text && Search.enough(it) }
    val asked = async { runCatching { YouTubeMusic.videos(text) }.getOrDefault(emptyList()) }
    val also = plain?.let { async { runCatching { YouTubeMusic.videos(it) }.getOrDefault(emptyList()) } }
    Search.best(text, (asked.await() + also?.await().orEmpty()).distinctBy { it.id }, { it.title }, { it.artist })
}

/**
 * Find, as ink's run menu: "find >" and what's typed; your artists, records, playlists and songs, radio's stations, and
 * all YouTube Music has (its artists, records, songs and playlists). Forgiving ([Search]): accents, "&", words in any
 * order. Go plays the songs found (yours, else YouTube Music's).
 */
@Composable
private fun FindPage(query: String, onQuery: (String) -> Unit, pages: Pages) {
    val ctx = LocalContext.current
    val albums by Library.albums.collectAsState()
    val songs by Library.songs.collectAsState()
    val serverLists by Server.playlists.collectAsState()
    val tubeLists by YouTubeAccount.playlists.collectAsState()
    LaunchedEffect(Unit) { Searches.load(ctx) }
    val recent by Searches.recent.collectAsState()
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { Searches.keep(pages.query) } }
    val raw = query.trim()
    // a link from another service pasted (PastedLink: Spotify, Apple Music, Deezer, YouTube; the full build): read, then
    // found here by its words, the song or record it was at the top (2026-11-16, as the computer's)
    val pasted = YouTubeMusic.available && PastedLink.isLink(raw)
    val link by androidx.compose.runtime.produceState<PastedLink.Found?>(null, raw) {
        value = null
        if (!pasted) return@produceState
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            PastedLink.read(raw)?.let { f -> f.tubeId?.let { id -> YouTubeMusic.byId(id)?.let { s -> f.copy(title = s.title, artist = s.artist) } } ?: f }
        }
    }
    // what it found: its song to play, its record to open; "reading" while it's read, "none" where YouTube Music hasn't it
    val linked by androidx.compose.runtime.produceState<Any>("reading", link, pasted) {
        val f = link ?: run { value = if (pasted) "reading" else "none"; return@produceState }
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val artist = f.artist.substringBefore(", ")
            when {
                f.tubeId != null -> f.tubeId?.let(YouTubeMusic::byId)
                f.kind == PastedLink.Kind.SONG -> YouTubeMusic.find(f.title, artist)
                else -> YouTubeMusic.findRecord(f.title, artist)
            } ?: "none"
        }
    }
    // searched as its words once read (nothing while it's read: a link's letters find nothing)
    val typed = when { link != null && link!!.title.isNotEmpty() -> "${link!!.artist.substringBefore(", ")} ${link!!.title}"; pasted -> ""; else -> raw }
    val q = Search.fold(typed)
    // asked online as typed (Search.online: the folded words made two titles one, and "愛℃" too short to ask, 2026-11-17,
    // the computer's), once the typing rests, or at once on the keyboard's search (asked again, the same words too)
    var forced by remember { mutableStateOf(0) }
    val online = Search.online(typed)
    val seen = remember { intArrayOf(0) }
    val ask by androidx.compose.runtime.produceState<Pair<String, Int>?>(null, online, forced) {
        if (!Search.enough(online)) { value = null; return@produceState }
        if (forced == seen[0]) kotlinx.coroutines.delay(300)
        seen[0] = forced
        value = online to forced
    }
    // YouTube Music too (the full build): what's typed and its words alone, best answers first
    val tubeAll by androidx.compose.runtime.produceState(TubeFound(), ask) {
        val text = ask?.first
        value = if (!YouTubeMusic.available || text == null) TubeFound() else Asking.one(Asking.tube, TubeFound()) { tubeFound(text) }
    }
    // Spotify's songs too, signed in to it (the full build): its cleaner answer, each played from YouTube Music (SpotifyFind)
    val spotify by androidx.compose.runtime.produceState(emptyList<Song>(), ask) {
        value = emptyList()
        val text = ask?.first ?: return@produceState
        if (!JustYours.on) value = Asking.one(Asking.spotify, emptyList()) { SpotifyFind.songs(ctx, text) }
    }
    // radio's stations by that name (ink radio's own first)
    val stations by androidx.compose.runtime.produceState(emptyList<Song>(), ask) {
        // (just your music: your library and server only)
        value = if (JustYours.on) emptyList() else ask?.let { a -> Asking.one(Asking.stations, emptyList()) { Stations.search(ctx, a.first) } }.orEmpty()
    }
    // youtube.com's own videos (the full build): songs never put on YouTube Music, apart from its songs; none it already gave
    // (none, set to songs only: SongsOnly)
    val songsOnly by SongsOnly.on.collectAsState()
    val videosAll by androidx.compose.runtime.produceState(emptyList<Song>(), ask, songsOnly) {
        val text = ask?.first
        value = if (!YouTubeMusic.available || text == null || songsOnly) emptyList() else Asking.one(Asking.videos, emptyList()) { tubeVideos(text) }
    }
    // a YouTube video's id in what's typed ("[VDvX1hzGZN4]", as a file downloaded from YouTube is often named): that video
    val tubeId = if (pasted || !YouTubeMusic.available) null else Search.tubeId(raw)
    val byId by androidx.compose.runtime.produceState<Song?>(null, tubeId) {
        value = tubeId?.let { id -> Asking.one(Asking.tube, null) { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { YouTubeMusic.byId(id) } } }
    }
    // YouTube Music's songs, less those Spotify's found already (the same song shown once, as Spotify said it)
    val tube = remember(tubeAll, byId, spotify) { val shown = spotify.map { it.id }.toSet(); tubeAll.copy(songs = tubeAll.songs.filter { it.id != byId?.id && it.id !in shown }) }
    // a stream's own link pasted (not a service's): a station
    val streamed = remember(raw) { if (!pasted && RadioBrowser.isStream(raw)) Stations.of(RadioBrowser.pasted(raw)) else null }
    LaunchedEffect(Unit) { KeptStations.load(ctx) }
    val videos = remember(videosAll, tube, byId) {
        val have = (tube.songs.flatMap { listOf(it.id, Radio.key(it.title, it.artist)) } + listOfNotNull(byId?.id)).toSet()
        videosAll.filter { it.id !in have && Radio.key(it.title, it.artist) !in have }.take(12)
    }
    val artists = remember(albums, songs) { artistsOf(albums, songs) }
    // the library folded once as it changes (accents, symbols: the slow part), then ranked off the main thread at each key,
    // a ranking let go as the next key comes stopping there (an issue, 2026-12-09: a big library folded on each key made the
    // typing itself lag; 2026-12-18: each let-go ranking still ran to its end, and folding once is about six times quicker)
    val sorts by Server.artistSort.collectAsState()
    val folded by androidx.compose.runtime.produceState(FoundIn(), artists, albums, songs, sorts) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { FoundIn.of(artists, albums, songs, sorts) }
    }
    val foundArtists by androidx.compose.runtime.produceState(emptyList<ArtistEntry>(), q, folded) { value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { if (q.isEmpty()) emptyList() else folded.artists.mapNotNull { (a, f) -> ensureActive(); Search.ranked(q, f)?.let { it to a } }.sortedBy { it.first }.map { it.second }.take(8) } }
    val foundRecords by androidx.compose.runtime.produceState(emptyList<Album>(), q, folded) { value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { if (q.isEmpty()) emptyList() else folded.albums.mapNotNull { (a, f) -> ensureActive(); Search.ranked(q, f)?.let { it to a } }.sortedBy { it.first }.map { it.second }.take(12) } }
    val foundSongs by androidx.compose.runtime.produceState(emptyList<Song>(), q, folded) { value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { if (q.isEmpty()) emptyList() else folded.songs.mapNotNull { (s, f) -> ensureActive(); Search.ranked(q, f)?.let { it to s } }.sortedBy { it.first }.map { it.second }.take(50) } }
    // your playlists: the server's, and YouTube Music's (signed in)
    val foundLists = remember(q, serverLists) { if (q.isEmpty()) emptyList() else serverLists.mapNotNull { l -> Search.rank(l.name, q)?.let { it to l } }.sortedBy { it.first }.map { it.second }.take(8) }
    val hiddenLists by HiddenLists.ids.collectAsState()
    val foundTubeLists = remember(q, tubeLists, hiddenLists) { if (q.isEmpty()) emptyList() else tubeLists.filter { it.id !in hiddenLists }.mapNotNull { l -> Search.rank(l.name, q)?.let { it to l } }.sortedBy { it.first }.map { it.second }.take(8) }
    // YouTube Music's artists, their faces (any you have already shown as yours); else whose its songs and records are
    // (2026-10-29: Mac DeMarco found, no page of his to open)
    val tubeArtists = remember(q, tube, foundArtists) {
        if (q.isEmpty()) emptyList()
        else tube.artists.ifEmpty { (tube.songs.flatMap { it.artist.split(", ") } + tube.albums.map { it.artist }).map { TubeArtist(it.trim(), null) } }
            .filter { a -> a.name.isNotEmpty() && Search.rank(a.name, q) != null && foundArtists.none { it.name.equals(a.name, true) } }
            .distinctBy { it.name.lowercase() }.take(8)
    }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    val list = pageList()
    val row = Modifier.padding(horizontal = 20.dp)
    FrostedPage { frost, top -> LazyColumn(
        state = list,
        modifier = Modifier.fillMaxSize().hazeSource(frost).windowInsetsPadding(bars.only(WindowInsetsSides.Horizontal)),
        contentPadding = PaddingValues(top = top + (if (onTv()) 40.dp else 14.dp), bottom = LocalFoot.current + 24.dp),
    ) {
        item {
            Row(row, verticalAlignment = Alignment.CenterVertically) {
              val pill = Ink.shape(50)
              Row(Modifier.weight(1f).clip(pill).border(1.dp, Ink.line, pill).padding(horizontal = 16.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                BasicText("find > ", style = pixel(14.sp, Ink.dim))
                // back from a result, what was typed is there, the cursor at its end (it came back at the start)
                var field by remember { mutableStateOf(androidx.compose.ui.text.input.TextFieldValue(query, androidx.compose.ui.text.TextRange(query.length))) }
                // a recent search chosen: in the field, the cursor at its end
                LaunchedEffect(query) { if (field.text != query) field = androidx.compose.ui.text.input.TextFieldValue(query, androidx.compose.ui.text.TextRange(query.length)) }
                BasicTextField(
                    field, { field = it; if (it.text != query) onQuery(it.text) }, singleLine = true,
                    textStyle = pixel(14.sp), cursorBrush = SolidColor(Ink.ink),
                    // the keyboard's search looks now (again, the same words too); a song found is played by a tap
                    // (2026-11-17, a tester: the key to search played the first song instead)
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { Searches.keep(query); forced++ }),
                    modifier = Modifier.weight(1f).focusRequester(focus),
                )
                if (query.isNotEmpty()) Word("clear", pixel(12.sp, Ink.mid), touch = 10.dp) { onQuery("") }
              }
                if (!onTv()) Spacer(Modifier.width(14.dp))
                CloseArrow { pages.close() }
            }
            Spacer(Modifier.height(18.dp))
            // nothing anywhere: here, nor on YouTube Music (once it's had its moment to answer)
            if (ask != null && foundArtists.isEmpty() && foundRecords.isEmpty() && foundSongs.isEmpty() && foundLists.isEmpty() && byId == null && streamed == null &&
                foundTubeLists.isEmpty() && stations.isEmpty() && spotify.isEmpty() && tube.songs.isEmpty() && videos.isEmpty() && tube.albums.isEmpty() && tubeArtists.isEmpty() && tube.lists.isEmpty())
                BasicText("nothing called that", style = pixel(12.sp, Ink.mid), modifier = row)
            // what you looked for lately, a tap to look again
            if (q.isEmpty() && recent.isNotEmpty()) FlowRow(row, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                BasicText("recent", style = pixel(12.sp, Ink.dim), modifier = Modifier.padding(top = 3.dp))
                recent.forEach { r -> Chip(r.lowercase(), false, act = true) { onQuery(r) } }
                Word("clear", pixel(12.sp, Ink.dim), Modifier.padding(top = 2.dp), touch = 6.dp) { Searches.forget() }
            }
        }
        // a stream's own link pasted: played as a station, kept in radio
        streamed?.let { x -> item(key = "stream") {
            Label("a stream's link")
            Box(row) { SongRow(x, pages = pages) { Playback.play(listOf(x), 0) } }
            val kept by KeptStations.all.collectAsState()
            val has = kept.any { it.song.id == x.id }
            Word(if (has) "kept in radio" else "keep it in radio", pixel(13.sp, if (has) Ink.ink else Ink.mid), row.padding(bottom = 10.dp), touch = 8.dp) { KeptStations.toggle(ctx, x, "your link") }
        } }
        // a video's id typed: that video, first
        byId?.let { x -> item(key = "byid") { Label("youtube video $tubeId"); Box(row) { SongRow(x, pages = pages) { Playback.play(listOf(x), 0) } }; Spacer(Modifier.height(10.dp)) } }
        // the pasted link's song or record, at the top
        if (pasted) item {
            Label("from your ${link?.service ?: "link"}")
            when (val x = linked) {
                is Song -> Box(row) { SongRow(x, pages = pages) { Playback.play(listOf(x), 0) } }
                is TubeAlbum -> LazyRow(contentPadding = PaddingValues(horizontal = 20.dp)) { item { TubeTile(x, Modifier.width(130.dp)) { pages.open(Page.Tube(x)) } } }
                else -> BasicText(when {
                    x == "reading" -> "reading the link"
                    link == null -> "couldn't read that link"
                    else -> "${link!!.title.lowercase()} isn't on youtube music; what's like it, below"
                }, style = pixel(12.sp, Ink.mid), modifier = row.padding(bottom = 10.dp))
            }
            Spacer(Modifier.height(10.dp))
        }
        if (foundArtists.isNotEmpty()) {
            item { Label("artists") }
            items(foundArtists, key = { "a" + it.name }) { a -> Box(row) { ArtistRow(a) { pages.open(Page.Artist(a.name)) } } }
        }
        if (foundRecords.isNotEmpty()) item {
            Label("records")
            LazyRow(Modifier.tvShelf(), state = tvRowState(), contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                items(foundRecords, key = { it.id }) { a -> RecordTile(a, Modifier.width(130.dp)) { pages.open(Page.Record(a.id)) } }
            }
            Spacer(Modifier.height(10.dp))
        }
        if (foundLists.isNotEmpty() || foundTubeLists.isNotEmpty()) {
            item { Label("your playlists") }
            items(foundLists, key = { "l" + it.id }) { l -> FoundList(l.name, "${l.count} ${if (l.count == 1) "song" else "songs"}") { pages.open(Page.Playlist(l.id, l.name)) } }
            items(foundTubeLists, key = { "tl" + it.id }) { l -> FoundList(l.name, "on youtube music") { pages.open(Page.TubeList(l)) } }
        }
        // your songs, the first few; then the rest after YouTube Music's (below a whole library's worth, it went unseen)
        val (first, rest) = foundSongs.take(10) to foundSongs.drop(10)
        if (first.isNotEmpty()) {
            item { Label("songs") }
            itemsIndexed(first, key = { _, s -> "s" + s.id }) { i, s ->
                Box(row) { SongRow(s, pages = pages) { Playback.play(foundSongs, i) } }
            }
        }
        // the first few stations, then radio with these words looked for there, every way (2026-11-17, the computer's)
        if (stations.isNotEmpty()) item {
            Label("radio")
            LazyRow(Modifier.tvShelf(), state = tvRowState(), contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                items(stations.take(6), key = { "r" + it.id }) { s -> StationTile(s, false, false, s.artist) { Playback.play(listOf(s), 0) } }
            }
            Word("more stations", pixel(13.sp, Ink.mid), row.padding(top = 8.dp), touch = 8.dp) { RadioAsk.look(online); pages.close() }
            Spacer(Modifier.height(10.dp))
        }
        // Spotify's songs (signed in to it), then what YouTube Music has: its artists, records, songs, then playlists
        if (spotify.isNotEmpty()) item { Label("songs on spotify") }
        itemsIndexed(spotify, key = { _, s -> "p" + s.id }) { i, s ->
            Box(row) { SongRow(s, pages = pages) { Playback.play(spotify, i) } }
        }
        if (tubeArtists.isNotEmpty()) item {
            Label("artists on youtube music")
            LazyRow(Modifier.tvShelf(), state = tvRowState(), contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                items(tubeArtists, key = { "f" + it.id.ifEmpty { it.name } }) { a ->
                    Column(Modifier.width(130.dp).clickable(remember { MutableInteractionSource() }, indication = null,
                        onClick = felt { pages.open(if (a.id.isNotEmpty()) Page.TubeArtist(a) else Page.Artist(a.name)) })) {
                        CoverOf(remember(a.face) { a.face?.let { faceSong(a.name, it) } }, a.name, Modifier.fillMaxWidth().aspectRatio(1f))
                        Spacer(Modifier.height(8.dp))
                        UnderCover(a.name, "artist", pixel(12.sp, Ink.mid))
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }
        if (tube.albums.isNotEmpty()) item {
            Label("records on youtube music")
            LazyRow(Modifier.tvShelf(), state = tvRowState(), contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                items(tube.albums, key = { "ta" + it.url }) { a -> TubeTile(a, Modifier.width(130.dp)) { pages.open(Page.Tube(a)) } }
            }
            Spacer(Modifier.height(10.dp))
        }
        if (tube.songs.isNotEmpty()) item { Label("songs on youtube music") }
        itemsIndexed(tube.songs, key = { _, s -> "t" + s.id }) { i, s ->
            Box(row) { SongRow(s, pages = pages) { Playback.play(tube.songs, i) } }
        }
        if (tube.lists.isNotEmpty()) item {
            Label("playlists on youtube music")
            LazyRow(Modifier.tvShelf(), state = tvRowState(), contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                items(tube.lists, key = { "tp" + it.url }) { a -> TubeTile(a, Modifier.width(130.dp)) { pages.open(Page.Tube(a)) } }
            }
            Spacer(Modifier.height(10.dp))
        }
        if (videos.isNotEmpty()) item { Label("from youtube videos") }
        itemsIndexed(videos, key = { _, s -> "v" + s.id }) { i, s ->
            Box(row) { SongRow(s, pages = pages) { Playback.play(videos, i) } }
        }
        if (rest.isNotEmpty()) {
            item { Label("more of your songs") }
            itemsIndexed(rest, key = { _, s -> "s" + s.id }) { i, s ->
                Box(row) { SongRow(s, pages = pages) { Playback.play(foundSongs, i + first.size) } }
            }
        }
    } }
}

/** A playlist found: its name big, a word on it under. */
@Composable
private fun FoundList(name: String, said: String, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(remember { MutableInteractionSource() }, indication = null, onClick = felt(then = onClick))
        .padding(horizontal = 20.dp, vertical = 9.dp)) {
        BasicText(name.head(), style = headline(19.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
        BasicText(said, style = pixel(12.sp, Ink.mid))
    }
}

/** A YouTube Music record as a tile: its cover (from its link), name and artist. */
@Composable
fun TubeTile(a: TubeAlbum, modifier: Modifier, said: String = a.artist, onClick: () -> Unit) {
    val face = remember(a.url) { tubeFace(a) }
    val haptic = LocalHapticFeedback.current
    val tv = onTv()
    Column(modifier.tvHold { Held.tube(a) }.then(if (tv) Modifier.tvArt(1f) else Modifier).combinedClickable(remember { MutableInteractionSource() }, indication = null, hapticFeedbackEnabled = false,
        onLongClick = { if (!tv) { haptic.performHapticFeedback(HapticFeedbackType.LongPress); Held.tube(a) } }, onClick = felt(then = onClick)).then(if (tv) Modifier.padding(8.dp) else Modifier)) {
        // YouTube's own playlists (its mixes, charts, editors' lists) in the dither, its lettering made ink's
        if (Curation.tubeBranded(a.url, a.artist) && a.art != null) Covered(face, Modifier.fillMaxWidth().aspectRatio(1f), px = 400)
        else CoverOf(face, a.title, Modifier.fillMaxWidth().aspectRatio(1f))
        Spacer(Modifier.height(8.dp))
        UnderCover(a.title, said, pixel(12.sp, Ink.mid), gap = 3.dp)
    }
}

/** A record's face for its cover: a song-shaped stand-in carrying the record's picture. */
fun tubeFace(a: TubeAlbum) = Song(
    id = "y" + a.url.hashCode(), uri = android.net.Uri.EMPTY, title = a.title, artist = a.artist, album = a.title,
    albumId = "ya" + a.url.hashCode(), albumArtist = a.artist, duration = 0, disc = 1, track = 0, year = 0, art = a.art,
)

/** A YouTube Music record's page: its cover, name, play and shuffle, its songs. */
@Composable
private fun TubeAlbumPage(a: TubeAlbum, pages: Pages) {
    // its artist read ahead (their name's a way to their page)
    val ctx = LocalContext.current
    LaunchedEffect(a.artist) { YouTubeAccount.warm(ctx, a.artist) }
    val songs by androidx.compose.runtime.produceState<List<Song>?>(null, a.url) { value = YouTubeMusic.album(a) }
    LaunchedEffect(songs?.firstOrNull()?.id) { Playback.warm(songs?.firstOrNull()) }
    val list = pageList()
    // the cover and the record's words: over the songs on the phone, beside them on a TV (2026-12-05: the phone's one column
    // there showed no cover at all, the buttons wrapping into the songs)
    val head: @Composable (Dp?) -> Unit = { side -> Column(Modifier.cascade(0)) {
            // YouTube's own (its mixes, liked music...): in the dither, as on its tile, never its branding
            val face = remember(a.url) { tubeFace(a) }
            val branded = Curation.tubeBranded(a.url, a.artist) && a.art != null
            if (side != null) Box(Modifier.dotShadow()) {
                if (branded) Covered(face, Modifier.size(side).soft(), px = 720) else CoverOf(face, a.title, Modifier.size(side).soft(), px = 720)
            }
            else BoxWithConstraints(Modifier.bleed(20.dp), contentAlignment = Alignment.Center) {
                if (branded) Covered(face, Modifier.size(headerSide(maxWidth)), px = 1080)
                else CoverOf(face, a.title, Modifier.size(headerSide(maxWidth)))
            }
            Spacer(Modifier.height(18.dp))
            BasicText(a.title.head(), style = headline(if (side != null) 28.sp else 36.sp), maxLines = 3, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(8.dp))
            // a record's artist, their page; a playlist's byline (its maker, "auto playlist") only words
            if (a.playlist || Curation.tubeBranded(a.url, a.artist)) BasicText(a.artist.lowercase(), style = pixel(13.sp, Ink.mid))
            else Word(a.artist.lowercase(), pixel(13.sp, Ink.mid), Modifier.offset(x = (-6).dp), touch = 6.dp) { pages.open(Page.Artist(a.artist)) }
            Spacer(Modifier.height(4.dp))
            val all = songs
            BasicText(if (all == null) "reading it from youtube music" else "${all.size} songs   youtube music", style = pixel(12.sp, Ink.mid))
            Spacer(Modifier.height(16.dp))
            // a playlist or mix played as a DJ's arc, each into the next on the beat (a record keeps its own order)
            if (!all.isNullOrEmpty() && !onTv()) ListActions(all, a.title, null, mix = a.playlist)
            // follow or save under, the width shared (2026-12-15, as every list's)
            if (!all.isNullOrEmpty()) Row(Modifier.then(if (onTv()) Modifier else Modifier.fillMaxWidth().padding(top = 10.dp)), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (onTv()) {
                    Act("Play", filled = true, first = true) { Playback.play(all, 0) }
                    Act("Shuffle") { Playback.play(all.shuffled(), 0) }
                }
                val share = if (onTv()) Modifier else Modifier.weight(1f)
                // a playlist followed: on your lists, itself, fresh each time (2026-11-16, Bronson: "how do you add the
                // entire thing to be saved and viewable on the lists grid"; save had put a playlist among your records,
                // off the lists); not one of yours on YouTube Music, on your lists already
                val tubeLists by YouTubeAccount.playlists.collectAsState()
                val followed by FollowedLists.lists.collectAsState()
                val on = followed.any { FollowedLists.idOf(it) == FollowedLists.idOf(a) }
                if (a.playlist && !Curation.tubeBranded(a.url, a.artist) && (on || tubeLists.none { it.id == FollowedLists.idOf(a) }))
                    Pill(if (on) "Following" else "Follow", share, off = !on) { FollowedLists.set(a, !on) }
                // a record, signed in: saved to your library there (lit), or not
                val who by YouTubeAccount.who.collectAsState()
                val records by YouTubeAccount.records.collectAsState()
                if (who != null && !a.playlist) {
                    val saved = remember(records, a.url) { YouTubeAccount.saved(a) }
                    val scope = rememberCoroutineScope()
                    Pill(if (saved) "Saved" else "Save", share, off = !saved) { scope.launch { YouTubeAccount.save(a, !saved) } }
                }
            }
            // kept on the phone: its own line under the row (as the computer's: beside the rest it was cut short)
            if (!all.isNullOrEmpty()) Box(Modifier.padding(top = 10.dp)) { KeepOffline(all) }
            // the whole of it into the queue, in its order, or into a playlist (#4)
            if (!all.isNullOrEmpty()) WholeWords(all, pages)
            // the mix as it's found: its tempo beating, the songs dropping in
            if (a.playlist) MixProgress(a.title)
            // what critics said of it (a record's, not a playlist's)
            if (!a.playlist) Critics(a.title, a.artist)
            Spacer(Modifier.height(14.dp))
        } }
    val rows: LazyListScope.() -> Unit = {
        val all = songs.orEmpty()
        itemsIndexed(all) { i, s -> Box(Modifier.cascade(i + 1)) { SongRow(s, number = "${i + 1}", pages = pages) { Playback.play(all, i) } }}
    }
    FrostedPage(onClose = { pages.close() }) { frost, top ->
        if (onTv()) TvBeside(frost, top, list, { head(it) }, rows)
        else LazyColumn(
            state = list,
            modifier = Modifier.fillMaxSize().hazeSource(frost).windowInsetsPadding(bars.only(WindowInsetsSides.Horizontal)),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = top + 14.dp, bottom = LocalFoot.current + 24.dp),
        ) { item { head(null) }; rows() }
    }
}

/** One of your playlists on YouTube Music: its name big, play and shuffle, its songs (read only: change it there). */
@Composable
private fun TubeListPage(pl: TubeList, pages: Pages) {
    val covers by ListCovers.on.collectAsState()
    // as it was last read at once, else page by page as it comes
    val songs by androidx.compose.runtime.produceState<List<Song>?>(null, pl.id) {
        YouTubeAccount.playlist(pl.id).collect { value = it }
        if (value == null) value = emptyList()
    }
    LaunchedEffect(songs?.firstOrNull()?.id) { Playback.warm(songs?.firstOrNull()) }
    // a song found in it (ListFind)
    var find by remember { mutableStateOf("") }
    // yours there: a song can be taken out (those taken out are hidden at once)
    val yours by androidx.compose.runtime.produceState(false, pl.id) { value = YouTubeAccount.mine(pl.id) }
    var gone by remember { mutableStateOf(setOf<String>()) }
    val scope = rememberCoroutineScope()
    val list = pageList()
    FrostedPage(onClose = { pages.close() }) { frost, top -> ListPageBody(frost, top, list, head = { Column(Modifier.cascade(0)) {
            ListTitle(pl.name, pl.art?.let { art -> remember(pl.id) { tubeFace(TubeAlbum("https://music.youtube.com/playlist?list=${pl.id}", pl.name, "", art)) } })
            Spacer(Modifier.height(10.dp))
            val all = songs
            ListFacts(all?.size, all?.sumOf { it.duration } ?: 0L, "youtube music")
            Spacer(Modifier.height(12.dp))
            // what it's for in one row; keeping it on the phone its own line (its count grows there); how it's shown and
            // whether it's here at all, small, under (they had wrapped into one ragged block, 2026-11-25)
            // centered: mix's drop-down word stands a little taller than a plain one, and sat low beside them
            if (!all.isNullOrEmpty()) ListActions(all, pl.name, "tube:${pl.id}" to pl.name)
            MixProgress(pl.name)
            // hide: out of ink music's lists and find, YouTube untouched (#1: "delete" alone read as that, and wasn't).
            // Yours (not a mix, not someone else's) can also be deleted from YouTube itself: said so, then "delete it
            // from youtube" lit a moment, as a server playlist's
            val hidden by HiddenLists.ids.collectAsState()
            val mine by androidx.compose.runtime.produceState(false, pl.id) { value = YouTubeAccount.mine(pl.id) }
            var sure by remember { mutableStateOf(false) }
            LaunchedEffect(sure) { if (sure) { delay(3_000); sure = false } }
            val scope = rememberCoroutineScope()
            // wrapped, and delete on a line of its own, as a server playlist's (#44: in one row the last word, delete
            // from youtube, was squeezed to an empty sliver on a narrow phone; tapped twice, it deleted the playlist
            // from YouTube with its name never seen)
            // finding in it, covers, and the rest folded under "more", one row over the songs (2026-12-15)
            val now = songs.orEmpty().filter { it.id !in gone }
            FindRow(find, { find = it }, now.count { matches(it, find) }, now.size, Modifier.padding(top = 10.dp), more = {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!all.isNullOrEmpty()) { Chip("radio", false, act = true) { Playback.startRadio(all.first()) }; KeepOffline(all, 12.sp) }
                    val off = pl.id in hidden
                    Chip(if (off) "show in ink music" else "hide", false, act = true) {
                        HiddenLists.set(pl.id, !off); if (!off) pages.back()
                    }
                }
                if (mine) Chip(if (sure) "delete it from youtube" else "delete from youtube", sure, Modifier.padding(top = 10.dp), act = true) {
                    if (!sure) sure = true else scope.launch { if (YouTubeAccount.deletePlaylist(pl.id)) pages.back() }
                }
                // a copy of a Spotify playlist: kept in step with it (InStep)
                if (mine) Box(Modifier.padding(top = 10.dp)) { InStepLine("youtube", pl.id, pl.name) }
            })
            Spacer(Modifier.height(4.dp))
        }}) {
        val all = songs.orEmpty().filter { it.id !in gone }
        val shown = matching(all, find)
        // no keys: a playlist can hold one song twice
        itemsIndexed(shown) { i, s -> Box(Modifier.cascade(i + 1)) { SongRow(s, pages = pages, cover = covers, onRemove = if (yours) ({
            gone = gone + s.id    // gone at once, back if YouTube refuses
            scope.launch { if (!YouTubeAccount.removeFrom(pl, s)) gone = gone - s.id }
        }) else null) { Playback.play(shown, i, from = "tube:${pl.id}" to pl.name) } }}
    } }
}


/** Where a held song goes into a playlist: a new one ("new >", named there), or one of yours. */
@Composable
private fun AddToPage(s: Song, pages: Pages) = AddToList(s, onDone = { pages.back() }, onClose = { pages.close() })

/** Whether a song can go into one of your playlists: any song can, into your own on the phone (MyLists). */
@Composable
fun canAddToList(s: Song?): Boolean = s != null && MyLists.fits(s)

/**
 * The playlists a song can go into, as a page over what's below (the held song's, or the player's): a new one, or one
 * of yours on this phone (the latest added to first: one tap), your server or YouTube Music; `onDone` with the list's
 * name once it's in.
 */
@Composable
fun AddToList(s: Song, onDone: (String) -> Unit, onClose: () -> Unit) {
    // put in a list while your frequency plays: kept, it steers what comes (YourFrequency.listed)
    val ctx = LocalContext.current
    AddToList(listOf(s), { name -> YourFrequency.listed(ctx, s); onDone(name) }, onClose)
}

/**
 * Several songs into one playlist (picked: Picking). One list of every playlist the songs can go into, wherever it lives
 * (this phone, your server, YouTube Music): a tap puts them in, the place only named when there is more than one. A new
 * playlist is made on the phone unless another place is chosen under its name.
 */
@Composable
fun AddToList(songs: List<Song>, onDone: (String) -> Unit, onClose: () -> Unit, page: Boolean = false) {
    val s = songs.first()
    val onServer = songs.filter { Server.idOf(it) != null }
    val onTube = songs.filter { !it.station && !it.episode }
    val lists by Server.playlists.collectAsState()
    val account by Server.account.collectAsState()
    val server = account != null && onServer.isNotEmpty()
    val mine = remember(lists, server) { if (server) lists.filter { it.mine } else emptyList() }
    val who by YouTubeAccount.who.collectAsState()
    val tubeLists by YouTubeAccount.playlists.collectAsState()
    val tube = who != null && onTube.isNotEmpty()
    val onPhone = songs.filter(MyLists::fits)
    val hereAll by MyLists.all.collectAsState()
    val here = remember(hereAll) { ListsFile.latest(hereAll) }
    val scope = rememberCoroutineScope()
    var failed by remember { mutableStateOf(false) }
    // the one tapped, till the answer comes: a slow server must not take a second tap (the song went in again each time)
    var adding by remember { mutableStateOf<String?>(null) }
    var said by remember { mutableStateOf<String?>(null) }
    fun put(key: String, name: String, go: suspend () -> Boolean?) {
        if (adding != null) return
        adding = key; failed = false; said = null
        scope.launch { val r = go(); adding = null; if (r == null) failed = true else if (r) onDone(name) else said = "already in $name" }
    }
    // your server's lists as they are now (one made in another app since)
    LaunchedEffect(Unit) { Server.readPlaylists() }
    // where a new one is made
    val places = listOfNotNull(if (onPhone.isNotEmpty()) "this ${Device.word}" else null, if (server) "your server" else null, if (tube) "youtube music" else null)
    var where by remember { mutableStateOf(0) }
    val many = places.size > 1
    class Dest(val key: String, val name: String, val said: String, val place: String, val run: () -> Unit)
    val dests = buildList {
        here.forEach { pl ->
            val had = onPhone.count { x -> pl.songs.any { it.id == x.id } }
            add(Dest("h" + pl.id, pl.name, "${pl.songs.size} ${if (pl.songs.size == 1) "song" else "songs"}" + if (had == onPhone.size) "   in it already" else "", "this ${Device.word}") {
                MyLists.add(pl.id, onPhone); onDone(pl.name) })
        }
        mine.forEach { pl ->
            add(Dest("s" + pl.id, pl.name, "${pl.count} ${if (pl.count == 1) "song" else "songs"}", "your server") {
                put("s" + pl.id, pl.name) { Server.addAll(pl.id, onServer)?.let { it > 0 } } })
        }
        if (tube) tubeLists.forEach { pl ->
            add(Dest("y" + pl.id, pl.name, pl.said.lowercase(), "youtube music") {
                put("y" + pl.id, pl.name) { onTube.map { YouTubeAccount.addTo(pl, it) }.all { it }.takeIf { it } } })
        }
    }
    val list = rememberLazyListState()
    val body: @Composable (dev.chrisbanes.haze.HazeState, androidx.compose.ui.unit.Dp) -> Unit = { frost, top -> LazyColumn(
        state = list,
        modifier = Modifier.fillMaxSize().hazeSource(frost).windowInsetsPadding(bars.only(WindowInsetsSides.Horizontal)),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = top + 14.dp, bottom = LocalFoot.current + 24.dp),
    ) {
        item {
            BasicText("ADD TO A PLAYLIST", style = headline(36.sp), maxLines = 2)
            Spacer(Modifier.height(8.dp))
            BasicText(if (songs.size == 1) s.title.lowercase() else "${songs.size} songs", style = pixel(12.sp, Ink.mid), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(18.dp))
            if (failed) BasicText("that didn't take", style = pixel(12.sp, Ink.mid), modifier = Modifier.padding(bottom = 8.dp))
            said?.let { BasicText(it, style = pixel(12.sp, Ink.mid), modifier = Modifier.padding(bottom = 8.dp)) }
            // the keyboard up at once only when there's no list anywhere to tap
            NewPlaylist(s, focused = dests.isEmpty(), make = {
                when (places.getOrNull(where)) {
                    "your server" -> Server.makePlaylist(it, onServer)
                    "youtube music" -> if (onTube.size == 1) YouTubeAccount.makePlaylist(it, s) else YouTubeAccount.makePlaylistOf(it, onTube) != null
                    else -> { MyLists.make(it, onPhone); true }
                }
            }) { ok -> if (ok) onDone("a new playlist") else failed = true }
            if (many) androidx.compose.foundation.layout.FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BasicText("new one on", style = pixel(12.sp, Ink.mid), modifier = Modifier.align(Alignment.CenterVertically).padding(end = 4.dp))
                places.forEachIndexed { i, w -> Chip(w, i == where) { where = i } }
            }
            Spacer(Modifier.height(10.dp))
        }
        items(dests, key = { it.key }) { d ->
            Column(Modifier.card { d.run() }) {
                BasicText(d.name.head(), style = headline(22.sp, if (adding == d.key) Ink.mid else Ink.ink), maxLines = 2, overflow = TextOverflow.Ellipsis)
                val line = if (adding == d.key) "adding" else listOf(d.said, if (many) d.place else "").filter { it.isNotBlank() }.joinToString("   ")
                if (line.isNotBlank()) BasicText(line, style = pixel(12.sp, Ink.mid), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    } }
    if (page) FrostedPage(onClose, body) else Sheet(onClose, content = body)
}

/**
 * A path from a song to another, by how they sound (the server's sonic paths: Navidrome with
 * AudioMuse-AI): "to >" finds the song to end on among the server's; then the way there, a step a
 * song, to play from any of them, or keep as a playlist ("<from> to <to>"); "another" picks again.
 */
@Composable
private fun PathPage(from: Song, pages: Pages) {
    val songs by Library.songs.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    var to by remember { mutableStateOf<Song?>(null) }
    var path by remember { mutableStateOf<List<Song>?>(null) }
    var kept by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(to) { path = null; kept = null; to?.let { path = Server.path(from, it) } }
    val q = query.trim().lowercase()
    val found = remember(q, songs) {
        if (q.isEmpty()) emptyList() else songs.asSequence()
            .filter { it.id != from.id && Server.idOf(it) != null && (it.title.lowercase().contains(q) || it.artist.lowercase().contains(q)) }
            .sortedBy { if (it.title.lowercase().startsWith(q)) 0 else 1 }.take(40).toList()
    }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()
    val list = pageList()
    FrostedPage(onClose = { pages.close() }) { frost, top -> LazyColumn(
        state = list,
        modifier = Modifier.fillMaxSize().hazeSource(frost).windowInsetsPadding(bars.only(WindowInsetsSides.Horizontal)),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = top + 14.dp, bottom = LocalFoot.current + 24.dp),
    ) {
        item { Column(Modifier.cascade(0)) {
            BasicText("A PATH", style = headline(44.sp))
            Spacer(Modifier.height(8.dp))
            BasicText("from one song to another, a step at a time, by how they sound", style = pixel(12.sp, Ink.mid))
            Spacer(Modifier.height(18.dp))
            BasicText("from", style = pixel(12.sp, Ink.mid))
            BasicText(from.title.head(), style = headline(22.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
            BasicText(from.artist.lowercase(), style = pixel(12.sp, Ink.mid), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(16.dp))
        }}
        val end = to
        if (end == null) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BasicText("to > ", style = pixel(14.sp, Ink.dim))
                    BasicTextField(
                        query, { query = it }, singleLine = true,
                        textStyle = pixel(14.sp), cursorBrush = SolidColor(Ink.ink),
                        modifier = Modifier.weight(1f).focusRequester(focus),
                    )
                }
                Spacer(Modifier.height(10.dp))
                if (q.isNotEmpty() && found.isEmpty()) BasicText("nothing on your server called that", style = pixel(12.sp, Ink.mid))
            }
            items(found, key = { "to" + it.id }) { s ->
                Column(Modifier.fillMaxWidth().clickable(remember { MutableInteractionSource() }, indication = null,
                    onClick = felt { keyboard?.hide(); to = s }).padding(vertical = 9.dp)) {
                    BasicText(s.title.head(), style = headline(19.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    BasicText(s.artist.lowercase(), style = pixel(12.sp, Ink.mid), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        } else {
            item {
                BasicText("to", style = pixel(12.sp, Ink.mid))
                BasicText(end.title.head(), style = headline(22.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
                BasicText(end.artist.lowercase(), style = pixel(12.sp, Ink.mid), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(16.dp))
                val way = path
                BasicText(
                    when {
                        way == null -> "finding the way"
                        way.isEmpty() -> "the server found no way there"
                        else -> listOfNotNull("${way.size} songs", way.sumOf { it.duration }.takeIf { it > 0 }?.let { "${it / 60_000} min" }).joinToString("   ")
                    },
                    style = pixel(12.sp, Ink.mid),
                )
                Spacer(Modifier.height(14.dp))
                Row {
                    if (!way.isNullOrEmpty()) {
                        Act("Play", filled = true, first = true) { Playback.play(way, 0) }
                        Do(when (kept) { true -> "kept"; false -> "the server didn't take it"; null -> "keep" },
                            Modifier.padding(end = 26.dp)) {
                            if (kept == null) scope.launch { kept = Server.makePlaylist("${from.title} to ${end.title}", way) }
                        }
                    }
                    Do("another") { to = null }
                }
                Spacer(Modifier.height(14.dp))
            }
            val way = path.orEmpty()
            // no keys: a path could pass one song twice
            itemsIndexed(way) { i, s -> Box(Modifier.cascade(i + 1)) { SongRow(s, number = "${i + 1}", pages = pages) { Playback.play(way, i) } }}
        }
    } }
}

/** "new >" and a name: go makes the playlist on the server (with `song` in it, if there's one). */
@Composable
internal fun NewPlaylist(song: Song?, focused: Boolean = false, make: suspend (String) -> Boolean = { Server.makePlaylist(it, listOfNotNull(song)) }, onMade: (Boolean) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val focus = remember { FocusRequester() }
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    // a TV: the keyboard waits for a press (a field the remote lands on opens it at once, over the page)
    val onTvNow = onTv()
    var asked by remember { mutableStateOf(!onTvNow) }
    if (focused && asked) LaunchedEffect(asked) { runCatching { focus.requestFocus() } }
    if (!asked) { Chip("new playlist", false, act = true) { asked = true }; return }
    fun make() {
        val n = name.trim()
        if (n.isEmpty()) return
        scope.launch {
            val ok = make(n)
            if (ok) { name = ""; keyboard?.hide() }
            onMade(ok)
        }
    }
    val pill = Ink.shape(50)
    Row(Modifier.fillMaxWidth().clip(pill).border(1.dp, Ink.line, pill).padding(horizontal = 16.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
        BasicText("new > ", style = pixel(14.sp, Ink.dim))
        BasicTextField(
            name, { name = it }, singleLine = true,
            textStyle = pixel(14.sp), cursorBrush = SolidColor(Ink.ink),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { make() }),
            modifier = Modifier.weight(1f).focusRequester(focus),
        )
        if (name.isNotBlank()) Do("make") { make() }
    }
}

/** A row of a list as a raised, rounded card (the soft look): the whole of it one press. */
@Composable
internal fun Modifier.card(onClick: () -> Unit): Modifier = this.fillMaxWidth().padding(vertical = 4.dp).pressScale()
    .clip(Ink.shape(16.dp)).background(Ink.raised)
    .clickable(remember { MutableInteractionSource() }, indication = null, onClick = felt(then = onClick)).padding(horizontal = 16.dp, vertical = 12.dp)

/** A small heading over a page's cards, flush with them. */
@Composable
internal fun Section(text: String) {
    BasicText(text, style = pixel(12.sp, Ink.mid), modifier = Modifier.padding(top = 18.dp, bottom = 8.dp))
}

@Composable
fun Label(text: String) {
    // the same title as INK's sections (2026-12-04, Bronson: the shelves' small labels were way too small), no line under it
    Heading(text)
}

/**
 * A section's head on INK (2026-10-29: the small labels were hard to read): its name in Archivo Black, a short
 * line under it, a word at its right (play all); the Mac's [Section], phone-sized.
 */
@Composable
fun Heading(title: String, line: String? = null, action: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 10.dp), verticalAlignment = Alignment.Bottom) {
        Column(Modifier.weight(1f)) {
            BasicText(title.head(), style = headline(22.sp), maxLines = 2)
            if (line != null) BasicText(line, style = pixel(12.sp, Ink.mid), modifier = Modifier.padding(top = 3.dp))
        }
        action?.let { Box(Modifier.padding(start = 12.dp)) { it() } }
    }
}

/** How tall the soft edge beside a bar is: sharp at its far side, slightly out of focus at the bar. */
val BAND = 16.dp

/**
 * A page that scrolls on under the status bar, frosted there (its band below it). `content` gets
 * the frost its list is the source of, and how far down to start: below the status bar, and
 * below close when the page has one (kept at the top, on black, however far it's scrolled).
 */
@Composable
fun FrostedPage(onClose: (() -> Unit)? = null, content: @Composable (HazeState, Dp) -> Unit) {
    val frost = rememberHazeState()
    // in the look's small picture of a page the density is shrunk but the status bar is still real pixels: say it in the page's own dp
    val bar = bars.asPaddingValues().calculateTopPadding().let {
        if (LocalPreview.current) it * androidx.compose.ui.platform.LocalDensity.current.density / LocalContext.current.resources.displayMetrics.density else it
    }
    val top = bar + if (onClose != null) CLOSE_ROW else 0.dp
    // pulled down from its top (anywhere: an artist's photo, a list at its start), the page comes with the finger,
    // as the player does; past a fifth of the screen or flung, it closes, else it settles back. Its close is a down
    // arrow, so down is the way out
    var pull by remember { mutableFloatStateOf(0f) }
    var tall by remember { mutableIntStateOf(1) }
    val close by androidx.compose.runtime.rememberUpdatedState(onClose)
    val pulling = remember {
        object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): Offset {
                if (pull <= 0f || available.y >= 0f) return Offset.Zero
                val take = maxOf(available.y, -pull)
                pull += take
                return Offset(0f, take)
            }
            override fun onPostScroll(consumed: Offset, available: Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): Offset {
                if (close == null || source != androidx.compose.ui.input.nestedscroll.NestedScrollSource.UserInput || available.y <= 0f) return Offset.Zero
                pull += available.y
                return Offset(0f, available.y)
            }
            override suspend fun onPreFling(available: androidx.compose.ui.unit.Velocity): androidx.compose.ui.unit.Velocity {
                if (pull <= 0f) return androidx.compose.ui.unit.Velocity.Zero
                if (pull > tall / 5f || available.y > 1800f) close?.invoke()
                else androidx.compose.animation.core.animate(pull, 0f, animationSpec = tween(Motion.EXIT, easing = Motion.expo)) { v, _ -> pull = v }
                return available
            }
        }
    }
    Box(
        Modifier.fillMaxSize().onSizeChanged { tall = it.height }
            // (not on a TV: up at a list's top there, a scroll past it, counted as a pull and closed the page, 2026-11-10;
            // back closes it there)
            .then(if (Device.tv) Modifier else Modifier.nestedScroll(pulling)).graphicsLayer { translationY = pull }.background(Ink.black),
    ) {
        // a TV: the page between its close row and the mini player, overlapping only their soft strips (so what runs
        // out of view still softens), as the library's place is: the remote finds the page under the close arrow
        // then, and starts on the page, not on the arrow (it went close, then straight to the mini player)
        if (onTv()) {
            val foot = LocalFoot.current
            val inside = rememberTvStart()
            val fm = androidx.compose.ui.platform.LocalFocusManager.current
            LaunchedEffect(Unit) { kotlinx.coroutines.delay(Motion.ENTER + 120L); inside.enter(fm) }
            Box(Modifier.fillMaxSize().padding(top = top, bottom = (foot - BAND).coerceAtLeast(0.dp)).tvStart(inside)) {
                CompositionLocalProvider(LocalFoot provides BAND, LocalTvStart provides inside) { content(frost, 0.dp) }
            }
        } else content(frost, top)
        Column(Modifier.fillMaxWidth()) {
            Box(Modifier.fillMaxWidth().height(bar).background(Ink.black))
            if (onClose != null) Row(
                Modifier.fillMaxWidth().height(CLOSE_ROW).background(Ink.black).windowInsetsPadding(bars.only(WindowInsetsSides.Horizontal))
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // back beside it (a TV's remote has its own)
                LocalBack.current?.takeIf { !Device.tv }?.let { b -> Pixel(BACK_ARROW, "back", Ink.mid, Modifier.offset(x = (-8).dp), onClick = b) }
                Spacer(Modifier.weight(1f))
                CloseArrow(onClick = onClose)
            }
            Box(Modifier.fillMaxWidth().height(BAND).softEdge(frost, towardBottom = false))
        }
    }
}

/**
 * A sheet: a page as its own layer over the one under it (2026-12-09, Bronson: "people realize to slide away more"): the
 * top of the page beneath still showing above it, its top corners rounded as the player's control card's are, a grab bar
 * at the top. Pulled down from the bar, or from the top of what scrolls in it, it comes with the finger and goes (past a
 * sixth of the screen, or flung); a tap on the page showing above it closes it too. `content` gets the frost its list is
 * the source of, and how far down to start. A TV has no touch: the plain page and its close arrow.
 */
@Composable
fun Sheet(onClose: () -> Unit, color: androidx.compose.ui.graphics.Color = Ink.high, content: @Composable (HazeState, Dp) -> Unit) {
    if (Device.tv) return FrostedPage(onClose, content)
    val frost = rememberHazeState()
    val bar = bars.asPaddingValues().calculateTopPadding()
    var pull by remember { mutableFloatStateOf(0f) }
    var tall by remember { mutableIntStateOf(1) }
    val close by androidx.compose.runtime.rememberUpdatedState(onClose)
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    fun settle(v: Float) {
        if (pull > tall / 6f || v > 1500f) close()
        else scope.launch { androidx.compose.animation.core.animate(pull, 0f, animationSpec = tween(Motion.EXIT, easing = Motion.expo)) { x, _ -> pull = x } }
    }
    val pulling = remember {
        object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): Offset {
                if (pull <= 0f || available.y >= 0f) return Offset.Zero
                val take = maxOf(available.y, -pull)
                pull += take
                return Offset(0f, take)
            }
            override fun onPostScroll(consumed: Offset, available: Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): Offset {
                if (source != androidx.compose.ui.input.nestedscroll.NestedScrollSource.UserInput || available.y <= 0f) return Offset.Zero
                pull += available.y
                return Offset(0f, available.y)
            }
            override suspend fun onPreFling(available: androidx.compose.ui.unit.Velocity): androidx.compose.ui.unit.Velocity {
                if (pull <= 0f) return androidx.compose.ui.unit.Velocity.Zero
                settle(available.y)
                return available
            }
        }
    }
    Box(Modifier.fillMaxSize().onSizeChanged { tall = it.height }) {
        // the page beneath, dimmed (a tap on it closes), as light as the sheet is let down
        Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black.copy(alpha = .55f * (1f - (pull / tall).coerceIn(0f, 1f))))
            .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onClose))
        val round = Ink.shape(28.dp, 28.dp)
        Column(Modifier.fillMaxSize().padding(top = bar + 36.dp).graphicsLayer { translationY = pull }.clip(round).background(color).nestedScroll(pulling)) {
            Box(Modifier.fillMaxWidth().height(30.dp).draggable(
                androidx.compose.foundation.gestures.rememberDraggableState { d -> pull = (pull + d).coerceAtLeast(0f) },
                androidx.compose.foundation.gestures.Orientation.Vertical, onDragStopped = { v -> settle(v) },
            ), contentAlignment = Alignment.Center) {
                Box(Modifier.width(40.dp).height(4.dp).clip(Ink.shape(50)).background(Ink.dim))
            }
            Box(Modifier.weight(1f).fillMaxWidth()) { content(frost, 4.dp) }
        }
    }
}

/** When the page on top was opened (uptime ms), going forward; 0 going back, or for the library under them. */
val LocalOpened = androidx.compose.runtime.compositionLocalOf { 0L }
/** One page back, where close would close more than this one (a trail of browsing); null where close is back. */
val LocalBack = androidx.compose.runtime.compositionLocalOf<(() -> Unit)?> { null }
/** The shared-element scope round the pages, and the page's own, for a word carried into the next page ([carried]). */
val LocalShared = androidx.compose.runtime.compositionLocalOf<androidx.compose.animation.SharedTransitionScope?> { null }
val LocalPageScope = androidx.compose.runtime.compositionLocalOf<androidx.compose.animation.AnimatedVisibilityScope?> { null }

/**
 * A page's rows arriving in turn as it opens (ink's [arrive]: up 20 px and in, 50 ms apart, the first eight, the
 * rest with the eighth); rows that come later (scrolled to), and pages gone back to, just there.
 */
@Composable
fun Modifier.cascade(i: Int): Modifier {
    if (Moves.less.collectAsState().value) return this
    val opened = LocalOpened.current
    val now = remember { android.os.SystemClock.uptimeMillis() }
    if (opened == 0L || now - opened > 600) return this
    return this.arrive(i.coerceAtMost(8), Unit)
}

/** A word that becomes the next page's title (it's what was tapped): moved and grown there, not faded and drawn again. */
@OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.carried(key: String): Modifier {
    if (Moves.less.collectAsState().value) return this
    val shared = LocalShared.current ?: return this
    val scope = LocalPageScope.current ?: return this
    return with(shared) {
        this@carried.sharedBounds(rememberSharedContentState(key), scope,
            enter = androidx.compose.animation.fadeIn(tween(Motion.FADE)), exit = androidx.compose.animation.fadeOut(tween(Motion.FADE)),
            boundsTransform = { _, _ -> tween(Motion.ENTER, easing = Motion.expo) },
            resizeMode = androidx.compose.animation.SharedTransitionScope.ResizeMode.scaleToBounds())
    }
}

/** How far a song row is swiped before it counts. */
private val SWIPE = 96.dp

/**
 * Full width, past the list's side margins (`by` each side): a cover edge to edge. Its height
 * says nothing of the margins, so what's under it lines up as usual.
 */
internal fun Modifier.bleed(by: Dp) = layout { m, c ->
    val px = by.roundToPx()
    val w = c.maxWidth + 2 * px
    val p = m.measure(c.copy(minWidth = w, maxWidth = w))
    layout(c.maxWidth, p.height) { p.place(-px, 0) }
}

/** The row "close" sits in, at a page's top. */
private val CLOSE_ROW = 40.dp

/** A record's cover, or ink's own sleeve with its name when the files carry none (a station's, with its rings). */
@Composable
fun CoverOf(song: Song?, name: String, modifier: Modifier, px: Int = 640, nameless: Boolean = false) {
    val cover = rememberCover(song, px)
    // 1-bit mode (the clickwheel three turns backwards): every cover in the dither, its own colour
    if (OneBit.on.collectAsState().value && cover != null && song != null && !song.station) return Dithered(song, modifier, px = 600, own = true, chosen = true)
    // a cover on its way: black a moment, the name cover only for a record with none (it flashed at each new song)
    val late by androidx.compose.runtime.produceState(false, song?.albumId) { kotlinx.coroutines.delay(1_500); value = true }
    // a cover come from the network or the disk develops in from black, as a print does (2026-11-08, Bronson: "loading
    // in can feel abrupt"); one already in memory (scrolled back to) is there at once, and with less motion, always
    val there = remember(song?.albumId) { cover != null }
    val shown = remember(song?.albumId) { Animatable(if (there) 1f else 0f) }
    LaunchedEffect(cover != null) {
        if (cover != null && shown.value < 1f) { if (Moves.less.value) shown.snapTo(1f) else shown.animateTo(1f, tween(DEVELOP, easing = Motion.expo)) }
    }
    BoxWithConstraints(modifier.dotShadow().soft()) {
        // on its way, before its name would show: the dots rippling (not a station's: its own sleeve)
        if (cover == null && !late && song != null && !song.station) DotLoading()
        if (song?.station == true && cover == null) StationCover(song, Modifier.fillMaxSize())
        // (`nameless`: over something else, a picture that won't come leaves that showing, not its name)
        else if ((cover == null || shown.value < 1f) && (late || song == null) && !nameless) NameCover(name, maxWidth)
        if (cover != null) Image(cover.image, null, Modifier.fillMaxSize().graphicsLayer { alpha = shown.value }, contentScale = ContentScale.Crop)
    }
}

/** How long a cover takes to develop in (ms): the dither's 900 made quicker, a shelf's worth arriving at once. */
private const val DEVELOP = 600

/**
 * What's playing, along the foot of the library: the line along the cover's top edge filling
 * with the song in its colour, the cover, the song, play / pause. A tap opens the player.
 * Stopped, it goes (a tester's ask, 2026-10-26), and comes back when something plays.
 */
@Composable
private fun MiniPlayer(frost: HazeState, onOpen: () -> Unit) {
    val now by Playback.now.collectAsState()
    val showing = now?.takeIf { !it.stopped }
    // the last song shown stays drawn while it goes
    var last by remember { mutableStateOf(showing) }
    if (showing != null) last = showing
    SideEffect { TabBarState.miniUp = showing != null }
    androidx.compose.animation.AnimatedVisibility(
        showing != null,
        enter = slideInVertically(tween(Motion.ENTER, easing = Motion.expo)) { it / 3 } + fadeIn(tween(Motion.ENTER, easing = Motion.expo)),
        exit = slideOutVertically(tween(Motion.EXIT, easing = Motion.expo)) { it / 3 } + fadeOut(tween(Motion.EXIT, easing = Motion.expo)),
    ) { last?.let { MiniPlayerOf(it, frost, onOpen) } }
}

/** Off the TV's mini player by the remote: up to the rail's last word, right to the page (where it was), left and down stay. */
private fun Modifier.miniExits() = focusProperties {
    val none = androidx.compose.ui.focus.FocusRequester.Default
    up = TvKeys.rail.lastOrNull { it != null } ?: none
    right = TvKeys.lastShelf ?: TvKeys.placeIn ?: none
    left = androidx.compose.ui.focus.FocusRequester.Cancel
    down = androidx.compose.ui.focus.FocusRequester.Cancel
    // the card takes the remote from the rail (down from settings) or when asked (left from the bottom shelf), never a press down from a page
    canFocus = TvKeys.onMini || TvKeys.miniAllowed || TvKeys.railAt >= 0
}

@Composable
private fun MiniPlayerOf(n: Now, frost: HazeState, onOpen: () -> Unit) {
    val cover = rememberCover(n.song)
    // a floating card (the soft look, 2026-12-04): inset from the sides, a step up from the page, the song's progress along
    // its foot; what's about to go behind it still softens just above it. A swipe either way skips.
    var drag by remember { mutableStateOf(0f) }
    val shape = Ink.shape(28.dp)
    // the card takes the cover's colour, a little (the art the only colour source), moving to the next song's as it comes
    val accent = cover?.accent
    val card by androidx.compose.animation.animateColorAsState(
        if (accent != null) androidx.compose.ui.graphics.lerp(Ink.high, accent, if (Ink.paper) .10f else .24f) else Ink.high, tween(Motion.ENTER * 2, easing = Motion.expo), label = "card")
    if (Device.tv) {
        // a square card in the rail's foot: the cover is the card, a round pause on its corner, the song on a strip under it,
        // its progress along the foot (design D, 2026-12-05)
        val tall = Ink.shape(28.dp)
        Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 14.dp).fillMaxWidth().pressScale().clip(tall).background(card)
            .border(1.dp, (accent ?: Ink.ink).copy(alpha = .28f), tall)
            .miniExits().tvCard(22.dp).focusRequester(TvKeys.miniReq).onFocusChanged { TvKeys.onMini = it.hasFocus }
            .clickable(remember { MutableInteractionSource() }, indication = null, onClick = felt(then = onOpen))
            .padding(1.dp)) {   // inside the hairline, so the cover doesn't cover it
            Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(Ink.shape(21.dp, 21.dp))) {
                CoverOf(n.song, n.album.ifEmpty { n.title }, Modifier.fillMaxSize())
                // no pause on it (2026-12-05: the remote's play/pause key does that; the circle read as doing nothing)
            }
            Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp)) {
                BasicText(n.title.head(), style = headline(16.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(2.dp))
                BasicText(n.artist.lowercase(), style = pixel(12.sp, Ink.mid), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(top = 8.dp, bottom = 12.dp)) { Line(n, cover?.accent ?: Ink.ink) }
        }
        return
    }
    Column(Modifier.fillMaxWidth()) {
    val barBelow = TabBarState.mode
    // no band behind it: the page scrolls on behind the floating card, which is solid (2026-12-04)
    // a TV: under the page, beside the rail, not across the whole screen
    Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        Column(
            Modifier.fillMaxWidth().pressScale().offset { androidx.compose.ui.unit.IntOffset((drag * .35f).toInt(), 0) }
                .clip(shape).background(card).border(1.dp, (accent ?: Ink.ink).copy(alpha = .28f), shape)
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragEnd = { if (drag > 120.dp.toPx()) Playback.previous() else if (drag < -120.dp.toPx()) Playback.next(); drag = 0f },
                        onDragCancel = { drag = 0f },
                    ) { change, dx -> change.consume(); drag += dx }
                }
                .clickable(remember { MutableInteractionSource() }, indication = null, onClick = felt(then = onOpen))
                .padding(start = 10.dp, end = 12.dp, top = 10.dp, bottom = 0.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                // concentric with the card: its 28 dp corner less the 10 dp between them
                CoverOf(n.song, n.album.ifEmpty { n.title }, Modifier.size(if (Device.tv) 48.dp else 64.dp).clip(Ink.shape(if (Device.tv) 14.dp else 18.dp)))
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    BasicText(n.title.head(), style = headline(18.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(3.dp))
                    BasicText(n.artist.lowercase() + if (n.device.isNotEmpty()) "  on ${n.device.lowercase()}" else "",
                        style = pixel(12.sp, Ink.mid), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    // a DJ set: the track playing in it, typed out as it's heard (SetHeard)
                    val inSet by SetHeard.now.collectAsState()
                    if (SetHeard.isSet(n)) inSet?.let { t -> TypedLine("now: ${t.artist.lowercase()} - ${t.title.lowercase()}", pixel(12.sp), Modifier.padding(top = 2.dp)) }
                }
                Pill(if (n.playing) "Pause" else "Play", Modifier.padding(start = 10.dp), filled = true) { Playback.toggle() }
            }
            // the song's progress along the foot of the card, in the cover's colour
            Box(Modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(top = 10.dp, bottom = 10.dp)) { Line(n, cover?.accent ?: Ink.ink) }
        }
    }
    // below the card: the gap to the bar is clear, the page scrolling on behind it (a black band there read as a seam, 2026-12-04);
    // with no bar, black down to the screen's foot
    Box(Modifier.fillMaxWidth().then(if (barBelow) Modifier.height(6.dp) else Modifier.background(Ink.black).padding(top = 12.dp).navigationBarsPadding()))
    }
}

/** The 1 px line filling with the song in the cover's colour (no times: the player has them). */
@Composable
internal fun Line(n: Now, accent: androidx.compose.ui.graphics.Color) {
    val pos by androidx.compose.runtime.produceState(n.positionNow(), n) {
        while (true) { value = n.positionNow(); if (!n.moving) break; kotlinx.coroutines.delay(500) }
    }
    val frac = if (n.duration > 0) (pos.toFloat() / n.duration).coerceIn(0f, 1f) else 0f
    // DOT MATRIX: small dots along the mini player's top, lit as far as the song's got
    // (the dot at the song's place breathes while it plays: the life in the line)
    val breath = androidx.compose.animation.core.rememberInfiniteTransition(label = "breath").animateFloat(
        1f, 1.9f, androidx.compose.animation.core.infiniteRepeatable(tween(900, easing = Motion.expo), androidx.compose.animation.core.RepeatMode.Reverse), label = "head",
    )
    val breathing = n.moving && !Moves.less.collectAsState().value
    if (Hand.dots) androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(2.dp)) {
        val r = size.height / 2; val step = 2.dp.toPx() * 2.2f
        var x = r
        while (x < size.width) {
            val head = kotlin.math.abs(x / size.width - frac) <= step / size.width / 2
            drawCircle(if (x / size.width <= frac) accent else Ink.line, if (head && breathing) r * breath.value else r, androidx.compose.ui.geometry.Offset(x, r)); x += step
        }
    } else Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.line)) {
        Box(Modifier.fillMaxWidth(frac).height(1.dp).background(accent))
    }
}

/** A name as compared: case and marks aside. */
private fun plainName(s: String) = s.lowercase().filter { it.isLetterOrDigit() }

/** How long the player takes to sink back into the mini player's card: the card's growth took 300 ms, this a little longer, as a settling is slower. */
private const val CLOSE_MS = 380

/** How long the player takes to sink away on stop: with the music's own fade out (Soft, 250 ms). */
private const val STOP_MS = 280

/** A list's word for covers beside its songs, lit when on (one choice for every list: [ListCovers]). */
@Composable
internal fun CoversWord(modifier: Modifier = Modifier, size: androidx.compose.ui.unit.TextUnit = 14.sp) {
    val ctx = LocalContext.current
    val on by ListCovers.on.collectAsState()
    Chip("covers", on, modifier) { ListCovers.set(ctx, !on) }
}

/**
 * An artist as a tile (as the computer's): their square picture from YouTube Music (YouTubeAccount.face: kept, else
 * asked once it's been in sight half a second, so a fast scroll asks for none; the next ones read ahead as the grid
 * scrolls), developing in from black as covers do. A record of theirs only when no picture's drawn in a second and a
 * half (none found, or one slow to come); one that comes after develops in over the record, never through black (2026-11-18, Bronson: the pictures
 * loading in as you scroll, "how can we make that nicer?": a record had shown, gone black, then the photo come).
 */
@Composable
private fun ArtistTile(a: ArtistEntry, record: Song?, onClick: () -> Unit) {
    var photo by remember(a.name) { mutableStateOf(YouTubeAccount.faceKnown(a.name)) }
    val pic = remember(photo) { photo?.let { faceSong(a.name, it, photo = true) } }
    // drawn yet: its picture read, not only its link known (a picture can take seconds to come)
    val drawn by androidx.compose.runtime.rememberUpdatedState(rememberCover(pic, 400) != null)
    var stand by remember(a.name) { mutableStateOf(false) }
    LaunchedEffect(a.name) { kotlinx.coroutines.delay(1_500); if (!drawn) stand = true }
    LaunchedEffect(a.name) {
        if (photo != null) return@LaunchedEffect
        photo = YouTubeAccount.face(a.name, ask = false)
        if (photo != null) return@LaunchedEffect
        kotlinx.coroutines.delay(500)
        photo = YouTubeAccount.face(a.name)
        if (photo == null) stand = true
    }
    // held: their options from the foot (Held)
    val tv = onTv()
    val haptic = LocalHapticFeedback.current
    Column(Modifier.then(if (tv) Modifier.tvArt(1f, 0.dp) else Modifier).combinedClickable(remember { MutableInteractionSource() }, indication = null, hapticFeedbackEnabled = false,
        onLongClick = { if (!tv) { haptic.performHapticFeedback(HapticFeedbackType.LongPress); Held.artist(a.name, pic ?: record) } }, onClick = felt(then = onClick))) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f)) {
            // the record under, once it's stood in; the picture over it, developing in
            if (stand || (photo == null && record == null)) CoverOf(record, a.name, Modifier.fillMaxSize(), px = 400)
            pic?.let { CoverOf(it, a.name, Modifier.fillMaxSize(), px = 400, nameless = true) }
        }
        Spacer(Modifier.height(8.dp))
        UnderCover(a.name, if (a.records == 0 && a.songs == 0) "on youtube music"
            else listOfNotNull(a.records.takeIf { it > 0 }?.let { "$it ${if (it == 1) "record" else "records"}" }, "${a.songs} ${if (a.songs == 1) "song" else "songs"}").joinToString("   "),
            pixel(12.sp, Ink.mid), gap = 3.dp)
    }
}

/**
 * "loved" on the lists tab (#24): the server lists holding a loved song, read as they're asked for (so a moment after the word
 * is tapped); empty while it's off.
 */
@Composable
private fun lovedLists(lists: List<Server.Playlist>, lovedIds: Set<String>, only: Boolean): Set<String> =
    androidx.compose.runtime.produceState(emptySet<String>(), lists, lovedIds, only) {
        if (only) value = lists.filter { pl -> runCatching { Server.playlist(pl.id) }.getOrDefault(emptyList()).any { it.id in lovedIds } }.map { it.id }.toSet()
    }.value

/**
 * What arrives late on a page (the artist's top songs, records...) fades in as it's read, and what's under it slides down
 * to make room as the curve has it, instead of snapping; none of it with less motion.
 */
@Composable
private fun androidx.compose.foundation.lazy.LazyItemScope.rise(): Modifier =
    if (Moves.less.collectAsState().value) Modifier else Modifier.animateItem(
        fadeInSpec = tween(Motion.ENTER, easing = Motion.expo), fadeOutSpec = null, placementSpec = tween(Motion.ENTER, easing = Motion.expo),
    )

/**
 * The playlists tab's top (2026-12-04), as the other library tabs': how many in big dots, "loved" beside it, and under them
 * list or grid as one pill.
 */
@Composable
private fun ListsView(pages: Pages, tabs: List<String>, tab: String) {
    val ctx = LocalContext.current
    val grid by ListsGrid.on.collectAsState()
    val lists by Server.playlists.collectAsState()
    val mine by MyLists.all.collectAsState()
    val tubeLists by YouTubeAccount.playlists.collectAsState()
    val only by LovedOnly.tabs.collectAsState()
    val pill = Ink.shape(50)
    Column(Modifier.padding(bottom = 6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.SpaceBetween) {
            BasicText("${lists.size + mine.size + tubeLists.size}", style = androidx.compose.ui.text.TextStyle(fontFamily = DotMatrix.Doto, fontSize = 64.sp, color = Ink.ink, lineHeight = 60.sp))
            val loved = "lists" in only
            BasicText("loved", style = pixel(14.sp, if (loved) Ink.black else Ink.mid),
                modifier = Modifier.padding(bottom = 6.dp).clip(pill).then(if (loved) Modifier.background(Ink.ink) else Modifier.border(1.dp, Ink.line, pill))
                    .clickable(remember { MutableInteractionSource() }, indication = null, onClick = felt { LovedOnly.flip("lists") }).padding(horizontal = 16.dp, vertical = 11.dp))
        }
        val covers by ListsGrid.covers.collectAsState()
        // the tabs, as words: the one shown lit (only with more than one place's lists)
        if (tabs.size > 1) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 4.dp, bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            ListsTab.WORDS.filter { it.first in tabs }.forEach { (k, w) ->
                BasicText(w, style = pixel(14.sp, if (k == tab) Ink.ink else Ink.dim), modifier = Modifier.clickable(remember { MutableInteractionSource() }, indication = null, onClick = felt { ListsTab.now.value = k }).padding(vertical = 6.dp))
            }
        }
        Segments(listOf("list", "covers", "grid"), if (grid) 2 else if (covers) 1 else 0) { ListsGrid.choose(ctx, it) }
        NewPlaylistBar(pages)
    }
}

/**
 * Making a playlist, up front (2026-12-04): "new playlist" a filled pill, the page's one thing to do, beside "smart
 * playlist"; tapped, a card opens under them to name it (made on the phone and opened; with a server, "on your server" too).
 */
@Composable
private fun NewPlaylistBar(pages: Pages) {
    var naming by remember { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val account by Server.account.collectAsState()
    val focus = remember { FocusRequester() }
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val less by Moves.less.collectAsState()
    val pill = Ink.shape(50)
    LaunchedEffect(naming) { if (naming) runCatching { focus.requestFocus() } }
    fun made() { name = ""; naming = false; keyboard?.hide() }
    Column(Modifier.padding(top = 8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            // a hairline like its neighbour; raised and lit only while the name card is open
            BasicText(if (naming) "cancel" else "new playlist", style = pixel(14.sp, if (naming) Ink.ink else Ink.mid),
                modifier = (if (onTv()) Modifier else Modifier.weight(1f)).clip(pill).background(if (naming) Ink.raised else Ink.black).border(1.dp, Ink.line, pill).clickable(remember { MutableInteractionSource() }, indication = null, onClick = felt { naming = !naming })
                    .padding(vertical = 13.dp, horizontal = if (onTv()) 26.dp else 0.dp).wrapContentWidth(Alignment.CenterHorizontally))
            BasicText("smart playlist", style = pixel(14.sp, Ink.mid),
                modifier = (if (onTv()) Modifier else Modifier.weight(1f)).clip(pill).border(1.dp, Ink.line, pill).clickable(remember { MutableInteractionSource() }, indication = null, onClick = felt { pages.open(Page.SmartEdit(null)) })
                    .padding(vertical = 13.dp, horizontal = if (onTv()) 26.dp else 0.dp).wrapContentWidth(Alignment.CenterHorizontally))
            // a playlist brought in from its link, or Spotify's with the sign-in (2026-12-04; links both builds since 2026-12-17)
            BasicText("import", style = pixel(14.sp, Ink.mid),
                modifier = Modifier.clip(pill).border(1.dp, Ink.line, pill).clickable(remember { MutableInteractionSource() }, indication = null, onClick = felt { pages.open(Page.Import) })
                    .padding(horizontal = 20.dp, vertical = 13.dp))
        }
        androidx.compose.animation.AnimatedVisibility(naming,
            enter = if (less) fadeIn(tween(Motion.FADE)) else androidx.compose.animation.expandVertically(tween(Motion.ENTER, easing = Motion.expo), expandFrom = Alignment.Top) + fadeIn(tween(Motion.ENTER, easing = Motion.expo)),
            exit = if (less) fadeOut(tween(Motion.FADE)) else androidx.compose.animation.shrinkVertically(tween(Motion.EXIT, easing = Motion.expo), shrinkTowards = Alignment.Top) + fadeOut(tween(Motion.EXIT, easing = Motion.expo))) {
            val card = Ink.shape(26.dp)
            fun onPhone() { val n = name.trim(); if (n.isNotEmpty()) scope.launch { val m = MyLists.make(n, emptyList()); made(); pages.open(Page.Mine(m.id)) } }
            Column(Modifier.padding(top = 8.dp).fillMaxWidth().clip(card).background(Ink.high).border(1.dp, Ink.line, card).padding(14.dp)) {
                Box(Modifier.fillMaxWidth().clip(pill).border(1.dp, Ink.line, pill).padding(horizontal = 16.dp, vertical = 13.dp)) {
                    if (name.isEmpty()) BasicText("name it", style = pixel(14.sp, Ink.dim))
                    BasicTextField(name, { name = it }, singleLine = true, textStyle = pixel(14.sp), cursorBrush = SolidColor(Ink.ink),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { onPhone() }),
                        modifier = Modifier.fillMaxWidth().focusRequester(focus))
                }
                Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val ready = name.isNotBlank()
                    BasicText("make", style = pixel(14.sp, if (ready) Ink.black else Ink.dim),
                        modifier = Modifier.clip(pill).then(if (ready) Modifier.background(Ink.ink) else Modifier.border(1.dp, Ink.line, pill))
                            .clickable(remember { MutableInteractionSource() }, indication = null, onClick = felt { onPhone() }).padding(horizontal = 22.dp, vertical = 11.dp))
                    if (account != null) BasicText("on your server", style = pixel(14.sp, if (ready) Ink.ink else Ink.dim),
                        modifier = Modifier.clip(pill).border(1.dp, Ink.line, pill)
                            .clickable(remember { MutableInteractionSource() }, indication = null, onClick = felt {
                                val n = name.trim(); if (n.isNotEmpty()) scope.launch { Server.makePlaylist(n, emptyList()); made() }
                            }).padding(horizontal = 18.dp, vertical = 11.dp))
                }
            }
        }
    }
}

/** A list as a tile: its art square, its name and what it holds under it. */
@Composable
internal fun ListTile(name: String, said: String, onClick: () -> Unit, heart: Boolean = false, held: Held.OfList? = null, pinned: Boolean = false, art: @Composable () -> Unit) {
    // held: its options from the foot (Held), where it has them
    val tv = onTv()
    val haptic = LocalHapticFeedback.current
    // a raised card, as the albums': the art soft-cornered inside it, its words under
    val card = Ink.shape(22.dp)
    Column(Modifier.then(if (Device.tv) Modifier.tvArt(1f, 9.dp) else Modifier).clip(card).background(Ink.raised).border(1.dp, Ink.line, card).padding(8.dp).combinedClickable(remember { MutableInteractionSource() }, indication = null, hapticFeedbackEnabled = false,
        onLongClick = if (held != null && !tv) ({ haptic.performHapticFeedback(HapticFeedbackType.LongPress); Held.list(held) }) else null,
        onClick = felt(then = onClick))) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f).soft().background(Ink.black)) {
            art()
            // loved: ink's red heart in the corner (the one colour that isn't the art)
            if (heart) Box(Modifier.align(Alignment.TopStart).background(Ink.black).padding(7.dp)) { Sprite(HEART, HeartRed, 3.dp) }
            if (pinned) Box(Modifier.align(Alignment.TopEnd).background(Ink.black).padding(7.dp)) { Sprite(PIN, Ink.ink, 2.dp) }
        }
        Spacer(Modifier.height(8.dp))
        Box(Modifier.padding(horizontal = 4.dp).padding(bottom = 4.dp)) { UnderCover(name, said, pixel(12.sp, Ink.mid), gap = 3.dp) }
    }
}

/** A YouTube list of yours held: its songs as its page reads them, and hidden from ink music (YouTube untouched). */
internal fun tubeListHeld(pl: TubeList, pages: Pages, hide: Boolean = true) = Held.OfList(pl.name, "youtube music",
    pl.art?.let { tubeFace(TubeAlbum("https://music.youtube.com/playlist?list=${pl.id}", pl.name, "", it)) },
    { pages.open(Page.TubeList(pl)) },
    { var last = emptyList<Song>(); YouTubeAccount.playlist(pl.id).collect { last = it }; last },
    if (hide) ({ HiddenLists.set(pl.id, true) }) else null)

/** A list's art from its songs: four of its records' covers, two by two; fewer records, the first; none, its name. */
@Composable
internal fun Mosaic(songs: List<Song>, name: String) {
    // DOT MATRIX: its own cover, the name in Doto over its records' colours in dots
    if (Hand.dots) return DotListCover(songs, name)
    val four = remember(songs) { songs.distinctBy { it.albumId }.take(4) }
    when {
        four.size == 4 -> Column(Modifier.fillMaxSize()) {
            four.chunked(2).forEach { row -> Row(Modifier.weight(1f)) { row.forEach { s -> CoverOf(s, s.album, Modifier.weight(1f).aspectRatio(1f), px = 320) } } }
        }
        four.isNotEmpty() -> CoverOf(four[0], four[0].album, Modifier.fillMaxSize(), px = 480)
        else -> Lettered(name)
    }
}

/**
 * One list in the lists tab, the same as a row (words, or words and its art) and as a tile: its key (for pinning, #40:
 * a kind and its id), its name, what it holds, where a tap goes, what holding it offers, its art.
 */
internal class ListEntry(val key: String, val name: String, val said: String, val open: () -> Unit, held: Held.OfList?,
                         val heart: Boolean = false, val pinned: Boolean = false, val art: @Composable () -> Unit) {
    val held = held?.copy(pin = key)
    /** Its tab ([ListsTab]), by its kind. */
    val tab get() = when (key.substringBefore(':')) { "server" -> "server"; "follow", "tube" -> "youtube"; "spotify" -> "spotify"; else -> "yours" }
}

/**
 * The lists tab's tabs (2026-12-17): every list, or one place's: yours (loved, your year, kept, made here, smart), your
 * server's, YouTube Music's (yours there and followed), Spotify's (signed in); a tab shows only when it has lists.
 */
internal object ListsTab {
    val now = kotlinx.coroutines.flow.MutableStateFlow("all")
    val WORDS = listOf("all" to "all", "yours" to "yours", "server" to "server", "youtube" to "youtube", "spotify" to "spotify")
}

/** A YouTube list's art: YouTube's own made ink's (dithered), its name where it has none. */
@Composable
internal fun TubeListArt(pl: TubeList) {
    val a = remember(pl.id) { TubeAlbum("https://music.youtube.com/playlist?list=${pl.id}", pl.name, "", pl.art) }
    val face = remember(pl.id) { tubeFace(a) }
    if (pl.art == null) Lettered(pl.name)
    else if (Curation.tubeBranded(a.url, pl.said)) Covered(face, Modifier.fillMaxSize(), px = 400)
    else CoverOf(face, pl.name, Modifier.fillMaxSize(), px = 480)
}

/**
 * Every list the lists tab shows, in its order: loved, your year, kept, from dj sets, yours on the phone, smart ones,
 * your server's, YouTube's you follow, then yours there; the pinned ones first, in the order pinned. And the YouTube
 * ones you've hidden, shown dim at the foot once asked for.
 */
@Composable
private fun listEntries(pages: Pages, minutes: Long?): Pair<List<ListEntry>, List<TubeList>> {
    val ctx = LocalContext.current
    val songs by Library.songs.collectAsState()
    val lovedIds by Loved.ids.collectAsState()
    val lovedTube by Loved.tube.collectAsState()
    val liked by YouTubeAccount.liked.collectAsState()
    val keptIds by Offline.kept.collectAsState()
    val fromSets by FromSets.songs.collectAsState()
    val lists by Server.playlists.collectAsState()
    val mine by MyLists.all.collectAsState()
    LaunchedEffect(Unit) { Smart.start(ctx) }
    val smartAll by Smart.lists.collectAsState()
    val tubeLists by YouTubeAccount.playlists.collectAsState()
    val followed by FollowedLists.lists.collectAsState()
    val hidden by HiddenLists.ids.collectAsState()
    val pins by PinnedLists.keys.collectAsState()
    val onlyLoved = "lists" in LovedOnly.tabs.collectAsState().value
    val withLoved = lovedLists(lists, lovedIds, onlyLoved)
    val loved = remember(songs, lovedIds, lovedTube, liked) {
        (songs.filter { it.id in lovedIds } + lovedTube + liked).distinctBy { it.id }.sortedByDescending { Loved.lovedAt(it) ?: Long.MIN_VALUE }
    }
    val kept = remember(keptIds) { (keptIds.mapNotNull { Library.song(it) }.filter { !it.episode } + Offline.tubeSongs(ctx).filter { it.id in keptIds }).distinctBy { it.id }.distinctBy(Offline::keyOf) }
    fun n(k: Int) = "$k ${if (k == 1) "song" else "songs"}"
    val out = ArrayList<ListEntry>()
    fun add(key: String, name: String, said: String, held: Held.OfList?, heart: Boolean = false, open: () -> Unit, art: @Composable () -> Unit) {
        out += ListEntry(key, name, said, open, held, heart, key in pins, art)
    }
    if (lovedIds.isNotEmpty()) add("loved", "loved", n(lovedIds.size),
        Held.OfList("loved", "${lovedIds.size} songs", loved.firstOrNull(), { pages.open(Page.Loved) }, { loved }), heart = true, { pages.open(Page.Loved) }) { Mosaic(loved, "loved") }
    // (not on a TV: your year's a phone's thing, 2026-11-10)
    if (!Device.tv) {
        val said = minutes?.let { if (it > 0) "%,d minutes so far".format(it) else "starts now" } ?: ""
        add("year", "your year", said, Held.OfList("your year", said, null, { pages.open(Page.Year) }), open = { pages.open(Page.Year) }) { YearArt(minutes ?: 0) }
    }
    // what's on the phone to play with no signal (your server's, YouTube's)
    if (kept.isNotEmpty()) add("kept", "kept on this phone", "${n(kept.size)}, offline",
        Held.OfList("kept on this phone", "${kept.size} songs", kept.firstOrNull(), { pages.open(Page.Kept) }, { kept }), open = { pages.open(Page.Kept) }) { Mosaic(kept, "kept") }
    if (fromSets.isNotEmpty()) add("fromSets", "from dj sets", "${n(fromSets.size)}, heard in the sets you played",
        Held.OfList("from dj sets", "${fromSets.size} songs", fromSets.firstOrNull(), { pages.open(Page.FromSets) }, { fromSets }), open = { pages.open(Page.FromSets) }) { Mosaic(fromSets, "from dj sets") }
    // your own playlists, kept on the phone (MyLists)
    (if (onlyLoved) mine.filter { m -> m.songs.any { it.id in lovedIds } } else mine).forEach { m ->
        add("mine:" + m.id, m.name, n(m.songs.size), Held.OfList(m.name, "${m.songs.size} songs", m.songs.firstOrNull(), { pages.open(Page.Mine(m.id)) }, { m.songs }),
            open = { pages.open(Page.Mine(m.id)) }) { Mosaic(m.songs, m.name) }
    }
    // lists that fill themselves from rules (SmartLists)
    if (!onlyLoved) smartAll.forEach { l ->
        val picked = androidx.compose.runtime.key(l.id) { smartSongs(l) }
        add("smart:" + l.id, l.name, "smart · ${SmartLists.said(l)}", Held.OfList(l.name, "smart", picked.firstOrNull(), { pages.open(Page.Smart(l.id)) }, { picked }),
            open = { pages.open(Page.Smart(l.id)) }) { Mosaic(picked, l.name) }
    }
    (if (onlyLoved) lists.filter { it.id in withLoved } else lists).forEach { pl ->
        // the server's own art for it (Navidrome's mosaic of its songs), by a song-shaped stand-in
        val face = pl.art?.let { Song("npl" + pl.id, android.net.Uri.EMPTY, pl.name, "", pl.name, "npl" + pl.id, "", 0, 1, 0, 0, art = it) }
        add("server:" + pl.id, pl.name, n(pl.count), Held.OfList(pl.name, "${pl.count} songs", face, { pages.open(Page.Playlist(pl.id, pl.name)) }, { Server.playlist(pl.id) }),
            open = { pages.open(Page.Playlist(pl.id, pl.name)) }) { if (face != null) CoverOf(face, pl.name, Modifier.fillMaxSize(), px = 480) else Lettered(pl.name) }
    }
    // YouTube Music playlists you follow (FollowedLists), but those already among yours there
    if (!onlyLoved) followed.filter { f -> tubeLists.none { it.id == FollowedLists.idOf(f) } }.forEach { t ->
        val face = tubeFace(t)
        add("follow:" + t.url, t.title, "following   youtube music",
            Held.OfList(t.title, "following", face, { pages.open(Page.Tube(t)) }, if (YouTubeMusic.available) ({ YouTubeMusic.album(t) }) else null), open = { pages.open(Page.Tube(t)) }) {
            if (t.art == null) Lettered(t.title)
            else if (Curation.tubeBranded(t.url, t.artist)) Covered(face, Modifier.fillMaxSize(), px = 400)
            else CoverOf(face, t.title, Modifier.fillMaxSize(), px = 480)
        }
    }
    // your youtube music: its playlists, liked music first as YouTube lists them (read only); the hidden ones apart (#1)
    if (!onlyLoved) tubeLists.filter { it.id !in hidden }.forEach { pl ->
        add("tube:" + pl.id, pl.name, listOf("youtube music", pl.said.lowercase()).filter { it.isNotEmpty() }.joinToString("   "), tubeListHeld(pl, pages),
            open = { pages.open(Page.TubeList(pl)) }) { TubeListArt(pl) }
    }
    // your own on Spotify (signed in, the full build), played from YouTube Music as listen's shelf plays them (2026-12-17,
    // Bronson: "when signed in to spotify can spotify playlists have their own tab")
    val spotifyMine by SpotifyShelves.mine.collectAsState()
    if (!onlyLoved) spotifyMine.forEach { l ->
        val item = SpotifyHome.Item(SpotifyHome.Kind.PLAYLIST, "spotify:playlist:${l.id}", l.name,
            if (l.id == SpotifyLibrary.LIKED_ID) "yours" else l.by.lowercase().let { if (it.isEmpty()) "playlist" else "by $it" }, l.art)
        val liked = l.id == SpotifyLibrary.LIKED_ID
        val face = l.art?.let { faceSong(l.name, it) }
        add("spotify:" + l.id, l.name, listOf("spotify", l.by.lowercase()).filter { it.isNotEmpty() }.joinToString("   "),
            Held.OfList(l.name, item.said, face, { pages.open(Page.SpotifyList(item)) },
                songs = if (liked) null else ({ SpotifyShelves.matched(ctx, item) }), keep = !liked, import = { pages.open(Page.ImportOf(l.id, l.name)) }),
            open = { pages.open(Page.SpotifyList(item)) }) {
            if (liked) Box(Modifier.fillMaxSize().background(Ink.raised), Alignment.Center) { Sprite(HEART, HeartRed, 6.dp) }
            else if (face != null) Covered(face, Modifier.fillMaxSize(), px = 400) else Lettered(l.name)
        }
    }
    val pinned = pins.mapNotNull { k -> out.firstOrNull { it.key == k } }
    return (pinned + out.filter { !it.pinned }) to (if (onlyLoved) emptyList() else tubeLists.filter { it.id in hidden })
}

/** The lists tab as a grid of tiles: each list's art over its name, as [listEntries] has them. */
@Composable
private fun ListsTiles(pages: Pages, pad: PaddingValues, entries: List<ListEntry>, hiddenLists: List<TubeList>, tabs: List<String>, tab: String) {
    var showHidden by remember { mutableStateOf(false) }
    LazyVerticalGrid(
        GridCells.Adaptive(150.dp), contentPadding = pad,
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }, key = "view") { ListsView(pages, tabs, tab) }
        items(entries, key = { it.key }) { e -> ListTile(e.name, e.said, e.open, heart = e.heart, held = e.held, pinned = e.pinned, art = e.art) }
        // the ones you've hidden, as the list view has them (2026-11-23: in the grid there was no way back to one): a dim
        // word at the foot, then them, dim, once asked for
        if (hiddenLists.isNotEmpty()) item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }, key = "hidden") {
            Do(if (showHidden) "hide them again" else "${hiddenLists.size} hidden", Modifier.padding(vertical = 12.dp)) { showHidden = !showHidden }
        }
        if (showHidden) items(hiddenLists, key = { "yh" + it.id }) { pl ->
            Box(Modifier.alpha(0.5f)) { ListTile(pl.name, "hidden   youtube music", { pages.open(Page.TubeList(pl)) }) { TubeListArt(pl) } }
        }
    }
}

/**
 * A list with no picture of its own: its name set big in ink's headline on black, from the foot up, a hairline round
 * it (the grey name cover read as a missing picture).
 */
@Composable
internal fun Lettered(name: String) {
    if (Hand.dots) return DotListCover(emptyList(), name)
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize().background(Ink.black).border(1.dp, Ink.line)) {
        val size = with(androidx.compose.ui.platform.LocalDensity.current) { (maxWidth * .15f).toSp() }
        BasicText(name.head(), style = headline(size).copy(lineHeight = size * 1.02f), maxLines = 4, overflow = TextOverflow.Ellipsis,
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
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize().background(Ink.black).border(1.dp, Ink.line)) {
        // how far the year's gone: a line, or in DOT MATRIX a row of dots
        if (Hand.dots) androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(3.dp)) {
            val r = size.height / 2; var x = r
            while (x < size.width) { drawCircle(if (x / size.width <= gone) Ink.ink else Ink.line, r, androidx.compose.ui.geometry.Offset(x, r)); x += r * 4.4f }
        } else Box(Modifier.fillMaxWidth().height(2.dp).background(Ink.line)) { Box(Modifier.fillMaxWidth(gone).fillMaxSize().background(Ink.ink)) }
        // small (a list's row, #41): its margin and figure in step with it, or the year was cut to "20"
        val small = maxWidth < 120.dp
        val size = with(androidx.compose.ui.platform.LocalDensity.current) { (maxWidth * if (small) .22f else .3f).toSp() }
        Column(Modifier.align(Alignment.BottomStart).padding(if (small) maxWidth * .08f else 12.dp)) {
            BasicText("${now.year}", style = numeral(headline(size).copy(lineHeight = size)), maxLines = 1, softWrap = false)
        }
    }
}


/** The page being drawn's place in the stack ("index:page"), for what it keeps while it's under another. */
val LocalPageKey = androidx.compose.runtime.compositionLocalOf<String?> { null }

/** Each page's scroll, kept while it's under another page (its item and how far into it), let go once it's closed. */
object PageScroll { val kept = java.util.concurrent.ConcurrentHashMap<String, Pair<Int, Int>>() }

/**
 * A page's list, begun where it was left when it's come back to (2026-11-08, Bronson: "can it remember where you were
 * down the page instead of going back to the top"): kept as the page is covered, read as it's drawn again.
 */
@Composable
fun pageList(): androidx.compose.foundation.lazy.LazyListState {
    val k = LocalPageKey.current
    val state = remember(k) { k?.let { PageScroll.kept[it] }.let { androidx.compose.foundation.lazy.LazyListState(it?.first ?: 0, it?.second ?: 0) } }
    // the place kept, gone back to once the page is long enough to have it: an artist's page draws short first (while
    // YouTube Music's part is read back), and a place further down than that began at the top (2026-11-09)
    val back = remember(k) { k?.let { PageScroll.kept[it] } }
    if (back != null && back.first > 0) androidx.compose.runtime.LaunchedEffect(state) {
        kotlinx.coroutines.withTimeoutOrNull(4_000) {
            androidx.compose.runtime.snapshotFlow { state.layoutInfo.totalItemsCount }.first { it > back.first }
        } ?: return@LaunchedEffect
        if (!state.isScrollInProgress && state.firstVisibleItemIndex < back.first) state.scrollToItem(back.first, back.second)
    }
    if (k != null) androidx.compose.runtime.DisposableEffect(k, state) {
        onDispose { PageScroll.kept[k] = state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset }
    }
    return state
}

/**
 * How far to dim an artist's photo shown as it is so their white name reads over its foot (2026-11-09: Yard Act's light
 * photo took the name): the part the name covers (the foot of the square cut from the middle, as it's drawn) judged by
 * its light parts, the brightest tenth (by the average, Yard Act's black shirts hid the cream wall the letters cross),
 * brought down to .4 at most, evenly, never below .4 of itself; a dark photo stays as it is (1). As the canvas behind
 * the player is held down: evenly, no gradient.
 */
fun nameDim(image: androidx.compose.ui.graphics.ImageBitmap): Float {
    val w = image.width; val h = image.height
    val side = minOf(w, h); val left = (w - side) / 2; val top = (h - side) / 2
    val from = top + side * 7 / 10
    val rows = top + side - from
    val px = IntArray(side * rows)
    runCatching { image.readPixels(px, left, from, side, rows) }.onFailure { return 1f }
    val step = maxOf(1, side / 96)
    val lights = ArrayList<Float>()
    for (y in 0 until rows step step) for (x in 0 until side step step) {
        val c = px[y * side + x]
        lights += (.299f * (c shr 16 and 255) + .587f * (c shr 8 and 255) + .114f * (c and 255)) / 255f
    }
    if (lights.isEmpty()) return 1f
    lights.sort()
    val light = lights[lights.size * 9 / 10]
    return if (light <= .4f) 1f else (.4f / light).coerceAtLeast(.4f)
}


/**
 * Where the songs tab's songs come from, and the genre it shows, as the computer's (2026-11-10): everything, this phone's
 * files, your server, YouTube, or what's kept offline from wherever it came; kept between starts.
 */
object SongsFrom {
    private var prefs: android.content.SharedPreferences? = null
    val chosen = kotlinx.coroutines.flow.MutableStateFlow("all")
    /** The genre shown, "" for every one. */
    val genre = kotlinx.coroutines.flow.MutableStateFlow("")
    // "uploads": the songs you've uploaded to YouTube Music yourself, your own music on every device (2026-11-17)
    val WORDS = listOf("all" to "everything", "phone" to "this ${Device.word}", "server" to "your server", "uploads" to "your uploads",
        "youtube" to "youtube", "kept" to "kept offline")

    /** Where the albums tab's records come from, its own (2026-11-23, a Reddit ask: the songs tab's filter on albums). */
    val records = kotlinx.coroutines.flow.MutableStateFlow("all")

    fun start(c: android.content.Context) {
        val p = c.getSharedPreferences("settings", android.content.Context.MODE_PRIVATE).also { prefs = it }
        chosen.value = p.getString("songs-from", null) ?: "all"
        records.value = p.getString("records-from", null) ?: "all"
        genre.value = p.getString("songs-genre", null).orEmpty()
    }
    fun choose(f: String) { chosen.value = f; prefs?.edit()?.putString("songs-from", f)?.apply() }
    fun chooseRecords(f: String) { records.value = f; prefs?.edit()?.putString("records-from", f)?.apply() }
    /** A genre shown ("": every genre). */
    fun setGenre(g: String) { genre.value = g; prefs?.edit()?.putString("songs-genre", g)?.apply() }
    fun of(s: Song) = when { s.tube -> if (YouTubeAccount.uploaded(s.id)) "uploads" else "youtube"; s.server -> "server"; else -> "phone" }
}

/**
 * The songs tab's filters under its orders: two drop-downs side by side (2026-11-10: the sources and the genres in one
 * wrapping line were messy and hard to tap), where they come from (everything, this phone, your server, youtube, kept
 * offline) and the genre (every genre, or one, most first). Each shows what's chosen with an arrow; tapped, its list
 * drops down, a row a tap, with how many. A source and a genre together narrow it to both.
 */
@Composable
private fun songDrops(counts: Map<String, Int>, genres: List<Pair<String, Int>>): List<Drop> {
    val from by SongsFrom.chosen.collectAsState()
    val genre by SongsFrom.genre.collectAsState()
    val now = if (from in counts) from else "all"
    // the chosen genre always there, even with none of its songs tagged yet
    val allGenres = if (genre.isNotEmpty() && genres.none { it.first == genre }) genres + (genre to 0) else genres
    val sources = SongsFrom.WORDS.filter { (k, _) -> k != "all" && k in counts }
    return listOfNotNull(
        if (counts.size <= 1) null else Drop(SongsFrom.WORDS.first { it.first == now }.second, now != "all",
            listOf(Triple("everything", null as Int?, now == "all")) + sources.map { (k, w) -> Triple(w, counts[k], k == now) }) { i -> SongsFrom.choose(if (i == 0) "all" else sources[i - 1].first) },
        if (allGenres.isEmpty()) null else Drop(genre.ifEmpty { "every genre" }, genre.isNotEmpty(),
            listOf(Triple("every genre", null as Int?, genre.isEmpty())) + allGenres.map { (g, n) -> Triple(g, n.takeIf { it > 0 }, g == genre) }) { i -> SongsFrom.setGenre(if (i == 0) "" else allGenres[i - 1].first) },
    )
}

/** A filter of a library tab: its word, whether something's chosen, its choices (word, count, chosen) and what a pick does. */
private class Drop(val word: String, val lit: Boolean, val rows: List<Triple<String, Int?, Boolean>>, val pick: (Int) -> Unit)

/**
 * A library tab's top (2026-12-04): its size in big dots, the order as a pill (with "loved" beside it) opening its words as a
 * card in the page, and under them whatever else the tab filters by (`below`), all edge to edge.
 */
@Composable
private fun LibraryHead(tab: String, sorts: List<Sort>, count: Int, drops: List<Drop> = emptyList(), below: @Composable () -> Unit = {}) {
    val all by Sorts.chosen.collectAsState()
    val c = all[tab] ?: Sorts.Chosen()
    val only by LovedOnly.tabs.collectAsState()
    // the card of whichever pill is open (0 none, 1 the order, 2 up the filters), one at a time, the page's width
    var which by remember { mutableStateOf(0) }
    val pill = Ink.shape(50)
    Column {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.SpaceBetween) {
            BasicText("$count", style = androidx.compose.ui.text.TextStyle(fontFamily = DotMatrix.Doto, fontSize = 64.sp, color = Ink.ink, lineHeight = 60.sp))
            val loved = tab in only
            BasicText("loved", style = pixel(14.sp, if (loved) Ink.black else Ink.mid),
                modifier = Modifier.padding(bottom = 6.dp).clip(pill).then(if (loved) Modifier.background(Ink.ink) else Modifier.border(1.dp, Ink.line, pill))
                    .clickable(remember { MutableInteractionSource() }, indication = null, onClick = felt { LovedOnly.flip(tab) }).padding(horizontal = 16.dp, vertical = 11.dp))
        }
        // one row of pills: how it's ordered, then what it's narrowed to
        // a TV: wrapping, never sliding (2026-12-05: the remote along a sliding row scrolled it, and the tabs' pager under it
        // with it, the page jumping sideways)
        val sortWord = if (c.sort == Sort.AZ && c.turned) "z-a" else c.sort.word
        if (Device.tv) FlowRow(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            DropTrigger(sortWord, true, which == 1) { which = if (which == 1) 0 else 1 }
            drops.forEachIndexed { i, d -> DropTrigger(d.word, d.lit, which == i + 2) { which = if (which == i + 2) 0 else i + 2 } }
        }
        // a phone: all of them across the page's width, never sliding (2026-12-15, Bronson), each a share as long as its
        // words (and room for its arrow), so "shuffle" gives "every genre" the room it needs
        else Row(Modifier.padding(top = 6.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            fun share(w: String) = w.length + 4f
            DropTrigger(sortWord, true, which == 1, Modifier.weight(share(sortWord))) { which = if (which == 1) 0 else 1 }
            drops.forEachIndexed { i, d -> DropTrigger(d.word, d.lit, which == i + 2, Modifier.weight(share(d.word))) { which = if (which == i + 2) 0 else i + 2 } }
        }
        below()
        DropCard(which == 1, sorts.map { o -> Triple(if (o == Sort.AZ && o == c.sort && c.turned) "z-a" else o.word, null, o == c.sort) }) { i ->
            Sorts.tap(tab, sorts[i]); Hints.did(Hints.ORDER); which = 0
        }
        drops.forEachIndexed { i, d -> DropCard(which == i + 2, d.rows) { r -> d.pick(r); which = 0 } }
    }
}

/** A row of words as one pill, the one chosen filled (where the records come from, a list or a grid): slides when it's wider than the page. */
@Composable
private fun Segments(words: List<String>, now: Int, choose: (Int) -> Unit) {
    val shape = Ink.shape(50)
    // a few words share the pill's width; more slide
    val few = words.size <= 3
    // a TV: the pill as wide as its words, not the page
    val tv = onTv()
    Row(Modifier.padding(top = 8.dp).then(if (tv) Modifier else Modifier.fillMaxWidth()).clip(shape).border(1.dp, Ink.line, shape).padding(3.dp)
        .then(if (few || tv) Modifier else Modifier.horizontalScroll(rememberScrollState())), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        words.forEachIndexed { i, w ->
            val on = i == now
            BasicText(w, style = pixel(13.sp, if (on) Ink.black else Ink.mid).copy(textAlign = androidx.compose.ui.text.style.TextAlign.Center), maxLines = 1,
                modifier = (if (few && !tv) Modifier.weight(1f) else Modifier).clip(shape).background(if (on) Ink.ink else androidx.compose.ui.graphics.Color.Transparent)
                    .clickable(remember { MutableInteractionSource() }, indication = null, onClick = felt { choose(i) }).padding(horizontal = if (tv) 26.dp else 16.dp, vertical = 10.dp))
        }
    }
}

@Composable
private fun AlbumsHead(count: Int, counts: Map<String, Int>) {
    val from by SongsFrom.records.collectAsState()
    val now = if (from in counts) from else "all"
    val sources = SongsFrom.WORDS.filter { (k, _) -> k == "all" || k in counts }
    LibraryHead("albums", Sorts.RECORDS, count, if (counts.size <= 1) emptyList() else listOf(
        Drop(sources.first { it.first == now }.second, now != "all", sources.map { (k, w) -> Triple(w, counts[k], k == now) }) { i -> SongsFrom.chooseRecords(sources[i].first) },
    ))
}

/** The artists tab's top: the count, the order, and list or grid. */
@Composable
private fun ArtistsHead(count: Int) {
    val ctx = LocalContext.current
    val grid by ArtistsGrid.on.collectAsState()
    LibraryHead("artists", Sorts.ARTISTS, count) { Segments(listOf("list", "grid"), if (grid) 1 else 0) { ArtistsGrid.set(ctx, it == 1) } }
}

/** A group's heading on the albums page: its letter or year in dots, dim. */
@Composable
private fun DotHead(word: String) {
    BasicText(word, style = androidx.compose.ui.text.TextStyle(fontFamily = DotMatrix.Doto, fontSize = 26.sp, lineHeight = 26.sp, color = Ink.dim, lineHeightStyle = androidx.compose.ui.text.style.LineHeightStyle(androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center, androidx.compose.ui.text.style.LineHeightStyle.Trim.Both)), modifier = Modifier.padding(top = 6.dp))
}

/**
 * The letters down the page's right edge: a thumb slid along them goes to each in turn (a tick as it passes), a tap to one.
 */
@Composable
private fun LetterRail(letters: List<String>, modifier: Modifier, go: (Int) -> Unit) {
    // touch only: a remote has no use for it
    if (onTv()) return
    val haptic = LocalHapticFeedback.current
    var hot by remember { mutableIntStateOf(-1) }
    Column(modifier.padding(end = 2.dp).width(30.dp).clip(Ink.shape(50)).background(Ink.black.copy(alpha = .6f))
        .pointerInput(letters) {
            fun at(y: Float) = (y / size.height * letters.size).toInt().coerceIn(0, letters.size - 1)
            awaitEachGesture {
                val d = awaitFirstDown()
                var last = at(d.position.y); hot = last; go(last); haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                while (true) {
                    val c = awaitPointerEvent().changes.firstOrNull() ?: break
                    if (!c.pressed) break
                    c.consume()
                    val i = at(c.position.y)
                    if (i != last) { last = i; hot = i; go(i); haptic.performHapticFeedback(HapticFeedbackType.SegmentTick) }
                }
                hot = -1
            }
        }.padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        letters.forEachIndexed { i, l -> BasicText(l, style = pixel(12.sp, if (i == hot) Ink.ink else Ink.dim), modifier = Modifier.padding(vertical = 1.dp)) }
    }
}

/**
 * A word with an arrow that drops a list down under it: what's chosen lit (dim while it's the "every" one), each row a
 * whole line to tap, its count beside it. Black, a hairline round it, scrolling past a screen's half.
 */
@Composable
internal fun DropWord(word: String, lit: Boolean, rows: List<Triple<String, Int?, Boolean>>, atEnd: Boolean = false, onPick: (Int) -> Unit) {
    var down by remember { mutableStateOf(false) }
    Column {
        DropTrigger(word, lit, down) { down = !down }
        DropCard(down, rows) { i -> onPick(i); down = false }
    }
}

/** The word of a drop-down: a pill with an arrow that turns over while its card is open. */
@Composable
internal fun DropTrigger(word: String, lit: Boolean, down: Boolean, modifier: Modifier? = null, onClick: () -> Unit) {
    val pill = Ink.shape(50)
    val turn by androidx.compose.animation.core.animateFloatAsState(if (down) 180f else 0f, tween(Motion.ENTER, easing = Motion.expo), label = "arrow")
    // `modifier`: a share of a row's width (the library's pills, 2026-12-15, Bronson: all fitting, none sliding), the
    // word and its arrow in the middle, a little closer in, the word cut short with "..." before the row would slide
    val shared = modifier != null
    Row((modifier ?: Modifier).clip(pill).background(if (down) Ink.raised else Ink.black).border(1.dp, Ink.line, pill)
        .clickable(remember { MutableInteractionSource() }, indication = null, onClick = felt(then = onClick))
        .padding(start = if (shared) 10.dp else 16.dp, end = if (shared) 8.dp else 14.dp, top = 11.dp, bottom = 11.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = if (shared) Arrangement.Center else Arrangement.Start) {
        BasicText(word, style = pixel(if (shared) 13.sp else 14.sp, if (lit || down) Ink.ink else Ink.mid), maxLines = 1, softWrap = false,
            overflow = TextOverflow.Ellipsis, modifier = if (shared) Modifier.weight(1f, fill = false) else Modifier)
        Sprite(GENRES_DOWN, if (lit || down) Ink.ink else Ink.mid, 2.dp, Modifier.padding(start = 6.dp).graphicsLayer { rotationZ = turn })
    }
}

/**
 * A drop-down's choices (2026-12-04): a card opening in the page, edge to edge with what's around it, never a floating
 * menu; each choice a pill, the one chosen filled, its count in dots. A long list (every genre) scrolls inside it.
 */
@Composable
internal fun DropCard(open: Boolean, rows: List<Triple<String, Int?, Boolean>>, onPick: (Int) -> Unit) {
    val less by Moves.less.collectAsState()
    androidx.compose.animation.AnimatedVisibility(open,
        enter = if (less) fadeIn(tween(Motion.FADE)) else androidx.compose.animation.expandVertically(tween(Motion.ENTER, easing = Motion.expo), expandFrom = Alignment.Top) + fadeIn(tween(Motion.ENTER, easing = Motion.expo)),
        exit = if (less) fadeOut(tween(Motion.FADE)) else androidx.compose.animation.shrinkVertically(tween(Motion.EXIT, easing = Motion.expo), shrinkTowards = Alignment.Top) + fadeOut(tween(Motion.EXIT, easing = Motion.expo))) {
        val card = Ink.shape(26.dp)
        val pill = Ink.shape(50)
        @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
        androidx.compose.foundation.layout.FlowRow(Modifier.padding(top = 6.dp, bottom = 6.dp).fillMaxWidth().clip(card).background(Ink.high).border(1.dp, Ink.line, card)
            .heightIn(max = 360.dp).verticalScroll(rememberScrollState()).padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            rows.forEachIndexed { i, (w, n, on) ->
                Row(Modifier.clip(pill).then(if (on) Modifier.background(Ink.ink) else Modifier.border(1.dp, Ink.line, pill))
                    .clickable(remember { MutableInteractionSource() }, indication = null, onClick = felt { onPick(i) })
                    .padding(horizontal = 16.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                    BasicText(w, style = pixel(14.sp, if (on) Ink.black else Ink.mid))
                    n?.let { BasicText("$it", style = androidx.compose.ui.text.TextStyle(fontFamily = DotMatrix.Doto, fontSize = 13.sp, color = if (on) Ink.black else Ink.dim), modifier = Modifier.padding(start = 8.dp)) }
                }
            }
        }
    }
}

private val GENRES_DOWN = listOf("#...#", ".#.#.", "..#..")
private val GENRES_UP = listOf("..#..", ".#.#.", "#...#")


/**
 * Songs picked to do one thing with all of them (2026-11-10, as Prism's select many): begun from a held song's "pick
 * more", then each tap picks a song or lets it go, wherever songs are listed; back, done or an action lets them all go.
 */
object Picking {
    val picked = kotlinx.coroutines.flow.MutableStateFlow<List<Song>>(emptyList())
    fun toggle(s: Song) { picked.value = if (picked.value.any { it.id == s.id }) picked.value.filter { it.id != s.id } else picked.value + s }
    fun clear() { picked.value = emptyList() }
}

/** In the mini player's place while songs are picked: how many, and what to do with them all; done lets them go. */
@Composable
private fun PickBar(pages: Pages) {
    val picked by Picking.picked.collectAsState()
    val ctx = LocalContext.current
    val lovedIds by Loved.ids.collectAsState()
    var said by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(said) { if (said != null) { delay(1_200); Picking.clear(); said = null } }
    Column(Modifier.fillMaxWidth().background(Ink.black).border(androidx.compose.foundation.BorderStroke(1.dp, Ink.line))
        .windowInsetsPadding(bars.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)).padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicText(said ?: "${picked.size} PICKED", style = headline(20.sp), modifier = Modifier.weight(1f))
            Do("done") { Picking.clear() }
        }
        Spacer(Modifier.height(10.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // play next keeps them in the order picked: each put after the one before
            Do("play next") { picked.reversed().forEach { Playback.playNext(it) }; said = "PLAYING NEXT" }
            Do("add to queue") { picked.forEach { Playback.add(it) }; said = "QUEUED" }
            if (picked.any(MyLists::fits))
                Do("add to playlist") { pages.open(Page.AddToMany(picked)) }
            if (picked.any { it.id !in lovedIds }) Do("love") { picked.filter { it.id !in lovedIds }.forEach { Loved.toggle(it) }; said = "LOVED" }
            val keep = picked.filter { Offline.keepable(it) }
            if (keep.isNotEmpty()) Do("keep offline") { Offline.keep(ctx, keep); said = "KEEPING OFFLINE" }
        }
    }
}


/**
 * Smart playlists on the phone (SmartLists in core): kept in files/smart-lists.json; each filled as it's opened from
 * the songs you have (the library's, YouTube's liked and loved, the kept), as the songs tab's pool.
 */
object Smart {
    val lists = kotlinx.coroutines.flow.MutableStateFlow<List<SmartLists.SmartList>>(emptyList())
    private var file: java.io.File? = null
    fun start(c: android.content.Context) {
        if (file != null) return
        file = java.io.File(c.filesDir, "smart-lists.json").also { f -> lists.value = runCatching { SmartLists.load(f.readText()) }.getOrDefault(emptyList()) }
    }
    private fun keep() { file?.let { f -> runCatching { Keep.write(f, SmartLists.save(lists.value)) } } }
    fun put(l: SmartLists.SmartList) { lists.value = if (lists.value.any { it.id == l.id }) lists.value.map { if (it.id == l.id) l else it } else lists.value + l; keep() }
    fun remove(id: String) { lists.value = lists.value.filter { it.id != id }; keep() }

    /** What's known of a phone song, for the rules. */
    fun facts(c: android.content.Context, heard: Listening, loved: Set<String>, kept: Set<String>) = object : SmartLists.Facts<Song> {
        override fun id(s: Song) = s.id
        override fun loved(s: Song) = s.id in loved
        override fun plays(s: Song) = heard.plays[s.id] ?: 0
        override fun last(s: Song) = heard.last[s.id] ?: 0L
        override fun added(s: Song) = s.added
        override fun bpm(s: Song) = Tempos.kept(c, s.id)?.bpm ?: 0.0
        override fun length(s: Song) = s.duration
        override fun from(s: Song) = when (SongsFrom.of(s)) { "youtube", "uploads" -> "youtube"; "server" -> "your server"; else -> "this phone" }
        override fun kept(s: Song) = s.id in kept
        override fun genre(s: Song, g: String) = Genres.fits(s.artist, g)
        override fun year(s: Song) = s.year
    }
}

/** The songs a smart playlist picks from: as the songs tab's (the library's, your uploads, YouTube's liked and loved, the kept). */
@Composable
private fun smartPool(): List<Song> {
    val ctx = LocalContext.current
    val songs by Library.songs.collectAsState()
    val liked by YouTubeAccount.liked.collectAsState()
    val uploads by YouTubeAccount.uploads.collectAsState()
    val lovedTube by Loved.tube.collectAsState()
    val keptIds by Offline.kept.collectAsState()
    val keptTube = remember(keptIds) { Offline.tubeSongs(ctx).filter { it.id in keptIds } }
    return remember(songs, uploads, liked, lovedTube, keptTube) {
        val have = songs.mapTo(HashSet()) { it.id }
        songs + (uploads + liked + lovedTube + keptTube).filter { it.id !in have }.distinctBy { it.id }
    }
}

/** A smart playlist's songs, picked now. */
@Composable
private fun smartSongs(l: SmartLists.SmartList?): List<Song> {
    val ctx = LocalContext.current
    val pool = smartPool()
    val heard by Listened.now.collectAsState()
    val loved by Loved.ids.collectAsState()
    val kept by Offline.kept.collectAsState()
    val tagged by GenrePicks.tagged.collectAsState()
    return androidx.compose.runtime.produceState(emptyList<Song>(), l, pool, heard, loved, kept, tagged) {
        value = if (l == null) emptyList() else kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            SmartLists.pick(pool, l, Smart.facts(ctx, heard, loved, kept), System.currentTimeMillis())
        }
    }.value
}

/** A smart playlist's page: its name, what its rules say, play, shuffle, mix, change it; its songs, picked as it opens. */
@Composable
private fun SmartPage(id: String, pages: Pages) {
    val ctx = LocalContext.current
    LaunchedEffect(Unit) { Smart.start(ctx) }
    val all by Smart.lists.collectAsState()
    val l = all.firstOrNull { it.id == id }
    val songs = smartSongs(l)
    if (l == null) return
    val covers by ListCovers.on.collectAsState()
    // a song found in it (ListFind)
    var find by remember { mutableStateOf("") }
    val shown = remember(songs, find) { matching(songs, find) }
    val list = pageList()
    FrostedPage(onClose = { pages.close() }) { frost, top -> LazyColumn(
        state = list,
        modifier = Modifier.fillMaxSize().hazeSource(frost).windowInsetsPadding(bars.only(WindowInsetsSides.Horizontal)),
        contentPadding = PaddingValues(top = top + 14.dp, bottom = LocalFoot.current + 24.dp),
    ) {
        item {
            Column(Modifier.padding(horizontal = 20.dp)) {
                val pill = Ink.shape(50)
                val scope = rememberCoroutineScope()
                var saved by remember(id) { mutableStateOf(false) }
                BasicText(l.name.head(), style = headline(36.sp), maxLines = 2)
                Spacer(Modifier.height(10.dp))
                // what it keeps, each rule a pill (a tap changes them)
                @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    l.rules.entries.sortedBy { it.key.ordinal }.forEach { (_, v) ->
                        BasicText(v, style = pixel(13.sp, Ink.mid), modifier = Modifier.clip(pill).border(1.dp, Ink.line, pill)
                            .clickable(remember { MutableInteractionSource() }, indication = null, onClick = felt { pages.open(Page.SmartEdit(l.id)) }).padding(horizontal = 14.dp, vertical = 8.dp))
                    }
                    BasicText(l.order.word + if (l.most > 0) " · ${l.most}" else "", style = pixel(13.sp, Ink.dim), modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp))
                }
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    BasicText("${songs.size}", style = androidx.compose.ui.text.TextStyle(fontFamily = DotMatrix.Doto, fontSize = 64.sp, color = Ink.ink, lineHeight = 60.sp))
                    BasicText(if (songs.size == 1) "song" else "songs", style = pixel(12.sp, Ink.mid), modifier = Modifier.padding(start = 10.dp, bottom = 8.dp))
                    songs.sumOf { it.duration }.takeIf { it > 0 }?.let { ms -> BasicText("  ·  ${ms / 3_600_000} h ${ms / 60_000 % 60} min", style = pixel(12.sp, Ink.dim), modifier = Modifier.padding(bottom = 8.dp)) }
                }
                Spacer(Modifier.height(12.dp))
                if (songs.isNotEmpty()) ListActions(songs, l.name, "smart:$id" to l.name)
                Spacer(Modifier.height(10.dp))
                // what's done to the list itself, the two sharing the width (as every list's, 2026-12-15)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Chip("change it", false, Modifier.weight(1f), act = true, centred = true) { pages.open(Page.SmartEdit(l.id)) }
                    // as it is now, kept as an ordinary playlist (the smart one goes on filling itself)
                    if (songs.isNotEmpty()) Chip(if (saved) "saved as a playlist" else "save as a playlist", saved, Modifier.weight(1f), act = true, centred = true) {
                        if (!saved) { saved = true; scope.launch { MyLists.make(l.name, songs) } }
                    }
                }
                MixProgress(l.name)
                if (songs.isEmpty()) BasicText("nothing meets all of these yet" + if (SmartLists.Kind.TEMPO in l.rules) ": a tempo is known once a song's been mixed or played" else "",
                    style = pixel(12.sp, Ink.mid), modifier = Modifier.padding(top = 14.dp))
                Spacer(Modifier.height(10.dp))
            }
        }
        item(key = "find") { FindRow(find, { find = it }, shown.size, songs.size, Modifier.padding(horizontal = 20.dp).padding(top = 4.dp)) }
        itemsIndexed(shown, key = { _, s -> s.id }) { i, s -> Box(Modifier.padding(horizontal = 20.dp)) { SongRow(s, pages = pages, cover = covers) { Playback.play(shown, i, from = "smart:$id" to l.name) } } }
    } }
}

/**
 * A smart playlist made or changed: its name, the starters (a new one), then each kind of rule with its choices as
 * words (one tapped sets it, tapped again lets it go; genre drops its list from your genres), the order and how many,
 * how many songs that finds now; save, or delete.
 */
@Composable
private fun SmartEditPage(id: String?, pages: Pages) {
    val ctx = LocalContext.current
    LaunchedEffect(Unit) { Smart.start(ctx) }
    val was = Smart.lists.collectAsState().value.firstOrNull { it.id == id }
    var name by rememberSaveable { mutableStateOf(was?.name ?: "") }
    var rules by remember { mutableStateOf(was?.rules ?: emptyMap()) }
    var order by remember { mutableStateOf(was?.order ?: SmartLists.Order.SHUFFLED) }
    var most by remember { mutableStateOf(was?.most ?: 50) }
    val draft = SmartLists.SmartList(was?.id ?: java.util.UUID.randomUUID().toString(), name.ifBlank { "smart playlist" }, rules, order, most)
    val found = smartSongs(draft)
    // the genres your songs are in, most first (as the songs tab's drop-down)
    val pool = smartPool()
    val tagged by GenrePicks.tagged.collectAsState()
    // the genres are read from your artists' tags, which only the songs tab asked for (the card stayed empty, and hid, till it had been open)
    LaunchedEffect(pool.size) { if (pool.isNotEmpty()) GenrePicks.tag(ctx, pool.map { it.artist }) }
    // most listened first (the plays of every song in it), then the most songs
    val heard by Listened.now.collectAsState()
    val genres = remember(pool, tagged, heard) {
        Genres.names.map { g -> pool.filter { Genres.fits(it.artist, g) }.let { l -> Triple(g, l.sumOf { heard.plays[it.id] ?: 0 }, l.size) } }
            .filter { it.third > 0 }.sortedWith(compareByDescending<Triple<String, Int, Int>> { it.second }.thenByDescending { it.third }).take(16).map { it.first to it.third }
    }
    val list = pageList()
    FrostedPage(onClose = { pages.close() }) { frost, top -> LazyColumn(
        state = list,
        modifier = Modifier.fillMaxSize().hazeSource(frost).windowInsetsPadding(bars.only(WindowInsetsSides.Horizontal)),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = top + 14.dp, bottom = LocalFoot.current + 24.dp),
    ) {
        item {
            val pill = Ink.shape(50)
            val card = Ink.shape(26.dp)
            BasicText(if (was == null) "NEW SMART PLAYLIST" else "CHANGE IT", style = headline(36.sp), maxLines = 2)
            Spacer(Modifier.height(14.dp))
            // what it finds, live, big in dots: the page's answer as the rules change
            // (no number till there's a rule to count: a lone dotted zero said nothing)
            if (rules.isEmpty()) BasicText("pick a rule below to see what it finds", style = pixel(12.sp, Ink.mid))
            else Row(verticalAlignment = Alignment.Bottom) {
                BasicText("${found.size}", style = androidx.compose.ui.text.TextStyle(fontFamily = DotMatrix.Doto, fontSize = 64.sp, color = Ink.ink, lineHeight = 60.sp))
                BasicText(if (found.size == 1) "song found" else "songs found", style = pixel(12.sp, Ink.mid), modifier = Modifier.padding(start = 10.dp, bottom = 8.dp))
            }
            Spacer(Modifier.height(12.dp))
            Box(Modifier.fillMaxWidth().clip(pill).border(1.dp, Ink.line, pill).padding(horizontal = 18.dp, vertical = 14.dp)) {
                if (name.isEmpty()) BasicText("name it: gym, sunday, late", style = pixel(14.sp, Ink.dim))
                BasicTextField(name, { name = it }, singleLine = true, textStyle = pixel(14.sp), cursorBrush = SolidColor(Ink.ink), modifier = Modifier.fillMaxWidth())
            }
            // a new one: the starters in a slide, a tap fills it in
            if (was == null) {
                Spacer(Modifier.height(16.dp))
                BasicText("start from", style = pixel(12.sp, Ink.mid))
                Spacer(Modifier.height(6.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SmartLists.STARTERS.forEach { st ->
                        val on = rules == st.rules
                        BasicText(st.name, style = pixel(13.sp, if (on) Ink.black else Ink.mid), maxLines = 1,
                            modifier = Modifier.clip(pill).then(if (on) Modifier.background(Ink.ink) else Modifier.border(1.dp, Ink.line, pill))
                                .clickable(remember { MutableInteractionSource() }, indication = null, onClick = felt { rules = st.rules; order = st.order; if (name.isBlank()) name = st.name })
                                .padding(horizontal = 16.dp, vertical = 10.dp))
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
            BasicText("every one of these", style = pixel(12.sp, Ink.mid))
            // each kind of rule a card of choices: one lit sets it, tapped again lets it go
            @Composable fun Pick(word: String, on: Boolean, onClick: () -> Unit) = BasicText(word, style = pixel(13.sp, if (on) Ink.black else Ink.mid),
                modifier = Modifier.clip(pill).then(if (on) Modifier.background(Ink.ink) else Modifier.border(1.dp, Ink.line, pill))
                    .clickable(remember { MutableInteractionSource() }, indication = null, onClick = felt(then = onClick)).padding(horizontal = 14.dp, vertical = 9.dp))
            SmartLists.Kind.entries.forEach { k ->
                val choices = if (k == SmartLists.Kind.GENRE) genres.map { it.first } else k.choices
                val reading = k == SmartLists.Kind.GENRE && choices.isEmpty()
                if (choices.isEmpty() && !reading) return@forEach
                Spacer(Modifier.height(8.dp))
                // "last played" means played once at least: with "never" set it can't be met, so it dims (a tap swaps them)
                val blocked = k == SmartLists.Kind.LAST && rules[SmartLists.Kind.PLAYED] == "never"
                Column(Modifier.fillMaxWidth().alpha(if (blocked) .45f else 1f).clip(card).background(Ink.raised).border(1.dp, Ink.line, card).padding(14.dp)) {
                    BasicText(if (blocked) "last played: songs never played have none" else if (k == SmartLists.Kind.GENRE) "genre · your most listened first" else k.word, style = pixel(12.sp, if (k in rules) Ink.ink else Ink.dim))
                    Spacer(Modifier.height(8.dp))
                    if (reading) BasicText("reading your artists' genres…", style = pixel(13.sp, Ink.dim))
                    @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        choices.forEach { c ->
                            Pick(c, rules[k] == c) {
                                var next = if (rules[k] == c) rules - k else rules + (k to c)
                                // never played and any last played can't both hold: the one just chosen stays
                                if (next[SmartLists.Kind.PLAYED] == "never" && SmartLists.Kind.LAST in next) next = if (k == SmartLists.Kind.PLAYED) next - SmartLists.Kind.LAST else next - SmartLists.Kind.PLAYED
                                rules = next
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
            BasicText("in what order, and how many", style = pixel(12.sp, Ink.mid))
            Spacer(Modifier.height(8.dp))
            Column(Modifier.fillMaxWidth().clip(card).background(Ink.raised).border(1.dp, Ink.line, card).padding(14.dp)) {
                @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SmartLists.Order.entries.forEach { o -> Pick(o.word, order == o) { order = o } }
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { listOf(10, 25, 50, 100, 200, 0).forEach { n -> Pick(if (n == 0) "all" else "$n", most == n) { most = n } } }
            }
            Spacer(Modifier.height(22.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BasicText("save", style = pixel(14.sp, if (rules.isNotEmpty()) Ink.black else Ink.dim),
                    modifier = Modifier.weight(1f).clip(pill).then(if (rules.isNotEmpty()) Modifier.background(Ink.ink) else Modifier.border(1.dp, Ink.line, pill))
                        .clickable(remember { MutableInteractionSource() }, indication = null, onClick = felt { if (rules.isNotEmpty()) { Smart.put(draft); pages.back(); if (was == null) pages.open(Page.Smart(draft.id)) } })
                        .padding(vertical = 13.dp).wrapContentWidth(Alignment.CenterHorizontally))
                if (was != null) BasicText("delete", style = pixel(14.sp, Ink.mid), modifier = Modifier.clip(pill).border(1.dp, Ink.line, pill)
                    .clickable(remember { MutableInteractionSource() }, indication = null, onClick = felt { Smart.remove(was.id); pages.close() }).padding(horizontal = 22.dp, vertical = 13.dp))
            }
        }
    } }
}


/** How wide a TV's rail of places is. */
internal val TV_RAIL = 220.dp

/**
 * A TV's places, ink tv's way (2026-11-10, after Prism's TV and ink tv's own launcher): stacked words down the left, the
 * place shown lit, the remote stepping up and down them ([railItem]); resting on a place a moment shows it (as ink tv's
 * list shows its reel), OK goes at once. Then find, what's playing, your year and settings, smaller. Right goes into the
 * place, left from the place's edge comes back here.
 */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
private fun TvRail(tabs: List<String>, tab: String, onPlace: (String) -> Unit, placeIn: androidx.compose.ui.focus.FocusRequester, onFind: () -> Unit, onPlayer: () -> Unit,
                   onSettings: () -> Unit, onYear: () -> Unit, foot: Dp) {
    val playing = Playback.now.collectAsState().value != null
    val fm = androidx.compose.ui.platform.LocalFocusManager.current
    val scope = rememberCoroutineScope()
    // a word pressed: its place, and the remote into it (2026-11-10: pressing did nothing, the place already showing)
    fun into(t: String) {
        onPlace(t)
        // its first thing, asked of the place (moving right from the word went down the rail to settings, 2026-11-10);
        // a moment for a place just changed to come in, a few tries while its rows arrive
        scope.launch {
            delay(if (t == tab) 0L else Motion.ENTER.toLong())
            repeat(6) { intoPlace(); if (TvKeys.railAt < 0) return@launch; delay(150) }
        }
    }
    // a little smaller, and scrolled if it must be, so settings stays above the mini player (it went under it)
    // a focus group: coming into it (left from a place) lands on the place shown, right out of it goes into the place (Prism's way)
    Column(Modifier.width(TV_RAIL).fillMaxHeight().padding(bottom = foot).verticalScroll(rememberScrollState()).padding(start = 28.dp, top = 24.dp, bottom = 12.dp)
        .focusProperties {
            enter = { if (TvKeys.onMini) androidx.compose.ui.focus.FocusRequester.Default else TvKeys.railHome ?: androidx.compose.ui.focus.FocusRequester.Default }
            exit = { d -> if (d == androidx.compose.ui.focus.FocusDirection.Right) (if (TvKeys.lastShelf == null) TvKeys.placeFirst else null) ?: TvKeys.placeIn ?: androidx.compose.ui.focus.FocusRequester.Default else androidx.compose.ui.focus.FocusRequester.Default }
        }.focusGroup()) {
        BasicText("ink music".head(), style = headline(28.sp), maxLines = 1, modifier = Modifier.padding(start = 16.dp, bottom = 18.dp))
        tabs.forEachIndexed { i, t ->
            var focused by remember { mutableStateOf(false) }
            // a place changes when it's pressed, not by resting on it (Prism's way; the page behind redrew as the remote passed)
            // the place shown is the bright word; the remote's on one when a dot stands before it (as the small words)
            Row(Modifier.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).background(if (focused) Ink.ink else Ink.black, if (Hand.dots) androidx.compose.foundation.shape.CircleShape else androidx.compose.ui.graphics.RectangleShape))
                Spacer(Modifier.width(8.dp))
                BasicText(t.place().head(), style = headline(21.sp, if (t == tab || focused) Ink.ink else Ink.mid), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.railItem(i, home = t == tab).then(if (t == tab) Modifier.tvFirst() else Modifier)
                        .onFocusChanged { val was = focused; focused = it.isFocused; if (focused) TvKeys.dotted = true else if (was) TvKeys.dotted = false }
                        .clickable(remember { MutableInteractionSource() }, indication = null, onClick = felt { into(t) })
                        .padding(vertical = 6.dp, horizontal = 4.dp))
            }
        }
        Spacer(Modifier.height(16.dp))
        // the small words: lit white with a square before them while the remote's on one (2026-11-10: grey to begin
        // with, the screen's dim round them hardly showed which)
        @Composable
        fun Small(word: String, i: Int, onClick: () -> Unit) {
            var on by remember { mutableStateOf(false) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).background(if (on) Ink.ink else Ink.black, if (Hand.dots) androidx.compose.foundation.shape.CircleShape else androidx.compose.ui.graphics.RectangleShape))
                Spacer(Modifier.width(8.dp))
                Word(word, pixel(15.sp, if (on) Ink.ink else Ink.mid), Modifier.railItem(i).onFocusChanged { val was = on; on = it.isFocused; if (on) TvKeys.dotted = true else if (was) TvKeys.dotted = false }, touch = 6.dp, onClick = onClick)
            }
        }
        var at = tabs.size   // (the rail's own places, as passed)
        Small("find", at++, onFind)
        // (the mini player below is the way to the player now: no "now playing" word)
        at++
        // (your year not on a TV, 2026-11-10: a phone's thing, read up close)
        Small("settings", at, onSettings)
    }
}

/**
 * An artist page's photo in tiles or dots (2026-11-25, every look for every place): kept apart from Moving's three flags
 * (dither, blur, x-ray), in its own file; empty, the flags say.
 */
object ArtistLook {
    val extra = kotlinx.coroutines.flow.MutableStateFlow("")
    /** The header a small photo at the left, the name beside it (2026-12-04); off, the photo across the page as before. */
    val small = kotlinx.coroutines.flow.MutableStateFlow(false)
    fun setSmall(c: android.content.Context, on: Boolean) { small.value = on; runCatching { java.io.File(c.filesDir, "artist-small").let { if (on) it.writeText("1") else it.delete() } } }
    private fun file(c: android.content.Context) = java.io.File(c.filesDir, "artist-look")
    fun start(c: android.content.Context) { small.value = java.io.File(c.filesDir, "artist-small").exists(); extra.value = runCatching { file(c).readText().trim().let { if (it == "soft dots") "dots" else if (it == "tiles") "" else it } }.getOrDefault("") }
    fun set(c: android.content.Context, look: String) { extra.value = look; runCatching { if (look.isEmpty()) file(c).delete() else file(c).writeText(look) } }
}
