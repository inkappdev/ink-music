package app.ink.music

import android.content.Context
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import android.view.TextureView
import androidx.annotation.OptIn
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

/**
 * Moving covers and canvases (settings, the look), and the effect each layer takes, each its own (2026-10-30:
 * "nothing tied to each other"): the cover (as it is, dither, pixels: still or moving, Apple Music's
 * motion artwork, [MotionCover], where a record has one), and a song's Spotify canvas behind the player (off, as it is,
 * or blur, pixels, dither). The still background behind it is Looks' own. Moving (the full build's): on
 * wifi only (the default), always, or off. The effects over a moving picture are Android 13's shaders (before, as it is).
 */
object Moving {
    // a TV too, but off till it's chosen (2026-11-10): a video behind the player, its effect drawn each frame, is more
    // than a slow box can draw while it plays; a fast one can, so it's there in the look to try
    val available get() = BuildConfig.FLAVOR == "full"
    const val WIFI = "on wifi"; const val ALWAYS = "always"; const val OFF = "off"

    /** The effects a cover takes (blur would hide it; plain is as it is). */
    // every look but black (2026-11-25: every look for every place)
    val coverLooks = listOf(Look.DITHER, Look.PIXELS, Look.DOTS, Look.SOFTDOTS, Look.BLUR, Look.XRAY)
    /** The effects a canvas takes. */
    val canvasLooks = listOf(Look.BLUR, Look.PIXELS, Look.DITHER, Look.XRAY)

    private val _when = MutableStateFlow(WIFI)
    val whenOn: StateFlow<String> = _when
    private val _cover = MutableStateFlow<Look?>(null)
    /** The cover's effect, or null: as it is. */
    val cover: StateFlow<Look?> = _cover
    private val _canvasOn = MutableStateFlow(true)
    /** A song's Spotify canvas behind the player (signed in to Spotify), or none. */
    val canvasOn: StateFlow<Boolean> = _canvasOn
    private val _canvas = MutableStateFlow<Look?>(null)
    /** The canvas's effect, or null: as it is. */
    val canvas: StateFlow<Look?> = _canvas
    private val _artistVideo = MutableStateFlow(true)
    /** An artist's page opens on their moving photo (Apple Music's clip) where they have one, else their photo. */
    val artistVideo: StateFlow<Boolean> = _artistVideo
    private val _artistDither = MutableStateFlow(false)
    /** An artist's photo and clip in the dither (the player's), or as they are. */
    val artistDither: StateFlow<Boolean> = _artistDither
    private val _artistGrain = MutableStateFlow(false)
    /** An artist's photo and clip out of focus with film's grain over them (Grainy), whatever [artistDither] says. */
    val artistGrain: StateFlow<Boolean> = _artistGrain
    private val _artistXray = MutableStateFlow(false)
    /** An artist's photo and clip as an x-ray in its own colour ([Xray]; 2026-11-18), whatever the two above say. */
    val artistXray: StateFlow<Boolean> = _artistXray

    private fun file(c: Context) = File(c.filesDir, "moving-covers")

    fun start(c: Context) {
        MotionCover.dir = c.cacheDir
        val said = runCatching { file(c).readText().lines() }.getOrDefault(emptyList())
        _when.value = said.getOrNull(0)?.takeIf { it == WIFI || it == ALWAYS || it == OFF } ?: if (Device.tv) OFF else WIFI
        // the first builds' words: "in the look" (or "dithered") meant the background's look; it's taken as it was then
        val look = Looks.on.value
        _cover.value = when (val w = said.getOrNull(1)) {
            "in the look", "dithered" -> look.takeIf { it in coverLooks }
            else -> coverLooks.firstOrNull { it.name == w }
        }
        val canvas = said.getOrNull(2).orEmpty()
        _canvasOn.value = canvas != "no canvas"
        _canvas.value = when (canvas) {
            "canvas" -> look.takeIf { it in canvasLooks }
            else -> canvasLooks.firstOrNull { "canvas ${it.name}" == canvas }
        }
        // the artist page's lines, added 2026-11-09 (before: the photo, dithered)
        _artistVideo.value = said.getOrNull(3) != "artist photo"
        // as it is unless chosen (2026-12-04, the redesign; dithered before)
        _artistDither.value = said.getOrNull(4) == "artist dithered"
        _artistGrain.value = said.getOrNull(4) == "artist grain"
        _artistXray.value = said.getOrNull(5) == "artist x-ray"
    }

    fun set(
        c: Context, whenOn: String = _when.value, cover: Look? = _cover.value, canvasOn: Boolean = _canvasOn.value, canvas: Look? = _canvas.value,
        artistVideo: Boolean = _artistVideo.value, artistDither: Boolean = _artistDither.value, artistGrain: Boolean = _artistGrain.value,
        artistXray: Boolean = _artistXray.value,
    ) {
        _when.value = whenOn; _cover.value = cover; _canvasOn.value = canvasOn; _canvas.value = canvas
        _artistVideo.value = artistVideo; _artistDither.value = artistDither; _artistGrain.value = artistGrain; _artistXray.value = artistXray
        val said = if (!canvasOn) "no canvas" else canvas?.let { "canvas ${it.name}" } ?: "canvas as it is"
        runCatching { file(c).writeText(listOf(
            whenOn, cover?.name ?: "as it is", said,
            if (artistVideo) "artist video" else "artist photo", when { artistGrain -> "artist grain"; artistDither -> "artist dithered"; else -> "artist as it is" },
            if (artistXray) "artist x-ray" else "artist no x-ray",
        ).joinToString("\n")) }
    }

    /** Whether to show them on the network the phone is on now (a TV: and while it isn't short of memory). */
    fun wanted(c: Context) = available && when (_when.value) { ALWAYS -> true; WIFI -> !Quality.metered(c); else -> false } &&
        !(Device.tv && lowMemory(c))

    private fun lowMemory(c: Context): Boolean = runCatching {
        val am = c.getSystemService(Context.ACTIVITY_SERVICE) as android.app.ActivityManager
        android.app.ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }.let { it.lowMemory || it.availMem < it.threshold * 3 / 2 }
    }.getOrDefault(false)

    /**
     * A TV: a song's canvas playing behind the player now (2026-11-10: a canvas and a moving cover, each a video with its
     * effect drawn every frame, ran the onn out of memory and froze it). While it is, the cover stays still.
     */
    val canvasPlaying = MutableStateFlow(false)
}

/**
 * The record's moving cover over its still one, once its first frame is drawn (till then, and where there's none, the
 * still one shows), in the cover's own effect (Moving.cover: dither, pixels), else as it is.
 */
@Composable
fun MovingCover(artist: String, album: String, title: String, accent: Color, playing: Boolean, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val whenOn by Moving.whenOn.collectAsState()
    val shape by Moving.cover.collectAsState()
    // not on a TV (2026-11-10): Apple Music's moving covers were slow and heavy there; the cover's still
    if (Device.tv) return
    val url by produceState<String?>(null, artist, album, title, whenOn) {
        // a song without its record's name (YouTube's search finds them so): the record found from the song
        value = if (Moving.wanted(ctx)) withContext(Dispatchers.IO) { if (album.isNotBlank()) MotionCover.of(artist, album) else MotionCover.ofSong(artist, title) } else null
        android.util.Log.i("ink-moving", "cover for $artist / $album: ${if (value != null) "found" else "none"}")
    }
    val u = url ?: return
    // rounded: a TextureView ignores the cover's clip, so its black showed square behind the rounded cover as a song changed
    Loop(u, playing, shape, accent, 1f, crop = false, modifier, rounded = true)
}

/**
 * An artist's moving photo (Apple Music's clip, the full build's, as moving covers are: on wifi unless said) over their
 * still one, filling its square, in `look` (the dither in `accent`, the grain look's blur) or as it is; nothing where they
 * have none or it's off.
 */
@Composable
fun ArtistVideo(name: String, accent: Color, look: Look?, modifier: Modifier = Modifier) {
    // not on a TV, as moving covers aren't: their photo
    if (Device.tv) return
    val ctx = LocalContext.current
    val whenOn by Moving.whenOn.collectAsState()
    val on by Moving.artistVideo.collectAsState()
    val url by produceState<String?>(null, name, whenOn, on) {
        value = if (on && Moving.wanted(ctx)) withContext(Dispatchers.IO) { MotionCover.ofArtist(name) } else null
        android.util.Log.i("ink-moving", "artist $name: ${if (value != null) "found" else "none"}")
    }
    val u = url ?: return
    // always moving: the page's picture, not the record's (it doesn't settle with a pause)
    Loop(u, true, look, accent, 1f, crop = true, modifier)
}

/**
 * Behind the player, a song's Spotify canvas (its tall looping clip; signed in to Spotify, the full build's) across the
 * whole page, in the background's effect (the look: blur, pixels, dither, as it is; plain, none), in the
 * still cover's place: one background, the canvas where a song has one.
 */
@Composable
fun CanvasBehind(title: String, artist: String, accent: Color, playing: Boolean, modifier: Modifier = Modifier, onShown: () -> Unit = {}) {
    val ctx = LocalContext.current
    val whenOn by Moving.whenOn.collectAsState()
    val on by Moving.canvasOn.collectAsState()
    // the background's own effect (one background: the canvas when a song has one, else the cover)
    val look by Looks.on.collectAsState()
    if (!on || look == Look.PLAIN) return
    val url by produceState<String?>(null, title, artist, whenOn) {
        value = if (Moving.wanted(ctx)) Spotify.canvas(ctx, title, artist) else null
        android.util.Log.i("ink-moving", "canvas for $artist / $title: ${if (value != null) "found" else "none"}")
    }
    val u = url ?: return
    if (Device.tv) DisposableEffect(u) { Moving.canvasPlaying.value = true; onDispose { Moving.canvasPlaying.value = false } }
    // as it is: the clip itself, held to half over the black so the white words over it still read (at full, a light
    // canvas took the title; Spotify's own app darkens it too, by a gradient: here evenly, as ink's look has none);
    // an effect, at that look's own strength, as the still background's
    Loop(u, playing, look.takeUnless { it == Look.AS_IS }, accent, look.alpha, crop = true, modifier, onShown, calm = true)
}

/**
 * TUNER's picture for a song YouTube has only as its cover (2026-11-18, Bronson: "if there isn't a video should we show
 * artist canvas video or something with motion?"): its Spotify canvas, else its record's moving cover, else the
 * artist's moving photo, filling its frame as it is; nothing (the cover shows) where it has none. `found` says whether
 * one's coming.
 */
@Composable
fun TunerMotion(title: String, artist: String, accent: Color, modifier: Modifier = Modifier, found: (Boolean) -> Unit = {}) {
    if (Device.tv) return
    val ctx = LocalContext.current
    val url by produceState<String?>(null, title, artist) {
        value = if (Moving.wanted(ctx)) withContext(Dispatchers.IO) {
            Spotify.canvas(ctx, title, artist) ?: MotionCover.ofSong(artist, title) ?: MotionCover.ofArtist(artist)
        } else null
        android.util.Log.i("ink-moving", "tuner $artist / $title: ${if (value != null) "moving" else "none"}")
        found(value != null)
    }
    val u = url ?: return
    Loop(u, true, null, accent, 1f, crop = true, modifier)
}

/**
 * A silent looping clip in a TextureView, so a shader can draw over it (`shape`: a look, or null as it is). It comes
 * in as a print develops (dithered: the brightest dots first; else faded in, to `strength`), and settles with the
 * music: paused, it slows to a stop over a second and holds; played, it picks up again. `crop` fills its space as a
 * picture cropped to fill would (a canvas is tall, the page another shape).
 */
@OptIn(UnstableApi::class)
@Composable
private fun Loop(url: String, playing: Boolean, shape: Look?, accent: Color, strength: Float, crop: Boolean, modifier: Modifier, onShown: () -> Unit = {}, calm: Boolean = false, rounded: Boolean = false) {
    val ctx = LocalContext.current
    val less by Moves.less.collectAsState()
    var shown by remember(url) { mutableStateOf(false) }
    var video by remember(url) { mutableStateOf(androidx.media3.common.VideoSize.UNKNOWN) }
    val player = remember(url) {
        // a few seconds loaded ahead, not a film's worth: a loop is short and silent, and with the default buffers each
        // one in sight held 12-13 MB of video (2026-11-11, a heap read: 124 MB of buffers in the screens' process)
        val load = androidx.media3.exoplayer.DefaultLoadControl.Builder()
            .setBufferDurationsMs(4_000, 8_000, 1_000, 1_000)
            .setTargetBufferBytes(4 * 1024 * 1024).setPrioritizeTimeOverSizeThresholds(false).build()
        ExoPlayer.Builder(ctx).setLoadControl(load).build().apply {
            // a picture, never a sound: no audio track, no focus taken from the music
            trackSelectionParameters = trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true).build()
            volume = 0f
            repeatMode = Player.REPEAT_MODE_ONE
            addListener(object : Player.Listener {
                override fun onRenderedFirstFrame() {
                    if (!shown) android.util.Log.i("ink-moving", "playing ${if (crop) "canvas" else "cover"}")
                    shown = true; onShown()
                }
                override fun onPlayerError(error: androidx.media3.common.PlaybackException) { android.util.Log.w("ink-moving", "${if (crop) "canvas" else "cover"}: ${error.errorCodeName}") }
                override fun onVideoSizeChanged(size: androidx.media3.common.VideoSize) { video = size }
            })
            setMediaItem(MediaItem.fromUri(url))
            prepare()
            playWhenReady = true
        }
    }
    DisposableEffect(player) { onDispose { player.release() } }
    // settling: its speed eased down to nothing with a pause (held there), back up with play; at once moving less
    val speed by animateFloatAsState(if (playing) 1f else 0f, if (less) snap() else tween(1_000, easing = androidx.compose.animation.core.LinearEasing), label = "settle")
    LaunchedEffect(player) {
        snapshotFlow { speed }.collect { v ->
            if (v < .05f) player.pause() else { player.setPlaybackSpeed(v); player.play() }
        }
    }
    // the shaders are Android 13's: before it, as it is (and blur too: Android 12's own blur)
    val drawn = shape?.takeIf { Build.VERSION.SDK_INT >= 33 || (it == Look.BLUR && Build.VERSION.SDK_INT >= 31) }

    val come by animateFloatAsState(if (shown) 1f else 0f, if (less) snap() else tween(if (drawn == Look.DITHER) 1_400 else 600), label = "come")
    val density = LocalDensity.current.density
    var size by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
    // a view of its own for each clip: the view is made once, and a new clip's player handed the old one drew nowhere
    // (a song changed under it: its moving cover and canvas never showed)
    androidx.compose.runtime.key(url) { AndroidView(
        factory = { c -> TextureView(c).also { player.setVideoTextureView(it) } },
        update = { tv ->
            if (rounded) {
                tv.outlineProvider = object : android.view.ViewOutlineProvider() {
                    override fun getOutline(v: android.view.View, o: android.graphics.Outline) { o.setRoundRect(0, 0, v.width, v.height, minOf(v.width, v.height) * Soft.COVER / 100f) }
                }
                tv.clipToOutline = true
            }
            if (crop && size.width > 0 && video.width > 0) {
                // scaled up to fill, the overflow cut off evenly (TextureView stretches to fit by itself)
                val vw = video.width * video.pixelWidthHeightRatio; val vh = video.height.toFloat()
                val k = maxOf(size.width / vw, size.height / vh)
                tv.setTransform(android.graphics.Matrix().apply { setScale(vw * k / size.width, vh * k / size.height, size.width / 2f, size.height / 2f) })
            }
            if (Build.VERSION.SDK_INT >= 31) tv.setRenderEffect(when {
                // (behind the player: calmer under the top row, its top 18%)
                drawn == Look.DOTS -> Shaders.dots(density, come, if (calm) size.height * .18f else 0f)
                // soft dots: the blur, then the dots over it
                // (and a light blur over the dots, so they bleed into each other a little)
                drawn == Look.SOFTDOTS -> Shaders.dots(density, come, if (calm) size.height * .18f else 0f)?.let { d ->
                    RenderEffect.createChainEffect(RenderEffect.createBlurEffect(2.2f * density, 2.2f * density, android.graphics.Shader.TileMode.CLAMP),
                        RenderEffect.createChainEffect(d, RenderEffect.createBlurEffect(24 * density, 24 * density, android.graphics.Shader.TileMode.CLAMP)))
                }
                drawn == Look.BLUR -> android.graphics.RenderEffect.createBlurEffect(40 * density, 40 * density, android.graphics.Shader.TileMode.CLAMP)
                drawn != null -> Shaders.effect(drawn, accent, density, come, size.width.toFloat())
                else -> null
            })
        },
        modifier = modifier.onSizeChanged { size = it }.clipToBounds().graphicsLayer {
            alpha = if (drawn == Look.DITHER) (if (shown) strength else 0f) else come * strength
        },
    ) }
}

/**
 * The still looks (Looks: dither, pixels) as shaders, so each frame of a moving cover is drawn so. Past
 * the picture's edge each gives nothing: an effect isn't held to its view, and black there hid the page.
 */
/** The x-ray look as an effect for any picture (TUNER's clip as it tunes in), in `accent`; null before Android 13. */
internal fun xrayEffect(accent: Color): RenderEffect? = Shaders.effect(Look.XRAY, accent, 1f, 1f, 0f)

/** DOT MATRIX's dots as an effect for any picture (the still cover behind the player), cells about 7 dp; null before Android 13. */
internal fun dotsEffect(density: Float): RenderEffect? = Shaders.dots(density, 1f)

/** Whether DOT MATRIX's moving dots build on this phone (said once, as it's turned on). */
internal fun dotsBuild(): Boolean = Build.VERSION.SDK_INT >= 33 && Shaders.dots(3f, 1f) != null

private object Shaders {
    // the dither: cells 3 dp a side, each lit in the cover's colour or black by a 4 x 4 ordered (Bayer) threshold; the
    // light lifted through a soft curve where the still one stretches the cover's own range (a frame's isn't known
    // ahead); `gain` of it shown, so it develops in from black
    private const val DITHER = """
        uniform shader content;
        uniform float cell;
        uniform float gain;
        uniform half4 ink;
        float b2(float2 a) { a = floor(a); return fract(a.x / 2.0 + a.y * a.y * 0.75); }
        half4 main(float2 p) {
            float2 c = floor(p / cell);
            half4 s = content.eval((c + 0.5) * cell);
            if (s.a < 0.5) return half4(0.0);
            float l = smoothstep(0.04, 0.85, dot(float3(s.rgb), float3(0.3, 0.59, 0.11))) * gain;
            float t = b2(0.5 * c) * 0.25 + b2(c);
            return l > t ? ink : half4(0.0, 0.0, 0.0, 1.0);
        }
    """

    // pixels: squares about 18 dp, each the average of four points in it, a 1/16 black gutter (Looks.pixels' 16 + 1)
    private const val PIXELS = """
        uniform shader content;
        uniform float cell;
        half4 main(float2 p) {
            float2 c = floor(p / cell);
            float2 o = c * cell;
            if (content.eval(o + 0.5 * cell).a < 0.5) return half4(0.0);
            float2 f = p - o;
            if (f.x < cell / 16.0 || f.y < cell / 16.0) return half4(0.0, 0.0, 0.0, 1.0);
            half4 s = (content.eval(o + float2(0.25, 0.25) * cell) + content.eval(o + float2(0.75, 0.25) * cell)
                + content.eval(o + float2(0.25, 0.75) * cell) + content.eval(o + float2(0.75, 0.75) * cell)) * 0.25;
            return half4(s.rgb, 1.0);
        }
    """

    // x-ray: each frame inside out in the cover's colour (Xray's, the stills'): a frame's range isn't known ahead, so
    // its light taken through a soft curve, bent as the still one is (power 1.6) so the black stays deep
    private const val XRAY = """
        uniform shader content;
        uniform half4 ink;
        half4 main(float2 p) {
            half4 s = content.eval(p);
            if (s.a < 0.5) return half4(0.0);
            float l = dot(float3(s.rgb), float3(0.3, 0.59, 0.11));
            float v = pow(smoothstep(0.04, 0.96, 1.0 - l), 1.6);
            return half4(ink.rgb * v, 1.0);
        }
    """

    // dots (DOT MATRIX's print, moving): cells about 7 dp, each a round dot in its centre's own colour (a dark one lifted
    // a little), as wide as it's light, its edge softened a pixel; black between; `gain` of it shown, so it develops in
    private const val DOTS = """
        uniform shader content;
        uniform float cell;
        uniform float gain;
        uniform float calm;
        half4 main(float2 p) {
            float2 c = floor(p / cell);
            float2 o = (c + 0.5) * cell;
            half4 s = content.eval(o);
            if (s.a < 0.5) return half4(0.0);
            float l = dot(float3(s.rgb), float3(0.3, 0.59, 0.11));
            float3 col = l < 0.35 ? min(float3(s.rgb) * 1.35, float3(1.0)) : float3(s.rgb);
            // calmer up top (`calm` px; 0, nowhere): the dots smaller there, to half at the very top, so the words read
            float top = calm > 0.0 ? mix(0.5, 1.0, smoothstep(0.0, calm, o.y)) : 1.0;
            float r = cell * 0.48 * (0.18 + 0.82 * sqrt(l)) * gain * top;
            float d = distance(p, o);
            float k = 1.0 - smoothstep(r - 1.0, r, d);
            return half4(col * k, 1.0);
        }
    """

    /** The dots as an effect for a moving picture, cells about 7 dp; null before Android 13 (or if it won't build: said). */
    fun dots(density: Float, gain: Float, calm: Float = 0f): RenderEffect? = if (Build.VERSION.SDK_INT < 33) null else runCatching {
        RenderEffect.createRuntimeShaderEffect(RuntimeShader(DOTS).apply { setFloatUniform("cell", 7 * density); setFloatUniform("gain", gain); setFloatUniform("calm", calm) }, "content")
    }.onFailure { android.util.Log.w("ink-moving", "dots shader: $it") }.getOrNull()

    fun effect(look: Look, accent: Color, density: Float, gain: Float, wide: Float): RenderEffect? = if (Build.VERSION.SDK_INT < 33) null else runCatching {
        val s = when (look) {
            Look.DITHER -> RuntimeShader(DITHER).apply {
                setFloatUniform("cell", Looks.cell(density).toFloat()); setFloatUniform("gain", gain)
                setFloatUniform("ink", accent.red, accent.green, accent.blue, 1f)
            }
            Look.XRAY -> RuntimeShader(XRAY).apply { setFloatUniform("ink", accent.red, accent.green, accent.blue, 1f) }
            // a whole number of squares across the cover, about 18 dp each (an 18 dp square left a strip at the
            // right and foot where none fit, the still cover showing through)
            Look.PIXELS -> RuntimeShader(PIXELS).apply {
                setFloatUniform("cell", if (wide > 0) wide / (wide / (18 * density)).roundToInt().coerceAtLeast(4) else 18 * density)
            }
            else -> return@runCatching null
        }
        RenderEffect.createRuntimeShaderEffect(s, "content")
    }.getOrNull()
}
