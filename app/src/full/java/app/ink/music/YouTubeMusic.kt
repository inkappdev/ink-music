package app.ink.music

import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.Image
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.playlist.PlaylistInfo
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap

/**
 * YouTube Music, the full build only, through NewPipe's extractor (GPL-3.0): search songs and
 * records, open a record, and an audio stream for a song when it's played (streams expire, so
 * they're found as each one starts and kept a few hours). Songs are "y<videoId>", played from
 * "ytm://<videoId>", resolved by the player. Not affiliated with YouTube or Google.
 */
object YouTubeMusic {
    const val available = true
    private val yt get() = ServiceList.YouTube
    private val known = ConcurrentHashMap<String, Song>()
    private val streams = ConcurrentHashMap<String, Triple<String, String, Long>>()   // id -> url, mime, until
    @Volatile private var ready = false

    private fun init() {
        if (ready) return
        synchronized(this) { if (!ready) { NewPipe.init(Fetch, Localization("en", "US")); ready = true } }
    }

    /** Before any stream: YouTube's poToken minted on this phone (NewPipe's way: [PoTokens]). */
    fun attach(c: android.content.Context) {
        PoTokens.attach(c)
        org.schabi.newpipe.extractor.services.youtube.extractors.YoutubeStreamExtractor.setPoTokenProvider(PoTokens)
    }

    /** A YouTube song seen this run (a search, a record), for the queue and the player. */
    fun known(id: String): Song? = known[id]
    fun remember(s: Song) { known[s.id] = s }

    suspend fun search(q: String): TubeFound = withContext(Dispatchers.IO) {
        init()
        val f = yt.searchQHFactory
        val songs = runCatching {
            SearchInfo.getInfo(yt, f.fromQuery(q, listOf(YoutubeSearchQueryHandlerFactory.MUSIC_SONGS), "")).relatedItems
                .filterIsInstance<StreamInfoItem>().map { song(it) }
        }.getOrDefault(emptyList())
        val albums = runCatching {
            SearchInfo.getInfo(yt, f.fromQuery(q, listOf(YoutubeSearchQueryHandlerFactory.MUSIC_ALBUMS), "")).relatedItems
                .filterIsInstance<PlaylistInfoItem>().map { TubeAlbum(it.url, it.name, it.uploaderName.orEmpty(), best(it.thumbnails)) }
        }.getOrDefault(emptyList())
        TubeFound(songs.take(20), albums.take(12))
    }

    /** A record's songs, in order. */
    suspend fun album(a: TubeAlbum): List<Song> = withContext(Dispatchers.IO) {
        init()
        val info = runCatching { PlaylistInfo.getInfo(yt, a.url) }.getOrNull() ?: return@withContext emptyList()
        val id = "ya" + (Regex("[?&]list=([^&]+)").find(a.url)?.groupValues?.get(1) ?: a.url.hashCode().toString())
        info.relatedItems.mapIndexed { i, it -> song(it, album = a.title, albumId = id, albumArtist = a.artist, track = i + 1, art = a.art) }
    }

    /**
     * A song's audio stream (blocking: the player's loader, or a speaker's thread): its link and
     * type. For a speaker the m4a (every speaker plays AAC), else the best there is.
     */
    fun stream(id: String, forSpeaker: Boolean): Pair<String, String>? {
        val key = id + if (forSpeaker) ":s" else ""
        streams[key]?.takeIf { it.third > System.currentTimeMillis() }?.let { return it.first to it.second }
        init()
        val info = runCatching { StreamInfo.getInfo(yt, "https://www.youtube.com/watch?v=" + id.removePrefix("y")) }.getOrNull() ?: return null
        val direct = info.audioStreams.filter { it.isUrl && it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP }
        val pick = (if (forSpeaker) direct.filter { it.format == MediaFormat.M4A }.ifEmpty { direct } else direct)
            .maxByOrNull { it.averageBitrate.takeIf { b -> b > 0 } ?: it.bitrate } ?: return null
        val mime = pick.format?.mimeType ?: "audio/mp4"
        streams[key] = Triple(pick.content, mime, System.currentTimeMillis() + 4 * 3_600_000L)
        return pick.content to mime
    }

    private fun song(
        it: StreamInfoItem, album: String = "", albumId: String? = null, albumArtist: String? = null, track: Int = 0, art: String? = null,
    ): Song {
        val vid = Regex("[?&]v=([^&]+)").find(it.url)?.groupValues?.get(1) ?: it.url.substringAfterLast('/')
        val artist = it.uploaderName.orEmpty().removeSuffix(" - Topic").ifEmpty { "unknown" }
        return Song(
            id = "y$vid", uri = Uri.parse("ytm://$vid"), title = it.name.orEmpty().ifEmpty { "untitled" }, artist = artist,
            album = album, albumId = albumId ?: "y$vid", albumArtist = albumArtist?.ifEmpty { null } ?: artist,
            duration = it.duration.coerceAtLeast(0) * 1000, disc = 1, track = track, year = 0,
            art = best(it.thumbnails) ?: art, format = "youtube",
        ).also(::remember)
    }

    /** The largest picture; YouTube Music's square ones asked for at 600 px. */
    private fun best(images: List<Image>?): String? =
        images.orEmpty().maxByOrNull { it.width * it.height }?.url?.replace(Regex("=w\\d+-h\\d+"), "=w600-h600")

    /** How NewPipe reaches YouTube: plain HTTP, as a desktop browser. */
    private object Fetch : Downloader() {
        private const val UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0"

        override fun execute(request: Request): Response {
            val c = URL(request.url()).openConnection() as HttpURLConnection
            c.requestMethod = request.httpMethod()
            c.connectTimeout = 15_000; c.readTimeout = 20_000
            c.setRequestProperty("User-Agent", UA)
            request.headers().forEach { (k, vs) -> vs.forEachIndexed { i, v -> if (i == 0) c.setRequestProperty(k, v) else c.addRequestProperty(k, v) } }
            request.dataToSend()?.let { data -> c.doOutput = true; c.outputStream.use { it.write(data) } }
            try {
                val code = c.responseCode
                if (code == 429) throw ReCaptchaException("rate limited", request.url())
                val body = (if (code >= 400) c.errorStream else c.inputStream)?.bufferedReader()?.use { it.readText() }
                return Response(code, c.responseMessage, c.headerFields.filterKeys { it != null }, body, c.url.toString())
            } finally { c.disconnect() }
        }
    }
}
