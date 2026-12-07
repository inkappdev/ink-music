package app.ink.music

import androidx.compose.foundation.background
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
    Column(Modifier.padding(top = TOP + 12.dp, bottom = 96.dp, end = 12.dp).width(360.dp).fillMaxHeight()
        .clip(RoundedCornerShape(28.dp)).background(Ink.high).padding(top = 14.dp)) {
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Chip("up next", which == "up next") { SidePanel.which.value = "up next" }
            Chip("lyrics", which == "lyrics") { SidePanel.which.value = "lyrics" }
            androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
            Chevron('r', Ink.mid, size = 20.dp) { SidePanel.which.value = null }
        }
        androidx.compose.foundation.layout.Spacer(Modifier.height(10.dp))
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (which == "lyrics") {
                val song = now?.song
                if (song == null) BasicText("nothing is playing", style = pixel(13.sp, Ink.mid), modifier = Modifier.padding(16.dp))
                else {
                    val lines = rememberLyrics(song)
                    val pos by Player.position.collectAsState()
                    if (lines.isNullOrEmpty()) BasicText(lyricsSaid(lines), style = pixel(13.sp, Ink.mid), modifier = Modifier.padding(16.dp))
                    else LyricsBlock(lines, lines.indexOfLast { it.at <= pos + Lyrics.LEAD }, Modifier.fillMaxSize().padding(horizontal = 16.dp), small = true, onSeek = Player::seek, position = pos)
                }
            } else QueueList(open, rememberLazyListState(), PaddingValues(start = 10.dp, end = 10.dp, bottom = 16.dp), Modifier.fillMaxSize(), follow = true)
        }
    }
}
