package app.ink.music

import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.flow.MutableStateFlow

object DownloadSong {
    val notice = MutableStateFlow("")
    fun save(s: Song) {
        val name = FlacDownload.name(s.artist, s.title)
        val music = File(System.getProperty("user.home"), "Music")
        val dest = File(music, name)
        if (dest.exists()) { notice.value = "Already in Music"; return }
        FlacDownload.start(name, s.duration, Home.dir, listOf(
            { Offline.file(s.id)?.toURI()?.toString() },
            {
                val remote = if (s.server) s else Library.songs.value.firstOrNull {
                    it.server && it.title.equals(s.title, ignoreCase = true) &&
                        it.artist.equals(s.artist, ignoreCase = true) &&
                        s.duration > 0 && kotlin.math.abs(it.duration - s.duration) <= 5000
                }
                remote?.let { Server.stream(it) }
            },
            { Extensions.stream(s, ahead = true, original = true) }
        ), { notice.value = it }) { staged ->
            music.mkdirs()
            val part = File.createTempFile(".song-", ".part", music)
            try {
                staged.copyTo(part, overwrite = true)
                Files.move(part.toPath(), dest.toPath())
                true
            } catch (_: java.nio.file.FileAlreadyExistsException) { false }
            finally { part.delete() }
        }
    }
}
