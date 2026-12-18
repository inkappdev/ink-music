package app.ink.music

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileNotFoundException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest

/** One sung line: when it starts (ms into the song; -1 for words with no times) and its words. */
data class Line(val at: Long, val words: String, val parts: List<Pair<Long, String>> = emptyList(), val translation: String = "", val roman: String = "")

/**
 * Synced lyrics from lrclib, as ink has them (the phone's Lyrics.kt, its Android parts the desktop's way); a song
 * lrclib has only plain (untimed) words for, those, read as they are. Where lrclib has none, YouTube Music's
 * (timed by Musixmatch for song uploads). Answers are cached on disk; lrclib being unreachable is not an answer, so
 * that song is asked again after a minute.
 */
object Lyrics {
    const val LEAD = 250L   // show a line this much early: reading lags hearing

    private val _on = MutableStateFlow(true)
    val on: StateFlow<Boolean> = _on

    private val dir = File(Home.cache, "lyrics")
    private val off = File(Home.dir, "lyrics-off")
    private val retry = java.util.concurrent.ConcurrentHashMap<String, Long>()   // key -> when lrclib may be asked again

    fun start() { _on.value = !off.exists(); under.value = runCatching { underFile.readText().trim() }.getOrNull()?.takeIf { it in UNDERS } ?: UNDER_NOTHING }

    /**
     * What's under each sung line (2026-11-16, after Mornye's lyrics, as the phone's): nothing, its English, or how it
     * sounds in Latin letters, where Better Lyrics has them (a song in another language).
     */
    val under = MutableStateFlow(UNDER_NOTHING)
    const val UNDER_NOTHING = "nothing"; const val UNDER_ENGLISH = "english"; const val UNDER_SOUND = "how it sounds"
    val UNDERS = listOf(UNDER_NOTHING, UNDER_ENGLISH, UNDER_SOUND)
    private val underFile = File(Home.dir, "lyrics-under")
    fun under(what: String) { under.value = what; runCatching { underFile.writeText(what) } }
    /** The words under a line, as chosen ("" for none). */
    fun underOf(l: Line): String = when (under.value) { UNDER_ENGLISH -> l.translation; UNDER_SOUND -> l.roman; else -> "" }.let { if (it.equals(l.words, true)) "" else it }

    fun toggle() {
        _on.value = !_on.value
        runCatching { if (_on.value) off.delete() else off.writeText("") }
    }

    /** Bumped when you keep or let go of a song's words ([keep]): the player reads its lines again. */
    val changed = MutableStateFlow(0)

    private fun baseOf(artist: String, title: String) = File(dir, sha1("${artist.split(',').first().trim()}|$title"))

    /**
     * Words you found or typed for a song (#21, the phone's): lrc (timed) or plain, shown in place of any found; blank lets
     * them go, back to what's found.
     */
    fun keep(artist: String, title: String, words: String) {
        val own = File("${baseOf(artist, title).path}.own")
        runCatching { if (words.isBlank()) own.delete() else { dir.mkdirs(); own.writeText(words.trim()) } }
        changed.value++
    }

    /** The words you kept for a song, if you did. */
    fun own(artist: String, title: String): String? = runCatching { File("${baseOf(artist, title).path}.own").readText() }.getOrNull()

    /** One of lrclib's answers to a search: its song, and its words, timed (lrc) or plain. */
    data class Hit(val title: String, val artist: String, val album: String, val seconds: Long, val synced: String, val plain: String)

    /** lrclib searched for what's typed (any words of the song's name, its artist's); null: lrclib not reached. */
    suspend fun search(query: String): List<Hit>? = withContext(Dispatchers.IO) {
        val body = runCatching { get("https://lrclib.net/api/search?q=" + URLEncoder.encode(query.trim(), "UTF-8")) }.getOrNull() ?: return@withContext null
        val a = runCatching { JSONArray(body) }.getOrNull() ?: return@withContext null
        (0 until a.length()).mapNotNull { a.optJSONObject(it) }.map { o ->
            fun str(k: String) = o.optString(k).takeIf { it != "null" }.orEmpty()
            Hit(str("trackName"), str("artistName"), str("albumName"), o.optDouble("duration", 0.0).toLong(), str("syncedLyrics"), str("plainLyrics"))
        }.filter { it.synced.isNotBlank() || it.plain.isNotBlank() }
    }

    /** A song's own words (#21, #22, the phone's): the server's, else its file's tags; "" none; null: the server out of reach. */
    private fun fileWords(s: Song): String? = when {
        s.station || s.episode || s.tube -> ""
        s.server -> Server.lyrics(s) ?: Offline.file(s.id)?.inputStream()?.buffered()?.use(TagWords::read)
        else -> runCatching { File(s.path).inputStream().buffered().use(TagWords::read) }.getOrNull() ?: ""
    }

    /** The song's lines (synced, or else untimed: at -1); empty when there are none; null when lrclib couldn't be reached. */
    suspend fun of(t: Song): List<Line>? = withContext(Dispatchers.IO) {
        val base = baseOf(t.artist, t.title)
        // yours first: words you found or typed for it
        runCatching { File("${base.path}.own").readText() }.getOrNull()?.let { return@withContext parse(it).ifEmpty { plain(it) } }
        // then the file's own: asked once a song, timed ones before any found online, untimed ones only where none are
        // ".file2" since the server gives its words word by word where it times them (ServerWords, 2026-12-18): a song
        // asked before is asked once more
        val file = File("${base.path}.file2")
        if (!file.exists()) runCatching { fileWords(t) }.getOrNull()?.let { runCatching { dir.mkdirs(); file.writeText(it) } }
        val fileWords = runCatching { file.readText() }.getOrNull().orEmpty()
        parse(fileWords).takeIf { it.isNotEmpty() }?.let { return@withContext it }
        val found = online(t, base)
        if (found.isNullOrEmpty() && fileWords.isNotBlank()) plain(fileWords) else found
    }

    /** Better Lyrics, lrclib, YouTube Music's, in turn. */
    private suspend fun online(t: Song, base: File): List<Line>? {
        val artist = t.artist.split(',').first().trim()
        val key = "$artist|${t.title}"
        val lrc = File("${base.path}.lrc")
        val asked = File("${base.path}.yt")   // YouTube Music asked too (when lrclib had none)
        // Better Lyrics asked (word by word, when it has them); ".bl2" since it's read for each line's English and sound
        // too, so a song asked before is asked once more for them
        val better = File("${base.path}.bl2")
        val underKept = File("${base.path}.under")   // each line's English and sound, by when it's sung
        // word by word first, where Better Lyrics has the song (asked once a song, words kept before it too). Not
        // without its length: Better Lyrics answers none without it, and that was kept as asked (as the phone's)
        val seconds = t.duration / 1000
        if (!better.exists() && seconds > 0) {
            val timed = BetterLyrics.of(t.title, artist, seconds, AGENT)
            if (timed != null) runCatching { dir.mkdirs(); better.writeText("") }
            if (!timed.isNullOrEmpty()) {
                val lines = timed.map { Line(it.at, it.words, it.parts, it.translation, it.roman) }
                runCatching {
                    lrc.writeText(lrcOf(lines))
                    if (lines.any { it.translation.isNotEmpty() || it.roman.isNotEmpty() }) underKept.writeText(org.json.JSONArray(lines.map {
                        org.json.JSONObject().put("at", it.at).put("en", it.translation).put("ro", it.roman) }).toString())
                }
                return lines
            }
        }
        if (lrc.exists()) runCatching { lrc.readText() }.getOrNull()?.let { text ->
            // lrclib had none, and YouTube wasn't asked then (kept before 2026-10-27): asked now, once
            if (text.isBlank() && !asked.exists()) tube(t, lrc, asked)?.takeIf { it.isNotEmpty() }?.let { return it }
            return withUnder(parse(text), underKept).ifEmpty { plain(File("${base.path}.txt")) }
        }
        if ((retry[key] ?: 0L) > System.currentTimeMillis()) return null
        val got = ask(artist, t.title, t.album, t.duration / 1000)
        if (got == null) {
            retry[key] = System.currentTimeMillis() + 60_000
            // lrclib down (503s, 2026-11-01): YouTube Music's meanwhile, kept if it has some; else lrclib again in a minute
            tube(t, lrc, asked)?.takeIf { it.isNotEmpty() }?.let { return it }
            return null
        }
        // kept, so lrclib isn't asked again (a full disk only means asking again)
        runCatching {
            dir.mkdirs()
            lrc.writeText(got.first)
            File("${base.path}.txt").writeText(got.second)
        }
        // none synced on lrclib: YouTube Music's (the full build), timed by Musixmatch
        if (got.first.isBlank()) tube(t, lrc, asked)?.takeIf { it.isNotEmpty() }?.let { return it }
        return parse(got.first).ifEmpty { plain(got.second) }
    }

    /** Untimed words as lines (at -1), a verse's gap kept as a blank one (none shown till 2026-11-01: the words were there). */
    /** Each line's English and sound put back from where they're kept, by when it's sung. */
    private fun withUnder(lines: List<Line>, f: File): List<Line> {
        if (!f.exists()) return lines
        val by = runCatching { org.json.JSONArray(f.readText()).let { a -> (0 until a.length()).associate { i -> a.getJSONObject(i).let { it.getLong("at") to (it.optString("en") to it.optString("ro")) } } } }.getOrNull() ?: return lines
        // within 10 ms: the lrc they're kept beside holds a line's time to the hundredth (17.105 s comes back 17.11)
        val times = by.keys.sorted()
        fun near(at: Long) = times.minByOrNull { kotlin.math.abs(it - at) }?.takeIf { kotlin.math.abs(it - at) <= 10 }
        return lines.map { l -> near(l.at)?.let(by::get)?.let { (en, ro) -> l.copy(translation = en, roman = ro) } ?: l }
    }

    private fun plain(text: String): List<Line> =
        text.lines().map { Line(-1, it.trim()) }.dropWhile { it.words.isEmpty() }.dropLastWhile { it.words.isEmpty() }
    private fun plain(f: File): List<Line> = runCatching { plain(f.readText()) }.getOrDefault(emptyList())

    /** YouTube Music's timed lines for the song, kept as lrclib's are (null: YouTube couldn't be asked, so again next time). */
    private fun tube(t: Song, lrc: File, asked: File): List<Line>? {
        val artist = t.artist.split(',').first().trim()
        val lines = runCatching {
            val vid = if (t.tube) t.id.removePrefix("y") else YouTube.find(t.title, artist)?.id?.removePrefix("y")
            // "♪" is YouTube's mark for music without words: a gap, as lrclib's blank line
            if (vid == null) emptyList() else InnerTube().lyrics(vid).map { (at, words) -> Line(at, if (words.trim() == "♪") "" else words) }
        }.getOrNull() ?: return null
        runCatching {
            dir.mkdirs()
            if (lines.isNotEmpty()) lrc.writeText(lines.joinToString("\n") {
                "[%02d:%05.2f]%s".format(java.util.Locale.US, it.at / 60_000, (it.at % 60_000) / 1000.0, it.words)
            })
            asked.writeText("")
        }
        return lines
    }

    /** (synced, plain) from lrclib: "" for none. null: lrclib never answered. */
    private fun ask(artist: String, title: String, album: String, seconds: Long): Pair<String, String>? {
        fun q(vararg kv: Pair<String, Any>) =
            kv.joinToString("&") { (k, v) -> k + "=" + URLEncoder.encode(v.toString(), "UTF-8") }
        val urls = listOf(
            "https://lrclib.net/api/get?" + q(
                "artist_name" to artist, "track_name" to title, "album_name" to album, "duration" to seconds,
            ),
            "https://lrclib.net/api/search?" + q("artist_name" to artist, "track_name" to title),
        )
        var answered = false
        var words = ""
        for (url in urls) {
            val body = try {
                get(url)
            } catch (e: FileNotFoundException) {   // 404: "no such track" is an answer
                answered = true; continue
            } catch (e: Exception) {
                continue
            }
            // not json (a wifi's sign-in page): no answer
            val hits = try {
                body.trim().let { if (it.startsWith("[")) JSONArray(it) else JSONArray().put(JSONObject(it)) }
            } catch (e: Exception) { continue }
            answered = true
            for (i in 0 until hits.length()) {
                val hit = hits.optJSONObject(i) ?: continue
                val synced = hit.optString("syncedLyrics").takeIf { it.isNotBlank() && it != "null" }
                if (synced != null) return synced to ""
                if (hit.optBoolean("instrumental")) return "" to ""
                if (words.isEmpty()) words = hit.optString("plainLyrics").takeIf { it != "null" }.orEmpty()
            }
        }
        return if (answered) "" to words else null
    }

    private fun get(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 10_000
        c.readTimeout = 10_000
        c.setRequestProperty("User-Agent", AGENT)
        try {
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }

    private val stamp = Regex("""\[(\d+):(\d+(?:\.\d+)?)]""")

    // a word's own time in a line (enhanced lrc: <mm:ss.xx>word)
    private val wordStamp = Regex("""<(\d+):(\d+(?:\.\d+)?)>([^<]*)""")

    private fun clock(ms: Long) = "%02d:%05.2f".format(java.util.Locale.US, ms / 60_000, (ms % 60_000) / 1000.0)

    /** Lines kept as lrc, a line timed word by word as enhanced lrc. */
    private fun lrcOf(lines: List<Line>) = lines.joinToString("\n") { l ->
        "[${clock(l.at)}]" + if (l.parts.isEmpty()) l.words else l.parts.joinToString("") { (at, w) -> "<${clock(at)}>$w" }
    }

    private fun parse(text: String): List<Line> = text.lineSequence().flatMap { raw ->
        val rest = stamp.replace(raw, "")
        val parts = wordStamp.findAll(rest).mapNotNull { m ->
            val at = ((m.groupValues[1].toLongOrNull() ?: return@mapNotNull null) * 60_000 + (m.groupValues[2].toDoubleOrNull() ?: return@mapNotNull null) * 1000).toLong()
            at to m.groupValues[3]
        }.toList()
        val words = if (parts.isEmpty()) rest.trim() else parts.joinToString("") { it.second }.trim()
        stamp.findAll(raw).mapNotNull { m ->
            val min = m.groupValues[1].toLongOrNull() ?: return@mapNotNull null
            val sec = m.groupValues[2].toDoubleOrNull() ?: return@mapNotNull null
            Line((min * 60_000 + sec * 1000).toLong(), words, parts)
        }
    }.sortedBy { it.at }.toList()

    private fun sha1(s: String) =
        MessageDigest.getInstance("SHA-1").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }
}
