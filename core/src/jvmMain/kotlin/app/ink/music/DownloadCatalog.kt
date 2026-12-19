package app.ink.music

import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.abs

/** Optional catalogs for explicit downloads only. Never consulted during playback. */
enum class DownloadCatalog(val collection: String, val host: String = "archive.org") {
    LABELS("netlabels"),
    LIVE("etree"),
    COMMUNITY("opensource-audio"),
    COMMONS("commons", "commons.wikimedia.org"),
    BLOC("blocsonic", "blocsonic.com");

    private fun encode(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")
    private fun clean(s: String) = s.lowercase().replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()
    private fun json(path: String): JSONObject {
        val c = URL("https://$host/$path").openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 5000
            c.readTimeout = 8000
            c.setRequestProperty("User-Agent", "InkMusic/3 (https://github.com/inkappdev/ink-music)")
            check(c.responseCode == 200)
            val text = StringBuilder()
            c.inputStream.bufferedReader().use { r ->
                val buf = CharArray(8192)
                while (true) {
                    val n = r.read(buf)
                    if (n < 0) break
                    check(text.length + n <= 4000000)
                    text.append(buf, 0, n)
                }
            }
            return JSONObject(text.toString())
        } finally { c.disconnect() }
    }

    fun find(t: YourExtensions.Track, results: Int = 3): String? {
        if (t.durationMs <= 0 || clean(t.artist).isEmpty() || clean(t.title).isEmpty()) return null
        val date = Regex("""\b\d{4}-\d{2}-\d{2}\b""").find(t.album)?.value
        val filter = when (this) {
            LIVE -> if (date != null) "date:$date" else if (t.album.isNotBlank()) "description:\"" + clean(t.title) + "\"" else return null
            BLOC -> return BlocSonic.find(t)
            COMMONS -> {
                val query = encode("intitle:flac " + clean(t.title + " " + t.artist))
                val pages = json("w/api.php?action=query&generator=search&gsrnamespace=6&gsrlimit=$results" +
                    "&gsrsearch=$query&prop=imageinfo&iiprop=url%7Cextmetadata%7Cmetadata&format=json&formatversion=2")
                    .optJSONObject("query")?.optJSONArray("pages") ?: return null
                return (0 until pages.length()).firstNotNullOfOrNull { commons(pages.getJSONObject(it), t) }
            }
            COMMUNITY -> "licenseurl:* AND title:\"" + clean(t.album.ifBlank { t.title }) + "\""
            LABELS -> "licenseurl:*" + if (t.album.isBlank()) "" else " AND title:\"" + clean(t.album) + "\""
        }
        val q = "collection:${collection.replace('-', '_')} AND creator:\"" + clean(t.artist) +
            "\" AND format:\"Flac\" AND NOT access-restricted-item:true AND $filter"
        val docs = json("advancedsearch.php?q=" + encode(q) + "&fl[]=identifier&rows=$results&output=json")
            .getJSONObject("response").getJSONArray("docs")
        for (i in 0 until docs.length()) {
            val id = docs.getJSONObject(i).getString("identifier")
            if (!id.matches(Regex("[a-zA-Z0-9_][a-zA-Z0-9_.-]*"))) continue
            val item = runCatching { json("metadata/$id") }.getOrNull() ?: continue
            match(item, t)?.let { return "https://archive.org/download/$id/" + it.split('/').joinToString("/") { part -> encode(part) } }
        }
        return null
    }

    internal fun commons(page: JSONObject, t: YourExtensions.Track): String? {
        val name = page.optString("title").removePrefix("File:")
        if (!name.endsWith(".flac", true)) return null
        val stem = clean(name.dropLast(5))
        if (stem != clean(t.artist + " " + t.title) && stem != clean(t.title + " " + t.artist)) return null
        val info = page.optJSONArray("imageinfo")?.optJSONObject(0) ?: return null
        val rights = info.optJSONObject("extmetadata") ?: return null
        if (rights.optJSONObject("License")?.optString("value") != "pd" ||
            !rights.optJSONObject("Copyrighted")?.optString("value").equals("false", true)) return null
        val tags = info.optJSONArray("metadata") ?: return null
        val duration = (0 until tags.length()).map { tags.getJSONObject(it) }
            .firstOrNull { it.optString("name") == "playtime_seconds" }?.optDouble("value") ?: return null
        if (!duration.isFinite() || abs(duration * 1000 - t.durationMs) > 2000) return null
        return info.optString("url").substringBefore('?').takeIf { it.startsWith("https://upload.wikimedia.org/wikipedia/commons/") && it.endsWith(".flac", true) }
    }

    /** A file named for the song: track numbers anywhere ignored, separators or none, the title alone or with the
     *  artist either side. The creator and length are checked apart, so the title alone is safe. */
    internal fun stemMatches(stem: String, t: YourExtensions.Track): Boolean {
        fun squash(s: String) = clean(s).split(' ').filter { it.isNotEmpty() && !it.all(Char::isDigit) }.joinToString("")
        val title = squash(t.title).ifEmpty { return clean(stem).replaceFirst(Regex("^\\d+ "), "") == clean(t.title) }
        val artist = squash(t.artist)
        return squash(stem) in setOf(title, artist + title, title + artist)
    }

    internal fun match(item: JSONObject, t: YourExtensions.Track): String? {
        val meta = item.optJSONObject("metadata") ?: return null
        if (meta.optBoolean("access-restricted-item") || meta.optBoolean("noindex") || item.optBoolean("is_dark")) return null
        if (this != LIVE && !Regex("https?://creativecommons[.]org/(licenses|publicdomain)/.+").matches(meta.optString("licenseurl"))) return null
        val files = item.optJSONArray("files") ?: return null
        for (i in 0 until files.length()) {
            val f = files.getJSONObject(i)
            val file = f.optString("name")
            if (f.optBoolean("private") || !file.endsWith(".flac", true) || file.split('/').any { it in listOf("", ".", "..") }) continue
            val seconds = f.optString("length").toDoubleOrNull() ?: continue
            if (!seconds.isFinite() || abs(seconds * 1000 - t.durationMs) > 2000) continue
            if (clean(f.optString("creator").ifBlank { meta.optString("creator") }) != clean(t.artist)) continue
            val title = f.optString("title")
            if (title.isBlank()) {
                val single = this == COMMUNITY && clean(meta.optString("title")) == clean(t.title) &&
                    (0 until files.length()).count { files.getJSONObject(it).optString("name").endsWith(".flac", true) } == 1
                if (!single && !stemMatches(file.substringAfterLast('/').dropLast(5), t)) continue
            } else if (clean(title) != clean(t.title)) continue
            if (this == LIVE) {
                val album = f.optString("album").ifBlank { meta.optString("title") }
                val date = meta.optString("date").take(10)
                if (t.album.isBlank() || (clean(album) != clean(t.album) &&
                        !(date.matches(Regex("""\d{4}-\d{2}-\d{2}""")) && date in t.album))) continue
            }
            return file
        }
        return null
    }
}
