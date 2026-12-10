package app.ink.music

import androidx.compose.ui.layout.layout
import androidx.compose.ui.zIndex
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth as fmw
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** How a playlist's table is ordered (2026-12-07): as it came, or by a column. */
enum class ListSort(val word: String) { ADDED("as it is"), TITLE("title"), ARTIST("artist"), TIME("longest") }

fun List<Song>.inOrder(sort: ListSort): List<Song> = when (sort) {
    ListSort.ADDED -> this
    ListSort.TITLE -> sortedBy { it.title.lowercase() }
    ListSort.ARTIST -> sortedBy { it.artist.lowercase() }
    ListSort.TIME -> sortedByDescending { it.duration }
}

/**
 * The bar over a long playlist's table (2026-12-07, Bronson: the find box was big and floating): a slim search pill, how
 * many it narrowed to, and the order at the right, all on the row the table's head sits under.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun ListBar(find: String, onFind: (String) -> Unit, shown: Int, total: Int, sort: ListSort?, onSort: (ListSort) -> Unit, modifier: Modifier = Modifier, bare: Boolean = false) {
    val pill = androidx.compose.foundation.shape.RoundedCornerShape(50)
    // a small pill at rest that opens into the search box when it's clicked (2026-12-07, Bronson), and folds back when it's
    // empty and let go; the bar is pinned over the table (stickyHeader), so it's there however far the list is scrolled
    var open by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(find.isNotEmpty()) }
    val focus = androidx.compose.runtime.remember { androidx.compose.ui.focus.FocusRequester() }
    // the first report of a field not yet focused must not fold it again before its focus has come
    var gotFocus by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    val wide by androidx.compose.animation.core.animateDpAsState(if (open) 320.dp else 84.dp, androidx.compose.animation.core.tween(Motion.ENTER, easing = Motion.expo), label = "find")
    androidx.compose.runtime.LaunchedEffect(open) { if (open) runCatching { focus.requestFocus() } }
    Row(if (bare) modifier else modifier.widthIn(max = 1100.dp).fillMaxWidth().background(Ink.black).padding(top = 4.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        // bare (in the library bar, among the filters): the pill opens over its neighbours, black, taking only its resting room
        // in the row till something's typed, so they don't reflow every frame of the opening (the glitch)
        val rest = 84.dp
        Box(Modifier.then(if (!bare) Modifier else Modifier.zIndex(1f).layout { m, c ->
            val p = m.measure(androidx.compose.ui.unit.Constraints())
            val w = (if (find.isNotEmpty()) p.width else minOf(p.width, rest.roundToPx()))
            layout(w, p.height) { p.place(0, 0) }
        }).width(wide).clip(pill).background(Ink.black).border(1.dp, if (open) Ink.mid else Ink.line, pill)
            .then(if (!open) Modifier.clickable(androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null) { open = true } else Modifier)
            .padding(horizontal = 18.dp, vertical = 9.dp)) {
            if (!open) BasicText("find", style = pixel(13.sp, Ink.mid), maxLines = 1, softWrap = false)
            else {
                // one line however narrow the pill still is: wrapping in its first frames made the opening jump
                if (find.isEmpty()) BasicText("find in this list", style = pixel(13.sp, Ink.dim), maxLines = 1, softWrap = false)
                BasicTextField(find, onFind, singleLine = true, textStyle = pixel(13.sp, Ink.ink), cursorBrush = SolidColor(Ink.ink),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus).onFocusChanged { if (it.isFocused) gotFocus = true else if (gotFocus && find.isEmpty()) { open = false; gotFocus = false } })
            }
        }
        if (find.isNotEmpty()) {
            Word("clear", pixel(12.sp, Ink.mid), Modifier.padding(start = 12.dp), touch = 6.dp) { onFind(""); open = false }
            if (!bare) BasicText(if (shown == 0) "none of $total" else "$shown of $total", style = pixel(12.sp, Ink.mid), modifier = Modifier.padding(start = 12.dp))
        }
        if (!bare) Spacer(Modifier.weight(1f))
        if (sort != null) DropWord(sort.word, lit = sort != ListSort.ADDED, chip = true, rows = ListSort.entries.map { o -> DropRow(o.word, null, o == sort) { onSort(o) } })
    }
}

/** The artists most in a playlist, each a chip that narrows it to them; again, back to all. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun TopArtists(songs: List<Song>, find: String, onPick: (String) -> Unit, modifier: Modifier = Modifier) {
    val top = androidx.compose.runtime.remember(songs) {
        songs.groupBy { it.artist.substringBefore(",").trim() }.filter { it.key.isNotBlank() && it.value.size >= 2 }
            .entries.sortedByDescending { it.value.size }.take(6).map { it.key to it.value.size }
    }
    if (top.isEmpty()) return
    Column(modifier.padding(top = 22.dp)) {
        BasicText("Most in it", style = headline(15.sp, Ink.ink))
        androidx.compose.foundation.layout.FlowRow(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            top.forEach { (name, n) -> Chip("${name.lowercase()}  $n", find.equals(name, true)) { onPick(if (find.equals(name, true)) "" else name) } }
        }
    }
}

/** The songs' and artists' find (2026-12-07): in the bar beside the order, so it's always there; the page under narrows to it. */
object LibFind { val text = kotlinx.coroutines.flow.MutableStateFlow("") }
