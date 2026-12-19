package app.ink.music

import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.isCtrlPressed as pointerCtrl
import androidx.compose.ui.input.pointer.isMetaPressed as pointerMeta
import androidx.compose.ui.input.pointer.onPointerEvent
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.ui.composed
import androidx.compose.ui.focus.onFocusChanged

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameMillis
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.zIndex
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.isMetaPressed
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.heightIn
import kotlinx.coroutines.launch
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.MenuBar
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
fun main() {
    System.setProperty("apple.laf.useScreenMenuBar", "true")
    // playlists pinned, listen's shelves pinned or hidden (Arranged), kept with the phone's by sync: where, before anything reads them
    Arranged.dir = Home.dir
    // Windows: drawn through ANGLE (bundled beside skiko), not Direct3D's own, whose resizing shook (2026-11-09). Where
    // ANGLE won't load skiko falls back by itself; -Dskiko.renderApi still chooses
    if (Home.windows && System.getProperty("skiko.renderApi") == null) System.setProperty("skiko.renderApi", "ANGLE")
    // Apple's catalog (moving covers) wants an Origin header, which the JVM drops unless allowed before any request
    System.setProperty("sun.net.http.allowRestrictedHeaders", "true")
    linuxWindow()
    Harness.start()
    // DOT MATRIX's hand set before anything's drawn
    DotMatrix.start()
    // whatever stops it, kept in crash.log (Crash)
    Crash.start()
    // ⌘Q (the app menu's Quit, the Dock's): the same whole quit as closing the window
    runCatching { java.awt.Desktop.getDesktop().setQuitHandler { _, response -> runCatching { quit() }; response.performQuit() } }
    // what Windows' refused renames left stranded beside each kept file, put back first (Keep)
    runCatching { Keep.recover(Home.dir); Keep.recover(java.io.File(Home.dir, "podcasts")) }
    Library.start()
    Server.start()
    Covers.warm()
    Covers.tidy()
    SetHeard.start()
    // a station that says nothing: its song heard (AirHeard)
    AirHeard.start()
    // the next song's cover (and the last's) ready before it plays
    Covers.ahead()
    // the genres you open most, their editors' songs read ahead (their pages open with their block there)
    Picks.warmGenres(Moods.counts.value.entries.sortedByDescending { it.value }.map { it.key }.take(6))
    Sorts.start()
    Lyrics.start()
    Keys.start()
    LookFile.start()
    ListenBrainz.start(Home.dir)
    // ListenBrainz's similar artists kept with the rest that may be fetched again (Similar.artists)
    Similar.dir = File(Home.cache, "similar")
    // Spotify's query hashes as last read from its web player (SpotifyQueries)
    SpotifyQueries.keepIn(File(Home.cache, "spotify-queries.json"))
    // which YouTube song each of Spotify's found plays as (SpotifyFind)
    SpotifyFind.start()
    // Spotify's home on listen, as last read (SpotifyShelves)
    SpotifyShelves.start()
    LastFm.start(Home.dir)
    Listened.read()
    ProviderDirectory.start(Home.dir, Local.on)
    Loved.start()
    KeepLoved.start()
    KeepMost.start()
    SkipTalking.start()
    // a newer version looked for as it opens, wherever it opens to (it was only when listen did: one who began on songs never heard)
    Updates.check()
    TubeAccount.start()
    // a paired phone kept in step, over the wifi (Sync)
    // podcasts (Pods): the shows followed and where each episode was left, kept here and carried by sync with the phone
    Podcasts.dir = java.io.File(Home.dir, "podcasts")
    SyncHub.start()
    // what plays, on your Discord profile (Discord)
    Discord.start()
    Follows.start()
    Colours.start()
    Player.start()
    // your taste (Fresh): INK's picks in your order
    Fresh.opened()
    // ink's icon on every window Java makes, not Java's own (Duke): Windows' restart screen showed Duke beside ink music
    // (a PC, 2026-10-29); Swing's hidden owner of a window with none (the folder chooser's) and any other
    runCatching {
        DeskIcon.apply()
        java.awt.Toolkit.getDefaultToolkit().addAWTEventListener({ e ->
            (e.source as? java.awt.Window)?.let { if (it.iconImages.isEmpty()) it.iconImages = listOf(DeskIcon.awt()) }
        }, java.awt.AWTEvent.WINDOW_EVENT_MASK)
    }
    application {
        // an error while a window draws: kept in crash.log before its box is shown (Crash)
        androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.window.LocalWindowExceptionHandlerFactory provides Crash) {
        // closed into the tray (settings, about): hidden, not gone, the music playing on (Tucked)
        val away by Tucked.away.collectAsState()
        Window(
            onCloseRequest = { Tucked.close() },
            visible = !away,
            title = "ink music",
            undecorated = Frameless.on,
            icon = DeskIcon.painter(DeskIcon.chosen.collectAsState().value),
            state = Placed.remember().also { Win.state = it },
        ) {
            // never dragged smaller than the rail, a page and the now column
            window.minimumSize = java.awt.Dimension(Placed.LEAST.width.value.toInt(), Placed.LEAST.height.value.toInt())
            Win.window = window
            // the window's own color follows the look (a resize shows it before the content draws)
            LaunchedEffect(Ink.paper) { window.background = java.awt.Color(if (Ink.paper) 0xF1F0EC else 0) }
            LaunchedEffect(Unit) {
                window.minimumSize = java.awt.Dimension(720, 520)
                // a black window: the title bar goes, the content runs under the traffic lights
                window.rootPane.putClientProperty("apple.awt.fullWindowContent", true)
                window.rootPane.putClientProperty("apple.awt.transparentTitleBar", true)
                window.rootPane.putClientProperty("apple.awt.windowTitleVisible", false)
                // Windows: its title bar black, not white (and its border, where the bar's ink's own)
                darkTitleBar(window)
            }
            // Windows on JetBrains' Java: no bar of Windows' own, ink's black to the top (InkTitle), the strip as tall
            // as the pages' TOP at ink's size
            val chosen by Size.chosen.collectAsState()
            LaunchedEffect(Size.of(chosen)) { InkTitle.apply(window, Size.of(chosen)) }
            // Windows: back, play and next under the window's preview in the taskbar (WinThumbBar)
            LaunchedEffect(Unit) { WinThumbBar.start(window) }
            LaunchedEffect(Unit) {
                // back to the front: the music folder read again (a song added meanwhile shows)
                window.addWindowFocusListener(object : java.awt.event.WindowAdapter() {
                    // and your taste made again, after ten minutes away (Fresh)
                    override fun windowGainedFocus(e: java.awt.event.WindowEvent?) { Library.freshen(); Fresh.opened() }
                    // left: when, for "since you were here" (Fresh)
                    override fun windowLostFocus(e: java.awt.event.WindowEvent?) = Fresh.away()
                })
            }
            // where the window is, written down as it's moved or sized (and on closing)
            LaunchedEffect(Unit) {
                androidx.compose.runtime.snapshotFlow { Win.state?.let { it.size to it.position } }
                    .collect { kotlinx.coroutines.delay(800); Win.state?.let(Placed::keep) }
            }
            // a click on ink music in the Dock brings the window back while the mini player has it hidden
            LaunchedEffect(Unit) { Mini.dockReopens() }
            // the menus in the Mac's own bar along the top of the screen (elsewhere, the keys alone)
            if (Home.mac) Menus()
            Box(Modifier.fillMaxSize()) {
                // DOT MATRIX turned on or off: everything drawn again in the new hand
                val dotHand by DotMatrix.on.collectAsState()
                androidx.compose.runtime.key(dotHand) { Sized { App() } }
                // Windows: the strip along the top the window's to drag (InkTitle), over the pages
                TitleStrip(Size.of(chosen))
                // Linux: the island and the edges of a window with no frame (Frameless)
                FramelessChrome()
                // the Mac: a double-click along the top zooms, as a title bar's does (MacTitleStrip)
                MacTitleStrip(Size.of(chosen))
                // over the strips, or they take its clicks
                BackButton()
            }
        }
        MiniWindow()
        InkTray()
        }
    }
    // the window's closed: gone, wholly (2026-10-29: after quitting, the Dock still had it "running in the
    // background": a thread the Mac's media buttons had started kept the Java process alive)
    quit()
}

/** Everything let go (the player, Now Playing, the wifi announcements) and the process ended, however it was quit. */
/** ink's icon, for its windows' title bars and the taskbar: the one chosen (DeskIcon). */
val inkIcon get() = DeskIcon.painter(DeskIcon.chosen.value)

/**
 * ink music's icon, one of three (the phone's since 2026-11-23): the words, an ink drop in pixels, the drop in the dither;
 * chosen in settings (the look), kept, and put on every window, the taskbar and the Dock while it runs (the installed app's
 * own icon, in the Finder or the Start menu, stays the words).
 */
object DeskIcon {
    val CHOICES = listOf("words" to "/ink-music.png", "drop" to "/ink-music-drop.png", "dithered" to "/ink-music-dither.png")
    private val file get() = java.io.File(Home.dir, "icon")
    val chosen = kotlinx.coroutines.flow.MutableStateFlow(runCatching { file.readText().trim().toInt() }.getOrDefault(0).coerceIn(0, CHOICES.size - 1))
    private val painters = HashMap<Int, androidx.compose.ui.graphics.painter.BitmapPainter>()

    private fun bytes(i: Int) = Ink::class.java.getResourceAsStream(CHOICES[i].second)!!.readBytes()
    fun painter(i: Int) = painters.getOrPut(i) {
        androidx.compose.ui.graphics.painter.BitmapPainter(org.jetbrains.skia.Image.makeFromEncoded(bytes(i)).toComposeImageBitmap())
    }
    fun awt(i: Int = chosen.value): java.awt.image.BufferedImage = javax.imageio.ImageIO.read(java.io.ByteArrayInputStream(bytes(i)))

    fun choose(i: Int) {
        chosen.value = i
        runCatching { if (i == 0) file.delete() else file.writeText("$i") }
        apply()
    }

    /** The chosen one on every window open now, Swing's hidden owner, and the Dock or taskbar. */
    fun apply() = runCatching {
        val img = awt()
        java.awt.Window.getWindows().forEach { it.iconImages = listOf(img) }
        javax.swing.JOptionPane.getRootFrame().iconImage = img
        if (java.awt.Taskbar.isTaskbarSupported() && java.awt.Taskbar.getTaskbar().isSupported(java.awt.Taskbar.Feature.ICON_IMAGE)) java.awt.Taskbar.getTaskbar().iconImage = img
        if (Home.linux) linuxEntry(chosen.value)
    }

    /**
     * Linux: a Wayland dock or taskbar (Plasma, GNOME) ignores a window's own icon and draws the .desktop file's, so the
     * one chosen never showed there (2026-11-23, Bronson on Plasma). A copy of the installed entry in the user's
     * applications folder (it wins over /usr and /usr/local) names the chosen picture, kept beside ink's things; the words
     * take the copy away. Written fresh each start, so a newer install's entry and picture come through.
     */
    private fun linuxEntry(i: Int) = runCatching {
        val name = "ink-music-ink_music.desktop"
        val apps = java.io.File(System.getenv("XDG_DATA_HOME") ?: (System.getProperty("user.home") + "/.local/share"), "applications")
        val mine = java.io.File(apps, name)
        val ours = "# ink music: the icon chosen in its settings (choosing the words takes this copy away)"
        if (i == 0) {
            if (mine.isFile && mine.readText().contains(ours)) mine.delete()
            return@runCatching
        }
        val installed = listOf("/usr/local/share/applications", "/usr/share/applications", "/opt/ink-music/lib")
            .map { java.io.File(it, name) }.firstOrNull { it.isFile } ?: return@runCatching
        val png = java.io.File(Home.dir, "icon-${CHOICES[i].first}.png")
        val b = bytes(i)
        if (!png.isFile || !png.readBytes().contentEquals(b)) png.writeBytes(b)
        val text = installed.readLines().joinToString("\n", prefix = "$ours\n", postfix = "\n") {
            if (it.startsWith("Icon=")) "Icon=${png.absolutePath}" else it
        }
        if (mine.isFile && mine.readText() == text) return@runCatching
        apps.mkdirs()
        val tmp = java.io.File(apps, ".$name.tmp")
        tmp.writeText(text)
        tmp.renameTo(mine)
    }
}

fun quit(): Nothing {
    runCatching { Win.state?.let(Placed::keep) }
    runCatching { Player.close() }
    runCatching { NowPlaying.stop() }
    runCatching { SyncHub.close() }
    runCatching { TubeAccount.stop() }
    runCatching { Casting.stopFinding() }
    runCatching { Fresh.away() }
    kotlin.system.exitProcess(0)
}

/** What's over the library: a record, an artist, the player. */
sealed interface Page {
    /** A record of yours; `song`, one of its songs, finds it on YouTube Music when it isn't yours (a stream's). */
    data class Record(val id: String, val song: Song? = null) : Page
    /** An artist's page: by name (found on YouTube Music), or by their page's id there too. */
    data class Artist(val name: String, val id: String = "") : Page
    data object Find : Page
    data object Playing : Page
    data object Settings : Page
    data object Shelves : Page
    data object Year : Page
    /** The charts (ChartsPage), and one of them. */
    data object ChartsAll : Page
    data class Chart(val chart: Charts.Chart) : Page
    /** New releases and moods & genres, from listen's three ways in (Doors). */
    data object NewReleases : Page
    /** Bringing a Spotify playlist in (Import). */
    data object Import : Page
    data object AllMoods : Page
    data class Festival(val name: String) : Page
    data class Mood(val mood: InnerTube.Mood) : Page
    data object Queue : Page
    data object PlayOn : Page
    data class Tube(val album: TubeAlbum) : Page
    /** One of Spotify's playlists or records from listen's shelves (SpotifyListPage). */
    data class SpotifyList(val item: SpotifyHome.Item) : Page
    data class List(val id: String, val name: String) : Page
    /** A music video, watched. */
    data class Watch(val clip: MusicVideos.Clip, val list: kotlin.collections.List<MusicVideos.Clip> = emptyList()) : Page
    /** A song into one of your playlists. */
    /** A song's words found or typed by hand (WordsPage). */
    data class Words(val title: String, val artist: String) : Page
    data class AddTo(val song: Song) : Page
    /** A YouTube song's version chosen by hand ([VersionPage]). */
    data class Version(val song: Song) : Page
    /** Several songs picked (Picking), into a playlist. */
    data class AddToMany(val songs: kotlin.collections.List<Song>) : Page
    /** A smart playlist (SmartLists): its songs, filled from its rules as it opens. */
    data class Smart(val id: String) : Page
    /** A smart playlist made or changed: null, a new one. */
    data class SmartEdit(val id: String?) : Page
    /** A podcast: by its feed (the show as found, shown at once till its feed's read). One page a feed. */
    class Show(val feed: String, val first: Podcasts.Show? = null) : Page {
        override fun equals(other: Any?) = other is Show && other.feed == feed
        override fun hashCode() = feed.hashCode()
    }
}

/** Where you are: the place on the rail, and the pages over it (the menus and keys move them too). */
object Nav {
    val pages = androidx.compose.runtime.mutableStateListOf<Page>()
    var place by mutableStateOf(Places.opening())

    /** A page on top (not twice over itself). */
    fun open(p: Page) { if (pages.lastOrNull() != p) pages += p }
    fun go(to: String) { place = to; pages.clear() }
    fun back() {
        if (pages.isEmpty()) return
        if (pages.last() == Page.Playing) Win.full(false)
        // find closed: what was typed kept among the recent, the field empty for next time
        if (pages.last() == Page.Find) { Finding.keep(Finding.query); Finding.query = "" }
        pages.removeLast()
    }
    fun find() { open(Page.Find); Finding.asked.value++ }

    /**
     * The down arrow: the whole browsing trail closed at once, back to the place it began from (the phone's: an artist,
     * then fans also like, then another, was a close each). Esc and ⌘[ still go back one at a time ([back]).
     */
    fun close() {
        if (Page.Find in pages) { Finding.keep(Finding.query); Finding.query = "" }
        // the player stays if it's what's open under the trail
        val keep = pages.takeWhile { it == Page.Playing }
        pages.clear(); pages.addAll(keep)
    }
    /** The player over the window; `full`, the whole screen. */
    fun player(full: Boolean = false) { PlayerSide.right = false; if (full) Win.full(true); open(Page.Playing) }
}

/**
 * The player opened out of the now column, on the window's right (2026-11-10): it opens out across the page from there
 * and goes back into it, its way back → at the top right and an edge along its right side where the column comes back.
 * Opened anywhere else, it rises from the foot and goes back down. An arrow points where its thing goes.
 */
object PlayerSide { var right by mutableStateOf(false) }

/** A panel the bar asks the player to open on (lyrics): taken once as the player opens. */
object PlayerPanel { var want: String? = null; /** The speakers dropdown open as the player does (screenshots). */ var speakers = false }

/**
 * The Mac's menu bar: play (the song's controls, volume, lyrics, up next, play on), go (the places, ⌘1 to ⌘8, find,
 * settings, back) and view (the player, the whole screen, the now column tucked). The space bar stays the window's
 * own (a menu's would take it from find's typing).
 */
@Composable
private fun androidx.compose.ui.window.FrameWindowScope.Menus() {
    val now by Player.now.collectAsState()
    val shuffle by Player.shuffle.collectAsState()
    val repeat by Player.repeat.collectAsState()
    val lyrics by Lyrics.on.collectAsState()
    val muted by Player.muted.collectAsState()
    fun cmd(k: Key, shift: Boolean = false, alt: Boolean = false) = androidx.compose.ui.input.key.KeyShortcut(k, meta = Home.mac, ctrl = !Home.mac, shift = shift, alt = alt)
    MenuBar {
        Menu("Play") {
            Item(if (now?.playing == true) "Pause" else "Play", enabled = now != null) { Player.toggle() }
            Item("Next", shortcut = cmd(Key.DirectionRight), enabled = now != null) { Player.next() }
            Item("Back", shortcut = cmd(Key.DirectionLeft), enabled = now != null) { Player.previous() }
            Separator()
            CheckboxItem("Shuffle", shuffle, shortcut = cmd(Key.S)) { Player.shuffle() }
            Item(when (repeat) { 1 -> "Repeat: All"; 2 -> "Repeat: One"; else -> "Repeat: Off" }, shortcut = cmd(Key.R)) { Player.repeat() }
            Separator()
            Item("Louder", shortcut = cmd(Key.DirectionUp)) { Player.volume(Player.volume.value + 5) }
            Item("Quieter", shortcut = cmd(Key.DirectionDown)) { Player.volume(Player.volume.value - 5) }
            CheckboxItem("Mute", muted, shortcut = cmd(Key.DirectionDown, alt = true)) { Player.mute() }
            Separator()
            // the lyrics are the player's: on, it opens to them; off, they go
            CheckboxItem("Lyrics", lyrics, shortcut = cmd(Key.L)) { Lyrics.toggle(); if (Lyrics.on.value && now != null) Nav.player() }
            Menu("Sleep") {
                val sleep by Sleep.at.collectAsState()
                CheckboxItem("Off", sleep == 0L) { Sleep.set(null) }
                Sleep.CHOICES.forEach { m -> CheckboxItem("In $m Minutes", false) { Sleep.set(m) } }
                CheckboxItem("At the Song's End", sleep == Sleep.END_OF_SONG) { Sleep.set(0) }
            }
            Item("Up Next", shortcut = cmd(Key.U)) { Nav.open(Page.Queue) }
            Item("Play On", shortcut = cmd(Key.P)) { Nav.open(Page.PlayOn) }
        }
        Menu("Go") {
            PLACES.forEachIndexed { i, p ->
                Item(p.replaceFirstChar { it.uppercase() }, shortcut = cmd(listOf(Key.One, Key.Two, Key.Three, Key.Four, Key.Five, Key.Six, Key.Seven, Key.Eight)[i])) { Nav.go(p) }
            }
            Separator()
            Item("Find", shortcut = cmd(Key.F)) { Nav.find() }
            Item("Your Year", shortcut = cmd(Key.Y)) { Nav.open(Page.Year) }
            Item("Settings", shortcut = cmd(Key.Comma)) { Nav.open(Page.Settings) }
            Item("Back", shortcut = cmd(Key.LeftBracket)) { Nav.back() }
        }
        Menu("View") {
            Item("Player", shortcut = cmd(Key.Zero), enabled = now != null) { Nav.player() }
            Item("Player, Full Screen", shortcut = cmd(Key.F, shift = true), enabled = now != null) { Nav.player(full = true) }
            Item("Mini Player", shortcut = cmd(Key.M, shift = true)) { Mini.open() }
            CheckboxItem("Places Beside", !RailFold.on.collectAsState().value, shortcut = cmd(Key.Backslash, shift = true)) { RailFold.set(!RailFold.on.value) }
            Separator()
            Item("Bigger", shortcut = cmd(Key.Equals)) { Size.bigger() }
            Item("Smaller", shortcut = cmd(Key.Minus)) { Size.smaller() }
        }
    }
}

/** Clear of the Mac's traffic lights, and of Windows' buttons (InkTitle): the title bar is gone, its buttons stay. */
val TOP = if (Home.mac) (if (InkTitle.mac) InkTitle.MAC_HEIGHT.dp else 40.dp) else if (InkTitle.on) InkTitle.HEIGHT.dp else if (Frameless.on) Frameless.HEIGHT else 0.dp
val SIDE = 44.dp

@Composable
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
private fun App() {
    val pages = Nav.pages
    var place by Nav::place
    val focus = remember { FocusRequester() }
    // the keys the window's: given back to it as pages change (find's field had them, and closing it left them nowhere)
    LaunchedEffect(pages.lastOrNull()) {
        if (pages.lastOrNull() != Page.Find) runCatching { focus.requestFocus() }
        // back on find from a page over it: its field given the keys again once laid out, so esc goes on back (2026-11-29, a
        // tester: nothing had them there, and esc did nothing till the field was clicked)
        else { kotlinx.coroutines.delay(60); Finding.asked.value++ }
    }
    Box(
        Modifier.fillMaxSize().background(Ink.black).takesDrops().focusRequester(focus).focusable()
            // ctrl (⌘) and the wheel: bigger or smaller, before anything under the mouse scrolls (2026-11-10, after Limusic's)
            .onPointerEvent(androidx.compose.ui.input.pointer.PointerEventType.Scroll, androidx.compose.ui.input.pointer.PointerEventPass.Initial) { e: androidx.compose.ui.input.pointer.PointerEvent ->
                val held = if (Home.mac) e.keyboardModifiers.pointerMeta else e.keyboardModifiers.pointerCtrl
                val dy = e.changes.firstOrNull()?.scrollDelta?.y ?: 0f
                if (held && dy != 0f) { if (dy < 0) Size.bigger() else Size.smaller(); e.changes.forEach { it.consume() } }
            }
            // space is play and pause, wherever the focus is (2026-11-12, a tester: after clicking next, loop or the heart,
            // space pressed that instead: the clicked word kept the keys, and a clickable takes space as its own click).
            // Taken here before anything focused hears it, its press and its release, unless a field is being typed in
            .onPreviewKeyEvent { k ->
                if (k.key != Key.Spacebar || Typing.on || k.isCtrlPressed || k.isMetaPressed) return@onPreviewKeyEvent false
                if (k.type == KeyEventType.KeyDown) { Watching.toggle?.invoke() ?: Player.toggle() }
                true
            }
            .onKeyEvent { k ->
                if (k.type != KeyEventType.KeyDown) return@onKeyEvent false
                // a text field has the keys (find, a list's name, a search): space and the arrows are its, not play and
                // seek. A field takes the letter typed, but a key's press comes on up to here: the space between two
                // words of a search paused the music (2026-11-10, a Reddit report: "songs stop playing whenever ... song
                // searches are performed")
                if (Typing.on && !k.isCtrlPressed && !k.isMetaPressed) return@onKeyEvent false
                // ↑ ↑ ↓ ↓ ← → ← → B A: 1-bit mode (the arrows still do what they do)
                val name = when (k.key) { Key.DirectionUp -> "up"; Key.DirectionDown -> "down"; Key.DirectionLeft -> "left"; Key.DirectionRight -> "right"; Key.B -> "b"; Key.A -> "a"; else -> "" }
                if (name.isNotEmpty() && OneBit.key(name)) return@onKeyEvent true
                // Windows and Linux: the Mac menu bar's keys with Ctrl (there's no menu bar there)
                if (!Home.mac && k.isCtrlPressed) {
                    val digits = listOf(Key.One, Key.Two, Key.Three, Key.Four, Key.Five, Key.Six, Key.Seven, Key.Eight)
                    val done = when {
                        k.key in digits -> { PLACES.getOrNull(digits.indexOf(k.key))?.let { Nav.go(it) }; true }
                        k.key == Key.F && k.isShiftPressed -> { if (Player.now.value != null) Nav.player(full = true); true }
                        k.key == Key.F -> { Nav.find(); true }
                        k.key == Key.M && k.isShiftPressed -> { Mini.open(); true }
                        k.key == Key.L -> { Lyrics.toggle(); if (Lyrics.on.value && Player.now.value != null) Nav.player(); true }
                        k.key == Key.U -> { Nav.open(Page.Queue); true }
                        k.key == Key.P -> { Nav.open(Page.PlayOn); true }
                        k.key == Key.S -> { Player.shuffle(); true }
                        k.key == Key.R -> { Player.repeat(); true }
                        k.key == Key.Zero -> { if (Player.now.value != null) Nav.player(); true }
                        k.key == Key.Y -> { Nav.open(Page.Year); true }
                        k.key == Key.Comma -> { Nav.open(Page.Settings); true }
                        k.key == Key.LeftBracket -> { Nav.back(); true }
                        k.key == Key.Backslash && k.isShiftPressed -> { RailFold.set(!RailFold.on.value); true }
                        k.key == Key.Equals || k.key == Key.Plus || k.key == Key.NumPadAdd -> { Size.bigger(); true }
                        k.key == Key.Minus || k.key == Key.NumPadSubtract -> { Size.smaller(); true }
                        k.key == Key.DirectionRight -> { Player.next(); true }
                        k.key == Key.DirectionLeft -> { Player.previous(); true }
                        else -> false
                    }
                    if (done) return@onKeyEvent true
                }
                // 1 to 9 on listen: DIALED IN's (DialedInSheet)
                val dial = listOf(Key.One, Key.Two, Key.Three, Key.Four, Key.Five, Key.Six, Key.Seven, Key.Eight, Key.Nine).indexOf(k.key)
                if (dial >= 0 && !k.isCtrlPressed && !k.isMetaPressed && Nav.place == "listen" && Nav.pages.isEmpty()) {
                    if (DialedPins.play?.invoke(dial + 1) == true) return@onKeyEvent true
                }
                when {
                    k.key == Key.Spacebar -> { Watching.toggle?.invoke() ?: Player.toggle(); true }
                    // the song selected in a list (one click), played (SongRow)
                    (k.key == Key.Enter || k.key == Key.NumPadEnter) && Selected.play != null -> { Selected.play?.invoke(); true }
                    // a video open: the arrows move through it, f is full screen, esc leaves it (not the music under it)
                    k.key == Key.DirectionRight && Watching.seekBy != null -> { Watching.seekBy?.invoke(10_000); true }
                    k.key == Key.DirectionLeft && Watching.seekBy != null -> { Watching.seekBy?.invoke(-10_000); true }
                    k.key == Key.F && Watching.setFull != null -> { Watching.setFull?.invoke(!Watching.full.value); true }
                    k.key == Key.DirectionRight -> { Player.seek(Player.position.value + 10_000); true }
                    k.key == Key.DirectionLeft -> { Player.seek((Player.position.value - 10_000).coerceAtLeast(0)); true }
                    k.key == Key.DirectionUp -> { Player.volume(Player.volume.value + 5); true }
                    k.key == Key.DirectionDown -> { Player.volume(Player.volume.value - 5); true }
                    k.key == Key.Escape && Picking.picked.value.isNotEmpty() -> { Picking.clear(); true }
                    k.key == Key.Escape && Reading.close != null -> { Reading.close?.invoke(); true }
                    k.key == Key.Escape && pages.isNotEmpty() -> { Nav.back(); true }
                    else -> false
                }
            },
    ) {
      BoxWithConstraints(Modifier.fillMaxSize()) {
        // the first open: the welcome over the whole window, till it's through (Welcome)
        val welcoming by Welcome.showing.collectAsState()
        if (welcoming) { WelcomePage(); return@BoxWithConstraints }
        // The page and rail share what the panel leaves. The player spans both below it.
        val panelWidth = if (SidePanel.which.collectAsState().value != null && pages.lastOrNull() != Page.Playing) 372.dp else 0.dp
        val frame = frameOf(maxWidth - panelWidth)
                // nothing playing: no now column, the page has its room (it came with the first thing played)
        val playing by Player.now.collectAsState()
        val trouble by Player.trouble.collectAsState()
        // find takes the now column's room too (its results in two columns), the bar along the foot meanwhile
        val finding = pages.lastOrNull() == Page.Find
        Row(Modifier.fillMaxSize()) {
        val railFolded by RailFold.on.collectAsState()
        // the rail folded in (only the INK wordmark and an arrow by it) or out. The page takes its new width at once and
        // slides from where it was into place while the rail opens or shuts over black: laid out once, not every frame
        // as the width moved (2026-11-10: the page shifted jerkily), the rail's words rising in as it opens
        val railed = frame != Frame.NARROW
        androidx.compose.runtime.SideEffect { RailFold.room = railed }
        val fold = remember { androidx.compose.animation.core.Animatable(if (railFolded) 1f else 0f) }
        LaunchedEffect(railFolded) { fold.animateTo(if (railFolded) 1f else 0f, tween(Motion.ENTER, easing = Motion.expo)) }
        val laid = if (railFolded) FOLDED else RAIL
        val seen = RAIL + (FOLDED - RAIL) * fold.value
        if (railed) Box(Modifier.zIndex(1f).width(laid).fillMaxHeight()
            .wrapContentWidth(Alignment.Start, unbounded = true)) {
            Box(Modifier.requiredWidth(seen).then(if (railFolded) Modifier.height(TOP + 12.dp + 48.dp + 12.dp) else Modifier.fillMaxHeight()).background(Ink.black).clipToBounds().padding(start = 12.dp, top = TOP + 12.dp, bottom = 12.dp, end = 8.dp)
                .clip(Ink.shape(28.dp)).background(Ink.raised)) {
                if (fold.value < 1f) Box(Modifier.wrapContentWidth(Alignment.Start, unbounded = true).graphicsLayer { alpha = 1f - fold.value }) {
                    // a playlist's page open: its row in the sidebar is the lit one, not the place it was opened from
                    Rail(if (pages.lastOrNull().let { it is Page.List || (it is Page.Tube && it.album.playlist) }) "" else place, { place = it; pages.clear() }, { if (pages.lastOrNull() != Page.Find) pages += Page.Find; Finding.asked.value++ },
                        { if (pages.lastOrNull() != Page.Settings && pages.lastOrNull() != Page.Shelves) pages += Page.Settings })
                }
                if (TOP == 0.dp && fold.value > 0f) Box(Modifier.graphicsLayer { alpha = fold.value }) { FoldedRail { place = PLACES.filter { it !in Places.hidden.value }.let { s -> if (!Local.on && "ink" in s) "ink" else s.firstOrNull() ?: "listen" }; pages.clear() } }
            }
        }
        // the side panel takes its room from the page (not over it): 360 dp and a gap
        val panelRoom by androidx.compose.animation.core.animateDpAsState(
            panelWidth, tween(Motion.ENTER, easing = Motion.expo))
        Box(Modifier.weight(1f).fillMaxHeight().graphicsLayer { translationX = if (railed) (seen - laid).toPx() else 0f }, contentAlignment = Alignment.BottomCenter) {
            // the pages run to the window's foot and the player floats over them (2026-12-07, Bronson: no black bar under it, no fade): lists leave PLAYER_ROOM at their end
            Box(Modifier.fillMaxSize().padding(end = panelRoom)) {
                // the player's over the whole window: under it, the page it was opened from
                val top = pages.lastOrNull().let { if (it == Page.Playing) pages.dropLast(1).lastOrNull() else it }
                LaunchedEffect(pages.toList()) { PageScroll.stack(pages.toList()) }
                // going forward (a page opened over another, a place chosen) or back, for the rows' cascade (LocalOpened)
                val depth = pages.count { it != Page.Playing }
                val deepest = remember { intArrayOf(depth) }
                val forward = remember(depth, place) { (depth >= deepest[0]).also { deepest[0] = depth } }
                AnimatedContent(
                    top,
                    transitionSpec = {
                        (slideInVertically(tween(Motion.ENTER, easing = Motion.expo)) { it / 12 } + fadeIn(tween(Motion.ENTER, easing = Motion.expo))) togetherWith
                            fadeOut(tween(Motion.EXIT, easing = Motion.expo))
                    },
                    label = "page",
                ) { page ->
                    // each page's place kept while it's under another, and each of the library's places while another's shown
                    // (the phone's, 2026-11-08: back from a genre's page went to INK's top)
                    val at = if (page == null) -1 else pages.indexOf(page)
                    val opened = remember(page, if (page == null) place else null) { if (forward) System.currentTimeMillis() else 0L }
                    androidx.compose.runtime.CompositionLocalProvider(LocalPageKey provides (if (page == null) "place:$place" else if (at >= 0) "$at:${page.hashCode()}" else null),
                        LocalOpened provides opened) {
                    when (page) {
                        null -> LibraryPage(place, frame == Frame.NARROW, { place = it }) { pages += it }
                        is Page.Record -> RecordPage(page.id, page.song, { pages += it }) { Nav.close() }
                        is Page.Artist -> ArtistPage(page.name, page.id, { pages += it }) { Nav.close() }
                        is Page.Watch -> WatchPage(page.clip, page.list, { pages += it }) { Nav.close() }
                        Page.Find -> Column(Modifier.fillMaxSize()) { Close { Nav.close() }; FindTab { pages += it } }
                        Page.Playing -> {}
                        Page.Settings, Page.Shelves -> SettingsPage(showShelves = page == Page.Shelves) { Nav.close() }
                        Page.Year -> YearPage({ pages += it }) { Nav.close() }
                        Page.ChartsAll -> ChartsPage({ pages += it }) { Nav.close() }
                        is Page.Chart -> ChartPage(page.chart, { pages += it }) { Nav.close() }
                        Page.NewReleases -> NewReleasesPage({ pages += it }) { Nav.close() }
                        Page.AllMoods -> AllMoodsPage({ pages += it }) { Nav.close() }
                        is Page.Festival -> FestivalPage(page.name, { pages += it }) { Nav.close() }
                        is Page.Mood -> MoodPage(page.mood, { pages += it }) { Nav.close() }
                        Page.Queue -> QueuePage({ pages += it }) { Nav.close() }
                        Page.PlayOn -> PlayOnPage { Nav.close() }
                        is Page.Tube -> TubeRecordPage(page.album, { pages += it }) { Nav.close() }
                        is Page.SpotifyList -> SpotifyListPage(page.item) { Nav.close() }
                        is Page.Import -> ImportPage { pages += it }
                        is Page.List -> ListPage(page.id, page.name, { pages += it }) { Nav.close() }
                        is Page.Show -> ShowPage(page.feed, page.first, { pages += it }) { Nav.close() }
                        // done, back where it was added from; closed, only itself (not the trail under it)
                        is Page.Words -> WordsPage(page.title, page.artist) { Nav.back() }
                        is Page.AddTo -> AddToPage(page.song, { Nav.back() }) { Nav.back() }
                        is Page.Version -> VersionPage(page.song) { Nav.back() }
                        is Page.AddToMany -> AddToPage(page.songs, { Nav.back(); Picking.clear() }) { Nav.back() }
                        is Page.Smart -> SmartPage(page.id, { pages += it }) { Nav.close() }
                        is Page.SmartEdit -> SmartEditPage(page.id, { pages += it }) { Nav.back() }
                    }
                    }
                }
            }
            // the bar along the foot where there's no room for the now column: rising a third of itself and in, sinking
            // away out, as the phone's mini player (2026-11-10; it was there or not)
            val remote = remoteNow()
            val pickingNow = Picking.picked.collectAsState().value.isNotEmpty()
            // (a column of its own: the rail's row is the other implicit receiver AnimatedVisibility could take)
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Bottom, horizontalAlignment = Alignment.CenterHorizontally) {
            AnimatedVisibility(
                pages.lastOrNull() != Page.Playing && !pickingNow,
                enter = slideInVertically(tween(Motion.ENTER, easing = Motion.expo)) { it / 3 } + fadeIn(tween(Motion.ENTER, easing = Motion.expo)),
                exit = slideOutVertically(tween(Motion.EXIT, easing = Motion.expo)) { it / 3 } + fadeOut(tween(Motion.EXIT, easing = Motion.expo)),
            ) {
                MiniPlayer(
                    null,
                    { SidePanel.toggle("up next") },
                    { if (pages.lastOrNull() != Page.PlayOn) pages += Page.PlayOn },
                    { name -> pages += Page.Artist(name) },
                ) { if (pages.lastOrNull() != Page.Playing) { PlayerSide.right = false; pages += Page.Playing } }
            }
            // songs picked: what to do with them all, along the foot (in the bar's place where it was)
            AnimatedVisibility(
                pickingNow && pages.lastOrNull() != Page.Playing,
                enter = slideInVertically(tween(Motion.ENTER, easing = Motion.expo)) { it / 3 } + fadeIn(tween(Motion.ENTER, easing = Motion.expo)),
                exit = slideOutVertically(tween(Motion.EXIT, easing = Motion.expo)) { it / 3 } + fadeOut(tween(Motion.EXIT, easing = Motion.expo)),
            ) { PickBar() }
            }
        }
        }
        // the player: out of the now column, opening out from the right and going back there; else rising from the foot
        // and back down (PlayerSide)
        val right = PlayerSide.right
        AnimatedVisibility(
            pages.lastOrNull() == Page.Playing,
            enter = (if (right) androidx.compose.animation.slideInHorizontally(tween(Motion.ENTER, easing = Motion.expo)) { it / 5 }
                else slideInVertically(tween(Motion.ENTER, easing = Motion.expo)) { it / 12 }) + fadeIn(tween(Motion.ENTER, easing = Motion.expo)),
            exit = (if (right) androidx.compose.animation.slideOutHorizontally(tween(Motion.ENTER, easing = Motion.expo)) { it / 5 }
                else slideOutVertically(tween(Motion.EXIT, easing = Motion.expo)) { it / 16 }) + fadeOut(tween(Motion.EXIT, easing = Motion.expo)),
        ) {
            // nothing playing here and the phone is: its playing, the whole window (steered from here, to take over)
            val remote = remoteNow()
            if (remote != null) RemotePlayerPage(remote, { pages += it }) { Win.full(false); pages.remove(Page.Playing) }
            else PlayerPage({ pages += it }) { Win.full(false); pages.remove(Page.Playing) }
        }
        // up next and lyrics slide in from the right over the page (2026-12-07), as BitChord's side panel; gone under the full-screen player
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopEnd) {
            val which by SidePanel.which.collectAsState()
            AnimatedVisibility(
                which != null && pages.lastOrNull() != Page.Playing,
                enter = androidx.compose.animation.slideInHorizontally(tween(Motion.ENTER, easing = Motion.expo)) { it / 3 } + fadeIn(tween(Motion.ENTER, easing = Motion.expo)),
                exit = androidx.compose.animation.slideOutHorizontally(tween(Motion.EXIT, easing = Motion.expo)) { it / 3 } + fadeOut(tween(Motion.EXIT, easing = Motion.expo)),
            ) { SidePanelView({ pages += it }) }
        }
        DropHint()
        SizeShown()
        val downloadNotice by DownloadSong.notice.collectAsState()
        if (downloadNotice.isNotEmpty()) {
            LaunchedEffect(downloadNotice) { kotlinx.coroutines.delay(3500); DownloadSong.notice.compareAndSet(downloadNotice, "") }
            Box(Modifier.fillMaxSize().padding(bottom = 96.dp), contentAlignment = Alignment.BottomCenter) {
                BasicText(downloadNotice.lowercase(), Modifier.background(Ink.raised).padding(14.dp), style = pixel(13.sp, Ink.ink))
            }
        }
      }
    }
}

@Composable
private fun LibraryPage(tab: String, words: Boolean, onPlace: (String) -> Unit, open: (Page) -> Unit) {
    val albums by Library.albums.collectAsState()
    val songs by Library.songs.collectAsState()
    val read by Library.read.collectAsState()
    // the places' menu, dropped from the place's word (a narrow window's), folded by a place chosen
    var menu by remember { mutableStateOf(false) }
    LaunchedEffect(tab, words) { menu = false }
    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().padding(top = TOP + if (words) 16.dp else 40.dp)) {
        // the phone's layout (a narrow window, an upright screen): the place you're on as one big word, the rest dropped
        // down from it, as the phone's; find beside it. 2026-11-09: every place as words across the top took two or three
        // lines of an upright window before any music
        if (words) PlaceHead(tab, menu, { menu = !menu }) { open(Page.Find) }
        // beside the rail no name over the page: the rail's lit word says where you are (2026-10-29)
        if (words) Spacer(Modifier.height(14.dp))
        if (tab in setOf("albums", "artists", "songs")) NetworkShut(Modifier.padding(horizontal = SIDE).padding(bottom = 18.dp))
        // the songs page's songs: the library's and every YouTube song you have (your uploads, liked there, loved here, kept
        // on the computer), each from where it comes (SongsFrom); and what's kept offline, from anywhere
        val liked by TubeAccount.liked.collectAsState()
        val uploads by TubeAccount.uploads.collectAsState()
        val loved by Loved.tube.collectAsState()
        val kept by Offline.kept.collectAsState()
        val keptSongs = remember(kept, songs) { Offline.songs() }
        val pool = remember(songs, uploads, liked, loved, keptSongs) {
            val have = songs.mapTo(HashSet()) { it.id }
            (songs + (uploads + liked + loved + keptSongs.filter { it.tube }).filter { it.id !in have }.distinctBy { it.id }).sortedBy { Library.sortName(it.title) }
        }
        // the songs page with none of the library's: your uploads are your own music too, so it has songs (2026-11-17)
        val none = if (tab == "songs") pool.isEmpty() else songs.isEmpty()
        val counts = remember(pool, kept) {
            pool.groupingBy(SongsFrom::of).eachCount() + (pool.count { it.id in kept }.takeIf { it > 0 }?.let { mapOf("kept" to it) } ?: emptyMap())
        }
        // the albums page's sources, as the songs page's (a record is from where its songs are; the phone's since 2026-11-23)
        val recordCounts = remember(albums, kept) {
            albums.filter { it.songs.isNotEmpty() }.groupingBy { SongsFrom.of(it.songs.first()) }.eachCount() +
                (albums.count { a -> a.songs.any { it.id in kept } }.takeIf { it > 0 }?.let { mapOf("kept" to it) } ?: emptyMap())
        }
        // the genres your songs are in (each artist's Last.fm tags, Genres), most first; tagged as the page is opened
        val tagged by GenrePicks.tagged.collectAsState()
        LaunchedEffect(tab, pool.size) { if (tab == "songs" && pool.isNotEmpty()) GenrePicks.tag(pool.map { it.artist }) }
        val genres = remember(pool, tagged, tab) {
            if (tab != "songs") emptyList()
            else Genres.names.map { g -> g to pool.count { Genres.fits(it.artist, g) } }.filter { it.second > 0 }.sortedByDescending { it.second }
        }
        // the folders your files are in, each by itself (2026-11-12, a tester: "browse the songs within each directory
        // separately" to make a playlist of one), said from your music folder down, most first
        val folders = remember(pool, tab) {
            if (tab != "songs") emptyList()
            else pool.filter { it.path.isNotEmpty() && !it.server && !it.tube }.groupingBy { java.io.File(it.path).parent.orEmpty() }.eachCount()
                .entries.sortedBy { it.key.lowercase() }.map { it.key to it.value }
        }
        // one row (2026-11-12, it was two, the orders ten words across): the order in use, dropped down; the songs' sources
        // and genre after a hairline; then shuffle all, add music, and list or grid
        // narrow (under 1200 dp): the sources and genres drop to a row of their own below, not a column squeezed between find and the buttons
        if (!none && tab in setOf("albums", "artists", "songs")) androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
        val listing by SongsFrom.grid.collectAsState()
        // the sources and genre as drop-downs fit beside find even in the songs list's 1100 dp (2026-12-17, Bronson: two
        // rows of blocks looked messy); only a narrow window drops them to their own row
        val narrow = maxWidth < 1000.dp
        val filters = tab == "songs" && (counts.size > 1 || genres.isNotEmpty() || folders.size > 1)
        val recordFilters = tab == "albums" && recordCounts.size > 1
        Column {
        // the songs list reads across 1100 dp at most, so its buttons end where it does, not at the window's far edge
        Row(Modifier.then(if (tab == "songs" && !listing) Modifier.widthIn(max = 1100.dp + SIDE * 2) else Modifier).padding(horizontal = SIDE).padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            SortRow(tab, when (tab) { "albums" -> Sorts.RECORDS; "artists" -> Sorts.ARTISTS; else -> Sorts.SONGS })
            if (tab == "songs" || tab == "artists" || tab == "albums") {
                val q by LibFind.text.collectAsState()
                LaunchedEffect(tab) { LibFind.text.value = "" }
                Spacer(Modifier.width(8.dp))
                ListBar(q, { LibFind.text.value = it }, 0, 0, null, {}, bare = true)
            }
            if (filters && !narrow) {
                Spacer(Modifier.width(14.dp))
                FilterRow(counts, genres, folders, Modifier.weight(1f).padding(end = 20.dp))
            } else if (recordFilters && !narrow) {
                Spacer(Modifier.width(14.dp))
                RecordsFrom(recordCounts, Modifier.weight(1f).padding(end = 20.dp))
            } else Spacer(Modifier.weight(1f))
            // everything shuffled, at once, and music added from a folder, here where the music is (2026-11-11, a tester:
            // "importing songs shouldn't require users to navigate through the settings"; "add your songs, hit shuffle")
            // one folder chosen: that folder's songs shuffled beside it (2026-11-15, a tester: "more precise control")
            val inFolder by SongsFrom.folder.collectAsState()
            // its room kept while no folder's chosen, so choosing one doesn't push the row about (2026-11-17, a tester: the
            // whole row rearranged as it came)
            // (and only where there are folders to choose: with none, an invisible button's room pushed the filters together)
            if (tab == "songs" && folders.size > 1) Box(Modifier.alpha(if (inFolder.isNotEmpty()) 1f else 0f)) {
                Pill("Shuffle folder", Modifier.padding(end = 10.dp)) {
                    if (inFolder.isNotEmpty()) pool.filter { it.path.isNotEmpty() && java.io.File(it.path).parent == inFolder }.shuffled().takeIf { it.isNotEmpty() }?.let { Player.play(it) }
                }
            }
            Pill("Shuffle all", Modifier.padding(end = 10.dp), filled = true) { pool.shuffled().takeIf { it.isNotEmpty() }?.let { Player.play(it) } }
            Pill("Add music", Modifier.padding(end = 18.dp)) { chooseFolder { Library.add(it) } }
            // the songs as a list of words or a grid of covers (2026-11-10, Bronson: "a grid view, album blocks")
            if (tab == "songs") {
                val grid by SongsFrom.grid.collectAsState()
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Chip("list", !grid) { SongsFrom.view(false) }
                    Chip("grid", grid) { SongsFrom.view(true) }
                }
            }
        }
        if (narrow && filters) Box(Modifier.padding(horizontal = SIDE).padding(bottom = 10.dp)) { FilterRow(counts, genres, folders, Modifier.fillMaxWidth()) }
        else if (narrow && recordFilters) Box(Modifier.padding(horizontal = SIDE).padding(bottom = 10.dp)) { RecordsFrom(recordCounts, Modifier.fillMaxWidth()) }
        }
        }
        Spacer(Modifier.height(4.dp))
        if (read && none && tab in setOf("albums", "artists", "songs")) {
            Column(Modifier.padding(horizontal = SIDE)) {
                val syncing by Server.syncing.collectAsState()
                BasicText(if (syncing) "READING YOUR SERVER" else "NO MUSIC YET", style = headline(28.sp))
                Spacer(Modifier.height(8.dp))
                if (!syncing) {
                    BasicText("add a folder of your music, put songs in ${Library.said}, or sign in to your server", style = pixel(13.sp, Ink.mid))
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                        Pill("ADD MUSIC", filled = true) { chooseFolder { Library.add(it) } }
                        Pill("SIGN IN", off = true) { open(Page.Settings) }
                    }
                }
            }
            return@Column
        }
        // each tab in its own order (Sorting.kt): a to z, by year, lately, most, forgotten, this hour, by color, shuffled
        val chosen by Sorts.chosen.collectAsState()
        val seed by Order.seed.collectAsState()
        val heard by Listened.now.collectAsState()
        val colours by Colours.known.collectAsState()
        val ac = chosen["artists"] ?: Sorts.Chosen()
        val rc = chosen["albums"] ?: Sorts.Chosen()
        val sc = chosen["songs"] ?: Sorts.Chosen()
        val now = remember(chosen, heard) { System.currentTimeMillis() }
        val minute = remember(chosen, heard) { Listening.minuteOfWeek(now) }
        // the color order asks for the colors it doesn't know yet (worked out in the background, kept)
        LaunchedEffect(rc.sort, albums) { if (rc.sort == Sort.COLOUR) Colours.fill(albums) }
        // a new order starts at the top: each list made anew with it
        when (tab) {
            "albums" -> {
                val recordsFrom by SongsFrom.records.collectAsState()
                val records = remember(albums, rc, seed, heard, colours, recordsFrom, kept) {
                    val shown = if (recordsFrom == "all" || recordsFrom !in recordCounts) albums
                        else albums.filter { a -> if (recordsFrom == "kept") a.songs.any { it.id in kept } else a.songs.firstOrNull()?.let(SongsFrom::of) == recordsFrom }
                    // a to z by the record's own name (#43: the library's albums come by artist, and a-z kept that, the same as artist)
                    Sorts.order(if (rc.sort == Sort.AZ) shown.sortedWith(compareBy({ Library.sortName(it.title) }, { Library.sortName(it.artist) })) else shown, rc, seed, { it.id },
                        compareBy<Album>({ Library.sortName(it.artist) }, { it.year }, { Library.sortName(it.title) })) { a ->
                        when (rc.sort) {
                            // a timeline: the oldest first
                            Sort.YEAR -> a.year.takeIf { it > 0 }?.let { -it.toDouble() }
                            // newest in first: a file's own date, a server song's when the server took it in
                            Sort.ADDED -> a.songs.maxOf { it.modified }.takeIf { it > 0 }?.toDouble()
                            Sort.LATELY -> heard.lately("r:" + a.id)
                            Sort.COLOUR -> Colours.place(colours[a.id])
                            else -> null
                        }
                    }
                }
                key(rc, seed) { Records(records, open, sort = rc.sort) }
            }
            "artists" -> {
                val artists = remember(albums, songs, ac, seed, heard) {
                    Sorts.order(artistsOf(albums, songs), ac, seed, { it.name }) { a ->
                        val k = "a:" + a.name.lowercase()
                        when (ac.sort) { Sort.MOST -> heard.most(k); Sort.LATELY -> heard.lately(k); Sort.FORGOTTEN -> heard.forgotten(k, now); else -> null }
                    }
                }
                key(ac, seed) { Artists(artists, ac.sort, open) }
            }
            "radio" -> RadioTab()
            "podcasts" -> PodcastsTab(open)
            "listen" -> ListenPage(open)
            // ink weekly, ink radio and everything people picked: one place (explore was its own till 2026-10-29)
            "ink", "explore" -> ExplorePage(open)
            "lists" -> ListsPage(open)
            else -> {
                val from by SongsFrom.chosen.collectAsState()
                val genre by SongsFrom.genre.collectAsState()
                val folder by SongsFrom.folder.collectAsState()
                val every = remember(pool, from, genre, folder, kept, tagged, sc, seed, heard, minute) {
                    val shown = pool.filter { s ->
                        (from == "all" || from !in counts || (if (from == "kept") s.id in kept else SongsFrom.of(s) == from)) &&
                            (genre.isEmpty() || Genres.fits(s.artist, genre)) &&
                            (folder.isEmpty() || (s.path.isNotEmpty() && java.io.File(s.path).parent == folder))
                    }
                    Sorts.order(shown, sc, seed, { it.id },
                        compareBy<Song>({ Library.sortName(it.albumArtist.ifBlank { it.artist }) }, { it.year }, { Library.sortName(it.album) }, { it.disc }, { it.track })) { s ->
                        when (sc.sort) {
                            Sort.HOUR -> heard.hour(s.id, minute); Sort.LATELY -> heard.lately(s.id); Sort.MOST -> heard.most(s.id)
                            Sort.FORGOTTEN -> heard.forgotten(s.id, now)
                            // a timeline: the oldest first
                            Sort.YEAR -> s.year.takeIf { it > 0 }?.let { -it.toDouble() }
                            // newest in first: a file's own date, a server song's when the server took it in
                            Sort.ADDED -> s.modified.takeIf { it > 0 }?.toDouble()
                            Sort.LENGTH -> s.duration.takeIf { it > 0 }?.toDouble()
                            else -> null
                        }
                    }
                }
                val grid by SongsFrom.grid.collectAsState()
                key(sc, seed, grid) { if (grid) SongGrid(every) else Songs(every, sc.sort, open) }
            }
        }
    }
    if (words) PlaceMenu(tab, menu, Modifier.padding(top = TOP + 16.dp + PLACE_HEAD), { menu = false }, { menu = false; onPlace(it) }) { menu = false; open(it) }
    }
}

/** A narrow window's head: the place's word big, a pixel arrow down after it (its menu), find at the right. */
private val PLACE_HEAD = 64.dp

@Composable
private fun PlaceHead(tab: String, menu: Boolean, onMenu: () -> Unit, onFind: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(PLACE_HEAD).padding(horizontal = SIDE), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.clickable(remember { MutableInteractionSource() }, indication = null, onClick = felt(then = onMenu)), verticalAlignment = Alignment.CenterVertically) {
            BasicText(tab.uppercase(), style = headline(44.sp))
            Spacer(Modifier.width(12.dp))
            // down while folded, up while it's dropped
            Pixel(if (menu) PLACES_UP else PLACES_DOWN, "places", Ink.mid, cell = 3.dp, onClick = onMenu)
        }
        Spacer(Modifier.weight(1f))
        Pixel(SEARCH, "find", Ink.mid, cell = 3.dp, onClick = onFind)
    }
}

private val PLACES_DOWN = listOf("#...#", ".#.#.", "..#..")
private val PLACES_UP = listOf("..#..", ".#.#.", "#...#")

/**
 * The places, dropped down under the word (the phone's): big, the one you're on lit, each arriving in turn; your year,
 * settings and made by ink after them. Black over the page, never a frosted panel; a click off the words, or esc, folds
 * it away.
 */
@Composable
private fun PlaceMenu(tab: String, shown: Boolean, modifier: Modifier, onFold: () -> Unit, onPlace: (String) -> Unit, open: (Page) -> Unit) {
    AnimatedVisibility(
        shown, modifier = modifier,
        enter = androidx.compose.animation.expandVertically(tween(Motion.ENTER, easing = Motion.expo), expandFrom = Alignment.Top) + fadeIn(tween(Motion.ENTER, easing = Motion.expo)),
        exit = androidx.compose.animation.shrinkVertically(tween(Motion.EXIT, easing = Motion.expo), shrinkTowards = Alignment.Top) + fadeOut(tween(Motion.EXIT, easing = Motion.expo)),
    ) {
        // the keys to it while it's down: esc folds it
        val focus = remember { androidx.compose.ui.focus.FocusRequester() }
        LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
        Column(
            Modifier.fillMaxSize().background(Ink.black)
                .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onFold)
                .focusRequester(focus).focusable()
                .onKeyEvent { k -> if (k.type == KeyEventType.KeyDown && k.key == Key.Escape) { onFold(); true } else false }
                .padding(start = SIDE, end = SIDE, top = 8.dp),
        ) {
            Places.shown().forEachIndexed { i, t ->
                MenuPlace(i, shown) { Word(t.uppercase(), headline(40.sp, if (t == tab) Ink.ink else Ink.mid), touch = 4.dp) { onPlace(t) } }
            }
            Spacer(Modifier.height(24.dp))
            MenuPlace(PLACES.size, shown) { Word("your year", pixel(14.sp, Ink.mid), touch = 8.dp) { open(Page.Year) } }
            MenuPlace(PLACES.size + 1, shown) { Word("settings", pixel(14.sp, Ink.mid), touch = 8.dp) { open(Page.Settings) } }
            // made by ink, its heart (the rail's, which a narrow window hasn't): the quiet funnel
            MenuPlace(PLACES.size + 2, shown) {
                Row(Modifier.padding(top = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                    BasicText("made by ", style = pixel(12.sp, Ink.dim))
                    Word("ink", pixel(12.sp, Ink.mid)) { browse("https://play.google.com/store/apps/details?id=app.ink.launcher") }
                    Spacer(Modifier.width(6.dp))
                    InkHeart(Ink.dim)
                }
            }
        }
    }
}

/**
 * A word of the places' menu, arriving after the one before it, rising as it fades in: ink's own arrive, 50 ms apart
 * and 20 dp, as the phone's (2026-11-10; it was half that here).
 */
@Composable
private fun MenuPlace(place: Int, shown: Boolean, content: @Composable () -> Unit) {
    val a = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(shown) {
        // all at once (one after another till 2026-11-11: the last place came long after the first)
        if (shown) { a.snapTo(0f); a.animateTo(1f, tween(Motion.ENTER, easing = Motion.expo)) }
    }
    Box(Modifier.graphicsLayer { alpha = a.value; translationY = (1f - a.value) * Motion.drift.toPx() }) { content() }
}

@Composable
private fun Records(all: List<Album>, open: (Page) -> Unit, header: (@Composable () -> Unit)? = null, sort: Sort? = null) {
    val grid = pageGrid()
    // the albums tab's find is in its bar (LibFind); a letter over each run in a to z or by artist (2026-12-07)
    val find by LibFind.text.collectAsState()
    val albums = remember(all, find, sort) { if (sort == null || find.isBlank()) all else all.filter { a -> find.trim().split(' ').all { "${a.title} ${a.artist}".contains(it, true) } } }
    fun letter(a: Album) = if (sort == Sort.YEAR) (a.year.takeIf { it > 0 }?.toString() ?: "no year")
        else Library.sortName(if (sort == Sort.ARTIST) a.artist else a.title).firstOrNull()?.uppercaseChar()?.let { if (it.isLetter()) it.toString() else "#" } ?: "#"
    // a letter over each run in a to z or by artist, a year over each in the year order; each heading keyed by where its
    // run starts (#36: keyed by its letter, a letter met twice, as a to z by artist made it, crashed the grid on a scroll)
    val letters = sort == Sort.AZ || sort == Sort.ARTIST || sort == Sort.YEAR
    LazyVerticalGrid(
        GridCells.Adaptive(176.dp), Modifier.fillMaxSize().feather(grid), grid,
        contentPadding = PaddingValues(start = SIDE, end = SIDE, top = 6.dp, bottom = PLAYER_ROOM),
        horizontalArrangement = Arrangement.spacedBy(20.dp), verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        if (header != null) item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) { header() }
        albums.forEachIndexed { i, a ->
            if (letters && (i == 0 || letter(albums[i - 1]) != letter(a))) item(key = "heading:$i", span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                BasicText(letter(a), style = headline(18.sp, Ink.mid), modifier = Modifier.padding(top = if (i == 0) 0.dp else 12.dp))
            }
            item(key = a.id) { RecordTile(a, Modifier) { open(Page.Record(a.id)) } }
        }
    }
}

/** An artist, with how much of theirs is here. */
data class ArtistEntry(val name: String, val records: Int, val songs: Int)

fun artistsOf(albums: List<Album>, songs: List<Song>): List<ArtistEntry> {
    val records = albums.groupingBy { it.artist }.eachCount()
    return songs.groupBy { it.albumArtist }.map { (name, s) -> ArtistEntry(name, records[name] ?: 0, s.size) }
        .sortedBy { Library.sortName(it.name) }
}

@Composable
private fun Artists(all: List<ArtistEntry>, sort: Sort, open: (Page) -> Unit) {
    // a grid of faces, as the records are (2026-10-29: one thin list down a wide page)
    // each artist's own records' covers, from the songs (a few records each, so one without art isn't all there is):
    // what's in the files when no photo of them comes (2026-11-12, a tester: tiles stayed empty when the search failed)
    val songs by Library.songs.collectAsState()
    val covers = remember(songs) { songs.groupBy { it.albumArtist }.mapValues { (_, l) -> l.distinctBy { it.albumId }.take(3) } }
    val find by LibFind.text.collectAsState()
    val artists = remember(all, find) { if (find.isBlank()) all else all.filter { a -> find.trim().split(' ').all { a.name.contains(it, true) } } }
    // a letter over each run in a to z (2026-12-07)
    val letters = sort == Sort.AZ
    fun letter(a: ArtistEntry) = Library.sortName(a.name).firstOrNull()?.uppercaseChar()?.let { if (it.isLetter()) it.toString() else "#" } ?: "#"
    val grid = pageGrid()
    LazyVerticalGrid(
        GridCells.Adaptive(176.dp), Modifier.fillMaxSize().feather(grid), grid,
        contentPadding = PaddingValues(start = SIDE, end = SIDE, top = 6.dp, bottom = PLAYER_ROOM),
        horizontalArrangement = Arrangement.spacedBy(20.dp), verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        artists.forEachIndexed { i, a ->
            if (letters && (i == 0 || letter(artists[i - 1]) != letter(a))) item(key = "heading:$i", span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                BasicText(letter(a), style = headline(18.sp, Ink.mid), modifier = Modifier.padding(top = if (i == 0) 0.dp else 12.dp))
            }
            item(key = a.name) {
                ArtistTile(a, covers[a.name].orEmpty(), onPlay = {
                    val n = a.name.lowercase()
                    Library.songs.value.filter { it.albumArtist.lowercase() == n || it.artist.lowercase().substringBefore(",").trim() == n }
                        .takeIf { it.isNotEmpty() }?.let { Player.play(it) }
                }) { open(Page.Artist(a.name)) }
            }
        }
    }
    // the next three rows' pictures read ahead as it scrolls
    androidx.compose.runtime.LaunchedEffect(grid, artists) {
        androidx.compose.runtime.snapshotFlow { grid.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
            .collectLatest { last -> kotlinx.coroutines.delay(250); Artists.warmFaces(artists.drop(last + 1).take(18).map { it.name }) }
    }
}

/**
 * An artist as a tile: their square picture from YouTube Music (Artists.face: kept, else asked once it's been in sight
 * half a second, so a fast scroll asks for none; the next ones read ahead as the grid scrolls), developing in from
 * black. Their record only when no picture's drawn in a second and a half (none found, or one slow to come); one that
 * comes after develops in over the record, never through black (2026-11-18, as the phone's). Their name, how much of
 * theirs is here.
 */
@Composable
private fun ArtistTile(a: ArtistEntry, records: List<Song>, onPlay: () -> Unit, onClick: () -> Unit) {
    val hov = remember { MutableInteractionSource() }
    val over by hov.collectIsHoveredAsState()
    // a click opens them, a double click shuffles their songs here, a right click their options
    var menuAt by remember { mutableStateOf<androidx.compose.ui.geometry.Offset?>(null) }
    var photo by remember(a.name) { mutableStateOf(Artists.faceKnown(a.name)) }
    val pic = remember(photo) { photo?.let { faceSong(a.name, it, photo = true) } }
    // drawn yet: its picture read, not only its link known (a picture can take seconds to come)
    val drawn by androidx.compose.runtime.rememberUpdatedState(rememberCover(pic, 400) != null)
    var stand by remember(a.name) { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(a.name) { kotlinx.coroutines.delay(1_500); if (!drawn) stand = true }
    androidx.compose.runtime.LaunchedEffect(a.name) {
        if (photo != null) return@LaunchedEffect
        photo = Artists.face(a.name, ask = false)
        if (photo != null) return@LaunchedEffect
        kotlinx.coroutines.delay(500)
        photo = Artists.face(a.name)
        if (photo == null) stand = true
    }
    Column(Modifier.hoverable(hov).combinedClickable(remember { MutableInteractionSource() }, indication = null, onClick = felt(then = onClick),
        onDoubleClick = felt {
            val n = a.name.lowercase()
            Library.songs.value.filter { it.albumArtist.lowercase() == n || it.artist.lowercase().substringBefore(",").trim() == n }
                .shuffled().takeIf { it.isNotEmpty() }?.let { Player.play(it) }
        }).rightClick { menuAt = it }) {
        // inside what was clicked, so the menu opens from the click (beside it, from the grid's corner)
        menuAt?.let { ArtistMenu(a.name, it) { menuAt = null } }
        // under, the first of their records whose cover there is (the file's own art first, as every cover), once it's
        // stood in; none, their name on ink's sleeve; over it, their picture developing in
        val record by androidx.compose.runtime.produceState<Song?>(records.firstOrNull(), records) {
            for (t in records) if (Covers.of(t, 400) != null) { value = t; return@produceState }
        }
        Box(Modifier.fillMaxWidth().aspectRatio(1f)) {
            // no photo of them: their initial on a raised card, the same kind of tile for all (2026-12-07), not a record's cover
            if (stand || (photo == null && record == null)) Box(Modifier.fillMaxSize().soft().background(Ink.raised), contentAlignment = Alignment.Center) {
                BasicText(a.name.trim().firstOrNull { it.isLetterOrDigit() }?.uppercase() ?: "#", style = headline(72.sp, Ink.dim))
            }
            pic?.let { CoverOf(it, a.name, Modifier.fillMaxSize(), px = 400, nameless = true) }
            // hovered: a round play pill on the cover starts their songs without opening them
            androidx.compose.animation.AnimatedVisibility(over, Modifier.align(Alignment.BottomEnd).padding(10.dp),
                enter = androidx.compose.animation.fadeIn(tween(Motion.ENTER, easing = Motion.expo)), exit = androidx.compose.animation.fadeOut(tween(Motion.EXIT))) {
                Box(Modifier.size(40.dp).clip(Ink.shape(50)).background(Ink.ink)
                    .clickable(remember { MutableInteractionSource() }, indication = null, onClick = felt(then = onPlay)), contentAlignment = Alignment.Center) {
                    Sprite(PLAY, Ink.black, 1.5.dp)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        UnderCover(a.name, listOfNotNull(a.records.takeIf { it > 0 }?.let { "$it ${if (it == 1) "record" else "records"}" },
            "${a.songs} ${if (a.songs == 1) "song" else "songs"}").joinToString("  ·  "), aligned = true)
    }
}

@Composable
fun ArtistRow(a: ArtistEntry, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(remember { MutableInteractionSource() }, indication = null, onClick = felt(then = onClick)).padding(vertical = 9.dp)) {
        BasicText(a.name.uppercase(), style = headline(22.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
        BasicText(
            // none of theirs here: one YouTube Music has (find)
            if (a.records == 0 && a.songs == 0) "on youtube music"
            else listOfNotNull(a.records.takeIf { it > 0 }?.let { "$it ${if (it == 1) "record" else "records"}" }, "${a.songs} ${if (a.songs == 1) "song" else "songs"}").joinToString("   "),
            style = pixel(12.sp, Ink.mid),
        )
    }
}

/** The songs as a grid of their records' covers, the records' own sizes; the one playing lit under it; a click plays from there. */
@Composable
private fun SongGrid(songs: List<Song>) {
    val grid = pageGrid("songs")
    LaunchedEffect(songs) { GoToPlaying.asked.collect { id -> songs.indexOfFirst { it.id == id }.takeIf { it >= 0 }?.let { grid.animateScrollToItem(it) } } }
    val now by Player.now.collectAsState()
    LazyVerticalGrid(
        GridCells.Adaptive(176.dp), Modifier.fillMaxSize().feather(grid), grid,
        contentPadding = PaddingValues(start = SIDE, end = SIDE, top = 6.dp, bottom = PLAYER_ROOM),
        horizontalArrangement = Arrangement.spacedBy(20.dp), verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        itemsIndexed(songs, key = { _, s -> s.id }) { i, s ->
            // a click picks it, a double click plays from it, a right click its options: as a song's row (2026-11-11);
            // ctrl and shift pick as the list does (2026-11-15, a tester: "all these selection options disappear")
            var menuAt by remember { mutableStateOf<androidx.compose.ui.geometry.Offset?>(null) }
            val pickedNow by Picking.picked.collectAsState()
            val picking = pickedNow.isNotEmpty()
            val picked = picking && pickedNow.any { it.id == s.id }
            val song = rememberUpdatedState(s)
            val inOrder = rememberUpdatedState(songs)
            val handled = remember { longArrayOf(0L) }
            Column(Modifier.combinedClickable(remember { MutableInteractionSource() }, indication = null,
                onDoubleClick = felt { if (!picking) { Selected.choose(s.id) { Player.play(songs, i) }; Player.play(songs, i) } },
                onClick = felt {
                    if (System.currentTimeMillis() - handled[0] < 800) return@felt
                    if (picking) Picking.clear(); Picking.from(s); Selected.choose(s.id) { Player.play(songs, i) }
                }).rightClick { menuAt = it }
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val e = awaitPointerEvent()
                            if (e.type != androidx.compose.ui.input.pointer.PointerEventType.Press || !e.buttons.isPrimaryPressed) continue
                            val m = e.keyboardModifiers
                            if (m.isCtrlPressed || m.isMetaPressed) Picking.ctrl(song.value)
                            else if (m.isShiftPressed) Picking.shift(inOrder.value, song.value)
                            else continue
                            handled[0] = System.currentTimeMillis(); e.changes.forEach { it.consume() }
                        }
                    }
                }) {
                // the menu inside what was clicked, so it opens from there: beside it, it opened from the grid's corner
                // (2026-11-12, the click's place being the tile's own)
                menuAt?.let { SongMenu(s, null, null, it, playing = now?.song?.id == s.id) { menuAt = null } }
                Box {
                    CoverOf(s, s.album.ifEmpty { s.title }, Modifier.fillMaxWidth().aspectRatio(1f), px = 400)
                    // picking: the list's square, on the cover's corner, filled once it's picked
                    if (picking) Box(Modifier.padding(8.dp).size(14.dp).clip(androidx.compose.foundation.shape.CircleShape).background(if (picked) Ink.ink else Ink.black.copy(alpha = .6f)).border(1.dp, if (picked) Ink.ink else Ink.mid, androidx.compose.foundation.shape.CircleShape))
                }
                Spacer(Modifier.height(8.dp))
                BasicText(s.title.uppercase(), style = headline(14.sp, if (now?.song?.id == s.id || Selected.id == s.id || picked) Ink.ink else Ink.ink.copy(alpha = .9f)), maxLines = 2, overflow = TextOverflow.Ellipsis)
                BasicText(s.artist.lowercase(), style = pixel(12.sp, Ink.mid), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun Songs(all: List<Song>, sort: Sort, open: (Page) -> Unit) {
    val list = pageList()
    // find pinned over the table, as the playlists' is (2026-12-07); the table's own head under it
    val find by LibFind.text.collectAsState()
    val songs = remember(all, find) { if (find.isBlank()) all else all.filter { s -> find.trim().split(' ').all { w -> "${s.title} ${s.artist} ${s.album}".contains(w, true) } } }
    // "go to it" (the now column's title clicked): the song playing scrolled to, near the top
    LaunchedEffect(songs) { GoToPlaying.asked.collect { id -> songs.indexOfFirst { it.id == id }.takeIf { it >= 0 }?.let { list.animateScrollToItem((it - 2).coerceAtLeast(0)) } } }
    // a letter over each run when it's in a to z order (a long list is found by its letters)
    val letters = sort == Sort.AZ || sort == Sort.ARTIST
    fun letter(s: Song): String = Library.sortName(if (sort == Sort.ARTIST) s.albumArtist.ifBlank { s.artist } else s.title).firstOrNull()?.uppercaseChar()?.let { if (it.isLetter()) it.toString() else "#" } ?: "#"
    BoxWithConstraints(Modifier.fillMaxSize()) {
    LazyColumn(Modifier.fillMaxSize().feather(list, topSize = 0.dp), list, contentPadding = PaddingValues(start = SIDE, end = SIDE, top = 6.dp, bottom = PLAYER_ROOM)) { cascading {
        @OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
        stickyHeader(key = "head") {
            Column(Modifier.blackBleed()) {
                if (songs.isNotEmpty()) TableHead()
            }
        }
        songs.forEachIndexed { i, s ->
            if (letters && (i == 0 || letter(songs[i - 1]) != letter(s))) item(key = "heading:$i") {
                Box(Modifier.widthIn(max = 1100.dp).fillMaxWidth().padding(top = if (i == 0) 6.dp else 22.dp, bottom = 4.dp)) { BasicText(letter(s), style = headline(18.sp, Ink.mid)) }
            }
            item(key = s.id) { SongRow(s, said = "${s.artist}  ·  ${s.album}".lowercase(), open = open, table = true, order = songs) { Player.play(songs, i) } }
        }
    }}
    // where the table stops short on a wide window: what's being browsed, at a glance (2026-12-07)
    if (maxWidth > SIDE + 1100.dp + 32.dp + 240.dp + SIDE) Column(Modifier.align(Alignment.TopStart).padding(top = 64.dp, start = SIDE + 1100.dp + 32.dp).width(240.dp).card(28.dp).padding(20.dp)) {
        BasicText("In view", style = headline(15.sp))
        Spacer(Modifier.height(12.dp))
        BasicText(withDots("${songs.size}", 56.sp), style = pixel(56.sp))
        BasicText(if (songs.size == 1) "song" else "songs", style = pixel(12.sp, Ink.mid))
        Spacer(Modifier.height(12.dp))
        val secs = songs.sumOf { it.duration } / 1000
        val total = if (secs >= 86400) "${secs / 86400}d ${secs % 86400 / 3600}h" else if (secs >= 3600) "${secs / 3600}h ${secs % 3600 / 60}m" else clock(secs * 1000)
        BasicText(withDots(total, 13.sp), style = pixel(13.sp))
        BasicText("of music", style = pixel(12.sp, Ink.dim))
        val lossless = songs.count { it.format.lowercase() in setOf("flac", "alac", "wav") }
        if (lossless > 0) { Spacer(Modifier.height(12.dp)); BasicText(withDots("$lossless lossless", 13.sp), style = pixel(13.sp)) }
    }
    }
}

/** A song as words: its title, and under it who and where; lit while it plays. A click plays it, in its list. */
@Composable
fun SongRow(
    s: Song, number: String? = null, said: String? = null, open: ((Page) -> Unit)? = null,
    lit: Boolean? = null, dim: Boolean = false, onRemove: (() -> Unit)? = null, cover: Boolean = false,
    glow: Color? = null, table: Boolean = false, order: List<Song>? = null, onRemoveMany: ((List<Song>) -> Unit)? = null, onClick: () -> Unit,
) {
    val now by Player.now.collectAsState()
    val on = lit ?: (now?.song?.id == s.id)
    var options by remember { mutableStateOf(false) }
    // where the right click was, in the row: the menu opens from there
    var clickAt by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    val src = remember { MutableInteractionSource() }
    val over by src.collectIsHoveredAsState()
    // songs being picked (ctrl or cmd and a click, or a menu's "pick more"): a click picks this one or lets it go
    val pickedNow by Picking.picked.collectAsState()
    val picking = pickedNow.isNotEmpty()
    val picked = picking && pickedNow.any { it.id == s.id }
    // a click selects it (lit), a double-click plays it, as the computer's players do (Spotify's, Apple Music's): a stray
    // click had played a song (2026-11-10, a Reddit report); the ▶ on hover, or enter, plays the selected one at once
    val selected = Selected.id == s.id
    val song = rememberUpdatedState(s)
    val inOrder = rememberUpdatedState(order)
    val handled = remember { longArrayOf(0L) }   // when a ctrl or shift click was last taken
    val color = (if (on || options || picked || selected) Ink.ink else if (dim) Ink.dim else Ink.mid).let { if (over) brighter(it) else it }
    // a table reads across about 1100 dp at most: wider, artist and album drift far from their song (the half-width look, kept)
    Column(Modifier.then(if (table) Modifier.widthIn(max = 1100.dp) else Modifier).fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().hoverable(src).combinedClickable(src, indication = null,
                onDoubleClick = felt { options = false; if (!picking) { Selected.choose(s.id, onClick); onClick() } },
                // a click selects this one alone (what was picked let go), as a file list does (2026-11-12, a tester)
                onClick = felt { options = false
                    // a ctrl or shift click is the picking's below; its release isn't a plain click too
                    if (System.currentTimeMillis() - handled[0] < 800) return@felt
                    if (picking) Picking.clear(); Picking.from(s); Selected.choose(s.id, onClick) })
                // a right click (the phone's hold): its options in a menu where it was clicked
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val e = awaitPointerEvent()
                            if (e.type == androidx.compose.ui.input.pointer.PointerEventType.Press && e.buttons.isSecondaryPressed) {
                                clickAt = e.changes.first().position
                                options = true; e.changes.forEach { it.consume() }
                            }
                            // ctrl (cmd on a Mac) and a click: this one picked or let go; shift and a click: every song from the
                            // last clicked to this one picked (in this list's order), as a file list does
                            // (read as they are now: this block is set up once, with the row's first song, list and picking;
                            // the picking as first drawn, none, had a ctrl-click after a shift-click let the first song go)
                            else if (e.type == androidx.compose.ui.input.pointer.PointerEventType.Press && e.buttons.isPrimaryPressed &&
                                (e.keyboardModifiers.isCtrlPressed || e.keyboardModifiers.isMetaPressed)) {
                                Picking.ctrl(song.value); handled[0] = System.currentTimeMillis(); e.changes.forEach { it.consume() }
                            }
                            else if (e.type == androidx.compose.ui.input.pointer.PointerEventType.Press && e.buttons.isPrimaryPressed &&
                                e.keyboardModifiers.isShiftPressed && inOrder.value != null) {
                                Picking.shift(inOrder.value!!, song.value); handled[0] = System.currentTimeMillis(); e.changes.forEach { it.consume() }
                            }
                        }
                    }
                }
                // the song playing on a raised pill reaching 10 dp past the row's sides, its words kept in their place (the soft look)
                // the song playing: a rounded pill reaching 10 dp past the row's sides, its cover's colour washed into it (2026-12-07:
                // the grey slab with a sliver of a bar beside it looked unfinished); the mouse over a table row, a step up
                .drawBehind {
                    val at = androidx.compose.ui.geometry.Offset(-10.dp.toPx(), 0f)
                    val to = androidx.compose.ui.geometry.Size(size.width + 20.dp.toPx(), size.height)
                    // square in the original look (2026-12-15, Bronson: the player's page in original ink)
                    val r = androidx.compose.ui.geometry.CornerRadius(if (Ink.square) 0f else 18.dp.toPx())
                    // no fill (a grey cover's wash read as a slab over the player's blurred backdrop): a faint tint and a hairline
                    if (now?.song?.id == s.id) {
                        drawRoundRect(Ink.ink.copy(alpha = .05f), at, to, r)
                        drawRoundRect(Ink.ink.copy(alpha = .30f), at, to, r, style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
                    }
                    else if (table && over) drawRoundRect(Ink.raised, at, to, r)
                }
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // picking: a square before it, filled once it's picked
            if (picking) { Box(Modifier.size(12.dp).clip(androidx.compose.foundation.shape.CircleShape).then(if (picked) Modifier.background(Ink.ink) else Modifier.border(1.dp, Ink.mid, androidx.compose.foundation.shape.CircleShape))); Spacer(Modifier.width(14.dp)) }
            // its record's cover beside it, small and square (a list's covers word)
            if (cover || table) { CoverOf(s, s.album.ifEmpty { s.title }, Modifier.size(if (table) 38.dp else 44.dp).soft(), px = 160); Spacer(Modifier.width(14.dp)) }
            // under the mouse, a ▶ where its number is (or, with none, where its length is): one click plays
            val play = over && !picking
            if (number != null) Box(Modifier.width(36.dp)) {
                if (play) PlayNow(onClick) else BasicText(number, style = pixel(12.sp, color))
            }
            Column(Modifier.weight(1f)) {
                // the song playing, its name the progress line, filling from the left in its cover's colour as it plays
                // (the queue's, 2026-11-09; a wash behind the row was tried first, too much of a box). Every list's since
                // 2026-11-10 (a Reddit report: the song playing was easy to lose in a record's tracklist, lit alone)
                val playingHere = now?.song?.id == s.id && (now?.duration ?: 0) > 0
                val tint = glow ?: if (playingHere) rememberCover(now?.song, 300)?.accent else null
                if (table) BasicText(s.title, style = pixel(15.sp, color), maxLines = 1, overflow = TextOverflow.Ellipsis)
                else if (on && tint != null && playingHere) PlayingTitle(s.title.uppercase(), color, tint)
                else BasicText(s.title.uppercase(), style = headline(17.sp, color), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (said != null && !table) BasicText(said, style = pixel(12.sp, if (dim) Ink.dim else Ink.mid), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            // the table's artist and album columns (Song, Artist, Album, Time)
            if (table) {
                val artistGo = open?.takeIf { !s.station && !s.episode }
                Box(Modifier.weight(.7f).padding(end = 12.dp)) {
                    if (artistGo != null) Word(s.artist, pixel(13.sp, if (dim) Ink.dim else Ink.mid)) { artistGo(Page.Artist(s.albumArtist.ifBlank { s.artist.substringBefore(", ") })) }
                    else BasicText(s.artist, style = pixel(13.sp, Ink.mid), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Row(Modifier.weight(.6f).padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    BasicText(s.album, style = pixel(13.sp, Ink.dim), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    // lossless: a small dot after the record (the file is exact; hi-res, the dot lit)
                    if (s.format.lowercase() in setOf("flac", "alac", "wav")) Box(Modifier.padding(start = 8.dp).size(5.dp).background(if (s.bits > 16) Ink.ink else Ink.mid, androidx.compose.foundation.shape.CircleShape))
                }
            }
            // a length not known (YouTube's top songs come without one): none said
            if (number == null && play) Box(Modifier.padding(start = 16.dp).widthIn(min = TIME_COLUMN), contentAlignment = Alignment.CenterEnd) { PlayNow(onClick) }
            // the song playing: bars rising and falling where its time is (still while paused)
            else if (now?.song?.id == s.id) Box(Modifier.padding(start = 16.dp).widthIn(min = TIME_COLUMN), contentAlignment = Alignment.CenterEnd) { PlayingBars(now?.playing == true) }
            else if (s.duration > 0) BasicText(clock(s.duration), style = pixel(12.sp, if (dim) Ink.dim else Ink.mid),
                maxLines = 1, softWrap = false, modifier = Modifier.padding(start = 16.dp).widthIn(min = TIME_COLUMN))
            // no length: the column kept, so the next one's words stay in line (a queue's song without one sat shifted)
            else if (table) Box(Modifier.padding(start = 16.dp).width(TIME_COLUMN))
        }
        // its options, in a menu where it was clicked (2026-11-09: they were a row of nine words under the song, too
        // much to read, wrapping in narrow places and pushing the list down)
        // one of several picked: the menu's for all of them (2026-11-24, a tester: a right click did the one clicked only)
        if (options) SongMenu(s, open, onRemove, clickAt, playing = on,
            many = pickedNow.takeIf { picked && it.size > 1 }.orEmpty(), onRemoveMany = onRemoveMany) { options = false }
    }
}

/** The song selected (one click on a row), and what plays it: enter plays it ([SongRow]). */
object Selected {
    var id by mutableStateOf<String?>(null)
    @Volatile var play: (() -> Unit)? = null
    fun choose(song: String, plays: () -> Unit) { id = song; play = plays }
}

/** A row's ▶ under the mouse: ink, small, a click plays the song at once. */
@Composable
private fun PlayNow(onClick: () -> Unit) {
    Box(Modifier.size(20.dp).pointerHoverIcon(androidx.compose.ui.input.pointer.PointerIcon.Hand)
        .clickable(remember { MutableInteractionSource() }, indication = null, onClick = felt(then = onClick)),
        contentAlignment = Alignment.CenterStart) { Sprite(PLAY, Ink.ink, 1.5.dp) }
}

/** Words on the clipboard, to paste anywhere. */
fun copyText(text: String) {
    runCatching { java.awt.Toolkit.getDefaultToolkit().systemClipboard.setContents(java.awt.datatransfer.StringSelection(text), null) }
}

/**
 * A song's options, a menu at the right click: on black, a hairline round it, the words one under another in three
 * kinds (what plays, what's kept, where to go; remove last and dim). It rises a little out of the click as it fades in,
 * its words following one after another; away by a click anywhere else, esc, or a word chosen. Kept inside the window.
 */
@Composable
internal fun SongMenu(s: Song, open: ((Page) -> Unit)?, onRemove: (() -> Unit)?, at: androidx.compose.ui.geometry.Offset, playing: Boolean,
                      many: List<Song> = emptyList(), onRemoveMany: ((List<Song>) -> Unit)? = null, onClose: () -> Unit) {
    val shown = remember { androidx.compose.animation.core.MutableTransitionState(false).apply { targetState = true } }
    // the close plays out (a fade) before the menu goes; what was chosen is done as it starts
    fun close(then: () -> Unit = {}) { then(); shown.targetState = false }
    LaunchedEffect(shown.currentState, shown.isIdle) { if (shown.isIdle && !shown.currentState) onClose() }
    val loved by Loved.ids.collectAsState()
    val kept by Offline.kept.collectAsState()
    // `playing`, the row lit as the one playing (a queue's own row, not every copy of the song in it): "play next" and
    // "add to queue" say nothing about it, so they're not there
    val go = open ?: Nav::open
    // copy link: its words say how it's going, and the menu stays till it's on the clipboard (a short link takes a
    // moment: Apple's and Deezer's ids found)
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var copying by remember { mutableStateOf<String?>(null) }
    val file = remember(s.id) { SongLink.file(s) }
    // songs picked, the one clicked among them: what the bar along the foot does (PickBar), here too, the picking let go after
    val group = many.size > 1
    val groups = if (group) listOf(
        listOf(
            "play them" to { Player.play(many, 0); Picking.clear() },
            "play next" to { many.reversed().forEach { Player.playNext(it) }; Picking.clear() },
            "add to queue" to { many.forEach { Player.add(it) }; Picking.clear() },
        ),
        listOfNotNull(
            if (many.all { it.id in loved }) "unlove" to { many.forEach { Loved.toggle(it) }; Picking.clear() }
            else ("love" to { many.filter { it.id !in loved }.forEach { Loved.toggle(it) }; Picking.clear() }).takeIf { many.any { !it.station && !it.episode } },
            ("add to a playlist" to { go(Page.AddToMany(many)) }).takeIf { many.any { canAddToList(it) } },
            many.filter { Offline.keepable(it) }.takeIf { it.isNotEmpty() }?.let { keep ->
                if (keep.all { it.id in kept }) "not offline" to { Offline.remove(keep.map { it.id }); Picking.clear() }
                else "keep offline" to { Offline.keep(keep.filter { it.id !in kept }); Picking.clear() }
            },
            "copy titles" to { copyText(many.joinToString("\n") { listOf(it.artist.substringBefore(", "), it.title).filter { t -> t.isNotBlank() }.joinToString(" - ") }); Picking.clear() },
        ),
        listOfNotNull(
            ("block songs" to { many.filter { it.tube && !it.station && !it.episode }.forEach { Blocked.blockSong(it) }; Picking.clear() })
                .takeIf { many.any { it.tube && !it.station && !it.episode } },
        ),
    ).filter { it.isNotEmpty() } else listOf(
        listOfNotNull(
            // this one picked, and then any others clicked: all of them at once from the bar along the foot (PickBar)
            ("play next" to { Player.playNext(s) }).takeIf { !playing },
            ("add to queue" to { Player.add(s) }).takeIf { !playing },
            // similar: this song, then more like it as the queue runs out, from where settings say (sound, similar
            // songs); it was two here, online and your files, which also changed that setting unseen (2026-11-12)
            ("play similar" to { Player.radioFrom(s) }).takeIf { !s.station && !s.episode },
        ),
        listOfNotNull(
            ((if (s.id in loved) "unlove" else "love") to { Loved.toggle(s) }).takeIf { !s.station && !s.episode },
            // into one of your playlists (the server's, YouTube Music's)
            ("add to a playlist" to { go(Page.AddTo(s)) }).takeIf { canAddToList(s) },
            // the song playing: the whole of up next kept as a list of yours (moved here from up next's own row,
            // 2026-11-12, Bronson: "maybe not displayed on the player it should be in a menu")
            ("save up next as a list" to { saveUpNext() }).takeIf { playing && Player.queue.value.size > 1 },
            // kept on the computer, to play with no signal (your server's, YouTube's)
            ("download FLAC" to { DownloadSong.save(s) }).takeIf { Extensions.asks(s) },
            (if (s.id in kept) "not offline" to { Offline.remove(listOf(s.id)) } else "keep offline" to { Offline.keep(listOf(s)) }).takeIf { Offline.keepable(s) },
        ),
        listOfNotNull(
            // an episode's show where a song's record and artist are
            Pods.page(s)?.let { p -> "show" to { go(p) } }?.takeIf { open != null && s.episode },
            ("record" to { go(Page.Record(s.albumId, s)) }).takeIf { open != null && s.album.isNotEmpty() && !s.episode },
            ("artist" to { go(Page.Artist(s.albumArtist)) }).takeIf { open != null && !s.episode },
            // its words found or typed by hand (WordsPage)
            ("lyrics" to { go(Page.Words(s.title, s.artist)) }).takeIf { !s.station && !s.episode },
            // the wrong YouTube song playing for it: the right one's link pasted (Versions, the phone's)
            ("youtube version" to { go(Page.Version(s)) }).takeIf { s.tube && !s.station && !s.episode },
            // a file of yours: shown where it is (Explorer, the Finder)
            file?.let { f -> (if (Home.mac) "show in finder" else "show in folder") to { SongLink.reveal(f) } },
            // its name to paste anywhere, a search or a message (2026-11-12, a tester)
            ("copy title" to { copyText(listOf(s.artist.substringBefore(", "), s.title).filter { it.isNotBlank() }.joinToString(" - ")) }).takeIf { s.title.isNotBlank() },
        ),
        // never suggested again (Blocked), last (2026-11-15, a tester: "block artist", "block track", at the menu's foot)
        listOfNotNull(
            ("block artist" to { Blocked.blockArtist(s.artist) }).takeIf { s.tube && !s.station && !s.episode && s.artist.isNotBlank() && s.artist != "unknown" },
            ("block song" to { Blocked.blockSong(s) }).takeIf { s.tube && !s.station && !s.episode },
        ),
    ).filter { it.isNotEmpty() }
    // copy link, after the keeping kind (its own kind where that's empty): a song with a link (not a station's, an episode's)
    val share = (copying ?: "copy link").takeIf { !group && SongLink.long(s) != null }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val gap = with(density) { 6.dp.roundToPx() }
    androidx.compose.ui.window.Popup(
        popupPositionProvider = object : androidx.compose.ui.window.PopupPositionProvider {
            override fun calculatePosition(anchorBounds: androidx.compose.ui.unit.IntRect, windowSize: androidx.compose.ui.unit.IntSize,
                layoutDirection: androidx.compose.ui.unit.LayoutDirection, popupContentSize: androidx.compose.ui.unit.IntSize): androidx.compose.ui.unit.IntOffset {
                val x = anchorBounds.left + at.x.toInt() + gap
                val y = anchorBounds.top + at.y.toInt() + gap
                // kept inside the window: up from the click where it would go past the foot, left where past the side
                val fx = if (x + popupContentSize.width > windowSize.width - gap) (x - popupContentSize.width - gap * 2) else x
                val fy = if (y + popupContentSize.height > windowSize.height - gap) (y - popupContentSize.height - gap * 2) else y
                return androidx.compose.ui.unit.IntOffset(fx.coerceAtLeast(gap), fy.coerceAtLeast(gap))
            }
        },
        onDismissRequest = { close() },
        properties = androidx.compose.ui.window.PopupProperties(focusable = true),
        onKeyEvent = { k -> if (k.type == KeyEventType.KeyDown && k.key == Key.Escape) { close(); true } else false },
    ) {
        androidx.compose.animation.AnimatedVisibility(
            shown,
            enter = fadeIn(tween(Motion.ENTER, easing = Motion.expo)) + slideInVertically(tween(Motion.ENTER, easing = Motion.expo)) { -it / 14 } +
                androidx.compose.animation.scaleIn(tween(Motion.ENTER, easing = Motion.expo), initialScale = .96f, transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0f)),
            exit = fadeOut(tween(Motion.EXIT, easing = Motion.expo)),
        ) {
            // as wide as its longest word (a popup's given the whole window to fill), the hairlines across that
            Column(Modifier.width(androidx.compose.foundation.layout.IntrinsicSize.Max).widthIn(min = 180.dp)
                .clip(Ink.shape(18.dp)).background(Ink.high).border(1.dp, Ink.line, Ink.shape(18.dp)).padding(horizontal = 18.dp, vertical = 12.dp)) {
                // the song's cover colour (its progress line's), what a word lights in under the mouse
                val accent = rememberCover(s, 300)?.accent ?: Ink.ink
                var n = 0
                if (group) BasicText("${many.size} picked", style = pixel(12.sp, Ink.mid), modifier = Modifier.padding(bottom = 8.dp))
                groups.forEachIndexed { g, words ->
                    if (g > 0) Box(Modifier.padding(vertical = 8.dp).fillMaxWidth().height(1.dp).background(Ink.line))
                    words.forEach { (word, act) -> MenuWord(word, Ink.ink, accent, n++) { close(act) } }
                    // copy link at the end of what's kept and sent (the second kind)
                    if (share != null && words.any { it.first in setOf("love", "unlove", "add to a playlist", "keep offline", "not offline") }) {
                        MenuWord(share, if (copying == null) Ink.ink else Ink.mid, accent, n++) {
                            if (copying == null) scope.launch {
                                copying = "finding the link"
                                copying = if (SongLink.copy(s)) "link copied" else "no link found"
                                kotlinx.coroutines.delay(700)
                                close()
                            }
                        }
                    }
                }
                if (group) onRemoveMany?.let { out ->
                    Box(Modifier.padding(vertical = 8.dp).fillMaxWidth().height(1.dp).background(Ink.line))
                    MenuWord("remove ${many.size}", Ink.mid, accent, n) { close { out(many); Picking.clear() } }
                }
                else if (onRemove != null) {
                    Box(Modifier.padding(vertical = 8.dp).fillMaxWidth().height(1.dp).background(Ink.line))
                    MenuWord("remove", Ink.mid, accent, n) { close(onRemove) }
                }
            }
        }
    }
}

/**
 * The bar's "more": a menu as a song's right click is (black, a hairline round it, its words following one another),
 * rising out of the word, over it, the bar being at the window's foot. Away by a click anywhere else, esc, or a word
 * chosen. The last kind is dim (stop, as remove is in a song's).
 */
/** What each transition does, said where it's chosen: the bar's menu and settings. */
val TRANSITIONS = listOf(
    Crossfade.OFF to "each song plays to its very end, then the next starts: records as they were made",
    Crossfade.CROSSFADE to "the end of each song fades out under the start of the next, a few seconds of both",
    Crossfade.AUTOMIX to "as a dj would: their beats lined up, keys minded, a long or quiet ending let go early",
)

/**
 * The transition in use as a word in the bar ("no fades", "crossfade", "automix"), lit while it's other than off; a click
 * the next of the three, as the phone's player has it (2026-11-16, Bronson: no box, "it changes to the next option").
 * What each does is said in settings.
 */
@Composable
internal fun TransitionWord(modifier: Modifier = Modifier, size: androidx.compose.ui.unit.TextUnit = 14.sp) {
    val mode by Crossfade.mode.collectAsState()
    Box(modifier) {
        Word(if (mode == Crossfade.OFF) "no fades" else mode, pixel(size, if (mode != Crossfade.OFF) Ink.ink else Ink.mid), touch = 10.dp) {
            val modes = TRANSITIONS.map { it.first }
            Crossfade.set(modes[(modes.indexOf(mode) + 1) % modes.size])
        }
    }
}

/**
 * Preview as a word beside the transition (Preview): "preview off", or how long a taste of each song is, lit; a click the
 * next (off, 10 s, 20 s, 30 s), as the transition's word goes.
 */
@Composable
internal fun PreviewWord(modifier: Modifier = Modifier, size: androidx.compose.ui.unit.TextUnit = 14.sp) {
    val n by Preview.secs.collectAsState()
    Box(modifier) {
        Word(if (n == 0) "preview off" else "preview $n s", pixel(size, if (n > 0) Ink.ink else Ink.mid), touch = 10.dp) { Preview.next() }
    }
}

@Composable
private fun BarMenu(groups: List<List<Pair<String, () -> Unit>>>, accent: Color, onClose: () -> Unit) {
    val shown = remember { androidx.compose.animation.core.MutableTransitionState(false).apply { targetState = true } }
    fun close(then: () -> Unit = {}) { then(); shown.targetState = false }
    LaunchedEffect(shown.currentState, shown.isIdle) { if (shown.isIdle && !shown.currentState) onClose() }
    val gap = with(androidx.compose.ui.platform.LocalDensity.current) { 6.dp.roundToPx() }
    androidx.compose.ui.window.Popup(
        popupPositionProvider = object : androidx.compose.ui.window.PopupPositionProvider {
            override fun calculatePosition(anchorBounds: androidx.compose.ui.unit.IntRect, windowSize: androidx.compose.ui.unit.IntSize,
                layoutDirection: androidx.compose.ui.unit.LayoutDirection, popupContentSize: androidx.compose.ui.unit.IntSize): androidx.compose.ui.unit.IntOffset {
                // over the word, its right edge at the word's (kept inside the window)
                val x = (anchorBounds.right - popupContentSize.width).coerceIn(gap, (windowSize.width - popupContentSize.width - gap).coerceAtLeast(gap))
                val y = (anchorBounds.top - popupContentSize.height - gap).coerceAtLeast(gap)
                return androidx.compose.ui.unit.IntOffset(x, y)
            }
        },
        onDismissRequest = { close() },
        properties = androidx.compose.ui.window.PopupProperties(focusable = true),
        onKeyEvent = { k -> if (k.type == KeyEventType.KeyDown && k.key == Key.Escape) { close(); true } else false },
    ) {
        androidx.compose.animation.AnimatedVisibility(
            shown,
            enter = fadeIn(tween(Motion.ENTER, easing = Motion.expo)) + slideInVertically(tween(Motion.ENTER, easing = Motion.expo)) { it / 14 } +
                androidx.compose.animation.scaleIn(tween(Motion.ENTER, easing = Motion.expo), initialScale = .96f, transformOrigin = androidx.compose.ui.graphics.TransformOrigin(1f, 1f)),
            exit = fadeOut(tween(Motion.EXIT, easing = Motion.expo)),
        ) {
            Column(Modifier.width(androidx.compose.foundation.layout.IntrinsicSize.Max).widthIn(min = 160.dp)
                .clip(Ink.shape(18.dp)).background(Ink.high).border(1.dp, Ink.line, Ink.shape(18.dp)).padding(horizontal = 18.dp, vertical = 12.dp)) {
                var n = 0
                groups.forEachIndexed { g, words ->
                    if (g > 0) Box(Modifier.padding(vertical = 8.dp).fillMaxWidth().height(1.dp).background(Ink.line))
                    val last = g == groups.lastIndex && g > 0
                    words.forEach { (word, act) -> MenuWord(word, if (last) Ink.mid else Ink.ink, accent, n++) { close(act) } }
                }
            }
        }
    }
}

/**
 * A word in a menu, coming in after the one before it (ink's stagger). Under the mouse it takes on the song's cover
 * colour, gently (2026-11-09), and dims a moment while pressed.
 */
@Composable
internal fun MenuWord(word: String, color: Color, accent: Color, place: Int, onClick: () -> Unit) {
    val alpha = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(Unit) { kotlinx.coroutines.delay(Motion.STAGGER / 2L * place); alpha.animateTo(1f, tween(Motion.ENTER, easing = Motion.expo)) }
    val src = remember { MutableInteractionSource() }
    val over by src.collectIsHoveredAsState()
    val pressed by src.collectIsPressedAsState()
    val c by androidx.compose.animation.animateColorAsState(if (pressed) Ink.mid else if (over) accent else color,
        tween(Motion.ENTER, easing = Motion.expo), label = "menu word")
    BasicText(
        word, style = pixel(13.sp, c), maxLines = 1,
        modifier = Modifier.graphicsLayer { this.alpha = alpha.value; translationY = (1f - alpha.value) * 6.dp.toPx() }.fillMaxWidth()
            .hoverable(src).clickable(src, indication = null, onClick = felt(then = onClick)).padding(vertical = 6.dp, horizontal = 3.dp),
    )
}

/**
 * The playing song's name as its progress: the letters in `base`, and over them the same letters in the cover's colour
 * cut off where the song's at, moving on smoothly between the player's fifths of a second.
 */
@Composable
private fun PlayingTitle(title: String, base: Color, accent: Color) {
    val now by Player.now.collectAsState()
    val pos by Player.position.collectAsState()
    val len = now?.duration ?: 0L
    val playing = now?.playing == true
    // where the fill is, moved every frame from the last place the player said (2026-11-11: the player says it twice
    // a second, and each said restarted a short slide: it moved, stopped, moved, "smooth the effect out"); a place said
    // within a second and a half of where it's got to is taken as the same (never stepping back), more is a jump: a
    // fifth of a second's glide there
    var at by remember { mutableStateOf(pos.toDouble()) }
    LaunchedEffect(pos, playing, len) {
        if (len <= 0) return@LaunchedEffect
        if (kotlin.math.abs(pos - at) > 1_500) {
            val from = at; val to = pos.toDouble(); val t0 = withFrameMillis { it }
            while (true) {
                val f = withFrameMillis { t -> ((t - t0) / 200.0).coerceAtMost(1.0) }
                at = from + (to - from) * (1 - Math.pow(1 - f, 3.0))
                if (f >= 1.0) break
            }
        }
        if (!playing) return@LaunchedEffect
        var last = withFrameMillis { it }
        while (true) paced(20) { t -> at = (at + (t - last)).coerceAtMost(len.toDouble()); last = t }
    }
    val k = if (len > 0) (at / len).toFloat().coerceIn(0f, 1f) else 0f
    // a dark or deep colour (a pure blue) read badly over the black card: lifted toward white till it's about as bright as a mid grey
    val lit = accent.luminance().let { l -> if (l >= .5f) accent else androidx.compose.ui.graphics.lerp(accent, androidx.compose.ui.graphics.Color.White, (.5f - l) / (1f - l)) }
    val c by androidx.compose.animation.animateColorAsState(lit, tween(Motion.ENTER * 2, easing = Motion.expo), label = "fill")
    Box {
        BasicText(title, style = headline(17.sp, base), maxLines = 1, overflow = TextOverflow.Ellipsis)
        BasicText(title, style = headline(17.sp, c), maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.drawWithContent { clipRect(right = size.width * k) { this@drawWithContent.drawContent() } })
    }
}

/**
 * A tile's words under its cover: the title (two lines at most) and a word under it, given a two-line
 * title's room whatever this one's is, so a row of covers keeps one height.
 */
@Composable
fun UnderCover(title: String, said: String, aligned: Boolean = false) {
    Box {
        Column(Modifier.alpha(0f)) {
            BasicText("I\nI", style = headline(15.sp))
            Spacer(Modifier.height(3.dp))
            BasicText("i", style = pixel(12.sp))
        }
        Column {
            BasicText(title.uppercase(), style = headline(15.sp), minLines = if (aligned) 2 else 1, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(3.dp))
            BasicText(withDots(said.lowercase(), 12.sp), style = pixel(12.sp, Ink.mid), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun RecordTile(a: Album, modifier: Modifier, said: String = a.artist, onClick: () -> Unit) {
    // a click opens it, a double click plays it, a right click its options (2026-11-11, a tester: double click and right
    // click everywhere, not only in a tracklist)
    var menuAt by remember { mutableStateOf<androidx.compose.ui.geometry.Offset?>(null) }
    val hov = remember { MutableInteractionSource() }
    val over by hov.collectIsHoveredAsState()
    Column(modifier.hoverable(hov).combinedClickable(remember { MutableInteractionSource() }, indication = null,
        onDoubleClick = felt { Player.play(a.songs) }, onClick = felt(then = onClick)).rightClick { menuAt = it }) {
        // inside what was clicked, so the menu opens from the click (beside it, from the grid's corner)
        menuAt?.let { RecordMenu(a, it) { menuAt = null } }
        Box(Modifier.fillMaxWidth().aspectRatio(1f)) {
            CoverOf(a.songs.first(), a.title, Modifier.fillMaxSize(), px = 400)
            // hovered: a round play pill on the cover starts the record without opening it
            androidx.compose.animation.AnimatedVisibility(over, Modifier.align(Alignment.BottomEnd).padding(10.dp),
                enter = androidx.compose.animation.fadeIn(tween(Motion.ENTER, easing = Motion.expo)), exit = androidx.compose.animation.fadeOut(tween(Motion.EXIT))) {
                Box(Modifier.size(40.dp).clip(Ink.shape(50)).background(Ink.ink)
                    .clickable(remember { MutableInteractionSource() }, indication = null, onClick = felt { Player.play(a.songs) }), contentAlignment = Alignment.Center) {
                    Sprite(PLAY, Ink.black, 1.5.dp)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        // hovered: the files' quality in place of the artist, for a record of your own
        UnderCover(a.title, if (over) a.songs.first().quality.ifEmpty { said } else said)
    }
}

@Composable
fun CoverOf(song: Song?, name: String, modifier: Modifier, px: Int = 640, moving: Boolean = false, nameless: Boolean = false, square: Boolean = false) {
    // a station: its own sleeve (its logo small and every shape; a word works)
    if (song?.station == true) return StationCover(song, modifier, moving)
    // 1-bit mode (the Konami code): every cover in the dither, its own colour
    if (OneBit.on.collectAsState().value && song != null && rememberCover(song, px) != null) return Dithered(song, modifier, px, own = true)
    val cover = rememberCover(song, px)
    // as the phone's (2026-11-10, Bronson: "albums and photos have a nice fade in animation when they load... match"): black
    // while it comes, then the cover develops in from black over 600 ms, as a print does; its name as a cover only after a
    // second and a half with nothing (a record that has none), so a cover that's merely on its way never flashes the name
    // card first. One already in memory (scrolled back to) is there at once. (300 ms here on 2026-11-09, back to the phone's.)
    val there = androidx.compose.runtime.remember(song?.albumId) { cover != null }
    val shown = androidx.compose.runtime.remember(song?.albumId) { androidx.compose.animation.core.Animatable(if (there) 1f else 0f) }
    val late by androidx.compose.runtime.produceState(false, song?.albumId) { kotlinx.coroutines.delay(1_500); value = true }
    androidx.compose.runtime.LaunchedEffect(cover != null) {
        if (cover != null && shown.value < 1f) shown.animateTo(1f, androidx.compose.animation.core.tween(DEVELOP, easing = Motion.expo))
    }
    // the soft look: every cover's corners rounded alike, a dot shadow under one wide enough to float
    BoxWithConstraints(modifier.dotShadow().soft()) {
        // (`nameless`: over something else, a picture that won't come leaves that showing, not its name)
        if (cover == null && (late || song == null) && !nameless) NameCover(name, maxWidth)
        if (cover != null) Image(cover.image, null, Modifier.fillMaxSize().drawWithContent {
            drawContent()
            // developing in as a print does, in dots (2026-12-07, ink's own: the cover comes up through an ordered dither, cell by cell, not a fade)
            val t = shown.value
            if (t < 1f) {
                val c = 5.dp.toPx(); val nx = (size.width / c).toInt() + 1; val ny = (size.height / c).toInt() + 1
                for (j in 0 until ny) for (i in 0 until nx)
                    if (BAYER[(j and 7) * 8 + (i and 7)] / 64f >= t * 1.05f) drawRect(androidx.compose.ui.graphics.Color.Black, androidx.compose.ui.geometry.Offset(i * c, j * c), androidx.compose.ui.geometry.Size(c, c))
            }
        }, contentScale = ContentScale.Crop)
    }
}

/** An 8 by 8 Bayer matrix (0 to 63): which cell comes up when, as a cover develops in. */
private val BAYER = intArrayOf(0, 32, 8, 40, 2, 34, 10, 42, 48, 16, 56, 24, 50, 18, 58, 26, 12, 44, 4, 36, 14, 46, 6, 38, 60, 28, 52, 20, 62, 30, 54, 22,
    3, 35, 11, 43, 1, 33, 9, 41, 51, 19, 59, 27, 49, 17, 57, 25, 15, 47, 7, 39, 13, 45, 5, 37, 63, 31, 55, 23, 61, 29, 53, 21)

/** How long a cover takes to develop in from black, the phone's own. */
private const val DEVELOP = 600

/**
 * What a page leaves under its end for the floating player: the pill as tall as it's drawn now (a second line of words, a
 * bigger size, dragged taller), the gap under it and some air over it, so the last row of a page always comes clear of
 * it (2026-12-15, Bronson: "never covers important information"; a fixed 92 dp was shorter than the pill).
 */
val PLAYER_ROOM: androidx.compose.ui.unit.Dp get() = maxOf(92.dp, PlayerHeight.now + 24.dp)

/** The floating player's height as last laid out, the gap under it counted (0 till it's first drawn). */
object PlayerHeight { var now by mutableStateOf(0.dp) }

/** A song's words as shown: a station's, what it says it's playing (its own name and city with nothing said). */
@Composable
fun said(n: Player.Now): Pair<String, String> {
    val air by Player.onAir.collectAsState()
    val s = n.song
    val a = air
    // heard in the stream, not said by the station (AirHeard): said so beside the artist
    return if (s.station && a != null) a.title to ((a.artist ?: s.title) + if (a.heard) "  ·  heard" else "") else s.title to s.artist
}

/**
 * Back, the same place on every page (2026-12-07, Bronson: "a universal back button in a consistent spot"): a round button
 * at the window's top left, in the strip along the top (right of the Mac's traffic lights), lit while there's a page to go
 * back from, dim at the first place. Where the window has no strip of its own, each page keeps its round button.
 */
@Composable
fun BackButton() {
    if (TOP == 0.dp) return
    val pages = Nav.pages
    val can = pages.isNotEmpty()
    val src = remember { MutableInteractionSource() }
    val over by src.collectIsHoveredAsState()
    val start = if (!Home.mac) 16.dp else if (InkTitle.mac) InkTitle.lights.dp - 4.dp else 84.dp
    Box(Modifier.padding(start = start, top = ((TOP - 24.dp) / 2).coerceAtLeast(0.dp)).size(24.dp)
        .border(1.dp, if (can && over) Ink.mid else Ink.line, Ink.shape(50)).clip(Ink.shape(50))
        .hoverable(src).then(if (can) Modifier.clickable(src, indication = null, onClick = felt { Nav.back() }) else Modifier),
        contentAlignment = Alignment.Center) {
        Chevron('l', if (can) (if (over) Ink.ink else Ink.mid) else Ink.dim.copy(alpha = .4f), size = 16.dp)
    }
    // the sidebar's, beside it, in one place whether it's out or folded (not over the player, or a window with no room for it)
    val folded by RailFold.on.collectAsState()
    // (the glyph's own 6 dp round it counted, so its middle is the circle's)
    if (RailFold.room && pages.lastOrNull() != Page.Playing)
        Glyph("sidebar", if (folded) "show the sidebar" else "hide the sidebar", Ink.mid,
            Modifier.padding(start = start + 30.dp, top = ((TOP - 30.dp) / 2).coerceAtLeast(0.dp)), 18.dp) { RailFold.set(!folded) }
}

/**
 * Close: with a page under this one (an artist, then one their fans also like), back at the top left, a page at a time;
 * the down arrow, as the phone's, at the top right: the whole trail (2026-11-09: the two side by side looked and worked
 * oddly, two ways out in one place; 2026-11-07: only the arrow, and it went all the way out; esc and ⌘[ did, unseen).
 */
@Composable
fun Close(onClose: () -> Unit) {
    val under = Nav.pages.count { it != Page.Playing } > 1
    // with no strip of ink's own along the top (a system's bar over the window, or none), a little room above it: it
    // sat right against the system's bar (2026-12-15, Bronson, on Omarchy)
    // the back button's left edge on the page's own, as the cover and the words under it (2026-12-15, Bronson: it sat 8 dp
    // out from them, "funky")
    Row(Modifier.fillMaxWidth().padding(start = if (TOP == 0.dp) SIDE else SIDE - 8.dp, end = SIDE - 8.dp, top = if (TOP == 0.dp) 12.dp else TOP).height(34.dp), verticalAlignment = Alignment.CenterVertically) {
        // the traditional layout: a round back button at the page's top left, always (the trail's last page goes to its place)
        // (where the window has a strip along its top, the back button is there for every page: BackButton)
        if (TOP == 0.dp) Box(Modifier.size(34.dp).border(1.dp, Ink.line, Ink.shape(50)).clip(Ink.shape(50)), contentAlignment = Alignment.Center) {
            Chevron('l', Ink.mid, size = 22.dp) { if (under) Nav.back() else onClose() }
        }
        Spacer(Modifier.weight(1f))
        if (TOP == 0.dp) Chevron('d', Ink.mid, size = 24.dp, onClick = onClose)
    }
}

/**
 * What critics said of a record, under its cover (2026-11-09: "reviews from critics? cool little editorial snippets in
 * nice font?"): each publication that picked it (Picks.said), its first sentence as the record of the day says one,
 * big and in quotes, who said it under it and "read it" to their page. Two at most: the column doesn't scroll. Nothing
 * where no critic picked it.
 */
@Composable
fun Critics(title: String, artist: String, most: Int = 3, across: Boolean = false) {
    val all by Picks.said.collectAsState()
    val said = remember(all, title, artist) { Curation.saidOf(all, title, artist).take(most) }
    if (said.isEmpty()) return
    @Composable
    fun Quote(p: Curation.Pick, modifier: Modifier) = Column(modifier) {
        BasicText("\u201c${p.said}\u201d".uppercase(), style = headline(if (across) 19.sp else 17.sp).copy(lineHeight = if (across) 24.sp else 22.sp), maxLines = 5, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = READ))
        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            BasicText("\u2014 ${p.from.lowercase()}", style = pixel(12.sp, Ink.mid))
            if (p.link.isNotBlank()) Word("read it", pixel(12.sp, Ink.mid), Modifier.padding(start = 16.dp), touch = 8.dp) { browse(p.link) }
        }
    }
    // under a record's songs: a hairline, then the quotes side by side, each its share of the width
    if (across) Column(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 24.dp)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.line))
        Spacer(Modifier.height(22.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(36.dp)) { said.forEach { Quote(it, Modifier.weight(1f)) } }
    } else Column(Modifier.padding(top = 10.dp)) {
        said.forEach { p -> Spacer(Modifier.height(20.dp)); Quote(p, Modifier) }
    }
}

/**
 * A record's songs, yours and the rest of it from YouTube Music's tracklist ([YouTube.whole]): its order, yours in
 * their places (matched by name, a version in brackets aside), what you haven't from YouTube Music, yours not on it
 * after. Not the same record (under half of yours found in it), or nothing more to it: yours as they are. The record
 * page's and the player's record side's.
 */
/** A song's name as a tracklist's is matched: lowercase, a version in brackets aside, letters and numbers only. */
internal fun trackKey(s: String) = s.lowercase().replace(Regex("""\s*[(\[].*?[)\]]"""), "").filter { it.isLetterOrDigit() }

internal fun filled(mine: List<Song>, whole: List<Song>?): List<Song> {
    if (whole == null || whole.size <= mine.size) return mine
    val left = mine.toMutableList()
    val out = whole.map { t -> left.firstOrNull { trackKey(it.title) == trackKey(t.title) }?.also { left.remove(it) } ?: t }
    if (mine.size - left.size < (mine.size + 1) / 2) return mine
    return out + left
}

/**
 * The record of a song that isn't yours (YouTube Music's, a stream's): its page there, by its id where the song has it,
 * else found by its name and whose it is. A record name clicked had opened a black page (2026-11-18, a listener).
 */
@Composable
private fun ElsewhereRecord(id: String, song: Song, open: (Page) -> Unit, onClose: () -> Unit) {
    val artist = song.albumArtist.ifBlank { song.artist.substringBefore(", ") }
    var gone by remember(id) { androidx.compose.runtime.mutableStateOf(false) }
    val found by androidx.compose.runtime.produceState<TubeAlbum?>(if (id.startsWith("ya")) tubeRecord(id, song) else null, id) {
        if (value != null || Local.on) return@produceState
        value = runCatching { YouTube.search("$artist ${song.album}")?.albums?.firstOrNull { Pipe.same(it.title, it.artist, song.album, artist) } }.getOrNull()
        if (value == null) gone = true
    }
    found?.let { return TubeRecordPage(it, open, onClose) }
    Column(Modifier.fillMaxSize()) {
        Close(onClose)
        BasicText(if (gone || Local.on) "not found on youtube music" else "looking", style = pixel(14.sp, Ink.mid), modifier = Modifier.padding(start = SIDE, top = 16.dp))
    }
}

@Composable
private fun RecordPage(id: String, song: Song?, open: (Page) -> Unit, onClose: () -> Unit) {
    val albums by Library.albums.collectAsState()
    val a = albums.firstOrNull { it.id == id } ?: return if (song != null) ElsewhereRecord(id, song, open, onClose) else Close(onClose)
    // the record whole: what you have of it, and the rest from YouTube Music in its place in the record's order, dimmed
    // (2026-11-10, Bronson: "youtube music doesn't fill in the rest of the full album")
    val whole by androidx.compose.runtime.produceState<List<Song>?>(null, a.id) { value = YouTube.whole(a.title, a.artist) }
    val shown = remember(a.songs, whole) { filled(a.songs, whole) }
    val yours = remember(a.songs) { a.songs.mapTo(HashSet()) { it.id } }
    val more = shown.size > a.songs.size
    Column(Modifier.fillMaxSize()) {
        Close(onClose)
        BoxWithConstraints(Modifier.fillMaxSize().padding(start = SIDE, end = SIDE, top = 16.dp)) {
        // a narrow window (an upright screen): the record over its songs, all one list, not a 320 column beside a
        // squeezed one (2026-11-09)
        val narrow = maxWidth < 760.dp
        val cover = if (narrow) minOf(maxWidth, 360.dp) else 320.dp
        val discs = a.songs.map { it.disc }.distinct().size > 1
        val head = @Composable {
            Column(Modifier.width(cover)) {
                CoverOf(a.songs.first(), a.title, Modifier.size(cover))
                Spacer(Modifier.height(16.dp))
                BasicText(a.title, style = headline(40.sp), maxLines = 4, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(10.dp))
                // the artist a chip to their page; the year, songs and length in dotted numerals under
                Chip(a.artist.lowercase(), false) { open(Page.Artist(a.artist)) }
                Spacer(Modifier.height(10.dp))
                BasicText(
                    withDots(listOfNotNull(a.year.takeIf { it > 0 }?.toString(),
                        if (more) "${a.songs.size} of ${shown.size} songs here" else "${a.songs.size} ${if (a.songs.size == 1) "song" else "songs"}",
                        clock(if (more) shown.sumOf { it.duration } else a.length)).joinToString("  ·  "), 12.sp),
                    style = pixel(12.sp, Ink.mid),
                )
                if (more) BasicText("the rest from youtube music", style = pixel(12.sp, Ink.mid))
                Spacer(Modifier.height(18.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Pill("Play", filled = true) { Player.play(shown) }
                    Pill("Shuffle") { Player.play(shown.shuffled()) }
                    MixWord(a.title, shown, Modifier, bold = true)
                }
                Spacer(Modifier.height(10.dp))
                androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                    KeepOffline(a.songs)
                    Chip("start radio", false, act = true) { shown.firstOrNull()?.let { Player.radio(true); Player.play(listOf(it)) } }
                }
                MixProgress(a.title)
                // the sleeve's small print: what the files are (the record's own, not what YouTube fills in)
                val first = a.songs.first()
                val tracks = a.songs.size
                Column(Modifier.padding(top = 22.dp).fillMaxWidth().card(28.dp).padding(horizontal = 20.dp, vertical = 16.dp)) {
                    BasicText("About this record", style = headline(15.sp))
                    @Composable fun Fact(k: String, v: String) = Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        BasicText(k, style = pixel(12.sp, Ink.dim), modifier = Modifier.width(84.dp))
                        BasicText(withDots(v, 12.sp), style = pixel(12.sp, Ink.ink), modifier = Modifier.weight(1f))
                    }
                    first.quality.takeIf { it.isNotEmpty() }?.let { Fact("files", it) }
                    if (a.year > 0) Fact("year", "${a.year}")
                    Fact("tracks", if (more) "$tracks of ${shown.size} here" else "$tracks")
                    Fact("length", clock(if (more) shown.sumOf { it.duration } else a.length))
                    if (discs) Fact("discs", "${a.songs.map { it.disc }.distinct().size}")
                }
            }
        }
        val list = pageList()
        val songs: androidx.compose.foundation.lazy.LazyListScope.() -> Unit = {
            itemsIndexed(shown, key = { _, s -> s.id }) { i, s ->
                val mine = s.id in yours
                // filled in, its place in the record; yours, its own number
                val n = if (more || s.track <= 0) "${i + 1}" else if (discs) "${s.disc}.${s.track}" else "${s.track}"
                SongRow(s, number = n, said = if (!mine) null else s.artist.takeIf { it != a.artist }?.lowercase(), open = open,
                    dim = !mine, order = shown) { Player.play(shown, i) }
            }
            item { Around(a, albums, open) }
        }
        if (narrow) LazyColumn(Modifier.fillMaxSize().feather(list), list, contentPadding = PaddingValues(bottom = PLAYER_ROOM)) { cascading {
            item(key = "head") { Column { head(); Spacer(Modifier.height(24.dp)) } }
            songs()
            item(key = "said") { Critics(a.title, a.artist) }
        }} else Row(Modifier.fillMaxSize()) {
            head()
            Spacer(Modifier.width(30.dp))   // the list's 10 dp side padding holds the playing row's pill
            // the songs in their own box, never past the quotes under them (2026-11-09: beside the cover they were crowded)
            Column(Modifier.weight(1f).fillMaxHeight()) {
                LazyColumn(Modifier.weight(1f, fill = false).fillMaxWidth().feather(list).wrapContentWidth(Alignment.Start).widthIn(max = 1100.dp), list, contentPadding = PaddingValues(start = 10.dp, end = 10.dp, bottom = PLAYER_ROOM)) { songs() }
                Critics(a.title, a.artist, across = true)
            }
        }
        }
    }
}

/**
 * Why nothing can play; on Linux with no libmpv, the line that installs it on this system, to copy into a
 * terminal, and try again once it's in (no restart).
 */
@Composable
internal fun NoSound(trouble: String, modifier: Modifier = Modifier) {
    val missing by Player.missing.collectAsState()
    var copied by remember { mutableStateOf(false) }
    Column(modifier) {
        BasicText(trouble, style = pixel(12.sp, Ink.mid))
        val line = missing ?: return@Column
        Spacer(Modifier.height(8.dp))
        BasicText(line, style = pixel(12.sp))
        Spacer(Modifier.height(8.dp))
        Row {
            if (line.startsWith("sudo ")) {
                Word(if (copied) "copied" else "copy", pixel(12.sp, if (copied) Ink.mid else Ink.ink)) {
                    java.awt.Toolkit.getDefaultToolkit().systemClipboard.setContents(java.awt.datatransfer.StringSelection(line), null)
                    copied = true
                }
                Spacer(Modifier.width(24.dp))
            }
            Word("try again", pixel(12.sp)) { Player.retry() }
        }
    }
}

/**
 * What's playing, along the foot of the window: the line along the cover's top edge filling with the song in its
 * colour, its times at its two ends and the beat in the middle over it (as the player's and the phone's line); the
 * cover, the song, back / play / next and the heart. A click opens the player. The beat and the times were in the row
 * for an evening (2026-11-09), and it got crowded: they're the line's, so on the line.
 */
@Composable
private fun MiniPlayer(onUntuck: (() -> Unit)?, onQueue: () -> Unit, onPlayOn: () -> Unit, onArtist: (String) -> Unit, onOpen: () -> Unit) {
    val now by Player.now.collectAsState()
    val trouble by Player.trouble.collectAsState()
    trouble?.let {
        NoSound(it, Modifier.padding(horizontal = SIDE, vertical = 14.dp))
        return
    }
    // nothing playing here and the phone is: its playing, steered from here, to take over (Sync)
    remoteNow()?.let { return RemoteBar(it, onArtist, onOpen) }
    val n = now ?: return
    val cover = rememberCover(n.song)
    val side by Bar.side.collectAsState()
    // the beat over the line where the window's wide enough for its four squares and tempo between the times
    var beatOn by remember { mutableStateOf(true) }
    // a right click anywhere on the bar, its cover too: the song's menu (2026-11-12, a tester: right click everywhere)
    var menuAt by remember { mutableStateOf<androidx.compose.ui.geometry.Offset?>(null) }
    // a click anywhere on it not on a word or the line opens the player (2026-11-29, a tester: its black between the parts did nothing)
    // the soft look: a raised card floating over the page's foot, as the phone's mini player (2026-12-05; full width on black till then)
    // the card takes the cover's color, as the phone's (a quarter of it over the raised black), easing as the song changes
    val tint = cover?.accent
    val card by androidx.compose.animation.animateColorAsState(if (tint != null) androidx.compose.ui.graphics.lerp(Ink.high, tint, .24f) else Ink.high, tween(Motion.ENTER * 2, easing = Motion.expo), label = "card")
    val density = androidx.compose.ui.platform.LocalDensity.current
    Column(Modifier.widthIn(max = 1000.dp).fillMaxWidth().onGloballyPositioned { PlayerHeight.now = with(density) { it.size.height.toDp() } }
        .padding(start = 24.dp, end = 24.dp, bottom = 10.dp)
        .onGloballyPositioned { QuickAddAt.bar = it.boundsInWindow() }
        .clip(Ink.shape(28.dp)).background(card).border(1.dp, (tint ?: Ink.ink).copy(alpha = .28f), Ink.shape(30.dp)).rightClick { menuAt = it }
        .clickable(remember { MutableInteractionSource() }, indication = null, onClick = felt(then = onOpen))
        .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 10.dp)) {
        menuAt?.let { SongMenu(n.song, null, null, it, playing = true) { menuAt = null } }
        // the bar's top edge over the line's reach: dragged up, the bar taller and its cover bigger (BarEdge)
        Box(Modifier.fillMaxWidth()) {
            // the pill's line in the small dots, with room under it (2026-12-07): the cover no longer sits on it
            SeekLine(n, cover?.accent ?: Ink.ink, beat = false, ends = true, dot = 3.dp)
        }
        Spacer(Modifier.height(6.dp))
        // a narrow window (an upright screen, or the rail beside the bar): the song keeps its room, and what the player
        // has too goes as the bar narrows: the beat first, then similar, the transition and preview (into more), then the
        // volume, then the words; the cover, the song, back / play / next and the heart always, as the phone's bar
        // (2026-11-09: all of it was kept whatever the room, and under 700 across the cover and the song had none;
        // 2026-11-17, Bronson: snapped to half the screen the cover was a sliver, those three words having come since)
        BoxWithConstraints(Modifier.fillMaxWidth()) {
        beatOn = maxWidth >= BAR_BEAT
        val volume = maxWidth >= BAR_VOLUME
        val words = maxWidth >= BAR_WORDS
        // nothing behind it: the artist's name big and faint, as the mini player has, made the small words and the
        // controls over it hard to read (tried and taken out the same day, 2026-11-09)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                Opens(Modifier.size(side), onOpen) { CoverOf(n.song, n.song.album.ifEmpty { n.song.title }, Modifier.fillMaxSize()) }
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    val (title, artist) = said(n)
                    // a station's song, as it says it: its title opens find with it typed, its artist their page (OnAirSong)
                    val aired = rememberAired(n)
                    // the song's name a little bigger with the cover: 20 at the bar's least, 28 at its most
                    val grown = (side - Bar.LEAST) / (Bar.MOST - Bar.LEAST)
                    if (aired != null) Box(Modifier.clickable(remember { MutableInteractionSource() }, indication = null,
                        onClick = felt { OnAirSong.find(aired.title, aired.artist!!) })) { WholeWords(title.uppercase(), headline((20 + 8 * grown).sp), 2) }
                    else WholeWords(title.uppercase(), headline((20 + 8 * grown).sp), 2)
                    Spacer(Modifier.height(4.dp))
                    val on by Casting.on.collectAsState()
                    // a DJ set: the track playing in it, typed out as it's heard (SetHeard)
                    val inSet by SetHeard.now.collectAsState()
                    if (SetHeard.isSet(n.song) && inSet != null) TypedLine("now: ${inSet!!.artist.lowercase()} - ${inSet!!.title.lowercase()}", pixel(12.sp, Ink.ink),
                        Modifier.padding(bottom = 2.dp).clickable(remember { MutableInteractionSource() }, indication = null) { copyText("${inSet!!.artist} - ${inSet!!.title}") })
                    Row {
                        Word(artist.lowercase(), pixel(12.sp, Ink.mid)) {
                            // an episode's show; a song's artist; the artist a station says it's playing
                            if (n.song.episode) Pods.page(n.song)?.let { Nav.open(it) }
                            else if (aired != null) onArtist(aired.artist!!.substringBefore(", "))
                            else if (!n.song.station) onArtist(n.song.albumArtist.ifBlank { n.song.artist.substringBefore(", ") })
                        }
                        on?.let { BasicText("  on ${it.name.lowercase()}", style = pixel(12.sp, Ink.mid), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    }
                    // the beat and the quality by the title, where there's room (2026-12-07, Bronson); the quality opens the signal path
                    Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) { BarFacts(n, onOpen, first = true) }
                }
            }
            // three parts (2026-11-29, Bronson: the bar needed work, its arrow read as more's): the song at the left, the
            // controls in the middle, the heart, the volume, now and more at the right; the modes, up next and stop in more
            Controls(n, Modifier.padding(horizontal = 16.dp), small = true, both = words)
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
            // a station's: the song it's playing, found, to love (the heart) or put in a list (add)
            val airedSong = rememberAiredSong(n)
            if (airedSong != null) {
                Heart(airedSong, 3.dp)
                Word("add", pixel(14.sp, Ink.mid), Modifier.padding(start = 10.dp), touch = 10.dp) { Nav.open(Page.AddTo(airedSong)) }
            } else {
                Heart(n.song, 3.dp)
                // a quick add to a playlist
                if (canAddToList(n.song)) {
                    var quick by remember { mutableStateOf(false) }
                    Glyph("plus", "add to a playlist", if (quick) Ink.ink else Ink.mid, Modifier.padding(start = 4.dp), 18.dp) { quick = !quick }
                    QuickAdd(n.song, quick) { quick = false }
                }
            }
            // preview on changes what's heard: said in the bar while it's on
            val previewing by Preview.secs.collectAsState()
            if (previewing > 0) PreviewWord(Modifier.padding(start = 14.dp))
            if (volume) { Spacer(Modifier.width(16.dp)); Volume(line = 80.dp) }
            // the now column, brought back out: a word, as the rest are (its arrow read as more's)
            if (words) onUntuck?.let { Word("now", pixel(14.sp, Ink.mid), Modifier.padding(start = 14.dp), touch = 10.dp, onClick = it) }
            // lyrics and up next one click away, as the traditional player's buttons are (the sleeve's panel, or the queue)
            if (words) {
                Word("lyrics", pixel(14.sp, if (SidePanel.which.collectAsState().value == "lyrics") Ink.ink else Ink.mid), Modifier.padding(start = 14.dp), touch = 10.dp) { SidePanel.toggle("lyrics") }
                Word("up next", pixel(14.sp, if (SidePanel.which.collectAsState().value == "up next") Ink.ink else Ink.mid), Modifier.padding(start = 14.dp), touch = 10.dp, onClick = onQueue)
            }
            // the rest in one word: its menu over it, as a song's right click is. Lit while on a speaker
            val on by Casting.on.collectAsState()
            var more by remember { mutableStateOf(false) }
            Box {
                Word("more", pixel(14.sp, if (on != null || more) Ink.ink else Ink.mid), Modifier.padding(start = 14.dp), touch = 10.dp) { more = !more }
                if (more) BarMenu(
                    listOfNotNull(
                        listOf(
                            "up next" to onQueue,
                            "stop" to { Player.stop() },
                        ),
                        // similar, the transition and preview, each a click to the next
                        listOf(
                            "similar: ${if (Player.radio.value) "on" else "off"}" to { Player.radio(!Player.radio.value) },
                            "transition: ${Crossfade.mode.value.let { if (it == Crossfade.OFF) "no fades" else it }}" to {
                                val all = TRANSITIONS.map { it.first }
                                Crossfade.set(all[(all.indexOf(Crossfade.mode.value) + 1) % all.size])
                            },
                            "preview: ${Preview.secs.value.let { if (it == 0) "off" else "$it s" }}" to { Preview.next() },
                        ),
                        listOf(
                            // where it plays, the speaker's name while on one
                            (on?.let { "play on ${it.name.lowercase()}" } ?: "play on") to onPlayOn,
                            // the mini player, over every window
                            "mini player" to { Mini.open() },
                            "full screen" to { Win.full(true); onOpen() },
                        ),
                        // sleep: set, or how long's left and off
                        if (Sleep.at.value == 0L) Sleep.CHOICES.filter { it in setOf(15, 30, 60) }.map { m -> "sleep in $m min" to { Sleep.set(m) } } +
                            listOf("sleep at the song's end" to { Sleep.set(0) })
                        else listOf("${Sleep.said()} · off" to { Sleep.set(null) }),
                        // up next kept as a list of yours (saveUpNext)
                        listOfNotNull(("save up next as a list" to { saveUpNext() }).takeIf { Player.queue.value.size > 1 }),
                    ),
                    cover?.accent ?: Ink.ink,
                ) { more = false }
            }
            }
        }
        }
    }
}

/**
 * How tall the bar along the foot is, as its cover's side: dragged by the bar's top edge and kept, as the now column's
 * width is (2026-11-09: "drag it up and the album art gets bigger"). Never under the bar as it was, nor past [MOST]:
 * about a cover's size on a shelf, so the page above keeps the window.
 */
object Bar {
    val LEAST = 56.dp
    val MOST = 168.dp
    // one size (2026-12-07, Bronson: no resizing the bar)
    val side = kotlinx.coroutines.flow.MutableStateFlow(LEAST)
}


/**
 * How wide the bar along the foot is before it shows each of these too (under [BAR_WORDS]: the cover, the song, back /
 * play / next; the times always, on the line). The beat is on the line, between the times. Similar, the transition and
 * preview are in more since 2026-11-29.
 */
private val BAR_WORDS = 580.dp
private val BAR_VOLUME = 1000.dp
private val BAR_BEAT = 640.dp

/** The line filling with the song in the cover's colour, to go anywhere in it ([SeekLine]). */
@Composable
fun Line(n: Player.Now, accent: Color, modifier: Modifier = Modifier) = SeekLine(n, accent, modifier)

/** The queue, as words: played dim, the one playing lit, the rest as they come. A click plays from there. */
@Composable
private fun QueuePage(open: (Page) -> Unit, onClose: () -> Unit) {
    val queue by Player.queue.collectAsState()
    val now by Player.now.collectAsState()
    val at = now?.index ?: -1
    val list = rememberLazyListState()
    // opened at the song playing, a few before it showing
    LaunchedEffect(Unit) { if (at > 2) list.scrollToItem(at - 2) }
    Column(Modifier.fillMaxSize()) {
        Close(onClose)
        Column(Modifier.padding(start = SIDE, end = SIDE, top = 16.dp)) {
            BasicText("UP NEXT", style = headline(64.sp))
            Spacer(Modifier.height(6.dp))
            BasicText(if (queue.isEmpty()) "nothing queued" else "${queue.size} ${if (queue.size == 1) "song" else "songs"}   right click one for more",
                style = pixel(12.sp, Ink.mid))
            RadioWord(Modifier.padding(top = 8.dp))
            Spacer(Modifier.height(16.dp))
        }
        // the table's head over the list (not in it: the rows are found by their place), its Time clear of the grip at each row's end
        if (queue.isNotEmpty()) Box(Modifier.padding(start = SIDE, end = SIDE)) { TableHead(end = 26.dp) }
        QueueList(open, list, PaddingValues(start = SIDE, end = SIDE, bottom = PLAYER_ROOM), Modifier.fillMaxSize(), table = true)
    }
}

/** Up next's own word for similar ([SimilarWord]): lit, it goes on with songs like these when it runs out. */
@Composable
fun RadioWord(modifier: Modifier = Modifier) {
    val on by Player.radio.collectAsState()
    // the original look: a word, lit while on, as the phone's original player says its things
    if (Ink.square) { SimilarWord(pixel(13.sp), modifier, "keep playing similar"); return }
    Chip("keep playing similar", on, modifier, act = true) { Player.radio(!on) }
}

/**
 * Similar on or off, the one control for it wherever it's shown (the bar, up next): lit while on, 35% while off, a
 * click turns it over. Where its songs come from is a setting (sound, similar songs). Till 2026-11-12 up next spelled
 * out every source as a row of words beside a "similar" lit as a label, and the bar had a drop-down of them: Bronson,
 * "a bit confusing", then "looks worse"; his pick, a toggle here and the source in settings.
 */
@Composable
fun SimilarWord(style: androidx.compose.ui.text.TextStyle, modifier: Modifier = Modifier, word: String) {
    val on by Player.radio.collectAsState()
    Word(word, style.copy(color = if (on) Ink.ink else Ink.dim), modifier, touch = 8.dp) { Player.radio(!on) }
}

/**
 * What's up next, a shuffle or a similar run you liked, kept as a list of yours, "up next, 12 november" (2026-11-12, a
 * tester: "these combinations can be lost every time the shuffle button is pressed again"). In the playing song's menu
 * and the bar's more; it was a word in up next's own row, which Bronson found confusing there.
 */
fun saveUpNext() {
    val queue = Player.queue.value
    if (queue.size < 2) return
    val day = java.time.LocalDate.now().let { "${it.dayOfMonth} ${it.month.name.lowercase()}" }
    HereLists.make("up next, $day", queue)
}

/** A row's grip, to drag it into another place: six pixels in two columns. */
private val GRIP = listOf("#.#", "...", "#.#", "...", "#.#")

/**
 * The queue's songs: played dim, the one playing lit, the rest as they come; a click plays from there. Each dragged by
 * its grip (at its right end, under the mouse) into another place (2026-11-10: "we need a way of reordering the up next
 * list"). As the phone's (2026-11-12; it had traded places as it went, a black bar over the rows): the held row follows
 * the mouse over the rest, they ease aside to where it would go and dim, and let go it settles into its place, the queue
 * moved once.
 */
@Composable
fun QueueList(open: (Page) -> Unit, list: androidx.compose.foundation.lazy.LazyListState, pad: PaddingValues, modifier: Modifier, follow: Boolean = false, table: Boolean = false) {
    val queueState = Player.queue.collectAsState()
    val queue by queueState
    val now by Player.now.collectAsState()
    val at = now?.index ?: -1
    // the row held, how far it's been carried, a row's height (the held one's, taken as it's lifted), and its settling
    var lifted by remember { mutableStateOf<Int?>(null) }
    var drag by remember { mutableStateOf(0f) }
    var rowPx by remember { mutableStateOf(1f) }
    var settling by remember { mutableStateOf(false) }
    // the queue as it was when a drop moved it: once the list shows another, the held row's let go in that same frame
    var before by remember { mutableStateOf<List<Song>?>(null) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    // where the carried row would land
    val target = lifted?.let { (it + kotlin.math.round(drag / rowPx).toInt()).coerceIn(0, (queue.size - 1).coerceAtLeast(0)) }
    // `follow` (the player's up next): the song playing at the list's top, there at once when it opens and slid to as
    // each next one starts, what's been played above it a scroll away (2026-11-09); not while a row's held
    if (follow) {
        val opened = remember { booleanArrayOf(false) }
        // a fade's height short of the top, so the song playing isn't the one washed out
        val clear = with(androidx.compose.ui.platform.LocalDensity.current) { -TOP_FADE.roundToPx() }
        LaunchedEffect(at, queue.size) {
            if (at < 0 || at >= queue.size || lifted != null) return@LaunchedEffect
            if (!opened[0]) { opened[0] = true; list.scrollToItem(at, clear) } else list.animateScrollToItem(at, clear)
        }
    }
    // let go: it glides the rest of the way into its place, then the queue's moved (the rows then where they're drawn)
    fun drop() {
        val from = lifted ?: return
        // where it lands, from what's live now: the grip's gesture keeps the drop() of the moment it began, and a
        // `target` read from there was that moment's (none: it went back where it was, 2026-11-16, Bronson: "dragging
        // and reordering a track doesn't stick, the song snaps back to where it was")
        val to = (from + kotlin.math.round(drag / rowPx).toInt()).coerceIn(0, (queue.size - 1).coerceAtLeast(0))
        if (settling) return
        settling = true
        scope.launch {
            androidx.compose.animation.core.animate(drag, (to - from) * rowPx, animationSpec = tween(Motion.EXIT, easing = Motion.expo)) { v, _ -> drag = v }
            if (to != from) {
                // held where it's drawn till the list shows the queue moved (a frame on), so nothing jumps back between;
                // the frame that shows it draws every row plain ([before])
                val was = queueState.value
                before = was
                Player.move(from, to)
                kotlinx.coroutines.withTimeoutOrNull(500) { androidx.compose.runtime.snapshotFlow { queueState.value }.first { it !== was } }
            }
            lifted = null; drag = 0f; before = null; settling = false
        }
    }
    // the playing song's cover colour, the progress line's, for its row's wash
    val accent = rememberCover(now?.song, 300)?.accent
    LazyColumn(modifier.feather(list, bottomSize = 32.dp), list, contentPadding = pad) {
        // no keys: one song can be queued twice (so a row's place is its index, and the held one is followed by index)
        itemsIndexed(queue) { i, s ->
            val src = remember { MutableInteractionSource() }
            val over by src.collectIsHoveredAsState()
            val l = lifted?.takeIf { before == null || queue === before }
            val held = i == l
            // the others step aside for the carried one, easing there; put straight back as it's let go (the queue moved
            // under them then: easing back would slide them a second time)
            val shift = when {
                l == null || target == null || held -> 0f
                i in (l + 1)..target -> -rowPx
                i in target until l -> rowPx
                else -> 0f
            }
            val aside = remember { androidx.compose.animation.core.Animatable(0f) }
            LaunchedEffect(shift, l) { if (l == null) aside.snapTo(0f) else aside.animateTo(shift, tween(Motion.ENTER, easing = Motion.expo)) }
            val dim by androidx.compose.animation.core.animateFloatAsState(if (l != null && !held) .45f else 1f, tween(Motion.ENTER, easing = Motion.expo), label = "dim")
            Row(
                Modifier.then(if (table) Modifier.widthIn(max = 1116.dp) else Modifier).fillMaxWidth().hoverable(src).zIndex(if (held) 1f else 0f)
                    .graphicsLayer { translationY = if (held) drag else if (l == null) 0f else aside.value; alpha = dim },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // 10 dp short of the grip: the playing song's pill reaches that far past its row, and ran into it
                Box(Modifier.weight(1f).padding(end = 10.dp)) {
                    SongRow(s, said = s.artist.lowercase(), open = open, lit = i == at, dim = i < at, onRemove = { Player.remove(i) }, glow = accent, table = table) { Player.jump(i) }
                }
                // its grip, at its right end (where the titles line up with the headings above is left alone)
                Box(
                    Modifier.width(16.dp).height(36.dp)
                        .pointerHoverIcon(androidx.compose.ui.input.pointer.PointerIcon(java.awt.Cursor(java.awt.Cursor.MOVE_CURSOR)))
                        .pointerInput(i, queue.size) {
                            detectVerticalDragGestures(
                                onDragStart = {
                                    if (settling) return@detectVerticalDragGestures
                                    rowPx = list.layoutInfo.visibleItemsInfo.firstOrNull { it.index == i }?.size?.toFloat()?.takeIf { it > 0f } ?: rowPx
                                    lifted = i; drag = 0f
                                },
                                onDragEnd = { drop() },
                                onDragCancel = { drop() },
                            ) { c, d -> c.consume(); if (lifted == i && !settling) drag += d }
                        },
                    contentAlignment = Alignment.CenterEnd,
                ) { if (over || held) Sprite(GRIP, if (held) Ink.ink else Ink.mid, 2.dp) }
            }
        }
    }
}

/**
 * A song's lines, read as it plays: null while they're being found (lrclib busy is asked again each minute) or lyrics
 * are off, empty when there are none (a station too). "None" and "still finding" were one null, so a song without
 * words said "finding the words" for ever (a Mac, 2026-10-29).
 */
@Composable
fun rememberLyrics(song: Song): List<Line>? {
    val on by Lyrics.on.collectAsState()
    // words kept by hand (WordsPage) read again at once
    val changed by Lyrics.changed.collectAsState()
    val lines by androidx.compose.runtime.produceState<List<Line>?>(null, song.id, on, changed) {
        value = null
        if (on && (song.station || song.episode)) { value = emptyList(); return@produceState }
        while (on) { Lyrics.of(song)?.let { value = it; return@produceState }; kotlinx.coroutines.delay(61_000) }
    }
    return lines?.takeIf { on }
}

/** What the lyrics' place says when there are no lines to show: off, still finding them, or none. */
fun lyricsSaid(lines: List<Line>?): String = when {
    !Lyrics.on.value -> "lyrics are off: " + (if (Home.mac) "⌘L" else "ctrl+l") + " turns them on"
    lines == null -> "finding the words"
    else -> "no words found for this one"
}

/**
 * The words: the line before dim, the sung one big (lit word by word), the next three dim; a new line rises in. A line
 * is never cut short (a long one a size smaller). The wheel or a drag shows them all, the sung one lit, a click on one
 * plays from there ([onSeek]); left a few seconds, they follow the song again (a listener couldn't read the rest of a
 * long song's words, 2026-11-01). Words with no times: all of them, scrolled.
 */
@Composable
fun LyricsBlock(lines: List<Line>, index: Int, modifier: Modifier, small: Boolean = false, big: Boolean = false, onSeek: ((Long) -> Unit)? = null, position: Long = -1L, tall: Boolean = false) {
    // big: the full-screen player's inner sleeve, the words the room's whole height
    val k = if (small) .78f else if (big) 1.35f else 1f
    val density = androidx.compose.ui.platform.LocalDensity.current
    val drift = with(density) { Motion.drift.roundToPx() }
    val notch = with(density) { 64.dp.toPx() }
    val scroll = androidx.compose.foundation.rememberScrollState()
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    // when the wheel or a drag last moved them (0: following the song)
    var touched by remember { androidx.compose.runtime.mutableLongStateOf(0L) }
    val untimed = lines.firstOrNull()?.let { it.at < 0 } == true
    // what's under each line (Lyrics.underOf reads it): drawn again when it's chosen
    Lyrics.under.collectAsState().value
    LaunchedEffect(touched) {
        if (touched == 0L) return@LaunchedEffect
        kotlinx.coroutines.delay(4_000)
        touched = 0L
    }
    val drag = androidx.compose.foundation.gestures.rememberDraggableState { d -> touched = System.currentTimeMillis(); scroll.dispatchRawDelta(-d) }
    // the lines to come run out of room at the foot: feathered, never cut
    Box(
        modifier.clipToBounds().feather({ if (touched != 0L || (untimed && scroll.value > 0)) 1f else 0f }, { 1f })
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val e = awaitPointerEvent()
                        if (e.type != androidx.compose.ui.input.pointer.PointerEventType.Scroll) continue
                        val dy = e.changes.firstOrNull()?.scrollDelta?.y ?: 0f
                        if (dy == 0f) continue
                        touched = System.currentTimeMillis()
                        scroll.dispatchRawDelta(dy * notch)
                        e.changes.forEach { it.consume() }
                    }
                }
            }
            .draggable(drag, androidx.compose.foundation.gestures.Orientation.Vertical, onDragStopped = { v ->
                touched = System.currentTimeMillis()
                scope.launch { scroll.animateScrollBy(-v * .25f, tween(Motion.ENTER * 3, easing = Motion.expo)) }
            }),
    ) {
        androidx.compose.animation.Crossfade(untimed || touched != 0L, animationSpec = tween(Motion.ENTER, easing = Motion.expo), label = "all") { all ->
            if (all) {
                // every line, the sung one lit, first shown with it near the top
                val tops = remember { HashMap<Int, Int>() }
                val above = with(density) { 120.dp.roundToPx() }
                LaunchedEffect(Unit) {
                    if (untimed) return@LaunchedEffect
                    androidx.compose.runtime.withFrameNanos { }   // laid out first
                    tops[index]?.let { scroll.scrollTo((it - above).coerceAtLeast(0)) }
                }
                Column(Modifier.fillMaxWidth().verticalScroll(scroll, enabled = false).padding(bottom = 80.dp)) {
                    lines.forEachIndexed { i, line ->
                        // untimed: a verse's gap kept
                        if (line.words.isBlank()) { if (untimed) Spacer(Modifier.height(12.dp * k)); return@forEachIndexed }
                        // the whole row and the gap under it a click's, not just the words
                        val under = Lyrics.underOf(line)
                        Column(Modifier.fillMaxWidth().onPlaced { tops[i] = it.positionInParent().y.toInt() }.then(
                                if (untimed || onSeek == null) Modifier else Modifier.clickable(remember { MutableInteractionSource() }, indication = null,
                                    onClick = felt { onSeek(line.at); touched = 0L })).padding(bottom = 12.dp * k)) {
                            BasicText(line.words.uppercase(), style = headline((if (untimed) 18.sp else 22.sp) * k, if (untimed || i == index) Ink.ink else Ink.dim))
                            // its english or its sound, small under it (as chosen: settings, the look)
                            if (under.isNotEmpty()) BasicText(under.lowercase(), style = pixel(13.sp * k, Ink.mid), modifier = Modifier.padding(top = 4.dp * k))
                        }
                    }
                }
            } else AnimatedContent(
                targetState = index,
                transitionSpec = {
                    (slideInVertically(tween(Motion.ENTER, easing = Motion.expo)) { drift } + fadeIn(tween(Motion.ENTER, easing = Motion.expo))) togetherWith
                        (slideOutVertically(tween(Motion.EXIT, easing = Motion.expo)) { -drift } + fadeOut(tween(Motion.EXIT, easing = Motion.expo)))
                },
                label = "line",
                // tall (the side panel's): the lines fill the room, the sung one in the middle with three before and eight to come
                modifier = if (tall) Modifier.fillMaxSize() else Modifier,
            ) { i ->
                val sung = lines.getOrNull(i)?.takeIf { it.words.isNotBlank() }
                // a line leaving is drawn with its own number over the next song's lyrics (a mix changes them under it): read
                // as far as they go (line 80 of 28 crashed the computer, 2026-11-08)
                val before = (i - 1 downTo 0).asSequence().mapNotNull { lines.getOrNull(it) }.filter { it.words.isNotBlank() }.take(if (tall) 3 else 1).toList().reversed().takeIf { sung != null }.orEmpty()
                val after = (i + 1 until lines.size).asSequence().map { lines[it] }.filter { it.words.isNotBlank() }.take(if (tall) 8 else if (big) 6 else 3).toList()
                Column(if (tall) Modifier.fillMaxSize() else Modifier.fillMaxWidth(), verticalArrangement = if (tall) Arrangement.Center else Arrangement.Top) {
                    before.forEach {
                        BasicText(it.words.uppercase(), style = headline(20.sp * k, Ink.dim))
                        Spacer(Modifier.height(16.dp * k))
                    }
                    sung?.let {
                        // a long line a size smaller, so it's all there
                        val size = when { it.words.length > 90 -> 26.sp; it.words.length > 48 -> 32.sp; else -> 40.sp }
                        // timed word by word (Better Lyrics): each word lit as it's sung; else lit in turn, by a guess
                        if (it.parts.isNotEmpty() && position >= 0) BasicText(
                            androidx.compose.ui.text.buildAnnotatedString {
                                it.parts.forEach { (at, w) ->
                                    pushStyle(androidx.compose.ui.text.SpanStyle(color = if (at <= position + Lyrics.LEAD) Ink.ink else Ink.dim)); append(w.uppercase()); pop()
                                }
                            },
                            style = headline(size * k),
                        )
                        else FadeText(it.words.uppercase(), headline(size * k), from = Ink.dim)
                        // its english or its sound, small under it (as chosen: settings, the look)
                        Lyrics.underOf(it).takeIf { u -> u.isNotEmpty() }?.let { u -> BasicText(u.lowercase(), style = pixel(15.sp * k, Ink.mid), modifier = Modifier.padding(top = 8.dp * k)) }
                        Spacer(Modifier.height(18.dp * k))
                    }
                    after.forEach {
                        BasicText(it.words.uppercase(), style = headline(22.sp * k, Ink.dim))
                        Spacer(Modifier.height(12.dp * k))
                    }
                }
            }
        }
    }
}


/**
 * Under a record's songs: more by them (your records of theirs, then YouTube Music's you don't have), and records
 * like it (yours by the artists their fans also like, else those artists themselves). From their artist page, kept.
 */
@Composable
internal fun AroundOf(id: String, title: String, artist: String, albums: List<Album>, open: (Page) -> Unit) {
    val info by androidx.compose.runtime.produceState<ArtistInfo?>(null, artist) { Artists.of(artist, "").collect { if (it != null) value = it } }
    val mine = remember(albums, id) { albums.filter { it.id != id && it.artist.equals(artist, ignoreCase = true) }.sortedBy { it.year } }
    val i = info
    val tube = remember(i, albums) { (i?.albums.orEmpty() + i?.singles.orEmpty().take(6)).filter { t -> albums.none { it.title.equals(t.title, ignoreCase = true) } && !t.title.equals(title, ignoreCase = true) } }
    val like = i?.like.orEmpty()
    val near = remember(like, albums) {
        val names = like.map { it.name.lowercase() }.toSet()
        albums.filter { it.artist.lowercase() in names }.shuffled(java.util.Random(id.hashCode().toLong())).take(12)
    }
    Column(Modifier.padding(top = 28.dp)) {
        if (mine.isNotEmpty() || tube.isNotEmpty()) {
            Label("more by them")
            Shelf {
                items(mine, key = { it.id }) { r -> RecordTile(r, Modifier.width(150.dp)) { open(Page.Record(r.id)) } }
                items(tube, key = { it.url }) { r -> TubeTile(r, Modifier.width(150.dp)) { open(Page.Tube(r)) } }
            }
            Spacer(Modifier.height(18.dp))
        }
        if (near.isNotEmpty()) {
            Label("records like it")
            Shelf {
                items(near, key = { it.id }) { r -> RecordTile(r, Modifier.width(150.dp)) { open(Page.Record(r.id)) } }
            }
        } else if (like.isNotEmpty()) {
            Label("fans also like")
            Shelf {
                items(like, key = { it.id.ifEmpty { it.name } }) { who ->
                    Column(Modifier.width(150.dp).clickable(remember { MutableInteractionSource() }, indication = null,
                        onClick = felt { open(Page.Artist(who.name, who.id)) })) {
                        CoverOf(remember(who.face) { who.face?.let { faceSong(who.name, it) } }, who.name, Modifier.fillMaxWidth().aspectRatio(1f), px = 300)
                        Spacer(Modifier.height(8.dp))
                        UnderCover(who.name, "artist")
                    }
                }
            }
        }
    }
}


/**
 * PLAY and SHUFFLE, big, at the head of a page of songs (a list of yours, a smart list, a YouTube record or playlist),
 * as the songs' SHUFFLE ALL is (2026-11-12, Bronson: "the same big shuffle button as the songs list"); what else there
 * is to do goes small on the lines under them ([HeadWords]).
 */
@Composable
fun PlayShuffle(songs: List<Song>, modifier: Modifier = Modifier) = Row(modifier, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
    Pill("Play", filled = true) { Player.play(songs) }
    Pill("Shuffle") { Player.play(songs.shuffled()) }
}

/** The small words under [PlayShuffle], wrapping onto another line rather than cut short ("copy l..."). */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun HeadWords(modifier: Modifier = Modifier, gap: androidx.compose.ui.unit.Dp = 24.dp, words: @Composable () -> Unit) =
    androidx.compose.foundation.layout.FlowRow(modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) { words() }

/** The page being drawn's place ("index:page", or "place:<name>" for the library's places), for what it keeps. */
val LocalPageKey = androidx.compose.runtime.compositionLocalOf<String?> { null }

/** Each page's scroll (its item and how far into it), kept while it's under another; a closed page's let go. */
object PageScroll {
    val kept = java.util.concurrent.ConcurrentHashMap<String, Pair<Int, Int>>()
    /** The stack changed: what's no longer in it let go (the places kept). */
    fun stack(pages: kotlin.collections.List<Page>) {
        val now = pages.mapIndexed { i, p -> "$i:${p.hashCode()}" }.toSet()
        kept.keys.removeIf { !it.startsWith("place:") && it.substringBefore("#") !in now }
    }
}

/** Whether a text field has the keys: the window's own (space, the arrows) are left to it then. */
object Typing { @Volatile var on = false }

/** A text field's: while it has the keys, [Typing] says so (and stops saying so if it goes away holding them). */
fun Modifier.typing(): Modifier = composed {
    val mine = remember { booleanArrayOf(false) }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { if (mine[0]) Typing.on = false } }
    onFocusChanged { mine[0] = it.isFocused; Typing.on = it.isFocused }
}

/** When the page on top was opened (ms), going forward (a page opened, a place chosen); 0 going back. */
val LocalOpened = androidx.compose.runtime.compositionLocalOf { 0L }

/**
 * A page's rows arriving in turn as it opens, the phone's (2026-11-10, Bronson: "i like all the phone animations"): ink's
 * [arrive], up 20 dp and in, 50 ms apart, the first eight, the rest with the eighth; rows that come later (scrolled to),
 * and pages gone back to, just there.
 */
@Composable
fun Modifier.cascade(i: Int): Modifier {
    val opened = LocalOpened.current
    val now = remember { System.currentTimeMillis() }
    if (opened == 0L || now - opened > 600) return this
    return this.arrive(i.coerceAtMost(8), Unit)
}

/**
 * A page's list whose rows [cascade] in as it opens, each in the order it's put in the list (one line where the list's
 * rows are made: `cascading { ... }`, rather than every row wrapped by hand).
 */
fun androidx.compose.foundation.lazy.LazyListScope.cascading(rows: androidx.compose.foundation.lazy.LazyListScope.() -> Unit) = Cascading(this).rows()

private class Cascading(private val scope: androidx.compose.foundation.lazy.LazyListScope) : androidx.compose.foundation.lazy.LazyListScope by scope {
    private var n = 0
    // each row's pieces one under another, as a list's item lays them (a Box laid them over each other: the kept page's
    // name over its count and its words, 2026-11-10)
    override fun item(key: Any?, contentType: Any?, content: @Composable androidx.compose.foundation.lazy.LazyItemScope.() -> Unit) {
        val i = n++
        scope.item(key, contentType) { val row = this; Column(Modifier.cascade(i)) { row.content() } }
    }
    override fun items(count: Int, key: ((index: Int) -> Any)?, contentType: (index: Int) -> Any?,
                       itemContent: @Composable androidx.compose.foundation.lazy.LazyItemScope.(index: Int) -> Unit) {
        val first = n; n += count
        scope.items(count, key, contentType) { at -> val row = this; Column(Modifier.cascade(first + at)) { row.itemContent(at) } }
    }
}

/** A page's list, begun where it was left when it's come back to (the phone's pageList). */
@Composable
fun pageList(part: String = ""): androidx.compose.foundation.lazy.LazyListState {
    val k = LocalPageKey.current?.let { "$it#list$part" }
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
    // the harness's `scroll N` (screenshots of what's down a page)
    val to by Harness.scroll
    if (to > 0) androidx.compose.runtime.LaunchedEffect(to) { state.scrollToItem(to) }
    if (k != null) androidx.compose.runtime.DisposableEffect(k, state) { onDispose { PageScroll.kept[k] = state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset } }
    return state
}

/** A page's grid, the same. */
@Composable
fun pageGrid(part: String = ""): androidx.compose.foundation.lazy.grid.LazyGridState {
    val k = LocalPageKey.current?.let { "$it#grid$part" }
    val state = remember(k) { k?.let { PageScroll.kept[it] }.let { androidx.compose.foundation.lazy.grid.LazyGridState(it?.first ?: 0, it?.second ?: 0) } }
    if (k != null) androidx.compose.runtime.DisposableEffect(k, state) { onDispose { PageScroll.kept[k] = state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset } }
    return state
}

/**
 * What the songs page shows (2026-11-10, Bronson: "a way to separate the music sources", "genres in here too", "very
 * smart intuitive filtering", "a marked offline category, just youtube", "a grid view"): where they come from
 * (everything: the library and every YouTube song you have; or this computer's, your server's, YouTube's, or what's kept
 * offline from any of them) and a genre (by each artist's listeners' tags, [Genres]), the two together; as a list or a
 * grid of covers; all kept.
 */
object SongsFrom {
    private val file = java.io.File(Home.dir, "songs-from")
    private val genreFile = java.io.File(Home.dir, "songs-genre")
    val chosen = kotlinx.coroutines.flow.MutableStateFlow(runCatching { file.readText().trim() }.getOrDefault("").ifEmpty { "all" })
    /** The genre shown, "" for every one. */
    val genre = kotlinx.coroutines.flow.MutableStateFlow(runCatching { genreFile.readText().trim() }.getOrDefault(""))
    /** The one folder shown, its whole path ("" for all of them); not kept past a restart. */
    val folder = kotlinx.coroutines.flow.MutableStateFlow("")
    // "kept": kept offline, from wherever it came (2026-11-10, Bronson: "a marked offline category, just youtube"); "uploads":
    // the songs you've uploaded to YouTube Music yourself, your own music on every device (2026-11-17)
    val WORDS = listOf("all" to "everything", "computer" to "this computer", "server" to "your server", "uploads" to "your uploads",
        "youtube" to "youtube", "kept" to "kept offline")

    fun choose(f: String) { chosen.value = f; runCatching { if (f == "all") file.delete() else file.writeText(f) } }

    // the albums page's own choice of where they're from (kept apart from the songs page's)
    private val recordsFile = java.io.File(Home.dir, "records-from")
    val records = kotlinx.coroutines.flow.MutableStateFlow(runCatching { recordsFile.readText().trim() }.getOrDefault("").ifEmpty { "all" })
    fun chooseRecords(f: String) { records.value = f; runCatching { if (f == "all") recordsFile.delete() else recordsFile.writeText(f) } }

    private val viewFile = java.io.File(Home.dir, "songs-grid")
    /** The songs as a grid of covers, not a list (kept). */
    val grid = kotlinx.coroutines.flow.MutableStateFlow(viewFile.exists())
    fun view(asGrid: Boolean) { grid.value = asGrid; runCatching { if (asGrid) viewFile.writeText("") else viewFile.delete() } }
    /** A genre shown ("": every genre). */
    fun setGenre(g: String) {
        genre.value = g
        runCatching { if (g.isEmpty()) genreFile.delete() else genreFile.writeText(g) }
    }
    fun of(s: Song) = when { s.tube -> if (TubeAccount.uploaded(s.id)) "uploads" else "youtube"; s.server -> "server"; else -> "computer" }
}

/**
 * The songs page's filters beside its order, in the one row (wrapping where it's narrow): the sources it has, then a hairline's
 * gap, then the genres your songs are in, most first (eight, and the one chosen), each with how many. Lit is what's shown;
 * a source and a genre together narrow it to both; the lit genre again, every genre.
 */
@Composable
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
private fun FilterRow(counts: Map<String, Int>, genres: List<Pair<String, Int>>, folders: List<Pair<String, Int>>, modifier: Modifier) {
    val from by SongsFrom.chosen.collectAsState()
    val genre by SongsFrom.genre.collectAsState()
    val folder by SongsFrom.folder.collectAsState()
    val now = if (from in counts) from else "all"
    androidx.compose.foundation.layout.FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
        // where they're from, dropped down from one word as the genres are (2026-12-17, Bronson: a chip a source made the
        // top "messy with all the blocks"): everything, or the one chosen, lit
        if (counts.size > 1) {
            val shown = SongsFrom.WORDS.filter { (k, _) -> k == "all" || k in counts }
            DropWord(shown.firstOrNull { it.first == now }?.second ?: "everything", now != "all", chip = true, rows =
                shown.map { (k, word) -> DropRow(word, counts[k].takeIf { k != "all" }, k == now) { SongsFrom.choose(k) } })
        }
        // the genres dropped down from one word, as the places' menu is (2026-11-10: "a cleaner way to display genres"):
        // every genre, or the one chosen, lit
        if (genres.isNotEmpty() || genre.isNotEmpty()) {
            // the chosen one always there, even with none of its songs tagged yet
            val all = if (genre.isNotEmpty() && genres.none { it.first == genre }) genres + (genre to 0) else genres
            DropWord(genre.ifEmpty { "every genre" }, genre.isNotEmpty(), chip = true, rows =
                listOf(DropRow("every genre", null, genre.isEmpty()) { SongsFrom.setGenre("") }) +
                    all.map { (g, n) -> DropRow(g, n, g == genre) { SongsFrom.setGenre(g) } })
        }
        // each folder by itself, dropped down from one word as the genres are: said from your music folder down
        if (folders.size > 1) {
            val roots = Library.folders
            fun short(path: String): String {
                val root = roots.firstOrNull { path.startsWith(it.path) }
                return if (root != null) (java.io.File(root.path).name + path.removePrefix(root.path)).replace('\\', '/').lowercase()
                    else Library.said(java.io.File(path))
            }
            DropWord(if (folder.isEmpty()) "every folder" else short(folder).substringAfterLast('/'), folder.isNotEmpty(), chip = true, rows =
                listOf(DropRow("every folder", null, folder.isEmpty()) { SongsFrom.folder.value = "" }) +
                    folders.map { (f, n) -> DropRow(short(f), n, f == folder) { SongsFrom.folder.value = f } })
        }
    }
}

/** The albums page's sources beside its order, as the songs page's are: lit is what's shown, each with how many. */
@Composable
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
private fun RecordsFrom(counts: Map<String, Int>, modifier: Modifier) {
    val from by SongsFrom.records.collectAsState()
    val now = if (from in counts) from else "all"
    androidx.compose.foundation.layout.FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
        val shown = SongsFrom.WORDS.filter { (k, _) -> k == "all" || k in counts }
        DropWord(shown.firstOrNull { it.first == now }?.second ?: "everything", now != "all", chip = true, rows =
            shown.map { (k, word) -> DropRow(word, counts[k].takeIf { k != "all" }, k == now) { SongsFrom.chooseRecords(k) } })
    }
}

/** One row of a [DropWord]'s list: its word, a count after it, lit when it's the one in use; [beside] after the count. */
class DropRow(val word: String, val count: Int?, val lit: Boolean, val beside: (@Composable () -> Unit)? = null, val pick: () -> Unit)

/**
 * A word with a list dropped down from it (the songs' genres, the libraries' orders): the word says what's in use, lit
 * when it's other than the first; ↓ opens it, ↑ while it's open, a row picked folds it. It unfolds from under the word,
 * its rows rising in one after another as the places menu's do, and folds back up (2026-11-10, as the phone's). [beside]
 * after the word (an order's way round).
 */
@Composable
fun DropWord(label: String, lit: Boolean, rows: List<DropRow>, size: androidx.compose.ui.unit.TextUnit = 13.sp, bold: Boolean = false,
             chip: Boolean = false, big: Boolean = false, beside: (@Composable () -> Unit)? = null) = Box {
    var down by remember { mutableStateOf(false) }
    // a click on the word or arrow while it's open: the popup's own outside click closes it first; not opened again
    val shut = remember { longArrayOf(0L) }
    val flip = { if (System.currentTimeMillis() - shut[0] > 250) down = !down }
    val open = remember { androidx.compose.animation.core.MutableTransitionState(false) }
    open.targetState = down
    val turn by androidx.compose.animation.core.animateFloatAsState(if (down) 180f else 0f, tween(Motion.ENTER, easing = Motion.expo), label = "arrow")
    if (chip) {
        // a hairline pill with its arrow in (2026-12-07): beside the page's other pills, the same height; `big` as play and shuffle
        val pill = Ink.shape(50)
        val src = remember { MutableInteractionSource() }
        val over by src.collectIsHoveredAsState()
        Row(Modifier.pressScale(src).clip(pill).border(1.dp, if (down || over) Ink.mid else Ink.line, pill).hoverable(src).clickable(src, indication = null, onClick = felt(then = { flip() }))
            .padding(horizontal = if (big) 20.dp else 14.dp, vertical = if (big) 11.dp else 8.dp), verticalAlignment = Alignment.CenterVertically) {
            BasicText(label, maxLines = 1, style = if (big) headline(15.sp, Ink.ink) else pixel(13.sp, if (lit || down || over) Ink.ink else Ink.mid))
            beside?.invoke()
            Spacer(Modifier.width(8.dp))
            Sprite(PLACES_DOWN, if (lit || down || over) Ink.ink else Ink.dim, 2.dp, Modifier.graphicsLayer { rotationZ = turn })
        }
    } else
    Row(verticalAlignment = Alignment.CenterVertically) {
        // bold: beside play and shuffle, as they are (a list's mix)
        Word(label, if (bold) headline(size) else pixel(size, if (!lit && !down) Ink.dim else Ink.ink), touch = 8.dp) { flip() }
        beside?.invoke()
        // the arrow opens it too (2026-11-15, a tester: only the word did, "the v icon ... doesn't respond when clicked")
        Box(Modifier.pointerHoverIcon(androidx.compose.ui.input.pointer.PointerIcon.Hand)
            .clickable(remember { MutableInteractionSource() }, indication = null) { flip() }
            .padding(start = 4.dp, end = 6.dp, top = 8.dp, bottom = 8.dp)) {
            Sprite(PLACES_DOWN, if (!lit && !down) Ink.dim else Ink.ink, 2.dp, Modifier.graphicsLayer { rotationZ = turn })
        }
    }
    if (open.currentState || open.targetState) androidx.compose.ui.window.Popup(
        offset = with(androidx.compose.ui.platform.LocalDensity.current) { androidx.compose.ui.unit.IntOffset(0, (if (chip) 46 else 30).dp.roundToPx()) },
        onDismissRequest = { down = false; shut[0] = System.currentTimeMillis() },
        properties = androidx.compose.ui.window.PopupProperties(focusable = true),
    ) {
        androidx.compose.animation.AnimatedVisibility(
            open,
            enter = androidx.compose.animation.expandVertically(tween(Motion.ENTER, easing = Motion.expo), expandFrom = Alignment.Top) + fadeIn(tween(Motion.ENTER, easing = Motion.expo)),
            exit = androidx.compose.animation.shrinkVertically(tween(Motion.EXIT, easing = Motion.expo), shrinkTowards = Alignment.Top) + fadeOut(tween(Motion.EXIT, easing = Motion.expo)),
        ) {
            Column(Modifier.clip(Ink.shape(18.dp)).background(Ink.high).border(1.dp, Ink.line, Ink.shape(18.dp)).heightIn(max = 440.dp)
                .scrollFaded().padding(horizontal = 18.dp, vertical = 12.dp)) {
                rows.forEachIndexed { i, r ->
                    // each row rising in 30 ms after the one before (the first dozen; the rest with the last)
                    val shown = remember { androidx.compose.animation.core.Animatable(0f) }
                    LaunchedEffect(Unit) { kotlinx.coroutines.delay(minOf(i, 12) * 30L); shown.animateTo(1f, tween(Motion.ENTER, easing = Motion.expo)) }
                    Row(Modifier.graphicsLayer { alpha = shown.value; translationY = (1f - shown.value) * 10.dp.toPx() }, verticalAlignment = Alignment.CenterVertically) {
                        Word(r.word, pixel(13.sp, if (r.lit) Ink.ink else Ink.dim), touch = 8.dp) { r.pick(); down = false }
                        r.count?.let { BasicText(" $it", style = pixel(12.sp, if (r.lit) Ink.mid else Ink.dim)) }
                        r.beside?.invoke()
                    }
                }
            }
        }
    }
}


/**
 * Songs picked to do one thing with all of them (2026-11-10, as the phone's): ctrl or cmd and a click, or a song's
 * menu's "pick more"; then each click picks a song or lets it go. Esc, done or an action lets them all go.
 */
/**
 * Songs picked, as a file list picks them (2026-11-15, a tester): a click selects one and sets where a shift-click
 * runs from; ctrl (cmd) picks one or lets it go and runs from there next; shift picks from there to here, in place of
 * the last shift's run (so it shrinks as well as grows), keeping what ctrl picked before it.
 */
object Picking {
    val picked = kotlinx.coroutines.flow.MutableStateFlow<List<Song>>(emptyList())
    /** The song last clicked: a shift-click picks from it. */
    @Volatile var anchor: Song? = null
    /** What was picked when the anchor was set: a shift's run goes with these. */
    @Volatile private var base: List<Song> = emptyList()
    fun toggle(s: Song) { picked.value = if (picked.value.any { it.id == s.id }) picked.value.filter { it.id != s.id } else picked.value + s }
    /** A plain click: runs from here, nothing kept beside. */
    fun from(s: Song) { anchor = s; base = emptyList() }
    /** Ctrl and a click: the song selected (not yet picked) picked first, then this one picked or let go. */
    fun ctrl(s: Song) {
        if (picked.value.isEmpty()) Selected.id?.takeIf { it != s.id }?.let { id -> anchor?.takeIf { it.id == id }?.let { toggle(it) } }
        toggle(s); anchor = s; base = picked.value
    }
    /** Shift and a click: every song in `order` from the anchor to `to` (either way), with what ctrl had picked. */
    fun shift(order: List<Song>, to: Song) {
        val from = anchor ?: to.also { anchor = it; base = picked.value }
        val a = order.indexOfFirst { it.id == from.id }; val b = order.indexOfFirst { it.id == to.id }
        if (a < 0 || b < 0) { toggle(to); return }
        val run = order.subList(minOf(a, b), maxOf(a, b) + 1)
        picked.value = (base + run).distinctBy { it.id }
    }
    fun clear() { picked.value = emptyList(); base = emptyList() }
}

/** Along the foot while songs are picked: how many, and what to do with them all; done (or esc) lets them go. */
@Composable
fun PickBar() {
    val picked by Picking.picked.collectAsState()
    val loved by Loved.ids.collectAsState()
    var said by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(said) { if (said != null) { kotlinx.coroutines.delay(1_200); Picking.clear(); said = null } }
    Row(Modifier.fillMaxWidth().background(Ink.black).border(androidx.compose.foundation.BorderStroke(1.dp, Ink.line))
        .padding(horizontal = SIDE, vertical = 18.dp), verticalAlignment = Alignment.CenterVertically) {
        BasicText(said ?: "${picked.size} PICKED", style = headline(22.sp), modifier = Modifier.padding(end = 32.dp))
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            // play next keeps them in the order picked: each put after the one before
            Word("play next", pixel(14.sp), touch = 8.dp) { picked.reversed().forEach { Player.playNext(it) }; said = "PLAYING NEXT" }
            Word("add to queue", pixel(14.sp), touch = 8.dp) { picked.forEach { Player.add(it) }; said = "QUEUED" }
            if (picked.any { canAddToList(it) }) Word("add to a playlist", pixel(14.sp), touch = 8.dp) { Nav.open(Page.AddToMany(picked)) }
            if (picked.any { it.id !in loved }) Word("love", pixel(14.sp), touch = 8.dp) { picked.filter { it.id !in loved }.forEach { Loved.toggle(it) }; said = "LOVED" }
            val keep = picked.filter { Offline.keepable(it) }
            if (keep.isNotEmpty()) Chip("keep offline", false, act = true) { Offline.keep(keep); said = "KEEPING OFFLINE" }
        }
        Word("done", pixel(14.sp, Ink.mid), touch = 8.dp) { Picking.clear() }
    }
}


/**
 * What the mini player says over its line, between the times (2026-12-07, Bronson: the beat and the quality side by side, the quality
 * glowing so you know to click it): the beat as automix measured it, else the tempo and key read quickly (Tempos); then the format
 * heard, which opens the signal path in the player.
 */
@Composable
private fun BarFacts(n: Player.Now, onOpen: () -> Unit, first: Boolean = false) {
    if (n.song.station || n.song.episode) return
    val measured = Crossfade.endsOf(n.song.id) != null
    if (measured) BeatCounter(n.song.id, n.playing, Modifier)
    else {
        val read by androidx.compose.runtime.produceState<Tempos.Read?>(Tempos.kept(n.song.id), n.song.id) {
            value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching { Tempos.of(n.song) }.getOrNull() }
        }
        read?.takeIf { it.bpm > 0 }?.let { r -> BasicText("${Math.round(r.bpm)} BPM" + (r.key?.let { "  ·  ${it.camelot}" } ?: ""), style = pixel(12.sp, Ink.mid)) }
    }
    val heardNow by Player.heard.collectAsState()
    val h = heardNow?.takeIf { it.id == n.song.id }
    val word = h?.word ?: n.song.quality
    if (word.isNotEmpty()) GlowWord(word, h?.lossless == true, { PathAsk.up.value = true; onOpen() }, Modifier.padding(start = if (first && Crossfade.endsOf(n.song.id) == null && Tempos.kept(n.song.id) == null) 0.dp else 12.dp))
}

@Composable
private fun Around(a: Album, albums: List<Album>, open: (Page) -> Unit) = AroundOf(a.id, a.title, a.artist, albums, open)
