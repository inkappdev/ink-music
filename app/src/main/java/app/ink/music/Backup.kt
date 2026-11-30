package app.ink.music

import android.content.Context
import android.net.Uri
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * A backup (#22): what ink music keeps of yours, its files and its settings (both processes' prefs), in one zip saved
 * where you like, and put back from it. Covers, moving covers, podcasts' audio and anything over 8 MB stay out (they
 * come back by themselves; kept songs live outside, in the app's external folder). Sign-ins go in, so the file is yours
 * to keep safe. Putting one back writes over what's here (nothing else is taken away), then both processes end, so
 * neither writes its old settings over it: open the app again.
 */
object Backup {
    private const val MARK = "ink-music-backup"
    private const val MOST = 8L shl 20
    // Android's and the app's own housekeeping (profiles, an update found) belong to this install, not to you
    private val left = setOf("covers", "moving-covers", "podcasts", "offline-mp3", "update.apk", "update.json",
        "WebViewChromiumPrefs.xml", "android.app.ActivityThread.IDS.xml")
    private fun kept(f: File) = f.name !in left && !f.name.startsWith("profileinstall", ignoreCase = true) && f.length() <= MOST

    fun name() = "ink-music-backup-${java.time.LocalDate.now()}.zip"

    private fun roots(c: Context) = listOf("files" to c.filesDir, "shared_prefs" to File(c.applicationInfo.dataDir, "shared_prefs"))

    /** Everything kept into the zip at [to]. How many files went in. */
    fun save(c: Context, to: Uri): Int {
        var n = 0
        c.contentResolver.openOutputStream(to)!!.use { out ->
            ZipOutputStream(out).use { z ->
                z.putNextEntry(ZipEntry(MARK)); z.write(BuildConfig.VERSION_NAME.toByteArray()); z.closeEntry()
                for ((name, dir) in roots(c)) {
                    dir.walkTopDown().onEnter { it == dir || it.name !in left }.filter { it.isFile && kept(it) }.forEach { f ->
                        z.putNextEntry(ZipEntry("$name/" + f.relativeTo(dir).invariantSeparatorsPath))
                        f.inputStream().use { it.copyTo(z) }
                        z.closeEntry(); n++
                    }
                }
            }
        }
        return n
    }

    /** A backup's files put back. Null when it isn't one of ours; else how many files. */
    fun restore(c: Context, from: Uri): Int? {
        val dirs = roots(c).toMap()
        // read whole before anything's written: a zip that isn't ours changes nothing
        val got = mutableListOf<Pair<File, ByteArray>>()
        var ours = false
        c.contentResolver.openInputStream(from)!!.use { input ->
            ZipInputStream(input).use { z ->
                while (true) {
                    val e = z.nextEntry ?: break
                    if (e.name == MARK) { ours = true; continue }
                    if (e.isDirectory) continue
                    val root = dirs[e.name.substringBefore('/')] ?: continue
                    val f = File(root, e.name.substringAfter('/')).canonicalFile
                    // a path that climbs out of the app's folders (../) is never written
                    if (!f.path.startsWith(root.canonicalPath + File.separator)) continue
                    got += f to z.readBytes()
                }
            }
        }
        if (!ours) return null
        got.forEach { (f, b) -> f.parentFile?.mkdirs(); f.writeBytes(b) }
        return got.size
    }

    /** Both processes ended, the player's first, so the settings just put back are what they read next. */
    fun end(c: Context) {
        val am = c.getSystemService(android.app.ActivityManager::class.java)
        am.runningAppProcesses?.filter { it.pid != android.os.Process.myPid() }?.forEach { android.os.Process.killProcess(it.pid) }
        android.os.Process.killProcess(android.os.Process.myPid())
    }
}
