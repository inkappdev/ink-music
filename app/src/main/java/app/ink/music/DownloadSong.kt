package app.ink.music

import android.content.ContentValues
import android.content.Context
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.widget.Toast
import java.io.File

object DownloadSong {
    fun save(context: Context, s: Song) {
        val c = context.applicationContext
        val name = FlacDownload.name(s.artist, s.title)
        val main = Handler(Looper.getMainLooper())
        FlacDownload.start(name, s.duration, c.cacheDir, listOf(
            { Offline.file(c, s.id)?.toURI()?.toString() },
            {
                val remote = if (s.server) s else Library.songs.value.firstOrNull {
                    it.server && it.title.equals(s.title, ignoreCase = true) &&
                        it.artist.equals(s.artist, ignoreCase = true) &&
                        s.duration > 0 && kotlin.math.abs(it.duration - s.duration) <= 5000
                }
                remote?.let { Quality.server(it.uri, Quality.ORIGINAL).toString() }
            },
            {
                val track = Extensions.Track(s.title, s.artist, s.album, s.duration, s.id.drop(1))
                Extensions.stream(c, s.uri.toString(), track, Quality.ORIGINAL, ahead = true)?.toString()
            }
        ), { msg -> main.post { Toast.makeText(c, msg, Toast.LENGTH_SHORT).show() } }) {
            publish(c, name, it)
        }
    }

    private fun publish(c: Context, name: String, file: File): Boolean {
        val resolver = c.contentResolver
        val audio = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val path = Environment.DIRECTORY_MUSIC + "/"
        val display = MediaStore.MediaColumns.DISPLAY_NAME
        val folder = MediaStore.MediaColumns.RELATIVE_PATH
        val pending = MediaStore.MediaColumns.IS_PENDING
        resolver.query(audio, arrayOf(display), "$display = ? AND $folder = ? AND $pending = 0",
            arrayOf(name, path), null)?.use { if (it.moveToFirst()) return false }
        val uri = checkNotNull(resolver.insert(audio, ContentValues().apply {
            put(display, name)
            put(folder, path)
            put(MediaStore.MediaColumns.MIME_TYPE, "audio/flac")
            put(pending, 1)
        }))
        try {
            checkNotNull(resolver.openOutputStream(uri)).use { out -> file.inputStream().use { it.copyTo(out) } }
            check(resolver.update(uri, ContentValues().apply { put(pending, 0) }, null, null) == 1)
            return true
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            throw e
        }
    }
}
