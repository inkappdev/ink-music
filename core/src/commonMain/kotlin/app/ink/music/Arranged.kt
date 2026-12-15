package app.ink.music

import kotlin.concurrent.Volatile

/**
 * How you've arranged things (2026-12-15), the same on the phone and the computer (Sync carries it): the playlists
 * pinned to the top of playlists (#40), and listen's shelves pinned to the top or hidden (#38). Each part as a whole,
 * the one changed last winning, kept in [dir]/arranged.json. Keys are the same on every device: a playlist's
 * ("mine:" its id, "server:", "tube:", "follow:" its link, "smart:", or "loved", "year", "kept", "fromSets"), a shelf's
 * its name in the code ("fromYours"); one a device hasn't got is kept for the one that has.
 */
object Arranged {
    private val guard = Guard()

    /** Where it's kept: each app sets it before anything else. */
    @Volatile var dir: File? = null

    private val listeners = ArrayList<() -> Unit>()

    /** Told after each change, here or from the other device (on whichever thread made it). */
    fun onChange(f: () -> Unit) = guard.run { listeners += f }

    private fun file() = dir?.let { File(it, "arranged.json") }

    private fun read(): JSONObject = runCatching { JSONObject(file()!!.readText()) }.getOrDefault(JSONObject())

    private fun strings(a: JSONArray?) = a?.let { (0 until it.length()).map(it::optString).filter(String::isNotEmpty) }.orEmpty()

    /** The playlists pinned, the first pinned first. */
    fun lists(): List<String> = strings(read().optJSONObject("lists")?.optJSONArray("pinned"))

    /** Listen's shelves pinned (in order) and hidden. */
    fun shelvesPinned(): List<String> = strings(read().optJSONObject("shelves")?.optJSONArray("pinned"))
    fun shelvesHidden(): Set<String> = strings(read().optJSONObject("shelves")?.optJSONArray("hidden")).toSet()

    fun pinList(key: String, on: Boolean) = change {
        val now = lists()
        put(it, "lists", JSONObject().put("pinned", JSONArray(if (on) now.filter { k -> k != key } + key else now - key)))
    }

    fun pinShelf(key: String, on: Boolean) = change {
        val p = shelvesPinned(); val h = shelvesHidden()
        shelves(it, if (on) p.filter { k -> k != key } + key else p - key, if (on) h - key else h)
    }

    fun hideShelf(key: String, on: Boolean) = change {
        val p = shelvesPinned(); val h = shelvesHidden()
        shelves(it, if (on) p - key else p, if (on) h + key else h - key)
    }

    private fun shelves(o: JSONObject, pinned: List<String>, hidden: Set<String>) =
        put(o, "shelves", JSONObject().put("pinned", JSONArray(pinned)).put("hidden", JSONArray(hidden.toList())))

    private fun put(o: JSONObject, part: String, v: JSONObject) { o.put(part, v.put("at", nowMs())) }

    private fun change(edit: (JSONObject) -> Unit) {
        guard.run { val o = read(); edit(o); save(o) }
        told()
    }

    private fun told() = guard.run { listeners.toList() }.forEach { runCatching { it() } }

    private fun save(o: JSONObject) {
        val f = file() ?: return
        f.getParentFile()?.mkdirs()
        val t = File(f.getPath() + ".new")
        t.writeText(o.toString())
        Keep.replace(t, f)
    }

    // ---- carried between the phone and the computer (Sync) ----

    /** All of it, each part with when it last changed. */
    fun syncPart(): JSONObject? = if (dir == null) null else read()

    /** The other's: each part where it changed later than this one's. Whether anything here changed. */
    fun takeSync(theirs: JSONObject): Boolean {
        val changed = guard.run k@{
            if (dir == null) return@k false
            val o = read()
            var any = false
            for (part in listOf("lists", "shelves")) {
                val t = theirs.optJSONObject(part) ?: continue
                if (t.optLong("at") > (o.optJSONObject(part)?.optLong("at") ?: 0L)) { o.put(part, t); any = true }
            }
            if (any) save(o)
            any
        }
        if (changed) told()
        return changed
    }
}
