package app.ink.music

import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import android.os.Handler
import android.os.Looper
import org.json.JSONArray
import org.json.JSONObject
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture

/**
 * The player, in its own process (`:player`): ExoPlayer behind a media session, so the
 * notification, the lock screen, headphones and Bluetooth buttons, other apps' controls (ink's
 * home among them) and audio focus all come with it. The screens talk to it as a controller.
 */
class PlayerService : MediaSessionService() {
    private var session: MediaSession? = null
    private val prefs by lazy { getSharedPreferences("queue", MODE_PRIVATE) }
    private val main = Handler(Looper.getMainLooper())
    // while it plays, where it is is kept every 15 s (and on every pause and stop)
    private val keepPlace = object : Runnable {
        override fun run() {
            session?.player?.let { if (it.isPlaying) { place(it); heard(it) } }
            main.postDelayed(this, 15_000)
        }
    }
    // a server song heard far enough (half of it, or four minutes, as Last.fm counts) is told to
    // the server once; "playing now" as it starts
    private val net = java.util.concurrent.Executors.newSingleThreadExecutor()
    private var told: String? = null

    private fun heard(p: Player) {
        val id = p.currentMediaItem?.mediaId ?: return
        if (!id.startsWith("n") || told == id) return
        val length = p.duration.takeIf { it > 0 } ?: return
        if (p.currentPosition >= minOf(length / 2, 240_000L)) {
            told = id
            net.execute { Server.scrobble(this, id, done = true) }
        }
    }

    override fun onCreate() {
        super.onCreate()
        val player = ExoPlayer.Builder(this)
            .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), true)
            .setHandleAudioBecomingNoisy(true)   // headphones out: pause
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()
        // the queue as it was left: there, paused, ready to go on
        kept()?.let { (items, index, at) -> player.setMediaItems(items, index, at); player.prepare() }
        player.addListener(object : Player.Listener {
            override fun onEvents(p: Player, events: Player.Events) {
                if (events.containsAny(Player.EVENT_TIMELINE_CHANGED, Player.EVENT_MEDIA_ITEM_TRANSITION)) keep(p)
                if (events.contains(Player.EVENT_MEDIA_ITEM_TRANSITION)) {
                    told = null
                    p.currentMediaItem?.mediaId?.takeIf { it.startsWith("n") }?.let { id -> net.execute { Server.scrobble(this@PlayerService, id, done = false) } }
                }
                if (events.contains(Player.EVENT_IS_PLAYING_CHANGED)) place(p)
            }
        })
        main.post(keepPlace)
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, Main::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        session = MediaSession.Builder(this, player)
            .setSessionActivity(open)
            .setCallback(object : MediaSession.Callback {
                // a controller's items arrive without their address (Media3 keeps it from crossing
                // over): it rides in the request's metadata, put back here
                override fun onAddMediaItems(
                    session: MediaSession, controller: MediaSession.ControllerInfo, items: MutableList<MediaItem>,
                ): ListenableFuture<MutableList<MediaItem>> = Futures.immediateFuture(
                    items.map { it.buildUpon().setUri(it.requestMetadata.mediaUri ?: Uri.parse(it.mediaId)).build() }.toMutableList(),
                )

                // a headset's play, the system's resume card after a restart: the queue as it was left
                override fun onPlaybackResumption(
                    mediaSession: MediaSession, controller: MediaSession.ControllerInfo,
                ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
                    val (items, index, at) = kept() ?: return Futures.immediateFailedFuture(UnsupportedOperationException("nothing kept"))
                    return Futures.immediateFuture(MediaSession.MediaItemsWithStartPosition(items, index, at))
                }
            })
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    /** The queue: each song's id, address and words, which is playing, and where. */
    private fun keep(p: Player) {
        val list = JSONArray()
        for (i in 0 until p.mediaItemCount) {
            val item = p.getMediaItemAt(i)
            val md = item.mediaMetadata
            val uri = item.localConfiguration?.uri ?: item.requestMetadata.mediaUri ?: continue
            list.put(JSONObject().put("id", item.mediaId).put("uri", uri.toString())
                .put("title", md.title?.toString().orEmpty()).put("artist", md.artist?.toString().orEmpty())
                .put("album", md.albumTitle?.toString().orEmpty()).put("albumArtist", md.albumArtist?.toString().orEmpty()))
        }
        prefs.edit().putString("items", list.toString()).putInt("index", p.currentMediaItemIndex).putLong("at", p.currentPosition).apply()
    }

    private fun place(p: Player) {
        if (p.mediaItemCount > 0) prefs.edit().putInt("index", p.currentMediaItemIndex).putLong("at", p.currentPosition).apply()
    }

    /** The queue as kept, or null (none, or unreadable). */
    private fun kept(): Triple<List<MediaItem>, Int, Long>? = runCatching {
        val a = JSONArray(prefs.getString("items", null) ?: return null)
        val items = (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            val uri = Uri.parse(o.getString("uri"))
            MediaItem.Builder().setMediaId(o.getString("id")).setUri(uri)
                .setRequestMetadata(MediaItem.RequestMetadata.Builder().setMediaUri(uri).build())
                .setMediaMetadata(MediaMetadata.Builder().setTitle(o.optString("title")).setArtist(o.optString("artist"))
                    .setAlbumTitle(o.optString("album")).setAlbumArtist(o.optString("albumArtist")).setIsPlayable(true).build())
                .build()
        }
        if (items.isEmpty()) null
        else Triple(items, prefs.getInt("index", 0).coerceIn(items.indices), prefs.getLong("at", 0L).coerceAtLeast(0))
    }.getOrNull()

    override fun onDestroy() {
        main.removeCallbacksAndMessages(null)
        net.shutdown()
        session?.player?.let(::place)
        session?.run { player.release(); release() }
        session = null
        super.onDestroy()
    }
}
