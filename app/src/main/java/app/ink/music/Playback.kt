package app.ink.music

import android.content.ComponentName
import android.content.Context
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** What's playing, as the screens show it. */
data class Now(
    val song: Song?,          // the library's song (null: not one of the phone's, or not read yet)
    val title: String,
    val artist: String,
    val album: String,
    val duration: Long,       // ms, 0 not known yet
    val position: Long,       // ms at `at`
    val at: Long,             // elapsedRealtime of that position
    val playing: Boolean,     // meant to play (also while it buffers)
    val moving: Boolean,      // the position is actually advancing
    val index: Int,
    val count: Int,
) {
    fun positionNow(): Long =
        if (!moving) position else (position + SystemClock.elapsedRealtime() - at).coerceAtMost(if (duration > 0) duration else Long.MAX_VALUE)
}

/** The screens' hold on the player: a controller to [PlayerService], while a screen is up. */
object Playback {
    private var controller: MediaController? = null
    private var connecting = false
    private val _now = MutableStateFlow<Now?>(null)
    val now: StateFlow<Now?> = _now

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) = update()
    }

    fun connect(ctx: Context) {
        if (controller != null || connecting) return
        connecting = true
        val token = SessionToken(ctx, ComponentName(ctx, PlayerService::class.java))
        val future = MediaController.Builder(ctx, token).buildAsync()
        future.addListener({
            connecting = false
            controller = runCatching { future.get() }.getOrNull()?.also { it.addListener(listener) }
            update()
        }, ContextCompat.getMainExecutor(ctx))
    }

    fun release() {
        controller?.run { removeListener(listener); release() }
        controller = null
    }

    private fun update() {
        val c = controller ?: return
        val item = c.currentMediaItem ?: return run { _now.value = null }
        val md = c.mediaMetadata
        val song = item.mediaId.toLongOrNull()?.let(Library::song)
        _now.value = Now(
            song = song,
            title = md.title?.toString() ?: song?.title.orEmpty(),
            artist = md.artist?.toString() ?: song?.artist.orEmpty(),
            album = md.albumTitle?.toString() ?: song?.album.orEmpty(),
            duration = c.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: song?.duration ?: 0L,
            position = c.currentPosition.coerceAtLeast(0),
            at = SystemClock.elapsedRealtime(),
            playing = c.playWhenReady,
            moving = c.isPlaying,
            index = c.currentMediaItemIndex,
            count = c.mediaItemCount,
        )
    }

    /** Plays `songs` from `start`, as a queue. */
    fun play(songs: List<Song>, start: Int) {
        val c = controller ?: return
        if (songs.isEmpty()) return
        c.setMediaItems(songs.map(::item), start.coerceIn(songs.indices), 0)
        c.prepare()
        c.play()
    }

    fun toggle() { controller?.run { if (playWhenReady) pause() else { if (playbackState == Player.STATE_IDLE) prepare(); play() } } }
    fun next() { controller?.seekToNextMediaItem() }
    /** Back: to the song's start, or the song before when it's only just begun (as every player). */
    fun previous() { controller?.seekToPrevious() }
    fun seek(ms: Long) { controller?.seekTo(ms) }

    private fun item(s: Song) = MediaItem.Builder()
        .setMediaId(s.id.toString())
        .setUri(s.uri)
        .setRequestMetadata(MediaItem.RequestMetadata.Builder().setMediaUri(s.uri).build())
        .setMediaMetadata(
            MediaMetadata.Builder().setTitle(s.title).setArtist(s.artist).setAlbumTitle(s.album)
                .setAlbumArtist(s.albumArtist).setTrackNumber(s.track).setIsPlayable(true).build(),
        )
        .build()
}
