package app.ink.music

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap

/**
 * The first open: ink music before anything is asked. The look first (INK MUSIC over a slow drift
 * of covers); then where your music is (this phone, your server, YouTube
 * Music, radio: the phone's files asked for only if you choose them); then a few artists you love
 * (the play build: the kinds of radio you like), which the listen page grows from.
 */
@Composable
fun Welcome(onAllowed: () -> Unit, onDone: () -> Unit) {
    var step by rememberSaveable { mutableStateOf(0) }
    val notify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    var asked by rememberSaveable { mutableStateOf(false) }
    // notifications asked once, as the last step settles (not over the first page you see)
    fun ask() {
        if (asked) return
        asked = true
        if (android.os.Build.VERSION.SDK_INT >= 33) notify.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
    fun finish() { Seeds.welcome(); onDone() }
    if (onTv()) { TvWelcome { Seeds.welcome(); onDone() }; return }
    // the artists done: with some picked (and YouTube Music to play from), their first mix; else straight in
    val last = if (YouTubeMusic.available) 4 else 3
    Box(Modifier.fillMaxSize().background(Ink.black)) {
        AnimatedContent(
            targetState = step,
            transitionSpec = {
                ContentTransform(
                    slideInHorizontally(tween(Motion.ENTER, easing = Motion.expo)) { it / 5 } + fadeIn(tween(Motion.ENTER, easing = Motion.expo)),
                    slideOutHorizontally(tween(Motion.EXIT, easing = Motion.expo)) { -it / 10 } + fadeOut(tween(Motion.EXIT)),
                )
            },
            label = "welcome",
        ) { s ->
            when (s) {
                0 -> Hello(onNext = { step = 1 }, onSkip = { ask(); finish() })
                1 -> Sources(onAllowed) { step = if (YouTubeMusic.available && LastFm.available) 2 else 3 }
                // your listening elsewhere, so ink music knows you from the first day (2026-11-11)
                2 -> KnowMe { step = 3 }
                3 -> if (YouTubeMusic.available) ArtistPicker("Pick a few artists you love", skip = true,
                        onDone = { if (Seeds.artists.value.isEmpty()) { ask(); finish() } else step = 4 })
                    else GenrePicker { ask(); finish() }
                else -> FirstMix(onPlay = { ask(); finish() }, onDone = ::finish)
            }
        }
        // where you are in it: a dot a step, the one you're on lit (the first screen has none)
        if (step > 0) Row(Modifier.align(Alignment.TopCenter).windowInsetsPadding(bars).padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (i in 1..last) Box(Modifier.size(6.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(50))
                .background(if (i == step) Ink.ink else Ink.line))
        }
    }
}

/**
 * The first open on a TV (2026-11-10, minimal): INK MUSIC on black and the one word to go on (no field of covers: two
 * dozen drawn in the dither was a long wait on a slow box); the phone paired, its code big, the one way a TV is signed
 * in; then a few artists. Each a fade, nothing sliding.
 */
@Composable
private fun TvWelcome(onDone: () -> Unit) {
    var step by rememberSaveable { mutableStateOf(0) }
    Box(Modifier.fillMaxSize().background(Ink.black)) {
        AnimatedContent(step, transitionSpec = {
            ContentTransform(fadeIn(tween(Motion.ENTER, easing = Motion.expo)), fadeOut(tween(Motion.EXIT)))
        }, label = "welcome") { s ->
            when (s) {
                0 -> TvHello { step = 1 }
                1 -> TvPair { step = 2 }
                else -> ArtistPicker("A few artists you love", skip = true, onDone = onDone)
            }
        }
    }
}

@Composable
private fun TvHello(onNext: () -> Unit) {
    val words = remember { Animatable(0f) }
    LaunchedEffect(Unit) { delay(300); words.animateTo(1f, tween(900, easing = WAVE)) }
    Column(Modifier.fillMaxSize().padding(horizontal = 72.dp).graphicsLayer { alpha = words.value }, verticalArrangement = Arrangement.Center) {
        BasicText("INK", style = headline(120.sp).copy(lineHeight = 116.sp))
        BasicText("MUSIC", style = pixel(44.sp), modifier = Modifier.padding(top = 4.dp))
        Spacer(Modifier.height(48.dp))
        Word("BEGIN", headline(32.sp), touch = 12.dp, onClick = onNext)
    }
}

@Composable
private fun TvPair(onNext: () -> Unit) {
    val ctx = LocalContext.current
    SyncPhone.start(ctx)
    val phones by SyncPhone.peers.collectAsState()
    val paired = phones.firstOrNull { !it.hub }
    Column(Modifier.fillMaxSize().padding(horizontal = 72.dp), verticalArrangement = Arrangement.Center) {
        BasicText("Your phone".head(), style = headline(48.sp))
        Spacer(Modifier.height(18.dp))
        if (paired != null) BasicText("paired with ${paired.name.lowercase()}. everything it's signed in to is here too", style = pixel(14.sp))
        else PairPhone()
        Spacer(Modifier.height(44.dp))
        Word(if (paired != null) "NEXT" else "LATER", headline(32.sp, if (paired != null) Ink.ink else Ink.mid), touch = 12.dp, onClick = onNext)
    }
}

/** INK MUSIC over covers drifting by, the line about it, and the one word to go on. */
@Composable
private fun Hello(onNext: () -> Unit, onSkip: () -> Unit) {
    val ctx = LocalContext.current
    val density = androidx.compose.ui.platform.LocalDensity.current
    // real records' covers (the full build): the well-loved artists' best-known songs, found and drawn
    // in the dither before any is shown; then the field develops at once, in one wave (2026-10-26: shown
    // as each came, it looked like pictures loading slowly)
    val ready = remember { mutableStateListOf<Developed>() }
    var revealed by remember { mutableStateOf(0) }   // how many were there when the field developed
    val wave = remember { Animatable(0f) }
    // the words (INK MUSIC, the line, BEGIN) held back till the covers are ready, then faded in just ahead of
    // them, so the two come together (2026-10-26); with no covers coming, in after a short hold
    val words = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        val start = android.os.SystemClock.elapsedRealtime()
        if (!YouTubeMusic.available) { delay(400); words.animateTo(1f, tween(700, easing = WAVE)); return@LaunchedEffect }
        launch {
            // the field when it's full enough, or a moment in with what's there (never a field of one or two);
            // offline, the words alone after 4 s
            while (ready.size < REVEAL_AT && android.os.SystemClock.elapsedRealtime() - start < 2_500) delay(50)
            while (ready.size < 6 && android.os.SystemClock.elapsedRealtime() - start < 4_000) delay(50)
            launch { words.animateTo(1f, tween(700, easing = WAVE)) }
            while (ready.size < 6) delay(50)
            delay(250)
            revealed = ready.size
            wave.animateTo(1f, tween(1_600, easing = WAVE))
        }
        val side = with(density) { COVER.toPx() }
        // each artist's cover link is kept in the app (assets, the full build), so a first open fetches the covers
        // straight away, all at once; one whose link no longer answers is found the long way (their best-known song)
        val known = runCatching { org.json.JSONObject(ctx.assets.open("welcome-covers.json").bufferedReader().use { it.readText() }) }.getOrNull()
        Seeds.offered.take(SLOTS.size).forEach { name ->
            launch {
                val d = withContext(Dispatchers.IO) {
                    val (s, c) = known?.optString(name)?.takeIf { it.isNotEmpty() }?.let { faceSong(name, it) }?.let { f -> Covers.of(ctx, f)?.let { f to it } }
                        ?: YouTubeMusic.hit(name)?.takeIf { it.art != null }?.let { h -> Covers.of(ctx, h)?.let { h to it } }
                        ?: return@withContext null
                    Looks.develop(c.image.asAndroidBitmap(), c.accent, side, density.density)?.let { f -> Developed(s, f.map { it.asImageBitmap() }) }
                }
                if (d != null && ready.none { it.song.art == d.song.art }) ready.add(d)
            }
        }
    }
    Box(Modifier.fillMaxSize()) {
        if (revealed > 0) Drift(ready, revealed, wave.value, Modifier.fillMaxSize().alpha(.6f))
        // no covers to show (the play build, or offline): the kinds of music, drifting by as words
        else if (!YouTubeMusic.available) WordDrift(Stations.genres.map { it.first }, Modifier.fillMaxSize())
        Column(Modifier.fillMaxSize().windowInsetsPadding(bars).navigationBarsPadding().padding(horizontal = 28.dp, vertical = 24.dp)
            .graphicsLayer { alpha = words.value }) {
            Spacer(Modifier.weight(1f))
            // the two close: INK's line is as tall as its letters, MUSIC tucked up under it
            BasicText("INK", style = headline(96.sp).copy(lineHeight = 84.sp))
            BasicText("MUSIC", style = pixel(40.sp).copy(lineHeight = 40.sp), modifier = Modifier.offset(y = (-6).dp))
            Spacer(Modifier.height(22.dp))
            BasicText("designed around the music you love", style = pixel(13.sp, Ink.mid))
            Spacer(Modifier.height(30.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Pill("Begin", filled = true, onClick = onNext)
                Chip("skip", false, Modifier.padding(start = 12.dp), act = true, onClick = onSkip)
            }
        }
    }
}

/**
 * The last step: the first mix, made from the artists you picked: their faces, one line, and a play (never started for
 * you: it plays when you press, and notifications are asked then). "not now" goes straight in.
 */
@Composable
private fun FirstMix(onPlay: () -> Unit, onDone: () -> Unit) {
    val picks = remember { Seeds.artists.value }
    val scope = rememberCoroutineScope()
    var starting by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().windowInsetsPadding(bars).navigationBarsPadding().padding(horizontal = 28.dp, vertical = 24.dp)) {
        Spacer(Modifier.height(20.dp))
        BasicText("Your first mix".head(), style = headline(40.sp))
        Spacer(Modifier.height(8.dp))
        BasicText("from ${picks.size} ${if (picks.size == 1) "artist" else "artists"} you picked. play it when you're ready; listen is waiting behind it",
            style = pixel(12.sp, Ink.mid))
        Spacer(Modifier.height(24.dp))
        // their faces, one after another
        val shown = picks.filter { it.face != null }.take(5)
        // the first big, the rest small under it, each coming in a beat after the last
        @Composable fun Rises(i: Int, modifier: Modifier, content: @Composable () -> Unit) {
            val seen = remember { Animatable(0f) }
            LaunchedEffect(Unit) { delay(250L + i * 140L); seen.animateTo(1f, tween(Motion.ENTER + 200, easing = Motion.expo)) }
            Column(modifier.graphicsLayer { alpha = seen.value; translationY = (1f - seen.value) * 24f }) { content() }
        }
        shown.firstOrNull()?.let { a ->
            Rises(0, Modifier.fillMaxWidth()) {
                CoverOf(faceSong(a.name, a.face!!), a.name, Modifier.fillMaxWidth().aspectRatio(1f))
                BasicText(a.name.lowercase(), style = pixel(14.sp, Ink.ink), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
            }
        }
        if (shown.size > 1) Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            for (c in 0 until 4) {
                val a = shown.getOrNull(c + 1)
                if (a == null) { Spacer(Modifier.weight(1f)); continue }
                Rises(c + 1, Modifier.weight(1f)) {
                    CoverOf(faceSong(a.name, a.face!!), a.name, Modifier.fillMaxWidth().aspectRatio(1f))
                    BasicText(a.name.lowercase(), style = pixel(12.sp, Ink.mid), maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                }
            }
        }
        Spacer(Modifier.weight(1f))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Pill(if (starting) "Finding songs" else "Play", filled = true, off = starting) {
                if (starting) return@Pill
                starting = true
                scope.launch {
                    // each artist's best-known song (kept with them), shuffled; YouTube Music's radio from the first behind it
                    val hits = withContext(Dispatchers.IO) {
                        picks.map { a -> async { a.hit ?: YouTubeMusic.hit(a.name)?.also { Seeds.found(a.name, it) } } }.awaitAll().filterNotNull().shuffled()
                    }
                    if (hits.isNotEmpty()) {
                        Playback.play(hits, 0)
                        val more = withContext(Dispatchers.IO) { YouTubeMusic.related(hits.first().id) }
                        Playback.follow(hits.first(), more)
                    }
                    onPlay()
                }
            }
            Chip("not now", false, Modifier.padding(start = 12.dp), act = true, onClick = onDone)
        }
    }
}

/** A cover found and drawn in the dither, from black to the whole of it (the player's own drawing, at the size it's shown). */
private class Developed(val song: Song, val frames: List<androidx.compose.ui.graphics.ImageBitmap>)

private val COVER = 150.dp
/** How many ready before the field develops (else 2.5 s in, with what's there). */
private const val REVEAL_AT = 15
/** The wave's curve: gentle at both ends, so it reads as one movement across the field. */
private val WAVE = androidx.compose.animation.core.CubicBezierEasing(.45f, 0f, .2f, 1f)
/** How far behind the first cover the last one starts, as a part of the wave. */
private const val SPREAD = .8f

/** A cover at `shown` (0 black, 1 whole), the brightest dots first. */
@Composable
private fun Looked(d: Developed, shown: Float) {
    val f = d.frames
    if (shown <= 0f) { Box(Modifier.size(COVER)); return }
    androidx.compose.foundation.Image(f[((shown * f.size).toInt()).coerceIn(0, f.size - 1)], null, Modifier.size(COVER).soft(),
        contentScale = androidx.compose.ui.layout.ContentScale.Crop, filterQuality = androidx.compose.ui.graphics.FilterQuality.None)
}

/** Where the covers go, spread over the three rows (row * 8 + place), not filling the top row first. */
private val SLOTS = intArrayOf(9, 2, 21, 13, 5, 18, 11, 0, 23, 15, 7, 19, 3, 12, 17, 6, 22, 1, 10, 16, 4, 20, 14, 8)

/**
 * Three rows of covers sliding by, each its own way and pace, wider than the screen. Those there when it
 * opened develop together as a wave from the top left to the bottom right; one found later develops on
 * its own as slowly, in a place that was empty.
 */
@Composable
private fun Drift(covers: List<Developed>, revealed: Int, wave: Float, modifier: Modifier) {
    val t = rememberInfiniteTransition(label = "drift")
    val run by t.animateFloat(0f, 1f, infiniteRepeatable(tween(60_000, easing = LinearEasing), RepeatMode.Reverse), label = "run")
    BoxWithConstraints(modifier.clipToBounds()) {
    val screen = maxWidth
    Column(Modifier.padding(top = 40.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // each slot's cover, and whether it came before the field developed
        val at = arrayOfNulls<Int>(SLOTS.size).also { slot -> covers.take(SLOTS.size).indices.forEach { i -> slot[SLOTS[i]] = i } }
        for (row in 0 until 3) {
            val way = if (row % 2 == 0) -1 else 1
            val shift = (way * run * 220 - 110 * way).dp
            // the row is wider than the screen, centred on it, then shifted
            val left = (screen - (COVER * 8 + 12.dp * 7)) / 2 + shift
            Row(Modifier.requiredWidth(COVER * 8 + 12.dp * 7).offset(x = shift), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                for (place in 0 until 8) {
                    val i = at[row * 8 + place]
                    if (i == null) { Box(Modifier.size(COVER)); continue }
                    val d = covers[i]
                    key(d.song.id) {
                        if (i < revealed) {
                            // its place in the wave, by where it is on the screen: across first, then down
                            val across = ((left + (COVER + 12.dp) * place + COVER / 2) / screen).coerceIn(0f, 1f)
                            val start = (across * .75f + row / 2f * .25f) * SPREAD
                            Looked(d, ((wave * (1f + SPREAD) - start)).coerceIn(0f, 1f))
                        } else {
                            val own = remember { Animatable(0f) }
                            LaunchedEffect(Unit) { own.animateTo(1f, tween(1_600, easing = WAVE)) }
                            Looked(d, own.value)
                        }
                    }
                }
            }
        }
    }
    }
}

/** Words in rows, huge and faint, sliding by each its own way (the welcome without covers). */
@Composable
private fun WordDrift(words: List<String>, modifier: Modifier) {
    val t = rememberInfiniteTransition(label = "words")
    val run by t.animateFloat(0f, 1f, infiniteRepeatable(tween(50_000, easing = LinearEasing), RepeatMode.Reverse), label = "run")
    Column(modifier.clipToBounds().padding(top = 30.dp)) {
        words.chunked(3).take(4).forEachIndexed { row, list ->
            val way = if (row % 2 == 0) -1 else 1
            BasicText(list.joinToString("  ").head(), style = headline(88.sp, Ink.dim), maxLines = 1, softWrap = false,
                modifier = Modifier.requiredWidth(1400.dp).offset(x = (way * run * 300 - 150 * way).dp))
        }
    }
}

/** Where your music is: each a word, lit once it's there. */
@Composable
private fun Sources(onAllowed: () -> Unit, onNext: () -> Unit) {
    val ctx = LocalContext.current
    var phone by remember { mutableStateOf(Library.allowed(ctx)) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        phone = Library.allowed(ctx); if (phone) onAllowed()
    }
    val account by Server.account.collectAsState()
    var server by remember { mutableStateOf(false) }
    val tv = onTv()
    SyncPhone.start(ctx)
    val phones by SyncPhone.peers.collectAsState()
    androidx.compose.foundation.lazy.LazyColumn(
        Modifier.fillMaxSize().windowInsetsPadding(bars).navigationBarsPadding(),
        contentPadding = PaddingValues(horizontal = 28.dp, vertical = 24.dp),
    ) {
        item {
            BasicText("Where's your music?".head(), style = headline(40.sp))
            Spacer(Modifier.height(8.dp))
            BasicText("all of these, or any. you can change it later in settings", style = pixel(12.sp, Ink.mid))
            Spacer(Modifier.height(26.dp))
            // a TV: signed in from the phone, nothing typed with the remote ([TvHub])
            if (tv) {
                Source("from your phone", phones.firstOrNull()?.let { "paired with ${it.name.lowercase()}: signed in to what it is" }
                    ?: "sign this tv in to everything ink music on your phone is", phones.isNotEmpty()) {}
                if (phones.isEmpty()) Box(Modifier.padding(top = 4.dp, bottom = 18.dp)) { PairPhone() }
            }
            if (!tv) Source("this phone", if (phone) "its music files, read" else "the music files on it", phone) {
                if (!phone) ask.launch(Library.permission)
            }
            Source("your server", account?.let { "signed in at ${it.base.substringAfter("://")}" } ?: "navidrome or any subsonic server", account != null) {
                server = !server
            }
            if (server && account == null) Box(Modifier.padding(top = 4.dp, bottom = 18.dp)) { SignIn() }
            if (YouTubeMusic.available) {
                // no account needed; signing in (if you like) brings your liked songs, playlists and artists in
                val who by YouTubeAccount.who.collectAsState()
                Source("YouTube Music", who?.let { w -> "signed in as ${w.name.ifEmpty { w.handle }.lowercase()}" }
                    ?: "search and play anything, no account needed", true) {}
                if (who == null && !tv) Column(Modifier.padding(bottom = 14.dp)) {
                    Chip("sign in", false, Modifier.padding(top = 6.dp), act = true) { YouTubeAccount.openSignIn(ctx) }
                    Spacer(Modifier.height(6.dp))
                    BasicText("if you like: your liked songs, playlists and artists. ink music isn't youtube's own app, " +
                        "and google could, rarely, mind one being used. your sign-in stays on this phone", style = pixel(12.sp, Ink.mid))
                }
            }
            Source("radio", "thousands of stations, every kind of music", true) {}
            Spacer(Modifier.height(30.dp))
            Pill("Next", filled = true, onClick = onNext)
        }
    }
}

/**
 * Your listening elsewhere (2026-11-11: someone new was a stranger to ink music however many years they'd played):
 * Last.fm or ListenBrainz, by your name alone, brought in ([Brought]) so INK, listen and the mixes know you today;
 * the artists picked next start from it. Or skipped.
 */
@Composable
private fun KnowMe(onNext: () -> Unit) {
    val ctx = LocalContext.current
    var where by remember { mutableStateOf("last.fm") }
    var name by remember { mutableStateOf("") }
    var bringing by remember { mutableStateOf(false) }
    var said by remember { mutableStateOf<String?>(null) }
    fun go() {
        if (bringing || name.isBlank()) return
        bringing = true; said = null
        Fresh.bringIn(ctx, name, brainz = where == "listenbrainz") { b ->
            bringing = false
            if (b == null) said = "$where has no listening under that name" else onNext()
        }
    }
    Column(Modifier.fillMaxSize().windowInsetsPadding(bars).navigationBarsPadding().padding(horizontal = 28.dp, vertical = 24.dp)) {
        BasicText("Do you scrobble?".head(), style = headline(40.sp))
        Spacer(Modifier.height(8.dp))
        BasicText("your listening on last.fm or listenbrainz, brought in by your name, so ink music knows you from today. " +
            "nothing's sent there, and no password", style = pixel(12.sp, Ink.mid))
        Spacer(Modifier.height(26.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (w in listOf("last.fm", "listenbrainz"))
                Chip(w, where == w) { where = w }
        }
        Spacer(Modifier.height(18.dp))
        Field("your $where name", name, { name = it }, "", androidx.compose.ui.text.input.KeyboardType.Text)
        said?.let { BasicText(it, style = pixel(12.sp, Ink.ink)); Spacer(Modifier.height(10.dp)) }
        Spacer(Modifier.weight(1f))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Chip("skip", false, Modifier.padding(end = 12.dp), act = true, onClick = onNext)
            Pill(if (bringing) "Bringing it in" else "Bring it in", filled = !(name.isBlank() || bringing), off = name.isBlank() || bringing) { go() }
        }
    }
}

/** A source: its name big, lit when it's there (selection is brightness), a line on it under. */
@Composable
private fun Source(name: String, said: String, on: Boolean, onClick: () -> Unit) {
    val card = androidx.compose.foundation.shape.RoundedCornerShape(20.dp)
    Column(Modifier.fillMaxWidth().padding(vertical = 5.dp).pressScale().clip(card).background(Ink.raised).border(1.dp, if (on) Ink.mid else Ink.line, card)
        .clickable(remember { MutableInteractionSource() }, indication = null, onClick = felt(then = onClick)).padding(horizontal = 18.dp, vertical = 14.dp)) {
        BasicText(name.head(), style = headline(26.sp, if (on) Ink.ink else Ink.mid))
        BasicText(said, style = pixel(12.sp, Ink.mid), modifier = Modifier.padding(top = 4.dp))
    }
}

/**
 * Artists to pick, as faces: the library's most-heard first, then well-loved ones; "find" for
 * anyone else. Picked are lit, the rest dimmed. Done keeps them ([Seeds]); the first open may skip.
 */
@Composable
fun ArtistPicker(title: String, skip: Boolean, onDone: () -> Unit) {
    val ctx = LocalContext.current
    val songs by Library.songs.collectAsState()
    val picked = remember { mutableStateListOf<String>().apply { addAll(Seeds.artists.value.map { it.name }) } }
    val found = remember { mutableStateListOf<String>() }
    // the library's own, by how many songs, before the well-loved ones
    val mine = remember(songs) {
        songs.flatMap { it.artist.split(", ") }.filter { it != "unknown" }.groupingBy { it }.eachCount()
            .entries.sortedByDescending { it.value }.take(9).map { it.key }
    }
    // the order holds still as you pick (what you'd picked before, then the library's, then the well-loved);
    // only an artist found by name comes in at the top
    val first = remember(mine) { (Seeds.artists.value.map { it.name } + mine + Seeds.offered).distinctBy { it.lowercase() } }
    // signed in to YouTube Music: your artists there first, and on the first open already picked
    // (press done and you're through); later, from settings, offered but not picked for you
    val tube by YouTubeAccount.artists.collectAsState()
    val yours = remember { mutableStateListOf<String>() }
    LaunchedEffect(tube) {
        tube.take(12).forEach { a ->
            if (yours.none { it.equals(a.name, ignoreCase = true) }) {
                yours.add(a.name)
                if (skip && picked.none { it.equals(a.name, ignoreCase = true) }) picked.add(a.name)
            }
        }
    }
    // your listening brought in (the step before): your nearest there offered, and on the first open picked
    val brought by Fresh.brought.collectAsState()
    LaunchedEffect(brought) {
        brought.flatMap { it.artists.entries }.sortedByDescending { it.value }.map { it.key }.distinctBy { it.lowercase() }.take(12).forEach { n ->
            if (yours.none { it.equals(n, ignoreCase = true) }) {
                yours.add(n)
                if (skip && picked.none { it.equals(n, ignoreCase = true) }) picked.add(n)
            }
        }
    }
    val offered = (found + yours + first).distinctBy { it.lowercase() }
    var query by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    fun find() {
        val q = query.trim(); if (q.isEmpty()) return
        scope.launch {
            val a = withContext(Dispatchers.IO) { YouTubeMusic.artist(q) } ?: return@launch
            if (a.name !in found) found.add(0, a.name)
            if (a.name !in picked) picked.add(a.name)
            query = ""
        }
    }
    // a TV's screen is wide and seen from across the room: six across, not the phone's three
    val across = if (onTv()) 6 else 3
    Box(Modifier.fillMaxSize().background(Ink.black)) {
        LazyVerticalGrid(
            GridCells.Fixed(across),
            Modifier.fillMaxSize().windowInsetsPadding(bars),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 140.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item(span = { GridItemSpan(across) }) {
                Column {
                    BasicText(title.head(), style = headline(36.sp))
                    Spacer(Modifier.height(8.dp))
                    BasicText(if (yours.isNotEmpty() && skip) "yours from youtube music, picked. your listen page grows from them: their mixes, their records"
                        else "your listen page grows from them: their mixes, their records", style = pixel(12.sp, Ink.mid))
                    Spacer(Modifier.height(16.dp))
                    // (no find on a TV: typed with a remote)
                    if (!onTv()) Row(Modifier.fillMaxWidth().border(1.dp, Ink.line, androidx.compose.foundation.shape.RoundedCornerShape(50)).padding(horizontal = 18.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        BasicText("find > ", style = pixel(14.sp, Ink.dim))
                        BasicTextField(query, { query = it }, singleLine = true, textStyle = pixel(14.sp), cursorBrush = SolidColor(Ink.ink),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { find() }),
                            modifier = Modifier.weight(1f))
                        if (query.isNotBlank()) Chip("add", true) { find() }
                    }
                    Spacer(Modifier.height(4.dp))
                }
            }
            items(offered, key = { it.lowercase() }) { name ->
                val on = name in picked
                Face(name, on) { if (on) picked.remove(name) else picked.add(name) }
            }
        }
        // done, over the foot, on black
        Row(
            // above the mini player when there is one
            Modifier.align(Alignment.BottomCenter).padding(bottom = LocalFoot.current).fillMaxWidth().background(Ink.black)
                .then(if (LocalFoot.current == 0.dp) Modifier.navigationBarsPadding() else Modifier)
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(if (picked.isEmpty()) "pick a few" else "${picked.size} picked", style = pixel(12.sp, Ink.mid), modifier = Modifier.weight(1f))
            if (skip) Chip("skip", false, Modifier.padding(end = 12.dp), act = true, onClick = onDone)
            Pill("Done", filled = picked.isNotEmpty(), off = picked.isEmpty()) {
                if (picked.isEmpty() && !skip) return@Pill
                scope.launch {
                    val faces = withContext(Dispatchers.IO) { picked.map { n -> Seeds.Artist(n, YouTubeMusic.artist(n)?.face, Seeds.artists.value.firstOrNull { it.name == n }?.hit) } }
                    Seeds.setArtists(faces)
                    Listen.load(ctx)
                    onDone()
                }
            }
        }
    }
}

/** An artist's face (their photo, found by name; ink's sleeve with the name till then), their name under it. */
@Composable
private fun Face(name: String, on: Boolean, onClick: () -> Unit) {
    val face by produceState<String?>(null, name) { value = withContext(Dispatchers.IO) { YouTubeMusic.artist(name)?.face } }
    val shown = face?.let { faceSong(name, it) }
    Column(Modifier.alpha(if (on) 1f else .45f).clickable(remember { MutableInteractionSource() }, indication = null, onClick = felt(then = onClick))) {
        CoverOf(shown, name, Modifier.fillMaxWidth().aspectRatio(1f))
        BasicText(name.lowercase(), style = pixel(12.sp, if (on) Ink.ink else Ink.mid), maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp))
    }
}

/** The play build's last step: the kinds of radio you like, as words, lit when picked. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GenrePicker(onDone: () -> Unit) {
    val picked = remember { mutableStateListOf<String>().apply { addAll(Seeds.genres.value) } }
    Column(Modifier.fillMaxSize().windowInsetsPadding(bars).navigationBarsPadding().padding(horizontal = 28.dp, vertical = 24.dp)) {
        BasicText("What do you like?".head(), style = headline(40.sp))
        Spacer(Modifier.height(8.dp))
        BasicText("radio for these comes first", style = pixel(12.sp, Ink.mid))
        Spacer(Modifier.height(24.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Stations.genres.forEach { (word, _) ->
                val on = word in picked
                Chip(word.lowercase(), on, act = true) { if (on) picked.remove(word) else picked.add(word) }
            }
        }
        Spacer(Modifier.weight(1f))
        Pill("Done", filled = true) { Seeds.setGenres(picked.toList()); onDone() }
    }
}

