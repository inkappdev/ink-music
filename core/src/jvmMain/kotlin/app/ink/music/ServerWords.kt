package app.ink.music

import org.json.JSONArray
import org.json.JSONObject

/**
 * A song's words as the server gives them (OpenSubsonic's getLyricsBySongId, asked `enhanced`: songLyrics 2), as lrc,
 * both apps': timed lines as lrc, and a line the server times word by word (its cueLine: Navidrome 0.65 reads them from
 * an enhanced .lrc or the tags) as enhanced lrc, `<mm:ss.xx>word`, so it lights up word by word as lrclib's word-timed
 * lines do. Words sung over the same line by someone else (backing vocals, a second singer: their own cueLine at the same
 * index) follow it in brackets, timed too. 2026-12-18, after Mornye: 12 of 300 of the house's songs had words timed so
 * on the server, and both apps asked for lines alone. "" for none (or a server that can't say).
 */
object ServerWords {
    fun lrc(answer: JSONObject?): String {
        val all = objects(answer?.optJSONObject("lyricsList")?.optJSONArray("structuredLyrics"))
        // the words themselves: a translation or a pronunciation comes as an entry of its own when asked enhanced
        val main = all.filter { it.optString("kind").ifEmpty { "main" } == "main" }
        val pick = main.firstOrNull { it.optBoolean("synced") } ?: main.firstOrNull() ?: return ""
        val lines = objects(pick.optJSONArray("line"))
        if (lines.isEmpty()) return ""
        if (!pick.optBoolean("synced")) return lines.joinToString("\n") { clean(it.optString("value")) }
        // a positive offset shows the words that much sooner
        val offset = pick.optLong("offset")
        fun at(ms: Long) = (ms - offset).coerceAtLeast(0)
        val roles = objects(pick.optJSONArray("agents")).associate { it.optString("id") to it.optString("role") }
        // each line's layers, the main singer's first (the server sends them so)
        val layers = objects(pick.optJSONArray("cueLine")).groupBy { it.optInt("index", -1) }
        return lines.mapIndexed { i, l ->
            val head = "[${clock(at(l.optLong("start")))}]"
            val timed = layers[i].orEmpty().mapIndexedNotNull { n, layer ->
                val cues = objects(layer.optJSONArray("cue")).filter { it.has("start") }
                if (cues.isEmpty()) return@mapIndexedNotNull null
                val words = cues.map { at(it.optLong("start")) to clean(it.optString("value")) }.toMutableList()
                // another voice over the line: in brackets after it (one alone on a line keeps it, unless it's the backing)
                if (n > 0 || roles[layer.optString("agentId")] == "bg") {
                    words[0] = words[0].first to ((if (n > 0) " (" else "(") + words[0].second.trimStart())
                    words[words.lastIndex] = words.last().first to (words.last().second.trimEnd() + ")")
                }
                words
            }.flatten()
            head + if (timed.isEmpty()) clean(l.optString("value")) else timed.joinToString("") { (ms, w) -> "<${clock(ms)}>$w" }
        }.joinToString("\n")
    }

    private fun objects(a: JSONArray?) = a?.let { (0 until it.length()).mapNotNull(it::optJSONObject) }.orEmpty()

    // a "<" or a line break inside the words would read as a word's time or a new line
    private fun clean(s: String) = s.replace('<', '‹').replace('\n', ' ').replace('\r', ' ')

    private fun clock(ms: Long) = "%02d:%05.2f".format(java.util.Locale.US, ms / 60_000, (ms % 60_000) / 1000.0)
}
