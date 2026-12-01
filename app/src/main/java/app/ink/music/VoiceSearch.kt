package app.ink.music

import android.app.Activity
import android.app.SearchManager
import android.content.ComponentName
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.MoreExecutors

/**
 * "Play ... on ink music" from the Assistant (the phone, or the car): the asking (MEDIA_PLAY_FROM_SEARCH) is what makes
 * ink music a music app the Assistant may hand a song to. The words go to the player as a search ([Auto.found], as the
 * car's own voice asks do); nothing said ("play ink music"), whatever was playing carries on. Nothing's shown.
 */
class VoiceSearch : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val query = intent?.getStringExtra(SearchManager.QUERY)?.trim().orEmpty()
        val app = applicationContext
        val future = MediaController.Builder(app, SessionToken(app, ComponentName(app, PlayerService::class.java))).buildAsync()
        future.addListener({
            val controller = runCatching { future.get() }.getOrNull() ?: return@addListener
            if (query.isNotEmpty()) {
                controller.setMediaItem(
                    MediaItem.Builder().setMediaId("voice:$query")
                        .setRequestMetadata(MediaItem.RequestMetadata.Builder().setSearchQuery(query).build()).build(),
                )
                controller.prepare()
            }
            controller.play()
            // let go once the player's had time to take it (its search waits for the library, a few seconds at most);
            // the player's session plays on by itself
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ controller.release() }, 15_000)
        }, MoreExecutors.directExecutor())
        finish()
    }
}
