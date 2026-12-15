package app.ink.music

import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject
import java.io.File

/**
 * The look (settings, the look; the phone's, 2026-10-30): the cover's own effect, still or moving; one background
 * behind the player, the cover in an effect; whether the big names move. On the computer the background is plain at
 * first, as it always was: the cover's print in the dither beside it; any other, the whole window behind the player.
 */
enum class Look(val word: String, val alpha: Float) {
    BLUR("blur", .3f),
    PIXELS("pixels", .4f),
    DITHER("dither", .4f),
    // the cover inside out in its own colour, as film is (Xray; 2026-11-18, Bronson: the artist pages' look, the canvas's too)
    XRAY("x-ray", .4f),
    // the cover itself, held to half over the black so the words over it read
    AS_IS("clear", .5f),
    // a halftone of round dots, each its patch's own colour, as large as the patch is light (DOT MATRIX's; the phone's
    // since 2026-11-25, here since 2026-11-27); soft, the picture blurred first and the dots a little after
    DOTS("dots", .5f),
    SOFTDOTS("soft dots", .5f),
    PLAIN("plain", 0f),
}

/** The background behind the player. */
object Looks {
    private val _on = MutableStateFlow(Look.PLAIN)
    val on: StateFlow<Look> = _on
    fun set(look: Look) { _on.value = look; LookFile.save() }
    internal fun put(look: Look) { _on.value = look }
}

/** Moving covers (Apple Music's motion artwork, [MotionCover]) and the cover's effect. */
object Moving {
    /** The effects a cover takes (every look but black, as the phone's since 2026-11-25); null is as it is. */
    val coverLooks = listOf(Look.DITHER, Look.DOTS, Look.BLUR, Look.XRAY)
    private val _on = MutableStateFlow(true)
    val on: StateFlow<Boolean> = _on
    private val _cover = MutableStateFlow<Look?>(null)
    val cover: StateFlow<Look?> = _cover
    private val _canvasOn = MutableStateFlow(true)
    /** A song's Spotify canvas behind the player (handed over by the phone), or none. */
    val canvasOn: StateFlow<Boolean> = _canvasOn
    private val _artistVideo = MutableStateFlow(true)
    /** An artist's page opens on their moving photo (Apple Music's clip) where they have one, else their photo. */
    val artistVideo: StateFlow<Boolean> = _artistVideo
    private val _artistDither = MutableStateFlow(true)
    /** An artist's photo and clip in the dither (the player's), or as they are. */
    val artistDither: StateFlow<Boolean> = _artistDither
    private val _artistGrain = MutableStateFlow(false)
    /** An artist's photo and clip out of focus with film's grain over them (Grainy), whatever [artistDither] says. */
    val artistGrain: StateFlow<Boolean> = _artistGrain
    private val _artistXray = MutableStateFlow(false)
    /** An artist's photo and clip as an x-ray in its own colour ([Xray]; 2026-11-18), whatever the two above say. */
    val artistXray: StateFlow<Boolean> = _artistXray
    private val _artistExtra = MutableStateFlow("")
    /** An artist's photo in tiles, dots or soft dots (the phone's ArtistLook), whatever the three above say; "" none. */
    val artistExtra: StateFlow<String> = _artistExtra
    fun artistExtra(word: String) { _artistExtra.value = word; LookFile.save() }
    // tiles and soft dots went 2026-12-09: an old choice of them becomes as it is, or dots
    internal fun putArtistExtra(word: String) { _artistExtra.value = if (word == "soft dots") "dots" else if (word == "tiles") "" else word }
    /** The look an artist's photo is drawn in, or null as it is (the dither, the grain and x-ray drawn their own ways). */
    fun artistLook(): Look? = when (_artistExtra.value) { "dots" -> Look.DOTS; else -> null }
    fun set(on: Boolean = _on.value, cover: Look? = _cover.value, canvasOn: Boolean = _canvasOn.value,
            artistVideo: Boolean = _artistVideo.value, artistDither: Boolean = _artistDither.value, artistGrain: Boolean = _artistGrain.value,
            artistXray: Boolean = _artistXray.value) {
        put(on, cover, canvasOn, artistVideo, artistDither, artistGrain, artistXray); LookFile.save()
    }
    internal fun put(on: Boolean, cover: Look?, canvasOn: Boolean, artistVideo: Boolean, artistDither: Boolean, artistGrain: Boolean = false, artistXray: Boolean = false) {
        _on.value = on; _cover.value = cover; _canvasOn.value = canvasOn; _artistVideo.value = artistVideo; _artistDither.value = artistDither
        _artistGrain.value = artistGrain; _artistXray.value = artistXray
    }
}

/** How mixes and lists are drawn from their covers (settings, the look, COVERS): the dither, tiles or grain. */
// the dither, always (2026-12-09, Bronson, as the phone: one look for mixes and lists, no choosing)
object CoverPrint {
    val on: StateFlow<Print> = MutableStateFlow(Print.DITHER)
}

/** Whether the big names (the player's artist along the foot, ink weekly's, a long one on an artist's page) move. */
object Marquees {
    private val _on = MutableStateFlow(true)
    val on: StateFlow<Boolean> = _on
    fun set(on: Boolean) { _on.value = on; LookFile.save() }
    internal fun put(on: Boolean) { _on.value = on }
}

/** Covers beside a list's songs (playlists, loved, kept, YouTube's lists): one choice for them all, off at first. */
object ListCovers {
    private val _on = MutableStateFlow(false)
    val on: StateFlow<Boolean> = _on
    fun set(on: Boolean) { _on.value = on; LookFile.save() }
    internal fun put(on: Boolean) { _on.value = on }
}

/** Lists as words in a list, or a grid of tiles with each list's art. */
object ListsGrid {
    private val _on = MutableStateFlow(false)
    val on: StateFlow<Boolean> = _on
    /** As a list, each one's cover beside it (#41, the phone's). */
    private val _covers = MutableStateFlow(false)
    val covers: StateFlow<Boolean> = _covers
    fun set(on: Boolean) { _on.value = on; LookFile.save() }
    /** 0 the list, 1 the list with covers, 2 the grid. */
    fun choose(i: Int) { _on.value = i == 2; if (i != 2) _covers.value = i == 1; LookFile.save() }
    internal fun put(on: Boolean, covers: Boolean) { _on.value = on; _covers.value = covers }
}

/** The three kept together (look.json). */
internal object LookFile {
    private val file get() = File(Home.dir, "look.json")

    fun start() {
        MotionCover.dir = Home.cache
        SpotifyHanded.start()
        // monday finds and friday drops, read when the phone's passes come (Finds); the desktop's automix line (DesktopMix)
        Finds.start()
        DesktopMix.start()
        // copies of Spotify playlists brought up to date, once a day each, when the phone's passes come (InStep)
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch { SpotifyHanded.pass.collect { if (it != null) runCatching { InStep.catchUp() } } }
        val o = runCatching { JSONObject(file.readText()) }.getOrNull() ?: return
        Looks.put(Look.entries.firstOrNull { it.name == o.optString("behind") && it != Look.PIXELS && it != Look.SOFTDOTS } ?: Look.PLAIN)
        // the cover is as it is, always (2026-12-09, as the phone): an old choice is let go
        Moving.put(o.optBoolean("moving", true), null, o.optBoolean("canvas", true),
            o.optBoolean("artistVideo", true), o.optBoolean("artistDither", true), o.optBoolean("artistGrain", false), o.optBoolean("artistXray", false))
        Marquees.put(o.optBoolean("marquee", true))
        Moving.putArtistExtra(o.optString("artistExtra"))
        ListCovers.put(o.optBoolean("listCovers", false))
        ListsGrid.put(o.optBoolean("listsGrid", false), o.optBoolean("listsCovers", false))
        Ink.paper = o.optBoolean("paper", false)
        Ink.square = o.optBoolean("square", false)
        DotMatrix.on.value = o.optBoolean("dots", true); DotMatrix.apply()
    }

    fun save() {
        runCatching {
            file.writeText(JSONObject().put("behind", Looks.on.value.name).put("moving", Moving.on.value)
                .put("cover", Moving.cover.value?.name ?: "AS_IS").put("canvas", Moving.canvasOn.value)
                .put("artistVideo", Moving.artistVideo.value).put("artistDither", Moving.artistDither.value).put("artistGrain", Moving.artistGrain.value).put("artistXray", Moving.artistXray.value).put("artistExtra", Moving.artistExtra.value).put("marquee", Marquees.on.value).put("listCovers", ListCovers.on.value).put("listsGrid", ListsGrid.on.value).put("listsCovers", ListsGrid.covers.value).put("print", CoverPrint.on.value.name).put("paper", Ink.paper).put("square", Ink.square).put("dots", DotMatrix.on.value).toString())
        }
    }
}

/**
 * Spotify's passes, handed over by the phone in sync (the computer can't sign in to Spotify: its sign-in is the
 * phone's web player). They last an hour; the phone hands new ones while it's open and in step. Kept in a file
 * only you can read, so a restart within the hour keeps them.
 */
object SpotifyHanded {
    private val file get() = File(Home.dir, "spotify-pass.json")
    private val _pass = MutableStateFlow<SpotifyCanvas.Pass?>(null)
    /** The passes, while within their hour. */
    val pass: StateFlow<SpotifyCanvas.Pass?> = _pass
    /** When the phone last handed passes (0: never): settings say so. */
    @Volatile var handedAt = 0L
        private set

    fun start() {
        SpotifyCanvas.keepIn(File(Home.cache, "spotify-canvas.json"))
        SpotifyCanvas.Pass.of(runCatching { file.readText() }.getOrDefault(""))?.let { handedAt = it.at; if (it.fresh) _pass.value = it }
    }

    fun take(text: String) {
        val p = SpotifyCanvas.Pass.of(text) ?: return
        if (p.bearer == _pass.value?.bearer) return
        handedAt = p.at
        _pass.value = p.takeIf { it.fresh }
        runCatching { file.writeText(text); file.setReadable(false, false); file.setReadable(true, true) }
        Log.d("spotify passes from the phone")
    }

    /** A song's canvas: as known, else asked with the phone's passes (none in hand: none). */
    suspend fun canvas(title: String, artist: String): String? = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        if (title.isBlank() || artist.isBlank()) return@withContext null
        SpotifyCanvas.known(title, artist).let { (asked, url) -> if (asked) return@withContext url }
        val p = _pass.value?.takeIf { it.fresh } ?: return@withContext null
        runCatching { SpotifyCanvas.find(title, artist, p) }
            .onFailure { e -> Log.d("canvas: $e"); if (e is SpotifyCanvas.Refused) _pass.value = null }
            .getOrNull().also { Log.d("canvas for $artist / $title: ${if (it != null) "found" else "none"}") }
    }
}
