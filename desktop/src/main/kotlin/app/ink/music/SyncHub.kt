package app.ink.music

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.produceState
import androidx.compose.runtime.Composable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.Socket

/**
 * The computer's side of [Sync]: paired phones call it on the home wifi (`_inksync._tcp`, port [Sync.PORT]) and the two
 * hand each other what they haven't got: what you've heard, loves, sign-ins, what each was playing. Always listening
 * while the app is open and a phone's paired; pairing itself is the phone's "sign in a computer" ([TubeAccount.await]):
 * one code, and this computer is signed in to what the phone is and kept in step with it from then on.
 */
object SyncHub {
    val kept = Sync.Kept(Home.dir)
    /** The phones paired, as last seen. */
    val peers = MutableStateFlow(kept.peers())
    /** What a paired phone was last playing: to carry on with here. */
    val theirs = MutableStateFlow<Continue.Offer?>(null)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    /** Whether it's listening ([Door], the one port). */
    private var listening = false
    private var announcing: Process? = null
    private var dns: javax.jmdns.JmDNS? = null
    /** When what plays here last changed (a song, play, pause), so the newer of the two is the one carried on with. */
    @Volatile var playedAt = runCatching { File(Home.dir, "queue.json").lastModified() }.getOrDefault(0L)
    /** When play was last pressed here (paused to playing), so a stop the phone asks for from before it is passed over. */
    @Volatile var resumedAt = 0L
    /** A love the phone made, being done here: not one to tell it about again. */
    @Volatile private var applying = false
    /** What plays on each ink device, as heard here (this one's too), for a phone's /watch ([Sync.Household]). */
    val household = Sync.Household()

    fun start() {
        scope.launch {
            // what the app opens with (the queue it was left with) isn't a change
            var first = true
            var was = false
            Player.now.map { it?.song?.id to it?.playing }.distinctUntilChanged().collect { (id, _) ->
                if (id == null) return@collect
                if (first) { first = false; return@collect }
                playedAt = System.currentTimeMillis()
                if (Player.now.value?.playing == true && !was) resumedAt = playedAt
                was = Player.now.value?.playing == true
                // kept on the server too, for the phone away from home
                Player.now.value?.let { n -> Server.saveQueue(Player.queue.value, n.index, Player.position.value) }
                publish()
            }
        }
        // what it was left with, said once at the start (a phone opening later sees it), then again while it plays
        // now and then (a seek, a slow clock, set right)
        scope.launch {
            kotlinx.coroutines.delay(3_000)
            publish()
            while (true) {
                kotlinx.coroutines.delay(15_000)
                if (Player.now.value?.playing == true) publish()
            }
        }
        // the queue the phone left on the server (away from the wifi): offered, when it's the newest
        scope.launch {
            while (true) {
                Server.savedQueue()?.let { q ->
                    if (q.at > (theirs.value?.at ?: 0L)) theirs.value = Continue.Offer("your server", q.songs, q.index, q.position, false, q.at)
                }
                kotlinx.coroutines.delay(5 * 60_000L)
            }
        }
        if (peers.value.isNotEmpty()) listen()
    }

    /** Woken when this computer carries on with a phone's playing, or steers it, so its player's waiting call answers at once. */
    val handing = Object()
    /** A press made here for a phone's player ("play", "pause", "next", "previous", "seek"), handed over on its waiting call. */
    private val asked = java.util.concurrent.ConcurrentHashMap<String, JSONObject>()

    /** The phone's playing, steered from here (the bottom bar): told it on its waiting call, at once; a TV directly. */
    fun steer(peer: String, what: String, ms: Long = 0L) {
        val action = JSONObject().put("do", what).put("ms", ms)
        val p = kept.peers().firstOrNull { it.id == peer }
        if (p != null && p.hub) { scope.launch { post(p.at, "/do", Sync.sealed(kept, p, action)) }; return }
        asked[peer] = action
        synchronized(handing) { handing.notifyAll() }
    }

    /** What plays here now, to the household here and every device that listens (a TV the phone introduced). */
    // what plays here, handed to a phone (its play on, #18): said with what plays for half a minute, the phone (open, waiting on
    // its /watch) carrying on from that second and pausing this
    @Volatile private var handTo: Pair<String, Long>? = null

    /** What plays here moved to a paired phone, where ink music is open. */
    fun handTo(phone: String) {
        val at = System.currentTimeMillis()
        handTo = phone to at
        publish()
        scope.launch { kotlinx.coroutines.delay(30_000); if (handTo?.second == at) { handTo = null; publish() } }
    }

    fun publish() {
        scope.launch {
            val hand = handTo?.takeIf { System.currentTimeMillis() - it.second < 30_000 }
            val now = side.now()?.let { n ->
                Sync.nowOf(n.getJSONArray("queue"), n.optInt("index"), Player.position.value, n.optBoolean("playing"), "", playedAt)
                    .put("sent", System.currentTimeMillis()).put("length", Player.now.value?.duration ?: 0L)
                    .apply { if (hand != null) put("handTo", hand.first).put("handAt", hand.second) }
            }
            household.put(kept.id(), TubeAccount.name, now)
            for (p in kept.peers().filter { it.hub && ':' in it.at }) post(p.at, "/now", Sync.sealed(kept, p, JSONObject().put("now", now ?: JSONObject.NULL)))
        }
    }

    /** A sealed ask of another device that listens; its answer, or null. */
    private fun post(at: String, path: String, body: String): String? = runCatching {
        val c = java.net.URL("http://$at$path").openConnection() as java.net.HttpURLConnection
        c.connectTimeout = 3_000; c.readTimeout = 5_000; c.requestMethod = "POST"; c.doOutput = true
        try {
            c.outputStream.use { it.write(body.toByteArray()) }
            if (c.responseCode == 200) c.inputStream.bufferedReader().readText() else null
        } finally { c.disconnect() }
    }.getOrNull()

    /** What a phone's player (or a TV) says it plays now (null: nothing, it stopped). */
    private fun live(peer: Sync.Peer, now: JSONObject?) {
        household.put(peer.id, peer.name, now)
        theirs.value = elsewhere()
    }

    /**
     * What to show of the other devices' playing: the latest heard of those playing, else the latest paused (as the
     * phone and the TV choose, [Everywhere]). One device after another took the bar as each told it, so a TV playing
     * and a phone paused took turns there (2026-11-04).
     */
    private fun elsewhere(): Continue.Offer? {
        val me = kept.id()
        val others = household.entries().filter { it.optString("id") != me && it.optJSONObject("now")?.optJSONArray("queue") != null }
        val e = others.filter { it.optJSONObject("now")?.optBoolean("playing") == true }.maxByOrNull { it.optLong("heard") }
            ?: others.maxByOrNull { it.optLong("heard") } ?: return null
        val now = e.getJSONObject("now")
        // placed in this clock: where it was when heard here, from then
        val here = JSONObject(now.toString()).put("positionAt", e.optLong("heard"))
        return Continue.offer(e.optString("name"), here, ::resolve, e.optString("id"))?.copy(seen = e.optLong("heard"))
    }

    /** A phone paired (from the pairing's sealed hello): kept, and listened for from now on. */
    fun paired(id: String, name: String, key: String) {
        kept.put(Sync.Peer(id, name, key, seen = System.currentTimeMillis(), at = "paired"))
        peers.value = kept.peers()
        listen()
    }

    fun forget(id: String) {
        kept.forget(id)
        peers.value = kept.peers()
        if (peers.value.isEmpty()) stop()
    }

    /** A love made here: told to the phone at its next call (the latest change wins). */
    fun loved(s: Song, on: Boolean) {
        if (applying || s.station) return
        kept.putLove(Sync.songKey(s.title, s.artist), on, System.currentTimeMillis(), wire(s))
    }

    // ---- listening for the phone ----

    /** The port phones reach it on (told to a phone as it pairs, so it can call without finding it on the wifi first). */
    fun port(): Int = Door.port ?: Sync.PORT

    @Synchronized private fun listen() {
        if (listening) return
        val port = Door.want("sync") ?: return
        listening = true
        scope.launch {
            runCatching {
                // a Mac's own announcer (as the pairing's: JmDNS fought mDNSResponder); elsewhere JmDNS
                if (Home.mac) announcing = ProcessBuilder("/usr/bin/dns-sd", "-R", TubeAccount.name, Sync.SERVICE, "local", port.toString())
                    .redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start()
                else dns = javax.jmdns.JmDNS.create(Serve.local() ?: java.net.InetAddress.getLocalHost())
                    .also { it.registerService(javax.jmdns.ServiceInfo.create("${Sync.SERVICE}.local.", TubeAccount.name, port, "ink music")) }
            }.onFailure { Log.d("sync dns: $it") }
        }
    }

    /** The app quitting: nothing left listening or announcing (dns-sd would go on saying this computer's here). */
    fun close() = stop()

    @Synchronized private fun stop() {
        if (listening) { Door.done("sync"); listening = false }
        announcing?.destroy(); announcing = null
        val d = dns; dns = null
        if (d != null) scope.launch { runCatching { d.unregisterAllServices(); d.close() } }
    }

    /** One request from a phone, come in by [Door] (whose port is sync's). */
    fun answer(k: Socket, input: java.io.InputStream) {
        fun line(): String { val b = StringBuilder(); while (true) { val c = input.read(); if (c < 0 || c == '\n'.code) break; if (c != '\r'.code) b.append(c.toChar()) }; return b.toString() }
        val first = line().split(" ")
        var length = 0
        while (true) { val h = line(); if (h.isEmpty()) break; if (h.lowercase().startsWith("content-length:")) length = h.substringAfter(":").trim().toIntOrNull() ?: 0 }
        val body = String(input.readNBytes(length.coerceIn(0, 64 shl 20)))
        val (status, reply) = when (first.getOrNull(0) to first.getOrNull(1)) {
            // the phone's player (the app closed too): what it plays now, as it changes
            "POST" to "/now" -> runCatching {
                Sync.unsealed(kept, body)?.let { (peer, m) ->
                    live(peer, m.optJSONObject("now"))
                    peers.value = kept.peers()   // heard from: in step (settings says how lately)
                    200 to Sync.reply(peer, JSONObject().put("handed", kept.handedAt(peer.id)))
                } ?: (403 to "{}")
            }.getOrElse { 400 to "{}" }
            // and while it plays, waiting here to be told this computer's carried on with it (answered the moment it is)
            "POST" to "/wait" -> runCatching {
                Sync.unsealed(kept, body)?.let { (peer, m) ->
                    val since = m.optLong("since")
                    val until = System.currentTimeMillis() + 25_000
                    synchronized(handing) {
                        while (kept.handedAt(peer.id) <= since && asked[peer.id] == null && System.currentTimeMillis() < until) handing.wait(maxOf(1L, until - System.currentTimeMillis()))
                    }
                    200 to Sync.reply(peer, (asked.remove(peer.id) ?: JSONObject()).put("handed", kept.handedAt(peer.id)))
                } ?: (403 to "{}")
            }.getOrElse { 400 to "{}" }
            // a phone waiting for the next change anywhere: answered the moment one comes (or in 25 s, unchanged)
            "POST" to "/watch" -> runCatching {
                Sync.unsealed(kept, body)?.let { (peer, m) ->
                    val v = household.await(m.optLong("since"), 25_000)
                    200 to Sync.reply(peer, JSONObject().put("version", v).put("devices", household.snapshot()))
                } ?: (403 to "{}")
            }.getOrElse { 400 to "{}" }
            // steered from another device: done here
            "POST" to "/do" -> runCatching {
                Sync.unsealed(kept, body)?.let { (peer, m) ->
                    val on = Player.now.value?.playing == true
                    when (m.optString("do")) {
                        "play" -> if (!on) Player.toggle()
                        "pause" -> if (on) Player.toggle()
                        "next" -> Player.next()
                        "previous" -> Player.previous()
                        "seek" -> Player.seek(m.optLong("ms"))
                        // its volume from the phone (#18), a step each way
                        "louder" -> Player.volume(Player.volume.value + 5)
                        "quieter" -> Player.volume(Player.volume.value - 5)
                        // the phone's playing moved here (its play on, #18): carried on from where it was
                        "take" -> m.optJSONObject("now")?.let { Continue.offer(peer.name, it, ::resolve) }?.let(Continue::take)
                    }
                    publish()
                    200 to Sync.reply(peer, JSONObject().put("ok", true))
                } ?: (403 to "{}")
            }.getOrElse { 400 to "{}" }
            "POST" to "/sync" -> runCatching {
                val r = Sync.answer(side, kept, body, k.inetAddress.hostAddress + ":" + port())
                peers.value = kept.peers()
                if (r == null) 403 to "{}" else 200 to r
            }.getOrElse { Log.d("sync: $it"); 400 to "{}" }
            else -> 404 to "{}"
        }
        val out = reply.toByteArray()
        k.getOutputStream().apply {
            write("HTTP/1.1 $status ${if (status == 200) "OK" else "No"}\r\nContent-Type: application/json\r\nContent-Length: ${out.size}\r\nConnection: close\r\n\r\n".toByteArray())
            write(out); flush()
        }
    }

    // ---- this computer's side ----

    /** A song as the phone's told it. */
    fun wire(s: Song): JSONObject = Sync.song(s.id, s.title, s.artist, s.album, s.albumId, s.albumArtist, s.duration, s.art)

    private var byKey: Pair<List<Song>, Map<String, Song>>? = null
    private fun byKey(): Map<String, Song> {
        val songs = Library.songs.value
        byKey?.takeIf { it.first === songs }?.let { return it.second }
        return songs.associateBy { Sync.songKey(it.title, it.artist) }.also { byKey = songs to it }
    }

    /** A song the phone told of, here: the same one by id (a server's), by its name and artist (a file), else YouTube's or a station by id. */
    fun resolve(o: JSONObject): Song? {
        val id = o.optString("id"); val title = o.optString("title"); val artist = o.optString("artist")
        Library.song(id)?.let { return it }
        byKey()[Sync.songKey(title, artist)]?.let { return it }
        return when {
            id.startsWith("y") -> Song(id, "", title, artist, o.optString("album"), o.optString("albumId").ifEmpty { id }, o.optString("albumArtist").ifEmpty { artist },
                o.optLong("duration"), 1, 0, 0, format = "youtube", art = o.optString("art").ifEmpty { null }).also(YouTube::remember)
            id.startsWith("s") -> Stations.curated().firstOrNull { it.song.id == id }?.song
            else -> null
        }
    }

    /** The devices asking for YouTube's sign-in (they say so on each call). */
    private val askedYoutube = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    val side = object : Sync.Side {
        override val dir: File get() = Home.dir
        override val name: String get() = TubeAccount.name

        override fun mine(line: JSONObject): JSONObject? =
            (Library.song(line.optString("id")) ?: byKey()[Sync.songKey(line.optString("title"), line.optString("artist"))])
                ?.let { JSONObject().put("id", it.id).put("record", it.albumId) }

        override fun now(): JSONObject? {
            val q = Player.queue.value
            if (q.isEmpty()) return null
            val n = Player.now.value
            val at = n?.index ?: 0
            // the queue around what's playing (a long one in full would be most of the message)
            val from = (at - 50).coerceAtLeast(0)
            val part = q.subList(from, minOf(q.size, at + 250))
            return JSONObject().put("queue", JSONArray(part.map(::wire))).put("index", at - from)
                .put("position", Player.position.value).put("playing", n?.playing == true).put("at", playedAt)
        }

        override fun loved(key: String, on: Boolean, song: JSONObject) {
            val s = resolve(song) ?: return
            if ((s.id in Loved.ids.value) == on) return
            applying = true
            try { Loved.toggle(s) } finally { applying = false }
        }

        // your own playlists both ways, each the one changed last; a phone's song found here where it can be
        // (once the library's read, so a song that's here is found as here, not kept as the phone's)
        override fun lists(): JSONObject = HereLists.syncPart(::wire)
        override fun takeLists(part: JSONObject) { if (Library.read.value) HereLists.takeSync(part, ::resolve) }

        // the iPhone asks for YouTube's sign-in (it has no way to sign in itself): only a device that asks is handed it
        override fun wanted(peer: Sync.Peer, what: List<String>) { if ("youtube" in what) askedYoutube += peer.id else askedYoutube -= peer.id }
        override fun youtube(peer: Sync.Peer): String? = if (peer.id in askedYoutube) TubeAccount.handover() else null

        override fun takeYoutube(auth: String) {
            val o = runCatching { JSONObject(auth) }.getOrNull() ?: return
            if (o.optString("cookie") == TubeAccount.cookie()) return
            TubeAccount.take(o)
        }

        override fun takeSpotify(pass: String) = SpotifyHanded.take(pass)

        // the phone's other devices that listen (a TV), kept to tell what plays here and be told theirs
        override fun introduced(list: JSONArray) {
            val me = kept.id()
            for (i in 0 until list.length()) {
                val o = list.optJSONObject(i) ?: continue
                val id = o.optString("id"); val key = o.optString("key"); val at = o.optString("at")
                if (id.isEmpty() || key.isEmpty() || id == me) continue
                val had = kept.peers().firstOrNull { it.id == id }
                if (had != null && !had.hub) continue
                if (had == null || had.key != key || (':' in at && had.at != at))
                    kept.put(Sync.Peer(id, o.optString("name"), key, seen = had?.seen ?: 0L, at = at.ifEmpty { had?.at.orEmpty() }, hub = true))
            }
            peers.value = kept.peers()
            publish()
        }

        override fun signedIn(what: String) {
            when (what) {
                "server" -> Server.start()
                "listenbrainz" -> ListenBrainz.start(Home.dir)
                "lastfm" -> LastFm.start(Home.dir)
            }
        }

        override fun heardChanged() { Listened.read() }
        override fun podcastsChanged() { scope.launch { Pods.load() } }

        override fun theirs(peer: Sync.Peer, now: JSONObject?) {
            // the minute's sync says it too: one more report of that device, chosen among the rest as any other
            household.put(peer.id, peer.name, now)
            theirs.value = elsewhere()
        }

        override fun resumedAt(): Long = resumedAt

        override fun stop() { if (Player.now.value?.playing == true) Player.toggle() }
    }
}

/** What the other device was playing, offered here: "on your phone: … continue here". */
object Continue {
    data class Offer(val from: String, val songs: List<Song>, val index: Int, val position: Long, val playing: Boolean, val at: Long, val peer: String = "",
                     val device: String = "", val positionAt: Long = 0L, val seen: Long = System.currentTimeMillis(), val told: Long = 0L) {
        /** The song's length: its own, else what the player playing it says (a YouTube record's songs come without). */
        val length: Long get() = song.duration.takeIf { it > 0 } ?: told
        val song: Song get() = songs[index]
        /** Where it is now: where it was said to be, and on since, if it's playing. */
        fun positionNow(): Long = if (playing && positionAt > 0) position + (System.currentTimeMillis() - positionAt).coerceIn(0, 10 * 60_000L) else position
        /** Playing there now (said in the last few minutes): offered whatever played here before. */
        val live: Boolean get() = playing && System.currentTimeMillis() - seen < 3 * 60_000L
    }

    /** Its queue found here; null if none of it could be, or nothing played there. */
    fun offer(from: String, o: JSONObject, resolve: (JSONObject) -> Song?, peer: String = ""): Offer? {
        val q = o.optJSONArray("queue") ?: return null
        val index = o.optInt("index")
        val songs = ArrayList<Song>(); var at = -1
        for (i in 0 until q.length()) {
            val s = q.optJSONObject(i)?.let(resolve) ?: continue
            if (i == index) at = songs.size
            songs += s
        }
        if (songs.isEmpty() || at < 0) return null
        return Offer(from.lowercase(), songs, at, o.optLong("position"), o.optBoolean("playing"), o.optLong("at"), peer,
            o.optString("device"), o.optLong("positionAt"), told = o.optLong("length"))
    }

    private var taking: kotlinx.coroutines.Job? = null

    /** A playing phone sends its final position after it hears the pause request. */
    fun take(o: Offer) {
        if (taking?.isActive == true) return
        val fallback = o.positionNow()
        // the phone (or its speaker) told to stop first, so the two don't play over each other
        if (o.peer.isNotEmpty()) {
            if (SyncHub.kept.peers().firstOrNull { it.id == o.peer }?.hub == true) SyncHub.steer(o.peer, "pause")
            else {
                SyncHub.kept.handed(o.peer, System.currentTimeMillis())
                synchronized(SyncHub.handing) { SyncHub.handing.notifyAll() }
            }
        }
        fun resume(position: Long) {
            val at = if (position > 5_000 && !o.song.station) position else 0L
            Casting.on.value?.let { to -> Casting.play(to, o.songs, o.index, at) } ?: Player.takeBack(o.songs, o.index, at, go = true)
            dismissed.value = o.at
        }
        if (o.peer.isEmpty() || !o.live) return resume(fallback)
        taking = CoroutineScope(Dispatchers.Main).launch {
            val stopped = withTimeoutOrNull(1_500) {
                SyncHub.theirs.first { it != null && it.peer == o.peer && !it.playing && it.song.id == o.song.id }
            }
            if (Player.now.value?.playing != true) resume(stopped?.position ?: fallback)
        }
    }

    /** The offer last put aside ("not now"), by when it was. */
    val dismissed = MutableStateFlow(0L)
}

/**
 * What the phone was playing, offered at the top of listen when it's newer than what played here and nothing plays
 * here: its cover, "on <phone>", the song; continue here (where it was), or not now.
 */
@androidx.compose.runtime.Composable
fun continueOffer(): Continue.Offer? {
    val offer by SyncHub.theirs.collectAsState()
    val now by Player.now.collectAsState()
    val dismissed by Continue.dismissed.collectAsState()
    val o = offer ?: return null
    // a phone's is the bottom bar's now ([RemoteBar]): here only the queue left on your server, away from home
    if (o.peer.isNotEmpty()) return null
    if (now?.playing == true || o.at <= dismissed) return null
    return o.takeIf { it.at > SyncHub.playedAt }
}

@androidx.compose.runtime.Composable
fun ContinueHere(o: Continue.Offer) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(72.dp).clickable(remember { MutableInteractionSource() }, indication = null, onClick = felt { Continue.take(o) })) {
            CoverOf(o.song, o.song.album.ifEmpty { o.song.title }, Modifier.fillMaxSize(), px = 200)
        }
        Spacer(Modifier.width(18.dp))
        Column(Modifier.weight(1f)) {
            BasicText((if (o.playing) "playing now on " else "on ") + o.from + (if (o.device.isNotEmpty()) " · on ${o.device.lowercase()}" else ""), style = pixel(12.sp, Ink.mid))
            BasicText(o.song.title.uppercase(), style = headline(22.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicText(o.song.artist.lowercase(), style = pixel(13.sp, Ink.mid), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(18.dp))
        Pill("CONTINUE HERE", filled = true) { Continue.take(o) }
        Spacer(Modifier.width(24.dp))
        Word("not now", pixel(13.sp, Ink.mid), touch = 8.dp) { Continue.dismissed.value = o.at }
    }
}

/**
 * What a phone plays, to show in the bottom bar when nothing plays here (2026-10-29): playing there, or paused there
 * since this computer last played.
 */
@Composable
fun remoteNow(): Continue.Offer? {
    val offer by SyncHub.theirs.collectAsState()
    val now by Player.now.collectAsState()
    val o = offer ?: return null
    if (now?.playing == true || o.peer.isEmpty()) return null
    // playing there now, or the last thing played anywhere (paused there since this computer last played)
    return o.takeIf { it.live || it.at > SyncHub.playedAt }?.let { if (it.playing && !it.live) it.copy(playing = false) else it }
}

/** The same line on the remote player and its bar. A station has no position to choose. */
fun Modifier.remoteSeek(o: Continue.Offer): Modifier {
    if (o.song.station || o.length <= 0 || o.peer.isEmpty()) return this
    return pointerInput(o.peer, o.song.id, o.length) {
        detectTapGestures { tap ->
            val ms = (o.length * (tap.x / size.width).coerceIn(0f, 1f)).toLong()
            SyncHub.steer(o.peer, "seek", ms.coerceAtMost((o.length - 500).coerceAtLeast(0)))
        }
    }
}

/**
 * The bottom bar for a phone's playing: the line moving with it, its cover and song, where ("on <phone> · on <speaker>"),
 * back, play or pause, next steering it there; continue here taking it over at the second it's at.
 */
@Composable
fun RemoteBar(o: Continue.Offer, onArtist: (String) -> Unit, onOpen: () -> Unit = {}) {
    val cover = rememberCover(o.song, 300)
    val pos by produceState(o.positionNow(), o) { while (true) { value = o.positionNow(); kotlinx.coroutines.delay(500) } }
    val length = o.length
    // a floating card as the player's own bar (2026-12-09, Bronson: the old full-width bar was left over): the cover's colour
    // a quarter over the raised black, rounded, its line in dots
    val tint = cover?.accent
    val card by androidx.compose.animation.animateColorAsState(if (tint != null) androidx.compose.ui.graphics.lerp(Ink.high, tint, .24f) else Ink.high, androidx.compose.animation.core.tween(Motion.ENTER * 2, easing = Motion.expo), label = "remote card")
    val shape = Ink.shape(28.dp)
    Column(Modifier.widthIn(max = 1000.dp).fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 10.dp)
        .clip(shape).background(card).border(1.dp, (tint ?: Ink.ink).copy(alpha = .28f), shape)
        .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 10.dp)) {
        // its place there, in dots, filling as it plays
        DotLine(if (length > 0 && !o.song.station) (pos.toFloat() / length).coerceIn(0f, 1f) else 0f, cover?.accent ?: Ink.ink, 1.dp, Modifier.remoteSeek(o).padding(bottom = 6.dp), dot = 3.dp)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Opens(Modifier.size(56.dp).soft(), onOpen) { CoverOf(o.song, o.song.album.ifEmpty { o.song.title }, Modifier.fillMaxSize()) }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Word(o.song.title, headline(20.sp), onClick = onOpen)
                Spacer(Modifier.height(4.dp))
                Word(o.song.artist.lowercase(), pixel(12.sp, Ink.mid)) { if (!o.song.station) onArtist(o.song.albumArtist.ifBlank { o.song.artist.substringBefore(", ") }) }
                BasicText((if (o.playing) "playing on " else "paused on ") + o.from + (if (o.device.isNotEmpty()) " · on ${o.device.lowercase()}" else ""),
                    style = pixel(12.sp, Ink.ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            // steering it there
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Glyph("prev", "back, there", Ink.ink, size = 20.dp) { SyncHub.steer(o.peer, "previous") }
                Glyph(if (o.playing) "pause" else "play", if (o.playing) "pause, there" else "play, there", Ink.ink, size = 34.dp) {
                    SyncHub.steer(o.peer, if (o.playing) "pause" else "play")
                }
                Glyph("next", "next, there", Ink.ink, size = 20.dp) { SyncHub.steer(o.peer, "next") }
            }
            Spacer(Modifier.width(24.dp))
            BasicText(if (o.song.station) "live" else "${clock(pos)} / ${clock(length)}", style = pixel(12.sp, Ink.mid), modifier = Modifier.widthIn(min = 96.dp))
            Pill("CONTINUE HERE", Modifier.padding(start = 12.dp), filled = true, small = true) { Continue.take(o) }
        }
    }
}
