package app.ink.music

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.border
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * What plays on every ink device, seen from this one (2026-11-04): whatever plays on the phone, the TV or a computer
 * shows on the others at once, its line moving with it, steered from any of them, carried on with here at its very
 * second ("play here") while the other stops, as Spotify's devices are. No cloud: the home wifi, sealed as [Sync] is.
 *
 * Who tells whom: a device that listens (the TV, a computer) keeps what each one told it ([Sync.Household]); the
 * phone's player tells each of them as it changes ([Live]), the TV and a computer tell each other (the phone
 * introduced them, [Sync.Side.intros]), and the phone, while ink music is open, waits on each for the next change
 * (`/watch`), so it hears at once without listening itself (its battery).
 */
object Everywhere {
    private var app: Context? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    /** What each device plays, as heard here. */
    val household = Sync.Household()

    /** Another device's playing, to show here: its queue as songs here, where in it, how far, heard when (this clock). */
    data class Remote(
        val peer: String, val name: String, val device: String, val steerable: Boolean,
        val songs: List<Song>, val index: Int, val position: Long, val heard: Long, val playing: Boolean, val told: Long = 0L,
    ) {
        fun showsInBar(here: Now?, landscape: Boolean) =
            !landscape && here?.playing != true && (playing || here == null || here.stopped)

        fun replacesOffer(from: String, here: Now?, landscape: Boolean) =
            from.isNotEmpty() && from == peer && showsInBar(here, landscape)

        val song: Song get() = songs[index]
        /** The song's length: its own, else what the player playing it says (a YouTube record's songs come without). */
        val length: Long get() = song.duration.takeIf { it > 0 } ?: told
        /** Where it is now: where it was when heard, and on since while it plays (to the song's end at most). */
        fun positionNow(): Long =
            if (!playing) position else (position + System.currentTimeMillis() - heard).coerceAtMost(length.takeIf { it > 0 } ?: Long.MAX_VALUE)
        /** Where it plays, as said under it: the speaker it's on, else the device ("on living room tv"). */
        val where: String get() = (device.takeIf { it.isNotEmpty() } ?: name).lowercase()
    }

    /**
     * The playing elsewhere to show: the latest heard of those playing; else one paused there in the last half hour
     * (to start again from here, as Spotify's devices do); or null.
     */
    val remote = MutableStateFlow<Remote?>(null)

    /** A name a machine gave itself, not a person ("bronson-msi-ms7d77", "desktop-4f2k9q"): one word, a dash, digits. */
    fun machineName(name: String): Boolean =
        name.matches(Regex("[a-z0-9._-]+")) && '-' in name && name.any { it.isDigit() } && !name.startsWith("sm-") && !name.startsWith("pixel")

    fun start(c: Context) {
        if (app != null) return
        app = c.applicationContext
        SyncPhone.start(c)
        household.changed = { remote.value = pick(); handed() }
        if (isTv(c)) publishing()
    }

    // a computer handing what it plays to this phone (its play on, #18): carried on here, the computer paused, once a hand
    @Volatile private var tookAt = 0L
    private fun handed() {
        val me = self() ?: return
        val e = household.entries().firstOrNull { it.optJSONObject("now")?.optString("handTo") == me } ?: return
        val at = e.getJSONObject("now").optLong("handAt")
        if (at <= tookAt) return
        tookAt = at
        val r = remote.value?.takeIf { it.peer == e.optString("id") } ?: return
        scope.launch(Dispatchers.Main) { take(r) }
    }

    private fun self(): String? = runCatching { SyncPhone.kept.id() }.getOrNull()

    private fun pick(): Remote? {
        val c = app ?: return null
        val me = self()
        val peers = SyncPhone.kept.peers().associateBy { it.id }
        val others = household.entries().filter { it.optString("id") != me && it.optJSONObject("now")?.optJSONArray("queue") != null }
        val e = others.filter { it.optJSONObject("now")?.optBoolean("playing") == true }.maxByOrNull { it.optLong("heard") }
            ?: others.filter { System.currentTimeMillis() - it.optLong("heard") < 30 * 60_000L }.maxByOrNull { it.optLong("heard") }
            ?: return null
        val now = e.getJSONObject("now")
        val q = now.optJSONArray("queue") ?: return null
        val index = now.optInt("index")
        val songs = ArrayList<Song>(); var at = -1
        for (i in 0 until q.length()) {
            val s = q.optJSONObject(i)?.let(SyncPhone::resolve) ?: continue
            if (i == index) at = songs.size
            songs += s
        }
        if (songs.isEmpty() || at < 0) return null
        val id = e.optString("id")
        // steered directly where it's a peer of this one (a phone's are all devices that listen; a TV's phones
        // through their waiting call)
        val steerable = peers[id] != null
        return Remote(id, e.optString("name"), now.optString("device"), steerable, songs, at, now.optLong("position"), e.optLong("heard"), now.optBoolean("playing"), now.optLong("length"))
    }

    // ---- a phone: waiting on each device that listens, while ink music is open ----

    private var watching: Job? = null

    /** ink music opened on a phone: in step with what plays elsewhere, each change heard as it happens. */
    fun watch() {
        val c = app ?: return
        if (isTv(c) || watching?.isActive == true) return
        watching = scope.launch {
            while (true) {
                val hubs = SyncPhone.kept.peers().filter { ':' in it.at }
                if (hubs.isEmpty()) { delay(30_000); continue }
                coroutineScope { hubs.forEach { p -> launch { watchOne(p) } } }
                delay(10_000)
            }
        }
    }

    /** ink music closed: no more waiting (its own player still tells the others, [Live]). */
    fun unwatch() { watching?.cancel(); watching = null }

    private suspend fun watchOne(p: Sync.Peer) {
        var since = 0L
        while (true) {
            val (code, r) = post(p.at, "/watch", Sync.sealed(SyncPhone.kept, p, JSONObject().put("since", since)), 35_000)
            // a computer from before this (no /watch): asked again much later, not every few seconds
            if (code == 404) { delay(10 * 60_000L); return }
            if (r == null) return
            val m = runCatching { Sync.replied(p, r) }.getOrNull() ?: return
            household.takeSnapshot(m.optJSONArray("devices") ?: JSONArray())
            since = m.optLong("version")
        }
    }

    // ---- a TV: what it plays, told to the others ----

    private fun publishing() {
        scope.launch {
            // and once the song's length is known (it comes after the song, for a YouTube stream)
            Playback.now.map { Triple(it?.song?.id, it?.playing, (it?.duration ?: 0L) > 0) }.distinctUntilChanged().collect { publish() }
        }
        // while it plays, told again now and then: a seek, a slow clock, all set right
        scope.launch {
            while (true) {
                delay(15_000)
                if (Playback.now.value?.playing == true) publish()
            }
        }
    }

    /** What plays here now, told to the household here and to every device that listens. */
    fun publish() {
        val c = app ?: return
        scope.launch {
            val me = self() ?: return@launch
            val h = withContext(Dispatchers.Main) { runCatching { Playback.handover() }.getOrNull() }
            val n = Playback.now.value
            val now = if (h == null || n == null) null else {
                val (songs, index, position) = h
                val from = (index - 50).coerceAtLeast(0)
                Sync.nowOf(JSONArray(songs.subList(from, minOf(songs.size, index + 250)).map(SyncPhone::wire)), index - from,
                    position, n.playing, "", System.currentTimeMillis()).put("sent", System.currentTimeMillis()).put("length", n.duration)
            }
            household.put(me, SyncPhone.deviceName(c), now)
            for (p in SyncPhone.kept.peers().filter { it.hub && ':' in it.at }) {
                post(p.at, "/now", Sync.sealed(SyncPhone.kept, p, JSONObject().put("now", now ?: JSONObject.NULL)), 4_000)
            }
        }
    }

    // ---- steering another, and carrying on with it here ----

    /** Played, paused, on, back, or to a place ("seek" and `ms`) there. */
    fun steer(r: Remote, what: String, ms: Long = 0L) {
        val c = app ?: return
        scope.launch {
            val p = SyncPhone.kept.peers().firstOrNull { it.id == r.peer } ?: return@launch
            if (!isTv(c) || p.hub) { if (':' in p.at) post(p.at, "/do", Sync.sealed(SyncPhone.kept, p, JSONObject().put("do", what).put("ms", ms)), 5_000) }
            else TvHub.ask(p.id, what, ms)
        }
    }

    /** The phone's paired computers and TVs, where its playing can be moved to (play on, #18): every pair of a phone's is one. */
    fun places(): List<Sync.Peer> = SyncPhone.kept.peers().filter { ':' in it.at }

    /** What plays here carried on with there from this second, and paused here; false when it couldn't be reached. */
    suspend fun send(p: Sync.Peer): Boolean {
        val (songs, index, position) = withContext(Dispatchers.Main) { Playback.handover() } ?: return false
        return withContext(Dispatchers.IO) {
            val from = (index - 50).coerceAtLeast(0)
            val now = Sync.nowOf(JSONArray(songs.subList(from, minOf(songs.size, index + 250)).map(SyncPhone::wire)), index - from,
                position, false, "", System.currentTimeMillis())
            val ok = post(p.at, "/do", Sync.sealed(SyncPhone.kept, p, JSONObject().put("do", "take").put("now", now)), 8_000).first == 200
            if (ok) withContext(Dispatchers.Main) { if (Playback.now.value?.playing == true) Playback.toggle() }
            ok
        }
    }

    private var taking: Job? = null

    /** Let the other player finish its fade and tell us where it stopped. */
    fun take(r: Remote) {
        val c = app ?: return
        if (taking?.isActive == true) return
        val p = SyncPhone.kept.peers().firstOrNull { it.id == r.peer }
        val fallback = r.positionNow()
        val here = Playback.now.value
        taking = scope.launch(Dispatchers.Main.immediate) {
            if (p != null && r.playing) {
                if (!isTv(c) || p.hub) steer(r, "pause")
                else { SyncPhone.kept.handed(p.id, System.currentTimeMillis()); TvHub.nudge() }
            }
            val stopped = if (p != null && r.playing) withTimeoutOrNull(1_500) {
                remote.first { it != null && it.peer == r.peer && !it.playing && it.song.id == r.song.id }
            } else null
            if (Playback.now.value?.playing == true && here?.playing != true) return@launch
            val at = stopped?.position ?: fallback
            Playback.play(r.songs, r.index, if (at > 5_000 && !r.song.station) at else 0L)
            if (remote.value?.peer == r.peer) remote.value = null
        }
    }

    /** A sealed ask of another ink device: its status, and its answer (null: none). */
    private fun post(at: String, path: String, body: String, read: Int): Pair<Int, String?> = runCatching {
        val conn = URL("http://$at$path").openConnection() as HttpURLConnection
        conn.connectTimeout = 3_000; conn.readTimeout = read; conn.requestMethod = "POST"; conn.doOutput = true
        try {
            conn.outputStream.use { it.write(body.toByteArray()) }
            val code = conn.responseCode
            code to (if (code == 200) conn.inputStream.bufferedReader().readText() else null)
        } finally { conn.disconnect() }
    }.getOrDefault(0 to null)
}

/**
 * The mini player's place, for what plays on another device (nothing plays here): its cover, the song, "playing on
 * living room tv", its line moving with it in the cover's colour; pause and on steering it there, "play here" carrying
 * on with it here at its second. Selection is brightness, as everywhere.
 */
@Composable
fun RemoteMini(frost: HazeState, r: Everywhere.Remote, onOpen: () -> Unit) {
    val pos by produceState(r.positionNow(), r) { while (true) { value = r.positionNow(); delay(500) } }
    val cover = rememberCover(r.song, 300)
    val length = r.length
    // a floating card as the mini player's own (the soft look, 2026-12-04): inset, a step up from the page, the cover's colour a little,
    // the song's place in dots along its foot; its own taps, every one (a tap on its cover fell through to the cover under the bar)
    val shape = Ink.shape(28.dp)
    val accent = cover?.accent
    val card = if (accent != null) androidx.compose.ui.graphics.lerp(Ink.high, accent, if (Ink.paper) .10f else .24f) else Ink.high
    val barBelow = TabBarState.mode
    // a card stands over the system's bar as the mini player's does: it keeps its black strip when the tab bar slides away
    SideEffect { TabBarState.miniUp = true }
    DisposableEffect(Unit) { onDispose { TabBarState.miniUp = false } }
    if (Device.tv) {
        // a TV: a card in the rail's foot, as the mini player's own, its edges the rail card's: the cover and what plays where on
        // top, pause and play here under them (in one row the rail's width left the name no room and cut play here off, 2026-12-18)
        Column(Modifier.padding(start = 20.dp, end = 12.dp, bottom = 20.dp).fillMaxWidth().clip(shape).background(card).border(1.dp, (accent ?: Ink.ink).copy(alpha = .28f), shape)
            .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onOpen).padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CoverOf(r.song, r.song.album.ifEmpty { r.song.title }, Modifier.size(48.dp).clip(Ink.shape(14.dp)))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    BasicText(r.song.title.head(), style = headline(16.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(2.dp))
                    BasicText((if (r.playing) "playing on " else "paused on ") + r.where, style = pixel(12.sp, Ink.mid), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            // one over the other, each the card's width (side by side the rail's width had no room for both)
            if (r.steerable) Pill(if (r.playing) "Pause" else "Play", Modifier.padding(top = 12.dp).fillMaxWidth()) { Everywhere.steer(r, if (r.playing) "pause" else "play") }
            Pill("Play here", Modifier.padding(top = 8.dp).fillMaxWidth(), filled = true) { Everywhere.take(r) }
            val frac = if (length > 0 && !r.song.station) (pos.toFloat() / length).coerceIn(0f, 1f) else 0f
            RemoteDots(frac, accent ?: Ink.ink, 2.dp, Modifier.padding(horizontal = 6.dp).padding(top = 12.dp))
        }
        return
    }
    Column(Modifier.fillMaxWidth()) {
        // a TV: under the page, beside the rail, not across the whole screen
        Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
            Column(Modifier.fillMaxWidth().pressScale().clip(shape).background(card).border(1.dp, (accent ?: Ink.ink).copy(alpha = .28f), shape)
                .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onOpen)
                .padding(start = 10.dp, end = 12.dp, top = 10.dp, bottom = 0.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    CoverOf(r.song, r.song.album.ifEmpty { r.song.title }, Modifier.size(if (Device.tv) 48.dp else 64.dp).clip(Ink.shape(if (Device.tv) 14.dp else 18.dp)))
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        BasicText(r.song.title.head(), style = headline(18.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.height(3.dp))
                        BasicText((if (r.playing) "playing on " else "paused on ") + r.where, style = pixel(12.sp, Ink.mid), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (r.steerable) Pill(if (r.playing) "Pause" else "Play", Modifier.padding(start = 8.dp)) { Everywhere.steer(r, if (r.playing) "pause" else "play") }
                    Pill("Play here", Modifier.padding(start = 6.dp), filled = true) { Everywhere.take(r) }
                }
                // its place in the song, small dots lit as far as it's got (a station has none)
                val frac = if (length > 0 && !r.song.station) (pos.toFloat() / length).coerceIn(0f, 1f) else 0f
                RemoteDots(frac, accent ?: Ink.ink, 2.dp, Modifier.padding(horizontal = 18.dp).padding(top = 10.dp, bottom = 10.dp))
            }
        }
        // below the card: clear to the bar, or black to the screen's foot when there's no bar
        Box(Modifier.fillMaxWidth().then(if (barBelow) Modifier.height(6.dp) else Modifier.background(Ink.black).padding(top = 12.dp).navigationBarsPadding()))
    }
}

/**
 * What plays on another device, opened from its bar (2026-11-04, its second look): the device big at the top (this
 * is somewhere else playing, not here), the cover and the song in the middle as the player has them (the line along
 * the cover's top in its colour, the times over it, moving with it); back, pause or play, next steering it there; up
 * next, its queue, as the player's own; play here carrying on with it on this one; and the artist's giant marquee along the
 * foot as on the player, drifting while it plays there. Closed by its arrow, back, or the other device stopping.
 */
@Composable
fun RemotePlayerPage(r: Everywhere.Remote, onClose: () -> Unit) {
    androidx.activity.compose.BackHandler(onBack = onClose)
    val pos by produceState(r.positionNow(), r) { while (true) { value = r.positionNow(); delay(250) } }
    val cover = rememberCover(r.song, 900)
    val length = r.length
    val tv = onTv()
    var queueUp by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    Box(Modifier.fillMaxSize().background(Ink.black).clickable(remember { MutableInteractionSource() }, indication = null) {}) {
        // a backdrop for covers that are dark themselves: the cover's color as a soft glow, drifting while it plays there
        cover?.accent?.let { StationGlow(it, r.playing) }
        Column(Modifier.fillMaxSize().windowInsetsPadding(bars)) {
            // where it plays, big: the device's own name
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 14.dp), verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    // a machine's own name ("bronson-msi-ms7d77") read as a code, big: "your computer" big, its name
                    // small over it (2026-12-18); a named one ("living room tv", a speaker) as it is
                    val place = r.where.removePrefix("ink music on ")
                    val coded = Everywhere.machineName(place)
                    BasicText((if (r.playing) "playing on" else "paused on") + (if (coded) " $place" else ""), style = pixel(12.sp, Ink.mid),
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(2.dp))
                    BasicText((if (coded) "your computer" else place).head(), style = headline(if (tv) 40.sp else 34.sp),
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                CloseArrow(onClick = onClose)
            }
            androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().weight(1f).padding(horizontal = 20.dp)) {
                // the cover as big as fits with the song under it
                val words = 80.dp
                // (and a breath above and below it: it crowded the device's name)
                val side = minOf(maxWidth, maxHeight - words - 20.dp, if (tv) 520.dp else 560.dp).coerceAtLeast(120.dp)
                Column(Modifier.align(Alignment.Center).width(side)) {
                    // rounded as the player's own cover (the soft look, 2026-12-04)
                    CoverOf(r.song, r.song.album.ifEmpty { r.song.title }, Modifier.size(side).soft())
                    Spacer(Modifier.height(16.dp))
                    BasicText(r.song.title.head(), style = headline(28.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(6.dp))
                    BasicText(r.song.artist.lowercase(), style = pixel(13.sp, Ink.mid), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            // the player's own raised panel, a little of the cover's colour, its top corners round: the times and the line, what steers
            // it there, what plays after, its volume either side (#18), play here, and the artist giant along the foot
            val accent = cover?.accent ?: Ink.ink
            Column(Modifier.fillMaxWidth().background(androidx.compose.ui.graphics.lerp(Ink.raised, accent, .16f),
                Ink.shape(22.dp, 22.dp)).navigationBarsPadding().padding(top = 16.dp)) {
                val live = length > 0 && !r.song.station
                Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                    BasicText(clock(pos), style = pixel(12.sp, Ink.mid), modifier = Modifier.weight(1f))
                    if (live) BasicText("-" + clock((length - pos).coerceAtLeast(0)), style = pixel(12.sp, Ink.mid))
                }
                // The space above and below the dots belongs to the line, too.
                val seek = if (live && r.steerable) Modifier.pointerInput(r.peer, r.song.id, length) {
                    detectTapGestures { tap ->
                        val ms = (length * (tap.x / size.width).coerceIn(0f, 1f)).toLong()
                        Everywhere.steer(r, "seek", ms.coerceAtMost((length - 500).coerceAtLeast(0)))
                    }
                } else Modifier
                RemoteDots(if (live) (pos.toFloat() / length).coerceIn(0f, 1f) else 0f, accent, 3.dp,
                    Modifier.padding(horizontal = 20.dp).then(seek).padding(top = 8.dp, bottom = 14.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                    if (r.steerable) {
                        Pixel(BACK, "back, there", Ink.ink, cell = 3.dp) { Everywhere.steer(r, "previous") }
                        Pixel(if (r.playing) PAUSE else PLAY, if (r.playing) "pause, there" else "play, there", Ink.ink, cell = 3.dp) { Everywhere.steer(r, if (r.playing) "pause" else "play") }
                        Pixel(NEXT, "next, there", Ink.ink, cell = 3.dp) { Everywhere.steer(r, "next") }
                    }
                }
                Spacer(Modifier.height(16.dp))
                // three equal pills, then the one big one
                Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp)) {
                    if (r.steerable) RemoteMode("quieter", Ink.mid, Modifier.weight(1f)) { Everywhere.steer(r, "quieter") }
                    RemoteMode("queue", Ink.ink, Modifier.weight(1f)) { queueUp = true }
                    if (r.steerable) RemoteMode("louder", Ink.mid, Modifier.weight(1f)) { Everywhere.steer(r, "louder") }
                }
                Spacer(Modifier.height(12.dp))
                Box(Modifier.fillMaxWidth().padding(horizontal = 20.dp), contentAlignment = Alignment.Center) {
                    // the page's one filled pill, in the player's own small words (mixed case in the headline face sat
                    // apart from every other word on it, 2026-12-18)
                    BasicText("play here", style = pixel(16.sp, Ink.black).copy(textAlign = androidx.compose.ui.text.style.TextAlign.Center), maxLines = 1,
                        modifier = Modifier.fillMaxWidth().pressScale().clip(Ink.shape(50)).background(Ink.ink)
                            .clickable(remember { MutableInteractionSource() }, indication = null, onClick = felt { Everywhere.take(r); onClose() })
                            .padding(vertical = 14.dp))
                }
                Spacer(Modifier.height(10.dp))
                // the artist, giant, along the foot as on the player: drifting while it plays there, still while paused
                Marquee(r.song.artist, r.playing && Marquees.on.collectAsState().value, Modifier.fillMaxWidth().bleedPastCutout(), size = if (tv) 100.sp else 110.sp)
            }
        }
        androidx.compose.animation.AnimatedVisibility(
            queueUp,
            enter = androidx.compose.animation.slideInVertically(androidx.compose.animation.core.tween(Motion.ENTER, easing = Motion.expo)) { it },
            exit = androidx.compose.animation.slideOutVertically(androidx.compose.animation.core.tween(Motion.EXIT, easing = Motion.expo)) { it },
        ) { if (Device.tv) RemoteQueuePage(r, onClose = { queueUp = false }) else Sheet(onClose = { queueUp = false }, color = Ink.black) { _, _ -> RemoteQueuePage(r, onClose = { queueUp = false }, sheet = true) } }
    }
}

/** A row of round dots, lit in `accent` as far as `frac` (the song's place there): the line of the other device's mini player and page. */
@Composable
private fun RemoteDots(frac: Float, accent: androidx.compose.ui.graphics.Color, dot: androidx.compose.ui.unit.Dp, modifier: Modifier = Modifier) {
    androidx.compose.foundation.Canvas(modifier.fillMaxWidth().height(dot)) {
        val rad = size.height / 2; val step = dot.toPx() * 2.2f
        var x = rad
        while (x < size.width) {
            drawCircle(if (x / size.width <= frac) accent else Ink.line, rad, androidx.compose.ui.geometry.Offset(x, rad)); x += step
        }
    }
}

/** One of the page's choices as a hairline pill, lit (ink) for the one that opens something. */
@Composable
private fun RemoteMode(text: String, color: androidx.compose.ui.graphics.Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val pill = Ink.shape(50)
    BasicText(text, style = pixel(14.sp, color).copy(textAlign = androidx.compose.ui.text.style.TextAlign.Center), maxLines = 1,
        modifier = modifier.pressScale().clip(pill).background(Ink.ink.copy(alpha = .07f)).border(1.dp, if (color == Ink.ink) Ink.mid else Ink.line, pill)
            .clickable(remember { MutableInteractionSource() }, indication = null, onClick = felt(then = onClick)).padding(vertical = 12.dp))
}
