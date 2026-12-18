package app.ink.music

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * How the cover sits behind the player (ink's desk clock looks, copied from ink's Look.kt; "plain"
 * is ink music's own, no backdrop): blurred to a colour field, as pixels on
 * Silkscreen's grid, or dithered in its own colour as an iPod screen would.
 * Each is drawn by hand once a cover, off the main thread, into a bitmap the panel only shows:
 * nothing is worked out while the clock is up, and it looks the same on every Android (Compose's
 * blur did nothing before 12, so Android 11 TVs showed the cover sharp).
 */
enum class Look(val word: String, val alpha: Float, val crisp: Boolean) {
    BLUR("blur", .3f, false),
    PIXELS("pixels", .4f, true),
    DITHER("dither", .4f, true),
    // the cover inside out in its own colour, as film is (Xray; 2026-11-18, Bronson: the artist pages' look, the canvas's too)
    XRAY("x-ray", .4f, false),
    // a halftone of round dots in the cover's own colours (2026-11-25: every look for every place)
    DOTS("dots", .45f, false),
    // the blur, then dots: soft round dots in its colours (2026-11-25, Bronson: the one stack he liked, made a look)
    SOFTDOTS("soft dots", .5f, false),
    // the cover (or a song's canvas) itself, no effect, held to half over the black so the words over it read
    AS_IS("clear", .5f, false),
    PLAIN("plain", 0f, false),
}

object Looks {
    private val _on = MutableStateFlow(Look.BLUR)
    val on: StateFlow<Look> = _on

    private fun prefs(c: Context) = c.getSharedPreferences("look", Context.MODE_PRIVATE)
    fun start(c: Context) {
        _on.value = Look.entries.firstOrNull { it.name == prefs(c).getString("art", null) && it != Look.PIXELS && it != Look.SOFTDOTS }   // tiles and soft dots went 2026-12-09
            // a TV: blur or black only (2026-12-05, Bronson: the rest hard to read anything over from a sofa)
            ?.takeIf { !Device.tv || it in tvLooks } ?: Look.BLUR
    }
    /** What a TV offers behind the player. */
    val tvLooks = listOf(Look.BLUR, Look.PLAIN)
    fun set(c: Context, look: Look) {
        _on.value = look
        prefs(c).edit().putString("art", look.name).apply()
    }
    fun next(c: Context) {
        _on.value = if (Device.tv) tvLooks[(tvLooks.indexOf(_on.value) + 1) % tvLooks.size] else Look.entries[(_on.value.ordinal + 1) % Look.entries.size]
        prefs(c).edit().putString("art", _on.value.name).apply()
    }

    /**
     * The cover in `look`, square. `unit` is the size of a dp in the bitmap's own pixels: the panel
     * shows the square at `shown` px a side, so ribs, cells and dots come out the size meant on any
     * screen. Null if the cover can't be read.
     */
    /** A dither dot's side, in dp: 2.5 (3 till 2026-11-11, Bronson: "15 percent more detail"), the computer's too. */
    const val DOT = 2.5f

    /** A dot in whole pixels (7.5 would draw dots of two sizes): 8 on a 3x phone, 7 on a 2.75x. */
    fun cell(density: Float): Int = (DOT * density).roundToInt().coerceAtLeast(2)

    /**
     * The dot for a picture `shown` pixels across: the dither's own, but never so big that fewer than 64 fit across
     * (2026-12-09: a playlist's small tile had about 30, too few to know a cover by).
     */
    fun cellFor(shown: Float, density: Float): Int = minOf(cell(density), (shown / 64).roundToInt()).coerceAtLeast(2)

    /** How many dots cover `shown` pixels, whole-pixel dots (the last cut by the edge). */
    fun dots(shown: Float, density: Float): Int = kotlin.math.ceil(shown / cellFor(shown, density)).toInt().coerceIn(24, 400)

    /** `calm`: how far down (0 to 1) the dots looks keep their dots smaller, so words over the top read (behind the player). */
    fun draw(art: Bitmap, look: Look, accent: Color, shown: Float, density: Float, calm: Float = 0f): Bitmap? = if (look == Look.PLAIN) null else try {
        val src = if (art.config == Bitmap.Config.HARDWARE) art.copy(Bitmap.Config.ARGB_8888, false) else art
        when (look) {
            // a lens's blur (the covers' and artist pages' too, 2026-11-11: one blur), its film grain drawn over it in the player
            Look.BLUR -> Grain.lens(src)
            Look.PIXELS -> pixels(src, (shown / (18 * density)).roundToInt().coerceIn(4, 80))
            Look.DITHER -> dither(src, dots(shown, density), accent.toArgb())
            Look.XRAY -> xray(src, accent.toArgb())
            Look.DOTS -> halftone(src, (shown / (7 * density)).roundToInt().coerceIn(12, 90), calm)
            Look.SOFTDOTS -> halftone(Grain.lens(src), (shown / (7 * density)).roundToInt().coerceIn(12, 90), calm, soft = true)
            Look.AS_IS -> src
            Look.PLAIN -> null
        }
    } catch (e: Exception) { null }

    /**
     * The cover developing in the dither, as a print does in its tray: `frames` steps from black to
     * the whole of it, the brightest dots first (shown one after another as it arrives).
     */
    fun develop(art: Bitmap, accent: Color, shown: Float, density: Float, frames: Int = 12, print: Print = Print.DITHER): List<Bitmap>? = try {
        val src = if (art.config == Bitmap.Config.HARDWARE) art.copy(Bitmap.Config.ARGB_8888, false) else art
        val dots = dots(shown, density)
        if (print == Print.DITHER) (1..frames).map { dither(src, dots, accent.toArgb(), it.toFloat() / frames) }
        else {
            // tiles (Prints in core) from the cover drawn a pixel a dot (grain is drawn apart: Grainy)
            val px = IntArray(dots * dots)
            Bitmap.createScaledBitmap(src, dots, dots, true).getPixels(px, 0, dots, 0, 0, dots, dots)
            Prints.tiles(px, dots, frames).map { Bitmap.createBitmap(it, dots, dots, Bitmap.Config.ARGB_8888) }
        }
    } catch (e: Exception) { null }

    /**
     * The dots: `n` cells a side, each a round dot in its cell's own colour (a dark one lifted a little), as wide as the
     * cell is light, on black; 12 px a cell, drawn up smoothly.
     */
    private fun halftone(src: Bitmap, n: Int, calm: Float = 0f, soft: Boolean = false): Bitmap {
        val small = Bitmap.createScaledBitmap(src, n, n, true)
        val c = 12
        val out = Bitmap.createBitmap(n * c, n * c, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(out)
        canvas.drawColor(0xFF000000.toInt())
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        // soft dots: each dot's edge blurred, so they bleed into each other a little (2026-11-25, Bronson)
        if (soft) paint.maskFilter = android.graphics.BlurMaskFilter(c * .3f, android.graphics.BlurMaskFilter.Blur.NORMAL)
        for (y in 0 until n) for (x in 0 until n) {
            val p = small.getPixel(x, y)
            val r = p shr 16 and 255; val g = p shr 8 and 255; val b = p and 255
            val l = (r * 299 + g * 587 + b * 114) / 255_000f
            val k = if (l < .35f) 1.35f else 1f
            paint.color = (255 shl 24) or ((r * k).toInt().coerceAtMost(255) shl 16) or ((g * k).toInt().coerceAtMost(255) shl 8) or (b * k).toInt().coerceAtMost(255)
            // calmer up top: smaller to half at the very top, over the first `calm` of it
            val top = if (calm > 0f) { val f = ((y + .5f) / n / calm).coerceIn(0f, 1f); .5f + .5f * f * f * (3 - 2 * f) } else 1f
            canvas.drawCircle((x + .5f) * c, (y + .5f) * c, c * .48f * (.18f + .82f * kotlin.math.sqrt(l)) * top, paint)
        }
        return out
    }

    /** Shrunk to `n` px and box-blurred `passes` times each way (three: drawn back up, a colour field). */
    private fun soft(src: Bitmap, n: Int, r: Int, passes: Int = 3): Bitmap {
        val px = IntArray(n * n)
        Bitmap.createScaledBitmap(src, n, n, true).getPixels(px, 0, n, 0, 0, n, n)
        repeat(passes) { boxBlur(px, n, r, true); boxBlur(px, n, r, false) }
        return Bitmap.createBitmap(px, n, n, Bitmap.Config.ARGB_8888)
    }

    /** `cells` a side, each the average of its square, 16 px with a 1 px black gutter: shown unfiltered. */
    private fun pixels(src: Bitmap, cells: Int): Bitmap {
        val k = 4
        val m = cells * k
        val px = IntArray(m * m)
        Bitmap.createScaledBitmap(src, m, m, true).getPixels(px, 0, m, 0, 0, m, m)
        val c = 16
        val n = cells * c
        val out = IntArray(n * n)
        for (cy in 0 until cells) for (cx in 0 until cells) {
            var r = 0; var g = 0; var b = 0
            for (y in 0 until k) for (x in 0 until k) {
                val p = px[(cy * k + y) * m + cx * k + x]
                r += p shr 16 and 255; g += p shr 8 and 255; b += p and 255
            }
            val avg = (255 shl 24) or (r / (k * k) shl 16) or (g / (k * k) shl 8) or (b / (k * k))
            for (y in 1 until c) for (x in 1 until c) out[(cy * c + y) * n + cx * c + x] = avg
        }
        return Bitmap.createBitmap(out, n, n, Bitmap.Config.ARGB_8888)
    }

    /** An x-ray in the cover's colour (Xray, shared with the computer), at most 720 px a side. */
    private fun xray(src: Bitmap, colour: Int): Bitmap {
        val n = minOf(720, maxOf(src.width, src.height))
        val s = if (src.width == n && src.height == n) src else Bitmap.createScaledBitmap(src, n, n, true)
        val px = IntArray(n * n).also { s.getPixels(it, 0, n, 0, 0, n, n) }
        return Bitmap.createBitmap(Xray.of(px, colour), n, n, Bitmap.Config.ARGB_8888)
    }

    private val BAYER = intArrayOf(0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5)

    /** 1-bit, an ordered (Bayer 4 x 4) dither in the cover's colour on black; the cover's own range end to end (`gain` of it: less, darker). */
    private fun dither(src: Bitmap, dots: Int, colour: Int, gain: Float = 1f): Bitmap {
        val n = dots
        val px = IntArray(n * n)
        // softened less since 2026-11-11 (half the dots, blurred once; were a third, three times): faces and type come back
        Bitmap.createScaledBitmap(soft(src, (n / 2).coerceAtLeast(16), 1, passes = 1), n, n, true).getPixels(px, 0, n, 0, 0, n, n)
        val lum = FloatArray(n * n) { i -> val p = px[i]; (.3f * (p shr 16 and 255) + .59f * (p shr 8 and 255) + .11f * (p and 255)) / 255 }
        val lo = lum.min(); val span = (lum.max() - lo).coerceAtLeast(.01f)
        val on = (255 shl 24) or (colour and 0xFFFFFF)
        val out = IntArray(n * n)
        for (y in 0 until n) for (x in 0 until n) {
            val t = (BAYER[(y and 3) * 4 + (x and 3)] + .5f) / 16
            out[y * n + x] = if ((lum[y * n + x] - lo) / span * gain > t) on else 0xFF000000.toInt()
        }
        return Bitmap.createBitmap(out, n, n, Bitmap.Config.ARGB_8888)
    }
}

/** One box blur pass over an `n` x `n` image, `r` px each side, along rows (or columns), edges held. */
internal fun boxBlur(px: IntArray, n: Int, r: Int, rows: Boolean) {
    val out = IntArray(n)
    for (line in 0 until n) {
        fun at(i: Int) = px[if (rows) line * n + i.coerceIn(0, n - 1) else i.coerceIn(0, n - 1) * n + line]
        for (i in 0 until n) {
            var a = 0; var red = 0; var g = 0; var b = 0
            for (k in -r..r) {
                val c = at(i + k)
                a += c ushr 24; red += c shr 16 and 255; g += c shr 8 and 255; b += c and 255
            }
            val d = 2 * r + 1
            out[i] = (a / d shl 24) or (red / d shl 16) or (g / d shl 8) or (b / d)
        }
        for (i in 0 until n) px[if (rows) line * n + i else i * n + line] = out[i]
    }
}

/**
 * The giant names running across (the player's artist at its foot, ink weekly's, a long name on an artist's page):
 * moving, or still where they are (settings, the look; 2026-10-30). Kept beside the look's own choice.
 */
/** How mixes and lists are drawn from their covers (settings, the look, COVERS): the dither, tiles or grain. */
// as it is unless chosen otherwise (2026-12-04, the redesign: no effect till someone picks one; x-ray before)
object CoverPrint {
    private val _on = MutableStateFlow(Print.DITHER)
    val on: StateFlow<Print> = _on
    private fun prefs(c: Context) = c.getSharedPreferences("look", Context.MODE_PRIVATE)
    fun start(c: Context) { _on.value = Print.DITHER }   // one look for mixes and lists since 2026-12-09 (Bronson): the dither; no choosing
    fun set(c: Context, print: Print) { _on.value = print; prefs(c).edit().putString("print", print.name).apply() }
}

object Marquees {
    private val _on = MutableStateFlow(true)
    val on: StateFlow<Boolean> = _on
    private fun prefs(c: Context) = c.getSharedPreferences("look", Context.MODE_PRIVATE)
    fun start(c: Context) { _on.value = prefs(c).getBoolean("marquee", true); PlayerRoom.start(c) }
    fun set(c: Context, on: Boolean) { _on.value = on; prefs(c).edit().putBoolean("marquee", on).apply() }
}

/**
 * Room on the player (#11, 2026-11-24, a listener wanting more of it for the lyrics; settings, the look): the player over
 * the status and navigation bars (off at first; clear of the cutout still), the lyrics' size and the giant name's (as
 * they were at first: lyrics medium, the name large). Read with the marquee's choice (Marquees.start).
 */
object PlayerRoom {
    const val SMALL = "small"; const val MEDIUM = "medium"; const val LARGE = "large"
    val SIZES = listOf(SMALL, MEDIUM, LARGE)
    private val _full = MutableStateFlow(false)
    val full: StateFlow<Boolean> = _full
    private val _low = MutableStateFlow(true)
    /** The progress line and its times down in the bar with the controls, not on the cover's top edge (2026-12-03; the default since 2026-12-04). */
    val low: StateFlow<Boolean> = _low
    fun setLow(c: Context, on: Boolean) { _low.value = on; prefs(c).edit().putBoolean("line-low", on).apply() }
    private val _lyrics = MutableStateFlow(MEDIUM)
    val lyrics: StateFlow<String> = _lyrics
    private val _name = MutableStateFlow(MEDIUM)
    val name: StateFlow<String> = _name
    private fun prefs(c: Context) = c.getSharedPreferences("look", Context.MODE_PRIVATE)
    fun start(c: Context) {
        val p = prefs(c)
        _full.value = p.getBoolean("player-full", false)
        _low.value = p.getBoolean("line-low", true)
        _lyrics.value = p.getString("lyrics-size", null)?.takeIf { it in SIZES } ?: MEDIUM
        // medium unless chosen (large till 2026-12-18, Bronson: the card's edge cut its letters; large still there to choose)
        _name.value = p.getString("name-size", null)?.takeIf { it in SIZES } ?: MEDIUM
    }
    fun setFull(c: Context, on: Boolean) { _full.value = on; prefs(c).edit().putBoolean("player-full", on).apply() }
    fun setLyrics(c: Context, size: String) { _lyrics.value = size; prefs(c).edit().putString("lyrics-size", size).apply() }
    fun setName(c: Context, size: String) { _name.value = size; prefs(c).edit().putString("name-size", size).apply() }
    /** The lyrics' sizes over the first (medium). */
    fun lyricsScale(size: String) = when (size) { SMALL -> .8f; LARGE -> 1.25f; else -> 1f }
    /** The giant name's sizes over the first (large). */
    fun nameScale(size: String) = when (size) { SMALL -> .5f; MEDIUM -> .75f; else -> 1f }
}

/**
 * Covers beside a list's songs (playlists, loved, kept, YouTube's lists): a word on each list's page, one choice for
 * them all (a Reddit tester's ask, 2026-10-30). Off at first: a list is words.
 */
/**
 * The lists tab as words in a list, or as a grid of tiles with each list's art (2026-10-30); or the list with each
 * one's art small at its left, `covers` (#41: a list found at a glance, by its picture, as a song's row has its cover).
 */
object ListsGrid {
    private val _on = MutableStateFlow(false)
    val on: StateFlow<Boolean> = _on
    private val _covers = MutableStateFlow(false)
    val covers: StateFlow<Boolean> = _covers
    private fun prefs(c: Context) = c.getSharedPreferences("look", Context.MODE_PRIVATE)
    fun start(c: Context) { prefs(c).let { _on.value = it.getBoolean("lists-grid", false); _covers.value = it.getBoolean("lists-covers", false) } }
    fun set(c: Context, on: Boolean) { _on.value = on; prefs(c).edit().putBoolean("lists-grid", on).apply() }
    /** 0 words, 1 words with covers, 2 the grid. */
    fun choose(c: Context, i: Int) {
        _on.value = i == 2; if (i != 2) _covers.value = i == 1
        prefs(c).edit().putBoolean("lists-grid", i == 2).putBoolean("lists-covers", _covers.value).apply()
    }
}

/** The artists tab as names in a list, or a grid of their faces (2026-11-16, Bronson: "on mobile in the artists tab can we have a grid view"). */
object ArtistsGrid {
    private val _on = MutableStateFlow(false)
    val on: StateFlow<Boolean> = _on
    private fun prefs(c: Context) = c.getSharedPreferences("look", Context.MODE_PRIVATE)
    fun start(c: Context) { _on.value = prefs(c).getBoolean("artists-grid", false) }
    fun set(c: Context, on: Boolean) { _on.value = on; prefs(c).edit().putBoolean("artists-grid", on).apply() }
}

object ListCovers {
    private val _on = MutableStateFlow(false)
    val on: StateFlow<Boolean> = _on
    private fun prefs(c: Context) = c.getSharedPreferences("look", Context.MODE_PRIVATE)
    fun start(c: Context) { _on.value = prefs(c).getBoolean("list-covers", false) }
    fun set(c: Context, on: Boolean) { _on.value = on; prefs(c).edit().putBoolean("list-covers", on).apply() }
}


/**
 * The white look (#10): off at first, black stays the default. Read before the first screen draws; a change starts the
 * screens over (the colors are read as they're drawn, and some are kept), the player process playing on.
 */
object Paper {
    private fun prefs(c: Context) = c.getSharedPreferences("look", Context.MODE_PRIVATE)
    fun start(c: Context) { Ink.paper = prefs(c).getBoolean("paper", false) }
    fun set(c: Context, on: Boolean) {
        if (on == Ink.paper) return
        prefs(c).edit().putBoolean("paper", on).commit()
        c.packageManager.getLaunchIntentForPackage(c.packageName)?.let { c.startActivity(it.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK)) }
        android.os.Process.killProcess(android.os.Process.myPid())
    }
}


/** The original look's square corners and flat surfaces (the look page's CORNERS): kept, read before anything draws, live. */
object Corners {
    private fun prefs(c: Context) = c.getSharedPreferences("look", Context.MODE_PRIVATE)
    fun start(c: Context) { Ink.square = prefs(c).getBoolean("square", false) }
    fun set(c: Context, on: Boolean) { Ink.square = on; prefs(c).edit().putBoolean("square", on).apply() }
}
