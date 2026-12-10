package app.ink.music

import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.border
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.ui.draw.clip
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Whether a song can go into one of your playlists: it's a song (lists here need no account since 2026-11-11: HereLists). */
@Composable
fun canAddToList(s: Song?): Boolean = s != null && !s.station && !s.episode

/**
 * Into a playlist (the phone's, 2026-11-07: there was no way on the computer): a new one, named here, or one of yours,
 * on your server or YouTube Music; a song from elsewhere found there by its words. Once it's in, said, and back.
 */
@Composable
fun AddToPage(s: Song, onDone: () -> Unit, onClose: () -> Unit) =
    // put in a list while your frequency plays: kept, it steers what comes (YourFrequency.listed)
    AddToPage(listOf(s), { YourFrequency.listed(s); onDone() }, onClose)

/** Several songs into one playlist (picked: Picking): the server's ones there, every one found on YouTube Music there. */
@Composable
fun AddToPage(songs: List<Song>, onDone: () -> Unit, onClose: () -> Unit) {
    val s = songs.first()
    val lists by Server.playlists.collectAsState()
    val account by Server.account.collectAsState()
    val mine = remember(lists) { lists.filter { it.mine } }
    val who by TubeAccount.who.collectAsState()
    val tubeLists by TubeAccount.playlists.collectAsState()
    val here by HereLists.all.collectAsState()
    val scope = rememberCoroutineScope()
    // what's happening: adding, in, or didn't take
    var said by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var already by remember { mutableStateOf(false) }
    // your server's lists as they are now (one made in another app since)
    LaunchedEffect(Unit) { Server.readPlaylists() }
    fun put(name: String, add: suspend () -> Boolean) {
        if (busy) return
        busy = true; said = "adding to ${name.lowercase()}"
        scope.launch {
            val ok = add()
            busy = false
            if (ok && already) { already = false; said = "already in ${name.lowercase()}"; return@launch }
            said = if (ok) "added to ${name.lowercase()}" else "that didn't take: ${if (s.server || s.tube) "try again" else "it isn't there to add"}"
            if (ok) { delay(900); onDone() }
        }
    }
    val list = rememberLazyListState()
    Column(Modifier.fillMaxSize()) {
        Close(onClose)
        LazyColumn(Modifier.fillMaxSize().feather(list), list, contentPadding = PaddingValues(start = SIDE, end = SIDE, top = 16.dp, bottom = PLAYER_ROOM)) {
            item {
                Column(Modifier.widthIn(max = 640.dp)) {
                    BasicText("ADD TO A PLAYLIST", style = headline(56.sp), maxLines = 2)
                    Spacer(Modifier.height(8.dp))
                    BasicText(if (songs.size == 1) "${s.title}  ·  ${s.artist}".lowercase() else "${songs.size} songs", style = pixel(12.sp, Ink.mid), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    BasicText(said ?: "", style = pixel(12.sp, Ink.ink), modifier = Modifier.padding(top = 10.dp))
                    Spacer(Modifier.height(10.dp))
                    // here, on this computer: no account needed, any song (HereLists)
                    Label("here, on this computer")
                    NewList { name -> put(name) { HereLists.make(name, songs); true } }
                }
            }
            items(here, key = { "h" + it.id }) { m ->
                ListChoice(m.name, "${m.songs.size} ${if (m.songs.size == 1) "song" else "songs"}") { put(m.name) { HereLists.add(m.id, songs); true } }
            }
            item {
                Column(Modifier.widthIn(max = 640.dp)) {
                    if (account != null) {
                        Spacer(Modifier.height(18.dp))
                        Label("on your server")
                        NewList { name -> put(name) { Server.makePlaylist(name, songs) } }
                        if (mine.isEmpty()) BasicText("no playlists of yours there yet: name one above, enter makes it", style = pixel(12.sp, Ink.mid))
                    }
                }
            }
            if (account != null) items(mine, key = { "n" + it.id }) { pl ->
                ListChoice(pl.name, "${pl.count} ${if (pl.count == 1) "song" else "songs"}") { put(pl.name) { Server.addAll(pl.id, songs)?.also { n -> if (n == 0) already = true } != null } }
            }
            if (who != null) {
                item {
                    Column(Modifier.widthIn(max = 640.dp)) {
                        Spacer(Modifier.height(18.dp))
                        Label("on youtube music")
                        NewList { name -> put(name) { TubeAccount.makePlaylist(name, songs) } }
                    }
                }
                items(tubeLists, key = { "y" + it.url }) { pl ->
                    ListChoice(pl.title, pl.artist.lowercase()) { put(pl.title) { songs.map { TubeAccount.addTo(pl, it) }.all { it } } }
                }
            }
        }
    }
}

/** One of your lists to choose: its name, under it how many (or whose), a step brighter under the mouse. */
@Composable
private fun ListChoice(name: String, said: String, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val over by src.collectIsHoveredAsState()
    Column(Modifier.widthIn(max = 640.dp).fillMaxWidth().hoverable(src).clickable(src, indication = null, onClick = felt(then = onClick)).padding(vertical = 9.dp)) {
        BasicText(name.uppercase(), style = headline(22.sp, if (over) Ink.ink else Ink.mid), maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (said.isNotEmpty()) BasicText(said, style = pixel(12.sp, Ink.mid), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** A new list: "new >", its name typed, enter (or make) makes it with the song in it. */
@Composable
internal fun NewList(onMake: (String) -> Unit) {
    var name by remember { mutableStateOf("") }
    fun make() { val n = name.trim(); if (n.isNotEmpty()) { onMake(n); name = "" } }
    Column(Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
        Row(Modifier.widthIn(max = 1100.dp).fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(50)).background(Ink.raised).padding(horizontal = 18.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                if (name.isEmpty()) BasicText("New playlist: a name for it", style = pixel(14.sp, Ink.dim))
                BasicTextField(
                    name, { name = it }, singleLine = true, textStyle = pixel(14.sp), cursorBrush = SolidColor(Ink.ink),
                    modifier = Modifier.fillMaxWidth().typing().onPreviewKeyEvent { k ->
                        if (k.type == KeyEventType.KeyDown && k.key == Key.Enter) { make(); true } else false
                    },
                )
            }
            if (name.isNotBlank()) Word("make", pixel(14.sp), touch = 8.dp) { make() }
        }
    }
}

/** Where the foot bar is in the window (set by the bar), so its plus's card can be the bar's width, standing on it. */
object QuickAddAt { var bar: androidx.compose.ui.geometry.Rect = androidx.compose.ui.geometry.Rect.Zero }

/**
 * The bar's plus (2026-12-10, Bronson: "like the android app", not a page; then "the width of the entire player and a nice
 * animation"): a card standing on the bar, as wide as it, rising out of it and sinking back (ink's curve: 260 in, 150
 * out); your playlists in columns, one click adds, a new one named at its top. A click outside closes it.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun QuickAdd(s: Song, open: Boolean, onClose: () -> Unit) {
    val lists by Server.playlists.collectAsState()
    val account by Server.account.collectAsState()
    val who by TubeAccount.who.collectAsState()
    val tubeLists by TubeAccount.playlists.collectAsState()
    val here by HereLists.all.collectAsState()
    val scope = rememberCoroutineScope()
    var said by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(open) { if (open) { said = null; Server.readPlaylists() } }
    fun put(name: String, add: suspend () -> Boolean) {
        if (busy) return
        busy = true; said = "adding to ${name.lowercase()}"
        scope.launch {
            val ok = add()
            busy = false
            said = if (ok) "added to ${name.lowercase()}" else "that didn't take"
            if (ok) { YourFrequency.listed(s); delay(700); onClose() }
        }
    }
    // composed while it's open and while it sinks away
    val seen = remember { androidx.compose.animation.core.MutableTransitionState(false) }
    seen.targetState = open
    if (!seen.currentState && !seen.targetState) return
    val density = androidx.compose.ui.platform.LocalDensity.current
    val tint = rememberCover(s)?.accent
    val bar = QuickAddAt.bar
    val above = object : androidx.compose.ui.window.PopupPositionProvider {
        override fun calculatePosition(anchorBounds: androidx.compose.ui.unit.IntRect, windowSize: androidx.compose.ui.unit.IntSize,
                                       layoutDirection: androidx.compose.ui.unit.LayoutDirection, popupContentSize: androidx.compose.ui.unit.IntSize) =
            // no bar on screen (the player's page, a DJ set's plus): the card in the window's middle, a little down
            if (bar.width <= 0f) androidx.compose.ui.unit.IntOffset((windowSize.width - popupContentSize.width) / 2, windowSize.height / 6)
            else androidx.compose.ui.unit.IntOffset(bar.left.toInt(), (bar.top - popupContentSize.height - 8).toInt().coerceAtLeast(8))
    }
    androidx.compose.ui.window.Popup(above, onDismissRequest = onClose, properties = androidx.compose.ui.window.PopupProperties(focusable = true)) {
        androidx.compose.animation.AnimatedVisibility(seen,
            enter = androidx.compose.animation.fadeIn(tween(Motion.ENTER, easing = Motion.expo)) + androidx.compose.animation.slideInVertically(tween(Motion.ENTER, easing = Motion.expo)) { it / 4 },
            exit = androidx.compose.animation.fadeOut(tween(150, easing = Motion.expo)) + androidx.compose.animation.slideOutVertically(tween(150, easing = Motion.expo)) { it / 4 }) {
            Column(Modifier.width(if (bar.width > 0f) with(density) { bar.width.toDp() } else 640.dp).heightIn(max = 480.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(28.dp))
                .background(Ink.high).border(1.dp, (tint ?: Ink.line).copy(alpha = if (tint != null) .45f else .22f), androidx.compose.foundation.shape.RoundedCornerShape(28.dp)).padding(horizontal = 28.dp, vertical = 20.dp)) {
                // the song first and big, with its cover; what this is (and what just happened) a small line over it
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CoverOf(s, s.album.ifEmpty { s.title }, Modifier.size(64.dp))
                    Column(Modifier.padding(start = 16.dp).weight(1f)) {
                        BasicText(said ?: "add to a playlist", style = pixel(12.sp, if (said != null) Ink.ink else Ink.mid), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        BasicText(s.title, style = headline(28.sp), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
                        BasicText(s.artist.lowercase(), style = pixel(15.sp, Ink.ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Spacer(Modifier.height(12.dp))
                // where a new one is made (the last place chosen is the one it starts on)
                val places = buildList { add("here" to "on this computer"); if (account != null) add("server" to "on your server"); if (who != null) add("youtube" to "on youtube music") }
                var dest by remember { mutableStateOf(places.map { it.first }.maxByOrNull { QuickRecent.all["dest:$it"] ?: 0L } ?: "here") }
                if (places.size > 1) Row(Modifier.padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    BasicText("new one", style = pixel(12.sp, Ink.mid), modifier = Modifier.padding(end = 4.dp))
                    places.forEach { (k, word) -> Chip(word, dest == k) { dest = k } }
                }
                NewList { name ->
                    QuickRecent.touch("dest:$dest")
                    put(name) { when (dest) { "youtube" -> TubeAccount.makePlaylist(name, listOf(s)); "server" -> Server.makePlaylist(name, listOf(s)); else -> { HereLists.make(name, listOf(s)); true } } }
                }
                // every list as one kind of row; the ones you last added to first in their group; a check where it's already in
                // (known for the lists here: the server's and YouTube Music's aren't read till you open them)
                val served = if (account != null) lists.filter { it.mine } else emptyList()
                val recent = QuickRecent.all
                val rows = buildList {
                    here.forEach { m -> add(QRow("here", "h" + m.id, m.name, "${m.songs.size}", m.songs.any { it.id == s.id }) { HereLists.add(m.id, listOf(s)); true }) }
                    served.forEach { pl -> add(QRow("server", "n" + pl.id, pl.name, "${pl.count}", false) { Server.addAll(pl.id, listOf(s)) != null }) }
                    if (who != null) tubeLists.forEach { pl -> add(QRow("youtube", "y" + pl.url, pl.title, "", false) { TubeAccount.addTo(pl, s) }) }
                }
                // a long run of lists gets a box to narrow it
                var find by remember { mutableStateOf("") }
                if (rows.size > 12) {
                    Row(Modifier.fillMaxWidth().padding(bottom = 2.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(50)).background(Ink.raised).padding(horizontal = 18.dp, vertical = 9.dp)) {
                        Box(Modifier.weight(1f)) {
                            if (find.isEmpty()) BasicText("find one of your ${rows.size} playlists", style = pixel(13.sp, Ink.dim))
                            BasicTextField(find, { find = it }, singleLine = true, textStyle = pixel(13.sp), cursorBrush = SolidColor(Ink.ink), modifier = Modifier.fillMaxWidth())
                        }
                        if (find.isNotEmpty()) Word("clear", pixel(12.sp, Ink.mid), touch = 6.dp) { find = "" }
                    }
                }
                val shown = rows.filter { find.isBlank() || it.name.contains(find.trim(), ignoreCase = true) }
                androidx.compose.foundation.lazy.grid.LazyVerticalGrid(androidx.compose.foundation.lazy.grid.GridCells.Adaptive(260.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    for ((group, title) in listOf("here" to "on this computer", "server" to "on your server", "youtube" to "on youtube music")) {
                        val g = shown.filter { it.group == group }.sortedByDescending { recent[it.key] ?: 0L }
                        if (g.isEmpty()) continue
                        item(key = "h$group", span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                            BasicText(title, style = pixel(12.sp, Ink.mid), modifier = Modifier.padding(top = 12.dp))
                        }
                        items(g, key = { it.key }) { r -> QuickRow(r.name, r.count, r.has) { if (r.has) said = "already in ${r.name.lowercase()}" else put(r.name) { r.add().also { ok -> if (ok) QuickRecent.touch(r.key) } } } }
                    }
                }
            }
        }
    }
}

private class QRow(val group: String, val key: String, val name: String, val count: String, val has: Boolean, val add: suspend () -> Boolean)

/** When each list was last added to from the bar's plus (quick-add.json), so the ones you use sit first. */
private object QuickRecent {
    private val file get() = java.io.File(Home.dir, "quick-add.json")   // also "dest:..." for where a new list is made last
    var all: Map<String, Long> = runCatching { org.json.JSONObject(file.readText()).let { o -> o.keys().asSequence().associateWith { o.getLong(it) } } }.getOrDefault(emptyMap())
        private set
    fun touch(key: String) {
        all = all + (key to System.currentTimeMillis())
        runCatching { file.writeText(org.json.JSONObject(all).toString()) }
    }
}

@Composable
private fun QuickRow(name: String, count: String, has: Boolean, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val over by src.collectIsHoveredAsState()
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp)
    Row(Modifier.fillMaxWidth().clip(shape).background(if (over) Ink.line.copy(alpha = .18f) else Ink.raised).hoverable(src)
        .clickable(src, indication = null, onClick = felt(then = onClick)).padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        BasicText(name, style = pixel(14.sp, if (has) Ink.mid else Ink.ink), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        if (has) BasicText("already in", style = pixel(12.sp, Ink.mid), modifier = Modifier.padding(start = 10.dp))
        else if (count.isNotEmpty()) BasicText(count, style = pixel(12.sp, Ink.mid), modifier = Modifier.padding(start = 10.dp))
    }
}
