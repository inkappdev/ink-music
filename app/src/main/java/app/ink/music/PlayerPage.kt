package app.ink.music

import androidx.compose.ui.draw.blur
import androidx.compose.ui.layout.layout
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.basicMarquee
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.layout.positionInParent
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.focusable
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.foundation.focusGroup
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.wrapContentWidth
import kotlin.math.roundToInt
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import dev.chrisbanes.haze.hazeSource
import kotlin.math.PI
import kotlin.math.atan2

/**
 * The player's small words, a size up from the library's and brighter (2026-10-26, after a
 * tester couldn't read them): they're read over the cover's look, not black. Said things (the artist,
 * the times, the top row) at 75%, not 55%; what's off (shuffle, repeat, sleep, lyrics) at 32%, not 17%.
 */
private val SMALL = 13.sp
/** The artist and record under the title (2026-12-04: a little bigger, they were hard to read). */
private val WORDS = 15.sp
/** The top row's words (how songs turn, sleep), a step up from SMALL: read over the background (2026-11-25, Bronson). */
private val TOP = 15.sp
private val SAID = Ink.ink.copy(alpha = .75f)
private val OFF = Ink.ink.copy(alpha = .32f)

/** A scrub in progress (`at`, the finger's), shared by the line and the clickwheel. */
private class Scrub { var at by mutableStateOf<Long?>(null) }

/**
 * The player, the whole screen, over the cover in its look (ink's desk clock looks: blur,
 * pixels, dither, or plain). The times over the line, the line ruled along the cover's top
 * edge filling in its colour (drag or tap it, or circle a thumb round the cover, to scrub), the
 * song, back / pause / next / lyrics, and the artist as the giant marquee along the foot. With
 * lyrics on and a song that has synced lines, they take the cover's place and the cover sits
 * small beside the song, still under the line. A new song is the iPod's push. Pull down to close.
 */
@Composable
fun PlayerPage(onClose: () -> Unit, onOpen: (Page) -> Unit = {}, onStop: () -> Unit = onClose) {
    val ctx = LocalContext.current
    val now by Playback.now.collectAsState()
    // a blend (TRANSITIONS): in its first half the song leaving is still what's shown, its cover, its words; at the
    // middle, as the bass goes across, the new one pushes in (the screen changes as the music does,
    // 2026-11-01: the times jumped as the songs changed)
    val real = now
    val mixFrom by Playback.mixFrom.collectAsState()
    val mixK = rememberMixing(real?.mix)
    val n = if (mixK != null && mixK < .5f && mixFrom != null) mixFrom else real
    // a station's song found on YouTube Music: added to a list, loved (OnAirSong)
    val airedSong = rememberAiredSong(n)
    // the songs either side read ahead, their covers at the sleeve's size, so a push lands on a cover, not a wait
    LaunchedEffect(n?.song?.id, n?.index) {
        val at = n?.index ?: return@LaunchedEffect
        val px = ctx.resources.displayMetrics.widthPixels.coerceIn(640, 1440)
        val q = Playback.queue.value
        listOfNotNull(q.getOrNull(at + 1)?.song, q.getOrNull(at - 1)?.song).filter { !it.station && Covers.kept(it.albumId) == null }
            .forEach { runCatching { Covers.of(ctx, it, px) } }
    }
    var dir by remember { mutableIntStateOf(1) }   // the push's way: next in from the right, back from the left
    var queueUp by remember { mutableStateOf(false) }
    // into a playlist, from here (2026-10-29): your lists over the player, and back
    var addUp by remember { mutableStateOf(false) }
    var added by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(added) { if (added != null) { delay(3_000); added = null } }
    var playOnUp by remember { mutableStateOf(false) }
    val playOnAsked by PlayOnAsk.asked.collectAsState()
    LaunchedEffect(playOnAsked) { if (playOnAsked) { playOnUp = true; PlayOnAsk.asked.value = false } }
    var heardUp by remember { mutableStateOf(false) }
    // a lossless song's moment across the cover, while it types (the word at the top waits for it)
    var typing by remember { mutableStateOf(false) }
    androidx.activity.compose.BackHandler(playOnUp) { playOnUp = false }
    val close by rememberUpdatedState(onClose)
    val scrub = remember { Scrub() }
    androidx.activity.compose.BackHandler(queueUp) { queueUp = false }
    androidx.activity.compose.BackHandler(addUp) { addUp = false }
    androidx.activity.compose.BackHandler(heardUp) { heardUp = false }
    // sleep's choices in the controls' second row, open (#7: sleep back on the player, 2026-11-24)
    var sleepUp by remember { mutableStateOf(false) }
    androidx.activity.compose.BackHandler(sleepUp) { sleepUp = false }
    // the controls folded away under the lyrics, by a tap on them (#11); back, or a tap again, brings them
    var folded by remember { mutableStateOf(false) }
    // full screen, as chosen (settings, the look): the status and navigation bars away while the player's up, a swipe
    // from the edge brings them a moment (as the records sideways); the cutout still kept clear (displayCutout below)
    val fullScreen by PlayerRoom.full.collectAsState()
    if (fullScreen && !onTv()) {
        val window = (ctx as? android.app.Activity)?.window
        androidx.compose.runtime.DisposableEffect(window) {
            val bars = window?.let { androidx.core.view.WindowCompat.getInsetsController(it, it.decorView) }
            bars?.systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            bars?.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
            onDispose { bars?.show(androidx.core.view.WindowInsetsCompat.Type.systemBars()) }
        }
    }
    // pulled down, the player comes with the finger: past a fifth of the screen (or flung) it goes, else it settles
    // back (it had closed on a pull without moving, and a tester found no pull at all)
    val pull = remember { androidx.compose.animation.core.Animatable(0f) }
    val pullScope = androidx.compose.runtime.rememberCoroutineScope()
    val tall = with(LocalDensity.current) { androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp.dp.toPx() }
    val reach = tall / 5f
    // let go: past a fifth (or flung down) it goes on down off the screen at the finger's speed, one movement, and only
    // then is closed (2026-11-09: it stopped where the thumb left it and faded there, two goings); else it settles back
    fun letGo(vy: Float) {
        if (pull.value > reach || (vy > 1_800f && pull.value > 0f)) {
            Hints.did(Hints.CLOSE)
            pullScope.launch {
                pull.animateTo(tall, tween(Motion.ENTER, easing = Motion.expo), initialVelocity = vy.coerceAtLeast(0f))
                close()
            }
        } else pullScope.launch { pull.animateTo(0f, tween(Motion.ENTER, easing = Motion.expo), initialVelocity = vy) }
    }
    fun settle() { pullScope.launch { pull.animateTo(0f, tween(Motion.EXIT, easing = Motion.expo)) } }
    // a light tick crossing the point where letting go closes it, each way (as pulling down to find)
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    LaunchedEffect(Unit) {
        snapshotFlow { pull.value > reach }.distinctUntilChanged().drop(1).collect {
            if (pull.isRunning) return@collect   // its own going and settling say nothing
            haptic.performHapticFeedback(if (it) androidx.compose.ui.hapticfeedback.HapticFeedbackType.GestureThresholdActivate
                else androidx.compose.ui.hapticfeedback.HapticFeedbackType.SegmentFrequentTick)
        }
    }
    Box(
        // read before the layer that moves, so the finger's place is the screen's, not the sliding page's
        Modifier.fillMaxSize()
            .pointerInput(Unit) {
                val speed = androidx.compose.ui.input.pointer.util.VelocityTracker()
                detectVerticalDragGestures(
                    onDragStart = { speed.resetTracking() },
                    onDragEnd = { letGo(speed.calculateVelocity().y) },
                    onDragCancel = { settle() },
                ) { c, dy ->
                    c.consume()
                    speed.addPosition(c.uptimeMillis, c.position)
                    pullScope.launch { pull.snapTo((pull.value + dy).coerceAtLeast(0f)) }
                }
            }
            // pulled, it comes down with the finger, solid (thinned as it came, the library showed through it doubled)
            .graphicsLayer { translationY = pull.value }
            .background(Ink.black)
            .noFocus().clickable(remember { MutableInteractionSource() }, indication = null) {},   // nothing under it takes a tap
    ) {
        if (n == null) {
            Column(Modifier.windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout)).padding(20.dp)) {
                BasicText("NOTHING PLAYING", style = headline(32.sp))
            }
            return@Box
        }
        // the cover at the screen's width: it's shown nearly that wide, and the look behind is drawn from it
        val wide = LocalContext.current.resources.displayMetrics.widthPixels.coerceIn(640, 1440)
        val cover = rememberCover(n.song, wide)
        val accent by animateColorAsState(lineColour(cover?.accent ?: Ink.ink), tween(Motion.ENTER), label = "accent")
        // the line's own song (the one really playing) and, in a blend, the two songs' accents for the crossfader
        val line = real ?: n
        val newAccent = rememberCover(line.song, wide)?.accent ?: Ink.ink
        val oldAccent = rememberCover(mixFrom?.song, wide)?.accent ?: Ink.mid
        // the cover in its look behind it all; what nears the controls' black bar softens (ink's bars)
        val frost = dev.chrisbanes.haze.rememberHazeState()
        // black inside the source: the look and its grain are drawn over black there as on the screen (over
        // nothing, the grain's overlay blend came out lighter, a light strip over the bar)
        Box(Modifier.fillMaxSize().hazeSource(frost).background(Ink.black)) { Backdrop(cover, n) }
        val sing by Lyrics.on.collectAsState()
        val lineLow by PlayerRoom.low.collectAsState()
        // a TV looks them up with lyrics off too: its lyrics word is there only for a song with timed lines (2026-11-10)
        val tv = onTv()
        val lines = rememberLines(n, sing || tv)
        val lyric = rememberLyric(n, lines)?.takeIf { sing || !tv }
        // the next song's words still being looked for: the lyrics' place kept, empty, so the big cover doesn't pop up
        // between songs and the controls stay folded (2026-11-24, Bronson: "feels glitchy"); a song found to have none
        // gives it up
        var hadWords by remember { mutableStateOf(false) }
        if (lyric != null) hadWords = true else if (!sing || lines?.isEmpty() == true) hadWords = false
        val held = lyric ?: if (sing && !tv && lines == null && hadWords) Lyric(emptyList(), -1) else null
        val timed = lines?.firstOrNull()?.let { it.at >= 0 } == true
        // the artist read ahead (their name, here, is a way to their page)
        val artist = artistOf(n)
        LaunchedEffect(artist) { artist?.let { YouTubeAccount.warm(ctx, it) } }
        val look by Looks.on.collectAsState()
        val scope = androidx.compose.runtime.rememberCoroutineScope()
        // share: a tap sends the song's link (its page on inkhome.app); held, the poster for a story
        val share = { scope.launch { Hints.did(Hints.SHARED); ShareCard.shareLink(ctx, n, look) }; Unit }
        val poster = { scope.launch { Hints.did(Hints.POSTER); ShareCard.share(ctx, n, look) }; Unit }
        // an episode's notes where a song's lyrics go, shown by the same word
        val episode = n.song?.episode == true
        val notes = if (episode && sing) remember(n.song?.id) { Pods.notes(n.song!!.id) }.takeIf { it.isNotBlank() } else null
        // the controls and the words under them: under the cover on the phone, beside it on a TV (where the remote
        // starts on play)
        val playFocus = remember { androidx.compose.ui.focus.FocusRequester() }
        val controls = @Composable {
            // what's played with, drawn (as the speaker is), by how often it's pressed: play in the middle, under the
            // thumb, the biggest; back and next either side; shuffle and repeat a size smaller at the ends, lit when on.
            // A play shape says what it does, where "play" and "pause" read as a state to a tester (2026-10-28)
            // the system's back swipe off along this row: a thumb skipping fast, starting at the edge by repeat, went
            // back, the player closed, and the next taps fell on INK's moods under it (2026-11-20)
            Row(
                Modifier.fillMaxWidth().systemGestureExclusion().padding(horizontal = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically,
            ) {
                if (episode) {
                    // an episode: its speed at the left, back 15 s and on 30 s either side of play, its notes at the right
                    EpisodeControls(n, notesOn = sing && notes != null)
                    return@Row
                }
                Pixel(SHUFFLE, if (n.shuffle) "shuffle, on" else "shuffle, off", if (n.shuffle) Ink.ink else OFF, square = true) { Playback.shuffle() }
                Pixel(BACK, "back", Ink.ink, cell = 3.dp, square = true) { dir = -1; Playback.previous() }
                // held: stop (its own pill gone from the row under, 2026-12-18, Bronson: the least used of four)
                Pixel(if (n.playing) PAUSE else PLAY, if (n.playing) "pause" else "play", Ink.ink, Modifier.focusRequester(playFocus), cell = 3.dp, square = true,
                    onLongClick = if (onTv()) null else ({ Playback.stop(); onStop() })) { Playback.toggle() }
                Pixel(NEXT, "next", Ink.ink, cell = 3.dp, square = true) { dir = 1; Playback.next() }
                val repeat = n.repeat
                Pixel(
                    if (repeat == androidx.media3.common.Player.REPEAT_MODE_ONE) REPEAT_ONE else REPEAT,
                    when (repeat) { androidx.media3.common.Player.REPEAT_MODE_ONE -> "repeat one"; androidx.media3.common.Player.REPEAT_MODE_OFF -> "repeat, off"; else -> "repeat, on" },
                    if (repeat != androidx.media3.common.Player.REPEAT_MODE_OFF) Ink.ink else OFF, square = true,
                ) { Playback.repeat() }
            }
            Spacer(Modifier.height(8.dp))
            // selection is brightness: lit is on; on, for a song lrclib has no synced lines for, it says so
            // (lit with the cover still there read as broken to a tester)
            val none = sing && lines?.isEmpty() == true
            if (sleepUp && !episode) SleepChoices { sleepUp = false } else Modes(n, if (episode) (if (sing && notes == null) "no notes" else "notes") else if (none) "no lyrics" else "lyrics",
                if (episode) notes != null else sing && !none, onQueue = { queueUp = true }, onStop = onStop,
                episode = episode,
                lyricsWord = true, onFind = if (none && !tv) ({ onOpen(Page.Words(n.title, n.artist)) }) else null)
        }
        // a TV: what opens over the player (the queue, the speakers, a list, what's heard) has the remote; the player under it none
        val over = queueUp || addUp || playOnUp || heardUp
        TvRefocus(over)
        if (onTv()) Box(Modifier.covered(over)) {
            TvPlayer(n, line, accent, scrub, mixK, oldAccent, newAccent, dir, typing, { typing = it }, lyric, notes, sing, onOpen, share,
                onHeard = { heardUp = true }, onQueue = { queueUp = true }, onSpeaker = { playOnUp = true }, onClose = onClose, playFocus = playFocus, own = !over, controls = controls)
        }
        else Column(
            Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout)),
        ) {
            Fit(least = 12f / 13) {
                // where in the queue (a tap opens it); where it plays, a pixel speaker (as the heart is drawn) in the
                // middle, lit while it's a speaker, dim on the phone, a tap opens every speaker (its name is under the
                // title: "flac on bedroom speaker", a long one here pushed close off the row); close. The look is chosen
                // in settings, the look, now (its three layers there, each its own: 2026-10-30)
                // mirrored (2026-11-24, Bronson: four parts read lopsided): how songs turn into the next at the left
                // edge, sleep at the right, close in the very middle; the speaker went down beside what's heard, over the cover
                Centred(
                    start = { if (n.song?.episode != true && n.song?.station != true) FadesWord(pixel(TOP, SAID)) },
                    // close a size up (2026-11-25, Bronson: the arrow and the words a bit bigger)
                    middle = { Pixel(CLOSE, "close", SAID, cell = 3.dp, onClick = onClose) },
                    end = { SleepWord(n, sleepUp) { sleepUp = !sleepUp } },
                    // 8 dp over and under (14 till 2026-12-18, Bronson: the times sat too far under the arrow)
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
                )
            }
            val words = held != null || notes != null
            val fold = folded && held != null
            androidx.activity.compose.BackHandler(fold) { folded = false }
            AnimatedContent(
                targetState = words, modifier = Modifier.weight(1f),
                transitionSpec = { fadeIn(tween(Motion.ENTER, easing = Motion.expo)) togetherWith fadeOut(tween(Motion.EXIT, easing = Motion.expo)) },
                label = "lyrics",
            ) { withLyrics ->
                Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
                    if (withLyrics && (held != null || notes != null)) {
                        if (notes != null) NotesBlock(notes, Modifier.weight(1f).fillMaxWidth().padding(top = 8.dp, bottom = 20.dp))
                        // one song's words fade out and the next's fade in (an empty place between, while they're looked for)
                        else if (held != null) AnimatedContent(
                            targetState = held, modifier = Modifier.weight(1f).fillMaxWidth(),
                            contentKey = { (n.song?.id ?: n.title) + it.lines.isEmpty() },
                            transitionSpec = { fadeIn(tween(Motion.ENTER, easing = Motion.expo)) togetherWith fadeOut(tween(Motion.EXIT, easing = Motion.expo)) },
                            label = "words",
                        ) { l -> LyricsBlock(l, Modifier.fillMaxSize().padding(top = 8.dp, bottom = if (fold) 12.dp else 20.dp), fill = fold) { folded = !folded } }
                        // lyrics up: the line a little heavier over the small cover (1 dp read as faint there)
                        if (!lineLow) Scrubber(line, accent, scrub, line = 2.dp, k = mixK, old = oldAccent, new = newAccent) { HeardWord(n, typing) { heardUp = true } }
                        // folded (#11): a tap on the cover or the names brings the controls back, never a page opened
                        // clear of the control card's rounded top (16 dp), unless folded and the card is gone
                        Box(Modifier.padding(bottom = if (fold) 0.dp else 16.dp)) {
                            Song(n, dir, small = true, scrub, onOpen, share, onHeard = { heardUp = true }, onPoster = poster, onAdd = { addUp = true }, added = added != null)
                            if (fold) Box(Modifier.matchParentSize().clickable(remember { MutableInteractionSource() }, indication = null, onClick = felt { folded = false }))
                        }
                    } else {
                        // the cover as big as the width allows, unless the song's words under it would then run
                        // under the controls (Android's own display size, a short phone): then it gives up just
                        // that much height. What's left over goes above and below, as the weights had it (1 : .4)
                        val body = @Composable { room: androidx.compose.ui.unit.Dp ->
                            androidx.compose.runtime.CompositionLocalProvider(LocalCoverRoom provides room) {
                              // the line as wide as the cover is (it touches the cover's top edge): a cover given less
                              // height than the width (a DJ set's line under it, a short phone) took the line's right end
                              // with it (2026-11-12, Bronson: "the album art is shorter on the right side")
                              BoxWithConstraints {
                                Column(Modifier.width(minOf(maxWidth, coverCap(), room))) {
                                    if (!lineLow) Scrubber(line, accent, scrub, k = mixK, old = oldAccent, new = newAccent) { HeardWord(n, typing) { heardUp = true } }
                                    Song(n, dir, small = false, scrub, onOpen, share, onHeard = { heardUp = true }, onPoster = poster, onAdd = { addUp = true }, added = added != null) { t -> Moment(t) { typing = it }; if (SetHeard.isSet(t)) SetSleeve(t.artist, t.title, onOpen) }
                                    // clear of the control card's rounded top, as with the small cover (the artist sat on its edge)
                                    Spacer(Modifier.height(if (fold) 0.dp else 14.dp))
                                }
                              }
                            }
                        }
                        val cap = coverCap()
                        androidx.compose.ui.layout.SubcomposeLayout(Modifier.fillMaxSize()) { c ->
                            val loose = c.copy(minWidth = 0, minHeight = 0, maxHeight = androidx.compose.ui.unit.Constraints.Infinity)
                            val whole = subcompose("whole") { body(androidx.compose.ui.unit.Dp.Infinity) }.map { it.measure(loose) }
                            val over = whole.sumOf { it.height } - c.maxHeight
                            val placed = if (over <= 0) whole else {
                                val side = minOf(c.maxWidth.toDp(), cap)
                                val room = (side - over.toDp() - 4.dp).coerceAtLeast(140.dp)
                                subcompose("fit") { body(room) }.map { it.measure(loose) }
                            }
                            val h = placed.sumOf { it.height }
                            // what's left over, as much under the cover as over it (1 : .4 till 2026-12-18, Bronson: the
                            // times sat too far under the arrow)
                            val top = ((c.maxHeight - h).coerceAtLeast(0) / 2f).toInt()
                            // a cover held narrower than the column (a tablet) sits in its middle, not at its left
                            layout(c.maxWidth, c.maxHeight) { var y = top; placed.forEach { it.place((c.maxWidth - it.width) / 2, y); y += it.height } }
                        }
                    }
                }
            }
            // the controls on black, so their small words read over any look (a tester couldn't read
            // shuffle, repeat, up next and sleep over dither); the art softens into the bar, never fades
            // folded under the lyrics (#11): the bar and all in it slide away, the lines given its room
            androidx.compose.animation.AnimatedVisibility(
                !fold,
                enter = androidx.compose.animation.expandVertically(tween(Motion.ENTER, easing = Motion.expo), expandFrom = Alignment.Top) + fadeIn(tween(Motion.ENTER, easing = Motion.expo)),
                exit = androidx.compose.animation.shrinkVertically(tween(Motion.EXIT, easing = Motion.expo), shrinkTowards = Alignment.Top) + fadeOut(tween(Motion.EXIT, easing = Motion.expo)),
            ) {
            Column {
            // a little of the cover's colour, as the mini player's card has, its top corners round (the soft look, 2026-12-04)
            Column(Modifier.fillMaxWidth().background(androidx.compose.ui.graphics.lerp(Ink.raised, accent, .16f), Ink.shape(22.dp, 22.dp)).navigationBarsPadding().padding(top = 6.dp)) {
            if (lineLow) Scrubber(line, accent, scrub, line = 3.dp, k = mixK, old = oldAccent, new = newAccent, low = true) { HeardWord(n, typing) { heardUp = true } }
            controls()
            Spacer(Modifier.height(12.dp))
            // the artist's name, big, a way to their page too (its size as chosen: settings, the look)
            val nameSize by PlayerRoom.name.collectAsState()
            Marquee(n.artist, n.moving && Marquees.on.collectAsState().value, Modifier.fillMaxWidth().clipToBounds().clickable(remember { MutableInteractionSource() }, indication = null,
                onClick = felt { if (n.song?.episode == true) showOf(n.song)?.let(onOpen) else artistOf(n)?.let { onOpen(Page.Artist(it)) } }), size = 120.sp * PlayerRoom.nameScale(nameSize))
            }
            }
            }
            if (fold) Spacer(Modifier.navigationBarsPadding())
        }
        androidx.compose.animation.AnimatedVisibility(
            queueUp,
            enter = slideInVertically(tween(Motion.ENTER, easing = Motion.expo)) { it },
            exit = slideOutVertically(tween(Motion.EXIT, easing = Motion.expo)) { it },
        ) { if (Device.tv) QueuePage(onClose = { queueUp = false }) else Sheet(onClose = { queueUp = false }, color = Ink.black) { _, _ -> QueuePage(onClose = { queueUp = false }, sheet = true) } }
        androidx.compose.animation.AnimatedVisibility(
            addUp && (airedSong ?: n.song) != null,
            enter = slideInVertically(tween(Motion.ENTER, easing = Motion.expo)) { it },
            exit = slideOutVertically(tween(Motion.EXIT, easing = Motion.expo)) { it },
        ) { (airedSong ?: n.song)?.let { song -> AddToList(song, onDone = { name -> addUp = false; added = name }, onClose = { addUp = false }) } }
        androidx.compose.animation.AnimatedVisibility(
            playOnUp,
            enter = slideInVertically(tween(Motion.ENTER, easing = Motion.expo)) { it },
            exit = slideOutVertically(tween(Motion.EXIT, easing = Motion.expo)) { it },
        ) { if (Device.tv) PlayOnPage(onClose = { playOnUp = false }, onPair = { playOnUp = false; onOpen(Page.HandOver) }) else Sheet(onClose = { playOnUp = false }) { _, _ -> PlayOnPage(onClose = { playOnUp = false }, onPair = { playOnUp = false; onOpen(Page.HandOver) }, sheet = true) } }
        androidx.compose.animation.AnimatedVisibility(
            heardUp && (n.heard != null || n.device.isNotEmpty()),
            enter = slideInVertically(tween(Motion.ENTER, easing = Motion.expo)) { it },
            exit = slideOutVertically(tween(Motion.EXIT, easing = Motion.expo)) { it },
        ) { if (Device.tv) SignalPath(n, onClose = { heardUp = false }) else Sheet(onClose = { heardUp = false }) { _, _ -> SignalPath(n, onClose = { heardUp = false }, sheet = true) } }
    }
}

/**
 * Sleep, at the top beside close (#7, 2026-11-24, a listener who looked for it and found none; gone from the second row
 * 2026-10-29 when it filled): "sleep", a tap opens its choices under the controls; while set, the time left ("sleep 23m",
 * "sleep: song end"), lit, and a tap ends it. The timer's the player's own (PlayerService.SLEEP), so it holds with the
 * app closed: the music eases out, pauses, and its volume's put back.
 */
@Composable
private fun SleepWord(n: Now, open: Boolean, onOpen: () -> Unit) {
    val at = n.sleepAt
    val left by produceState(0L, at) {
        while (at > 0) { value = at - System.currentTimeMillis(); delay(15_000) }
        value = 0L
    }
    val said = when {
        at == PlayerService.SLEEP_END_OF_SONG -> "sleep: song end"
        at > 0 -> "sleep ${((left + 59_999) / 60_000).coerceAtLeast(1)}m"
        else -> "sleep"
    }
    var step by remember { mutableStateOf(0) }
    LaunchedEffect(at) { if (at == 0L) step = 0 }
    // the phone: each tap on the pill is the next choice, in place (2026-12-04), the last one back to off
    val tap = if (onTv()) ({ if (at != 0L) Playback.sleep(0) else onOpen() })
        else ({ step = (step + 1) % (SLEEPS.size + 1); Playback.sleep(if (step == 0) 0L else SLEEPS[step - 1].second) })
    if (!onTv()) Mode(said, if (at != 0L || open) Ink.ink else SAID, false, small = true, onClick = tap)
    else Word(said, pixel(TOP, if (at != 0L || open) Ink.ink else SAID), touch = 10.dp, onClick = tap)
}

/** Sleep's choices, in the second row's place: a tap sets it and they close. */
@Composable
private fun SleepChoices(onDone: () -> Unit) {
    Fit(least = 12f / 16) { Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        SLEEPS.forEach { (word, ms) ->
            Word(word, pixel(14.sp, SAID), Modifier.tvLit(), touch = 10.dp) { Playback.sleep(ms); onDone() }
        }
    } }
}

/** Sleep's choices: minutes, or the song's end. */
private val SLEEPS = listOf("15m" to 15 * 60_000L, "30m" to 30 * 60_000L, "45m" to 45 * 60_000L, "60m" to 60 * 60_000L,
    "end of song" to PlayerService.SLEEP_END_OF_SONG)

/** One of the player's second-row choices: a hairline pill (lit, a brighter one) on the phone, the plain word on a TV. */
@Composable
private fun Mode(text: String, color: Color, tv: Boolean, modifier: Modifier = Modifier, small: Boolean = false, onClick: () -> Unit) {
    val pill = Ink.shape(50)
    // a TV: the same pill, bigger, that the remote lights (the ring then is the pill's own size)
    // a hairline (the card shows through: a dark fill sat heavy on it), the lit one brighter; the words centred in the room they're given
    // small: the top row's (crossfade, sleep), quieter than the second row's (2026-12-18, Bronson: "too large and in your
    // face"): the least size words come in, a tighter pill, and lit only by its words, the ring staying a hairline
    if (small && !tv) {
        BasicText(text, style = pixel(12.sp, color).copy(textAlign = androidx.compose.ui.text.style.TextAlign.Center), maxLines = 1,
            modifier = modifier.clip(pill).border(1.dp, Ink.line, pill)
                .clickable(remember { MutableInteractionSource() }, indication = null, onClick = felt(then = onClick))
                .padding(horizontal = 10.dp, vertical = 6.dp))
        return
    }
    BasicText(text, style = pixel(if (tv) 16.sp else 14.sp, color).copy(textAlign = androidx.compose.ui.text.style.TextAlign.Center), maxLines = 1,
        modifier = modifier.then(if (tv) Modifier.tvLit() else Modifier).clip(pill)
            .border(1.dp, if (color == Ink.ink) Ink.mid else Ink.line, pill)
            .clickable(remember { MutableInteractionSource() }, indication = null, onClick = felt(then = onClick)).padding(horizontal = if (tv) 16.dp else 14.dp, vertical = if (tv) 11.dp else 9.dp))
}

/**
 * The player's second row, smaller: up next, lyrics, into a playlist, stop (into a playlist is a plus beside the heart since 2026-12-09; sleep gone from it 2026-10-29: it's at the
 * top, beside close, since 2026-11-24, its choices in this row's place while they're open).
 */
@Composable
private fun Modes(n: Now, lyrics: String, lyricsOn: Boolean, onQueue: () -> Unit, onStop: () -> Unit, episode: Boolean = false, lyricsWord: Boolean = true, onFind: (() -> Unit)? = null) {
    // a size up (2026-11-25, Bronson): 16 sp, the room's least 12 still where they'd not fit
    val style = 16.sp
    // the words with no drawing everyone reads, stop last, away from next (it ends everything and closes the player)
    // a TV: the words together from the left under shuffle, not spread the width (they sat oddly far apart, 2026-11-10)
    val tv = onTv()
    // lyrics, a playlist, an episode's silence: the words between up next and stop
    val middle: @Composable () -> Unit = {
        // where it plays: lit while a speaker has it, a tap opens every speaker (the phone; a TV has no cast of its own)
        if (!tv) Mode("cast", if (n.device.isNotEmpty()) Ink.ink else SAID, tv) { PlayOnAsk.asked.value = true }
        if (lyricsWord) Mode(lyrics, if (lyricsOn) Ink.ink else OFF, tv) { onFind?.invoke() ?: Lyrics.toggle() }
        // an episode: its pauses skipped, lit when on (one choice for every episode)
        if (episode) {
            var skip by remember { mutableStateOf(Podcasts.skipSilence) }
            Word("skip silence", pixel(style, if (skip) Ink.ink else OFF), Modifier.tvLit(), touch = 10.dp) { skip = !skip; Playback.skipSilence(skip) }
        }
    }
    // stopped, the player goes too (the mini player's gone with it: nothing left to come back down to)
    val stop: @Composable () -> Unit = { Mode("stop", if (n.playing) SAID else OFF, tv) { Playback.stop(); onStop() } }
    if (tv) Fit(least = 12f / 14) { Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(22.dp), verticalAlignment = Alignment.CenterVertically) {
        Mode("queue", SAID, tv, onClick = onQueue)
        middle()
        // how one song turns into the next: a tap the next of no fades, crossfade, automix (a TV, no automix); lit while on
        // (on the phone it's in the top row since 2026-11-24: five words here were too many)
        if (!episode && n.song?.station != true) FadesWord(pixel(style, SAID), Modifier.tvLit())
        stop()
    } }
    // the phone: equal pills filling the row (2026-12-09: pills of every width, the middle ones off to one side, looked odd)
    else Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Mode("queue", SAID, tv, Modifier.weight(1f), onClick = onQueue)
        if (!tv) Mode("cast", if (n.device.isNotEmpty()) Ink.ink else SAID, tv, Modifier.weight(1f)) { PlayOnAsk.asked.value = true }
        // off at the others' brightness, on lit (35% read as can't, not off: 2026-12-18)
        if (lyricsWord) Mode(lyrics, if (lyricsOn) Ink.ink else SAID, tv, Modifier.weight(1f)) { onFind?.invoke() ?: Lyrics.toggle() }
        if (episode) {
            var skip by remember { mutableStateOf(Podcasts.skipSilence) }
            Mode("skip silence", if (skip) Ink.ink else OFF, tv, Modifier.weight(1.4f)) { skip = !skip; Playback.skipSilence(skip) }
        }
        // a song: stop is play held; an episode's own controls have none, so it keeps its word
        if (episode) Mode("stop", if (n.playing) SAID else OFF, tv, Modifier.weight(1f)) { Playback.stop(); onStop() }
    }
}


/**
 * The song under the line: the cover (its clickwheel: circle a thumb round it to scrub, tap to
 * play / pause) and its words. Big, the cover across the width and the words under it; small (the
 * lyrics up), the cover at 96 dp (72, the mini player's, read as too small under the lines) with the words beside it. A new song pushes in.
 */
@Composable
private fun Song(n: Now, dir: Int, small: Boolean, scrub: Scrub, onOpen: (Page) -> Unit, onShare: () -> Unit, onHeard: () -> Unit = {},
                 words: Boolean = true, onPoster: () -> Unit = {}, onAdd: ((Song?) -> Unit)? = null, added: Boolean = false, over: @Composable (Now) -> Unit = {}) {
    AnimatedContent(
        targetState = n,
        // a station's new song pushes in too
        contentKey = { it.song?.takeUnless { s -> s.station }?.id ?: (it.song?.id.orEmpty() + it.title + it.artist) },
        transitionSpec = {
            ContentTransform(
                slideInHorizontally(tween(Motion.ENTER, easing = Motion.expo)) { it / 3 * dir } + fadeIn(tween(Motion.ENTER, easing = Motion.expo)),
                slideOutHorizontally(tween(Motion.EXIT, easing = Motion.expo)) { -it / 3 * dir } + fadeOut(tween(Motion.EXIT)),
            )
        },
        label = "push",
    ) { t ->
        val live by rememberUpdatedState(t)
        val scope = rememberCoroutineScope()
        if (small) Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Sleeve(t, 96.dp, Modifier.clickwheel({ live }, scrub) { coverTap(live, scope, onOpen) })
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = androidx.compose.ui.Alignment.Top) {
                    val aired = aired(t)
                    val airedSong = rememberAiredSong(t)
                    FadeText(t.title.head(), headline(20.sp), maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).then(
                        if (aired != null) Modifier.clickable(remember { MutableInteractionSource() }, indication = null,
                            onClick = felt { OnAirSong.find(aired.title, aired.artist!!, onOpen) }) else Modifier))
                    // the cover-up view's size (2 dp till 2026-12-18, Bronson: too small beside the lines)
                    Heart(airedSong ?: t.song, 3.dp)
                }
                Spacer(Modifier.height(4.dp))
                Row {
                    FadeText(t.artist.lowercase(), pixel(SMALL, SAID), maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).clickable(remember { MutableInteractionSource() }, indication = null,
                            onClick = felt { (artistOf(t) ?: aired(t)?.artist?.substringBefore(", "))?.let { onOpen(Page.Artist(it)) } }))
                }
            }
        } else Column {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val side = minOf(maxWidth, coverCap(), LocalCoverRoom.current)
                Sleeve(t, side, Modifier.clickwheel({ live }, scrub) { coverTap(live, scope, onOpen) })
                Box(Modifier.size(side)) { over(t) }
            }
            if (words) {
                // the first plays: the cover's own gestures, then closing, typed in the gap under it till each is used
                // (Hints); one line in the gap's own 20 dp, so the cover keeps its size (on its own line, it shrank)
                Box(Modifier.fillMaxWidth().height(20.dp), contentAlignment = androidx.compose.ui.Alignment.CenterStart) {
                    val hinted by Hints.done.collectAsState()
                    val shareHint = if (Hints.SHARED in hinted && Hints.POSTER !in hinted) Hints.POSTER else null
                    if (!onTv()) when (Hints.next(hinted, Hints.WHEEL, Hints.FLICK, Hints.NAME) ?: shareHint) {
                        Hints.WHEEL -> Typed("circle your thumb round the cover", pixel(12.sp, Ink.mid), lines = 1)
                        Hints.FLICK -> Typed("flick the cover for the next song", pixel(12.sp, Ink.mid), lines = 1)
                        Hints.NAME -> Typed("tap the artist for their page", pixel(12.sp, Ink.mid), lines = 1)
                        Hints.POSTER -> Typed("hold share for a poster for your story", pixel(12.sp, Ink.mid), lines = 1)
                    }
                }
                SongWords(t, onOpen, onShare, onHeard, onPoster = onPoster, onAdd = onAdd, added = added)
            }
        }
    }
}

/**
 * How wide the player's cover may grow. A phone (under 600 dp across): the whole width, less the column's margins.
 * 420 dp had been the cap everywhere, and a phone on a small display size is wider than that (2026-11-16, a OnePlus 13
 * at ~584 dp: the cover and its words sat to the left, a band empty at the right). A tablet or TV keeps 420.
 */
@Composable
private fun coverCap(): Dp = if (androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp < 600) Dp.Infinity else 420.dp

/** A plus, 5 x 5 on the heart's grid. */
private val PLUS = listOf("..#..", "..#..", "#####", "..#..", "..#..")

/**
 * The song's words under its cover: the title (a long one sliding along its line) and the heart, an easter egg's word,
 * where it plays, the artist and the record (each a way to its page), share. Beside the cover on a TV ([TvPlayer]).
 */
@Composable
private fun SongWords(t: Now, onOpen: (Page) -> Unit, onShare: () -> Unit, onHeard: () -> Unit, title: androidx.compose.ui.unit.TextUnit = 32.sp, onPoster: () -> Unit = {}, onAdd: ((Song?) -> Unit)? = null, added: Boolean = false) {
    Column {
        // the title, and beside it the desktop's heart
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            // one line, a long one sliding along it while it plays: three lines took the cover's room, and it
            // shrank for a long title (a listener, 2026-11-01). Still where it moves less (not by marquees off: that's
            // the giant name's)
            val slides = t.moving && !Moves.less.collectAsState().value
            // a station's song: its title opens find with it typed, the heart loves it once found (OnAirSong)
            val aired = aired(t)
            val airedSong = rememberAiredSong(t)
            // two lines where it fits in two (2026-12-18, Bronson: a slid title cut off beside the plus read as broken);
            // longer, one line sliding as before
            val measurer = androidx.compose.ui.text.rememberTextMeasurer()
            BoxWithConstraints(Modifier.weight(1f)) {
            val style = headline(title)
            val text = t.title.head()
            val px = constraints.maxWidth
            val wraps = remember(text, px, style) { !measurer.measure(text, style, maxLines = 2, constraints = androidx.compose.ui.unit.Constraints(maxWidth = px)).hasVisualOverflow }
            val slide = slides && !wraps
            FadeText(text, style, maxLines = if (wraps) 2 else 1, softWrap = wraps,
                overflow = if (slide) TextOverflow.Clip else TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().then(if (slide) Modifier.basicMarquee(iterations = Int.MAX_VALUE, repeatDelayMillis = 2_000, initialDelayMillis = 2_000) else Modifier)
                    .then(if (aired != null) Modifier.clickable(remember { MutableInteractionSource() }, indication = null,
                        onClick = felt { OnAirSong.find(aired.title, aired.artist!!, onOpen) }) else Modifier))
            }
            // into one of your playlists: a plus left of the heart (lit a moment once it's in)
            if (onAdd != null && canAddToList(airedSong ?: t.song)) Box(
                Modifier.padding(start = 8.dp).tvLit().clickable(remember { MutableInteractionSource() }, indication = null, onClick = felt { onAdd(airedSong ?: t.song) }).padding(8.dp),
                contentAlignment = androidx.compose.ui.Alignment.Center,
            ) { Sprite(PLUS, if (added) Ink.ink else Ink.dim, 3.dp) }
            Heart(airedSong ?: t.song, 3.dp, Modifier.tvLit())
        }
        Spacer(Modifier.height(8.dp))
        // an easter egg's word, when one's due (on repeat, a 100th time, a promise kept)
        EggsNow.line(t.song)?.let { BasicText(it, style = pixel(SMALL, Ink.ink)); Spacer(Modifier.height(4.dp)) }
        // on a speaker: what reaches it ("flac 24/96 on dining room speaker"); a tap, its signal path
        if (t.device.isNotEmpty()) {
            val said = listOf(t.quality, "on ${t.device.lowercase()}").filter { it.isNotBlank() }.joinToString(" ")
            if (Device.tv) BasicText(said, style = pixel(SMALL, SAID)) else Word(said, pixel(SMALL, SAID), onClick = onHeard)
            Spacer(Modifier.height(4.dp))
        }
        // the artist and the record, each a way to its page
        val recordScope = rememberCoroutineScope()
        Row(Modifier.fillMaxWidth()) {
          // a TV: the plate the remote lights has room round the words (it sat tight on the letters); the row steps back so they stay aligned
          ArtistAndRecord(Modifier.weight(1f).then(if (Device.tv) Modifier.offset(x = (-14).dp) else Modifier)) {
            val song = t.song
            FadeText(t.artist.lowercase(), pixel(WORDS, SAID), maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.tvLit().clickable(remember { MutableInteractionSource() }, indication = null,
                    onClick = felt { Hints.did(Hints.NAME); if (song?.episode == true) showOf(song)?.let(onOpen) else (artistOf(t) ?: aired(t)?.artist?.substringBefore(", "))?.let { onOpen(Page.Artist(it)) } }).tvRoom())
            if (t.album.isNotBlank() && song?.episode != true) {
                // a dot between them (a gap alone ran the two together)
                Box(Modifier.padding(horizontal = if (Device.tv) 4.dp else 10.dp).size(3.dp).background(SAID))
                FadeText(t.album.lowercase(), pixel(WORDS, SAID), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.tvLit().clickable(remember { MutableInteractionSource() }, indication = null,
                        onClick = felt { song?.let { openRecord(it, recordScope, onOpen) } }).tvRoom())
            }
          }
            // the song's link to send; held, its poster for a story
            // (not on a TV: a link sent from a TV has nowhere to go)
        }
        // a DJ set: the track playing in it, typed out as it's heard and kept there (SetHeard)
        if (SetHeard.isSet(t)) {
            val inSet by SetHeard.now.collectAsState()
            inSet?.let { h -> TypedLine("now: ${h.artist.lowercase()} - ${h.title.lowercase()}", pixel(SMALL), Modifier.padding(top = 6.dp)) }
        }
    }
}

@Composable
private fun Sleeve(t: Now, side: Dp, modifier: Modifier) {
    val c = rememberCover(t.song, LocalContext.current.resources.displayMetrics.widthPixels.coerceIn(640, 1440))
    // the cover in its own effect (settings, the look: the cover's): dither, pixels, drawn at its own size
    // a DJ set: always in the blur, its tracklist over it (SetSleeve)
    val chosenLook by Moving.cover.collectAsState()
    val look = if (SetHeard.isSet(t)) Look.BLUR else chosenLook
    val density = LocalDensity.current.density
    val px = side.value * density
    val drawn by produceState<ImageBitmap?>(null, c, look, px) {
        val l = look
        value = if (c != null && l != null) withContext(Dispatchers.Default) { Looks.draw(c.image.asAndroidBitmap(), l, c.accent, px, density)?.asImageBitmap() } else null
    }
    // a cover still on its way: black a moment, never the gray name cover flashing first; that only for a
    // record with none to be found
    val late by produceState(false, t.song?.albumId) { delay(1_500); value = true }
    Box(modifier.size(side).soft()) {
        if (c != null) Image(drawn ?: c.image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop,
            filterQuality = if (drawn != null && look?.crisp == true) FilterQuality.None else FilterQuality.Low)
        else if (t.song?.station == true) StationCover(t.song, Modifier.fillMaxSize(), moving = t.moving)
        // (its name is the song's own title when it has no record: that's said under the cover already, so the plate is left bare)
        else if (late || t.song == null) NameCover(t.album.takeIf { it.isNotEmpty() && it != t.title }.orEmpty(), side)
        // the record's own moving sleeve over it, where it has one (settings: moving covers)
        if (t.song?.station != true && t.song?.episode != true) MovingCover(t.artist, t.album, t.title, c?.accent ?: Ink.ink, t.moving, Modifier.fillMaxSize())
    }
}

/**
 * The cover in its look across the whole page, drawn off the main thread once a cover and look;
 * the one up stays until the next is ready, then fades in. The grain over it (not dither's).
 */
@Composable
private fun Backdrop(cover: Cover?, n: Now) {
    val chosen by Looks.on.collectAsState()
    val look = chosen
    // dots of its own (the dots looks): no film grain over them
    val dots = look == Look.DOTS || look == Look.SOFTDOTS
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = LocalDensity.current.density
        // the square cover cropped to fill the page: shown at the page's longer side
        val shown = maxOf(maxWidth, maxHeight).value * density
        val drawn by produceState<Pair<ImageBitmap, Look>?>(null, cover, look, shown) {
            if (cover == null || look == Look.PLAIN) { value = null; return@produceState }
            // the page is tall and the square cropped to it, so its top is the page's: calmer under the top row, its top 18%
            withContext(Dispatchers.Default) { Looks.draw(cover.image.asAndroidBitmap(), look, cover.accent, shown, density, calm = .18f) }
                ?.let { value = it.asImageBitmap() to look }
        }
        // a canvas playing over it: the still one not drawn under it (its look came through the canvas)
        val canvasOn by Moving.canvasOn.collectAsState()
        // (a new song resets it; a look or setting changed doesn't: its clip plays on, and its first frame isn't seen
        // again till it loops, the still one showing through meanwhile)
        var canvasUp by remember(n.title, n.artist) { mutableStateOf(false) }
        val canvasShown = canvasUp && canvasOn && look != Look.PLAIN
        drawn?.takeIf { !canvasShown }?.let { (img, shape) ->
            val fade = remember(img) { Animatable(0f) }
            LaunchedEffect(img) { fade.animateTo(shape.alpha, tween(600)) }
            // the blur's film grain under the same fade, so it's as faint as the picture (over black at full it glittered)
            val density = LocalDensity.current.density
            val dotted: androidx.compose.ui.graphics.RenderEffect? = null
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = fade.value }) {
                Image(
                    img, null, Modifier.fillMaxSize().graphicsLayer { renderEffect = dotted },
                    contentScale = ContentScale.Crop,
                    filterQuality = if (shape.crisp) FilterQuality.None else FilterQuality.Low,
                )
                if (shape == Look.BLUR) FilmGrain(Modifier.fillMaxSize())
            }
        }
        // a station: its colour as a soft glow, drifting while it plays (2026-12-04)
        if (n.song?.station == true && look != Look.PLAIN) StationGlow(Color(StationSleeve.colorOf(n.song.id)), n.moving)
        // the song's spotify canvas in its place, moving, in the same look (signed in to spotify: settings, the look)
        if (n.song?.station != true && n.song?.episode != true) CanvasBehind(n.title, n.artist, cover?.accent ?: Ink.ink, n.moving, Modifier.fillMaxSize()) { canvasUp = true }
        // a canvas in the blur: film's grain over it, moving with it, as faint as it is
        if (canvasShown && look == Look.BLUR && !Device.tv && !dots) FilmGrain(Modifier.fillMaxSize().graphicsLayer { alpha = look.alpha }, moving = n.moving)
        // ink's fine grain over the other looks (not dither's, nor as it is; the blur has its own)
        // (not on a TV: a blend across the whole screen, again each time anything over it moves)
        if ((canvasShown || drawn != null) && look != Look.DITHER && look != Look.AS_IS && look != Look.PLAIN && look != Look.BLUR && !Device.tv && !dots) Grain()
        // a dark vignette down from the top, so the top row reads over any background (2026-11-25, Bronson's call: an
        // exception to "no gradients" and "never a fade to black", which once turned it down; "no fades" was unreadable
        // over dots); not with black behind
        if (look != Look.PLAIN && (canvasShown || drawn != null)) Box(Modifier.fillMaxWidth().fillMaxHeight(.22f).background(
            androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Ink.black.copy(alpha = .85f), Ink.black.copy(alpha = .45f), Color.Transparent))))
    }
}

/** A station's colour as two soft glows that drift and breathe slowly while it plays; still when it's paused or motion is less. */
@Composable
internal fun StationGlow(color: Color, moving: Boolean) {
    val less by Moves.less.collectAsState()
    val t = if (moving && !less) androidx.compose.animation.core.rememberInfiniteTransition(label = "glow").let { it.animateFloat(0f, 1f,
        androidx.compose.animation.core.infiniteRepeatable(tween(16_000, easing = androidx.compose.animation.core.LinearEasing)), label = "t") }.value else 0f
    Canvas(Modifier.fillMaxSize()) {
        val a = t * 2 * PI.toFloat()
        val breathe = .85f + .15f * kotlin.math.sin(2 * a)
        fun glow(cx: Float, cy: Float, r: Float, alpha: Float) = drawCircle(
            androidx.compose.ui.graphics.Brush.radialGradient(listOf(color.copy(alpha = alpha * breathe), Color.Transparent), Offset(cx, cy), r), r, Offset(cx, cy))
        glow(size.width * (.3f + .15f * kotlin.math.sin(a)), size.height * (.28f + .08f * kotlin.math.cos(a)), size.width * .95f, .34f)
        glow(size.width * (.75f + .12f * kotlin.math.cos(a + 1f)), size.height * (.55f + .1f * kotlin.math.sin(a + 2f)), size.width * 1.05f, .26f)
    }
}

/** ink's fine grain over the art, so the blur reads as a colour field, not a picture. */
@Composable
private fun Grain() {
    val img = ImageBitmap.imageResource(R.drawable.grain)
    val brush = remember(img) { ShaderBrush(ImageShader(img, TileMode.Repeated, TileMode.Repeated)) }
    Canvas(Modifier.fillMaxSize()) { drawRect(brush, alpha = .18f, blendMode = BlendMode.Overlay) }
}

/**
 * The times, then the 1 px line filling with the song in the cover's colour, ruled straight onto
 * the cover's top edge. Drag along it, or tap, to scrub: the times light and the line grows to 4 dp (upward, its foot
 * still on the cover) while the finger is down, the song jumps there on letting go. The finger's room reaches [REACH]
 * above the times, as the hairline alone was hard to catch.
 */
@Composable
private fun Scrubber(
    n: Now, accent: Color, scrub: Scrub, line: androidx.compose.ui.unit.Dp = 1.dp,
    k: Float? = null, old: Color = accent, new: Color = accent, low: Boolean = false, middle: @Composable () -> Unit = {},
) {
    val mix = n.mix
    // down with the controls (settings, the look): a grab at the line's end, and a tick under the thumb every 5 s of moving it
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    LaunchedEffect(scrub.at != null) { if (low && scrub.at != null) haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress) }
    LaunchedEffect(low, scrub.at?.div(5_000)) { if (low && scrub.at != null) haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove) }
    // this song's mix point: the line its whole length, the mix point marked, past it dotted (heard under the next)
    val point = mix?.takeIf { k == null && it.cutId == n.song?.id && it.cutAt > 0 && it.full > it.cutAt }
    // where the middle word sits: a tap there is the word's, not a seek
    var hole by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    val margin = with(androidx.compose.ui.platform.LocalDensity.current) { 12.dp.toPx() }
    val reach = with(androidx.compose.ui.platform.LocalDensity.current) { REACH.toPx() }
    var pos by remember { mutableLongStateOf(n.positionNow()) }
    var posOf by remember { mutableStateOf(n.index) }
    LaunchedEffect(n) {
        while (true) {
            // never a step back of under a second and a half in the same song: the time read is counted on from when it
            // was read, and read as a song starts going (or the player's own clock a second behind) the count ran ahead, and
            // the next reading pulled it back ("3, 2, 3, 2" before a blend, 2026-11-10); held a moment, it's caught up
            val now = n.positionNow()
            pos = if (posOf == n.index && n.moving && now < pos && pos - now < 1_500) pos else now
            posOf = n.index
            if (!n.moving) break; delay(250)
        }
    }
    val shown = scrub.at ?: pos
    val span = point?.full ?: n.duration
    val frac = if (span > 0) (shown.toFloat() / span).coerceIn(0f, 1f) else 0f
    val times by animateColorAsState(if (scrub.at != null) Ink.ink else SAID, tween(Motion.FADE), label = "times")
    val duration by rememberUpdatedState(n.duration)
    val spanNow by rememberUpdatedState(span)
    fun where(x: Float, width: Int) = ((x / width).coerceIn(0f, 1f) * spanNow).toLong().coerceAtMost((duration - 500).coerceAtLeast(0))
    Column(
        Modifier
            // the line stops where the cover's rounded corner ends (7% of its width a side), not past the curve (2026-12-04)
            .layout { m, c ->
                val inset = if (low || !c.hasBoundedWidth) 0 else (c.maxWidth * Soft.COVER / 100f).toInt()
                val p = m.measure(c.copy(minWidth = 0, maxWidth = (c.maxWidth - 2 * inset).coerceAtLeast(0)))
                layout(c.maxWidth, p.height) { p.placeRelative(inset, 0) }
            }
            .padding(horizontal = if (low) 20.dp else 0.dp)   // down with the controls: the cover's margin, not the screen's edge
            .pointerInput(Unit) {
                detectTapGestures(onPress = { o ->
                    if (duration <= 0 || hole?.contains(o) == true) return@detectTapGestures
                    scrub.at = where(o.x, size.width)
                    if (tryAwaitRelease()) scrub.at?.let(Playback::seek)
                    scrub.at = null
                })
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { o -> if (duration > 0) scrub.at = where(o.x, size.width) },
                    onDragEnd = { scrub.at?.let(Playback::seek); scrub.at = null },
                    onDragCancel = { scrub.at = null },
                ) { c, _ -> c.consume(); if (duration > 0) scrub.at = where(c.position.x, size.width) }
            }
            .padding(top = if (low) REACH + 4.dp else REACH),
    ) {
        // the times at the ends, and dead centre between them what's heard; in a blend, the tempos and MIXING
        Box(Modifier.fillMaxWidth().padding(bottom = if (mix != null && (k != null || point != null)) 0.dp else 8.dp)) {
            if (k != null && mix != null) {
                // beat-matched, the tempos; else said plainly it's a fade: automix's own where its beats weren't sure
                // (2026-11-17, a tester took "CROSSFADE" in automix for the setting changing by itself)
                BasicText(if (mix.bpmTo > 0) "${Math.round(mix.bpmFrom)} → ${Math.round(mix.bpmTo)} BPM" else if (mix.auto) "AUTOMIX · FADE" else "CROSSFADE", style = pixel(SMALL, Ink.ink),
                    modifier = Modifier.align(androidx.compose.ui.Alignment.CenterStart))
                BasicText("MIXING", style = pixel(SMALL, Ink.ink), modifier = Modifier.align(androidx.compose.ui.Alignment.CenterEnd))
            } else {
                BasicText(clock(shown), style = pixel(SMALL, times), modifier = Modifier.align(androidx.compose.ui.Alignment.CenterStart))
                Box(Modifier.align(androidx.compose.ui.Alignment.Center)
                    .onGloballyPositioned { hole = it.boundsInParent().inflate(margin).translate(0f, reach) }) {
                    // automix: the song's beat (BeatCounter, tempo only) beside the middle's word while it has one, not in a blend (the line is the
                    // crossfader then); the row's height the same either way, so nothing moves and the cover keeps its width
                    if (mix != null && mix.songId == n.song?.id && (mix.headPeriod > 0 || mix.tailPeriod > 0)) Row(horizontalArrangement = Arrangement.spacedBy(if (low) 18.dp else 10.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        middle(); BeatCounter(mix, n, short = true)
                    } else middle()
                }
                // to the mix point where there is one (the next song comes in there)
                BasicText(if (n.duration > 0) "-" + clock(n.duration - shown) else "", style = pixel(SMALL, times),
                    modifier = Modifier.align(androidx.compose.ui.Alignment.CenterEnd))
            }
        }
        // the line sits on the cover's top edge: nothing between them. Held, it grows upward over the times' gap, its
        // room the same, so nothing below it moves
        val held = scrub.at != null
        val thick by animateDpAsState(if (held) maxOf(line, 4.dp) else line,
            tween(if (held) Motion.ENTER else Motion.EXIT, easing = Motion.expo), label = "line")
        val blend = k != null && mix != null
        Box(Modifier.fillMaxWidth().padding(top = if (low) 2.dp else 0.dp, bottom = if (low) 6.dp else 0.dp).height(line + if (blend || point != null) 8.dp else 0.dp)) {
            val grow = Modifier.align(androidx.compose.ui.Alignment.BottomStart)
                .wrapContentHeight(androidx.compose.ui.Alignment.Bottom, unbounded = true)
            if (k != null && mix != null) MixBar(mix, k, old, new, thick, grow)
            else if (point != null) MixPointBar(frac, point.cutAt.toFloat() / point.full, accent, thick, grow)
            // every music progress line is the dotted one, whatever the hand (2026-12-07)
            else DotLine(frac, accent, thick, grow)
            if (low && !blend) {
                val grab by animateDpAsState(if (held) 24.dp else 14.dp, tween(if (held) Motion.ENTER else Motion.EXIT, easing = Motion.expo), label = "grab")
                // bottom-aligned as the line is, then dropped half the difference: centred on the line wherever the box's room falls
                Row(Modifier.align(androidx.compose.ui.Alignment.BottomStart).fillMaxWidth().wrapContentHeight(androidx.compose.ui.Alignment.Bottom, unbounded = true).offset(y = ((if (Hand.dots) grab * .6f else grab) - thick) / 2)) {
                    if (frac > 0f) Spacer(Modifier.weight(frac))
                    if (Hand.dots) Box(Modifier.size(grab * .6f).background(Ink.ink, androidx.compose.foundation.shape.CircleShape))   // DOT MATRIX: a dot, not a bar
                    else Box(Modifier.width(3.dp).height(grab).background(Ink.ink))
                    if (frac < 1f) Spacer(Modifier.weight(1f - frac))
                }
            }
        }
    }
}

/** How far above the times a finger still catches the line. */
private val REACH = 14.dp

/**
 * The iPod's clickwheel, with the cover as its hub (ink's): circle a thumb round it to scrub,
 * clockwise forward, a tick every 15 degrees moving the song 5 s; letting go seeks there. It turns
 * only once the thumb is really circling (its own way bending a sixth of a turn, round the centre),
 * so a straight swipe never scrubs, wherever it crosses the cover: a flick sideways is the next song (to the left) or the
 * one before (to the right), as the push goes. A tap is [onTap] (coverTap: the record's page, or play / pause).
 */
private fun Modifier.clickwheel(now: () -> Now, scrub: Scrub, onTap: () -> Unit): Modifier = composed {
    val tap by rememberUpdatedState(onTap)
    val view = LocalView.current
    val density = LocalDensity.current
    val hub = with(density) { 18.dp.toPx() }      // too near the centre, the angle jumps
    val flick = with(density) { 56.dp.toPx() }    // how far sideways a flick goes
    val stride = with(density) { 6.dp.toPx() }    // the thumb's way, read every 6 dp (finer is jitter)
    pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown()
            down.consume()
            val t = now()
            val wheel = t.duration > 0
            val centre = Offset(size.width / 2f, size.height / 2f)
            val from = t.positionNow()
            var last: Float? = null
            var turned = 0f
            var engaged: Float? = null   // how far it had turned when it began to scrub
            var ticks = 0
            var travel = 0f
            var at = down.position
            var mark = down.position     // where the thumb's way was last read
            var way: Float? = null
            var bent = 0f                // how far its way has turned (a straight swipe's stays near 0)
            var flipped = false
            while (true) {
                val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                if (!change.pressed) break
                change.consume()
                at = change.position
                travel += (change.position - change.previousPosition).getDistance()
                val step = change.position - mark
                if (step.getDistance() >= stride) {
                    val w = atan2(step.y, step.x)
                    way?.let { bent += wrap(w - it) }
                    way = w; mark = change.position
                }
                val v = change.position - centre
                if (v.getDistance() >= hub) {
                    val a = atan2(v.y, v.x)   // screen y runs down, so clockwise is positive
                    last?.let { turned += wrap(a - it) }
                    last = a
                } else last = null
                if (!wheel || last == null) continue
                // three turns backwards: 1-bit mode, over (an easter egg), once a gesture
                if (!flipped && turned <= -6 * PI.toFloat()) { flipped = true; OneBit.on.value = !OneBit.on.value; view.performHapticFeedback(HapticFeedbackConstants.CONFIRM) }
                // circling: its way bending, round the centre the same way it goes
                if (engaged == null && kotlin.math.abs(bent) >= WHEEL_ENGAGE && bent * turned > 0) engaged = turned
                val base = engaged ?: continue
                val k = ((turned - base) / WHEEL_STEP).toInt()
                if (k != ticks) {
                    ticks = k
                    scrub.at = (from + k * WHEEL_SEEK).coerceIn(0L, t.duration)
                    view.performHapticFeedback(TICK)
                }
            }
            val moved = at - down.position
            when {
                scrub.at != null -> { scrub.at?.let(Playback::seek); scrub.at = null; Hints.did(Hints.WHEEL) }
                engaged == null && kotlin.math.abs(moved.x) > flick && kotlin.math.abs(moved.x) > kotlin.math.abs(moved.y) * 1.5f -> {
                    view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                    Hints.did(Hints.FLICK)
                    if (moved.x < 0) Playback.next() else Playback.previous()
                }
                travel < viewConfiguration.touchSlop -> tap()
            }
        }
    }
}

/**
 * A tap on the player's cover (#4, 2026-11-24, a listener: the cover opens its record, as in most players): a song's
 * record page (the record's name under the title goes there too); a station, an episode, a DJ set or a song with no
 * record, play / pause as before. Pause is the play word's in the controls.
 */
private fun coverTap(n: Now, scope: kotlinx.coroutines.CoroutineScope, onOpen: (Page) -> Unit) {
    val s = n.song?.takeUnless { SetHeard.isSet(n) }
    if (s == null || s.station || s.episode || s.album.isBlank()) { Playback.toggle(); return }
    openRecord(s, scope, onOpen)
}

/**
 * A song's record page: the library's, or YouTube Music's by its id; a YouTube song that names its record but not its id
 * (most found by search: "y" and the video's own id) has it looked up by name (2026-11-24: a tap on its cover paused it)
 */
internal fun openRecord(s: Song, scope: kotlinx.coroutines.CoroutineScope, onOpen: (Page) -> Unit) {
    recordOf(s)?.let { onOpen(it); return }
    if (!s.tube || s.album.isBlank()) return
    scope.launch { YouTubeMusic.findRecord(s.album, s.albumArtist.ifBlank { s.artist.substringBefore(", ") })?.let { onOpen(Page.Tube(it)) } }
}

/** The speaker list asked for from the words under the title (they sit apart from the page that opens it). */
private object PlayOnAsk { val asked = kotlinx.coroutines.flow.MutableStateFlow(false) }

/**
 * Share as a word: a tap sends the song's link, a hold its poster (felt both ways). On a TV the remote's OK is the tap.
 */
@Composable
private fun ShareWord(modifier: Modifier, onShare: () -> Unit, onPoster: () -> Unit) {
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    BasicText("share", style = pixel(SMALL, if (pressed) Ink.ink else SAID), modifier = modifier
        .then(Modifier.combinedClickable(src, indication = null, hapticFeedbackEnabled = false,
            onLongClick = { haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress); onPoster() },
            onClick = { haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.ContextClick); onShare() })))
}

/** An angle's change, the short way round (-π to π). */
private fun wrap(d: Float): Float = when {
    d > PI -> d - (2 * PI).toFloat()
    d < -PI -> d + (2 * PI).toFloat()
    else -> d
}

private val WHEEL_STEP = (PI / 12).toFloat()   // 15 degrees: 24 ticks a turn
private const val WHEEL_SEEK = 5_000L          // so a turn is two minutes
private val WHEEL_ENGAGE = (PI / 3).toFloat()  // a sixth of a turn before it scrubs
private val TICK = if (Build.VERSION.SDK_INT >= 34) HapticFeedbackConstants.SEGMENT_FREQUENT_TICK
else HapticFeedbackConstants.CLOCK_TICK

/** The pixel speaker: a cabinet, its tweeter over its woofer. */
private val SPEAKER = listOf(
    "##########",
    "#........#",
    "#...##...#",
    "#...##...#",
    "#........#",
    "#..####..#",
    "#.#....#.#",
    "#.#.##.#.#",
    "#.#.##.#.#",
    "#.#....#.#",
    "#..####..#",
    "#........#",
    "##########",
)

/** The player's controls as pixels, on the speaker's grid. Play and pause nine high, back and next seven (at 3 dp). */
internal val BACK = listOf("#...#", "#..##", "#.###", "#####", "#.###", "#..##", "#...#")
internal val PLAY = listOf("#....", "##...", "###..", "####.", "#####", "####.", "###..", "##...", "#....")
internal val PAUSE = listOf("##.##", "##.##", "##.##", "##.##", "##.##", "##.##", "##.##", "##.##", "##.##")
internal val NEXT = listOf("#...#", "##..#", "###.#", "#####", "###.#", "##..#", "#...#")
/** Shuffle and repeat (at 2 dp): two crossing ways; a loop, a lit pixel in it for repeat one. */
private val SHUFFLE = listOf("........#..", "##....#####", "..#..#..#..", "...##......", "..#..#..#..", "##....#####", "........#..")
private val REPEAT = listOf("..#........", ".##########", "#.#.......#", "#.........#", "#.......#.#", "##########.", "........#..")
private val REPEAT_ONE = listOf("..#........", ".##########", "#.#.......#", "#....#....#", "#.......#.#", "##########.", "........#..")
/** close: the player goes down, as it's pulled. */
private val CLOSE = listOf("##...##", ".##.##.", "..###..", "...#...")
/** back: close's chevron turned to the left. */
internal val BACK_ARROW = listOf("...#", "..##", ".##.", "##..", ".##.", "..##", "...#")

/** An episode's show, as a page to open. */
private fun showOf(s: Song): Page? = Pods.showOf(s)?.let { Page.Show(it.feed, it) }

/**
 * An episode's controls: its speed (a tap the next: 1, 1.2, 1.5, 1.8, 2, then .8), back 15 s, play, on 30 s, and the
 * time left. Words where they read plainer than a drawing (a speed, a number of seconds).
 */
@Composable
private fun EpisodeControls(n: Now, notesOn: Boolean) {
    val ctx = LocalContext.current
    var speed by remember { mutableStateOf(run { Pods.start(ctx); Podcasts.speed }) }
    val speeds = listOf(1f, 1.2f, 1.5f, 1.8f, 2f, .8f)
    Word(speedSaid(speed), headline(20.sp, if (speed != 1f) Ink.ink else OFF), touch = 10.dp) {
        speed = speeds[(speeds.indexOfFirst { kotlin.math.abs(it - speed) < .01f } + 1) % speeds.size]
        Podcasts.speed = speed
        Playback.speed(speed)
    }
    Word("-15", headline(22.sp), touch = 10.dp) { Playback.seek((n.positionNow() - 15_000).coerceAtLeast(0)) }
    Pixel(if (n.playing) PAUSE else PLAY, if (n.playing) "pause" else "play", Ink.ink, cell = 3.dp) { Playback.toggle() }
    Word("+30", headline(22.sp), touch = 10.dp) {
        Playback.seek((n.positionNow() + 30_000).let { if (n.duration > 0) it.coerceAtMost(n.duration - 1_000) else it })
    }
    val left = if (n.duration > 0) (n.duration - n.positionNow()).coerceAtLeast(0) / 60_000 else -1
    BasicText(if (left >= 0) "${left}m" else "", style = headline(20.sp, if (notesOn) Ink.ink else OFF))
}

private fun speedSaid(v: Float) = (if (v % 1f == 0f) v.toInt().toString() else "%.1f".format(java.util.Locale.US, v)) + "×"

/** An episode's notes, in the lyrics' place: plain text, scrolled by the finger, feathered at the foot. */
@Composable
private fun NotesBlock(text: String, modifier: Modifier) {
    androidx.compose.foundation.layout.Box(modifier.clipToBounds().feather({ 0f }, { 1f })) {
        BasicText(text.lowercase(), style = pixel(13.sp, Ink.ink).copy(lineHeight = 21.sp),
            modifier = Modifier.fillMaxWidth().verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(bottom = 60.dp))
    }
}

/** Whose page the song's artist opens: the record's artist, else the song's (none for a station). */
// a YouTube song: the artist it names first (its album artist is often another: a collaborator, "various artists"), so the page is the one the name on the player says
private fun artistOf(n: Now): String? = n.song?.takeUnless { it.station || it.episode }?.let { if (it.tube) it.artist.substringBefore(", ") else it.albumArtist.ifBlank { it.artist } }?.takeIf { it.isNotBlank() }

/**
 * Close, wherever there's one: the down chevron (the player's; a word there before). On a TV never the remote's: its
 * back button closes, and an arrow first in a page (settings' top right) sent the remote's first step down to the
 * mini player under it, past the page.
 */
@Composable
fun CloseArrow(colour: androidx.compose.ui.graphics.Color = Ink.mid, modifier: Modifier = Modifier, onClick: () -> Unit) {
    // a TV: none (back closes every page; the arrow only sat there unreachable)
    if (!Device.tv) Pixel(CLOSE, "close", colour, modifier, onClick = onClick)
}

/** A pixel control: dimmer while pressed (as a word is), felt, room round it to touch, its name for a screen reader. */
@Composable
internal fun Pixel(
    rows: List<String>, name: String, colour: androidx.compose.ui.graphics.Color, modifier: Modifier = Modifier,
    cell: androidx.compose.ui.unit.Dp = 2.dp, inner: Modifier = Modifier, square: Boolean = false, onLongClick: (() -> Unit)? = null, onClick: () -> Unit,
) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val c by androidx.compose.animation.animateColorAsState(if (pressed) Ink.mid else colour, tween(Motion.FADE), label = name)
    Box(
        // a TV: a square the same for each (the plate the remote lights was a tall oval round a narrow shape)
        modifier.tvLit().semantics { contentDescription = name; role = androidx.compose.ui.semantics.Role.Button }
            .then(if (onLongClick != null) Modifier.combinedClickable(src, indication = null, onLongClick = felt(then = onLongClick), onClick = felt(then = onClick))
                else Modifier.clickable(src, indication = null, onClick = felt(then = onClick)))
            .then(if (Device.tv && square) Modifier.defaultMinSize(76.dp, 76.dp) else Modifier).padding(horizontal = cell * 4, vertical = cell * 6),
        contentAlignment = Alignment.Center,
    ) { Sprite(rows, c, cell, inner) }
}

/** "play on" as a pixel speaker: lit in ink while a speaker plays, at the row's words' dimness on the phone. */
@Composable
private fun PlayOnSpeaker(casting: Boolean, modifier: Modifier, pixel: Dp = 2.dp, pad: Dp = 10.dp, onClick: () -> Unit) {
    val colour by androidx.compose.animation.animateColorAsState(if (casting) Ink.ink else SAID, tween(Motion.ENTER, easing = Motion.expo), label = "speaker")
    Box(modifier.tvLit().clickable(remember { MutableInteractionSource() }, indication = null, onClick = felt(then = onClick)).padding(pad)) {
        Sprite(SPEAKER, colour, pixel)
    }
}

/** A song's synced lines and where it is in them (-1 before the first; a blank one is a gap). */
data class Lyric(val lines: List<Line>, val index: Int, val position: Long = 0L)

/** The song's synced lines while lyrics are on: empty for a song lrclib has none for; null while looking, or off. */
@Composable
fun rememberLines(n: Now?, on: Boolean): List<Line>? {
    // asked again once the song's length is known: Better Lyrics answers only with it, and a stream's comes a moment
    // after the song does (2026-11-16: what came first then was lrclib's, without word timing or English)
    val known = (n?.duration ?: 0L) > 0
    // what the lines were found for: kept only while it's the same song, lyrics still on, and its length now known
    // (lrclib's showing while Better Lyrics is asked); off or another song clears them (since 2.1.22 they'd stayed
    // up after the lyrics word was turned off: a listener's report, 2026-11-18)
    val of = remember { arrayOf<String?>(null) }
    // words kept by hand (WordsPage) read again at once
    val changed by Lyrics.changed.collectAsState()
    val lines by produceState<List<Line>?>(null, n?.artist, n?.title, on, known, changed) {
        val song = "${n?.artist}\u0000${n?.title}"
        if (!known || !on || of[0] != song) value = null
        of[0] = song
        // a station's song: live, its place unknown, so no lines to follow
        // nor a podcast's episode (its notes are where its lyrics would be)
        if (n == null || !on || n.song?.station == true || n.song?.episode == true) return@produceState
        while (true) {
            value = try { Lyrics.of(n) } catch (e: java.io.IOException) { null }
            if (value != null) break
            delay(60_000)   // lrclib couldn't be reached: ask again in a minute
        }
    }
    return lines
}

/** Where the song is in its synced lines; null for a song without them (or not yet found), or off. */
@Composable
fun rememberLyric(n: Now?, lines: List<Line>?): Lyric? {
    val track by rememberUpdatedState(n)
    val pos by produceState(n?.positionNow() ?: 0L, n) {
        while (true) {
            value = track?.positionNow() ?: 0L
            if (track?.moving != true) break
            delay(100)
        }
    }
    val all = lines
    if (all.isNullOrEmpty() || n == null) return null
    return Lyric(all, all.indexOfLast { it.at <= pos + Lyrics.LEAD }, pos)
}

/**
 * The lines, as on ink's home: the one being sung big, its words lighting dim to ink one after
 * another; the one before small and dim above, the next ones dim below. A new line lifts the
 * block a drift and fades it in (never sideways). A line is never cut short: a long one is set a
 * size smaller instead. A finger on them shows them all, scrolled by it, the sung one lit, a tap on
 * one plays from there; let go a few seconds and they follow the song again (a listener couldn't
 * read the rest of a long song's words, 2026-11-01). Words with no times: all of them, scrolled.
 */
@Composable
private fun LyricsBlock(l: Lyric, modifier: Modifier, edge: Boolean = true, fill: Boolean = false, onTap: (() -> Unit)? = null) {
    val tap by rememberUpdatedState(onTap)
    val drift = with(LocalDensity.current) { Motion.drift.roundToPx() }
    val scroll = androidx.compose.foundation.rememberScrollState()
    val scope = rememberCoroutineScope()
    // when a finger last moved them (0: following the song)
    var touched by remember { mutableLongStateOf(0L) }
    val untimed = l.lines.firstOrNull()?.let { it.at < 0 } == true
    // what's under each line (Lyrics.underOf reads it): drawn again when it's chosen
    Lyrics.under.collectAsState().value
    LaunchedEffect(touched) {
        if (touched == 0L) return@LaunchedEffect
        delay(4_000)
        if (!scroll.isScrollInProgress) touched = 0L
    }
    val drag = androidx.compose.foundation.gestures.rememberDraggableState { d ->
        touched = android.os.SystemClock.elapsedRealtime(); scroll.dispatchRawDelta(-d)
    }
    // the lines to come run out of room at the foot: feathered, never cut
    BoxWithConstraints(
        modifier.clipToBounds().then(if (!edge) Modifier else Modifier.feather({ if (touched != 0L || (untimed && scroll.value > 0)) 1f else 0f }, { 1f })
            ).draggable(drag, androidx.compose.foundation.gestures.Orientation.Vertical, onDragStopped = { v ->
                touched = android.os.SystemClock.elapsedRealtime()
                scope.launch { scroll.animateScrollBy(-v * .25f, tween(Motion.ENTER * 3, easing = Motion.expo)) }
            })
            // a tap on them (not a line's, which plays from there): the controls folded away or back (#11)
            .then(if (onTap == null) Modifier else Modifier.pointerInput(Unit) { detectTapGestures(onTap = { tap?.invoke() }) }),
    ) {
        // by the room both ways: tall alone grew the sung line past the width (cut off mid-word); then their size as
        // chosen (settings, the look: small, medium, large)
        val size by PlayerRoom.lyrics.collectAsState()
        // the controls folded away (fill): a little larger, and as many lines to come as the height holds
        val k = minOf(maxHeight / 330.dp, maxWidth / (if (fill) 350.dp else 380.dp)).coerceIn(.6f, if (fill) 1.3f else 1.15f) * PlayerRoom.lyricsScale(size)
        val ahead = if (fill) ((maxHeight / (56.dp * k)).toInt() - 2).coerceIn(3, 12) else 3
        val lines = l.lines
        androidx.compose.animation.Crossfade(untimed || touched != 0L, animationSpec = tween(Motion.ENTER, easing = Motion.expo), label = "all") { all ->
            if (all) {
                // every line, the sung one lit, first shown with it near the top
                val tops = remember { HashMap<Int, Int>() }
                val above = with(LocalDensity.current) { 120.dp.roundToPx() }
                LaunchedEffect(Unit) {
                    if (untimed) return@LaunchedEffect
                    androidx.compose.runtime.withFrameNanos { }   // laid out first
                    tops[l.index]?.let { scroll.scrollTo((it - above).coerceAtLeast(0)) }
                }
                Column(Modifier.fillMaxWidth().verticalScroll(scroll, enabled = false).padding(bottom = 80.dp)) {
                    lines.forEachIndexed { i, line ->
                        // untimed: a verse's gap kept
                        if (line.words.isBlank()) { if (untimed) Spacer(Modifier.height(12.dp * k)); return@forEachIndexed }
                        // the whole row and the gap under it a tap's, not just the words
                        val under = Lyrics.underOf(line)
                        Column(Modifier.fillMaxWidth().onPlaced { tops[i] = it.positionInParent().y.toInt() }.then(
                                if (untimed) Modifier else Modifier.clickable(remember { MutableInteractionSource() }, indication = null,
                                    onClick = felt { Playback.seek(line.at); touched = 0L })).padding(bottom = 12.dp * k)) {
                            BasicText(line.words.head(), style = headline((if (untimed) 20.sp else 24.sp) * k, if (untimed || i == l.index) Ink.ink else Ink.dim))
                            // its english or its sound, small under it (as chosen: the look, under the lyrics)
                            if (under.isNotEmpty()) BasicText(under.lowercase(), style = pixel(13.sp * k, Ink.mid), modifier = Modifier.padding(top = 4.dp * k))
                        }
                    }
                }
            } else AnimatedContent(
                targetState = l.index,
                transitionSpec = {
                    (slideInVertically(tween(Motion.ENTER, easing = Motion.expo)) { drift } + fadeIn(tween(Motion.ENTER, easing = Motion.expo))) togetherWith
                        (slideOutVertically(tween(Motion.EXIT, easing = Motion.expo)) { -drift } + fadeOut(tween(Motion.EXIT, easing = Motion.expo)))
                },
                label = "line",
            ) { i ->
                val sung = lines.getOrNull(i)?.takeIf { it.words.isNotBlank() }
                // a line leaving is drawn with its own number over the next song's lyrics (a mix changes them under it): read
                // as far as they go (line 80 of 28 crashed the computer, 2026-11-08)
                val before = (i - 1 downTo 0).asSequence().mapNotNull { lines.getOrNull(it) }.firstOrNull { it.words.isNotBlank() }?.takeIf { sung != null }
                val after = (i + 1 until lines.size).asSequence().map { lines[it] }.filter { it.words.isNotBlank() }.take(ahead).toList()
                Column(Modifier.fillMaxWidth()) {
                    before?.let {
                        BasicText(it.words.head(), style = headline(20.sp * k, Ink.dim))
                        Spacer(Modifier.height(16.dp * k))
                    }
                    sung?.let {
                        // a long line a size smaller, so it's all there
                        val size = when { it.words.length > 90 -> 28.sp; it.words.length > 48 -> 34.sp; else -> 44.sp }
                        // timed word by word (Better Lyrics): each word lit as it's sung; else lit in turn, by a guess
                        if (it.parts.isNotEmpty()) BasicText(
                            androidx.compose.ui.text.buildAnnotatedString {
                                it.parts.forEach { (at, w) ->
                                    withStyle(androidx.compose.ui.text.SpanStyle(color = if (at <= l.position + Lyrics.LEAD) Ink.ink else Ink.dim)) { append(w.uppercase()) }
                                }
                            },
                            style = headline(size * k),
                        )
                        else FadeText(it.words.head(), headline(size * k), from = Ink.dim)
                        // its english or its sound, small under it (as chosen: the look, under the lyrics)
                        Lyrics.underOf(it).takeIf { u -> u.isNotEmpty() }?.let { u -> BasicText(u.lowercase(), style = pixel(15.sp * k, Ink.mid), modifier = Modifier.padding(top = 8.dp * k)) }
                        Spacer(Modifier.height(18.dp * k))
                    }
                    after.forEach {
                        BasicText(it.words.head(), style = headline(24.sp * k, Ink.dim))
                        Spacer(Modifier.height(12.dp * k))
                    }
                }
            }
        }
    }
}

/**
 * A lossless song's moment (the pick, 2026-10-26): as it starts, "HI-RES" or "LOSSLESS" types itself
 * across the cover, its depth and rate under it, holds a moment, and goes; the word at the player's top
 * says it after. Once a song, only at its start, never for lossy (the word alone says that).
 */
@Composable
private fun Moment(t: Now, onTyping: (Boolean) -> Unit) {
    // on a speaker the phone isn't decoding: what's sent says it ("flac 24/96 on denon", asked)
    val h = if (t.device.isNotEmpty()) sent(t.quality, t.song?.id.orEmpty()) else t.heard
    val key = t.song?.id ?: (t.title + t.artist)
    var big by remember(key) { mutableStateOf("") }
    var small by remember(key) { mutableStateOf("") }
    // 0 while it's typed and held; to 1 as it fades where it is, the dim lifting with it
    val leave = remember(key) { androidx.compose.animation.core.Animatable(1f) }
    androidx.compose.runtime.DisposableEffect(key) { onDispose { onTyping(false) } }
    LaunchedEffect(key, h?.lossless) {
        if (h?.lossless != true || t.positionNow() > 8_000 || !Moments.on.value) return@LaunchedEffect
        val a = if (h.hires) "HI-RES" else "LOSSLESS"
        val b = listOfNotNull(h.bits.takeIf { it > 0 }?.let { "$it bit" }, h.rate.takeIf { it > 0 }?.let { "${Heard.khz(it)} khz" }).joinToString(" · ")
        onTyping(true)
        leave.animateTo(0f, tween(Motion.ENTER, easing = Motion.expo))
        delay(100)
        for (i in 1..a.length) { big = a.take(i); delay(70) }
        for (i in 1..b.length) { small = b.take(i); delay(30) }
        delay(1_400)
        // it fades where it is; once it's gone, the word between the times fades in
        leave.animateTo(1f, tween(SETTLE, easing = SETTLING))
        big = ""; small = ""
        onTyping(false)
    }
    // the dim clipped to the cover's own rounded corners (it was a square over them, 2026-12-04: black corners at each new song)
    Box(Modifier.fillMaxSize().soft().background(Ink.black.copy(alpha = .55f * (1f - leave.value))),
        contentAlignment = androidx.compose.ui.Alignment.Center) {
        Column(Modifier.graphicsLayer { alpha = 1f - leave.value }, horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
            BasicText(big, style = headline(40.sp))
            Spacer(Modifier.height(10.dp))
            BasicText(small, style = pixel(14.sp))
        }
    }
}

/** What's sent to a speaker, as its quality line says it ("flac 24/96", "flac 16/44.1", "mp3 320"), as a [Heard]. */
private fun sent(quality: String, id: String): Heard? {
    val m = Regex("^(\\w+)(?:\\s+(?:(\\d+)/)?([\\d.]+))?").find(quality.trim().lowercase()) ?: return null
    val codec = m.groupValues[1]
    val bits = m.groupValues[2].toIntOrNull() ?: 0
    val lossless = codec in setOf("flac", "alac", "wav")
    val rate = if (lossless) m.groupValues[3].toFloatOrNull()?.let { (it * 1000).toInt() } ?: 0 else 0
    return Heard(id, codec, bits, rate, 0, if (lossless) 0 else m.groupValues[3].toIntOrNull() ?: 0, "", "", -1, false, null)
}

/**
 * A DJ set's sleeve (2026-11-12, Bronson: "blurred ... when a track is recognized it types it in and then adds it to a
 * list on the record that stays there. Essentially building a designed record", "and make them clickable"): over the
 * set's frame in the blur, the set's name, and its tracklist as it's heard (SetHeard), numbered, the newest typed in; a
 * track tapped opens its artist's page, held it's found and put next.
 */
@Composable
private fun SetSleeve(channel: String, name: String, onOpen: (Page) -> Unit) {
    val ctx = LocalContext.current
    val heard by SetHeard.heard.collectAsState()
    val added by SetHeard.added.collectAsState()
    val loved by Loved.ids.collectAsState()
    val scope = rememberCoroutineScope()
    var said by remember { mutableStateOf<Pair<Int, String>?>(null) }
    LaunchedEffect(said) { if (said != null) { delay(1_600); said = null } }
    val scroll = androidx.compose.foundation.rememberScrollState()
    LaunchedEffect(heard.size) { scroll.animateScrollTo(scroll.maxValue) }
    // each track found on YouTube Music as it's heard: its cover, and a song to love, add or play next (null: not there)
    val found = remember { androidx.compose.runtime.mutableStateMapOf<String, Song?>() }
    fun keyOf(t: SetTracks.Track) = t.title + "\u0000" + t.artist
    LaunchedEffect(heard.size) {
        heard.forEach { t -> if (!found.containsKey(keyOf(t))) found[keyOf(t)] = withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching { YouTubeMusic.find(t.title, t.artist) }.getOrNull() } }
    }
    // what each is to you: loved, in your library, or not near anything you play
    val mine = remember { Library.songs.value.map { Curation.folded(it.artist) }.toSet() }
    val taste = Fresh.taste.value
    fun tag(t: SetTracks.Track, s: Song?): String? = when {
        s != null && s.id in loved -> "you love this"
        Curation.folded(t.artist.substringBefore(", ")) in mine -> "in your library"
        taste.of(t.artist) == 0.0 -> "new to you"
        else -> null
    }
    val known = heard.count { t -> tag(t, found[keyOf(t)]).let { it == "you love this" || it == "in your library" } }
    val newest = heard.lastOrNull()?.let { found[keyOf(it)] }
    Box(Modifier.fillMaxSize().soft().background(Ink.black.copy(alpha = .38f))) {
        // the blur turns to the newest track's cover as it's found, easing back from the last
        androidx.compose.animation.Crossfade(newest, animationSpec = tween(Motion.ENTER * 3, easing = Motion.expo), label = "set-colour") { song ->
            if (song != null) CoverOf(song, "", Modifier.fillMaxSize().graphicsLayer { alpha = .6f }.blur(48.dp, androidx.compose.ui.draw.BlurredEdgeTreatment.Unbounded), px = 300)
        }
        Column(Modifier.fillMaxSize().padding(18.dp)) {
            BasicText("live dj set  ·  ${channel.lowercase()}", style = pixel(12.sp, Ink.mid))
            Spacer(Modifier.height(6.dp))
            BasicText(name.head(), style = headline(28.sp), maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            Spacer(Modifier.height(14.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.line))
            Spacer(Modifier.height(10.dp))
            if (heard.isEmpty()) BasicText("listening for the first track", style = pixel(12.sp, Ink.mid))
            else {
                BasicText("${heard.size} ${if (heard.size == 1) "track" else "tracks"}" + if (known > 0) "  ·  $known you know" else "", style = pixel(12.sp, Ink.mid))
                // the lot, as text (to share), or kept as a list of yours (where it's made is chosen there)
                Row(Modifier.padding(top = 2.dp)) {
                    Word("copy tracklist", pixel(12.sp, Ink.mid), touch = 6.dp) {
                        val text = heard.mapIndexed { i, t -> "%02d  %s - %s".format(i + 1, t.artist, t.title) }.joinToString("\n")
                        ctx.getSystemService(android.content.ClipboardManager::class.java)?.setPrimaryClip(android.content.ClipData.newPlainText("tracklist", text))
                    }
                    if (heard.size > 1) Word("save as a playlist", pixel(12.sp, Ink.mid), Modifier.padding(start = 12.dp), touch = 6.dp) {
                        scope.launch {
                            val songs = withContext(kotlinx.coroutines.Dispatchers.IO) { heard.mapNotNull { found[keyOf(it)] ?: runCatching { YouTubeMusic.find(it.title, it.artist) }.getOrNull() } }
                            if (songs.isNotEmpty()) onOpen(Page.AddToMany(songs))
                        }
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            Column(Modifier.weight(1f).verticalScroll(scroll)) {
                heard.forEachIndexed { i, t ->
                    val song = found[keyOf(t)]
                    val latest = i == heard.lastIndex
                    // a tap, their page (their songs, records, more like them); held, the track put next
                    Row(Modifier.fillMaxWidth().combinedClickable(remember { MutableInteractionSource() }, indication = null,
                        onClick = { onOpen(Page.Artist(t.artist.substringBefore(", ").substringBefore(" & ").trim())) },
                        onLongClick = {
                            scope.launch {
                                val s = song ?: withContext(kotlinx.coroutines.Dispatchers.IO) { YouTubeMusic.find(t.title, t.artist) }
                                if (s != null) { Playback.playNext(s); said = i to "next" } else said = i to "not found"
                            }
                        }).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        BasicText("%02d".format(i + 1), style = pixel(12.sp, Ink.mid), modifier = Modifier.width(26.dp))
                        // its cover, the newest the biggest; a blank tile till it's found
                        val side by androidx.compose.animation.core.animateDpAsState(if (latest) 64.dp else 40.dp, tween(Motion.ENTER, easing = Motion.expo), label = "track-cover")
                        Box(Modifier.size(side).soft().background(Ink.raised)) { if (song != null) CoverOf(song, t.title, Modifier.fillMaxSize(), px = 160) }
                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                            if (t == added) TypedLine(t.title.head(), headline(if (latest) 17.sp else 15.sp))
                            else BasicText(t.title.head(), style = headline(if (latest) 17.sp else 15.sp), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                            BasicText(t.artist.lowercase(), style = pixel(12.sp, Ink.mid), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                            // when in the set it came, and what it is to you
                            BasicText(listOfNotNull(if (latest) "now" else clock(t.at), tag(t, song)).joinToString("  ·  "), style = pixel(12.sp, if (latest) Ink.ink else Ink.mid), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        }
                        said?.takeIf { it.first == i }?.let { BasicText(it.second, style = pixel(12.sp), modifier = Modifier.padding(start = 6.dp)) }
                        if (song != null) {
                            Heart(song, 2.dp, Modifier.padding(start = 8.dp))
                            BasicText("+", style = headline(22.sp, Ink.mid), modifier = Modifier.padding(start = 6.dp).clickable(remember { MutableInteractionSource() }, indication = null, onClick = felt { onOpen(Page.AddTo(song)) }).padding(horizontal = 8.dp, vertical = 4.dp))
                        }
                    }
                }
            }
        }
    }
}

/** The moment's fade, and the word's fade in after it: slow, gentle at both ends. */
private const val SETTLE = 1_400
private val SETTLING = androidx.compose.animation.core.CubicBezierEasing(.45f, 0f, .2f, 1f)

/**
 * The signal path (2026-10-30): what reaches your ears, step by
 * step, from where the song came to where it plays, each as the player read it, a hairline between; then plainly
 * whether it's exact, and if not what touched it. On a speaker, the path ends there: the speaker plays it itself.
 */
@Composable
private fun SignalPath(n: Now, onClose: () -> Unit, sheet: Boolean = false) {
    val h = n.heard
    val ctx = LocalContext.current
    val k = { hz: Int -> "${Heard.khz(hz)} khz" }
    // what's yours to change sits on its step, a word to tap (asked): the path and "exact?" follow at once
    var levelOn by remember { mutableStateOf(Playback.levelling(ctx)) }
    var eqState by remember { mutableStateOf(Eq.read(ctx)) }
    var exactOn by remember { mutableStateOf(Exact.on(ctx)) }
    val acts = HashMap<String, Pair<String, () -> Unit>>()
    val steps = mutableListOf<Pair<String, String>>()
    if (h != null) {
        steps += "from" to (if (h.via.isNotEmpty()) "your extension, ${h.via.lowercase()}\nin place of ${if (h.from == "server") "your server" else "youtube music"}" else when (h.from) {
            "server" -> if (h.made.isEmpty()) "your server, the file as it is" else "your server, made ${h.made} for you"
            "youtube" -> "youtube music, its ${h.made.ifEmpty { "best" }} stream"
            "station" -> "the station's stream"
            else -> "this ${Device.word}, the file as it is"
        } + (h.quality.takeIf { it >= 0 }?.let { "\n${Quality.words[it]} on ${if (h.metered) "mobile data" else "wifi"}" } ?: ""))
        steps += (if (h.from == "youtube" || h.from == "station" || h.via.isNotEmpty()) "the stream" else "the file") to listOfNotNull(
            h.codec, h.bits.takeIf { it > 0 }?.let { "$it bit" }, h.rate.takeIf { it > 0 }?.let(k),
            h.channels.takeIf { it > 0 }?.let { when (it) { 1 -> "mono"; 2 -> "stereo"; else -> "$it channels" } },
            h.kbps.takeIf { it > 0 }?.let { "%,d kbps".format(java.util.Locale.ROOT, it) },
        ).joinToString(" · ") + "\n" + (if (h.hires) "hi-res lossless" else if (h.lossless) "lossless" else "lossy")
    }
    // on a speaker: the receiver as it says of itself, read again every few seconds (a Denon's sound mode changes
    // under you); the song as its source has it (the phone's player isn't decoding it)
    val speaker by Casting.on.collectAsState()
    val said by produceState<Receiver.Said?>(null, speaker) {
        val sp = speaker ?: return@produceState
        while (true) { Receiver.read(with(Casting) { sp.device() })?.let { value = it }; kotlinx.coroutines.delay(5_000) }
    }
    if (n.device.isNotEmpty()) {
        val song = n.song
        val from = song?.id?.let { when { it.startsWith("n") -> "server"; it.startsWith("y") -> "youtube"; it.startsWith("s") -> "station"; else -> "phone" } }
        if (h == null && from != null) {
            steps += "from" to when (from) { "server" -> "your server"; "youtube" -> "youtube music"; "station" -> "the station"; else -> "this ${Device.word}" }
            listOfNotNull(song.format.takeIf { it.isNotBlank() }, song.bits.takeIf { it > 0 }?.let { "$it bit" }, song.rate.takeIf { it > 0 }?.let(k))
                .takeIf { it.isNotEmpty() }?.let { steps += "the file" to it.joinToString(" · ") }
        }
        steps += "sent" to "to ${n.device.lowercase()}" + (n.quality.takeIf { it.isNotBlank() }?.let { ", $it" } ?: "") + when (from) {
            "server" -> "\nstreamed from your server"
            "phone" -> "\nserved by this ${Device.word}"
            "youtube" -> "\nyoutube's stream, found by this ${Device.word}"
            else -> ""
        }
        val r = said
        val model = speaker?.model?.takeIf { it.isNotBlank() } ?: n.device
        steps += "the receiver" to model.lowercase() + (r?.takes?.takeIf { it.isNotEmpty() }?.let { "\ntakes ${it.joinToString(", ")}" } ?: "")
        // asked, not answered yet: a step the signal waits at, its answer unfolding in its place
        if (r == null && speaker?.kind == "dlna") steps += "asking" to "asking the ${(speaker?.maker ?: "receiver").lowercase().substringBefore(',')}…"
        // a cast speaker: its volume is digital, so said with the rest (below full, it changes the bits)
        val castVolume by Casting.volume.collectAsState()
        if (speaker?.kind == "cast") {
            r?.lines?.forEach { steps += it }
            castVolume?.let { steps += "volume" to "${Math.round(it * 100)}%, the speaker's own" + if (it < .995f) " (digital)" else "" }
            steps += "the speaker" to "plays it itself: its own decoder, its own dac"
        } else if (r?.live == true) {
            r.lines.forEach { steps += it }
        } else steps += "the speaker" to "plays it itself: its own decoder, its own dac"
    } else if (h != null) {
        h.decoder.takeIf { it.isNotEmpty() }?.let { d ->
            val who = when {
                d.startsWith("c2.android.") || d.startsWith("OMX.google.") -> "android's ${h.codec} decoder"
                d.startsWith("c2.sec.") || d.startsWith("OMX.SEC.") -> "samsung's ${h.codec} decoder"
                d.contains("ffmpeg", true) || d.contains("lib", true) -> "ink music's own ${h.codec} decoder"
                else -> d.lowercase()
            }
            steps += "decoded" to who + (h.outBits.takeIf { it > 0 }?.let { ", to ${if (it == 32) "32 bit float" else "$it bit"}" } ?: "")
        }
        steps += "even volume" to (if (exactOn) "resting: exact to a usb dac" else h.gain?.let { "%+.1f db".format(java.util.Locale.ROOT, it) + if (it == 0f) "" else ", so it sits with the rest" } ?: "off")
        if (!(exactOn && Exact.inUse(ctx))) acts["even volume"] = (if (levelOn) "turn off" else "turn on") to { levelOn = !levelOn; Playback.level(levelOn) }
        // ink music's own way to the DAC carries the equalizer (in 64 bit, at the song's rate); Android's way rests it
        steps += "equalizer" to (if (h.slot > 0) h.eq.ifEmpty { "off" } + (if (h.eq.isNotEmpty()) "\nin 64 bit, at the song's own rate, on the way to the dac" else "")
            else if (exactOn) "resting: exact to a usb dac" else h.eq.ifEmpty { "off" })
        // the equalizer's word only once there's one set (its own page sets it up)
        if ((!exactOn || h.slot > 0) && (eqState.on || eqState.levels.any { it != 0 })) acts["equalizer"] = (if (eqState.on) "turn off" else "turn on") to {
            eqState = eqState.copy(on = !eqState.on); Playback.equalize(ctx, eqState)
        }
        // ink music's own way to the DAC: android set aside, the DAC's own word on its clock and any gaps
        if (h.slot > 0) {
            val brought = h.rate > 0 && h.outRate > 0 && h.outRate != h.rate
            steps += "to the dac" to "ink music's own driver · ${h.slot} bit · ${k(h.outRate)}" + when {
                // a rate the DAC won't take: brought down a whole step on the way (Down), said here
                brought -> "\nyour dac doesn't take ${k(h.rate)}: brought down to ${k(h.outRate)}, filtered clean"
                h.eq.isEmpty() -> "\nevery sample the number it was in the file"
                else -> ""
            }
            acts["to the dac"] = "exact: off" to { exactOn = false; Playback.exact(ctx, false) }
            steps += "android" to "set aside: ink music drives the dac itself"
            if (h.clock > 0) steps += "the dac's clock" to "%.1f hz, as the dac says it, a thousand times a second".format(java.util.Locale.ROOT, h.clock)
            steps += "gaps" to if (h.dropouts == 0) "none" else "${h.dropouts}: a moment the music didn't come in time (the ${Device.word} busy, or the stream slow)"
        } else if (h.outRate > 0) steps += "to android" to "${if (h.outBits == 32) "32 bit float" else "${h.outBits} bit"} · ${k(h.outRate)}"
        // exact's word with a usb dac in (or exact on, to turn it off): without one it would only rest the rest
        if (h.slot == 0 && (h.kind == "usb" || exactOn)) acts["android"] = (if (exactOn) "exact: off" else "exact to a dac") to { exactOn = !exactOn; Playback.exact(ctx, exactOn) }
        if (h.slot == 0 && h.exclusive > 0) {
            steps += "android" to "opened your player's own output for ink music alone, at ${k(h.exclusive)}: no mixer, no resampling"
            steps += "gaps" to if (h.dropouts == 0) "none" else "${h.dropouts}: a moment the music didn't come in time (the ${Device.word} busy, or the stream slow)"
        } else if (h.slot == 0) steps += "android" to when {
            h.exact.startsWith("yes") -> "steps aside: bit-perfect to the dac"
            h.mixer > 0 && h.outRate > 0 && h.mixer != h.outRate -> "mixes at ${k(h.mixer)}: ${k(h.outRate)} resampled"
            h.mixer > 0 -> "mixes at ${k(h.mixer)}, with its volume"
            else -> "mixes it, with its volume"
        }
        if (h.device.isNotEmpty()) steps += "your ears" to h.device.lowercase() + when (h.kind) {
            "bluetooth" -> "\nre-encoded for bluetooth on the way (android picks the codec)"
            "usb" -> " · usb"; "wired" -> " · wired"; else -> ""
        }
    }
    // exact? plainly: yes only when every step left it be, else the first thing that touched it
    val verdict = when {
        n.device.isNotEmpty() && speaker?.kind == "cast" -> {
            val file = sent(n.quality, "")
            val asIs = file?.lossless == true && n.song?.let { song -> song.format.isBlank() || song.format.equals(file.codec, true) } != false
            val v = Casting.volume.value
            when {
                file?.lossless != true -> "as good as its stream: lossy to begin with"
                !asIs -> "no: made smaller on the way"
                v != null && v < .995f -> "no: the speaker's own volume (${Math.round(v * 100)}%) turns it down digitally; at 100%, it'd be the file as it is"
                else -> "close: the file as it is, at the speaker's full volume; what it does inside, google doesn't say"
            }
        }
        // a receiver that says what it's getting, not what it does to it
        n.device.isNotEmpty() && said?.live == true && !said!!.tells ->
            if (sent(n.quality, "")?.lossless == true) "close: the file reaches the ${(speaker?.maker ?: "receiver").lowercase().substringBefore(',')} as it is; what it does inside, it doesn't say"
            else "as good as its stream: lossy to begin with"
        n.device.isNotEmpty() && said?.live == true -> said!!.touching.let { t ->
            val who = (speaker?.maker ?: "receiver").lowercase().substringBefore(',')
            // yes: the file as it is (nothing made of it on the way), at its own rate, and the receiver doing nothing to it
            val file = sent(n.quality, "")
            val asIs = file?.lossless == true && n.song?.let { song -> song.format.isBlank() || song.format.equals(file.codec, true) } != false &&
                (file.rate == 0 || said!!.lines.none { it.first == "it's getting" } || said!!.lines.first { it.first == "it's getting" }.second.contains(Heard.khz(file.rate)))
            if (t.isEmpty() && asIs && "direct" in said!!.mode) "yes: the file as it is, the $who's ${said!!.mode}"
            else if (t.isEmpty()) "close: the $who plays it as it comes" + (said!!.mode.takeIf { it.isNotEmpty() }?.let { ", in $it" } ?: "")
            else "no: the ${(speaker?.maker ?: "receiver").lowercase().substringBefore(',')}'s " + (if (t.size > 1) t.dropLast(1).joinToString(", ") + " and " + t.last() else t[0]) + " shape it"
        }
        n.device.isNotEmpty() -> "the phone hands it on; what happens next is the speaker's"
        h == null -> ""
        h.exclusive > 0 && h.exclusive == h.rate -> "yes: at its own rate, the output ink music's alone; android's mixer kept out (what the dac's own chip does, its maker knows)"
        h.slot > 0 && h.rate > 0 && h.outRate > 0 && h.outRate != h.rate ->
            "close: your dac doesn't take ${k(h.rate)}, so ink music brings it down to ${k(h.outRate)} on the way, filtered clean; nothing else touches it"
        h.slot > 0 && h.eq.isNotEmpty() -> "close: your equalizer shapes it, in 64 bit; nothing else touches it. no mixer, no resampling, at its own rate straight to your dac"
        h.slot > 0 && h.dropouts > 0 -> "yes, but ${h.dropouts} ${if (h.dropouts == 1) "gap" else "gaps"}: every sample as in the file, at its own rate, by ink music's own driver; the music didn't come in time ${if (h.dropouts == 1) "once" else "${h.dropouts} times"}"
        h.slot > 0 -> "yes: every sample as in the file, at its own rate, straight to your dac. android never touched it"
        h.exact.startsWith("yes") && h.bits > 16 && h.outBits in 1..16 -> "close: bit-perfect to your dac, but ${h.bits} bit made 16 on the way"
        h.exact.startsWith("yes") -> "yes: ${h.exact.removePrefix("yes ")} to your dac, untouched"
        else -> {
            // everything that touched it, in the order it did
            val touched = listOfNotNull(
                "even volume moves it".takeIf { h.gain != null && h.gain != 0f },
                "the equalizer shapes it".takeIf { h.eq.isNotEmpty() },
                "android resamples ${Heard.khz(h.outRate)} to ${k(h.mixer)}".takeIf { h.mixer > 0 && h.outRate > 0 && h.mixer != h.outRate },
                "bluetooth re-encodes it".takeIf { h.kind == "bluetooth" },
            )
            when {
                touched.isNotEmpty() -> "no: " + touched.joinToString(", ").let { t -> touched.takeIf { it.size > 1 }?.let { t.replaceAfterLast(", ", "").removeSuffix(", ") + " and " + it.last() } ?: t } +
                    if (!h.lossless) "\nand lossy to begin with" else ""
                !h.lossless -> "as good as its stream: lossy to begin with"
                else -> "close: the same rate, but android's mixer and volume still touch it"
            }
        }
    } + (h?.exact?.takeIf { it.isNotEmpty() && !it.startsWith("yes") }?.let { "\nexact to a usb dac: $it" } ?: "")
    // a TV: the remote taken into it as it opens, and kept there till back
    val into = remember { androidx.compose.ui.focus.FocusRequester() }
    if (Device.tv) LaunchedEffect(Unit) { delay(Motion.ENTER.toLong()); runCatching { into.requestFocus() } }
    Column(
        (if (sheet) Modifier.fillMaxSize() else Modifier.fillMaxSize().background(Ink.black).windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout)))
            .navigationBarsPadding().padding(horizontal = if (Device.tv) 48.dp else 20.dp, vertical = if (Device.tv) 36.dp else 14.dp)
            .then(if (Device.tv) Modifier.focusRequester(into).focusProperties { onExit = { cancelFocusChange() } }.focusGroup()
                else Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState())),
    ) {
        // a TV: the whole of it on one screen (2026-12-05, Bronson: no scrolling), the answer at the left, the steps at the right
        val tv = Device.tv
        Row(Modifier.fillMaxWidth()) {
            if (tv) BasicText("WHAT YOU HEAR", style = headline(40.sp), modifier = Modifier.weight(1f))
            else Spacer(Modifier.weight(1f))
            if (!sheet) CloseArrow(SAID, onClick = onClose)
        }
        if (!tv) { Spacer(Modifier.height(if (sheet) 0.dp else 20.dp)); BasicText("WHAT YOU HEAR", style = headline(44.sp)) }
        Spacer(Modifier.height(if (tv) 18.dp else 14.dp))
        // the signal travelling down it, once as it opens (asked): each step lit in turn from dim, the meter filling
        // as it goes; then "exact?". Moving less, all of it at once
        val less by Moves.less.collectAsState()
        val per = 160
        val travel = remember { Animatable(if (less) steps.size.toFloat() else 0f) }
        // on: a receiver's own steps arrive a moment after it opens, and the signal carries on down to them
        LaunchedEffect(steps.size) {
            if (less) travel.snapTo(steps.size.toFloat())
            else travel.animateTo(steps.size.toFloat(), tween((per * (steps.size - travel.value)).toInt().coerceAtLeast(per * 2), easing = androidx.compose.animation.core.FastOutSlowInEasing))
        }
        // the steps that touched it (amber): what the verdict names, found by the step they sit on
        val touching = buildSet {
            // "close": the same rate, but android's mixer and volume are still in the way
            if (h != null && n.device.isEmpty() && h.slot == 0 && verdict.startsWith("close")) add("android")
            if (h != null && n.device.isEmpty()) {
                if (!exactOn && h.gain != null && h.gain != 0f) add("even volume")
                if (h.eq.isNotEmpty()) add("equalizer")
                if (h.slot == 0 && h.exclusive == 0 && h.mixer > 0 && h.outRate > 0 && h.mixer != h.outRate) add("android")
                if (h.slot > 0 && h.rate > 0 && h.outRate > 0 && h.outRate != h.rate) add("to the dac")
                if (h.kind == "bluetooth") add("your ears")
            }
        }
        val amber = androidx.compose.ui.graphics.Color(0xFFFFB347)
        val box = Ink.shape(28.dp)
        @Composable
        fun Answer() {
        // the answer first: the song's numbers big in dots, a pill for what it is, a meter with a segment a step
        Column(Modifier.fillMaxWidth().clip(box).background(Ink.raised).border(1.dp, Ink.line, box).padding(18.dp)) {
            if (h != null && h.bits > 0 && h.rate > 0) Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BasicText("${h.bits}", style = numeral(androidx.compose.ui.text.TextStyle(fontFamily = Archivo, fontSize = 64.sp, color = Ink.ink)))
                BasicText("bit", style = pixel(12.sp, Ink.mid), modifier = Modifier.padding(bottom = 8.dp, end = 6.dp))
                BasicText(Heard.khz(h.rate), style = numeral(androidx.compose.ui.text.TextStyle(fontFamily = Archivo, fontSize = 64.sp, color = Ink.ink)))
                BasicText("khz", style = pixel(12.sp, Ink.mid), modifier = Modifier.padding(bottom = 8.dp))
            } else BasicText((h?.word ?: n.quality).ifEmpty { "playing" }, style = headline(28.sp))
            val exactWord = when {
                verdict.startsWith("yes") -> "exact"
                verdict.startsWith("close") -> "close to exact"
                verdict.startsWith("no") -> "not exact"
                else -> ""
            }
            val kind = if (h?.lossless == true) "lossless" else if (h != null) "lossy" else ""
            val badge = listOf(kind, exactWord).filter { it.isNotEmpty() }.joinToString(" · ")
            if (badge.isNotEmpty()) {
                val pill = Ink.shape(50)
                Spacer(Modifier.height(12.dp))
                BasicText(badge, style = pixel(12.sp, if (h?.lossless == true) Ink.black else Ink.ink),
                    modifier = Modifier.clip(pill).then(if (h?.lossless == true) Modifier.background(Ink.ink) else Modifier.border(1.dp, Ink.line, pill)).padding(horizontal = 14.dp, vertical = 6.dp))
            }
            if (steps.isNotEmpty()) {
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    steps.forEachIndexed { i, (label, _) ->
                        val reached = (travel.value - i).coerceIn(0f, 1f)
                        val on = if (label in touching) amber else Ink.ink
                        Box(Modifier.weight(1f).height(10.dp).clip(Ink.shape(50))
                            .background(androidx.compose.ui.graphics.lerp(Ink.line, on, reached)))
                    }
                }
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    BasicText(steps.first().first, style = pixel(12.sp, Ink.dim)); BasicText(steps.last().first, style = pixel(12.sp, Ink.dim))
                }
            }
        }
        if (touching.isNotEmpty()) BasicText("${touching.size} of ${steps.size} steps touch it.", style = pixel(14.sp), modifier = Modifier.padding(start = 6.dp, top = 14.dp))
        if (verdict.isNotEmpty() && steps.none { it.first == "asking" }) BasicText(verdict.substringAfter(": ", verdict), style = pixel(14.sp, Ink.mid).copy(lineHeight = 20.sp), modifier = Modifier.padding(start = 6.dp, end = 6.dp, top = 4.dp))
        }
        @Composable
        fun Steps() {
        // the steps as pills, a dot each (amber where it touched), the signal lighting them down as it travels
        // (a TV: closer, what can be changed beside its value, so all of them fit the screen)
        Column(Modifier.animateContentSize(tween(Motion.ENTER * 2, easing = Motion.expo)), verticalArrangement = Arrangement.spacedBy(if (tv) 6.dp else 8.dp)) {
            steps.forEachIndexed { i, (label, value) ->
                androidx.compose.runtime.key(label) {
                    val reached = (travel.value - i).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
                    val appear = remember { Animatable(0f) }
                    LaunchedEffect(Unit) { appear.animateTo(1f, tween(Motion.ENTER * 2, easing = Motion.expo)) }
                    val pill = Ink.shape(if (value.contains('\n') || acts[label] != null) 24.dp else 50.dp)
                    Row(
                        Modifier.fillMaxWidth().graphicsLayer { alpha = appear.value; translationY = (1f - appear.value) * 6.dp.toPx() }
                            .clip(pill).border(1.dp, Ink.line, pill).padding(horizontal = 16.dp, vertical = if (tv) 7.dp else 10.dp),
                        verticalAlignment = if (tv) Alignment.CenterVertically else Alignment.Top,
                    ) {
                        Box(Modifier.padding(top = 6.dp).size(8.dp).clip(androidx.compose.foundation.shape.CircleShape)
                            .background((if (label in touching) amber else Ink.ink).copy(alpha = .3f + .7f * reached)))
                        BasicText(if (label == "asking") "" else label, style = pixel(12.sp, Ink.mid.copy(alpha = Ink.mid.alpha * (.5f + .5f * reached))), modifier = Modifier.width(104.dp).padding(start = 12.dp, top = 2.dp))
                        Column(Modifier.weight(1f)) {
                            androidx.compose.animation.Crossfade(value, animationSpec = tween(Motion.ENTER * 2), label = "value") { v ->
                                BasicText(v, style = pixel(14.sp, Ink.ink.copy(alpha = if (label == "asking") .35f else .45f + .55f * reached)).copy(lineHeight = if (tv) 18.sp else 20.sp))
                            }
                            if (!tv) acts[label]?.let { (word, act) -> Word(word, pixel(12.sp, Ink.mid), Modifier.padding(top = 2.dp), touch = 8.dp, onClick = act) }
                        }
                        if (tv) acts[label]?.let { (word, act) -> Word(word, pixel(12.sp, Ink.mid), Modifier.tvLit(), touch = 8.dp, onClick = act) }
                    }
                }
            }
        }
        }
        if (tv) Row(Modifier.fillMaxSize()) {
            Column(Modifier.width(380.dp)) { Answer() }
            Spacer(Modifier.width(36.dp))
            Column(Modifier.weight(1f)) { Steps() }
        } else { Answer(); Spacer(Modifier.height(14.dp)); Steps(); Spacer(Modifier.height(24.dp)) }
    }
}

/**
 * What's heard, between the song's times on the cover's top edge ("flac 24/96", lit when lossless; at 75%
 * when lossy); a tap tells all of it. After a lossless song's moment it fades in slowly (asked,
 * 2026-10-26: once the moment has faded, as slowly). On a speaker, what's sent there.
 */
@Composable
private fun HeardWord(n: Now, typing: Boolean, onOpen: () -> Unit) {
    // on a speaker, what's sent ("flac 24/96"): up here too, a tap to its path (easier than the line under the title)
    val h = if (n.device.isNotEmpty()) sent(n.quality, n.song?.id.orEmpty()) else n.heard
    var last by remember { mutableStateOf(h) }
    if (h != null) last = h
    androidx.compose.animation.AnimatedVisibility(h != null && !typing,
        enter = fadeIn(tween(SETTLE, easing = SETTLING)), exit = fadeOut(tween(Motion.EXIT, easing = Motion.expo))) {
        // a TV too since 2026-12-05 (Bronson: open the path from it), the remote's stop on it
        last?.let {
            // the plain words (a pill with a light running round it till 2026-12-18, Bronson: one box too many among the
            // times); still a tap to the signal path, its room round the words
            Word(it.word, pixel(SMALL, if (it.lossless) Ink.ink else SAID), Modifier.tvLit(), touch = 10.dp, onClick = onOpen) }
    }
}

/** The hi-res moment, on unless turned off (settings); the word between the times shows either way. */
object Moments {
    private val _on = kotlinx.coroutines.flow.MutableStateFlow(true)
    val on: kotlinx.coroutines.flow.StateFlow<Boolean> = _on
    private fun prefs(c: android.content.Context) = c.getSharedPreferences("player", android.content.Context.MODE_PRIVATE)
    // always on since 2026-11-25 (Bronson: no choice to turn it off); a kept off from before let go
    fun start(c: android.content.Context) { _on.value = true }
    fun set(c: android.content.Context, on: Boolean) { _on.value = on; prefs(c).edit().putBoolean("moment", on).apply() }
}

/**
 * The player in small, for settings, the look: what plays now (else a word to play something), drawn by the player's
 * own pieces (its backdrop, canvas, cover, moving cover) at a phone's full size and scaled down, so it's what the
 * player shows; each word chosen there shows here at once. Centred under the page's title.
 */
@Composable
fun PlayerPreview(which: Int, modifier: Modifier = Modifier) {
    val now by Playback.now.collectAsState()
    // one of the example songs (Showcase); till it's found, and in the play build (no YouTube), what plays now
    val pick = Showcase.picks[which.coerceIn(0, Showcase.picks.size - 1)]
    val shown by produceState(Showcase.found[pick.title], pick) {
        if (value == null && YouTubeMusic.available)
            value = withContext(Dispatchers.IO) { runCatching { YouTubeMusic.find(pick.title, pick.artist) }.getOrNull() }?.also { Showcase.found[pick.title] = it }
    }
    // the last song played (2026-11-25, Bronson: the preview the current or last song): read once
    val ctx = LocalContext.current
    val last by produceState<Song?>(null) {
        value = withContext(Dispatchers.IO) {
            History.read(ctx).lastOrNull()?.let { h ->
                Library.song(h.id) ?: YouTubeMusic.known(h.id) ?: h.takeIf { it.id.startsWith("y") }?.let {
                    Song(id = it.id, uri = android.net.Uri.parse("ytm://" + it.id.removePrefix("y")), title = it.title, artist = it.artist, album = it.album,
                        albumId = it.record.ifEmpty { it.id }, albumArtist = it.artist, duration = it.ms, disc = 1, track = 0, year = 0, format = "youtube")
                }
            }
        }
    }
    // its moving covers and canvas keep moving here though the music's paused: a preview shows what they do.
    // What plays first, else the last song played, else the example
    fun nowOf(s: Song) = Now(s, s.title, s.artist, s.album, s.duration, 0, 0, playing = true, moving = true, index = 0, count = 1)
    val n = now?.copy(moving = true) ?: last?.let(::nowOf)
        ?: shown?.let { s -> Now(s, s.title, s.artist, s.album.ifBlank { pick.album }, s.duration, 0, 0, playing = true, moving = true, index = 0, count = 1) }
    BoxWithConstraints(modifier, contentAlignment = Alignment.TopCenter) {
        val full = LocalContext.current.resources.displayMetrics.let { (it.widthPixels / it.density).dp to (it.heightPixels / it.density).dp }
        // the whole screen, top to foot, as the player is (2026-11-25: its top only had left black above and no controls)
        val top = full.second
        val k = minOf(maxWidth / full.first, maxHeight / top, 1f)
        val d = LocalDensity.current
        Box(Modifier.size(full.first * k, top * k).soft().border(1.dp, Ink.line, Ink.shape((full.first * k * Soft.COVER / 100).coerceAtLeast(6.dp)))) {
            if (n == null) BasicText("play something, and see it here", style = pixel(12.sp, Ink.mid), modifier = Modifier.padding(12.dp))
            // drawn small from the start, a smaller density, not a full one scaled down: a moving cover's shader
            // inside a scaled layer stopped moving (and its dots and squares come out in proportion)
            else androidx.compose.runtime.CompositionLocalProvider(LocalDensity provides androidx.compose.ui.unit.Density(d.density * k, d.fontScale), LocalPreview provides true) {
                Box(Modifier.wrapContentSize(Alignment.TopStart, unbounded = true).requiredSize(full.first, full.second)) {
                    val cover = rememberCover(n.song, LocalContext.current.resources.displayMetrics.widthPixels.coerceIn(640, 1440))
                    Box(Modifier.fillMaxSize().background(Ink.black)) { Backdrop(cover, n) }
                    // a TV: its own player, the cover at the left, the words beside it, the name along the foot
                    if (Device.tv) Column(Modifier.fillMaxSize().padding(top = 60.dp)) {
                        Row(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 20.dp)) {
                            val side = (full.second - 60.dp - 150.dp).coerceIn(160.dp, 460.dp)
                            Sleeve(n, side, Modifier.padding(top = 36.dp))
                            Spacer(Modifier.width(48.dp))
                            Column(Modifier.weight(1f).padding(top = 72.dp)) {
                                BasicText(n.title.head(), style = headline(44.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Spacer(Modifier.height(10.dp))
                                BasicText(n.artist.lowercase(), style = pixel(SMALL, SAID), maxLines = 1)
                            }
                        }
                        Marquee(n.artist, Marquees.on.collectAsState().value, Modifier.fillMaxWidth(), size = 72.sp)
                    } else Column(Modifier.fillMaxSize().padding(top = 44.dp)) {
                        // laid out as the player is (2026-11-25): its top row, the cover, the song, the controls and their
                        // words, the giant name at the foot; the controls drawn, not working (it's a picture of it)
                        val side = minOf(full.first - 40.dp, 420.dp)
                        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            BasicText("no fades", style = pixel(TOP, Ink.dim)); Sprite(CLOSE, SAID, 3.dp); BasicText("sleep", style = pixel(TOP, SAID))
                        }
                        Spacer(Modifier.height(44.dp))
                        Box(Modifier.padding(horizontal = 20.dp)) { Sleeve(n, side, Modifier) }
                        Spacer(Modifier.height(16.dp))
                        Column(Modifier.padding(horizontal = 20.dp)) {
                            BasicText(n.title.head(), style = headline(32.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Spacer(Modifier.height(8.dp))
                            BasicText(n.artist.lowercase(), style = pixel(SMALL, SAID), maxLines = 1)
                        }
                        // the player's foot, as it is: a rounded block with a little of the cover's colour, the controls on it
                        Spacer(Modifier.height(18.dp))
                        Column(Modifier.weight(1f).fillMaxWidth().background(androidx.compose.ui.graphics.lerp(Ink.raised, cover?.accent ?: Ink.ink, .16f), Ink.shape(22.dp, 22.dp))) {
                            Spacer(Modifier.weight(1f))
                            Row(Modifier.fillMaxWidth().padding(horizontal = 28.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Sprite(SHUFFLE, OFF, 3.dp); Sprite(BACK, Ink.ink, 4.dp); Sprite(PLAY, Ink.ink, 4.dp); Sprite(NEXT, Ink.ink, 4.dp); Sprite(REPEAT, OFF, 3.dp)
                            }
                            Spacer(Modifier.height(36.dp))
                            Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                listOf("queue", "cast", "lyrics", "stop").forEach { BasicText(it, style = pixel(16.sp, SAID)) }
                            }
                            Spacer(Modifier.height(20.dp))
                            Marquee(n.artist, Marquees.on.collectAsState().value, Modifier.requiredWidth(full.first),
                                size = 150.sp * PlayerRoom.nameScale(PlayerRoom.name.collectAsState().value))
                            Spacer(Modifier.height(24.dp))
                        }
                    }
                }
            }
        }
    }
}

/**
 * The look's example song: Fontaines D.C.'s Starburster (the pick, 2026-10-30: Romance's moving heart, a canvas
 * behind it, in the look as the still cover would be). The record named too: YouTube's search can find a song without it, and the moving cover is the record's.
 */
object Showcase {
    class Pick(val title: String, val artist: String, val album: String, val said: String)
    val picks = listOf(
        Pick("Starburster", "Fontaines D.C.", "Romance", "fontaines d.c., starburster: a moving cover, a canvas behind it"),
    )
    // the mixes preview's tiles when nothing's been played (title to artist)
    val mixes = listOf("Karma Police" to "Radiohead", "Redbone" to "Childish Gambino", "Dreams" to "Fleetwood Mac", "Nights" to "Frank Ocean")
    val found = java.util.concurrent.ConcurrentHashMap<String, Song>()
}

/** Inside the look's preview (not the player). */
val LocalPreview = androidx.compose.runtime.staticCompositionLocalOf { false }

/**
 * The player on a TV (2026-11-03): the wide screen side by side, as ink tv's now playing is. On the left the cover as
 * big as the height allows, the line along its top with the times over it, the song's words under it; on the right
 * the lyrics when they're on (big, beside the cover, read from the sofa), the controls and their words at its foot;
 * the artist's name along the bottom, smaller than the phone's. Steered by the remote: each piece is a word or a pixel.
 */
@Composable
private fun TvPlayer(
    n: Now, line: Now, accent: Color, scrub: Scrub, mixK: Float?, oldAccent: Color, newAccent: Color, dir: Int,
    typing: Boolean, onTyping: (Boolean) -> Unit, lyric: Lyric?, notes: String?, sing: Boolean,
    onOpen: (Page) -> Unit, share: () -> Unit, onHeard: () -> Unit, onQueue: () -> Unit, onSpeaker: () -> Unit, onClose: () -> Unit,
    playFocus: androidx.compose.ui.focus.FocusRequester, own: Boolean, controls: @Composable () -> Unit,
) {
    // the remote starts on play, once the player has come in (after the app's own first focus)
    LaunchedEffect(Unit) { delay(Motion.ENTER + 200L); runCatching { playFocus.requestFocus() } }
    // its controls light themselves (over its look, the screen's dim left a lighter square round the lit one), while
    // nothing's over it: the queue and the rest are on black, dimmed as every page is
    androidx.compose.runtime.DisposableEffect(own) {
        if (own) TvKeys.ownLight++
        onDispose { if (own) TvKeys.ownLight-- }
    }
    androidx.compose.runtime.CompositionLocalProvider(LocalTvOwnLight provides own) {
    // lyrics on and the song has timed lines: only the cover and the words, nothing else (2026-11-10). OK plays and
    // pauses, left and right go back and on, back puts the lyrics away
    val clean = sing && notes == null && lyric != null && lyric.lines.firstOrNull()?.let { it.at >= 0 } == true
    androidx.activity.compose.BackHandler(clean && own) { Lyrics.toggle() }
    if (clean && lyric != null) {
        val hold = remember { androidx.compose.ui.focus.FocusRequester() }
        LaunchedEffect(own) { if (own) runCatching { hold.requestFocus() } }
        Row(
            Modifier.fillMaxSize().padding(horizontal = 56.dp, vertical = 40.dp).focusRequester(hold)
                .onPreviewKeyEvent { e ->
                    if (e.type != androidx.compose.ui.input.key.KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (e.key) {
                        androidx.compose.ui.input.key.Key.DirectionCenter, androidx.compose.ui.input.key.Key.Enter,
                        androidx.compose.ui.input.key.Key.NumPadEnter -> { Playback.toggle(); true }
                        androidx.compose.ui.input.key.Key.DirectionLeft -> { Playback.previous(); true }
                        androidx.compose.ui.input.key.Key.DirectionRight -> { Playback.next(); true }
                        androidx.compose.ui.input.key.Key.DirectionUp, androidx.compose.ui.input.key.Key.DirectionDown -> true
                        else -> false
                    }
                }.focusable(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BoxWithConstraints(Modifier.fillMaxHeight(), contentAlignment = Alignment.Center) {
                val room = maxHeight.coerceIn(160.dp, 460.dp)
                Column(Modifier.width(room)) {
                    androidx.compose.runtime.CompositionLocalProvider(LocalCoverRoom provides room) {
                        Song(n, dir, small = false, scrub, onOpen, share, onHeard = onHeard, words = false) { }
                    }
                }
            }
            Spacer(Modifier.width(64.dp))
            // no feathered foot: on a TV it's drawn on black, a black band over the look
            LyricsBlock(lyric, Modifier.weight(1f).fillMaxHeight().padding(vertical = 24.dp), edge = false)
        }
        return@CompositionLocalProvider
    }
    Column(Modifier.fillMaxSize()) {
        // no top row on a TV: the speaker and the close arrow gone (back closes; where it plays is the phone's), the count in the queue pill
        Spacer(Modifier.height(36.dp))
        // the name moving along the foot, or (chosen in the look, 2026-11-10) big and still over the cover's lower left
        val moving = Marquees.on.collectAsState().value
        Row(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 20.dp)) {
            // the cover as big as the height leaves after the line and the times over it (and the name under it)
            BoxWithConstraints(Modifier.fillMaxHeight()) {
                val room = (maxHeight - if (moving) 4.dp else 84.dp).coerceIn(160.dp, 460.dp)
                // held to the cover's width: the name runs past it without widening it (it squeezed the controls)
                Box(Modifier.width(room)) {
                    Column(Modifier.width(room)) {
                        androidx.compose.runtime.CompositionLocalProvider(LocalCoverRoom provides room) {
                            // the line as wide as the cover (it touches its top edge), whatever room the cover's given
                            BoxWithConstraints {
                              Column(Modifier.width(minOf(maxWidth, 420.dp, room))) {
                                Song(n, dir, small = false, scrub, onOpen, share, onHeard = onHeard, words = false) { t -> Moment(t, onTyping); if (SetHeard.isSet(t)) SetSleeve(t.artist, t.title, onOpen) }
                              }
                            }
                        }
                    }
                    // its name under the cover, clear of it, as far right as it runs (it sat over the cover's foot)
                    if (!moving) BasicText(n.artist.head(), style = headline(64.sp), maxLines = 1, softWrap = false,
                        modifier = Modifier.align(Alignment.BottomStart).offset(y = 84.dp)
                            .then(Modifier.wrapContentWidth(Alignment.Start, unbounded = true)))
                }
            }
            Spacer(Modifier.width(48.dp))
            // beside it: the song's words, its lyrics when they're on (big, read from the sofa), the controls at the foot
            Column(Modifier.weight(1f).fillMaxHeight().padding(top = 36.dp)) {
                // the line and its times above the controls, off the cover (the remote's reach is the controls)
                val controls = @Composable {
                    Scrubber(line, accent, scrub, line = 3.dp, k = mixK, old = oldAccent, new = newAccent, low = true) { HeardWord(n, typing, onHeard) }
                    Spacer(Modifier.height(14.dp))
                    controls()
                }
                SongWords(n, onOpen, share, onHeard, title = 44.sp)
                when {
                    sing && notes != null -> { NotesBlock(notes, Modifier.weight(1f).fillMaxWidth().padding(top = 16.dp, bottom = 16.dp)); controls() }
                    sing && lyric != null -> { LyricsBlock(lyric, Modifier.weight(1f).fillMaxWidth().padding(top = 16.dp, bottom = 16.dp)); controls() }
                    // no lyrics: the controls right under the song (2026-11-10, as Prism's TV: they sat at the foot, a
                    // band of nothing between); what plays next left to the up next word
                    else -> {
                        Spacer(Modifier.height(36.dp))
                        controls()
                        Spacer(Modifier.weight(1f))
                    }
                }
                Spacer(Modifier.height(4.dp))
            }
        }
        if (moving) Marquee(n.artist, n.moving, Modifier.fillMaxWidth(), size = 72.sp)
        else Spacer(Modifier.height(24.dp))
    }
    }
}


/** How one song turns into the next, a tap the next of no fades, crossfade, automix (a TV: no automix); lit while on. */
@Composable
private fun FadesWord(style: androidx.compose.ui.text.TextStyle, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    var mode by remember { mutableStateOf(Crossfade.mode(ctx)) }
    val ways = if (onTv()) listOf(Crossfade.OFF, Crossfade.CROSSFADE) else listOf(Crossfade.OFF, Crossfade.CROSSFADE, Crossfade.AUTOMIX)
    val next = { mode = ways[(ways.indexOf(mode) + 1) % ways.size]; Crossfade.set(ctx, mode) }
    val said = if (mode == Crossfade.OFF) "no fades" else mode
    // the phone: a pill as the second row's (2026-12-04); a TV keeps the word its remote lights
    Mode(said, if (mode != Crossfade.OFF) Ink.ink else OFF, onTv(), small = true, onClick = next)
}

/**
 * The progress line in DOT MATRIX: a row of round dots along the cover's top edge, as big as the line is thick (3 dp at
 * the least), lit in the cover's colour as far as the song's got and 12% after.
 */
@Composable
private fun DotLine(frac: Float, accent: androidx.compose.ui.graphics.Color, thick: Dp, modifier: Modifier) {
    val d = maxOf(thick, 3.dp)
    Canvas(modifier.fillMaxWidth().height(d)) {
        if (Ink.square) {   // the original look's solid line
            val h = thick.toPx(); val y = (size.height - h) / 2
            drawRect(Ink.line, androidx.compose.ui.geometry.Offset(0f, y), androidx.compose.ui.geometry.Size(size.width, h))
            drawRect(accent, androidx.compose.ui.geometry.Offset(0f, y), androidx.compose.ui.geometry.Size(size.width * frac.coerceIn(0f, 1f), h))
            return@Canvas
        }
        val r = d.toPx() / 2; val step = d.toPx() * 1.8f
        val n = (size.width / step).toInt().coerceAtLeast(1)
        for (i in 0..n) {
            val x = (i * step + r).coerceAtMost(size.width - r)
            drawCircle(if (x / size.width <= frac) accent else Ink.line, r, androidx.compose.ui.geometry.Offset(x, size.height / 2))
        }
    }
}

/** A TV: room inside a lit word's plate (the phone: none). */
private fun Modifier.tvRoom(): Modifier = if (Device.tv) this.padding(horizontal = 14.dp, vertical = 6.dp) else this

/**
 * The artist, a dot, the record, in one line: the artist whole where it can be (up to two thirds of the line), the record
 * given what's left and shortened first (both shortened alike had cut "never enough: versions" before a short artist).
 */
@Composable
private fun ArtistAndRecord(modifier: Modifier, content: @Composable () -> Unit) {
    androidx.compose.ui.layout.Layout(content, modifier) { ms, c ->
        val loose = c.copy(minWidth = 0)
        val w = c.maxWidth
        val artist = ms.getOrNull(0)?.measure(loose.copy(maxWidth = if (ms.size > 1) w * 2 / 3 else w))
        val dot = ms.getOrNull(1)?.measure(loose)
        val left = (w - (artist?.width ?: 0) - (dot?.width ?: 0)).coerceAtLeast(0)
        val record = ms.getOrNull(2)?.measure(loose.copy(maxWidth = left))
        val placed = listOfNotNull(artist, dot, record)
        val h = placed.maxOfOrNull { it.height } ?: 0
        layout(if (c.hasBoundedWidth) w else placed.sumOf { it.width }, h) {
            var x = 0; placed.forEach { it.place(x, (h - it.height) / 2); x += it.width }
        }
    }
}

/** The line's colour: the cover's, but never so dark the played part vanishes on the dark page (a near black cover's). */
private fun lineColour(c: Color): Color =
    if (c.luminance() < .05f) androidx.compose.ui.graphics.lerp(c, Ink.ink, .45f) else c
