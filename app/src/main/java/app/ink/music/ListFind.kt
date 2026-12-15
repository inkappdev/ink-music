package app.ink.music

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Finding a song in a list (2026-11-23, asked on r/INKmusic: "search for songs/artists inside playlists"): "find in it"
 * under a list's play and shuffle opens a field; the list shows only the songs whose title, artist or record hold every
 * word typed; "clear" brings them all back.
 */
@Composable
fun ListFind(query: String, onQuery: (String) -> Unit, modifier: Modifier = Modifier, wide: Boolean = false) {
    var open by remember { mutableStateOf(query.isNotEmpty()) }
    Column(modifier) {
        // `wide`: the width it's given, as a search field closed (loved's top, 2026-12-15)
        if (!open) Chip("find in it", false, if (wide) Modifier.fillMaxWidth() else Modifier, act = true) { open = true }
        else {
            Field("find in it", query, onQuery, "a song, an artist, a record", KeyboardType.Text)
            Row {
                Word("clear", pixel(12.sp, Ink.mid), touch = 6.dp) { onQuery(""); open = false }
            }
        }
    }
}

/**
 * Over a list's songs (2026-12-15, every list as loved's): finding in it, the width there is, and covers beside it; the
 * count it narrowed to under. Finding only once there's more than a screen of songs; covers always (a TV has its own).
 */
@Composable
fun FindRow(query: String, onQuery: (String) -> Unit, shown: Int, total: Int, modifier: Modifier = Modifier,
            more: (@Composable () -> Unit)? = null) {
    if (total == 0 && more == null) return
    // `more`: what a list keeps out of the way (radio, keep offline, hide, delete...), a word at the row's end that
    // unfolds them in a card under it (it had stood alone on a line of its own between play and the songs)
    var open by remember { mutableStateOf(false) }
    Column(modifier.padding(bottom = 10.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
            if (total > 8) ListFind(query, onQuery, Modifier.weight(1f), wide = true) else Spacer(Modifier.weight(1f))
            if (!Device.tv && total > 0) CoversWord()
            if (more != null) Chip(if (open) "less" else "more", open, act = true) { open = !open }
        }
        Narrowed(shown, total, query)
        if (open && more != null) {
            val card = Ink.shape(20.dp)
            Column(Modifier.padding(top = 8.dp).fillMaxWidth().clip(card).background(Ink.raised).border(1.dp, Ink.line, card).padding(14.dp)) { more() }
        }
    }
}

/** The songs holding every word of `query` in their title, artist or record (folded: no accents, any case); all for none. */
fun matching(songs: List<Song>, query: String): List<Song> = songs.filter { matches(it, query) }

/** Whether a song holds every word of `query` (a list that needs each song's own place keeps it so). */
fun matches(s: Song, query: String): Boolean {
    val words = Search.fold(query).split(' ').filter { it.isNotEmpty() }
    return words.isEmpty() || Search.fold("${s.title} ${s.artist} ${s.album}").let { hay -> words.all { it in hay } }
}

/** How many of a list `matching` left, said under the field while it narrows ("3 of 210"). */
@Composable
fun Narrowed(shown: Int, of: Int, query: String) {
    if (query.isNotBlank()) BasicText(if (shown == 0) "none of $of" else "$shown of $of", style = pixel(12.sp, Ink.mid), modifier = Modifier.padding(top = 4.dp))
}
