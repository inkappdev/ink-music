package app.ink.music

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.cancel
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * The phone's side of [Sync]: while ink music is open, every minute (and soon after a love), it calls the computers
 * it's paired with on this wifi (where each was last, else found again: `_inksync._tcp`) and the two hand each other
 * what they haven't got: what you've heard, loves, sign-ins, what each was playing (the computer's offered here to
 * continue with). Paired from "sync with a computer" in settings ([Computers.pair]). Nothing goes anywhere else.
 */
object SyncPhone {
    private var app: Context? = null
    lateinit var kept: Sync.Kept
    /** The computers paired, as last in step. */
    val peers = MutableStateFlow<List<Sync.Peer>>(emptyList())
    /** What a paired computer was last playing: to carry on with here. */
    val theirs = MutableStateFlow<Offer?>(null)
    /** The last call's word ("in step", "not on this wifi"), for settings. */
    val said = MutableStateFlow<String?>(null)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val one = Mutex()
    private var soon: Job? = null
    private var loop: Job? = null
    /** The queue here and where in it, as read just before a call. */
    @Volatile private var playing: Triple<List<Song>, Int, Long>? = null
    /** The paired TVs asking for Spotify's sign-in (they say so on each call; kept for the next). */
    private val askedSpotify = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    /** A love the computer made, being done here: not one to tell it about again. */
    @Volatile private var applying = false

    data class Offer(val from: String, val songs: List<Song>, val index: Int, val position: Long, val playing: Boolean, val at: Long, val peer: String = "") {
        val song: Song get() = songs[index]
    }
    val dismissed = MutableStateFlow(0L)

    fun start(c: Context) {
        if (app != null) return
        app = c.applicationContext
        kept = Sync.Kept(c.filesDir)
        peers.value = kept.peers()
        // Spotify's passes kept fresh on a paired computer while the app's closed here (PassJob)
        if (peers.value.isNotEmpty()) PassJob.schedule(c)
    }

    /** While the app's open: in step now, and every minute; what plays elsewhere heard as it changes ([Everywhere]). */
    fun open() {
        app?.let { Everywhere.start(it) }
        Everywhere.watch()
        loop?.cancel()
        loop = scope.launch {
            var n = 0
            while (true) {
                now()
                // the queue the computer left on the server (away from the wifi), every five minutes: offered when newest
                if (n++ % 5 == 0) Server.savedQueue()?.let { q ->
                    if (q.at > (theirs.value?.at ?: 0L)) theirs.value = Offer("your server", q.songs, q.index, q.position, false, q.at)
                }
                delay(60_000)
            }
        }
    }

    fun closed() { loop?.cancel(); loop = null; Everywhere.unwatch(); soon(1_000) }

    /** In step a moment from now (a love, a sign-in), a few changes going as one. */
    fun soon(ms: Long = 8_000) {
        soon?.cancel()
        soon = scope.launch { delay(ms); now() }
    }

    /** In step with every paired computer this wifi has, now. */
    suspend fun now() {
        val c = app ?: return
        if (kept.peers().isEmpty()) return
        // a TV is called, never calls ([TvHub]): its peers are phones
        if (isTv(c)) return
        one.withLock {
            // what plays here, read where the player's controller lives (the main thread) before going
            playing = kotlinx.coroutines.withContext(Dispatchers.Main) { runCatching { Playback.handover() }.getOrNull() }
            for (p in kept.peers()) {
                val at = reach(c, p)
                said.value = if (at == null) "not on this wifi" else null
            }
            peers.value = kept.peers()
        }
    }

    fun forget(id: String) { kept.forget(id); peers.value = kept.peers() }

    /** Paired (from the pairing): kept, and in step at once. */
    fun paired(p: Sync.Peer) { kept.put(p); peers.value = kept.peers(); app?.let { PassJob.schedule(it) }; scope.launch { now() } }

    /** A love made here: told to the computer at the next call. */
    fun loved(s: Song, on: Boolean) {
        if (applying || s.station) return
        kept.putLove(Sync.songKey(s.title, s.artist), on, System.currentTimeMillis(), wire(s))
        soon()
    }

    // ---- reaching a computer ----

    /** Where it was last, else found on the wifi; the exchange done. Where it was reached, or null. */
    private suspend fun reach(c: Context, p: Sync.Peer): String? {
        val tries = listOfNotNull(p.at.takeIf { ':' in it }) + (withTimeoutOrNull(6_000) { find(c) } ?: emptyList())
        for (at in tries.distinct()) {
            val ok = runCatching { exchange(p, at) }.onFailure { android.util.Log.d("ink-sync", "$at: $it") }.getOrDefault(false)
            if (ok) return at
        }
        return null
    }

    private fun exchange(p: Sync.Peer, at: String): Boolean {
        val side = side ?: return false
        val body = Sync.ask(side, kept, p)
        val conn = URL("http://$at/sync").openConnection() as HttpURLConnection
        conn.connectTimeout = 3_000; conn.readTimeout = 60_000; conn.requestMethod = "POST"; conn.doOutput = true
        conn.setRequestProperty("Content-Type", "application/json")
        return try {
            conn.outputStream.use { it.write(body.toByteArray()) }
            if (conn.responseCode != 200) return false
            Sync.answered(side, kept, p, conn.inputStream.bufferedReader().readText(), at)
            true
        } finally { conn.disconnect() }
    }

    /** The computers on this wifi announcing [Sync.SERVICE] ("host:port"), looked for a few seconds. */
    private suspend fun find(c: Context): List<String> {
        val m = c.getSystemService(NsdManager::class.java) ?: return emptyList()
        val found = java.util.concurrent.CopyOnWriteArrayList<String>()
        val l = object : NsdManager.DiscoveryListener {
            override fun onServiceFound(info: NsdServiceInfo) {
                @Suppress("DEPRECATION")
                m.resolveService(info, object : NsdManager.ResolveListener {
                    override fun onResolveFailed(info: NsdServiceInfo, code: Int) {}
                    override fun onServiceResolved(info: NsdServiceInfo) {
                        val host = (if (Build.VERSION.SDK_INT >= 34) info.hostAddresses.firstOrNull() else null) ?: @Suppress("DEPRECATION") info.host ?: return
                        host.hostAddress?.let { found += "$it:${info.port}" }
                    }
                })
            }
            override fun onServiceLost(info: NsdServiceInfo) {}
            override fun onDiscoveryStarted(type: String) {}
            override fun onDiscoveryStopped(type: String) {}
            override fun onStartDiscoveryFailed(type: String, code: Int) {}
            override fun onStopDiscoveryFailed(type: String, code: Int) {}
        }
        try { m.discoverServices(Sync.SERVICE, NsdManager.PROTOCOL_DNS_SD, l) } catch (e: Exception) { return emptyList() }
        try {
            repeat(30) { if (found.isNotEmpty()) { delay(400); return found.toList() }; delay(200) }
            return found.toList()
        } finally { runCatching { m.stopServiceDiscovery(l) } }
    }

    // ---- this phone's side ----

    /** A song as the computer's told it. */
    fun wire(s: Song): JSONObject = Sync.song(s.id, s.title, s.artist, s.album, s.albumId, s.albumArtist, s.duration, s.art)

    private var byKey: Pair<List<Song>, Map<String, Song>>? = null
    private fun byKey(): Map<String, Song> {
        val songs = Library.songs.value
        byKey?.takeIf { it.first === songs }?.let { return it.second }
        return songs.associateBy { Sync.songKey(it.title, it.artist) }.also { byKey = songs to it }
    }

    /** A song the computer told of, here: the same one by id (a server's), by name and artist (a file), else YouTube's or a station by id. */
    fun resolve(o: JSONObject): Song? {
        val c = app ?: return null
        val id = o.optString("id"); val title = o.optString("title"); val artist = o.optString("artist")
        Library.song(id)?.let { return it }
        byKey()[Sync.songKey(title, artist)]?.let { return it }
        return when {
            id.startsWith("y") && YouTubeMusic.available -> YouTubeMusic.known(id) ?: Song(
                id = id, uri = android.net.Uri.parse("ytm://" + id.removePrefix("y")), title = title, artist = artist,
                album = o.optString("album"), albumId = o.optString("albumId").ifEmpty { id }, albumArtist = o.optString("albumArtist").ifEmpty { artist },
                duration = o.optLong("duration"), disc = 1, track = 0, year = 0, art = o.optString("art").ifEmpty { null },
            ).also(YouTubeMusic::remember)
            id.startsWith("s") -> Stations.curated(c).firstOrNull { it.song.id == id }?.song
            else -> null
        }
    }

    private val side: Sync.Side? get() = app?.let { c -> object : Sync.Side {
        override val dir: File get() = c.filesDir
        override val name: String get() = deviceName(c)

        override fun mine(line: JSONObject): JSONObject? =
            (Library.song(line.optString("id")) ?: byKey()[Sync.songKey(line.optString("title"), line.optString("artist"))])
                ?.let { JSONObject().put("id", it.id).put("record", it.albumId) }

        override fun now(): JSONObject? {
            val (songs, index, position) = playing ?: return null
            val n = Playback.now.value
            val from = (index - 50).coerceAtLeast(0)
            val part = songs.subList(from, minOf(songs.size, index + 250))
            return JSONObject().put("queue", JSONArray(part.map(::wire))).put("index", index - from)
                .put("position", position).put("playing", n?.playing == true).put("at", playedAt)
        }

        override fun loved(key: String, on: Boolean, song: JSONObject) {
            val s = resolve(song) ?: return
            if ((s.id in Loved.ids.value) == on) return
            applying = true
            try { Loved.toggle(s) } finally { applying = false }
        }

        // your own playlists both ways, each the one changed last; a computer's song found here where it can be
        override fun lists(): JSONObject = MyLists.syncPart(c, ::wire)
        // (once the library's read, so a song that's here is found as here, not kept as the computer's)
        override fun takeLists(part: JSONObject) { if (Library.read.value) MyLists.takeSync(c, part, ::resolve) }

        override fun youtube(): String? = YouTubeAccount.handover(c)

        // Spotify's passes, so the computer shows canvases too (it can't sign in to Spotify itself)
        override fun spotify(): String? = Spotify.handover(c, scope)

        // this phone's other devices that listen, for this one to know directly (a TV and a computer then tell each
        // other what they play): each with the key the phone made for the two, and where it was last
        override fun intros(peer: Sync.Peer): JSONArray = JSONArray(kept.peers().filter { it.id != peer.id && ':' in it.at }.map {
            JSONObject().put("id", it.id).put("name", it.name.removePrefix("ink music on ")).put("key", kept.introKey(peer.id, it.id)).put("at", it.at)
        })

        // a TV asks for Spotify's sign-in itself (no signing in with a remote): only it gets it, never a computer
        override fun wanted(peer: Sync.Peer, what: List<String>) { if ("spotify" in what) askedSpotify += peer.id else askedSpotify -= peer.id }
        override fun spotifySignIn(peer: Sync.Peer): String? = if (peer.id in askedSpotify) Spotify.signInCookies() else null

        override fun signedIn(what: String) {
            when (what) {
                "server" -> Server.reload(c)
                "listenbrainz" -> ListenBrainz.start(c)
                "lastfm" -> LastFm.start(c)
            }
        }

        override fun heardChanged() { Listened.read(c) }

        override fun podcastsChanged() { kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch { Pods.load(c) } }

        override fun theirs(peer: Sync.Peer, now: JSONObject?) {
            theirs.value = now?.let { offer(peer.name, it, peer.id) }
        }

        override fun resumedAt(): Long = runCatching { File(c.filesDir, "sync-resumed").readText().trim().toLong() }.getOrDefault(0L)

        override fun stop() {
            kotlinx.coroutines.runBlocking(Dispatchers.Main) { if (Playback.now.value?.playing == true) Playback.toggle() }
        }
    } }

    /**
     * This side as a TV answers a phone with it ([TvHub]: the TV is the phone's "computer"): what plays read first (the
     * controller's thread), the phone's YouTube Music sign-in taken in, and none sent back.
     */
    fun hubSide(): Sync.Side? {
        val c = app ?: return null
        val base = side ?: return null
        playing = kotlinx.coroutines.runBlocking(Dispatchers.Main) { runCatching { Playback.handover() }.getOrNull() }
        return object : Sync.Side by base {
            override fun youtube(): String? = null
            override fun spotify(): String? = null
            override fun spotifySignIn(peer: Sync.Peer): String? = null
            // a TV introduces no one; the phone's other devices it's introduced to are kept, to tell what plays
            override fun intros(peer: Sync.Peer): JSONArray = JSONArray()
            override fun introduced(list: JSONArray) {
                val me = kept.id()
                for (i in 0 until list.length()) {
                    val o = list.optJSONObject(i) ?: continue
                    val id = o.optString("id"); val key = o.optString("key"); val at = o.optString("at")
                    if (id.isEmpty() || key.isEmpty() || id == me) continue
                    val had = kept.peers().firstOrNull { it.id == id }
                    if (had != null && !had.hub) continue   // a phone of this TV's own, paired by code
                    if (had == null || had.key != key || (':' in at && had.at != at))
                        kept.put(Sync.Peer(id, o.optString("name"), key, seen = had?.seen ?: 0L, at = at.ifEmpty { had?.at.orEmpty() }, hub = true))
                }
                peers.value = kept.peers()
                Everywhere.publish()
            }
            // Spotify: its sign-in asked for while there's none here; the phone's passes meanwhile, for canvases
            override fun wants(): List<String> = if (Spotify.signedIn()) emptyList() else listOf("spotify")
            override fun takeSpotifySignIn(cookies: String) {
                kotlinx.coroutines.runBlocking(Dispatchers.Main) { Spotify.takeSignIn(cookies) }
            }
            override fun takeSpotify(pass: String) = Spotify.takePasses(pass)
            override fun takeYoutube(auth: String) {
                val o = runCatching { JSONObject(auth) }.getOrNull() ?: return
                val mine = YouTubeAccount.handover(c)?.let { runCatching { JSONObject(it) }.getOrNull() }
                if (mine != null && mine.optString("cookie") == o.optString("cookie")) return
                kotlinx.coroutines.runBlocking { YouTubeAccount.take(c, o) }
            }
        }
    }

    /**
     * When what plays here last changed (a song, play, pause), so the newer of the two is the one carried on with: a
     * change seen here (kept, sync-played), or the last listen the player wrote, whichever's later (music plays on with
     * the app closed). What the app sees as it opens (the queue it was left with) isn't a change.
     */
    val playedAt: Long get() {
        val c = app ?: return 0L
        val seen = runCatching { File(c.filesDir, "sync-played").readText().trim().toLong() }.getOrDefault(0L)
        val heard = runCatching {
            File(c.filesDir, "heard.jsonl").let { f -> f.useLines { it.lastOrNull { l -> l.isNotBlank() && "\"from\"" !in l } } }
                ?.let { JSONObject(it).let { o -> o.optLong("at") + o.optLong("ms") } }
        }.getOrNull() ?: 0L
        return maxOf(seen, heard)
    }
    private var last: Pair<String?, Boolean>? = null

    /** What plays here, as the screens hear it (Playback's now): a change timed, and the computer told soon after a pause. */
    fun heard(n: Now?) {
        val c = app ?: return
        if (n == null) return
        val k = n.song?.id to n.playing
        if (last == null) { last = k; return }
        if (k == last) return
        last = k
        runCatching { File(c.filesDir, "sync-played").writeText(System.currentTimeMillis().toString()) }
        // kept on the server too, for the computer away from home (read here, on the controller's thread)
        Playback.handover()?.let { (songs, index, position) -> Server.saveQueue(songs, index, position) }
        if (!k.second) soon(3_000)
    }

    private fun offer(from: String, o: JSONObject, peer: String = ""): Offer? {
        val q = o.optJSONArray("queue") ?: return null
        val index = o.optInt("index")
        val songs = ArrayList<Song>(); var at = -1
        for (i in 0 until q.length()) {
            val s = q.optJSONObject(i)?.let(::resolve) ?: continue
            if (i == index) at = songs.size
            songs += s
        }
        if (songs.isEmpty() || at < 0) return null
        return Offer(from.lowercase(), songs, at, o.optLong("position"), o.optBoolean("playing"), o.optLong("at"), peer)
    }

    /** Carried on with here, where it was. */
    fun take(o: Offer) {
        Playback.play(o.songs, o.index, if (o.position > 5_000 && !o.song.station) o.position else 0L)
        dismissed.value = o.at
        // the computer told to stop, at once
        if (o.peer.isNotEmpty()) { kept.handed(o.peer, System.currentTimeMillis()); TvHub.nudge(); soon(500) }
    }

    /** The phone as the computer lists it: its own name (settings, about), else its model. */
    fun deviceName(c: Context): String =
        runCatching { android.provider.Settings.Global.getString(c.contentResolver, android.provider.Settings.Global.DEVICE_NAME) }.getOrNull()
            ?.takeIf { it.isNotBlank() } ?: Build.MODEL
}

/**
 * The player's side of [Sync], live (its own process: the app closed, playing, or casting): on each change (a song,
 * play, pause, the speaker's) it tells the computers paired what plays now and where (`/now`), so the computer offers
 * it to continue there at once; while it plays it waits on each (`/wait`), which answers the moment the computer
 * carries on with it, and pauses here (the speaker, if it's casting). When play's pressed is kept (sync-resumed).
 */
class Live(private val c: Context, private val player: () -> androidx.media3.common.Player?, private val device: () -> String) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val main = android.os.Handler(android.os.Looper.getMainLooper())
    private var telling: Job? = null
    private var waiting: Job? = null
    private var wasPlaying = false
    @Volatile private var pausedAt = 0L
    private val resumed get() = File(c.filesDir, "sync-resumed")
    private val kept by lazy { Sync.Kept(c.filesDir) }

    /** Something changed (main thread): told soon, a burst of changes as one; waiting on the computer while it plays. */
    fun changed() {
        // a TV's phones call it ([TvHub]), it never calls them
        if (isTv(c)) return
        val p = player() ?: return
        val playing = p.playWhenReady
        if (playing && !wasPlaying) runCatching { resumed.writeText(System.currentTimeMillis().toString()) }
        wasPlaying = playing
        val now = runCatching { now(p) }.getOrNull()
        telling?.cancel()
        // A computer taking over is waiting for the paused position.
        telling = scope.launch { delay(if (playing) 400L else 100L); tell(now) }
        // waiting on the computer while it plays, and a while after a pause (play pressed there brings it back)
        if (!playing) pausedAt = System.currentTimeMillis()
        if (waiting?.isActive != true && (playing || p.mediaItemCount > 0)) waiting = scope.launch { waitAll() }
    }

    /** What plays, as the computer's told it (read on the main thread, the player's). */
    private fun now(p: androidx.media3.common.Player): JSONObject? {
        if (p.mediaItemCount == 0) return null
        val index = p.currentMediaItemIndex
        val from = (index - 50).coerceAtLeast(0)
        val queue = JSONArray()
        for (i in from until minOf(p.mediaItemCount, index + 250)) {
            val item = p.getMediaItemAt(i); val md = item.mediaMetadata
            queue.put(Sync.song(item.mediaId, md.title?.toString().orEmpty(), md.artist?.toString().orEmpty(), md.albumTitle?.toString().orEmpty(),
                "", md.albumArtist?.toString() ?: md.artist?.toString().orEmpty(), (md.durationMs ?: 0L), md.artworkUri?.toString()))
        }
        return JSONObject().put("queue", queue).put("index", index - from).put("position", p.currentPosition).put("positionAt", System.currentTimeMillis())
            .put("playing", p.playWhenReady).put("at", System.currentTimeMillis()).put("device", device())
            .put("length", p.duration.takeIf { it > 0 } ?: 0L)
    }

    private fun peers() = kept.peers().filter { ':' in it.at }

    // As with /wait, a sleeping computer mustn't hold up the one taking over.
    private suspend fun tell(now: JSONObject?) = kotlinx.coroutines.coroutineScope {
        now?.put("sent", System.currentTimeMillis())
        for (p in peers()) {
            val body = runCatching { Sync.sealed(kept, p, JSONObject().put("now", now ?: JSONObject.NULL)) }.getOrNull() ?: continue
            launch {
                runCatching {
                    val r = post(p.at, "/now", body, 4_000) ?: return@runCatching
                    stopIfHanded(Sync.replied(p, r).optLong("handed"))
                }
            }
        }
    }

    /**
     * Waiting on each computer to carry on with it or steer it, again and again while it plays (and a quarter hour after):
     * each its own call at once, so one out of reach (a Mac asleep, a TV off) never holds up another's (#18: waited on in
     * turn, the PC's continue here went unheard and both played).
     */
    private suspend fun waitAll() {
        val list = peers()
        if (list.isEmpty()) return
        kotlinx.coroutines.coroutineScope { list.forEach { p -> launch { if (waitOn(p)) this@coroutineScope.cancel() } } }
    }

    /** One computer waited on; true once it's carried on with what plays here (paused here). */
    private suspend fun waitOn(p: Sync.Peer): Boolean {
        while (true) {
            if (!wasPlaying && System.currentTimeMillis() - pausedAt > 15 * 60_000L) return false
            val since = runCatching { resumed.readText().trim().toLong() }.getOrDefault(0L)
            val r = runCatching { post(p.at, "/wait", Sync.sealed(kept, p, JSONObject().put("since", since)), 30_000) }.getOrNull()
            if (r == null) { delay(10_000); continue }
            val m = runCatching { Sync.replied(p, r) }.getOrNull() ?: continue
            // steered from the computer's bottom bar: done here (the speaker, if it's casting)
            m.optString("do").takeIf { it.isNotEmpty() }?.let { what ->
                main.post {
                    player()?.run {
                        when (what) { "play" -> play(); "pause" -> pause(); "next" -> seekToNextMediaItem(); "previous" -> seekToPrevious(); "seek" -> seekTo(m.optLong("ms")) }
                    }
                }
            }
            if (stopIfHanded(m.optLong("handed"))) return true
        }
    }

    /** Carried on with there since play was last pressed here: paused (the speaker, casting). */
    private fun stopIfHanded(handed: Long): Boolean {
        val since = runCatching { resumed.readText().trim().toLong() }.getOrDefault(0L)
        if (handed <= since) return false
        main.post { player()?.takeIf { it.playWhenReady }?.pause() }
        return true
    }

    private fun post(at: String, path: String, body: String, read: Int): String? {
        val conn = URL("http://$at$path").openConnection() as HttpURLConnection
        conn.connectTimeout = 3_000; conn.readTimeout = read; conn.requestMethod = "POST"; conn.doOutput = true
        return try {
            conn.outputStream.use { it.write(body.toByteArray()) }
            if (conn.responseCode == 200) conn.inputStream.bufferedReader().readText() else null
        } finally { conn.disconnect() }
    }
}
