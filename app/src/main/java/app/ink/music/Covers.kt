package app.ink.music

import android.content.Context
import android.graphics.Bitmap
import android.util.LruCache
import android.util.Size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.ColorUtils
import androidx.palette.graphics.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A record's cover, made ready to draw, and its colour (the only colour on screen). */
class Cover(val image: ImageBitmap, val accent: Color)

/**
 * Covers from the files themselves (the picture a song carries, through the media index), one a
 * record, read and made ready off the main thread, the last few dozen kept.
 */
object Covers {
    private val kept = object : LruCache<Long, Cover>(48 * 1024 * 1024) {
        override fun sizeOf(key: Long, c: Cover) = c.image.width * c.image.height * 4
    }
    private val none = HashSet<Long>()   // records with no picture, so they aren't asked again

    fun kept(album: Long): Cover? = kept.get(album)

    suspend fun of(ctx: Context, song: Song, px: Int = 640): Cover? {
        kept.get(song.albumId)?.let { return it }
        if (song.albumId in none) return null
        return withContext(Dispatchers.IO) {
            val bmp = try { ctx.contentResolver.loadThumbnail(song.uri, Size(px, px), null) } catch (e: Exception) { null }
            if (bmp == null) { none += song.albumId; return@withContext null }
            bmp.prepareToDraw()
            Cover(bmp.asImageBitmap(), accentOf(bmp)).also { kept.put(song.albumId, it) }
        }
    }

    /** The cover's colour, as ink finds it: its vibrant swatch, kept light enough to read; a grey cover stays ink. */
    fun accentOf(bmp: Bitmap): Color {
        val p = Palette.from(bmp).maximumColorCount(16).generate()
        val sw = p.vibrantSwatch ?: p.lightVibrantSwatch ?: p.dominantSwatch ?: return Ink.ink
        val hsl = sw.hsl.copyOf()
        if (hsl[1] < .12f) return Ink.ink
        hsl[2] = hsl[2].coerceIn(.52f, .72f)
        return Color(ColorUtils.HSLToColor(hsl))
    }
}

/** A song's record's cover: the kept one at once, else read (null while reading, or none). */
@Composable
fun rememberCover(song: Song?): Cover? {
    val ctx = LocalContext.current
    return produceState(song?.let { Covers.kept(it.albumId) }, song?.albumId) {
        // a new record: its own cover (kept, or none while it's read), never the last one's
        value = song?.let { Covers.kept(it.albumId) }
        if (song != null && value == null) value = Covers.of(ctx, song)
    }.value
}
