package app.ink.music

import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** Desktop folder selection. A disconnected mount must never turn into a new local folder. */
class FlacFolder private constructor(val folder: File, private val store: String?) {
    val custom get() = store != null
    val label get() = if (custom) folder.name.ifEmpty { folder.path } else "Music"

    private fun checkFolder() {
        if (store == null) folder.mkdirs() else check(identity(folder) == store)
        check(folder.isDirectory && folder.canWrite())
    }

    fun available(name: String): Boolean {
        checkFolder()
        return !File(folder, name).exists()
    }

    fun publish(name: String, staged: File): Boolean {
        if (!available(name)) return false
        val part = File.createTempFile(".ink-", ".part", folder)
        try {
            staged.copyTo(part, overwrite = true)
            check(part.length() == staged.length())
            checkFolder()
            Files.move(part.toPath(), File(folder, name).toPath())
            return true
        } catch (_: java.nio.file.FileAlreadyExistsException) { return false }
        finally { part.delete() }
    }

    companion object {
        private fun identity(dir: File) = Files.getFileStore(dir.toPath()).let { it.type() + ":" + it.name() }
        private fun config(home: File) = File(home, "flac-destination.json")
        fun load(home: File): FlacFolder {
            val file = config(home)
            if (!file.exists()) return FlacFolder(File(System.getProperty("user.home"), "Music"), null)
            val json = JSONObject(file.readText())
            return FlacFolder(File(json.getString("path")), json.getString("store"))
        }

        fun choose(home: File, selected: File?): FlacFolder {
            val file = config(home)
            if (selected == null) {
                Files.deleteIfExists(file.toPath())
                return load(home)
            }
            val dir = selected.canonicalFile
            val target = FlacFolder(dir, identity(dir))
            target.checkFolder()
            Files.delete(Files.createTempFile(dir.toPath(), ".ink-test-", ".part"))
            val tmp = File.createTempFile("destination-", ".tmp", home)
            try {
                tmp.writeText(JSONObject().put("path", dir.path).put("store", target.store).toString())
                Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
            } finally { tmp.delete() }
            return target
        }
    }
}
