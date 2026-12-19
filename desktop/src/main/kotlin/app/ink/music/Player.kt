package app.ink.music

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * What plays, and the queue: mpv's own playlist holds the same songs in the same order, so one
 * song runs into the next with no gap (a live record stays one). The phone's player is a service
 * behind a session; here it's this, in the app. The queue, its song and the place in it are kept
 * (queue.json), so the app opens where it was, paused.
 */
/** A stream's own file name ("kexp160.aac"), what mpv calls a station before it says a song: not a song. */
private val STREAM_FILE = Regex("""^[\w.-]+\.(aac|mp3|ogg|opus|flac|m3u8?|pls|aacp)$""", RegexOption.IGNORE_CASE)

object Player {
    /** What's playing: the song, whether it moves, how long it is (ms; 0 while not known). */
    data class Now(val song: Song, val index: Int, val playing: Boolean, val duration: Long)

    private val _queue = MutableStateFlow<List<Song>>(emptyList())
    val queue: StateFlow<List<Song>> = _queue
    private val _now = MutableStateFlow<Now?>(null)
    val now: StateFlow<Now?> = _now
    /** What the station playing says it's playing (null: nothing said, or not a station). */
    val onAir = MutableStateFlow<OnAir.Said?>(null)
    /** Where in the song (ms), apart from [now] so its ticking redraws only what shows it. */
    val position = MutableStateFlow(0L)
    /** Why it won't play, said once (no libmpv). */
    val trouble = MutableStateFlow<String?>(null)
    /** On Linux with no libmpv: the line that installs it on this system ([NoSound] shows it, then [retry]). */
    val missing = MutableStateFlow<String?>(null)
    /** What's heard of the song playing: its format, depth and rate, where it came from (null till it's opened). */
    val heard = MutableStateFlow<Heard?>(null)
    /** The app's own volume, 0 to 100 (the Mac's is apart from it), and whether it's muted; kept. */
    val volume = MutableStateFlow(runCatching { File(Home.dir, "volume").readText().trim().toInt() }.getOrDefault(100).coerceIn(0, 100))
    val muted = MutableStateFlow(false)
    /** Shuffle (the songs after the one playing, in another order) and repeat (0 off, 1 all, 2 one); kept. */
    val shuffle = MutableStateFlow(File(Home.dir, "shuffle").exists())
    val repeat = MutableStateFlow(runCatching { File(Home.dir, "repeat").readText().trim().toInt() }.getOrDefault(0).coerceIn(0, 2))
    /**
     * Where the sound goes: an output (mpv's name for it; "auto", the Mac's own choice) and whether it's had alone
     * (exclusive: nothing else on the computer plays through it meanwhile, and on a Mac it's set to the file's own
     * sample rate, not mixed at the system's). Kept.
     */
    /**
     * The output, shared or alone, and the level: `even` by the files' replaygain tags; `measured` (2026-11-12, a tester:
     * loud songs down and quiet ones up, untagged or not), each song's loudness measured as it plays (EBU R128,
     * ffmpeg's loudnorm) and brought to `target` LUFS: -18 quieter, -14 as streaming services play, -11 louder.
     */
    data class Sound(val device: String = "auto", val exclusive: Boolean = false, val even: Boolean = true, val measured: Boolean = false, val target: Int = -14) {
        /**
         * The level evened by the tags, as mpv's replaygain. Not while exact (alone, 2026-11-24: "anyone using a dac ...
         * at full quality"): exact leaves every sample as it is, so even volume, measured and the equalizer rest.
         */
        val tagged get() = even && !measured && !exclusive
    }
    private val soundFile = File(Home.dir, "sound.json")
    val sound = MutableStateFlow(runCatching { JSONObject(soundFile.readText()).let {
        Sound(it.optString("device", "auto"), it.optBoolean("exclusive"), it.optBoolean("even", true), it.optBoolean("measured"), it.optInt("target", -14))
    } }.getOrDefault(Sound()))

    /** Every output mpv can reach, as it names them and as they're called ("auto" first). */
    private fun everyOutput(): List<Pair<String, String>> {
        val list = mpv?.get("audio-device-list") ?: return emptyList()
        return runCatching {
            val a = JSONArray(list)
            (0 until a.length()).map { a.getJSONObject(it) }.map { it.optString("name") to it.optString("description") }
        }.getOrDefault(emptyList())
    }

    /**
     * The outputs to choose from: each one once. Linux's mpv lists every device by every way to it (PipeWire, PulseAudio,
     * each of ALSA's surround layouts, jack, openal, sdl: 28 for 4 outputs, "a ton of audio output options", 2026-11-08):
     * PipeWire's where it's there, else PulseAudio's, else ALSA's own; the Mac's and Windows' as they are. The one chosen
     * always among them.
     */
    fun outputs(): List<Pair<String, String>> {
        val all = everyOutput()
        val auto = all.filter { it.first == "auto" }
        val pw = all.filter { it.first.startsWith("pipewire/") }
        val pulse = all.filter { it.first.startsWith("pulse/") }
        val layouts = Regex("""^alsa/(front|surround\d+|sysdefault|pipewire)\b|^alsa$""")
        val shown = when {
            pw.isNotEmpty() -> auto + pw
            pulse.isNotEmpty() -> auto + pulse
            else -> all.filter { it.first !in setOf("jack", "openal", "sdl") && !layouts.containsMatchIn(it.first) }
        }
        val chosen = sound.value.device
        return shown + all.filter { it.first == chosen && shown.none { s -> s.first == chosen } }
    }

    /**
     * The sound output wouldn't open (2026-11-17, Bronson: "the windows app is constantly changing songs": exact output on
     * and refused, every song failed in turn, 240 in 48 minutes, each skipped as a song that wouldn't play). Not a song's
     * fault, so none is skipped: with exact output on, the output shared for now (said in settings, sound) and the song
     * tried again; that refused too, or not exact to begin with, it stops on the song, said so.
     */
    val outputTrouble = MutableStateFlow<String?>(null)
    @Volatile private var shared = false

    private suspend fun outputFailed(m: Mpv, at: Int) {
        kotlinx.coroutines.delay(300)
        if (mpv !== m) return
        if (sound.value.exclusive && !shared) {
            shared = true
            Log.d("output: exact output refused (another app has the device alone?): shared for now")
            outputTrouble.value = "exact output was refused (another app may have the device alone): shared for now"
            decks.forEach { it.set("audio-exclusive", "no"); it.command("ao-reload") }
            javax.swing.SwingUtilities.invokeLater { jump(at) }
        } else {
            Log.d("output: the sound output wouldn't open: stopped on the song, not skipped on")
            outputTrouble.value = "the sound output wouldn't open: stopped. choose an output, or play again"
            // stopped, the queue kept, and not loaded again here: a load opens the output, and failing, came back here,
            // every 300 ms for ever (the review, 2026-11-17). Play goes again from this song (toggle)
            stoppedAt = at
            javax.swing.SwingUtilities.invokeLater { m.command("stop", "keep-playlist") }
        }
    }
    /** The song stopped on when the output wouldn't open, or -1: play starts it again. */
    @Volatile private var stoppedAt = -1

    /**
     * Whether the output's asked for alone. Exact on Linux through PipeWire isn't: its rates follow the song instead
     * (PipeWireRates), and asked alone while another app played through the same DAC (2026-11-24: a Firefox tab),
     * PipeWire refused it and ink music's output never opened: no sound, songs stuck or run through. Only an ALSA
     * device chosen by name is had alone on Linux.
     */
    private fun alone(s: Sound) = s.exclusive && (!Home.linux || s.device.startsWith("alsa/"))

    fun sound(to: Sound) {
        val was = sound.value
        // chosen again: tried as chosen
        shared = false; outputTrouble.value = null
        sound.value = to
        // alone: one deck has the output, so no handover under way
        if (to.exclusive && !was.exclusive) Crossfade.settle()
        decks.forEach { m ->
            if (to.device != was.device) m.set("audio-device", to.device)
            if (alone(to) != alone(was)) { m.set("audio-exclusive", if (alone(to)) "yes" else "no"); m.command("ao-reload") }
            if (to.tagged != was.tagged) m.set("replaygain", if (to.tagged) "album" else "no")
        }
        if (to.measured != was.measured || to.target != was.target || to.exclusive != was.exclusive) rechain()
        if (to.exclusive != was.exclusive) PipeWireRates.follow(to.exclusive)
        scope.launch { runCatching { Home.write(soundFile, JSONObject().put("device", to.device).put("exclusive", to.exclusive).put("even", to.even)
            .put("measured", to.measured).put("target", to.target).toString()) } }
    }

    /**
     * The output played to: the one chosen, while it's there; unplugged (a USB DAC taken away), the computer's own, back
     * to the chosen one once it's plugged in again (2026-11-08: the FiiO away, every song failed at once and the queue ran
     * through a song a second). Looked at every 3 s.
     */
    internal fun deviceNow(): String {
        val chosen = sound.value.device
        if (chosen == "auto") return chosen
        val there = everyOutput()
        return if (there.isEmpty() || there.any { it.first == chosen }) chosen else "auto"
    }
    private var deviceWatch: kotlinx.coroutines.Job? = null
    private fun watchDevice() {
        if (deviceWatch != null) return
        deviceWatch = scope.launch {
            // the first look soon after the first deck opens (it's opened before mpv can list what's there)
            var wait = 300L
            while (true) {
                kotlinx.coroutines.delay(wait); wait = 3_000
                runCatching {
                    val want = deviceNow()
                    decks.forEach { m -> if (m.get("audio-device") != want) { m.set("audio-device", want); Log.d("output: $want") } }
                }
            }
        }
    }

    /** The queue in its own order while shuffled (back to it when shuffle's off). */
    private var unshuffled: List<Song>? = null

    /**
     * Two decks, turn about (Crossfade): the one playing, and the one free, where the next song's readied for a
     * transition. With transitions off the second only waits.
     */
    @Volatile private var mpv: Mpv? = null
    @Volatile private var spareDeck: Mpv? = null
    private val decks get() = listOfNotNull(mpv, spareDeck)
    /** The threads reading each deck's events (Player.listen), waited for before mpv is let go. */
    private val listeners = mutableListOf<Thread>()
    /** Even volume's level for a song that has none in its tags (dB). */
    const val UNTAGGED = -7f
    @Volatile private var paused = true
    @Volatile private var index = -1
    /** Automix's handover putting the queue in around the song it readied: each move shifts mpv's playlist-pos (become). */
    @Volatile private var rebuilding = false
    /** When a song that wouldn't play was gone back to, and which (Mpv.Ended in listen). */
    @Volatile private var wentBackAt = 0L
    @Volatile private var wentBackTo: String? = null
    /** Held while the decks change places (become) and while a deck's move is written as the queue's place. */
    private val swap = Any()
    @Volatile private var duration = 0L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val kept = File(Home.dir, "queue.json")
    /** A place to go to once the song it's in has loaded (the queue brought back). */
    @Volatile private var pendingSeek = 0L

    /** Once libmpv's been installed: tried again, no restart. */
    fun retry() { if (mpv == null) start() }

    /** This system's way to install libmpv, from /etc/os-release's ID and ID_LIKE (Debian's name is Ubuntu's too). */
    private fun install(): String {
        val os = runCatching { File("/etc/os-release").readLines() }.getOrDefault(emptyList())
            .filter { it.startsWith("ID=") || it.startsWith("ID_LIKE=") }
            .flatMap { it.substringAfter('=').trim('"').split(' ') }
        return when {
            os.any { it == "fedora" || it == "rhel" } -> "sudo dnf install mpv-libs"
            os.any { it.startsWith("opensuse") || it == "suse" } -> "sudo zypper install libmpv2"
            os.any { it == "arch" } -> "sudo pacman -S mpv"
            os.any { it == "debian" || it == "ubuntu" } -> "sudo apt install libmpv2"
            else -> "install libmpv (often called libmpv2 or mpv-libs)"
        }
    }

    fun start() {
        // exact chosen before: PipeWire told again (its settings as it runs don't outlast its restart, nor ours)
        if (sound.value.exclusive) PipeWireRates.follow(true)
        mpv = try {
            deck(main = true)
        } catch (e: Throwable) {
            // on Linux the system's libmpv plays (it isn't carried in the app; its package asks for it, but a
            // package opened some other way may not have): said how to get it on this system
            if (!Home.mac && !Home.windows) missing.value = install()
            trouble.value = if (!Home.mac && !Home.windows) "can't play yet: ink music plays through mpv's library, and this computer hasn't it"
                else "can't play: ${e.message?.lowercase()}"
            null
        }
        mpv ?: return
        spareDeck = runCatching { deck(main = false) }.getOrNull()
        trouble.value = null
        missing.value = null
        NowPlaying.start()
        for (d in decks) {
            d.observe("pause", Mpv.FLAG)
            d.observe("playlist-pos", Mpv.INT64)
            d.observe("duration", Mpv.DOUBLE)
            d.observe("time-pos", Mpv.DOUBLE)
            // a station's stream says what it's playing (ICY), as its title
            d.observe("media-title", Mpv.STRING)
            // a YouTube song's stream found as it opens (they expire: never ahead of time)
            d.hook("on_load")
            listeners += Thread({ listen(d) }, "mpv").apply { isDaemon = true; start() }
        }
        Crossfade.start()
        // the queue as it was, once the library knows its songs (a server's come from disk in a moment)
        scope.launch {
            // (a queue of songs dropped from elsewhere comes back whole, the library or no)
            withTimeoutOrNull(10_000) { Library.songs.first { it.isNotEmpty() } }
            restore()
        }
    }

    /** A deck: mpv as ink music has it (the second silent and paused till a transition wants it). */
    private fun deck(main: Boolean): Mpv = Mpv(mapOf(
            "vid" to "no", "audio-display" to "no", "terminal" to "no", "idle" to "yes",
            "gapless-audio" to "yes",
            // even volume from the files' own tags: a record's level, a song's when it has none
            "replaygain" to if (sound.value.tagged) "album" else "no", "replaygain-clip" to "no",
            // a song with no gain anywhere: about where most of a library sits (the phone's, ReplayGain's -18 LUFS
            // from today's masters), so an untagged song isn't the odd loud one out
            "replaygain-fallback" to UNTAGGED.toString(),
            // the Mac's media keys and Now Playing are ink's own (NowPlaying.kt): mpv's, as a library, is never told the song
            "media-controls" to if (NowPlaying.ours) "no" else "yes", "input-media-keys" to if (NowPlaying.ours) "no" else "yes",
            "audio-client-name" to "ink music", "title" to "ink music",
            "ytdl" to "no", "cache" to "yes",
            "volume" to volume.value.toString(), "volume-max" to "100",
            "audio-device" to deviceNow().also { watchDevice() }, "audio-exclusive" to if (alone(sound.value)) "yes" else "no",
            "loop-playlist" to if (repeat.value == 1) "inf" else "no", "loop-file" to if (repeat.value == 2) "inf" else "no",
            // the equalizer, automix's bass (ffmpeg's filters, steered as they change)
            "af" to chain(),
            // -Dink.ao=null: silent, to try it without playing out loud
        ) + listOfNotNull(System.getProperty("ink.ao")?.let { "ao" to it }) + (if (main) emptyMap() else mapOf(
            "pause" to "yes", "volume" to "0", "media-controls" to "no", "input-media-keys" to "no",
            "loop-playlist" to "no", "loop-file" to "no",
        )))

    private fun restore() {
        try { restoring() } finally { restored = true }
    }

    // nothing written till the kept queue's been read: mpv's idle clock at start wrote an empty queue over it, and with
    // no songs on the computer (YouTube's and podcasts only) the read, 10 s on, found nothing (2026-10-31)
    @Volatile private var restored = false

    private fun restoring() {
        val o = runCatching { JSONObject(kept.readText()) }.getOrNull() ?: return
        val ids = o.optJSONArray("ids") ?: return
        val whole = o.optJSONArray("songs")
        val songs = (0 until ids.length()).mapNotNull { i ->
            Library.song(ids.optString(i)) ?: whole?.optJSONObject(i)?.let(::songOf)?.also { if (it.tube) YouTube.remember(it); if (it.station) Stations.remember(it) }
        }
        if (songs.isEmpty() || _queue.value.isNotEmpty()) return
        val at = songs.indexOfFirst { it.id == o.optString("id") }.takeIf { it >= 0 } ?: 0
        pendingSeek = if (at >= 0) o.optLong("position") else 0
        load(songs, at, go = false)
    }

    /** The queue, its song and where in it, written down (on a change, and every ten seconds playing). */
    private fun keep() {
        if (!restored) return
        val q = _queue.value
        val s = q.getOrNull(index)
        val text = written(q, s)
        scope.launch { runCatching { Home.write(kept, text) } }
    }
    private var keptAt = 0L
    private var placeAt = 0L

    /** The queue as kept: its ids, each song whole (YouTube's aren't in the library), the one playing and where. */
    private fun written(q: List<Song>, s: Song?) = JSONObject().put("ids", JSONArray(q.map { it.id }))
        .put("songs", JSONArray(q.map { if (it.tube || it.station || it.episode || Library.song(it.id) == null) it.json() else JSONObject() })).put("id", s?.id ?: "").put("position", position.value).toString()

    private fun listen(m: Mpv) {
        while (true) {
            val e = m.next()
            // the free deck: only its stream found as it opens, and its song readied (Crossfade)
            if (m !== mpv) when (e) {
                is Mpv.Hook -> {}
                is Mpv.Loaded -> { Crossfade.loaded(m); continue }
                // the song readied for a transition wouldn't open: the transition can't be
                is Mpv.Ended -> {
                    if (e.reason == 4) {
                        val id = Crossfade.readied()
                        Log.d("readied song couldn't play: ${id ?: "?"}: ${m.errorText(e.error)}")
                        // its link the other way when it comes to play
                        if (id != null && id.startsWith("y")) YouTube.playedBadly(id)
                    }
                    continue
                }
                is Mpv.Shutdown -> return
                else -> continue
            }
            when (e) {
                is Mpv.Changed -> when (e.name) {
                    "pause" -> {
                        paused = e.value as? Boolean ?: true
                        // an episode paused: where it was, kept
                        if (paused) _queue.value.getOrNull(index)?.let { Pods.keep(it, position.value, duration) }
                        tell()
                    }
                    "media-title" -> {
                        val s = _queue.value.getOrNull(index)
                        onAir.value = when {
                            s?.station != true -> null
                            // NTS's streams say only "stream": its own feed says the show instead (OnAir.nts)
                            OnAir.isNts(s.id) -> { OnAir.nts(s.id); onAir.value }
                            else -> (e.value as? String)?.takeIf { it != s.title && "://" !in it && !STREAM_FILE.containsMatchIn(it) }?.let { OnAir.parse(it, s.title) }
                        }
                    }
                    // read live, not the event's value: a handover's moves (become) left a trail of passing positions,
                    // each told to ListenBrainz as the song playing (the one 1, 2, 3 places in)
                    // only the deck playing, checked again under the handover's lock as it's written: the old deck's
                    // playlist cleared as automix hands over moves it to 0, and that read, landing just after become,
                    // put the queue back at its first song while the next one played (2026-11-16, Bronson, and a
                    // listener on reddit: three songs mixed, then the list's first again)
                    "playlist-pos" -> if (synchronized(swap) {
                            (m === mpv && !rebuilding).also { if (it) {
                            val was = index
                            index = m.get("playlist-pos")?.toIntOrNull() ?: (e.value as? Long)?.toInt() ?: -1
                            // a new song's length isn't the last one's: unknown till mpv says (preview chose a new song's taste
                            // by the song before's length, and sought past a shorter one's end, 2026-11-28)
                            if (index != was) duration = ((m.get("duration")?.toDoubleOrNull() ?: 0.0) * 1000).toLong()
                        } }
                        }) { heard.value = heard.value?.takeIf { it.id == _queue.value.getOrNull(index)?.id }; tell() }
                    "duration" -> { duration = ((e.value as? Double) ?: 0.0).times(1000).toLong(); tell() }
                    "time-pos" -> if (!casting) {
                        val ms = ((e.value as? Double) ?: 0.0).times(1000).toLong()
                        // a few times a second is plenty for a line and a clock
                        if (kotlin.math.abs(ms - position.value) >= 200 || ms < position.value) position.value = ms
                        heard(ms)
                        // how long this song has actually played (a jump isn't playing)
                        val step = ms - lastMs
                        if (!paused && step in 1..2_000) playedMs += step
                        lastMs = ms
                        if (!paused && System.currentTimeMillis() - keptAt > 10_000) { keptAt = System.currentTimeMillis(); keep() }
                        // preview: a taste of each song, then the next (Preview)
                        _queue.value.getOrNull(index)?.let { Preview.tick(it, ms, duration, paused) }
                        // an episode's place, every 15 s it plays
                        if (!paused && System.currentTimeMillis() - placeAt > 15_000) {
                            placeAt = System.currentTimeMillis()
                            _queue.value.getOrNull(index)?.takeIf { it.episode }?.let { Pods.keep(it, ms, duration) }
                        }
                    }
                }
                is Mpv.Hook -> {
                    val url = m.get("stream-open-filename").orEmpty()
                    // a YouTube or server song asked of your extensions first, when one's on (Extensions): from the first that has it
                    val ext = if (Extensions.anyOn()) Extensions.songOf(url, _queue.value) else null
                    if (!url.startsWith("ytm://") && ext == null) m.proceed(e.id)
                    // found on a thread of its own: the events (the clock, the line) go on meanwhile
                    else Thread {
                        // a YouTube song your server has plays from your server (ServerCopy), when it answers
                        if (url.startsWith("ytm://")) Server.copyOf("y" + url.removePrefix("ytm://"), _queue.value)?.let {
                            m.set("stream-open-filename", it)
                            m.proceed(e.id)
                            return@Thread
                        }
                        val small = Quality.chosen.value == Quality.SAVER
                        // YouTube's own looked up alongside while an extension's asked (not when its answer's known already)
                        val own = if (url.startsWith("ytm://") && ext != null && !Extensions.answered(ext))
                            java.util.concurrent.CompletableFuture.supplyAsync { YouTube.stream("y" + url.removePrefix("ytm://"), small = small) } else null
                        val theirs = ext?.let { runCatching { Extensions.stream(it) }.getOrNull() }
                        if (theirs != null) m.set("stream-open-filename", theirs)
                        else if (url.startsWith("ytm://")) (if (own != null) runCatching { own.get() }.getOrNull() else YouTube.stream("y" + url.removePrefix("ytm://"), small = small))
                            ?.let { m.set("stream-open-filename", it) }
                        m.proceed(e.id)
                    }.start()
                }
                is Mpv.Loaded -> {
                    // the equalizer moved while the song before played: its filters as they are now
                    if (staleChain) { staleChain = false; m.set("af", chain()) }
                    val s = _queue.value.getOrNull(index)
                    // an episode at its own speed (a song always at 1), from where you stopped in it
                    m.set("speed", if (s?.episode == true) "%.2f".format(java.util.Locale.ROOT, Podcasts.speed) else "1")
                    if (pendingSeek == 0L && s?.episode == true) Podcasts.place(s.id).takeIf { it > 5_000 }?.let { pendingSeek = it }
                    if (pendingSeek > 0) { val ms = pendingSeek; pendingSeek = 0; seek(ms) }
                    hear(m)
                }
                // a song that wouldn't play (mpv goes on to the next by itself): which, and why, kept in the log. A
                // YouTube song's link once more, the other way (YouTube.playedBadly), not skipped (2026-11-16, a
                // Windows tester: songs skipping)
                is Mpv.Ended -> if (e.reason == 4 && "audio output" in m.errorText(e.error).lowercase()) {
                    // the sound output wouldn't open: not the song's (outputFailed)
                    val at = index
                    Log.d("couldn't play: ${m.errorText(e.error)}")
                    scope.launch { outputFailed(m, at) }
                } else if (e.reason == 4) {
                    val s = _queue.value.getOrNull(index)
                    val at = index
                    // a song cut short as it opened by going back to the one before (below) says "loading failed" too:
                    // not its link's fault, and not tried again (tried 2026-11-16: two songs went back and forth)
                    val ours = System.currentTimeMillis() - wentBackAt < 4_000 && s?.id != wentBackTo
                    Log.d("couldn't play ${s?.let { "${it.id} (${if (it.tube) "youtube" else if (it.server) "server" else "file"})" } ?: "a song"}: ${m.errorText(e.error)}" +
                        if (ours) " (cut short going back)" else "")
                    if (!ours && s != null && s.tube && !casting && YouTube.playedBadly(s.id)) scope.launch {
                        // back to it once mpv's moved on (or stopped at the queue's end), if it's still the queue's
                        kotlinx.coroutines.delay(300)
                        if (_queue.value.getOrNull(at)?.id == s.id && mpv === m) {
                            Log.d("again, the other way: ${s.id}")
                            wentBackAt = System.currentTimeMillis(); wentBackTo = s.id
                            jump(at)
                        }
                    }
                }
                is Mpv.Shutdown -> return
                else -> {}
            }
        }
    }

    /**
     * What's heard, read off mpv once the song's opened (and again a moment on: a lossy stream's bitrate is known
     * once some has played). The depth is the file's own (its tags, the server's word) where known: mpv's decoder
     * hands 24-bit FLAC on as 32.
     */
    private fun hear(m: Mpv) {
        val s = _queue.value.getOrNull(index) ?: return
        // the next song asked of your extensions now (when one's on), its answer kept for its start
        Extensions.askAhead(_queue.value.getOrNull(index + 1))
        scope.launch {
            for (wait in listOf(400L, 2_600L)) {
                kotlinx.coroutines.delay(wait)
                if (_queue.value.getOrNull(index)?.id != s.id) return@launch
                val raw = m.get("audio-codec-name") ?: continue
                val codec = when {
                    raw.startsWith("pcm_") -> "wav"
                    raw == "mp3float" -> "mp3"
                    raw.startsWith("aac") -> "aac"
                    else -> raw
                }
                val format = m.get("audio-params/format").orEmpty()
                val bits = s.bits.takeIf { it > 0 } ?: Regex("\\d+").find(format)?.value?.toIntOrNull()?.takeIf { codec in Heard.LOSSLESS && it <= 24 } ?: 0
                val gain = (m.get("current-tracks/audio/replaygain-album-gain") ?: m.get("current-tracks/audio/replaygain-track-gain"))?.toFloatOrNull()
                    ?: if (s.station) null else UNTAGGED
                heard.value = Heard(
                    id = s.id, codec = codec, bits = if (codec in Heard.LOSSLESS) bits else 0,
                    rate = m.get("audio-params/samplerate")?.toIntOrNull() ?: s.rate,
                    channels = m.get("audio-params/channel-count")?.toIntOrNull() ?: 0,
                    kbps = ((m.get("audio-bitrate")?.toDoubleOrNull() ?: 0.0) / 1000).toInt(),
                    from = when { s.server -> "server"; s.tube -> "youtube"; s.station -> "station"; else -> "computer" },
                    gain = gain,
                    // an extension's stream: which of yours gave it (Extensions)
                    via = Extensions.by(s),
                )
            }
        }
    }

    /**
     * The path past the file, as mpv says it now (for the signal path): its decoder, what it decodes to ("s16",
     * "s32", "floatp"), what it hands the system (format, rate, channels), the system's sound (mpv's name for it:
     * "coreaudio", "wasapi", "pipewire", "pulse", "alsa"), and the output (as it's called; "" for the system's choice).
     */
    data class Out(val decoder: String, val decoded: String, val format: String, val rate: Int, val channels: Int, val ao: String, val device: String)

    fun out(): Out? {
        val m = mpv ?: return null
        val chosen = m.get("audio-device").orEmpty()
        val device = if (chosen == "auto" || chosen.isEmpty()) "" else outputs().firstOrNull { it.first == chosen }?.second?.ifEmpty { chosen } ?: chosen
        return Out(
            decoder = m.get("current-tracks/audio/decoder-desc").orEmpty(),
            decoded = m.get("audio-params/format").orEmpty(),
            format = m.get("audio-out-params/format").orEmpty(),
            rate = m.get("audio-out-params/samplerate")?.toIntOrNull() ?: 0,
            channels = m.get("audio-out-params/channel-count")?.toIntOrNull() ?: 0,
            ao = m.get("current-ao").orEmpty(),
            device = device,
        )
    }

    /**
     * The app's volume (0 to 100), kept; on a speaker, the speaker's. [keep] false: while the line's dragged, heard at
     * once and written down when it's let go (2026-11-15, a tester: it waited for the release, then "a noticeable sudden
     * drop or increase in decibels"). Each change glides there over ~100 ms, never a step.
     */
    fun volume(v: Int, keep: Boolean = true) {
        val to = v.coerceIn(0, 100)
        if (casting) { if (keep) Casting.setVolume(to / 100f); return }
        volume.value = to
        if (muted.value && to > 0) mute(false)
        glide(to)
        // written once, the latest, when the changes pause: a write per notch ran side by side and the last to land could be an
        // earlier value (a wheel sweep left a middle one; on Windows a write refused by a scanner was lost, so the old one stayed)
        if (keep) { saving?.cancel(); saving = scope.launch { kotlinx.coroutines.delay(250); runCatching { Home.write(File(Home.dir, "volume"), volume.value.toString()) } } }
    }

    private var saving: kotlinx.coroutines.Job? = null

    private var gliding: kotlinx.coroutines.Job? = null

    /** The playing deck's volume moved to [to] in small steps (none while a crossfade holds the volume). */
    private fun glide(to: Int) {
        gliding?.cancel()
        gliding = scope.launch {
            val m = mpv ?: return@launch
            val from = m.get("volume")?.toDoubleOrNull() ?: to.toDouble()
            val steps = 6
            for (i in 1..steps) {
                if (Crossfade.fading) return@launch
                m.set("volume", "%.2f".format(java.util.Locale.ROOT, from + (to - from) * i / steps))
                kotlinx.coroutines.delay(16)
            }
        }
    }

    fun mute(on: Boolean = !muted.value) { muted.value = on; decks.forEach { it.set("mute", if (on) "yes" else "no") } }

    /** Repeat's next step: off, all, one. */
    fun repeat() {
        val r = (repeat.value + 1) % 3
        repeat.value = r
        mpv?.set("loop-playlist", if (r == 1) "inf" else "no")
        mpv?.set("loop-file", if (r == 2) "inf" else "no")
        runCatching { File(Home.dir, "repeat").let { if (r == 0) it.delete() else it.writeText(r.toString()) } }
    }

    /** Shuffle on (the songs after this one in another order) or off (back to the queue's own order). */
    fun shuffle() {
        val on = !shuffle.value
        shuffle.value = on
        runCatching { File(Home.dir, "shuffle").let { if (on) it.writeText("") else it.delete() } }
        if (casting) return
        val q = _queue.value
        if (q.isEmpty() || index < 0) return
        val rest = if (on) { unshuffled = q; q.drop(index + 1).shuffled() } else {
            // the queue's own order on from the song playing
            val own = unshuffled ?: return
            unshuffled = null
            val at = own.indexOfFirst { it.id == q[index].id }
            val played = q.take(index + 1).map { it.id }.toSet()
            (if (at >= 0) own.drop(at + 1) else own).filter { it.id !in played } + q.drop(index + 1).filter { s -> own.none { it.id == s.id } }
        }
        reorder(rest)
    }

    /** Up next, after the one playing, these in this order (a mix laid out once it's read: TempoMixes' waves). */
    internal fun upNext(rest: List<Song>) { if (!casting) reorder(rest) }

    /** The songs after the one playing replaced by these (mpv's playlist with them). */
    private fun reorder(rest: List<Song>) {
        val m = mpv ?: return
        val q = _queue.value
        for (i in q.size - 1 downTo index + 1) m.command("playlist-remove", i.toString())
        rest.forEach { m.command("loadfile", where(it), "append") }
        _queue.value = q.take(index + 1) + rest
        radioFrom = null
        keep()
    }

    // the server told what's playing, and that it was heard once it has played half, or four minutes
    // (as the phone does, and Last.fm counts); Navidrome passes it on to its own scrobbling
    private var toldNow: String? = null
    private var counted: String? = null
    private var toldTube: String? = null

    private fun heard(ms: Long) {
        // private listening: nothing told
        if (Private.on.value) return
        val n = _now.value ?: return
        val s = n.song
        // a YouTube song 30 s in: told to your history there, signed in (as its own app does)
        if (s.tube && ms >= 30_000 && toldTube != s.id) { toldTube = s.id; TubeAccount.played(s) }
        if (counted == s.id || n.duration <= 0 || s.station || s.episode) return
        if (ms >= n.duration / 2 || ms >= 240_000) {
            counted = s.id
            if (s.server) Server.scrobble(s.id, true)
            val at = System.currentTimeMillis() - ms
            scope.launch { val said = said(s, n.duration); ListenBrainz.listened(Home.dir, said, at); LastFm.listened(Home.dir, said, at) }
        }
    }

    /** A song as ListenBrainz and Last.fm are told it. */
    private fun said(s: Song, length: Long) =
        ListenBrainz.Said(s.title, s.artist, s.album, length, s.track, s.id.takeIf { s.tube }?.removePrefix("y"))

    // the song playing as History will write it: since when, and how long it has played
    private var timing: Song? = null
    private var timingAt = 0L
    @Volatile private var playedMs = 0L
    @Volatile private var lastMs = 0L
    @Volatile private var timingLength = 0L

    /** The song before written down as heard (30 s or more), and the clock started for this one. */
    // one at a time: tell() runs on each deck's listener and on automix's thread, and two seeing the song change at
    // once each wrote the one before to History (2026-11-16: 28 lines in Bronson's heard.jsonl twice, at and ms alike)
    private val timingLock = Any()
    private fun timeSong(s: Song?) = synchronized(timingLock) { timeSongNow(s) }
    private fun timeSongNow(s: Song?) {
        if (s?.id == timing?.id) return
        // an episode left (on to the next, or played out): where it got to kept
        timing?.takeIf { it.episode }?.let { Pods.keep(it, lastMs, timingLength) }
        timing?.takeIf { !it.station && !it.episode && !Private.on.value }?.let { t -> History.add(History.Heard(timingAt, t.id, t.title, t.artist, t.album, t.albumId, playedMs)) }
        // one of similar's left inside half a minute: its artist heard less of for the session (Radio.skipped)
        timing?.takeIf { it.id in fromRadio && !it.station && playedMs in 1 until 30_000 }?.let { Radio.skipped(it.artist) }
        // your frequency: how the song went, and one left at once finds what's waiting again with that in mind
        timing?.let { t ->
            val steer = YourFrequency.playing() && !t.station && playedMs in 1 until 30_000
            YourFrequency.heard(t, playedMs)
            if (steer) scope.launch { frequencyAgain() }
        }
        timing = s; timingAt = System.currentTimeMillis(); playedMs = 0; lastMs = 0; timingLength = s?.duration ?: 0
    }

    /** Radio: when the queue's down to its last song, more like it at its end (a setting, on at first). */
    val radio = MutableStateFlow(runCatching { !File(Home.dir, "radio-off").exists() }.getOrDefault(true))
    // songs radio added: not seeds for its next round while there are songs you chose; and the last seed asked
    private val fromRadio = java.util.Collections.synchronizedSet(HashSet<String>())
    @Volatile private var radioFrom: String? = null

    /** Where radio's songs come from: online, offline, or both (Radio.Mode; kept). */
    val radioMode = MutableStateFlow(runCatching { Radio.Mode.valueOf(File(Home.dir, "radio-mode").readText().trim()) }.getOrDefault(Radio.Mode.BOTH))
    fun radioMode(m: Radio.Mode) {
        radioMode.value = m
        runCatching { File(Home.dir, "radio-mode").writeText(m.name) }
        radioFrom = null
    }

    fun radio(on: Boolean) {
        radio.value = on
        runCatching { File(Home.dir, "radio-off").let { if (on) it.delete() else it.writeText("") } }
        radioFrom = null
        topUp()
    }

    /**
     * Your frequency, steered: its songs waiting after the next one taken off, and more found at once (YourFrequency.more
     * reads what you've just done).
     */
    fun frequencyAgain() {
        if (!YourFrequency.playing() || casting) return
        val keep = index + 2
        YourFrequency.passed(_queue.value.drop(keep))
        while (_queue.value.size > keep) remove(_queue.value.size - 1)
        radioFrom = null
        topUp()
    }

    /**
     * Your frequency retuned (its dial clicked, dragged or wheeled while it plays): all that's waiting let go (to passed by),
     * songs for the new tuning found and the first of them played at once (2026-11-28, a tester: a click on the dial did
     * nothing they could hear, the song playing played on, and STOP was the only way to the new tuning).
     */
    @Volatile private var retuning = false
    fun frequencyRetune() {
        if (!YourFrequency.playing() || casting) return
        YourFrequency.passed(_queue.value.drop(index + 1))
        while (_queue.value.size > index + 1) remove(_queue.value.size - 1)
        retuning = true; YourFrequency.starting.value = true; tuning++
        radioFrom = null
        topUp()
        // nothing asked after all (the queue as it was): not left saying FINDING
        if (retuning) { retuning = false; YourFrequency.starting.value = false }
    }
    /** Each retune's count: a round found for the tuning before it is let go. */
    @Volatile private var tuning = 0

    private fun topUp() {
        val q = _queue.value
        // casting, where the speaker is (this computer's own player waits, paused)
        val index = if (casting) _now.value?.index ?: -1 else index
        // your frequency never ends: it chooses what comes, radio on or off
        val frequency = YourFrequency.playing()
        if ((!radio.value && !frequency) || q.isEmpty() || index < 0 || index < q.size - 2) return
        val last = q.last()
        // a station plays on forever: nothing to follow it
        if (last.station) return
        // nor after an episode: radio's songs aren't what follows a podcast
        if (last.episode) return
        if (radioFrom == last.id) return
        radioFrom = last.id
        fun seed(s: Song) = Radio.Seed(s.id, s.title, s.artist)
        // the last song, and the last two before it you chose (radio's own passed over): where the vibe is
        val chosen = q.dropLast(1).asReversed().filter { it.id !in fromRadio && it.id != last.id }.distinctBy { it.id }.take(2)
        val seeds = listOf(seed(last)) + chosen.map(::seed)
        val queued = q.flatMap { listOf(it.id, Radio.key(it.title, it.artist)) }.toHashSet()
        // this round the retune's own (one already under way finds for the old tuning, and lets its songs go)
        val retuned = retuning.also { retuning = false }
        val tuned = tuning
        scope.launch {
            // a mix's queue (its first song the mix's): radio keeps to its tempo
            val more = if (frequency) runCatching { YourFrequency.more(q, index, queued) }.onFailure { Log.d("frequency: more: $it") }.getOrDefault(emptyList())
                else Radio.after(seeds, queued, TempoMixes.keeping(q.firstOrNull()?.id), radioMode.value)
            if (retuned) YourFrequency.starting.value = false
            if (more.isEmpty() || (!radio.value && !frequency) || _queue.value.lastOrNull()?.id != last.id || tuned != tuning) return@launch
            fromRadio += more.map { it.id }
            // on a speaker: to its queue
            if (casting) return@launch javax.swing.SwingUtilities.invokeLater { Casting.extend(more) }
            val m = mpv ?: return@launch
            _queue.value = _queue.value + more
            more.forEach { m.command("loadfile", where(it), "append") }
            keep()
            // retuned: straight to the first of the new tuning's
            if (retuned) _queue.value.indexOfFirst { it.id == more.first().id }.takeIf { it > index }?.let { at -> javax.swing.SwingUtilities.invokeLater { jump(at) } }
        }
    }

    private fun tell() {
        if (casting) return
        val q = _queue.value
        val s = q.getOrNull(index)
        timeSong(s)
        topUp()
        _now.value = s?.let { Now(it, index, !paused, duration.takeIf { d -> d > 0 } ?: it.duration) }
        if (s != null && s.id == timing?.id && duration > 0) timingLength = duration
        if (s != null && !s.station && !s.episode && toldNow != "${s.id}/$index" && !paused && !Private.on.value) {
            toldNow = "${s.id}/$index"; counted = null
            if (s.server) Server.scrobble(s.id, false)
            val said = said(s, duration.takeIf { it > 0 } ?: s.duration)
            scope.launch { ListenBrainz.playingNow(Home.dir, said); LastFm.playingNow(Home.dir, said) }
        }
        if (s != null) keep()
    }

    /** Radio from a song: it plays, and more like it follow as the queue runs out (radio on). */
    fun startRadio(s: Song) { if (!radio.value) radio(true); play(listOf(s)) }

    /** More after a song already playing (a mix's own songs, once they're read), if it's still the one playing. */
    fun follow(s: Song, songs: List<Song>) {
        if (casting) return Casting.extend(songs)
        val m = mpv ?: return
        if (_queue.value.getOrNull(index)?.id != s.id) return
        val there = _queue.value.map { it.id }.toSet()
        val more = songs.filter { it.id !in there }
        _queue.value = _queue.value + more
        more.forEach { m.command("loadfile", where(it), "append") }
        keep()
    }

    /** These songs, from `start`: the queue they become. */
    fun play(songs: List<Song>, start: Int = 0) {
        // something else played after a mix: the transition it lent given back (Crossfade.lend)
        Crossfade.giveBack()
        // a speaker chosen: there
        Casting.on.value?.let { to -> return Casting.play(to, songs, start, 0L) }
        pendingSeek = 0
        unshuffled = null
        if (shuffle.value && songs.size > 2) {
            // shuffled: the one chosen first (or any, from the start), the rest in another order
            val first = songs[start.coerceIn(songs.indices)]
            unshuffled = songs
            return load(listOf(first) + (songs - first).shuffled(), 0, go = true)
        }
        load(songs, start, go = true)
    }

    // ---- casting: a speaker plays, this computer's player waits, paused, and shows the speaker's song ----

    @Volatile private var casting = false
    @Volatile private var castPos = 0L
    @Volatile private var castAt = 0L
    @Volatile private var castMoving = false
    /** The queue this computer's player holds while a speaker plays (shown again if the cast's lost). */
    private var waiting: List<Song> = emptyList()
    private var ticking: kotlinx.coroutines.Job? = null

    /** A speaker takes the queue: this computer pauses, and up next is what the speaker was handed. */
    fun pauseHere(handed: List<Song>) {
        if (!casting) waiting = _queue.value
        casting = true
        Crossfade.settle()
        mpv?.set("pause", "yes")
        _queue.value = handed
        // the speaker says where it is when it changes; between, the clock runs on here
        ticking?.cancel()
        ticking = scope.launch {
            while (casting) {
                if (castMoving) position.value = castPos + (SystemClock.elapsedRealtime() - castAt)
                kotlinx.coroutines.delay(500)
            }
        }
    }

    /** What the speaker says it plays. */
    fun showCast(n: app.ink.music.Now) {
        if (!casting) return
        castPos = n.position; castAt = n.at; castMoving = n.moving
        position.value = n.position
        _now.value = Now(n.song, n.index, n.playing, n.duration)
        topUp()
    }

    /** Up next while casting: the speaker's queue. */
    fun showCastQueue(songs: List<Song>) { if (casting) _queue.value = songs }

    /** Casting over: this computer's own player shows again, where it waited. */
    fun castEnded() {
        casting = false
        ticking?.cancel()
        val m = mpv ?: return
        _queue.value = waiting
        index = m.get("playlist-pos")?.toIntOrNull() ?: -1
        tell()
    }

    /** Back from a speaker: its queue here, from the song it was on, where it was; playing if it was. */
    fun takeBack(songs: List<Song>, start: Int, at: Long, go: Boolean) { pendingSeek = at; load(songs, start, go) }

    private fun load(songs: List<Song>, start: Int, go: Boolean) {
        val m = mpv ?: return
        if (songs.isEmpty()) return
        Crossfade.settle()
        stoppedAt = -1
        _queue.value = songs
        m.command("stop")
        m.command("playlist-clear")
        m.set("pause", if (go) "no" else "yes")
        songs.forEach { m.command("loadfile", where(it), "append") }
        position.value = 0
        m.set("playlist-pos", start.coerceIn(songs.indices).toString())
    }

    /** After the song playing (nothing playing: plays it). */
    fun playNext(s: Song) {
        // on a speaker: after the speaker's song
        if (casting) return Casting.playNext(s)
        val m = mpv ?: return
        if (_queue.value.isEmpty() || index < 0) return play(listOf(s))
        _queue.value = _queue.value.toMutableList().apply { add(index + 1, s) }
        m.command("loadfile", where(s), "insert-next")
        keep()
    }

    /** Into the queue at `at` (a mix's arc, Mixes: each song read put where its tempo goes): appended, moved there. */
    fun insert(s: Song, at: Int) {
        if (casting) return Casting.extend(listOf(s))
        val m = mpv ?: return
        if (_queue.value.isEmpty() || index < 0) return play(listOf(s))
        val i = at.coerceIn(index + 1, _queue.value.size)
        _queue.value = _queue.value.toMutableList().apply { add(i, s) }
        m.command("loadfile", where(s), "append")
        if (i < _queue.value.size - 1) m.command("playlist-move", (_queue.value.size - 1).toString(), i.toString())
        keep()
    }

    /** At the queue's end (nothing playing: plays it). */
    fun add(s: Song) {
        if (casting) return Casting.extend(listOf(s))
        val m = mpv ?: return
        if (_queue.value.isEmpty() || index < 0) return play(listOf(s))
        _queue.value = _queue.value + s
        m.command("loadfile", where(s), "append")
        keep()
    }

    /** The queue's `i`th song, from its start. */
    fun jump(i: Int) {
        if (casting) return Casting.jump(i)
        val m = mpv ?: return
        if (i !in _queue.value.indices) return
        stoppedAt = -1
        Crossfade.settle()
        m.set("playlist-pos", i.toString())
        m.set("pause", "no")
    }

    /**
     * A queued song moved from `from` to `to` (up next dragged into its order, 2026-11-10); the one playing plays on.
     * mpv's playlist-move puts it in the place of the entry at its second index, so one moved down goes before `to + 1`.
     */
    fun move(from: Int, to: Int) {
        // a speaker's queue is fixed but for its end
        if (casting) return
        val m = mpv ?: return
        val q = _queue.value
        if (from !in q.indices || to !in q.indices || from == to) return
        _queue.value = q.toMutableList().apply { add(to, removeAt(from)) }
        m.command("playlist-move", from.toString(), (if (from < to) to + 1 else to).toString())
        keep()
    }

    /** The queue's `i`th song out of it (the one playing: on to the next). */
    fun remove(i: Int) {
        // a speaker's queue is fixed but for its end
        if (casting) return
        val m = mpv ?: return
        if (i !in _queue.value.indices) return
        if (i == index) Crossfade.settle()
        _queue.value = _queue.value.toMutableList().apply { removeAt(i) }
        m.command("playlist-remove", i.toString())
        keep()
    }

    /** Where a song plays from: its file, or the server's stream. */
    internal fun where(s: Song) = when {
        // kept on the computer: from there, no signal needed (Offline)
        Offline.file(s.id) != null -> Offline.file(s.id)!!.path
        s.server -> Server.playing(s).orEmpty()
        s.tube -> "ytm://" + s.id.removePrefix("y")
        s.station -> s.path
        // an episode: its link (mpv reads it as it plays, and seeks in it)
        else -> s.path
    }

    /**
     * Pause and play, eased, as the phone's are (2026-11-17, a tester: a pause "far too abrupt"): the sound down to nothing
     * over a quarter second before it stops, and up from nothing over a third as it goes again, on an equal-power curve.
     * Asked again mid-fade, the newer wins (a pause on its way called off by play, the sound brought back from where it is).
     */
    fun toggle() {
        Crossfade.settle()
        if (casting) return Casting.toggle()
        val m = mpv ?: return
        // stopped as the output wouldn't open: tried again from that song
        stoppedAt.takeIf { it >= 0 }?.let { return jump(it) }
        val to = volume.value.toDouble()
        val going = easing?.isActive == true && easeTo > 0
        val pausing = if (easing?.isActive == true) going else !isPaused()
        easing?.cancel(); gliding?.cancel()
        easeTo = if (pausing) 0 else 1
        easing = scope.launch {
            val from = m.get("volume")?.toDoubleOrNull() ?: to
            fun at(v: Double) = m.set("volume", "%.2f".format(java.util.Locale.ROOT, v))
            val ms = if (pausing) 250L else 350L
            val start = System.currentTimeMillis()
            // played from a pause: up from nothing; from a pause's fade on its way: from where it's got to
            val wasPaused = isPaused()
            if (!pausing) { if (wasPaused) at(0.0); m.set("pause", "no") }
            val begin = if (!pausing && (wasPaused || from > to)) 0.0 else from
            while (true) {
                val t = ((System.currentTimeMillis() - start) / ms.toDouble()).coerceIn(0.0, 1.0)
                val k = kotlin.math.sin(t * Math.PI / 2)
                at(if (pausing) begin * (1 - k) else begin + (to - begin) * k)
                if (t >= 1.0) break
                kotlinx.coroutines.delay(16)
            }
            if (pausing) { m.set("pause", "yes"); at(to) }
        }
    }
    private var easing: kotlinx.coroutines.Job? = null
    @Volatile private var easeTo = 0

    fun next() { Crossfade.settle(); if (casting) return Casting.next(); mpv?.command("playlist-next") }

    /** Back: to the song's start, or (in its first seconds) the one before. */
    fun previous() {
        if (casting) return Casting.previous()
        Crossfade.settle()
        val m = mpv ?: return
        if (position.value > 3_000 || index <= 0) seek(0) else m.command("playlist-prev")
    }

    fun seek(ms: Long) { Preview.moved(); seekTo(ms) }

    /** A seek of the app's own (preview's taste): not taken as the listener's. */
    internal fun seekTo(ms: Long) {
        Crossfade.settle()
        position.value = ms
        if (casting) { castPos = ms; castAt = SystemClock.elapsedRealtime(); return Casting.seek(ms) }
        mpv?.command("seek", "%.3f".format(java.util.Locale.ROOT, ms / 1000.0), "absolute")
        NowPlaying.moved()
        // A phone taking over before the next clock update needs the new position, even while paused.
        SyncHub.publish()
    }

    /** An episode's speed (1 to 2, or .8), kept for every episode after. */
    fun speed(v: Float) {
        Podcasts.speed = v
        if (_queue.value.getOrNull(index)?.episode == true) mpv?.set("speed", "%.2f".format(java.util.Locale.ROOT, v))
    }

    fun stop() {
        YourFrequency.stopped()
        Crossfade.settle()
        stoppedAt = -1
        mpv?.command("stop")
        _queue.value = emptyList()
        _now.value = null
        heard.value = null
        // remembered: the next start opens with nothing playing, as the phone does
        keep()
    }

    // ---- the two decks, for Crossfade ----

    internal fun active() = mpv
    internal fun spare() = spareDeck
    internal fun index() = index
    internal fun position() = position.value
    internal fun length() = duration
    internal fun isPaused() = paused
    /** Whether this computer plays (not a speaker). */
    internal fun mixable() = !casting && mpv != null && spareDeck != null

    /**
     * The handover: the readied deck, its song sounding, is the player now, at the queue's `at`: the queue around its
     * song again (it was readied with that one alone), repeat as set; the other deck, its song fading, let be.
     */
    internal fun become(b: Mpv, at: Int) {
        val a = mpv ?: return
        val q = _queue.value
        synchronized(swap) {
            rebuilding = true
            mpv = b; spareDeck = a
            index = at
            duration = ((b.get("duration")?.toDoubleOrNull() ?: 0.0) * 1000).toLong()
            paused = false
            // the songs before it, each put in ahead of it; then the ones after
            for (j in 0 until at) { b.command("loadfile", where(q[j]), "append"); b.command("playlist-move", (j + 1).toString(), j.toString()) }
            for (j in at + 1 until q.size) b.command("loadfile", where(q[j]), "append")
            rebuilding = false
        }
        b.set("loop-playlist", if (repeat.value == 1) "inf" else "no")
        b.set("loop-file", if (repeat.value == 2) "inf" else "no")
        // the system's media keys follow the deck that plays (mpv's own, where they're mpv's)
        if (!NowPlaying.ours) { a.set("media-controls", "no"); a.set("input-media-keys", "no"); b.set("media-controls", "yes"); b.set("input-media-keys", "yes") }
        heard.value = null
        hear(b)
        tell()
        NowPlaying.moved()
    }

    // ---- the filters in mpv's chain: the equalizer's bands, automix's bass held back for a moment ----

    @Volatile private var staleChain = false

    private fun chain(): String {
        val parts = mutableListOf<String>()
        // exact: nothing between the file and the output (automix rests then too: one deck)
        if (sound.value.exclusive) return ""
        // automix: the bass held back or handed across (highpass@bass), and the filter fade's top closing or, beats
        // matched, the new one's opening (lowpass@top); both wide open outside a blend
        if (Crossfade.mode.value == Crossfade.AUTOMIX) { parts += "highpass@bass=f=10"; parts += "lowpass@top=f=20000" }
        val eq = Eq.state.value
        if (eq.on) parts += Eq.filters(eq.levels)
        // measured: each song brought to the level chosen as it plays, the loud down and the quiet up
        sound.value.takeIf { it.measured }?.let { parts += "loudnorm=I=${it.target}:TP=-1.5:LRA=11" }
        return if (parts.isEmpty()) "" else "@ink:lavfi=[${parts.joinToString(",")}]"
    }

    /** The chain set again on a deck (one not playing, or as a song opens: no moment lost). */
    internal fun chainOn(m: Mpv) { m.set("af", chain()) }

    /** The chain changed in kind (a filter more or less): set again on both. */
    internal fun rechain() { val c = chain(); decks.forEach { it.set("af", c) } }

    /**
     * The equalizer as it is now: turned on or off, the chain made again; a band moved, steered where it is (no reload,
     * no gap), and the chain as written made right as the next song opens.
     */
    private var eqOn = Eq.state.value.on
    fun equalize(s: Eq.State) {
        if (s.on != eqOn) { eqOn = s.on; return rechain() }
        if (!s.on) return
        for (m in decks) {
            m.command("af-command", "ink", "volume", "%.2fdB".format(java.util.Locale.ROOT, Eq.preamp(s.levels)), "volume@eqpre")
            s.levels.forEachIndexed { i, mb -> m.command("af-command", "ink", "g", "%.2f".format(java.util.Locale.ROOT, mb / 100.0), "equalizer@eq$i") }
        }
        staleChain = true
        spareDeck?.takeIf { Crossfade.fading.not() }?.let { if (it.get("idle-active") == "yes") chainOn(it) }
    }

    fun close() {
        timeSong(null)
        // where it was, written now (not on another thread: the app's about to go)
        _queue.value.getOrNull(index)?.let { s ->
            runCatching { Home.write(kept, written(_queue.value, s)) }
        }
        // mpv let go only once the listener's out of mpv_wait_event: destroying it meanwhile hung for good (Linux, Win+Q,
        // 2026-10-29). Told to quit, it says shutdown and the listener returns; if it never does, the process ends anyway
        Crossfade.settle()
        decks.zip(listeners).forEach { (m, l) ->
            runCatching { m.command("quit") }
            l.join(2000)
            if (!l.isAlive) m.close()
        }
        mpv = null; spareDeck = null
    }
}


/**
 * Exact on Linux (2026-11-24): PipeWire runs every output at one rate (48 kHz unless told otherwise) and resamples the
 * rest, so a 44.1 kHz song reached a USB DAC as 48. Exact lets PipeWire follow each song's own rate: its allowed rates
 * set wide while exact is on (pw-metadata, PipeWire's own settings as it runs; nothing written, gone at its restart),
 * so with ink music the only thing playing, the DAC is clocked at the song's rate. What they were is put back after.
 * Its float mix leaves 16 and 24-bit samples as they are, the volume at 100.
 */
object PipeWireRates {
    private const val WIDE = "[ 44100 48000 88200 96000 176400 192000 352800 384000 ]"
    @Volatile private var was: String? = null
    private val hooked = java.util.concurrent.atomic.AtomicBoolean(false)
    /** Following each song's rate now (exact on, PipeWire there and told). */
    @Volatile var following = false; private set

    private fun meta(vararg a: String): String? = runCatching {
        val p = ProcessBuilder(listOf("pw-metadata", "-n", "settings", "0") + a).redirectErrorStream(true).start()
        val out = p.inputStream.bufferedReader().readText()
        if (p.waitFor(3, java.util.concurrent.TimeUnit.SECONDS) && p.exitValue() == 0) out else null
    }.getOrNull()

    fun follow(on: Boolean) {
        if (!Home.linux) return
        Thread {
            if (on) {
                val now = meta("clock.allowed-rates")?.let { Regex("value:'([^']*)'").find(it)?.groupValues?.get(1) } ?: return@Thread
                if (was == null) was = now
                following = meta("clock.allowed-rates", WIDE) != null
                Log.d("output: pipewire follows each song's rate (was $now)")
                // put back as ink music quits
                if (hooked.compareAndSet(false, true)) Runtime.getRuntime().addShutdownHook(Thread { was?.let { meta("clock.allowed-rates", it) } })
            } else {
                was?.let { meta("clock.allowed-rates", it) }
                was = null; following = false
            }
        }.apply { isDaemon = true }.start()
    }
}
