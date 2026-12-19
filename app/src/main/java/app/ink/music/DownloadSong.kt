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
        val target = FlacTree.load(c)
        val name = FlacDownload.name(s.artist, s.title)
        val main = Handler(Looper.getMainLooper())
        val track = YourExtensions.Track(s.title, s.artist, s.album, s.duration, s.id.drop(1))
        var detail = ""
        val fallback = if (JustYours.on) emptyList() else
            CloudFolder.sources(c.noBackupFilesDir, name) + Extensions.downloads(c, track) +
                NetEasePreview.sources(c.noBackupFilesDir, track) { detail = it } + ProviderDirectory.sources(c.filesDir, track)
        FlacDownload.start(name, s.duration, c.cacheDir, listOf(
            { Offline.file(c, s.id)?.toURI()?.toString() },
            {
                val remote = if (s.server) s else Library.songs.value.firstOrNull {
                    it.server && it.title.equals(s.title, ignoreCase = true) &&
                        it.artist.equals(s.artist, ignoreCase = true) &&
                        s.duration > 0 && kotlin.math.abs(it.duration - s.duration) <= 5000
                }
                remote?.let { Quality.server(it.uri, Quality.ORIGINAL).toString() }
            }
        ), { msg ->
            val result = NetEasePreview.result(detail, msg)
            main.post { Toast.makeText(c, result, Toast.LENGTH_SHORT).show() }
        },
            mornye = if (JustYours.on || !Extensions.available) null else ({ if (JustYours.on) null else Mornye.download(c.noBackupFilesDir, track) }),
            fallback = fallback.map { source -> { if (JustYours.on) null else source() } },
            destination = target?.label ?: "Music", available = { target?.available(name) ?: musicAvailable(c, name) }) {
            target?.publish(name, it) ?: publish(c, name, it)
        }
    }

    private fun musicAvailable(c: Context, name: String): Boolean {
        val resolver = c.contentResolver
        val audio = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val path = Environment.DIRECTORY_MUSIC + "/"
        val display = MediaStore.MediaColumns.DISPLAY_NAME
        val folder = MediaStore.MediaColumns.RELATIVE_PATH
        val pending = MediaStore.MediaColumns.IS_PENDING
        return checkNotNull(resolver.query(audio, arrayOf(display),
            "$display = ? AND $folder = ? AND $pending = 0", arrayOf(name, path), null)).use { !it.moveToFirst() }
    }

    private fun publish(c: Context, name: String, file: File): Boolean {
        if (!musicAvailable(c, name)) return false
        val resolver = c.contentResolver
        val audio = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val path = Environment.DIRECTORY_MUSIC + "/"
        val display = MediaStore.MediaColumns.DISPLAY_NAME
        val folder = MediaStore.MediaColumns.RELATIVE_PATH
        val pending = MediaStore.MediaColumns.IS_PENDING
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
