package app.ink.music

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.graphics.Bitmap
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.compose.ui.graphics.asAndroidBitmap
import kotlinx.coroutines.runBlocking
import java.io.File

/**
 * Covers for whatever shows a song outside ink music: Android Auto's screens, the notification and
 * the lock screen. "content://<app id>.covers/<song id>": the song's record's cover as a JPEG,
 * made once a record and kept in the cache. In the player's process, where the library is read for
 * the car. Covers only: nothing else is told (no query answers).
 */
class CoverProvider : ContentProvider() {
    override fun onCreate() = true

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor? {
        val c = context ?: return null
        val id = uri.lastPathSegment ?: return null
        Shelf.load(c)
        val song = Library.song(id) ?: return null
        val dir = File(c.cacheDir, "covers").apply { mkdirs() }
        val file = File(dir, song.albumId.filter { it.isLetterOrDigit() || it == '-' || it == '_' } + ".jpg")
        if (!file.exists()) {
            val cover = runBlocking { Covers.of(c, song, 480) } ?: return null
            val tmp = File(dir, file.name + ".part")
            tmp.outputStream().use { cover.image.asAndroidBitmap().compress(Bitmap.CompressFormat.JPEG, 90, it) }
            tmp.renameTo(file)
        }
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun getType(uri: Uri) = "image/jpeg"
    override fun query(uri: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?): Cursor? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, s: String?, a: Array<out String>?) = 0
    override fun update(uri: Uri, v: ContentValues?, s: String?, a: Array<out String>?) = 0

    companion object {
        const val AUTHORITY = BuildConfig.APPLICATION_ID + ".covers"
        fun of(songId: String): Uri = Uri.parse("content://$AUTHORITY/" + Uri.encode(songId))
    }
}
