package app.ink.music

import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * A backup (#22, the phone's): what ink music keeps of yours on this computer (its folder: settings, sign-ins, loves,
 * lists, what you've heard), in one zip saved where you like, and put back from it. Kept songs, podcasts' audio, the
 * log and anything over 8 MB stay out (they come back by themselves; covers and the rest live in the cache). Putting one
 * back writes over what's here (nothing else is taken away), then ink music ends, so nothing writes its old settings
 * over it: open it again. A phone's backup isn't a computer's: its entries are told apart.
 */
object Backup {
    private const val MARK = "ink-music-backup"
    private const val ROOT = "computer/"
    private const val MOST = 8L shl 20
    private val left = setOf("offline", "podcasts", "extensions-ahead", "extensions-whole", "ink.log", "update", "updates")
    private fun kept(f: File) = f.name !in left && !f.name.endsWith(".part") && f.length() <= MOST

    fun name() = "ink-music-computer-backup-${java.time.LocalDate.now()}.zip"

    /** Everything kept into the zip at [to]. How many files went in. */
    fun save(to: File): Int {
        var n = 0
        val dir = Home.dir
        ZipOutputStream(to.outputStream().buffered()).use { z ->
            z.putNextEntry(ZipEntry(MARK)); z.write("computer".toByteArray()); z.closeEntry()
            dir.walkTopDown().onEnter { it == dir || it.name !in left }.filter { it.isFile && kept(it) }.forEach { f ->
                z.putNextEntry(ZipEntry(ROOT + f.relativeTo(dir).invariantSeparatorsPath))
                f.inputStream().use { it.copyTo(z) }
                z.closeEntry(); n++
            }
        }
        return n
    }

    /** What putting one back came to. */
    sealed interface Back { data class Done(val files: Int) : Back; data object NotOurs : Back; data object Phone : Back }

    /** A backup's files put back (read whole before anything's written: a zip that isn't one changes nothing). */
    fun restore(from: File): Back {
        val root = Home.dir.canonicalFile
        val got = mutableListOf<Pair<File, ByteArray>>()
        var ours = false; var phone = false
        ZipInputStream(from.inputStream().buffered()).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                if (e.name == MARK) { ours = true; continue }
                if (e.isDirectory) continue
                if (!e.name.startsWith(ROOT)) { phone = true; continue }
                val f = File(root, e.name.removePrefix(ROOT)).canonicalFile
                // a path that climbs out of ink music's folder (../) is never written
                if (!f.path.startsWith(root.path + File.separator)) continue
                got += f to z.readBytes()
            }
        }
        if (!ours) return Back.NotOurs
        if (got.isEmpty() && phone) return Back.Phone
        got.forEach { (f, b) -> f.parentFile?.mkdirs(); f.writeBytes(b) }
        return Back.Done(got.size)
    }

    /** Ended straight away, nothing saved on the way out, so the settings just put back are what it reads next. */
    fun end(): Nothing = kotlin.system.exitProcess(0)

    /** A zip chosen to save to, or to put back from, with the system's own dialog. */
    fun choose(saving: Boolean): File? {
        val d = java.awt.FileDialog(null as java.awt.Frame?, if (saving) "Save a backup" else "Put a backup back",
            if (saving) java.awt.FileDialog.SAVE else java.awt.FileDialog.LOAD)
        if (saving) d.file = name()
        d.isVisible = true
        val f = d.file ?: return null
        return File(d.directory, if (saving && !f.endsWith(".zip")) "$f.zip" else f)
    }
}
