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
    val shuffle: Boolean = false,
    val repeat: Int = Player.REPEAT_MODE_OFF,
    val sleepAt: Long = 0L,   // the sleep timer's end (wall clock ms), PlayerService.SLEEP_END_OF_SONG, or 0
) {
    fun positionNow(): Long =
        if (!moving) position else (position + SystemClock.elapsedRealtime() - at).coerceAtMost(if (duration > 0) duration else Long.MAX_VALUE)
}

/** A song in the queue, as the queue page lists it. */
data class Queued(val title: String, val artist: String, val song: Song?)

/** The screens' hold on the player: a controller to [PlayerService], while a screen is up. */
object Playback {
    private var controller: MediaController? = null
    private var connecting = false
    private val _now = MutableStateFlow<Now?>(null)
    val now: StateFlow<Now?> = _now
    private val _queue = MutableStateFlow<List<Queued>>(emptyList())
    val queue: StateFlow<List<Queued>> = _queue

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            // the queue read again only when it changed (a long one is a thousand items)
            if (events.contains(Player.EVENT_TIMELINE_CHANGED)) readQueue()
            update()
        }
    }

    private fun readQueue() {
        val c = controller ?: return
        _queue.value = (0 until c.mediaItemCount).map { i ->
            val item = c.getMediaItemAt(i)
            val song = songOf(item.mediaId)
            Queued(item.mediaMetadata.title?.toString() ?: song?.title.orEmpty(), item.mediaMetadata.artist?.toString() ?: song?.artist.orEmpty(), song)
        }
    }

    fun connect(ctx: Context) {
        if (controller != null || connecting) return
        connecting = true
        val token = SessionToken(ctx, ComponentName(ctx, PlayerService::class.java))
        val future = MediaController.Builder(ctx, token)
            .setListener(object : MediaController.Listener {
                // the sleep timer, as the player says it
                override fun onExtrasChanged(controller: MediaController, extras: android.os.Bundle) {
                    sleepAt = extras.getLong(PlayerService.SLEEP_AT); update()
                }
            })
            .buildAsync()
        future.addListener({
            connecting = false
            controller = runCatching { future.get() }.getOrNull()?.also {
                it.addListener(listener)
                sleepAt = it.sessionExtras.getLong(PlayerService.SLEEP_AT)
            }
            readQueue()
            update()
        }, ContextCompat.getMainExecutor(ctx))
    }

    fun release() {
        controller?.run { removeListener(listener); release() }
        controller = null
    }

    private var sleepAt = 0L

    private fun update() {
        val c = controller ?: return
        val item = c.currentMediaItem ?: return run { _now.value = null }
        val md = c.mediaMetadata
        val song = songOf(item.mediaId)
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
            shuffle = c.shuffleModeEnabled,
            repeat = c.repeatMode,
            sleepAt = sleepAt,
        )
    }

    /** The library's song for a queue item (a queue kept before ids carried their source: a bare number is a file). */
    private fun songOf(id: String) = Library.song(id) ?: id.takeIf { it.all(Char::isDigit) }?.let { Library.song("l$it") }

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
    fun shuffle() { controller?.run { shuffleModeEnabled = !shuffleModeEnabled } }
    /** Off, then the whole queue again, then this song again. */
    fun repeat() {
        controller?.run {
            repeatMode = when (repeatMode) { Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL; Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE; else -> Player.REPEAT_MODE_OFF }
        }
    }
    /** The sleep timer: in `ms`, at the song's end (PlayerService.SLEEP_END_OF_SONG), or off (0). */
    fun sleep(ms: Long) {
        controller?.sendCustomCommand(
            androidx.media3.session.SessionCommand(PlayerService.SLEEP, android.os.Bundle.EMPTY),
            android.os.Bundle().apply { putLong(PlayerService.SLEEP_MS, ms) },
        )
    }
    /** The queue's `index`th song, from its start. */
    fun jump(index: Int) { controller?.run { if (index in 0 until mediaItemCount) { seekTo(index, 0); play() } } }
    fun move(from: Int, to: Int) { controller?.run { if (from in 0 until mediaItemCount && to in 0 until mediaItemCount) moveMediaItem(from, to) } }
    fun remove(index: Int) { controller?.run { if (index in 0 until mediaItemCount) removeMediaItem(index) } }

    /** After the song playing (nothing playing: it plays). */
    fun playNext(s: Song) {
        val c = controller ?: return
        if (c.mediaItemCount == 0) return play(listOf(s), 0)
        c.addMediaItem(c.currentMediaItemIndex + 1, item(s))
    }

    /** At the queue's end (nothing playing: it plays). */
    fun add(s: Song) {
        val c = controller ?: return
        if (c.mediaItemCount == 0) return play(listOf(s), 0)
        c.addMediaItem(item(s))
    }

    fun item(s: Song) = MediaItem.Builder()
        .setMediaId(s.id)
        .setUri(s.uri)
        .setRequestMetadata(MediaItem.RequestMetadata.Builder().setMediaUri(s.uri).build())
        .setMediaMetadata(
            MediaMetadata.Builder().setTitle(s.title).setArtist(s.artist).setAlbumTitle(s.album)
                .setAlbumArtist(s.albumArtist).setTrackNumber(s.track).setIsPlayable(true).build(),
        )
        .build()
}
