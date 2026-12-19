package app.ink.music

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.background
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.graphicsLayer

/**
 * The songs you love (the phone's Loved): a server song's love is its star on the server, so the phone, the web
 * player and every other app agree, and a star made elsewhere shows here; a YouTube song's is kept on the computer
 * with its words (it's in no library), and so is a file's.
 */
object Loved {
    private val _ids = MutableStateFlow<Set<String>>(emptySet())
    val ids: StateFlow<Set<String>> = _ids
    private val _tube = MutableStateFlow<List<Song>>(emptyList())
    /** The YouTube songs loved, to list and play though no search found them this run. */
    val tube: StateFlow<List<Song>> = _tube
    private var local: Set<String> = emptySet()
    /** Your liked songs on YouTube Music (signed in): loved here too. */
    private var liked: List<Song> = emptyList()
    private var server: Set<String> = emptySet()
    /** When each was loved (ms), where it's known: loved here, or a star's date on the server. */
    private var dates: Map<String, Long> = emptyMap()
    private val file = File(Home.dir, "loved.json")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun start() {
        runCatching {
            val o = JSONObject(file.readText())
            local = o.optJSONArray("ids")?.let { a -> (0 until a.length()).map { a.getString(it) }.toSet() }.orEmpty()
            server = o.optJSONArray("server")?.let { a -> (0 until a.length()).map { a.getString(it) }.toSet() }.orEmpty()
            _tube.value = o.optJSONArray("tube")?.let { a -> (0 until a.length()).map { songOf(a.getJSONObject(it)) } }.orEmpty()
            dates = o.optJSONObject("when")?.let { w -> w.keys().asSequence().associateWith { w.getLong(it) } }.orEmpty()
        }
        _tube.value.forEach(YouTube::remember)
        publish()
    }

    /** The server's stars and their dates, as it last said (a sync). */
    fun putServer(starred: Set<String>, at: Map<String, Long>) { server = starred; dates = dates + at; publish(); keep() }

    /** When the song was loved, if known. */
    fun lovedAt(s: Song): Long? = dates[s.id]

    /** Your liked songs on YouTube Music, as last read (signed in; empty signed out). */
    fun putTube(songs: List<Song>) { liked = songs; songs.forEach(YouTube::remember); publish() }

    /** Every YouTube song loved: kept here, and liked there. */
    fun tubeSongs(): List<Song> = (_tube.value + liked).distinctBy { it.id }

    @Synchronized private fun publish() { _ids.value = local + server + _tube.value.map { it.id } + liked.map { it.id } }

    fun toggle(s: Song) {
        if (s.station || s.episode) return
        val on = s.id !in _ids.value
        if (on && (s.server || s.tube) && ProviderDirectory.auto(Home.dir).exists()) DownloadSong.save(s)
        YourFrequency.loved(s, on)
        dates = if (on) dates + (s.id to System.currentTimeMillis()) else dates - s.id
        when {
            s.server -> { server = if (on) server + s.id else server - s.id; scope.launch { Server.star(s.id, on) } }
            // signed in, a like there (and among your liked); else kept here
            s.tube && TubeAccount.who.value != null -> {
                TubeAccount.like(s, on)
                liked = if (on) listOf(s) + liked else liked.filter { it.id != s.id }
                _tube.value = _tube.value.filter { it.id != s.id }
            }
            s.tube -> _tube.value = if (on) _tube.value + s else _tube.value.filter { it.id != s.id }
            else -> local = if (on) local + s.id else local - s.id
        }
        publish()
        keep()
        // unloved: let go of what the love kept
        if (!on) KeepLoved.unloved(s.id)
        // and on Last.fm, beside the scrobbles
        scope.launch { LastFm.love(Home.dir, s.artist, s.title, on) }
        // told to a paired phone at its next call
        SyncHub.loved(s, on)
    }

    private fun keep() {
        val text = JSONObject().put("ids", JSONArray(local.toList())).put("server", JSONArray(server.toList()))
            .put("tube", JSONArray().apply { _tube.value.forEach { put(it.json()) } }).put("when", JSONObject(dates)).toString()
        scope.launch { runCatching { Home.write(file, text) } }
    }
}

/** The desktop bar's heart (waybar/heart/make-hearts.py), 7 x 6 on Silkscreen's grid. */
val HEART = listOf(".##.##.", "#######", "#######", ".#####.", "..###..", "...#...")

/** The heart's red: a loved song's heart, the one colour that isn't the art (2026-11-12, Bronson: "i like the look of a red heart"). */
internal val RED = Color(0xFFE8302A)

/**
 * A song's heart: 70% while not loved, red while it is (2026-11-12, a tester: it went back to looking unloved and
 * "users have no reliable way of knowing"; Bronson: red), glowing a moment as it's loved, and the word said beside it
 * (loved, or not loved) for a second. A click loves or unloves; a step brighter under the mouse.
 */
@Composable
fun Heart(song: Song?, cell: Dp = 3.dp, modifier: Modifier = Modifier) {
    if (song?.station == true || song?.episode == true) return
    val loved by Loved.ids.collectAsState()
    val on = song != null && song.id in loved
    var lovedAt by remember { mutableLongStateOf(0L) }
    var red by remember { mutableStateOf(false) }
    // what was just done, said beside it a moment
    var said by remember { mutableStateOf<String?>(null) }
    var saidAt by remember { mutableLongStateOf(0L) }
    LaunchedEffect(lovedAt) { if (lovedAt > 0) { red = true; delay(2_000); red = false } }
    LaunchedEffect(saidAt) { if (saidAt > 0) { delay(1_200); said = null } }
    LaunchedEffect(on) { if (!on) red = false }
    // the day of its 100th play, gold (an easter egg)
    val golden by EggsNow.golden.collectAsState()
    val colour by animateColorAsState(
        when { song != null && song.id in golden && !red -> GOLD; on -> RED; else -> Ink.mid },
        tween(if (red) Motion.FADE else Motion.ENTER, easing = Motion.expo), label = "heart",
    )
    // its soft red glow while it's red, as the phone's (2026-11-10): the heart again, red and blurred, under it
    val glow by androidx.compose.animation.core.animateFloatAsState(if (red) .55f else 0f, tween(if (red) Motion.FADE else 600), label = "glow")
    // loving it, a moment (the phone's, 2026-11-23): it swells and settles on ink's curve, and small pixel hearts float up and fade
    val swell = remember { androidx.compose.animation.core.Animatable(1f) }
    val rise = remember { androidx.compose.animation.core.Animatable(1f) }
    LaunchedEffect(lovedAt) {
        if (lovedAt == 0L) return@LaunchedEffect
        kotlinx.coroutines.coroutineScope {
            launch { swell.snapTo(.85f); swell.animateTo(1.3f, tween(140, easing = Motion.expo)); swell.animateTo(1f, tween(260, easing = Motion.expo)) }
            launch { rise.snapTo(0f); rise.animateTo(1f, tween(600, easing = Motion.expo)) }
        }
    }
    androidx.compose.foundation.layout.Box(modifier, contentAlignment = androidx.compose.ui.Alignment.Center) {
        if (glow > 0f) androidx.compose.foundation.layout.Box(Modifier.graphicsLayer { alpha = glow; scaleX = swell.value; scaleY = swell.value }
            .blur(cell, androidx.compose.ui.draw.BlurredEdgeTreatment.Unbounded)) { Sprite(HEART, RED, cell) }
        // the small hearts rising: five, each its own way up and a little to the side, smaller, fading as they go
        if (rise.value < 1f) {
            val p = rise.value
            for (i in 0 until 5) {
                val side = listOf(-1.6f, -.7f, .1f, .9f, 1.7f)[i]
                val up = (.7f + i % 3 * .25f) * p
                androidx.compose.foundation.layout.Box(Modifier.graphicsLayer {
                    translationX = side * cell.toPx() * 4f * p
                    translationY = -up * cell.toPx() * 16f
                    alpha = (1f - p) * (if (i % 2 == 0) 1f else .75f)
                    scaleX = .45f + i % 2 * .12f; scaleY = scaleX
                }) { Sprite(HEART, RED, cell) }
            }
        }
        androidx.compose.foundation.layout.Box(Modifier.graphicsLayer { scaleX = swell.value; scaleY = swell.value }) {
        Pixel(HEART, if (on) "unlove" else "love", colour, cell = cell) {
            val s = song ?: return@Pixel
            if (s.id !in loved) { lovedAt = System.currentTimeMillis(); said = "loved" } else said = "not loved"
            saidAt = System.currentTimeMillis()
            Loved.toggle(s)
        }
        }
        said?.let { w ->
            androidx.compose.foundation.layout.Box(Modifier.align(androidx.compose.ui.Alignment.TopCenter).offset(y = -(cell * 9)).wrapContentWidth(unbounded = true)
                .background(Ink.black).padding(horizontal = 4.dp)) {
                androidx.compose.foundation.text.BasicText(w, style = pixel(12.sp, if (w == "loved") RED else Ink.mid), maxLines = 1, softWrap = false)
            }
        }
    }
}
