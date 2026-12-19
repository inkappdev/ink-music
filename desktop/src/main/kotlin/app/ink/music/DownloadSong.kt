package app.ink.music

import kotlinx.coroutines.flow.MutableStateFlow

object DownloadSong {
    val notice = MutableStateFlow("")
    fun save(s: Song) {
        val name = FlacDownload.name(s.artist, s.title)
        val target = runCatching { FlacFolder.load(Home.dir) }.getOrElse {
            notice.value = "Choose a download folder again"
            return
        }
        val track = YourExtensions.Track(s.title, s.artist, s.album, s.duration, s.id.drop(1))
        val fallback = if (Local.on) emptyList() else
            CloudFolder.sources(Home.dir, name) + Extensions.downloads(track) + ProviderDirectory.sources(Home.dir, track)
        FlacDownload.start(name, s.duration, Home.dir, listOf(
            { Offline.file(s.id)?.toURI()?.toString() },
            {
                val remote = if (s.server) s else Library.songs.value.firstOrNull {
                    it.server && it.title.equals(s.title, ignoreCase = true) &&
                        it.artist.equals(s.artist, ignoreCase = true) &&
                        s.duration > 0 && kotlin.math.abs(it.duration - s.duration) <= 5000
                }
                remote?.let { Server.stream(it) }
            }
        ), { notice.value = it },
            mornye = if (Local.on) null else ({ Mornye.download(Home.dir, track) }),
            fallback = fallback, destination = target.label, available = { target.available(name) }) {
            target.publish(name, it)
        }
    }
}
