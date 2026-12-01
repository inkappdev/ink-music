package app.ink.music

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

/**
 * A song's words found by hand (#21, the phone's WordsPage): lrclib searched for what you type, one picked and kept; or
 * your own typed or pasted (lrc's [mm:ss.xx] times kept timed). Kept words come before any found (Lyrics.keep). From
 * the player's "no words found" and a song's menu.
 */
@Composable
fun WordsPage(title: String, artist: String, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("${artist.substringBefore(", ")} $title") }
    var hits by remember { mutableStateOf<List<Lyrics.Hit>?>(null) }
    var said by remember { mutableStateOf<String?>(null) }
    var own by remember { mutableStateOf(Lyrics.own(artist, title).orEmpty()) }
    val kept = remember { Lyrics.own(artist, title) != null }
    fun keep(words: String) { Lyrics.keep(artist, title, words); onClose() }
    fun search() {
        if (query.isBlank()) return
        said = "looking"; hits = null
        scope.launch {
            hits = Lyrics.search(query)
            said = when { hits == null -> "lrclib couldn't be reached"; hits!!.isEmpty() -> "none found"; else -> null }
        }
    }
    val list = rememberLazyListState()
    Column(Modifier.fillMaxSize()) {
        Close(onClose)
        LazyColumn(Modifier.fillMaxSize().feather(list), list, contentPadding = PaddingValues(start = SIDE, end = SIDE, top = 16.dp, bottom = 32.dp)) {
            item {
                Column(Modifier.widthIn(max = 640.dp)) {
                    BasicText("LYRICS", style = headline(56.sp))
                    Spacer(Modifier.height(8.dp))
                    BasicText("$title  ·  $artist".lowercase(), style = pixel(12.sp, Ink.mid), maxLines = 1)
                    if (kept) Word("let yours go: back to the ones found", pixel(12.sp, Ink.mid), Modifier.padding(top = 10.dp), touch = 8.dp) { keep("") }
                    Spacer(Modifier.height(24.dp))
                    Field("search lrclib", query, { query = it }, "artist and song") { search() }
                    Word("SEARCH", headline(28.sp, if (query.isNotBlank()) Ink.ink else Ink.mid), touch = 8.dp) { search() }
                    said?.let { BasicText(it, style = pixel(12.sp, Ink.mid), modifier = Modifier.padding(top = 10.dp)) }
                }
            }
            items(hits.orEmpty()) { h ->
                Column(Modifier.widthIn(max = 640.dp).padding(top = 14.dp)) {
                    Word(h.title.uppercase(), headline(20.sp), touch = 4.dp) { keep(h.synced.ifBlank { h.plain }) }
                    val length = if (h.seconds > 0) " · %d:%02d".format(h.seconds / 60, h.seconds % 60) else ""
                    BasicText("${h.artist}${if (h.album.isNotBlank()) " · ${h.album}" else ""}$length · ${if (h.synced.isNotBlank()) "timed" else "words only"}".lowercase(),
                        style = pixel(12.sp, Ink.mid))
                }
            }
            item {
                Column(Modifier.widthIn(max = 640.dp)) {
                    Spacer(Modifier.height(32.dp))
                    BasicText("or your own, typed or pasted (lrc's times kept)", style = pixel(12.sp, Ink.mid))
                    Spacer(Modifier.height(8.dp))
                    // in Archivo as typed (Silkscreen would draw every letter a capital), as the sign-ins' fields
                    BasicTextField(own, { own = it }, textStyle = headline(14.sp), cursorBrush = SolidColor(Ink.ink),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp).typing())
                    Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.line))
                    Word("KEEP", headline(28.sp, if (own.isNotBlank()) Ink.ink else Ink.mid), Modifier.padding(top = 12.dp), touch = 8.dp) { if (own.isNotBlank()) keep(own) }
                }
            }
        }
    }
}
