package app.ink.music

import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.border
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.clickable
import androidx.compose.ui.Alignment
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

/**
 * Settings, as the phone's are (2026-10-29): its
 * parts down the left, each its name big and a line saying how it stands (your phone, your music, sound, listening,
 * about); the one chosen beside them.
 */
@Composable
fun SettingsPage(showShelves: Boolean, onClose: () -> Unit) {
    var part by remember { mutableStateOf(if (showShelves) "the look" else Settings.last) }
    LaunchedEffect(part) { Settings.last = part }
    Column(Modifier.fillMaxSize()) {
        Close(onClose)
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize().padding(start = SIDE, end = SIDE, top = 16.dp)) {
        // a narrow window (an upright screen): the parts as words across the top, the part chosen the whole width under
        // them (the 340 column of parts left the settings a third of the window, 2026-11-09)
        val narrow = maxWidth < 860.dp
        val parts = @Composable {
            if (narrow) {
                BasicText("SETTINGS", style = headline(40.sp))
                Spacer(Modifier.height(14.dp))
                androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Settings.PARTS.forEach { p -> Word(p.uppercase(), headline(20.sp, if (p == part) Ink.ink else Ink.dim), touch = 4.dp) { part = p } }
                }
                Spacer(Modifier.height(28.dp))
            } else {
                // the parts' names alone, clean, nothing under them (2026-11-12; a line under each said how it stood, too
                // much writing, and with the big player under them keys and about were hidden); a window too short for
                // even these scrolls them
                Column(Modifier.width(340.dp).fillMaxHeight().scrollFaded(bottom = 16.dp)) {
                    BasicText("SETTINGS", style = headline(56.sp))
                    Spacer(Modifier.height(28.dp))
                    Settings.PARTS.forEach { p ->
                        Column(Modifier.fillMaxWidth().clickable(remember { MutableInteractionSource() }, indication = null, onClick = felt { part = p })
                            .padding(vertical = 10.dp)) {
                            BasicText(p.uppercase(), style = headline(30.sp, if (p == part) Ink.ink else Ink.dim))
                        }
                    }
                }
            }
        }
        val chosen = @Composable { m: Modifier ->
            val down = rememberScrollState()
            // the harness's `scroll N`: N hundred pixels down (for a screenshot of a lower row)
            val asked by Harness.scroll
            LaunchedEffect(asked) { if (asked > 0) down.scrollTo(asked * 100) }
            Column(m.feather(down as androidx.compose.foundation.gestures.ScrollableState, TOP_FADE).verticalScroll(down).padding(top = if (narrow) 0.dp else 12.dp, bottom = PLAYER_ROOM)) {
                Column(Modifier.widthIn(max = 640.dp)) {
                    // each setting a row: its name and what it's set to; a click opens its words (SettingRows)
                    val shelves = remember { Opened().apply { if (showShelves) name = "SHELVES" } }
                    val opened = remember(part) { if (showShelves && part == "the look") shelves else Opened() }
                    when (part) {
                        "your phone" -> {
                            val peers by SyncHub.peers.collectAsState()
                            // one paired: its name; more: how many (five names ran to two lines, 2026-11-12), named when opened
                            SettingRow("YOUR PHONE", when (peers.size) { 0 -> "pair it"; 1 -> peers[0].name.lowercase(); else -> "${peers.size} devices" }, opened) { PhoneSetting() }
                            RowsEnd()
                        }
                        "your music" -> {
                            val a by Server.account.collectAsState()
                            val who by TubeAccount.who.collectAsState()
                            val local = Library.songs.collectAsState().value.count { !it.server }
                            SettingRow("YOUR SERVER", a?.name?.lowercase() ?: "sign in", opened) { ServerSetting() }
                            val stale by TubeAccount.stale.collectAsState()
                            SettingRow("YOUTUBE MUSIC", if (stale) "signed out" else who?.name?.lowercase() ?: "sign in", opened) { YouTubeSetting() }
                            // youtube's music videos: shown, or songs only (SongsOnly)
                            val songsOnly by SongsOnly.on.collectAsState()
                            SettingRow("VIDEOS", if (songsOnly) "songs only" else "shown", opened) {
                                BasicText("new music videos on listen and artists' pages, youtube's videos in find", style = pixel(12.sp, Ink.mid))
                                Spacer(Modifier.height(10.dp))
                                Pick(listOf("shown" to !songsOnly, "songs only" to songsOnly)) { SongsOnly.set(it == 1) }
                            }
                            // extensions: your own addresses a song's stream is asked of first (the phone's; each off till turned on)
                            remember { Extensions.start() }
                            val ext by Extensions.sources.collectAsState()
                            val catalogDir = Home.dir
                            val auto = ProviderDirectory.auto(catalogDir)
                            var love by remember { mutableStateOf(auto.exists()) }
                            SettingRow("FLAC DOWNLOADS", if (love) "on like" else "manual", opened) {
                                DownloadFolder()
                                BasicText("when to download", style = pixel(14.sp, Ink.ink))
                                Pick(listOf("manual" to !love, "when I like a song" to love)) { choice ->
                                    if (choice == 1) auto.createNewFile() else auto.delete()
                                    love = auto.exists()
                                }
                                Spacer(Modifier.height(6.dp))
                                BasicText(if (love) "unliking keeps the file" else "choose Download FLAC in a song’s menu", style = pixel(12.sp, Ink.mid))
                                var panel by remember { mutableStateOf<Int?>(null) }
                                if (Local.on) {
                                    BasicText("only offline files and your server are used", style = pixel(12.sp, Ink.mid))
                                } else {
                                    val release by ProviderDirectory.current.collectAsState()
                                    var activeProviders by remember(release) { mutableStateOf(release.providers.count { it.enabled(catalogDir) }) }
                                    Spacer(Modifier.height(18.dp))
                                    val sources = if (activeProviders == 0) "sources" else "sources · $activeProviders on"
                                    Pick(listOf(sources to (panel == 0), "advanced" to (panel == 1))) {
                                        panel = if (panel == it) null else it
                                    }
                                    if (panel == 0) {
                                        Spacer(Modifier.height(6.dp))
                                        BasicText("optional catalogs receive song details and may use mobile data", style = pixel(12.sp, Ink.mid))
                                        release.providers.forEach { provider ->
                                            androidx.compose.runtime.key(provider) {
                                                Spacer(Modifier.height(14.dp))
                                                BasicText(provider.name.lowercase(), style = pixel(14.sp, Ink.ink))
                                                BasicText(provider.description.lowercase() + " · " + provider.host, style = pixel(12.sp, Ink.mid))
                                                var installed by remember { mutableStateOf(provider.installed(catalogDir)) }
                                                var on by remember { mutableStateOf(provider.enabled(catalogDir)) }
                                                val choices = if (installed) listOf("on" to on, "off" to !on, "remove" to false) else listOf("install" to false)
                                                Pick(choices) { choice ->
                                                    provider.set(catalogDir, when (choice) { 0 -> true; 1 -> false; else -> null })
                                                    installed = provider.installed(catalogDir)
                                                    on = provider.enabled(catalogDir)
                                                    activeProviders = release.providers.count { it.enabled(catalogDir) }
                                                }
                                            }
                                        }
                                    }
                                    if (panel == 1) {
                                        Spacer(Modifier.height(12.dp))
                                        var synced by remember { mutableStateOf(SyncedLikes.enabled(catalogDir)) }
                                        BasicText("likes from other devices", style = pixel(14.sp, Ink.ink))
                                        BasicText("sync new YouTube Music likes after sign-in. older likes are skipped.", style = pixel(12.sp, Ink.mid))
                                        Pick(listOf("on" to synced, "off" to !synced)) { choice ->
                                            SyncedLikes.set(catalogDir, choice == 0)
                                            synced = SyncedLikes.enabled(catalogDir)
                                            if (synced) TubeAccount.sync()
                                        }
                                        MornyeSetting(catalogDir)
                                        CloudSetting(catalogDir)
                                        Spacer(Modifier.height(14.dp))
                                        val updateScope = rememberCoroutineScope()
                                        val updates = ProviderDirectory.updates(catalogDir)
                                        var daily by remember { mutableStateOf(updates.exists()) }
                                        var status by remember { mutableStateOf("") }
                                        BasicText("catalog updates · v${release.version}", style = pixel(14.sp, Ink.ink))
                                        BasicText("check GitHub once a day when Ink starts", style = pixel(12.sp, Ink.mid))
                                        Pick(listOf("on" to daily, "off" to !daily, "check now" to false)) { choice ->
                                            if (choice < 2) {
                                                if (choice == 0) updates.createNewFile() else updates.delete()
                                                daily = updates.exists()
                                            } else if (status != "checking") {
                                                status = "checking"
                                                updateScope.launch {
                                                    status = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { ProviderDirectory.refresh(catalogDir) }
                                                }
                                            }
                                        }
                                        if (status.isNotEmpty()) BasicText(status, style = pixel(12.sp, Ink.mid))
                                    }
                                }
                                if (Local.on || panel == 1) {
                                    Spacer(Modifier.height(12.dp))
                                    BasicText("Navidrome", style = pixel(14.sp, Ink.ink))
                                    BasicText("share a writable folder inside your Navidrome music library. " +
                                        "mount the share on this computer. " +
                                        "choose it under save to, then scan your library after downloading.",
                                        style = pixel(12.sp, Ink.mid))
                                }
                            }
                            SettingRow("EXTENSIONS", if (ext.isEmpty()) "add one" else "${ext.count { it.on }} of ${ext.size} on", opened,
                                "your addons, asked first for a song") {
                                ExtensionsSetting()
                            }
                            SettingRow("YOUR FILES", "$local ${if (local == 1) "song" else "songs"}", opened) { FilesSetting() }
                            RowsEnd()
                        }
                        // how big everything's drawn first (it was under about, and nobody found it: "everything looks way too
                        // big", 2026-11-10)
                        "the look" -> {
                            val size by Size.chosen.collectAsState()
                            SettingRow("SIZE", size?.let(::pct) ?: "fit", opened) { SizeSetting() }
                            // the places shown in the rail (2026-11-11): lit, shown; a click hides or shows one
                            val hidden by Places.hidden.collectAsState()
                            SettingRow("PLACES", if (hidden.isEmpty()) "all" else "${PLACES.size - hidden.size} of ${PLACES.size}", opened,
                                "the places along the side; a click hides or shows one" + if (Local.wanted.collectAsState().value) ". just your music put ink, radio and podcasts away" else "") {
                                Pick(PLACES.map { it to (it !in hidden) }) { i -> Places.show(PLACES[i], PLACES[i] in hidden) }
                            }
                            // the place it opens on (#39, the phone's)
                            val first by Places.first.collectAsState()
                            SettingRow("OPENS ON", first, opened, "the place ink music opens to") {
                                Pick(PLACES.filter { it !in hidden }.map { it to (it == first) }) { i -> Places.opensOn(PLACES.filter { it !in hidden }[i]) }
                            }
                            // listen's shelves pinned or hidden (#38): the phone's the same, by sync
                            val pins by ShelfChoices.pinned.collectAsState()
                            val gone by ShelfChoices.hidden.collectAsState()
                            SettingRow("SHELVES", listOfNotNull(pins.size.takeIf { it > 0 }?.let { "$it pinned" }, gone.size.takeIf { it > 0 }?.let { "$it hidden" })
                                .joinToString(", ").ifEmpty { "as they come" }, opened,
                                "listen's shelves move with the hour and what you open. right-click one there to pin it to the top or hide it. your phone has the same") {
                                if (pins.isNotEmpty()) {
                                    BasicText("pinned, a click unpins", style = pixel(12.sp, Ink.mid), modifier = Modifier.padding(bottom = 6.dp))
                                    Pick(pins.map { (SHELF_NAMES[it] ?: it) to true }) { i -> ShelfChoices.pin(pins[i], false) }
                                }
                                if (gone.isNotEmpty()) {
                                    val g = gone.toList()
                                    BasicText("hidden, a click shows it again", style = pixel(12.sp, Ink.mid), modifier = Modifier.padding(top = if (pins.isNotEmpty()) 12.dp else 0.dp, bottom = 6.dp))
                                    Pick(g.map { (SHELF_NAMES[it] ?: it) to false }) { i -> ShelfChoices.hide(g[i], false) }
                                }
                            }
                            LookSetting(opened)
                            // under each sung line: its English, or how it sounds (Better Lyrics', a song in another language)
                            val under by Lyrics.under.collectAsState()
                            SettingRow("UNDER THE LYRICS", under, opened, "for a song in another language: its english, or how it sounds, under each line") {
                                Pick(Lyrics.UNDERS.map { it to (it == under) }) { Lyrics.under(Lyrics.UNDERS[it]) }
                            }
                        }
                        "sound" -> {
                            val sound by Player.sound.collectAsState()
                            val mode by Crossfade.mode.collectAsState()
                            val eq by Eq.state.collectAsState()
                            SettingRow("OUTPUT", listOfNotNull(if (sound.device == "auto") "the ${if (Home.mac) "mac" else "computer"}'s choice" else "its own",
                                if (sound.exclusive) "exact" else null, if (sound.even) "even volume" else "as recorded").joinToString(" · "), opened) { SoundSetting() }
                            SettingRow("TRANSITIONS", mode, opened) { TransitionsSetting() }
                            SettingRow("EQUALIZER", if (eq.on) eq.label.lowercase() else "off", opened) { EqualizerSetting() }
                            // how good a stream is (Quality; the phone's since 2026-10-26, its wifi and data one here)
                            val quality by Quality.chosen.collectAsState()
                            SettingRow("QUALITY", Quality.WORDS[quality], opened) {
                                BasicText("original, the file as it is: your server's flac stays flac; high, mp3 320; data saver, the smallest", style = pixel(12.sp, Ink.mid))
                                Spacer(Modifier.height(10.dp))
                                Pick(Quality.WORDS.mapIndexed { i, w -> w to (quality == i) }) { Quality.set(it) }
                            }
                            val similar by Player.radioMode.collectAsState()
                            SettingRow("SIMILAR SONGS", if (Local.on) Radio.Mode.OFFLINE.word else similar.word, opened) { SimilarSetting() }
                            val blocked by Blocked.kept.collectAsState()
                            val n = blocked.artists.size + blocked.songs.size
                            SettingRow("BLOCKED", if (n == 0) "none" else listOfNotNull(
                                blocked.artists.size.takeIf { it > 0 }?.let { "$it ${if (it == 1) "artist" else "artists"}" },
                                blocked.songs.size.takeIf { it > 0 }?.let { "$it ${if (it == 1) "song" else "songs"}" }).joinToString(" · "), opened) { BlockedSetting() }
                            RowsEnd()
                        }
                        // what's kept on this computer (2026-11-11: its own part, out of sound)
                        "offline" -> { OfflineRows(opened); RowsEnd() }
                        "listening" -> {
                            val hidden by Private.on.collectAsState()
                            val discord by Discord.on.collectAsState()
                            val lb by ListenBrainz.account.collectAsState()
                            val fm by LastFm.account.collectAsState()
                            SettingRow("PRIVATE LISTENING", if (hidden) "on" else "off", opened) { PrivateSetting() }
                            // your artists on tour near a city (OnTour): chosen by its name, never the computer's location
                            OnTour.start()
                            val tourPlace by OnTour.place.collectAsState()
                            SettingRow("ON TOUR", tourPlace?.name?.lowercase() ?: "pick your city", opened) { TourSetting() }
                            if (!Local.on) SettingRow("SKIP THE TALKING", if (SkipTalking.on.collectAsState().value) "on" else "off", opened) { SkipTalkingSetting() }
                            SettingRow("DISCORD", if (discord) "on" else "off", opened) { DiscordSetting() }
                            SettingRow("LISTENBRAINZ", lb?.user?.lowercase() ?: "connect", opened) { ListenBrainzSetting() }
                            if (LastFm.available) SettingRow("LAST.FM", fm?.name?.lowercase() ?: "connect", opened) { LastFmSetting() }
                            SettingRow("BACKUP", "save or put back", opened) { BackupSetting() }
                            RowsEnd()
                        }
                        "keys" -> KeysSetting()
                        else -> {
                            if (!Home.mac) { CloseSetting(); Spacer(Modifier.height(36.dp)) }
                            LocalSetting(); Spacer(Modifier.height(36.dp))
                            if (Home.windows) { TitleBarSetting(); Spacer(Modifier.height(36.dp)) }
                            if (Home.linux) { LinuxWindowSetting(); Spacer(Modifier.height(36.dp)) }
                            AboutSetting()
                        }
                    }
                }
            }
        }
        if (narrow) Column(Modifier.fillMaxSize()) { parts(); chosen(Modifier.weight(1f).fillMaxWidth()) }
        else Row(Modifier.fillMaxSize()) { parts(); Spacer(Modifier.width(56.dp)); chosen(Modifier.weight(1f).fillMaxHeight()) }
        }
    }
}

/** What closing the window does (Windows and Linux): the app quits, or the music plays on with ink music in the tray. */
@Composable
private fun CloseSetting() {
    val keep by Tucked.keep.collectAsState()
    SettingHead("CLOSING THE WINDOW")
    // no tray on this desktop: nothing to choose
    if (!Tucked.trayable) { BasicText("ink music quits, and the music with it (this desktop has no tray to wait in)", style = pixel(12.sp, Ink.mid)); return }
    BasicText(if (keep) "the music plays on: ink music waits in the tray, by the clock" else "ink music quits, and the music with it", style = pixel(12.sp, Ink.mid))
    Spacer(Modifier.height(12.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(26.dp)) {
        Word("quit", pixel(14.sp, if (!keep) Ink.ink else Ink.dim), touch = 8.dp) { Tucked.choose(false) }
        Word("keep playing in the tray", pixel(14.sp, if (keep) Ink.ink else Ink.dim), touch = 8.dp) { Tucked.choose(true) }
    }
}

/**
 * Local files only ([Local]): ink music kept to your files, your server, lyrics and your phone; everything else online
 * (YouTube Music, INK, radio, podcasts, videos, Discord, the catalogs' covers) never started, lighter on memory and the
 * network. Taken the whole way from the next time ink music opens. Said "just your music" since 2026-11-24 (issue 8,
 * the phone's JustYours the same idea): your server was always kept, and "local files" read as if it wasn't.
 */
@Composable
private fun LocalSetting() {
    val wanted by Local.wanted.collectAsState()
    SettingHead("JUST YOUR MUSIC")
    BasicText((if (wanted) "your files and your server, lyrics and your phone; nothing else online, lighter on memory"
        else "everything: youtube music, ink, radio, podcasts and the rest, with your files") +
        (if (wanted != Local.on) ". from the next time ink music opens" else ""), style = pixel(12.sp, Ink.mid))
    Spacer(Modifier.height(12.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(26.dp)) {
        Word("everything", pixel(14.sp, if (!wanted) Ink.ink else Ink.dim), touch = 8.dp) { Local.choose(false) }
        Word("just your music", pixel(14.sp, if (wanted) Ink.ink else Ink.dim), touch = 8.dp) { Local.choose(true) }
    }
}

/**
 * Windows: the window's top, ink's own black (Windows' buttons drawn on it) or Windows' own bar, as every app has it
 * (2026-11-10: on Windows 10 ink's wouldn't minimise from the taskbar, a Reddit report; there Windows' own is the first
 * choice). It's set as the window opens, so it changes the next time.
 */
@Composable
private fun TitleBarSetting() {
    var chosen by remember { mutableStateOf(InkTitle.wanted) }
    SettingHead("THE WINDOW'S TOP")
    BasicText((if (chosen == "ink") "ink's own, black to the top, windows' buttons on it" else "windows' own bar, as every app has it") +
        (if (chosen != (if (InkTitle.on) "ink" else "windows")) ". from the next time ink music opens" else ""), style = pixel(12.sp, Ink.mid))
    Spacer(Modifier.height(12.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(26.dp)) {
        Word("ink's", pixel(14.sp, if (chosen == "ink") Ink.ink else Ink.dim), touch = 8.dp) { InkTitle.choose("ink"); chosen = "ink" }
        Word("windows' own", pixel(14.sp, if (chosen == "windows") Ink.ink else Ink.dim), touch = 8.dp) { InkTitle.choose("windows"); chosen = "windows" }
    }
}

/**
 * Linux: ink's island (minimize, maximize, close on black) or the system's own frame, as the desktop does it ([Frameless]):
 * by the desktop till chosen here. Set as the window opens, so it changes the next time.
 */
@Composable
private fun LinuxWindowSetting() {
    var chosen by remember { mutableStateOf(Frameless.wanted ?: if (Frameless.framing) "ink" else "system") }
    SettingHead("THE WINDOW'S TOP")
    BasicText((if (chosen == "ink") "ink's own, black to the top, its buttons on it" else "your desktop's own, as every app has it") +
        (if (chosen != (if (Frameless.on) "ink" else "system")) ". from the next time ink music opens" else ""), style = pixel(12.sp, Ink.mid))
    Spacer(Modifier.height(12.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(26.dp)) {
        Word("ink's", pixel(14.sp, if (chosen == "ink") Ink.ink else Ink.dim), touch = 8.dp) { Frameless.choose("ink"); chosen = "ink" }
        Word("the desktop's", pixel(14.sp, if (chosen == "system") Ink.ink else Ink.dim), touch = 8.dp) { Frameless.choose("system"); chosen = "system" }
    }
}

/**
 * The keys the window answers to, written down (2026-11-09): on Windows and Linux there's no menu bar to show them,
 * so Ctrl F, Ctrl Shift M and the rest were found by chance or not at all. The Mac's are in its menus.
 */
@Composable
private fun KeysSetting() {
    SettingHead("KEYS")
    BasicText("anywhere in the window, but while you type in find", style = pixel(12.sp, Ink.mid))
    for ((head, keys) in Settings.KEYS) {
        Spacer(Modifier.height(22.dp))
        BasicText(head, style = pixel(12.sp, Ink.dim))
        Spacer(Modifier.height(6.dp))
        keys.forEach { (key, what) ->
            Row(Modifier.padding(vertical = 3.dp)) {
                BasicText(key, style = pixel(13.sp), modifier = Modifier.width(180.dp))
                BasicText(what, style = pixel(13.sp, Ink.mid))
            }
        }
    }
}

/** The settings' parts, and how each stands in a line. */
object Settings {
    val PARTS = listOf("your phone", "your music", "the look", "sound", "offline", "listening") + (if (Home.mac) emptyList() else listOf("keys")) + "about"

    /** The window's keys (Main's App), as the keys part says them: Ctrl's first, then the plain ones. */
    val KEYS = listOf(
        "playing" to listOf(
            "space" to "play, pause", "ctrl →  ctrl ←" to "next, back", "→  ←" to "10 seconds on, back",
            "↑  ↓" to "louder, quieter", "ctrl s" to "shuffle", "ctrl r" to "repeat: all, one, off",
        ),
        "going" to listOf(
            "ctrl 1 to 8" to PLACES.joinToString(", "), "ctrl f" to "find", "ctrl ," to "settings", "ctrl y" to "your year",
            "ctrl [  esc" to "back",
        ),
        "seeing" to listOf(
            "ctrl 0" to "the player", "ctrl shift f" to "the player, full screen", "ctrl shift m" to "the mini player",
            "ctrl l" to "lyrics", "ctrl u" to "up next", "ctrl p" to "play on", "ctrl \\" to "what's playing beside, or along the foot",
            "ctrl shift \\" to "the places beside, or folded in", "ctrl =  ctrl -" to "bigger, smaller",
        ),
    )
    /** The part last open, for the next time (this run). */
    var last = "your music"
}

/** Your server: signed in, its name, where, how many songs, read again or sign out; else signing in. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun ServerSetting() {
    val account by Server.account.collectAsState()
    val count by Server.count.collectAsState()
    val syncing by Server.syncing.collectAsState()
    SettingHead("YOUR SERVER")
    val a = account
    if (a == null) {
        BasicText("navidrome, or any subsonic server: its songs, played from it", style = pixel(12.sp, Ink.mid))
        Spacer(Modifier.height(16.dp))
        SignIn()
    } else {
        BasicText(
            listOf(a.name.lowercase(), a.base.removePrefix("http://").removePrefix("https://").lowercase(),
                if (syncing) "reading" else "$count songs").joinToString(" · "),
            style = pixel(12.sp, Ink.mid),
        )
        // its libraries, one or all (Navidrome's; shown only when it has more than one)
        val folders by Server.folders.collectAsState()
        val folder by Server.folder.collectAsState()
        if (folders.size > 1) {
            Spacer(Modifier.height(16.dp))
            BasicText("library", style = pixel(12.sp, Ink.mid))
            Spacer(Modifier.height(6.dp))
            FlowRow(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Word("all", pixel(14.sp, if (folder == null) Ink.ink else Ink.dim), Modifier.padding(end = 26.dp), touch = 8.dp) { Server.choose(null) }
                folders.forEach { (id, name) ->
                    Word(name.lowercase(), pixel(14.sp, if (folder == id) Ink.ink else Ink.dim), Modifier.padding(end = 26.dp), touch = 8.dp) { Server.choose(id) }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Word("read again", pixel(14.sp), touch = 8.dp) { Server.sync() }
        Word("sign out", pixel(14.sp, Ink.mid), touch = 8.dp) { Server.signOut() }
    }
}

/** Your files: the folders they're read from (each one let go of, beside the last), how many, another, or read again. */
@Composable
private fun FilesSetting() {
    SettingHead("YOUR FILES")
    val at by Library.folderAt.collectAsState()
    val local = Library.songs.collectAsState().value.count { !it.server }
    val folders = remember(at) { Library.folders }
    BasicText(remember(at, local) { "every song in ${if (folders.size == 1) "this folder" else "these ${folders.size} folders"} · $local songs" }, style = pixel(12.sp, Ink.mid))
    Spacer(Modifier.height(12.dp))
    for (f in folders) Row(verticalAlignment = Alignment.CenterVertically) {
        BasicText(Library.said(f), style = pixel(14.sp), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false).padding(vertical = 8.dp))
        if (folders.size > 1) { Spacer(Modifier.width(16.dp)); Word("remove", pixel(12.sp, Ink.mid), touch = 8.dp) { Library.remove(f) } }
    }
    Spacer(Modifier.height(8.dp))
    Word("add a folder", pixel(14.sp), touch = 8.dp) { chooseFolder { Library.add(it) } }
    Word("read again", pixel(14.sp, Ink.mid), touch = 8.dp) { Library.scan() }
    // the covers kept on the computer: how much room, and those not looked at for a month let go (they come again)
    var room by remember { mutableStateOf(-1L) }
    var said by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(said) { room = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { Covers.room() } }
    Spacer(Modifier.height(14.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        BasicText(if (room < 0) "covers" else "covers kept: ${room / 1_048_576} mb", style = pixel(12.sp, Ink.mid))
        Spacer(Modifier.width(20.dp))
        Word(said ?: "clean up", pixel(14.sp, Ink.mid), touch = 8.dp) {
            kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch { val f = Covers.cleanUp(); said = "${f / 1_048_576} mb freed" }
        }
    }
    BasicText("those not seen for a month; they come again when they're wanted", style = pixel(12.sp, Ink.dim))
}

/** About: who made this, that it's free and open, the build; ink, from its makers, said once and plainly. */
@Composable
private fun AboutSetting() {
    SettingHead("INK MUSIC")
    BasicText("free and open, gpl-3.0. no ads, no account, nothing sold", style = pixel(12.sp, Ink.mid))
    if (Keys.version.isNotEmpty()) BasicText("version ${Keys.version}", style = pixel(12.sp, Ink.mid), modifier = Modifier.padding(top = 4.dp))
    if (Keys.build.isNotEmpty()) BasicText("build ${Keys.build}", style = pixel(12.sp, Ink.dim), modifier = Modifier.padding(top = 4.dp))
    // looking for a newer one now, and what it found (the update itself shown here to take)
    if (Updates.manual) {
        val said by Updates.said.collectAsState()
        val offer by Updates.offer.collectAsState()
        Word("check for an update", pixel(12.sp), Modifier.padding(top = 6.dp), touch = 8.dp) { Updates.check(now = true) }
        said?.let { BasicText(it, style = pixel(12.sp, Ink.mid), modifier = Modifier.padding(top = 2.dp)) }
        offer?.let { Spacer(Modifier.height(14.dp)); UpdateCard(it) }
    }
    Spacer(Modifier.height(10.dp))
    Word("the code", pixel(14.sp, Ink.mid), touch = 8.dp) { browse("https://github.com/inkappdev/ink-music") }
    // something wrong: what ink music noticed, copied to paste in a message (Report; nothing sent)
    var copied by remember { mutableStateOf(false) }
    Spacer(Modifier.height(14.dp))
    BasicText("something not working? this copies what ink music noticed, to paste in a message to us. " +
        "no passwords or sign-ins, and nothing is sent", style = pixel(12.sp, Ink.mid))
    Word(if (copied) "copied" else "copy a report", pixel(14.sp), touch = 8.dp) { copyText(Report.text()); copied = true }
    // a coffee, offered once and quietly
    Spacer(Modifier.height(14.dp))
    BasicText("free, always. if ink music makes your day a little better:", style = pixel(12.sp, Ink.mid))
    Word("buy us a coffee", pixel(14.sp), touch = 8.dp) { browse(Coffee.PAGE) }
    Spacer(Modifier.height(36.dp))
    // the funnel: said once, plainly, never a nag
    SettingHead("FROM THE MAKERS OF INK")
    BasicText("ink is a launcher for people who listen: your phone as words, your music on your home screen", style = pixel(12.sp, Ink.mid))
    Spacer(Modifier.height(10.dp))
    Word("inkhome.app", pixel(14.sp), touch = 8.dp) { browse("https://inkhome.app") }
}

/** Signing in to your server: its address, your name and password; what went wrong, said plainly. */
@Composable
internal fun SignIn() {
    val scope = rememberCoroutineScope()
    var address by remember { mutableStateOf("") }
    var user by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var trying by remember { mutableStateOf(false) }
    var said by remember { mutableStateOf<String?>(null) }
    fun go() {
        if (trying || address.isBlank() || user.isBlank()) return
        trying = true; said = null
        scope.launch {
            said = when (Server.signIn(address, user, password)) {
                Server.SignIn.OK -> { password = ""; null }
                Server.SignIn.WRONG -> "that name and password weren't right"
                Server.SignIn.UNREACHABLE ->
                    if (Home.mac) "couldn't reach it. is the address right? a mac asks first: allow ink music on your local network (system settings, privacy and security, local network)"
                    else "couldn't reach it. is the address right, and this computer on the same network?"
                Server.SignIn.NOT_A_SERVER -> "something answered, but not a subsonic server"
            }
            trying = false
        }
    }
    Column {
        Field("address", address, { address = it }, "192.168.1.10:4533", onEnter = ::go)
        Field("name", user, { user = it }, "", onEnter = ::go)
        Field("password", password, { password = it }, "", secret = true, onEnter = ::go)
        Spacer(Modifier.height(10.dp))
        said?.let { BasicText(it, style = pixel(12.sp, Ink.ink)); Spacer(Modifier.height(10.dp)) }
        Word(if (trying) "SIGNING IN" else "SIGN IN", headline(40.sp, if (trying) Ink.mid else Ink.ink), touch = 10.dp) { go() }
    }
}

/** A word to type: its name above, a hairline under; in Archivo as typed (an address is case sensitive). */
@Composable
internal fun Field(name: String, value: String, onValue: (String) -> Unit, hint: String, secret: Boolean = false, onEnter: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
        BasicText(name, style = pixel(12.sp, Ink.mid))
        Spacer(Modifier.height(6.dp))
        Box {
            if (value.isEmpty() && hint.isNotEmpty()) BasicText(hint, style = headline(18.sp, Ink.dim))
            BasicTextField(
                value, onValue, singleLine = true, textStyle = headline(18.sp), cursorBrush = SolidColor(Ink.ink),
                visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
                modifier = Modifier.fillMaxWidth().typing().onPreviewKeyEvent { k ->
                    if (k.type == KeyEventType.KeyDown && k.key == Key.Enter) { onEnter(); true } else false
                },
            )
        }
        Spacer(Modifier.height(8.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.line))
    }
}

/** ListenBrainz: your user token, tried and kept; then whose it is (disconnect forgets it). */
@Composable
private fun ListenBrainzSetting() {
    val scope = rememberCoroutineScope()
    val account by ListenBrainz.account.collectAsState()
    var brought by remember { mutableStateOf(ListenBrainz.brought(Home.dir)) }
    var bringing by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(account) { if (account != null) repeat(20) { if (brought != null) return@LaunchedEffect; kotlinx.coroutines.delay(1_000); brought = ListenBrainz.brought(Home.dir) } }
    SettingHead("LISTENBRAINZ")
    val a = account
    if (a == null) {
        var token by remember { mutableStateOf("") }
        var trying by remember { mutableStateOf(false) }
        var said by remember { mutableStateOf<String?>(null) }
        fun go() {
            if (trying || token.isBlank()) return
            trying = true; said = null
            scope.launch {
                said = when (ListenBrainz.connect(Home.dir, token)) {
                    // connected: your listening there brought in at once (Fresh)
                    ListenBrainz.Connect.OK -> { token = ""; ListenBrainz.account.value?.let { Fresh.bringIn(it.user, brainz = true) }; null }
                    ListenBrainz.Connect.WRONG -> "listenbrainz didn't know that token"
                    ListenBrainz.Connect.UNREACHABLE -> "couldn't reach listenbrainz. try again in a moment"
                }
                trying = false
            }
        }
        BasicText("what you play, kept as your listening history on listenbrainz.org: open, and yours. " +
            "your user token is on its settings page", style = pixel(12.sp, Ink.mid))
        Spacer(Modifier.height(4.dp))
        Word("listenbrainz.org/settings", pixel(13.sp, Ink.mid), touch = 8.dp) { browse("https://listenbrainz.org/settings/") }
        Spacer(Modifier.height(10.dp))
        Field("user token", token, { token = it }, "", secret = true, onEnter = ::go)
        said?.let { BasicText(it, style = pixel(12.sp, Ink.ink)); Spacer(Modifier.height(10.dp)) }
        Word(if (trying) "CONNECTING" else "CONNECT", headline(40.sp, if (trying) Ink.mid else Ink.ink), touch = 10.dp) { go() }
        // or only your name: what you've played there brought in, nothing sent (2026-11-11)
        var name by remember { mutableStateOf("") }
        Spacer(Modifier.height(18.dp))
        Field("or your listenbrainz name", name, { name = it }, "", onEnter = {})
        Word(if (bringing) "bringing your listening in" else "bring my listening in, by name", pixel(14.sp, Ink.mid), touch = 8.dp) {
            if (bringing || name.isBlank()) return@Word
            bringing = true; said = null
            Fresh.bringIn(name, brainz = true) { b -> bringing = false; said = if (b == null) "listenbrainz has no listening worked out under that name yet" else null; brought = b }
        }
    } else {
        BasicText(a.user.lowercase(), style = pixel(13.sp))
        BasicText("every song you play, but radio", style = pixel(12.sp, Ink.mid))
        Spacer(Modifier.height(8.dp))
        Word("disconnect", pixel(14.sp, Ink.mid), touch = 8.dp) { ListenBrainz.disconnect(Home.dir); SyncHub.kept.signed("listenbrainz", System.currentTimeMillis()) }
    }
    brought?.let { b ->
        Spacer(Modifier.height(14.dp))
        BasicText("${b.artists.size} artists from ${b.user.lowercase()}'s listening, brought in, so INK knows you from the first day", style = pixel(12.sp, Ink.mid))
        Spacer(Modifier.height(6.dp))
        Word("let them go", pixel(14.sp, Ink.mid), touch = 8.dp) { ListenBrainz.forget(Home.dir); brought = null; Fresh.build() }
    }
}

/** A backup (Backup): saved to a zip, or put back from one. */
@Composable
private fun BackupSetting() {
    val scope = rememberCoroutineScope()
    var said by remember { mutableStateOf<String?>(null) }
    SettingHead("BACKUP")
    BasicText("your settings, sign-ins, loves, lists and what you've heard, in one file. it holds your sign-ins: keep it somewhere safe", style = pixel(12.sp, Ink.mid))
    Spacer(Modifier.height(10.dp))
    Row {
        Word("save a backup", pixel(14.sp), Modifier.padding(end = 26.dp), touch = 8.dp) {
            val f = Backup.choose(saving = true) ?: return@Word
            said = runCatching { Backup.save(f) }.fold({ "saved, $it files" }, { "couldn't save it there" })
        }
        Word("put one back", pixel(14.sp), touch = 8.dp) {
            val f = Backup.choose(saving = false) ?: return@Word
            said = when (val b = runCatching { Backup.restore(f) }.getOrNull()) {
                null -> "couldn't read it"
                Backup.Back.NotOurs -> "that isn't an ink music backup"
                Backup.Back.Phone -> "that's a phone's backup: put it back on the phone"
                is Backup.Back.Done -> { scope.launch { kotlinx.coroutines.delay(1_800); Backup.end() }; "put back. ink music closes now: open it again" }
            }
        }
    }
    said?.let { BasicText(it, style = pixel(12.sp, Ink.ink), modifier = Modifier.padding(top = 10.dp)) }
}

/** Last.fm: your name and password swapped for a session (the password not kept); then whose it is. */
@Composable
private fun LastFmSetting() {
    val scope = rememberCoroutineScope()
    val account by LastFm.account.collectAsState()
    var brought by remember { mutableStateOf(LastFm.brought(Home.dir)) }
    var bringing by remember { mutableStateOf(false) }
    // connected just now: brought in meanwhile, read again when it lands
    androidx.compose.runtime.LaunchedEffect(account) { if (account != null) repeat(20) { if (brought != null) return@LaunchedEffect; kotlinx.coroutines.delay(1_000); brought = LastFm.brought(Home.dir) } }
    SettingHead("LAST.FM")
    val a = account
    if (a == null) {
        var name by remember { mutableStateOf("") }
        var password by remember { mutableStateOf("") }
        var trying by remember { mutableStateOf(false) }
        var said by remember { mutableStateOf<String?>(null) }
        fun go() {
            if (trying || name.isBlank() || password.isBlank()) return
            trying = true; said = null
            scope.launch {
                said = when (LastFm.connect(Home.dir, name, password)) {
                    // connected: your listening there brought in at once, so INK knows you from today
                    LastFm.Connect.OK -> { password = ""; Fresh.bringIn(name); null }
                    LastFm.Connect.WRONG -> "last.fm didn't take that name and password"
                    LastFm.Connect.UNREACHABLE -> "couldn't reach last.fm. try again in a moment"
                }
                trying = false
            }
        }
        BasicText("scrobble what you play to last.fm. your password goes to last.fm once, and isn't kept here", style = pixel(12.sp, Ink.mid))
        Spacer(Modifier.height(10.dp))
        Field("name", name, { name = it }, "", onEnter = ::go)
        Field("password", password, { password = it }, "", secret = true, onEnter = ::go)
        said?.let { BasicText(it, style = pixel(12.sp, Ink.ink)); Spacer(Modifier.height(10.dp)) }
        Word(if (trying) "CONNECTING" else "CONNECT", headline(40.sp, if (trying) Ink.mid else Ink.ink), touch = 10.dp) { go() }
        // or only your name: what you've played there brought in, nothing scrobbled (2026-11-11)
        Spacer(Modifier.height(10.dp))
        Word(if (bringing) "bringing your listening in" else "or just bring my listening in, by name", pixel(14.sp, Ink.mid), touch = 8.dp) {
            if (bringing || name.isBlank()) { if (name.isBlank()) said = "your last.fm name first"; return@Word }
            bringing = true; said = null
            Fresh.bringIn(name) { b -> bringing = false; said = if (b == null) "last.fm has no listening under that name" else null; brought = b }
        }
    } else {
        BasicText(a.name.lowercase(), style = pixel(13.sp))
        BasicText("every song you play, but radio", style = pixel(12.sp, Ink.mid))
        Spacer(Modifier.height(8.dp))
        Word("disconnect", pixel(14.sp, Ink.mid), touch = 8.dp) { LastFm.disconnect(Home.dir); SyncHub.kept.signed("lastfm", System.currentTimeMillis()) }
    }
    // what's been brought in from there, and a way to let it go
    brought?.let { b ->
        Spacer(Modifier.height(14.dp))
        BasicText("${b.artists.size} artists from ${b.user.lowercase()}'s listening, brought in, so INK knows you from the first day", style = pixel(12.sp, Ink.mid))
        Spacer(Modifier.height(6.dp))
        Word("let them go", pixel(14.sp, Ink.mid), touch = 8.dp) { LastFm.forget(Home.dir); brought = null; Fresh.build() }
    }
}

/** A page in the browser. */
fun browse(url: String) {
    runCatching { java.awt.Desktop.getDesktop().browse(java.net.URI(url)) }
}

/** An output that's a DAC by its name: USB audio, or a maker of them (a computer's own outputs say speakers, hdmi, analog). */
internal fun looksLikeDac(name: String): Boolean = Regex(
    "usb|\\bdac\\b|fiio|topping|schiit|\\bifi\\b|ifi audio|dragonfly|moondrop|khadas|smsl|cayin|hiby|ibasso|astell|\\bchord\\b|" +
        "\\brme\\b|focusrite|scarlett|\\bmotu\\b|audient|steinberg|apogee|cambridge audio|denafrips|gustard|\\bjds\\b|questyle|shanling|tempotec|xduoo",
    RegexOption.IGNORE_CASE).containsMatchIn(name)

/**
 * Where the sound goes: each output there is (lit is chosen; "this mac's choice" follows what the Mac's set to), and
 * alone or shared. Alone (exclusive), nothing else plays through it and a Mac sets it to the file's own sample rate.
 */
@Composable
private fun SoundSetting() {
    val sound by Player.sound.collectAsState()
    val outputs = remember { Player.outputs() }
    SettingHead("SOUND")
    BasicText("where it plays, and whether it reaches it exact", style = pixel(12.sp, Ink.mid))
    Spacer(Modifier.height(12.dp))
    // a dac plugged in and not played exact (2026-11-24: full quality made easy for anyone with one): said, one word to it
    val dac = outputs.firstOrNull { (name, said) -> name != "auto" && looksLikeDac(said.ifEmpty { name }) }
    if (dac != null && !(sound.exclusive && sound.device == dac.first)) {
        BasicText("${dac.second.lowercase().ifEmpty { "a dac" }} looks like a dac. exact sends it every song at its own rate, untouched",
            style = pixel(12.sp, Ink.ink))
        Pill("PLAY EXACT", Modifier.padding(top = 6.dp, bottom = 14.dp), filled = true) {
            Player.sound(sound.copy(device = dac.first, exclusive = true))
        }
    }
    outputs.forEach { (name, said) ->
        val label = if (name == "auto") "the ${if (Home.mac) "mac" else "computer"}'s choice" else said.lowercase().ifEmpty { name }
        Word(label, pixel(14.sp, if (sound.device == name) Ink.ink else Ink.dim), touch = 6.dp) { Player.sound(sound.copy(device = name)) }
    }
    Spacer(Modifier.height(16.dp))
    androidx.compose.foundation.layout.Row {
        Word("shared", pixel(14.sp, if (!sound.exclusive) Ink.ink else Ink.dim), androidx.compose.ui.Modifier.padding(end = 26.dp), touch = 8.dp) {
            Player.sound(sound.copy(exclusive = false))
        }
        Word("exact", pixel(14.sp, if (sound.exclusive) Ink.ink else Ink.dim), touch = 8.dp) { Player.sound(sound.copy(exclusive = true)) }
    }
    Spacer(Modifier.height(6.dp))
    BasicText(
        if (sound.exclusive) (if (Home.linux) "each song at its own rate (pipewire follows it while ink music's the only thing playing), "
            else "nothing else plays through it meanwhile; each song at its own rate, ") +
            "nothing changed on the way: even volume, the equalizer and automix rest. keep the volume at 100 and turn it down on the dac"
        else "mixed with everything else the ${if (Home.mac) "mac" else "computer"} plays, at its own sample rate",
        style = pixel(12.sp, Ink.mid),
    )
    // the output refused this run (Player.outputFailed): said, lit
    val trouble by Player.outputTrouble.collectAsState()
    trouble?.let { BasicText(it, style = pixel(12.sp, Ink.ink), modifier = Modifier.padding(top = 6.dp)) }
    Spacer(Modifier.height(16.dp))
    androidx.compose.foundation.layout.Row {
        Word("even volume", pixel(14.sp, if (sound.even && !sound.measured) Ink.ink else Ink.dim), androidx.compose.ui.Modifier.padding(end = 26.dp), touch = 8.dp) {
            Player.sound(sound.copy(even = true, measured = false))
        }
        Word("measured", pixel(14.sp, if (sound.measured) Ink.ink else Ink.dim), androidx.compose.ui.Modifier.padding(end = 26.dp), touch = 8.dp) {
            Player.sound(sound.copy(measured = true))
        }
        Word("as recorded", pixel(14.sp, if (!sound.even && !sound.measured) Ink.ink else Ink.dim), touch = 8.dp) { Player.sound(sound.copy(even = false, measured = false)) }
    }
    Spacer(Modifier.height(6.dp))
    BasicText(
        when {
            sound.measured -> "every song measured as it plays: the loud ones down, the quiet ones up, tagged or not"
            sound.even -> "every record as loud as the next, by the files' own replaygain tags"
            else -> "each file at the level it was made"
        },
        style = pixel(12.sp, Ink.mid),
    )
    // measured: to what level
    if (sound.measured) androidx.compose.foundation.layout.Row(Modifier.padding(top = 8.dp)) {
        listOf(-18 to "quieter", -14 to "normal", -11 to "louder").forEach { (lufs, word) ->
            Word(word, pixel(14.sp, if (sound.target == lufs) Ink.ink else Ink.dim), androidx.compose.ui.Modifier.padding(end = 26.dp), touch = 8.dp) {
                Player.sound(sound.copy(target = lufs))
            }
        }
    }
    Spacer(Modifier.height(6.dp))
    BasicText("alone, as recorded, at volume 100: the file's samples reach the output unchanged", style = pixel(12.sp, Ink.mid))
}

/**
 * A folder picked in the system's own way (the Mac's open panel, Windows' own picker, both folders only; Swing's
 * elsewhere); [picked] isn't called if it's cancelled.
 */
/** Songs chosen from the computer, as many as wanted at once (the system's own file picker). */
internal fun chooseFiles(picked: (List<java.io.File>) -> Unit) {
    val d = java.awt.FileDialog(null as java.awt.Frame?, "Add songs", java.awt.FileDialog.LOAD)
    d.isMultipleMode = true
    d.isVisible = true
    d.files.toList().takeIf { it.isNotEmpty() }?.let(picked)
}

internal fun chooseFolder(picked: (java.io.File) -> Unit) {
    if (Home.windows) return WinFolder.choose("Your music", Library.folder, ::swingFolder, picked)
    (if (Home.mac) macFolder() else swingFolder())?.let(picked)
}

private fun macFolder(): java.io.File? {
    System.setProperty("apple.awt.fileDialogForDirectories", "true")
    val d = java.awt.FileDialog(null as java.awt.Frame?, "Your music", java.awt.FileDialog.LOAD)
    d.isVisible = true
    System.setProperty("apple.awt.fileDialogForDirectories", "false")
    return d.file?.let { java.io.File(d.directory, it) }
}

private fun swingFolder(): java.io.File? {
    val c = javax.swing.JFileChooser(Library.folder).apply { fileSelectionMode = javax.swing.JFileChooser.DIRECTORIES_ONLY; dialogTitle = "Your music" }
    return if (c.showOpenDialog(null) == javax.swing.JFileChooser.APPROVE_OPTION) c.selectedFile else null
}

/**
 * Waiting for the phone ([TubeAccount.await]): the QR code (2026-11-12: the phone's camera on it, and nothing typed),
 * the code beside it for a phone without a camera or an ink music from before, the address, cancel. Under your phone
 * and under youtube music, wherever it was started.
 */
@Composable
private fun Waiting(c: String) {
    val link by TubeAccount.link.collectAsState()
    val where by TubeAccount.at.collectAsState()
    // as few words as can be (2026-11-12): the code for the camera, the number and the address small beside it
    BasicText("point your phone's camera here", style = pixel(12.sp, Ink.mid))
    Spacer(Modifier.height(14.dp))
    Row(verticalAlignment = Alignment.Bottom) {
        link?.let { QrCode(it, Modifier.size(184.dp)); Spacer(Modifier.width(24.dp)) }
        Column(Modifier.weight(1f)) {
            BasicText(c, style = headline(44.sp, Ink.mid), maxLines = 1)
            where?.let { BasicText(it, style = pixel(12.sp, Ink.mid)) }
        }
    }
    LetIn()
    Spacer(Modifier.height(10.dp))
    Word("cancel", pixel(14.sp, Ink.mid), touch = 8.dp) { TubeAccount.stop() }
}

/**
 * YouTube Music: signed in from the phone (the computer has no browser of its own to sign in with). Waiting, the code
 * to type on the phone, big; signed in, who, how much was read, read again or sign out.
 */
@Composable
private fun YouTubeSetting() {
    val who by TubeAccount.who.collectAsState()
    val code by TubeAccount.code.collectAsState()
    val said by TubeAccount.said.collectAsState()
    val lists by TubeAccount.playlists.collectAsState()
    val liked by TubeAccount.liked.collectAsState()
    SettingHead("YOUTUBE MUSIC")
    val w = who
    val c = code
    when {
        // the code and its QR here too: pairing started here showed them only under your phone, a part away (2026-11-12)
        c != null -> Waiting(c)
        w == null -> {
            BasicText("your playlists, liked songs and mixes, and radio made as you, from your own account. " +
                "signed in from your phone: a computer has no youtube sign-in page of its own here. " +
                "ink music isn't youtube's own app, and google could, rarely, mind one being used", style = pixel(12.sp, Ink.mid))
            Spacer(Modifier.height(10.dp))
            Pill("SIGN IN FROM YOUR PHONE", filled = true) { TubeAccount.await() }
            BasicText("pairing your phone (your phone, on the left) does it too", style = pixel(12.sp, Ink.mid), modifier = Modifier.padding(top = 4.dp))
        }
        else -> {
            BasicText(listOf(w.name, w.handle).filter { it.isNotEmpty() }.joinToString("   ").lowercase(), style = pixel(13.sp))
            val uploads by TubeAccount.uploads.collectAsState()
            BasicText("${lists.size} ${if (lists.size == 1) "playlist" else "playlists"}   ${liked.size} liked songs" +
                (if (uploads.isEmpty()) "" else "   %,d ${if (uploads.size == 1) "upload" else "uploads"}".format(uploads.size)), style = pixel(12.sp, Ink.mid))
            // your uploads play only signed in, their stream's challenges worked out by a javascript runtime on the computer
            // (Solve): with none, said where you'd look
            if (uploads.isNotEmpty()) {
                val runs by androidx.compose.runtime.produceState<Boolean?>(null) { value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { Solve.runtime != null } }
                if (runs == false) BasicText("your uploads play here once deno or node is installed (they're private, so they're " +
                    "played as you, and that takes one to work out)", style = pixel(12.sp, Ink.ink), modifier = Modifier.padding(top = 4.dp))
            }
            // the sign-in from the phone gone stale here: what was read last is kept, and how to have it back
            val problem by TubeAccount.problem.collectAsState()
            if (TubeAccount.stale.collectAsState().value) BasicText("youtube music answered this computer as signed out. your lists and " +
                "likes are as last read, and it tries again on its own. if it keeps on, sign out of youtube music on your phone, " +
                "sign in again there, and pair again", style = pixel(12.sp, Ink.ink), modifier = Modifier.padding(top = 6.dp))
            // why the last read failed, as it said: a listener can tell us
            problem?.let { BasicText("last read: $it".lowercase(), style = pixel(12.sp, Ink.mid), modifier = Modifier.padding(top = 4.dp)) }
            BasicText("youtube songs you play here go in your history there, as in its own app", style = pixel(12.sp, Ink.mid))
            Spacer(Modifier.height(10.dp))
            Word("read again", pixel(14.sp), touch = 8.dp) { TubeAccount.sync(fresh = true) }
            Word("sign out", pixel(14.sp, Ink.mid), touch = 8.dp) { TubeAccount.signOut() }
        }
    }
}

/**
 * Your phone (2026-10-29): paired once by the code, then the two kept in
 * step on the wifi ([SyncHub]): what you've heard, loves, sign-ins, what each was playing. Waiting, the code big;
 * paired, each phone and when it was last in step, forget it.
 */
@Composable
private fun PhoneSetting() {
    val peers by SyncHub.peers.collectAsState()
    val code by TubeAccount.code.collectAsState()
    val said by TubeAccount.said.collectAsState()
    SettingHead("YOUR PHONE")
    val c = code
    when {
        c != null -> Waiting(c)
        peers.isEmpty() -> {
            BasicText("pair it once, and this computer is signed in to what your phone is (your server, youtube music, listenbrainz), " +
                "and the two keep in step on your wifi from then on: what you've heard, what you love, what you were playing. " +
                "nothing goes through anyone else", style = pixel(12.sp, Ink.mid))
            Spacer(Modifier.height(10.dp))
            Pill("PAIR YOUR PHONE", filled = true) { TubeAccount.await() }
        }
        else -> {
            // a minute's tick, so "a minute ago" moves on
            val tick by androidx.compose.runtime.produceState(System.currentTimeMillis()) { while (true) { kotlinx.coroutines.delay(30_000); value = System.currentTimeMillis() } }
            peers.forEach { p ->
                Row(verticalAlignment = Alignment.Bottom) {
                    Column(Modifier.weight(1f)) {
                        BasicText(p.name.uppercase(), style = headline(20.sp))
                        BasicText(if (p.seen == 0L) (if (p.hub) "paired through your phone" else "paired, not in step yet") else "in step " + ago(tick - p.seen), style = pixel(12.sp, Ink.mid))
                    }
                    Word("forget", pixel(13.sp, Ink.mid), touch = 8.dp) { SyncHub.forget(p.id) }
                }
                Spacer(Modifier.height(8.dp))
            }
            BasicText("on the same wifi they keep in step by themselves, every minute the phone's app is open", style = pixel(12.sp, Ink.mid))
            Spacer(Modifier.height(10.dp))
            Word("pair another", pixel(14.sp, Ink.mid), touch = 8.dp) { TubeAccount.await() }
        }
    }
    said?.let { BasicText(it, style = pixel(12.sp, Ink.mid), modifier = Modifier.padding(top = 8.dp)) }
    // the computer's firewall keeping the phone out, and the way in (Firewall): here when not waiting (Waiting has its own)
    if (c == null) LetIn()
}

/** "just now", "4 minutes ago", "2 hours ago", "3 days ago". */
fun ago(ms: Long): String = when {
    ms < 60_000 -> "just now"
    ms < 3_600_000 -> (ms / 60_000).let { "$it ${if (it == 1L) "minute" else "minutes"} ago" }
    ms < 86_400_000 -> (ms / 3_600_000).let { "$it ${if (it == 1L) "hour" else "hours"} ago" }
    else -> (ms / 86_400_000).let { "$it ${if (it == 1L) "day" else "days"} ago" }
}

/** Kept offline: how many, how much room; kept as they are or smaller; let them all go. */
@Composable
private fun OfflineRows(opened: Opened) {
    val kept by Offline.kept.collectAsState()
    val small by Offline.small.collectAsState()
    val bytes = remember(kept) { Offline.bytes() }
    SettingRow("KEPT", if (kept.isEmpty()) "none yet" else "${kept.size} ${if (kept.size == 1) "song" else "songs"} · ${LoveKeeping.said(bytes).removePrefix("about ")}", opened,
        if (kept.isEmpty()) "keep a song, record or playlist (on its page, or a right click) to play it with no signal" else null) {
        if (kept.isNotEmpty()) {
            // the list of them (lists, kept on this computer): to play, or let one go by its right click
            Word("see them", pixel(14.sp), touch = 8.dp) { Nav.open(Page.List(KEPT, "kept on this computer")) }
            var sure by remember { mutableStateOf(false) }
            LaunchedEffect(sure) { if (sure) { kotlinx.coroutines.delay(3_000); sure = false } }
            Word(if (sure) "remove them all" else "remove all", pixel(14.sp, if (sure) Ink.ink else Ink.mid), Modifier.padding(top = 10.dp), touch = 8.dp) {
                if (!sure) sure = true else { sure = false; Offline.remove(kept) }
            }
        }
    }
    SettingRow("KEPT AS", if (small) "smaller" else "as they are", opened, "the original (lossless if it is), or mp3 320 and youtube's lighter stream") {
        Pick(listOf("as they are" to !small, "smaller" to small)) { Offline.small(it == 1) }
    }
    // a song loved, kept (KeepLoved): on or off; the loves from before offered once
    val keepOn by KeepLoved.on.collectAsState()
    val offered by KeepLoved.offered.collectAsState()
    SettingRow("KEEP WHAT YOU LOVE", if (keepOn) "on" else "off", opened, "a song you love is kept on this computer") {
        Pick(listOf("on" to keepOn, "off" to !keepOn)) { KeepLoved.set(it == 0) }
        if (keepOn && !offered) {
            val before = remember(kept) { KeepLoved.before() }
            if (before.isNotEmpty()) {
                val size = remember(before, small) { before.sumOf { LoveKeeping.about(it.duration / 1000, small, it.tube) } }
                PickLabel("keep the ${before.size} you've loved already? ${LoveKeeping.said(size)}")
                Row(horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                    Word("keep them", pixel(14.sp), touch = 8.dp) { KeepLoved.answer(true) }
                    Word("just new ones", pixel(14.sp, Ink.mid), touch = 8.dp) { KeepLoved.answer(false) }
                }
            }
        }
    }
    // the most played kept, refreshed daily (KeepMost): off at first
    val most by KeepMost.on.collectAsState()
    val mostN by KeepMost.n.collectAsState()
    SettingRow("KEEP WHAT YOU PLAY MOST", if (most) "the $mostN" else "off", opened, "the $mostN most in your rotation, changed as they change") {
        Pick(listOf("on" to most, "off" to !most)) { KeepMost.set(it == 0) }
        if (most) Pick(KeepMost.counts.map { "$it" to (mostN == it) }) { KeepMost.choose(n = KeepMost.counts[it]) }
        // a laptop: any time, or only while plugged in (the phone's)
        val mostCharging by KeepMost.charging.collectAsState()
        if (most && Power.battery) Pick(listOf("any time" to !mostCharging, "charging" to mostCharging)) { KeepMost.choose(charging = it == 1) }
    }
}

/** How big everything's drawn: fit to the screen, or a size; ⌘/Ctrl = and - step it. */
@Composable
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
private fun SizeSetting() {
    val chosen by Size.chosen.collectAsState()
    val key = if (Home.mac) "⌘" else "ctrl"
    SettingHead("SIZE")
    BasicText(
        if (chosen == null) "fit: the desktop's own size, bigger only on a screen set small (${pct(Size.fit)} here)"
        else "${pct(chosen ?: 1f)} of the desktop's own size. $key = and $key - step it",
        style = pixel(12.sp, Ink.mid),
    )
    Spacer(Modifier.height(10.dp))
    FlowRow(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Word("fit", pixel(14.sp, if (chosen == null) Ink.ink else Ink.dim), Modifier.padding(end = 26.dp), touch = 8.dp) { Size.set(null) }
        Size.CHOICES.forEach { c ->
            Word(pct(c), pixel(14.sp, if (chosen == c) Ink.ink else Ink.dim), Modifier.padding(end = 26.dp), touch = 8.dp) { Size.set(c) }
        }
    }
}

private fun pct(f: Float) = "${Math.round(f * 100)}%"

/** Private listening: a switch; while it's on, nothing kept or told. */
@Composable
private fun PrivateSetting() {
    val on by Private.on.collectAsState()
    SettingHead("PRIVATE LISTENING")
    BasicText(if (on) "on: nothing you play is kept or told. it's okay, we know you like taylor swift"
        else "while it's on, what you play isn't kept here or told anywhere: no history, no scrobbles, not in your year", style = pixel(12.sp, Ink.mid))
    Spacer(Modifier.height(10.dp))
    androidx.compose.foundation.layout.Row {
        Word("on", pixel(14.sp, if (on) Ink.ink else Ink.dim), Modifier.padding(end = 26.dp), touch = 8.dp) { Private.set(true) }
        Word("off", pixel(14.sp, if (!on) Ink.ink else Ink.dim), touch = 8.dp) { Private.set(false) }
    }
}

/**
 * Where similar's songs come from, when up next runs out (2026-11-12, Bronson: the source here, keep playing similar a
 * word of its own by up next): YouTube Music only, never your files; only the files on this computer; or both.
 */
@Composable
private fun SimilarSetting() {
    val mode by Player.radioMode.collectAsState()
    SettingHead("SIMILAR SONGS")
    BasicText(if (Local.on) "just your music is on: similar songs come from your files"
        else "when up next runs out and keep playing similar is on, more songs like these come from", style = pixel(12.sp, Ink.mid))
    Spacer(Modifier.height(10.dp))
    if (!Local.on) androidx.compose.foundation.layout.Row {
        listOf(Radio.Mode.ONLINE, Radio.Mode.OFFLINE, Radio.Mode.BOTH).forEach { m ->
            Word(m.word, pixel(14.sp, if (mode == m) Ink.ink else Ink.dim), Modifier.padding(end = 26.dp), touch = 8.dp) { Player.radioMode(m) }
        }
    }
}

/**
 * What's never suggested (Blocked), artists and songs apart, each a box of plain text a line each that scrolls on its own
 * (2026-11-17, a tester: the list ran on down the page; and to copy it out to keep or pass on): typed in, pasted in or
 * a line taken out, kept as you click away; copy all puts it on the clipboard.
 */
@Composable
private fun BlockedSetting() {
    val k by Blocked.kept.collectAsState()
    SettingHead("BLOCKED")
    BasicText("never in similar songs, listen's shelves or the picks. block an artist or a song from its menu (a right click), or type them here, a line each; what you look for yourself still shows it",
        style = pixel(12.sp, Ink.mid))
    Spacer(Modifier.height(14.dp))
    BlockedBox("ARTISTS", k.artists.size, Blocked.artistsText(), "an artist a line") { Blocked.artistsFrom(it) }
    Spacer(Modifier.height(18.dp))
    BlockedBox("SONGS", k.songs.size, Blocked.songsText(), "artist - title, a line each") { Blocked.songsFrom(it) }
}

/** One of blocked's boxes: its name and count, the text in a hairline box 160 dp high, kept when the box is left. */
@Composable
private fun BlockedBox(name: String, count: Int, text: String, hint: String, keep: (String) -> Unit) {
    var value by remember(text) { mutableStateOf(text) }
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) { if (copied) { kotlinx.coroutines.delay(2_000); copied = false } }
    androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically) {
        BasicText("$name · $count", style = pixel(12.sp, Ink.mid), modifier = Modifier.padding(end = 20.dp))
        Word(if (copied) "copied" else "copy all", pixel(12.sp, if (copied) Ink.ink else Ink.mid), touch = 8.dp) { copyText(value); copied = true }
        if (value != text) Word("keep", pixel(12.sp), Modifier.padding(start = 20.dp), touch = 8.dp) { keep(value) }
    }
    Spacer(Modifier.height(6.dp))
    Box(Modifier.fillMaxWidth().height(160.dp).clip(Ink.shape(18.dp)).border(1.dp, Ink.line, Ink.shape(18.dp)).padding(10.dp)) {
        if (value.isEmpty()) BasicText(hint, style = pixel(13.sp, Ink.dim))
        androidx.compose.foundation.text.BasicTextField(
            value, { value = it }, textStyle = pixel(13.sp), cursorBrush = androidx.compose.ui.graphics.SolidColor(Ink.ink),
            modifier = Modifier.fillMaxSize().typing().onFocusChanged { f -> if (!f.isFocused && value != text) keep(value) },
        )
    }
}

/** A YouTube video's talking skipped (SponsorBlock), on or off. */
@Composable
private fun SkipTalkingSetting() {
    val on by SkipTalking.on.collectAsState()
    SettingHead("SKIP THE TALKING")
    BasicText("in youtube's music videos, the talking, skits and credits are passed over, where sponsorblock's listeners have marked them", style = pixel(12.sp, Ink.mid))
    Spacer(Modifier.height(10.dp))
    androidx.compose.foundation.layout.Row {
        Word("on", pixel(14.sp, if (on) Ink.ink else Ink.dim), Modifier.padding(end = 26.dp), touch = 8.dp) { SkipTalking.set(true) }
        Word("off", pixel(14.sp, if (!on) Ink.ink else Ink.dim), touch = 8.dp) { SkipTalking.set(false) }
    }
}

/** Discord: what plays on your profile there, on or off. */
@Composable
private fun DiscordSetting() {
    val on by Discord.on.collectAsState()
    SettingHead("DISCORD")
    BasicText(if (on) "what you play shows on your discord profile while discord's open: the song, who, its cover. not while paused, or in private listening"
        else "off: nothing shown on discord", style = pixel(12.sp, Ink.mid))
    Spacer(Modifier.height(10.dp))
    androidx.compose.foundation.layout.Row {
        Word("on", pixel(14.sp, if (on) Ink.ink else Ink.dim), Modifier.padding(end = 26.dp), touch = 8.dp) { Discord.set(true) }
        Word("off", pixel(14.sp, if (!on) Ink.ink else Ink.dim), touch = 8.dp) { Discord.set(false) }
    }
}

/** macOS keeping ink music off your network ([Server.shut]): said, with where to allow it, till it's allowed. */
@Composable
fun NetworkShut(modifier: Modifier = Modifier) {
    val shut by Server.shut.collectAsState()
    if (!shut) return
    Column(modifier) {
        BasicText("MACOS IS KEEPING INK MUSIC OFF YOUR NETWORK", style = headline(20.sp))
        BasicText("so your server can't be reached, its covers and songs with it. system settings, privacy and security, " +
            "local network: switch ink music on (off and on again if it is), then open ink music again", style = pixel(13.sp, Ink.mid),
            modifier = Modifier.padding(top = 4.dp))
    }
}

/**
 * The look: a preview of the player (what plays, else a record of yours) over the choices, each its own: the cover's
 * effect, the background behind the player, moving covers, the big names moving or still.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun LookSetting(opened: Opened) {
    val behind by Looks.on.collectAsState()
    val cover by Moving.cover.collectAsState()
    val moving by Moving.on.collectAsState()
    val names by Marquees.on.collectAsState()
    LookPreview()
    // beside the player: mixes and lists, and the playing artist's photo, each in the look chosen for it (the phone's previews)
    Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        ArtistLookPreview(Modifier.weight(1f))
    }
    Spacer(Modifier.height(20.dp))
    // PICTURES (the phone's since 2026-11-25): one grid for the four places a picture is drawn, the looks down its side
    BasicText("PICTURES", style = headline(22.sp), modifier = Modifier.padding(top = 6.dp))
    BasicText("one look for each place a picture is drawn", style = pixel(12.sp, Ink.mid), modifier = Modifier.padding(top = 4.dp))
    LooksGrid()
    Spacer(Modifier.height(18.dp))
    // how much moves (Moves; the phone's): full, less, or as the computer says
    val motion by Moves.chosen.collectAsState()
    SettingRow("MOTION", motion, opened, "pages arriving in turn, words fading in, covers developing" +
        if (Moves.systemSaysLess) "; this computer says less" else "") {
        Pick(listOf(Moves.AUTO, Moves.FULL, Moves.LESS).map { it to (motion == it) }) { Moves.set(listOf(Moves.AUTO, Moves.FULL, Moves.LESS)[it]) }
    }
    val pass by SpotifyHanded.pass.collectAsState()
    val canvasOn by Moving.canvasOn.collectAsState()
    SettingRow("SPOTIFY'S CANVAS", if (canvasOn) "on" else "off", opened, when {
        pass != null -> "a song's looping clip behind the player. signed in on your phone"
        SpotifyHanded.handedAt > 0 -> "signed in on your phone: open ink music there, paired, and canvases show here again"
        else -> "sign in to spotify on your phone, paired with this one, and canvases show here too"
    }) {
        Pick(listOf("on" to canvasOn, "off" to !canvasOn)) { Moving.set(canvasOn = it == 0) }
    }
    SettingRow("MOVING COVERS", if (moving) "on" else "off", opened, "apple music's looping cover, where a label made one") {
        Pick(listOf("on" to moving, "off" to !moving)) { Moving.set(on = it == 0) }
    }
    // the app's icon: the words, or an ink drop (DeskIcon), each shown as it looks
    val icon by DeskIcon.chosen.collectAsState()
    SettingRow("ICON", DeskIcon.CHOICES[icon].first, opened, "on its windows, the taskbar and the dock while it runs") {
        Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            DeskIcon.CHOICES.forEachIndexed { i, (word, _) ->
                Column(Modifier.clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null, onClick = felt { DeskIcon.choose(i) })) {
                    androidx.compose.foundation.Image(DeskIcon.painter(i), word, Modifier.size(64.dp).clip(Ink.shape(12.dp)).border(1.dp, if (icon == i) Ink.ink else Ink.line, Ink.shape(12.dp)))
                    BasicText(word, style = pixel(12.sp, if (icon == i) Ink.ink else Ink.mid), modifier = Modifier.padding(top = 6.dp))
                }
            }
        }
    }
    val artistVideo by Moving.artistVideo.collectAsState()
    val artistDither by Moving.artistDither.collectAsState()
    val artistGrain by Moving.artistGrain.collectAsState()
    val artistXray by Moving.artistXray.collectAsState()
    SettingRow("ARTIST PAGES", if (artistVideo) "video" else "photo", opened, "their photo, or their moving one where apple music has one") {
        Pick(listOf("video" to artistVideo, "photo" to !artistVideo)) { Moving.set(artistVideo = it == 0) }
    }
    // the original look (2026-12-11, as the phone): square corners, flat surfaces, a solid line, ink's own two faces; each alone, or all at once
    // one row (2026-12-15, as the phone: style, corners and type read as three settings for two things): soft or
    // original ink, the two at once; or your own, which shows the two under it, each alone
    val handOn by DotMatrix.on.collectAsState()
    val square = Ink.square
    val preset = when { !square && handOn -> 0; square && !handOn -> 1; else -> 2 }
    var own by remember { mutableStateOf(preset == 2) }
    val chosen = if (own) 2 else preset
    SettingRow("STYLE", listOf("soft", "original ink", "your own")[chosen], opened,
        "soft: round and raised, in dot matrix. original ink: square and flat, in ink's original type. or your own of each") {
        Pick(listOf("soft" to (chosen == 0), "original ink" to (chosen == 1), "your own" to (chosen == 2))) {
            if (it == 2) own = true
            else { own = false; Ink.square = it == 1; DotMatrix.set(it == 0); LookFile.save() }
        }
        if (chosen == 2) {
            BasicText("surfaces", style = pixel(12.sp, Ink.mid), modifier = Modifier.padding(top = 16.dp, bottom = 6.dp))
            Pick(listOf("round and raised" to !square, "square and flat" to square)) { Ink.square = it == 1; LookFile.save() }
            BasicText("type", style = pixel(12.sp, Ink.mid), modifier = Modifier.padding(top = 14.dp, bottom = 6.dp))
            Pick(listOf("dot matrix" to handOn, "original" to !handOn)) { DotMatrix.set(it == 0) }
        }
    }
    val words by RailStyle.words.collectAsState()
    SettingRow("MENU", if (words) "words" else "sidebar", opened,
        "the sidebar, your playlists in it, or ink's first menu: the places as big words down the side, nothing else") {
        Pick(listOf("sidebar" to !words, "words" to words)) { RailStyle.set(it == 1) }
    }
    SettingRow("BACKGROUND", if (Ink.paper) "white" else "black", opened, "white behind, black words, the covers as they are") {
        Pick(listOf("black" to !Ink.paper, "white" to Ink.paper)) { Ink.paper = it == 1; LookFile.save() }
    }
    SettingRow("THE NAME", if (names) "moving" else "still", opened, "the big artist names along the player's foot and on their pages") {
        Pick(listOf("moving" to names, "still" to !names)) { Marquees.set(it == 0) }
    }
    RowsEnd()
}

/** The player small: the background, the cover in its effect (moving where it can), the name along the foot. */
@Composable
private fun LookPreview() {
    val now by Player.now.collectAsState()
    val albums by Library.albums.collectAsState()
    val song = now?.song?.takeUnless { it.station } ?: remember(albums.isEmpty()) { albums.randomOrNull()?.songs?.firstOrNull() } ?: return
    val c = rememberCover(song, 800)
    val accent = c?.accent ?: Ink.ink
    val behind by Looks.on.collectAsState()
    val look by Moving.cover.collectAsState()
    val names by Marquees.on.collectAsState()
    val density = androidx.compose.ui.platform.LocalDensity.current.density
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(16 / 10f)
        .clip(Ink.shape(18.dp)).border(1.dp, Ink.line, Ink.shape(18.dp)).clipToBounds()) {
        if (behind != Look.PLAIN) Backdrop(c, behind, song, true)
        val side = maxHeight * .58f
        Box(Modifier.padding(start = 28.dp, top = 28.dp)) {
            Box(Modifier.size(side)) {
                CoverOf(song, song.album.ifEmpty { song.title }, Modifier.fillMaxSize().graphicsLayer {
                    clip = true
                    renderEffect = look?.let { Effects.of(it, accent, density, 1f, size.width) }
                }, px = 800)
                MovingCover(song.albumArtist.ifBlank { song.artist.substringBefore(", ") }, song.album, song.title, accent, true, Modifier.fillMaxSize())
            }
        }
        Column(Modifier.padding(start = 28.dp + side + 28.dp, top = 30.dp, end = 20.dp)) {
            BasicText(song.title.uppercase(), style = headline(20.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(6.dp))
            BasicText(song.artist.lowercase(), style = pixel(12.sp, Ink.mid), maxLines = 1)
        }
        Marquee(song.artist.substringBefore(", "), names, Modifier.align(Alignment.BottomStart).fillMaxWidth(), size = 56.sp)
    }
}

/** On tour's city: chosen as on INK (CityPicker); none takes it away. */
@Composable
private fun TourSetting() {
    val tourPlace by OnTour.place.collectAsState()
    BasicText("your artists' shows near it, on INK" + if (!OnTour.askable()) ". the phone hands this computer spotify's word, while it's open and in step" else "",
        style = pixel(12.sp, Ink.mid))
    Spacer(Modifier.height(10.dp))
    CityPicker()
    if (tourPlace != null) Word("none", pixel(14.sp, Ink.mid), touch = 8.dp) { OnTour.choose(null) }
}

/**
 * PICTURES (the phone's LooksGrid, 2026-11-25; here 2026-11-27): the four places a picture is drawn across the top (the
 * player's cover, behind it, mixes and lists, artist pages), one set of looks down the side, a lit square for each place's
 * (a round dot in DOT MATRIX); every look for every place but black, behind the player alone (a faint point elsewhere). A
 * click chooses, the preview above shows it; the mouse over a square outlines it.
 */
@Composable
private fun LooksGrid() {
    val behind by Looks.on.collectAsState()
    val dithered by Moving.artistDither.collectAsState()
    val grain by Moving.artistGrain.collectAsState()
    val xray by Moving.artistXray.collectAsState()
    val extra by Moving.artistExtra.collectAsState()
    val looks = listOf("as it is", "dither", "dots", "blur", "x-ray", "black")
    class Place(val head: String, val on: String, val can: Map<String, () -> Unit>)
    fun lookWord(l: Look?) = when (l) { null, Look.AS_IS -> "as it is"; Look.DITHER -> "dither"; Look.DOTS -> "dots"; Look.BLUR -> "blur"; Look.XRAY -> "x-ray"; Look.PLAIN -> "black"; else -> "as it is" }
    val asLook = mapOf("dither" to Look.DITHER, "dots" to Look.DOTS, "blur" to Look.BLUR, "x-ray" to Look.XRAY)
    fun artist(word: String) {
        Moving.artistExtra(if (word == "dots") word else "")
        Moving.set(artistDither = word == "dither", artistGrain = word == "blur", artistXray = word == "x-ray")
    }
    val places = listOf(
        Place("behind it", lookWord(behind),
            (listOf("as it is" to { Looks.set(Look.AS_IS) }) + asLook.map { (w, l) -> w to { Looks.set(l) } } + listOf("black" to { Looks.set(Look.PLAIN) })).toMap()),
        Place("artist pages", extra.ifEmpty { if (xray) "x-ray" else if (grain) "blur" else if (dithered) "dither" else "as it is" },
            listOf("as it is", "dither", "dots", "blur", "x-ray").associateWith { w -> { artist(w) } }),
    )
    val shape = if (Hand.dots) androidx.compose.foundation.shape.CircleShape else androidx.compose.ui.graphics.RectangleShape
    Column(Modifier.widthIn(max = 620.dp).fillMaxWidth().padding(top = 12.dp)) {
        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
            Spacer(Modifier.width(96.dp))
            places.forEach { p -> BasicText(p.head, style = pixel(12.sp, Ink.mid).copy(textAlign = androidx.compose.ui.text.style.TextAlign.Center), modifier = Modifier.weight(1f)) }
        }
        looks.forEach { look ->
            Row(Modifier.fillMaxWidth().height(36.dp), verticalAlignment = Alignment.CenterVertically) {
                BasicText(look, style = pixel(13.sp, if (places.any { it.on == look }) Ink.ink else Ink.mid), modifier = Modifier.width(96.dp))
                places.forEach { p ->
                    val pick = p.can[look]
                    val lit = p.on == look
                    val over = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                    val hovered by over.collectIsHoveredAsState()
                    Box(Modifier.weight(1f).fillMaxHeight().then(if (pick != null) Modifier.hoverable(over)
                        .pointerHoverIcon(androidx.compose.ui.input.pointer.PointerIcon.Hand)
                        .clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null, onClick = felt { pick() }) else Modifier),
                        contentAlignment = Alignment.Center) {
                        when {
                            pick == null -> Box(Modifier.size(2.dp).background(Ink.line, shape))
                            lit -> Box(Modifier.size(12.dp).background(Ink.ink, shape))
                            else -> Box(Modifier.size(12.dp).border(1.dp, if (hovered) Ink.ink else Ink.dim, shape))
                        }
                    }
                }
            }
        }
    }
}

/**
 * The previews' pictures all one size, each in a hairline (2026-11-27, Bronson: the artist's was bigger than the mixes';
 * then a mostly dark cover in the dither read as a smaller picture, its black parts lost on the black).
 */
private val PREVIEW_TILE = 72.dp

/** An artist page's photo in small: the playing (or last played) song's artist, in the look chosen for artist pages. */
@Composable
private fun ArtistLookPreview(modifier: Modifier) {
    val now by Player.now.collectAsState()
    val name by androidx.compose.runtime.produceState(now?.song?.artist?.substringBefore(", ").orEmpty(), now?.song?.artist) {
        if (value.isEmpty()) value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { History.read().lastOrNull()?.artist?.substringBefore(", ").orEmpty() }
    }
    val info by androidx.compose.runtime.produceState<ArtistInfo?>(null, name) { if (name.isNotEmpty()) Artists.of(name).collect { if (it != null) value = it } }
    Column(modifier.clip(Ink.shape(18.dp)).border(1.dp, Ink.line, Ink.shape(18.dp)).padding(12.dp)) {
        BasicText("artist pages", style = pixel(12.sp, Ink.mid))
        Spacer(Modifier.height(8.dp))
        val photo = info?.photo
        if (photo == null) BasicText(if (name.isEmpty()) "play something, and see their page here" else name.lowercase(), style = pixel(12.sp, Ink.dim))
        else Row(verticalAlignment = Alignment.Bottom) {
            ArtistPhoto(remember(photo) { faceSong(name, photo, photo = true) }, Modifier.size(PREVIEW_TILE).clip(Ink.shape(12.dp)).border(1.dp, Ink.line, Ink.shape(12.dp)))
            BasicText(name.uppercase(), style = headline(18.sp), maxLines = 2, modifier = Modifier.padding(start = 12.dp))
        }
    }
}


@Composable
private fun MornyeSetting(dir: java.io.File) {
    val scope = rememberCoroutineScope()
    var host by remember { mutableStateOf(Mornye.host(dir)) }
    var open by remember { mutableStateOf(false) }
    var address by remember { mutableStateOf("") }
    var user by remember { mutableStateOf("mornye") }
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    fun connect() {
        if (busy) return
        busy = true
        status = "checking connection"
        val target = address
        val login = user
        val secret = password
        password = ""
        scope.launch {
            status = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                Mornye.connect(dir, target, login, secret)
            }
            busy = false
            host = Mornye.host(dir)
            if (host != null) open = false
        }
    }
    Spacer(Modifier.height(14.dp))
    BasicText("mornye python", style = pixel(14.sp, Ink.ink))
    BasicText(host ?: "optional download server · keeps your music server connected", style = pixel(12.sp, Ink.mid))
    when {
        host != null -> Pick(listOf("disconnect" to false)) {
            Mornye.forget(dir)
            host = Mornye.host(dir)
            status = if (host == null) "" else "couldn’t disconnect"
        }
        !open -> Pick(listOf("set up" to false)) { open = true }
        else -> {
            BasicText("use your Mornye web address and Subsonic login. searches send title and artist. on-demand tracks are also saved on that server.", style = pixel(12.sp, Ink.mid))
            Spacer(Modifier.height(10.dp))
            Field("address", address, { address = it }, "https://", onEnter = ::connect)
            Field("username", user, { user = it }, "mornye", onEnter = ::connect)
            Field("password", password, { password = it }, "", secret = true, onEnter = ::connect)
            if (!busy) Pick(listOf("connect" to false, "cancel" to false)) {
                if (it == 0) connect() else { password = ""; open = false; status = "" }
            }
        }
    }
    if (status.isNotEmpty() && host == null) BasicText(status, style = pixel(12.sp, Ink.mid))
}

@Composable
private fun CloudSetting(dir: java.io.File) {
    var folder by remember { mutableStateOf(CloudFolder.read(dir)) }
    var address by remember { mutableStateOf("") }
    var open by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    fun connect() {
        error = !CloudFolder.save(dir, address)
        if (!error) { folder = CloudFolder.read(dir); open = false; address = "" }
    }
    Spacer(Modifier.height(14.dp))
    BasicText("cloud folder", style = pixel(14.sp, Ink.ink))
    BasicText(folder?.let { java.net.URI(it).host } ?: "direct HTTPS files named Artist - Title.flac · no login", style = pixel(12.sp, Ink.mid))
    when {
        folder != null -> Pick(listOf("disconnect" to false)) {
            CloudFolder.remove(dir)
            folder = CloudFolder.read(dir)
        }
        !open -> Pick(listOf("set up" to false)) { open = true }
        else -> {
            Field("folder", address, { address = it }, "https://", onEnter = ::connect)
            Pick(listOf("save" to false, "cancel" to false)) {
                if (it == 0) connect() else { open = false; address = ""; error = false }
            }
            if (error) BasicText("use an HTTPS folder without credentials or a query", style = pixel(12.sp, Ink.mid))
        }
    }
}

@Composable
private fun DownloadFolder() {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(runCatching { FlacFolder.load(Home.dir) }.getOrNull()) }
    fun choose(value: java.io.File?) {
        busy = true
        scope.launch {
            val result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching { FlacFolder.choose(Home.dir, value) }
            }
            result.onSuccess { selected = it }
            error = result.isFailure
            busy = false
        }
    }
    BasicText("save to · " + (selected?.folder?.path ?: "select a folder again"), style = pixel(14.sp, Ink.ink))
    if (busy) BasicText("checking folder", style = pixel(12.sp, Ink.mid))
    else Pick(if (selected?.custom == false) listOf("choose folder" to false)
        else listOf("change folder" to false, "reset to Music" to false)) {
        when (it) {
            0 -> chooseFolder { dir -> choose(dir) }
            1 -> choose(null)
        }
    }
    if (error) BasicText("couldn’t use that folder · check write access", style = pixel(12.sp, Ink.mid))
    Spacer(Modifier.height(14.dp))
}
