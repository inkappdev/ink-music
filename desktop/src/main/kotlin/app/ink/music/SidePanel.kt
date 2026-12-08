package app.ink.music

import androidx.compose.foundation.background
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.MutableStateFlow

/** The panel sliding in at the right (2026-12-07, as BitChord's): "up next" or "lyrics" (null: shut), from the player bar's words. */
object SidePanel {
    val which = MutableStateFlow<String?>(null)
    fun toggle(w: String) { which.value = if (which.value == w) null else w }
}

@Composable
fun SidePanelView(open: (Page) -> Unit) {
    val which by SidePanel.which.collectAsState()
    val now by Player.now.collectAsState()
    // above the bar along the foot, under the window's top; a solid card, as the bar is
    Column(Modifier.padding(top = TOP + 12.dp, bottom = 116.dp, end = 12.dp).width(360.dp).fillMaxHeight()
        .clip(RoundedCornerShape(28.dp)).background(Ink.high).padding(top = 12.dp)) {
        // what's playing as a sleeve (the radio sleeves' language): the cover's middle band across the top, a solid banner over its
        // foot with the name big and the artist under it, the panel's close at the banner's end
        now?.song?.let { song ->
            // the cover's middle band in a rounded window of its own with a margin round it, the name and the artist under it, the close a
            // round button at the end (2026-12-07: the cover and the banner were cut square against each other)
            Column(Modifier.padding(horizontal = 14.dp).fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Ink.black).padding(8.dp)) {
                Box(Modifier.fillMaxWidth().height(116.dp).clip(RoundedCornerShape(15.dp)), contentAlignment = androidx.compose.ui.Alignment.Center) {
                    Box(Modifier.fillMaxSize().clipToBounds(), contentAlignment = androidx.compose.ui.Alignment.Center) {
                        CoverOf(song, song.album.ifEmpty { song.title }, Modifier.requiredSize(320.dp), px = 640)
                    }
                }
                Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 2.dp, top = 12.dp, bottom = 6.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        BasicText(song.title, style = headline(20.sp), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        BasicText(song.artist.lowercase(), style = pixel(12.sp, Ink.mid), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.padding(top = 3.dp))
                    }
                    Box(Modifier.padding(start = 8.dp).size(32.dp).clip(androidx.compose.foundation.shape.CircleShape).background(Ink.high)
                        .clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null, onClick = felt { SidePanel.which.value = null }),
                        contentAlignment = androidx.compose.ui.Alignment.Center) { Chevron('r', Ink.mid, size = 18.dp) }
                }
            }
        }
        androidx.compose.foundation.layout.Spacer(Modifier.height(12.dp))
        // up next / lyrics as a segmented pill, the chosen one raised
        Row(Modifier.padding(horizontal = 14.dp).fillMaxWidth().clip(RoundedCornerShape(50)).background(Ink.raised).padding(3.dp)) {
            listOf("up next", "lyrics").forEach { w ->
                val on = which == w
                BasicText(w, style = pixel(13.sp, if (on) Ink.ink else Ink.mid).copy(textAlign = androidx.compose.ui.text.style.TextAlign.Center), modifier = Modifier.weight(1f).clip(RoundedCornerShape(50))
                    .background(if (on) Ink.high else androidx.compose.ui.graphics.Color.Transparent)
                    .clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null, onClick = felt { SidePanel.which.value = w })
                    .padding(vertical = 7.dp))
            }
        }
        if (which == "up next") {
            val q by Player.queue.collectAsState()
            BasicText(withDots("${q.size} in the queue", 12.sp), style = pixel(12.sp, Ink.mid), modifier = Modifier.padding(start = 26.dp, top = 14.dp, bottom = 6.dp))
        } else androidx.compose.foundation.layout.Spacer(Modifier.height(10.dp))
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (which == "lyrics") {
                val song = now?.song
                if (song == null) DotEmpty("Nothing playing", "pick a song and it lands here", modifier = Modifier.padding(16.dp))
                else {
                    val lines = rememberLyrics(song)
                    val pos by Player.position.collectAsState()
                    if (lines.isNullOrEmpty()) BasicText(lyricsSaid(lines), style = pixel(13.sp, Ink.mid), modifier = Modifier.padding(16.dp))
                    else LyricsBlock(lines, lines.indexOfLast { it.at <= pos + Lyrics.LEAD }, Modifier.fillMaxSize().padding(horizontal = 22.dp), onSeek = Player::seek, position = pos, tall = true)
                }
            } else QueueList(open, rememberLazyListState(), PaddingValues(start = 26.dp, end = 26.dp, bottom = 16.dp), Modifier.fillMaxSize(), follow = true)
        }
    }
}
