package app.ink.music

import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.withPermit
import org.jaudiotagger.audio.AudioFileIO
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Surface
import java.io.File

/** A record's cover, made ready to draw, and its colour (the only colour on screen). */
class Cover(val image: ImageBitmap, val accent: Color)

/**
 * Covers, one a record: the picture in the file's tags, else one beside it in its folder
 * (cover.jpg, folder.jpg...). Read and scaled off the main thread, the last few dozen kept.
 */
object Covers {
    // 128 MB of covers as drawn (~200 grid tiles, or ~20 of the player's), outside Java's heap; 256 till 2026-11-10's
    // memory pass (a Reddit report: near 1 GB). One gone is read again from the disk
    private val kept = Lru<String, Cover>(128 * 1024 * 1024) { it.image.width * it.image.height * 4 }
    private val none = java.util.Collections.synchronizedSet(HashSet<String>())   // records with no picture, not asked again
    private val missed = java.util.concurrent.ConcurrentHashMap<String, Long>()   // the server couldn't say: when, asked again a minute on
    private val whole = java.util.Collections.synchronizedSet(HashSet<String>())  // records whose picture is smaller than asked: as big as it gets
    /** From this size up a YouTube song's cover is looked for on iTunes (what's playing: the now column's, the player's). */
    const val SHARP = 700
    private val beside = listOf("cover", "folder", "front", "album", "artwork")

    fun kept(album: String): Cover? = kept.get(album)
    /** Whether the server couldn't say for this record, so it's to be asked again. */
    fun waiting(album: String) = missed.containsKey(album)

    suspend fun of(song: Song, px: Int = 640): Cover? {
        // a YouTube song big (the player): the label's own art where Apple has it
        if (song.tube && px >= SHARP && !Local.on) sharp(song)?.let { return it }
        kept.get(song.albumId)?.takeIf { it.image.width >= px * 9 / 10 || song.albumId in whole }?.let { return it }
        if (song.albumId in none) return null
        missed[song.albumId]?.let { if (System.currentTimeMillis() - it < 60_000) return kept.get(song.albumId) }
        // the server's in turn, a few at a time, waited for in a way a tile scrolled away can leave: what's on screen
        // isn't stuck behind every record scrolled past (the server turns a crowd away: Server.cover)
        if (song.server && song.art != null && !onDisk(song.art, px)) return asking.withPermit { fetchOf(song, px) }
        return fetchOf(song, px)
    }

    private val asking = kotlinx.coroutines.sync.Semaphore(4)

    /**
     * Every record's cover fetched ahead, at the grids' size, onto the disk (2026-11-08, "anyway to make albums load in
     * quicker?"): the first look at a record waited on the server or YouTube, scroll by scroll. Once the library's in, each
     * record not on the disk yet is fetched, two at a time, a moment apart, so the albums open from the disk. Only what's
     * missing, so after the first time it's quick; a server turning it away, left for the next start.
     */
    fun warm() {
        Thread({
            runCatching {
                // the library read first (and the server's synced: its songs come in a moment after)
                Thread.sleep(20_000)
                val records = Library.albums.value.mapNotNull { it.songs.firstOrNull() }
                    .filter { it.art != null && (it.server || it.tube) && !onDisk(it.art, GRID) }
                if (records.isEmpty()) return@runCatching
                Log.d("covers: fetching ${records.size} ahead")
                val pool = java.util.concurrent.Executors.newFixedThreadPool(2) { r -> Thread(r, "covers-ahead").apply { isDaemon = true; priority = Thread.MIN_PRIORITY } }
                records.forEach { song ->
                    pool.execute {
                        runCatching {
                            val art = song.art ?: return@runCatching
                            if (onDisk(art, GRID)) return@runCatching
                            (if (song.server) Server.cover(art, GRID) else fetch(art, GRID))?.let { toDisk(art, GRID, it) }
                            Thread.sleep(150)
                        }
                    }
                }
                pool.shutdown()
            }
        }, "covers-warm").apply { isDaemon = true; priority = Thread.MIN_PRIORITY; start() }
    }
    /**
     * The songs either side of the one playing, their covers read into memory as each song starts, at the player's size
     * and the bar's: a song change finds its cover there and shows it at once (2026-11-09: on a Mac the name cover showed
     * a moment as the next song began, its cover read only then). A YouTube song twice: the player's is Apple's studio
     * art, kept apart from the rest.
     */
    fun ahead() {
        val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.IO)
        scope.launch {
            kotlinx.coroutines.flow.combine(Player.now, Player.queue) { n, q -> n?.index?.let { i -> listOfNotNull(q.getOrNull(i + 1), q.getOrNull(i - 1)) } ?: emptyList() }
                .distinctUntilChanged { a, b -> a.map { it.albumId } == b.map { it.albumId } }
                .collectLatest { near ->
                    near.filter { !it.station }.forEach { s ->
                        runCatching { of(s, 1200); if (s.tube) of(s, 640) }
                    }
                }
        }
    }

    /** The size the grids ask for (an album's tile, CoverOf's px there). */
    const val GRID = 400

    private suspend fun fetchOf(given: Song, px: Int): Cover? {
        return withContext(Dispatchers.IO) {
            // a YouTube song with only its video's picture: the studio art of its record, where the catalogs have it
            val song = studio(given)
            val t0 = System.nanoTime()
            val disk = song.art != null && (song.server || song.tube || song.episode) && onDisk(song.art, px)
            // its own (the server's, YouTube's, the feed's, the file's); else the catalogs by its record's name, for every
            // song, not only a file's; else a YouTube song's own video picture, which there always is. A cover always
            // comes (2026-11-10, Bronson: "i always want art to load": songs from your history no longer in the
            // library came back with no link, and a YouTube one was given up on at once)
            val bytes = try { remote(song, px) } catch (e: Server.Busy) {
                missed[song.albumId] = System.currentTimeMillis(); return@withContext kept.get(song.albumId)
            } ?: (if (song.server || song.tube || song.episode) null else picture(File(song.path)))
                // (an artist's face or photo, a song only in shape, is never looked for so)
                // local files only: no catalogs asked, no YouTube pictures (Local)
                // a file of yours with no art of its own and no record named: left as it is, ink's sleeve, never a
                // cover found by its title (2026-11-12, a tester: "if it contains nothing, leave it as it is")
                ?: (if (song.station || song.episode || face(song) || Local.on || (song.path.isNotEmpty() && !song.server && !song.tube && song.album.isBlank())) null
                    else found(song, px))
                ?: (if (song.tube && !face(song) && !Local.on) frame(song, px) else null)
            val t1 = System.nanoTime()
            missed -= song.albumId
            val img = bytes?.let { runCatching { Image.makeFromEncoded(it) }.getOrNull() }
            // how long a cover took, and where it came from (as the phone logs its own: ink-covers)
            if (Log.on) Log.d("covers: ${song.album.take(24)} px $px ${if (disk) "disk" else if (song.server) "server" else if (song.tube) "youtube" else "file"} " +
                "${(t1 - t0) / 1_000_000} ms read, ${bytes?.size ?: 0} bytes, ${img?.width ?: 0} px")
            if (img == null) {
                kept.get(song.albumId)?.let { return@withContext it }
                // a picture there is a link to that didn't come (a timeout, a crowd of them at once): asked again a minute
                // on, as a busy server's is (marked as having none, a lot of Linux's records stayed blank till a restart,
                // 2026-11-08); none only where there's nothing to ask
                // and so is one only looked for in the catalogs (offline, or turned away): a song no file holds
                if (song.server || song.tube || song.episode || song.path.isEmpty())
                    missed[song.albumId] = System.currentTimeMillis()
                else none += song.albumId
                return@withContext null
            }
            val sq = square(img, px)
            if (sq.width < px * 9 / 10) whole += song.albumId
            Cover(sq.toComposeImageBitmap(), accentOf(sq)).also {
                kept.put(song.albumId, it)
                if (Log.on) Log.d("covers: ${song.album.take(24)} ready ${(System.nanoTime() - t0) / 1_000_000} ms")
            }
        }
    }

    /**
     * A YouTube song that comes with only its video's frame (a music video's, a mix's or radio's songs) as the record it's
     * on would look: its studio cover found by the song's name (iTunes, then Deezer), the link kept; none found, the frame
     * as before (the phone's since 2026-11-23, a Reddit ask: "YT videos covers ... appear as thumbnail of the videos").
     */
    private fun studio(song: Song): Song {
        val art = song.art ?: return song
        if (!song.tube || face(song) || Local.on || !Regex("""^https?://i\d?\.ytimg\.com/vi(?:_webp)?/""").containsMatchIn(art)) return song
        val found = runCatching { FoundCovers.song(File(Home.cache, "covers"), song.title, song.artist) }.getOrNull()
        return if (found != null) song.copy(art = found) else song
    }

    /**
     * A YouTube song's cover as its label made it: YouTube's are often 226 px, or a video's frame; Apple's iTunes
     * search (no key) has the studio art at 3000 px. Matched by artist and title, only for the player's big cover
     * (a list keeps YouTube's own, so a live version never shows the studio record's art). Kept on disk, a miss too.
     */
    private suspend fun sharp(song: Song): Cover? {
        val key = "sharp:" + song.id
        kept.get(key)?.let { return it }
        if (key in none) return null
        return withContext(Dispatchers.IO) {
            val link = File(File(Home.cache, "covers"), "itunes-" + song.id.removePrefix("y"))
            val url = if (link.exists()) link.readText().ifEmpty { null } else itunes(song).also { u ->
                runCatching { link.parentFile.mkdirs(); link.writeText(u.orEmpty()) }
            }
            val bytes = url?.let { fromDisk(it, 0) ?: fetch(it, 0)?.also { b -> toDisk(it, 0, b) } }
            val img = bytes?.let { runCatching { Image.makeFromEncoded(it) }.getOrNull() } ?: run { none += key; return@withContext null }
            val sq = square(img, minOf(img.width, 1600))
            Cover(sq.toComposeImageBitmap(), accentOf(sq)).also { kept.put(key, it) }
        }
    }

    /**
     * A link anyone can open to the song's cover, for Discord's card (blocking): YouTube's and a podcast's own, else
     * iTunes' (kept as the sharp covers' are); a file's or the server's have none out there unless iTunes knows it.
     */
    fun link(song: Song, px: Int = 512): String? {
        if ((song.tube || song.episode) && song.art?.startsWith("http") == true) return song.art
        if (song.station) return null
        val link = File(File(Home.cache, "covers"), "itunes-" + song.id.removePrefix("y"))
        val url = if (link.exists()) link.readText().ifEmpty { null } else itunes(song).also { u ->
            runCatching { link.parentFile.mkdirs(); link.writeText(u.orEmpty()) }
        }
        return url?.replace("/3000x3000bb.", "/${px}x${px}bb.")
    }

    /** The song on Apple's iTunes search: its art's link at the largest it's kept, or null for no match. */
    private fun itunes(song: Song): String? = runCatching {
        fun plain(s: String) = s.lowercase().replace(Regex("""\s*[(\[].*?[)\]]"""), "").filter { it.isLetterOrDigit() }
        val artist = song.artist.substringBefore(", ")
        val term = java.net.URLEncoder.encode("$artist ${song.title}", "UTF-8")
        val c = java.net.URL("https://itunes.apple.com/search?term=$term&entity=song&limit=8").openConnection() as java.net.HttpURLConnection
        c.connectTimeout = 5_000; c.readTimeout = 8_000
        val text = try { if (c.responseCode == 200) c.inputStream.bufferedReader().readText() else return null } finally { c.disconnect() }
        val results = org.json.JSONObject(text).optJSONArray("results") ?: return null
        // the same artist and the same song (versions in brackets aside: a remix's art isn't the record's)
        (0 until results.length()).map { results.getJSONObject(it) }.firstOrNull { r ->
            plain(r.optString("artistName")).let { a -> a.isNotEmpty() && (a.contains(plain(artist)) || plain(artist).contains(a)) } &&
                plain(r.optString("trackName")) == plain(song.title)
        }?.optString("artworkUrl100")?.takeIf { it.isNotEmpty() }
            // the art at its largest: the size in its link asked as big as it goes
            ?.replace(Regex("""/\d+x\d+[a-z-]*\.(jpg|png)$"""), "/3000x3000bb.$1")
    }.getOrNull()

    /** A server's or YouTube's cover, from the computer if it's been fetched before. */
    private fun remote(song: Song, px: Int): ByteArray? {
        val art = song.art ?: return null
        // a station with its own picture (NTS's mixtapes) as YouTube's: a link
        if (!song.server && !song.tube && !song.episode && !(song.station && art.startsWith("http"))) return null
        // one kept from before this was told (a server's blue vinyl for no cover) isn't a cover: dropped and asked for no more
        fromDisk(art, px)?.let { if (song.server && Placeholder.isIt(it)) return null else return it }
        // no signal (#19, the phone's: kept songs with name covers away from the server): the same picture kept at another size
        val got = try { (if (song.server) Server.cover(art, px) else fetch(art, px))?.takeUnless { song.server && Placeholder.isIt(it) }?.also { toDisk(art, px, it) } }
            catch (e: Server.Busy) { anyOnDisk(art, px) ?: throw e }
        return got ?: anyOnDisk(art, px)
    }

    /** A picture kept at any of the sizes the pages ask for, nearest to `px` first. */
    private fun anyOnDisk(art: String, px: Int): ByteArray? =
        (listOf(640, 800, 480, 400, 600, 1200, 320, 300, 720, 240, 200, 160) - px).sortedBy { kotlin.math.abs(it - px) }.firstNotNullOfOrNull { fromDisk(art, it) }

    /**
     * A picture at a link (YouTube Music's covers), about `px` across. Its square art is asked for at that size
     * (Google's image server makes any size); a video's frame at its largest, its middle cut square later.
     */
    private fun fetch(url: String, px: Int): ByteArray? {
        val tries = Regex("""^https?://i\d?\.ytimg\.com/vi(?:_webp)?/([^/]+)/""").find(url)?.let {
            val id = it.groupValues[1]
            listOf("https://i.ytimg.com/vi/$id/maxresdefault.jpg", "https://i.ytimg.com/vi/$id/hq720.jpg", url)
        } ?: if ("googleusercontent.com" in url && Regex("=w\\d+-h\\d+").containsMatchIn(url))
            listOf(url.replace(Regex("=w\\d+-h\\d+"), "=w$px-h$px"), url) else listOf(url)
        for (u in tries) runCatching {
            val c = java.net.URL(u).openConnection() as java.net.HttpURLConnection
            c.connectTimeout = 10_000; c.readTimeout = 15_000
            try { if (c.responseCode == 200) return c.inputStream.use { it.readBytes() } } finally { c.disconnect() }
        }
        return null
    }

    /**
     * A record with no picture of its own (none in its tags or folder, or no link to one): found by name in the
     * catalogs; a song with no record named, by its own name.
     */
    private fun found(song: Song, px: Int): ByteArray? {
        // a file that names no one: nothing to look for by (a title alone found someone else's cover), ink's sleeve
        if (song.artist.isBlank() || song.artist == "unknown") return null
        val record = song.album.ifBlank { song.title }
        val whose = song.albumArtist.ifBlank { song.artist }.substringBefore(", ")
        val url = FoundCovers.link(File(Home.cache, "covers"), record, whose) { a, by ->
            // none in the catalogs: YouTube Music's record of that name
            kotlinx.coroutines.runBlocking { YouTube.search("$by $a")?.let { (_, records) -> records.firstOrNull { Pipe.same(it.title, it.artist, a, by) }?.art } }
        } ?: return null
        return fromDisk(url, px) ?: fetch(url, px)?.also { toDisk(url, px, it) }
    }

    /** A YouTube song's own video picture (its largest, its middle cut square later): there's one for every video. */
    private fun face(song: Song) = song.id.startsWith("yface:") || song.id.startsWith("yphoto:")

    private fun frame(song: Song, px: Int): ByteArray? {
        val url = "https://i.ytimg.com/vi/${song.id.removePrefix("y")}/hqdefault.jpg"
        return fromDisk(url, px) ?: fetch(url, px)?.also { toDisk(url, px, it) }
    }

    // the server's and YouTube's covers kept on the computer too, so the next start has them at once
    private fun diskFile(art: String, px: Int): File {
        val key = java.security.MessageDigest.getInstance("SHA-1").digest("$art|$px".toByteArray()).joinToString("") { "%02x".format(it) }
        return File(File(Home.cache, "covers"), key)
    }
    private fun onDisk(art: String, px: Int) = diskFile(art, px).exists()
    // read, its date touched: what's still looked at is never what's cleaned away ([cleanUp])
    private fun fromDisk(art: String, px: Int): ByteArray? = diskFile(art, px).takeIf { it.exists() }?.also { it.setLastModified(System.currentTimeMillis()) }?.readBytes()
    // made smaller and written behind, the cover shown meanwhile (2026-11-17: the WebP made first held each new cover back)
    private val writing = java.util.concurrent.Executors.newSingleThreadExecutor { Thread(it, "covers-write").apply { isDaemon = true; priority = Thread.MIN_PRIORITY } }
    private fun toDisk(art: String, px: Int, bytes: ByteArray) {
        writing.execute {
            runCatching {
                val f = diskFile(art, px)
                f.parentFile.mkdirs()
                val tmp = File(f.path + ".part")
                tmp.writeBytes(smaller(bytes, px))
                Keep.replace(tmp, f)
            }
        }
    }

    /**
     * A cover kept no bigger than it's shown (1600 px at the most, Apple's are 3000) and as WebP (2026-11-12, a tester: 4 MB
     * covers of 3000 x 3000 in the folder); one already small and light kept as it came.
     */
    private fun smaller(bytes: ByteArray, px: Int): ByteArray = runCatching {
        val most = if (px <= 0) 1600 else maxOf(px, 300).coerceAtMost(1600)
        val img = Image.makeFromEncoded(bytes)
        if (img.width <= most && bytes.size < 400_000) return bytes
        val w = minOf(img.width, most); val h = (img.height.toLong() * w / img.width).toInt().coerceAtLeast(1)
        val surface = org.jetbrains.skia.Surface.makeRasterN32Premul(w, h)
        surface.canvas.drawImageRect(img, org.jetbrains.skia.Rect.makeWH(img.width.toFloat(), img.height.toFloat()), org.jetbrains.skia.Rect.makeWH(w.toFloat(), h.toFloat()),
            org.jetbrains.skia.SamplingMode.MITCHELL, null, true)
        surface.makeImageSnapshot().encodeToData(org.jetbrains.skia.EncodedImageFormat.WEBP, 86)?.bytes ?: bytes
    }.getOrDefault(bytes)

    private val folder get() = File(Home.cache, "covers")

    /** How much room the kept covers take, in bytes. */
    fun room(): Long = folder.listFiles()?.sumOf { it.length() } ?: 0L

    /** Covers not looked at for a month let go (they come again if they're wanted); how much room it gave back. */
    fun cleanUp(days: Int = 30): Long {
        val before = System.currentTimeMillis() - days * 86_400_000L
        var freed = 0L
        folder.listFiles()?.filter { it.isFile && it.lastModified() < before && !it.name.startsWith("itunes-") && !it.name.startsWith("found-") }
            ?.forEach { val n = it.length(); if (it.delete()) freed += n }
        return freed
    }

    /** At the start, quietly: the covers cleaned up when they've grown past 400 MB. */
    fun tidy() = Thread({ runCatching { Thread.sleep(60_000); if (room() > 400L * 1_048_576) cleanUp() } }, "covers-tidy").apply { isDaemon = true; start() }

    /** A file's record's cover as a 600 px JPEG, for a speaker's screen (blocking); null with none. */
    fun jpeg(song: Song): ByteArray? {
        val img = picture(File(song.path))?.let { runCatching { Image.makeFromEncoded(it) }.getOrNull() } ?: return null
        return square(img, 600).encodeToData(org.jetbrains.skia.EncodedImageFormat.JPEG, 88)?.bytes
    }

    /** A record's colour from a small copy of its cover (the color order; blocking); null with no cover. */
    fun accentOf(song: Song): Color? {
        kept.get(song.albumId)?.let { return it.accent }
        val bytes = runCatching { remote(song, 64) }.getOrNull() ?: if (song.server || song.tube || song.episode) null else picture(File(song.path))
        val img = bytes?.let { runCatching { Image.makeFromEncoded(it) }.getOrNull() } ?: return null
        return accentOf(square(img, 64))
    }

    private fun picture(f: File): ByteArray? =
        runCatching { AudioFileIO.read(f).tag?.firstArtwork?.binaryData }.getOrNull() ?: Tags.read(f)?.picture
            ?: f.parentFile?.listFiles()?.filter { it.extension.lowercase() in setOf("jpg", "jpeg", "png") }
                ?.minByOrNull { p -> beside.indexOf(p.nameWithoutExtension.lowercase()).let { if (it < 0) 99 else it } }
                ?.readBytes()

    /** Its centre square, no bigger than `px`. */
    private fun square(img: Image, px: Int): Image {
        val side = minOf(img.width, img.height)
        val out = minOf(side, px)
        val s = Surface.makeRasterN32Premul(out, out)
        val from = Rect.makeXYWH((img.width - side) / 2f, (img.height - side) / 2f, side.toFloat(), side.toFloat())
        s.canvas.drawImageRect(img, from, Rect.makeWH(out.toFloat(), out.toFloat()), SamplingMode.CATMULL_ROM, Paint(), true)
        return s.makeImageSnapshot()
    }

    /**
     * The cover's colour, as ink finds it (the phone uses Palette's vibrant swatch): the most of a
     * lively hue, kept light enough to read; a grey cover stays ink.
     */
    fun accentOf(img: Image): Color {
        val n = 48
        val small = Bitmap().apply { allocPixels(ImageInfo(n, n, ColorType.RGBA_8888, ColorAlphaType.UNPREMUL)) }
        val s = Surface.makeRaster(small.imageInfo)
        s.canvas.drawImageRect(img, Rect.makeWH(n.toFloat(), n.toFloat()))
        s.readPixels(small, 0, 0)
        val px = small.readPixels() ?: return Ink.ink
        // twelve hues, each weighed by how lively its pixels are
        val weight = FloatArray(12); val sumH = FloatArray(12); val sumS = FloatArray(12); val sumL = FloatArray(12)
        for (i in 0 until n * n) {
            val r = (px[i * 4].toInt() and 255) / 255f; val g = (px[i * 4 + 1].toInt() and 255) / 255f; val b = (px[i * 4 + 2].toInt() and 255) / 255f
            val (h, sat, l) = hsl(r, g, b)
            if (sat < .25f || l < .15f || l > .88f) continue
            val k = ((h / 30f).toInt()).coerceIn(0, 11)
            val w = sat * (1f - kotlin.math.abs(l - .5f))
            weight[k] += w; sumH[k] += h * w; sumS[k] += sat * w; sumL[k] += l * w
        }
        val k = weight.indices.maxBy { weight[it] }
        if (weight[k] < n * n * .02f) return Ink.ink
        val sat = sumS[k] / weight[k]
        if (sat < .12f) return Ink.ink
        return Color.hsl(sumH[k] / weight[k], sat.coerceIn(0f, 1f), (sumL[k] / weight[k]).coerceIn(.52f, .72f))
    }

    private fun hsl(r: Float, g: Float, b: Float): Triple<Float, Float, Float> {
        val max = maxOf(r, g, b); val min = minOf(r, g, b); val l = (max + min) / 2
        if (max == min) return Triple(0f, 0f, l)
        val d = max - min
        val s = if (l > .5f) d / (2 - max - min) else d / (max + min)
        val h = when (max) { r -> (g - b) / d + (if (g < b) 6 else 0); g -> (b - r) / d + 2; else -> (r - g) / d + 4 } * 60
        return Triple(h, s, l)
    }
}

/** A song's record's cover, about `px` across: the kept one at once, else read (null while reading, or none). */
@Composable
fun rememberCover(song: Song?, px: Int = 640): Cover? =
    produceState(song?.let { Covers.kept(it.albumId) }, song?.albumId, px) {
        value = song?.let { Covers.kept(it.albumId) }
        // the server busy or away: asked again each minute while it's on screen
        while (song != null && (value?.image?.width ?: 0) < px * 9 / 10) {
            value = Covers.of(song, px) ?: value
            if (!Covers.waiting(song.albumId)) break
            kotlinx.coroutines.delay(61_000)
        }
    }.value
