package app.ink.music

import org.json.JSONObject
import java.io.File

/**
 * Which YouTube Music song a song from elsewhere plays as (a Spotify search's, 2026-12-01), kept, so it's looked for
 * once: by its title and artist as it was said. Only what was found: a version you chose by hand is Versions' (the
 * phone's), asked first, and wins over this.
 */
object TubeMatches {
    /** The YouTube song ("y" and the video's id), as the other service said it: enough to show and play it without asking again. */
    data class Match(val id: String, val title: String, val artist: String, val album: String, val ms: Long, val art: String?) {
        fun json(): JSONObject = JSONObject().put("id", id).put("title", title).put("artist", artist).put("album", album).put("ms", ms).put("art", art ?: "")

        companion object {
            fun of(o: JSONObject): Match? = o.optString("id").takeIf { it.startsWith("y") }?.let { id ->
                Match(id, o.optString("title"), o.optString("artist"), o.optString("album"), o.optLong("ms"), o.optString("art").ifEmpty { null })
            }
        }
    }

    private val kept = HashMap<String, Match>()
    @Volatile private var file: File? = null

    /** Where they're kept (each app's cache: all of them can be found again); those kept before, taken back. */
    fun keepIn(f: File) = synchronized(kept) {
        if (file != null) return@synchronized
        file = f
        runCatching { JSONObject(f.readText()).let { o -> o.keys().forEach { k -> o.optJSONObject(k)?.let(Match::of)?.let { kept[k] = it } } } }
    }

    /** The song's key: its title and first artist, folded ([Search.fold]); a title's "(…)" and " - …" kept (a remix isn't its original). */
    fun key(title: String, artist: String) = Search.fold(artist.substringBefore(", ")) + " / " + Search.fold(title)

    fun of(title: String, artist: String): Match? = synchronized(kept) { kept[key(title, artist)] }

    fun found(title: String, artist: String, m: Match) = synchronized(kept) {
        kept[key(title, artist)] = m
        val o = JSONObject(); kept.forEach { (k, v) -> o.put(k, v.json()) }
        file?.let { f -> runCatching { f.parentFile?.mkdirs(); f.writeText(o.toString()) } }
    }
}
