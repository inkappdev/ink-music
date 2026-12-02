package app.ink.music

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * One of Spotify's playlists or records, opened from listen's shelves: its songs as Spotify says them, a tap on one
 * played from there (its songs found on YouTube Music as an import's are), play and shuffle for the whole.
 */
@Composable
fun SpotifyListPage(item: SpotifyHome.Item, pages: Pages) {
    val ctx = LocalContext.current
    val songs by produceState<List<SpotifyLibrary.Said>?>(null, item.uri) {
        value = withContext(Dispatchers.IO) {
            val pass = Spotify.passFor(ctx)
            if (pass == null) emptyList() else runCatching { SpotifyHome.songs(item, pass) }.getOrDefault(emptyList())
        }
    }
    val list = pageList()
    FrostedPage(onClose = { pages.close() }) { frost, top ->
        ListPageBody(frost, top, list, head = { Column(Modifier.cascade(0)) {
            val name = item.name.uppercase()
            item.art?.let { art -> Box {
                val face = remember(item.uri) { faceSong(item.name, art) }
                // a playlist in the print chosen for lists, a record as it is
                if (item.kind == SpotifyHome.Kind.PLAYLIST) Covered(face, Modifier.size(168.dp), px = 600)
                else CoverOf(face, item.name, Modifier.size(168.dp), px = 600)
                BasicText(name, style = headline(36.sp), maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 128.dp))
            } } ?: BasicText(name, style = headline(36.sp), maxLines = 3, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(8.dp))
            val all = songs
            BasicText(
                if (all == null) "reading it from spotify" else listOf(item.said.takeIf { it.isNotBlank() },
                    "${all.size} ${if (all.size == 1) "song" else "songs"}", "played from youtube music").filterNotNull().joinToString("   "),
                style = pixel(12.sp, Ink.mid),
            )
            Spacer(Modifier.height(16.dp))
            if (!all.isNullOrEmpty()) Row(verticalAlignment = Alignment.CenterVertically) {
                Word("play", pixel(14.sp), Modifier.padding(end = 26.dp), touch = 8.dp) { SpotifyShelves.play(ctx, item) }
                Word("shuffle", pixel(14.sp, Ink.mid), Modifier.padding(end = 26.dp), touch = 8.dp) { SpotifyShelves.play(ctx, item, shuffle = true) }
            }
            Spacer(Modifier.height(14.dp))
        }}) {
            // no keys: a playlist can hold one song twice
            itemsIndexed(songs.orEmpty()) { i, s ->
                Column(Modifier.cascade(i + 1).fillMaxWidth()
                    .clickable(remember { MutableInteractionSource() }, indication = null, onClick = felt { SpotifyShelves.play(ctx, item, startAt = i) })
                    .padding(vertical = 8.dp)) {
                    BasicText(s.title.uppercase(), style = headline(19.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    BasicText(s.artist.lowercase(), style = pixel(12.sp, Ink.mid), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
