package app.ink.music

import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** Newest-first liked songs. A fresh account or missing checkpoint never imports a backlog. */
object SyncedLikes {
    private fun checkpoint(dir: File) = File(dir, "download-synced-likes.json")
    fun enabled(dir: File) = checkpoint(dir).isFile

    @Synchronized fun set(dir: File, on: Boolean) {
        if (on) checkpoint(dir).createNewFile() else Files.deleteIfExists(checkpoint(dir).toPath())
    }

    @Synchronized fun additions(dir: File, account: String, before: Set<String>, latest: List<String>): Set<String> {
        if (!enabled(dir) || account.isBlank()) return emptySet()
        val file = checkpoint(dir)
        val previous = runCatching { JSONObject(file.readText()) }.getOrNull()
        val same = previous?.optString("account") == account
        val known = previous?.optJSONArray("ids")
        val prior = if (same && known != null) (0 until known.length()).map { known.getString(it) }.toSet() else null
        // An empty response can be transient. Never discard an established checkpoint for it.
        if (latest.isEmpty() && !prior.isNullOrEmpty()) return emptySet()
        val head = latest.take(100)
        val tmp = File.createTempFile("likes-", ".tmp", dir)
        try {
            tmp.writeText(JSONObject().put("account", account).put("ids", JSONArray(head)).toString())
            Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } finally { tmp.delete() }
        if (prior == null) return emptySet()
        val firstOld = latest.indexOfFirst { it in prior }
        if (firstOld < 0 && prior.isNotEmpty()) return emptySet()
        // An empty initial sync may have been transient. Never import a whole library on recovery.
        if (prior.isEmpty() && latest.size > 1) return emptySet()
        return latest.take(if (firstOld < 0) latest.size else firstOld).toSet() - before
    }
}
