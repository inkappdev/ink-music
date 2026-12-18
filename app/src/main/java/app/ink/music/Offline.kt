package app.ink.music

import kotlinx.coroutines.launch

import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONObject
import java.io.File

/**
 * Your server's songs kept on the phone, and YouTube Music's (the full build: 2026-10-29; its stream found first, the
 * plain one a speaker gets, its name and cover kept beside it as "<id>.json"), to
 * play with no signal (a flight, the car, the country): fetched by
 * Android's own download manager (it carries on with the app closed and through a bad signal, and shows itself in
 * the notifications) into ink music's own folder, out of the library's sight (so they're not listed twice). The
 * original file (lossless, if it is), or MP3 320 to keep it small (settings). The player plays the kept file in
 * the stream's place whenever there is one. A song as it's fetched is "<id>.dl", renamed "<id>" once whole.
 */
object Offline {
    private val _kept = MutableStateFlow<Set<String>>(emptySet())
    /** The songs kept, by id ("n..."). */
    val kept: StateFlow<Set<String>> = _kept
    private val _keeping = MutableStateFlow<Map<String, Long>>(emptyMap())
    /** The songs being fetched: their ids, and the download manager's for each. */
    val keeping: StateFlow<Map<String, Long>> = _keeping

    private fun dir(c: Context) = File(c.getExternalFilesDir(null) ?: c.filesDir, "offline")
    private fun pending(c: Context) = File(c.filesDir, "offline-pending.json")
    private fun small(c: Context) = File(c.filesDir, "offline-mp3")
    private val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO)

    /** Whether a song can be kept: your server's, or YouTube Music's (the full build). */
    fun keepable(s: Song) = s.server || (s.tube && YouTubeMusic.available) || s.episode

    /** A song's kept file, if it's whole (the player asks this as each server song starts: quick, no listing). */
    fun file(c: Context, id: String): File? = File(dir(c), id).takeIf { it.isFile && it.length() > 0 }

    /** Kept as MP3 320 (smaller), or the original. */
    fun mp3(c: Context) = small(c).exists()
    fun mp3(c: Context, on: Boolean) { if (on) runCatching { small(c).createNewFile() } else small(c).delete() }

    /** What's kept and what's being fetched, read from the folder and the download manager. */
    fun start(c: Context) {
        refresh(c)
        // the library read: a song kept twice made once (tidy)
        scope.launch { Library.songs.collect { if (it.isNotEmpty()) runCatching { tidy(c) } } }
    }

    /**
     * The songs (your server's, YouTube Music's) kept: each not kept or on its way asked for; a YouTube song's stream
     * found first. `auto`: kept because they're loved or played most ([KeepLoved], [KeepMost]); by hand, they're
     * yours to let go, not theirs.
     */
    fun keep(c: Context, songs0: List<Song>, auto: Boolean = false, ext: Boolean = true, once: Boolean = true) {
        // kept for you (loved, played most): a song once (LoveKeeping.key), your server's copy before YouTube's, none
        // where a copy of it is kept or on its way already (2026-12-18: songs heard from both, or liked on YouTube and
        // on the server, were kept two or three times)
        // (`once` false: tidy keeping the server's copy in place of one kept, whose key is taken by the copy it replaces)
        val songs = if (!auto || !once) songs0 else {
            val taken = HashSet(keptKeys(c))
            songs0.map { s -> if (s.tube) serverTwin(s) ?: s else s }
                .filter { s -> s.id in _kept.value || s.id in _keeping.value || taken.add(keyOf(s)) }
        }
        if (songs.isEmpty()) return
        if (!auto) songs.map { it.id }.let { KeepLoved.byHand(it); KeepMost.byHand(it) }
        // their covers kept too, so a kept song has its picture with no signal (#19)
        if (ext) scope.launch { songs.filter { it.art != null && (it.server || it.tube) }.forEach { Covers.keepOnDisk(c, it, 640) } }
        // an extension's first, when one's on and has it (the computer's, given its 30 s as a song asked ahead: a debrid one
        // fetches it as it's asked); not when kept smaller (an extension's is often lossless). The rest as before
        if (ext && !mp3(c) && Extensions.anyOn(c) && songs.any { it.server || it.tube }) {
            // each song its own ask (as the computer's): one that never answers holds up no other
            val (asked, rest) = songs.partition { (it.server || it.tube) && it.id !in _kept.value && it.id !in _keeping.value }
            asked.forEach { s -> scope.launch { if (!fromExtension(c, s)) keep(c, listOf(s), auto = true, ext = false) } }
            if (rest.isNotEmpty()) keep(c, rest, auto = true, ext = false)
            return
        }
        val tube = songs.filter { it.tube && YouTubeMusic.available && it.id !in _kept.value && it.id !in _keeping.value }
        if (tube.isNotEmpty()) scope.launch { keepTube(c, tube) }
        val dm = c.getSystemService(DownloadManager::class.java) ?: return
        val now = _keeping.value.toMutableMap()
        dir(c).mkdirs()
        for (s in songs) {
            if (!(s.server || s.episode) || s.id in _kept.value || s.id in now) continue
            // a podcast's episode: its file as the show gives it
            val url = if (s.episode) s.uri else Quality.server(s.uri, if (mp3(c)) Quality.HIGH else Quality.ORIGINAL)
            val r = DownloadManager.Request(url)
                .setTitle(s.title).setDescription("ink music · keeping it on the phone")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
                .setDestinationUri(Uri.fromFile(File(dir(c), "${s.id}.dl")))
            now[s.id] = runCatching { dm.enqueue(r) }.getOrNull() ?: continue
        }
        _keeping.value = now; save(c)
    }

    /** A song kept from an extension: true when one had it (copied, if it was fetched ahead already; else on its way). */
    private fun fromExtension(c: Context, s: Song): Boolean {
        val t = Extensions.Track(s.title, s.artist, s.album, s.duration, s.id.drop(1))
        val u = runCatching { Extensions.stream(c, s.uri.toString(), t, Quality.ORIGINAL, ahead = true) }.getOrNull() ?: return false
        dir(c).mkdirs()
        if (s.tube) describe(c, s)
        val part = File(dir(c), "${s.id}.dl")
        if (u.scheme == "file") return runCatching { File(u.path!!).copyTo(part, overwrite = true); part.renameTo(File(dir(c), s.id)) }.getOrDefault(false)
            .also { if (it) refresh(c) }
        val dm = c.getSystemService(DownloadManager::class.java) ?: return false
        val r = DownloadManager.Request(u).setTitle(s.title).setDescription("ink music · keeping it on the phone")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE).setDestinationUri(Uri.fromFile(part))
        val id = runCatching { dm.enqueue(r) }.getOrNull() ?: return false
        // several asked at once: each added without losing another's
        _keeping.update { it + (s.id to id) }; save(c)
        return true
    }

    /** A YouTube song's words kept beside it, so it's listed with no signal. */
    private fun describe(c: Context, s: Song) = runCatching {
        File(dir(c), "${s.id}.json").writeText(JSONObject().put("id", s.id).put("title", s.title).put("artist", s.artist).put("album", s.album)
            .put("albumId", s.albumId).put("albumArtist", s.albumArtist).put("duration", s.duration).put("art", s.art ?: "").toString())
    }

    // YouTube songs kept one lot at a time, under a lock of their own: finding each one's stream is a network call, and
    // under Offline's own (refresh's, which the main thread takes as a download finishes) a bulk keep of loves froze the
    // screen until every stream was found (2026-11-11, an ANR)
    private val tubeLock = Any()

    /** YouTube songs kept: each its stream found (the plain one, which the download manager can fetch as it is), its words beside it. */
    private fun keepTube(c: Context, songs: List<Song>) { synchronized(tubeLock) {
        val dm = c.getSystemService(DownloadManager::class.java) ?: return
        dir(c).mkdirs()
        for (s in songs) {
            if (s.id in _kept.value || s.id in _keeping.value) continue
            val url = runCatching { YouTubeMusic.stream(s.id, forSpeaker = true, small = mp3(c))?.first }.getOrNull() ?: continue
            describe(c, s)
            // the whole file asked for at once (its length is in the link): YouTube slows a plain long read to playing speed
            val whole = Regex("[?&]clen=(\\d+)").find(url)?.groupValues?.get(1)?.toLongOrNull()
                ?.takeIf { "range=" !in url }?.let { "$url&range=0-${it - 1}" } ?: url
            val r = DownloadManager.Request(Uri.parse(whole))
                .setTitle(s.title).setDescription("ink music · keeping it on the phone")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
                .setDestinationUri(Uri.fromFile(File(dir(c), "${s.id}.dl")))
            val id = runCatching { dm.enqueue(r) }.getOrNull() ?: continue
            _keeping.value = _keeping.value + (s.id to id); save(c)
        }
    } }

    /** A song's key, the same wherever it's from ([LoveKeeping.key]). */
    fun keyOf(s: Song) = LoveKeeping.key(s.title, s.artist)

    /** Your server's copy of a song, if the library has one. */
    fun serverTwin(s: Song): Song? { val k = keyOf(s); return Library.songs.value.firstOrNull { it.server && keyOf(it) == k } }

    /** A kept (or coming) song by its id: your server's from the library, YouTube's from its words kept beside it. */
    private fun songOf(id: String, tube: Map<String, Song>): Song? = Library.song(id) ?: tube[id] ?: YouTubeMusic.known(id)

    /** The keys of the songs kept and on their way. */
    private fun keptKeys(c: Context): Set<String> {
        val tube = tubeSongs(c).associateBy { it.id }
        return (_kept.value + _keeping.value.keys).mapNotNull { songOf(it, tube)?.let(::keyOf) }.toSet()
    }

    /**
     * The same song kept more than once, made once (2026-12-18): where your server's copy is kept, YouTube's go; where
     * it's on the server and not kept, the server's is kept in place of a copy kept for you (the YouTube one let go once
     * it's whole, on a later look); two of YouTube's (a single and the record's), the one kept by hand stays, else the
     * first. What kept each (a love, played most) is handed to the one that stays. Looked at as the library's read and
     * as a song's fetched.
     */
    @Synchronized fun tidy(c: Context) {
        if (Library.songs.value.isEmpty()) return
        val tube = tubeSongs(c).associateBy { it.id }
        val songs = _kept.value.mapNotNull { songOf(it, tube) }
        val coming = _keeping.value.keys.mapNotNull { songOf(it, tube) }.map(::keyOf).toSet()
        val go = ArrayList<String>(); val fetch = ArrayList<Song>()
        fun auto(id: String) = KeepLoved.holds(id) || KeepMost.holds(id)
        for ((k, same) in songs.groupBy(::keyOf)) {
            val copies = same.filter { it.tube }
            if (copies.isEmpty()) continue
            val server = same.firstOrNull { it.server }
            if (server != null) { copies.forEach { go += it.id; handOver(it.id, server.id) }; continue }
            if (k in coming) continue
            val twin = serverTwin(copies.first())
            if (twin != null) {
                // only what was kept for you; one kept by hand stays as it was chosen
                copies.filter { auto(it.id) }.takeIf { it.isNotEmpty() }?.let { mine -> fetch += twin; mine.forEach { handOver(it.id, twin.id) } }
                continue
            }
            if (copies.size < 2) continue
            val stays = copies.firstOrNull { !auto(it.id) } ?: copies.first()
            copies.filter { it.id != stays.id && auto(it.id) }.forEach { go += it.id; handOver(it.id, stays.id) }
        }
        if (go.isNotEmpty() || fetch.isNotEmpty()) android.util.Log.d("ink-offline", "tidy: ${go.size} doubles let go, ${fetch.size} kept from the server in their place")
        if (go.isNotEmpty()) remove(c, go)
        if (fetch.isNotEmpty()) keep(c, fetch.distinctBy { it.id }, auto = true, once = false)
    }

    /** What kept one copy (a love, played most) now keeps the copy that stays. */
    private fun handOver(from: String, to: String) { KeepLoved.handOver(from, to); KeepMost.handOver(from, to) }

    /** The YouTube songs kept, as songs to list and play (from their words kept beside them). */
    fun tubeSongs(c: Context): List<Song> = dir(c).listFiles()?.filter { it.name.endsWith(".json") }?.mapNotNull { f ->
        runCatching {
            val o = JSONObject(f.readText()); val id = o.getString("id")
            if (!File(dir(c), id).isFile) return@runCatching null
            YouTubeMusic.known(id) ?: Song(id = id, uri = Uri.parse("ytm://" + id.removePrefix("y")), title = o.optString("title"), artist = o.optString("artist"),
                album = o.optString("album"), albumId = o.optString("albumId").ifEmpty { id }, albumArtist = o.optString("albumArtist").ifEmpty { o.optString("artist") },
                duration = o.optLong("duration"), disc = 1, track = 0, year = 0, art = o.optString("art").ifEmpty { null }).also(YouTubeMusic::remember)
        }.getOrNull()
    }.orEmpty()

    /** These songs no longer kept (and any on their way called off). */
    fun remove(c: Context, songs: Collection<String>) {
        val dm = c.getSystemService(DownloadManager::class.java)
        val now = _keeping.value.toMutableMap()
        for (id in songs) {
            now.remove(id)?.let { runCatching { dm?.remove(it) } }
            File(dir(c), id).delete(); File(dir(c), "$id.dl").delete(); File(dir(c), "$id.json").delete()
        }
        _keeping.value = now; save(c)
        _kept.value = _kept.value - songs.toSet()
    }

    fun removeAll(c: Context) = remove(c, _kept.value + _keeping.value.keys)

    /** How far along these songs are, 0 to 1: the kept whole, the rest by the bytes come so far. */
    fun progress(c: Context, ids: List<String>): Float {
        if (ids.isEmpty()) return 1f
        val dm = c.getSystemService(DownloadManager::class.java) ?: return 0f
        val coming = _keeping.value.filterKeys { it in ids }
        val parts = HashMap<Long, Float>()
        if (coming.isNotEmpty()) runCatching {
            dm.query(DownloadManager.Query().setFilterById(*coming.values.toLongArray()))?.use { q ->
                val idCol = q.getColumnIndex(DownloadManager.COLUMN_ID)
                val so = q.getColumnIndex(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
                val all = q.getColumnIndex(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
                while (q.moveToNext()) {
                    val total = q.getLong(all)
                    parts[q.getLong(idCol)] = if (total > 0) (q.getLong(so).toFloat() / total).coerceIn(0f, 1f) else 0f
                }
            }
        }
        val done = ids.count { it in _kept.value }
        return (done + coming.values.sumOf { (parts[it] ?: 0f).toDouble() }.toFloat()) / ids.size
    }

    /** How much the kept songs take (bytes). */
    fun bytes(c: Context): Long = dir(c).listFiles()?.filter { !it.name.endsWith(".dl") && !it.name.endsWith(".json") }?.sumOf { it.length() } ?: 0L

    /** Downloads finished made songs (renamed whole), failed ones let go; the kept read from the folder. */
    @Synchronized fun refresh(c: Context) {
        if (_keeping.value.isEmpty()) _keeping.value = read(c)
        val dm = c.getSystemService(DownloadManager::class.java)
        val now = _keeping.value.toMutableMap()
        if (dm != null && now.isNotEmpty()) {
            dm.query(DownloadManager.Query().setFilterById(*now.values.toLongArray()))?.use { q ->
                val idCol = q.getColumnIndex(DownloadManager.COLUMN_ID)
                val statusCol = q.getColumnIndex(DownloadManager.COLUMN_STATUS)
                val seen = HashSet<Long>()
                while (q.moveToNext()) {
                    val dl = q.getLong(idCol); seen += dl
                    val song = now.entries.firstOrNull { it.value == dl }?.key ?: continue
                    when (q.getInt(statusCol)) {
                        DownloadManager.STATUS_SUCCESSFUL -> { File(dir(c), "$song.dl").renameTo(File(dir(c), song)); now.remove(song) }
                        DownloadManager.STATUS_FAILED -> { File(dir(c), "$song.dl").delete(); now.remove(song) }
                    }
                }
                now.entries.removeAll { it.value !in seen }   // cleared from the download manager: gone
            }
        }
        _keeping.value = now; save(c)
        _kept.value = dir(c).listFiles()?.filter { !it.name.endsWith(".dl") && !it.name.endsWith(".json") && it.length() > 0 }?.map { it.name }?.toSet().orEmpty()
    }

    private fun save(c: Context) = runCatching {
        pending(c).writeText(JSONObject(_keeping.value.mapValues { it.value }).toString())
    }

    private fun read(c: Context): Map<String, Long> = runCatching {
        val o = JSONObject(pending(c).readText())
        o.keys().asSequence().associateWith { o.getLong(it) }
    }.getOrDefault(emptyMap())

    /** A download finished (the app open or not): the kept read again, off the main thread (it may wait on a lock). */
    class Done : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            val done = goAsync()
            scope.launch { try { refresh(c); runCatching { tidy(c) } } finally { done.finish() } }
        }
    }
}

/**
 * One thread for work done in turn that, once shut down, lets a late task go rather than throw (2026-11-11: the player
 * stopping shut its workers, and a task still on its way crashed the player's process as it went, since 2026-11-09).
 * `background`: run at the background's priority.
 */
fun oneThread(name: String, background: Boolean = false): java.util.concurrent.ExecutorService =
    java.util.concurrent.ThreadPoolExecutor(1, 1, 0L, java.util.concurrent.TimeUnit.MILLISECONDS, java.util.concurrent.LinkedBlockingQueue(),
        { r -> Thread({ if (background) android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND); r.run() }, name) },
        java.util.concurrent.ThreadPoolExecutor.DiscardPolicy())
