package app.ink.music

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.chrisbanes.haze.hazeSource

/**
 * INK as a door on listen (2026-12-04, with the bottom bar, which has no INK place): one white card on the black page, the
 * only light thing on it. A giant dotted INK runs across its top, then the week's covers in the dither beside what the
 * issue is called and what INK is, and a black pill to go in. A tap anywhere opens INK as a page.
 */
@Composable
fun InkDoor(pages: Pages) {
    val ctx = LocalContext.current
    LaunchedEffect(Unit) { Weekly.load(ctx) }
    val weeks by Weekly.weeks.collectAsState()
    val week = weeks.firstOrNull()
    val less by Moves.less.collectAsState()
    val shape = RoundedCornerShape(30.dp)
    val faint = Ink.black.copy(alpha = .62f)
    Column(
        Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp).fillMaxWidth().pressScale().clip(shape).background(Ink.ink)
            .clickable(remember { MutableInteractionSource() }, indication = null, onClick = felt { pages.open(Page.Ink) }),
    ) {
        Spacer(Modifier.height(14.dp))
        // the giant word, dotted, running off both edges
        Marquee("ink", !less, Modifier.fillMaxWidth(), size = 120.sp, color = Ink.black)
        Row(Modifier.padding(start = 22.dp, end = 22.dp, top = 4.dp), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                BasicText(listOfNotNull("ink weekly", week?.let { "vol ${it.week}" }).joinToString("  ·  "), style = pixel(12.sp, faint))
                if (week != null && !week.tape) BasicText(week.title.head(), style = headline(26.sp, Ink.black).copy(lineHeight = 26.sp),
                    maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
                BasicText("critics, djs and radio, picked fresh every day", style = pixel(12.sp, faint), modifier = Modifier.padding(top = 8.dp))
            }
            if (week != null) {
                Spacer(Modifier.width(16.dp))
                WeekCover(week, Modifier.size(96.dp).clip(RoundedCornerShape(14.dp)))
            }
        }
        Row(Modifier.padding(start = 22.dp, end = 22.dp, top = 18.dp, bottom = 22.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.clip(RoundedCornerShape(50)).background(Ink.black).padding(horizontal = 22.dp, vertical = 11.dp)) {
                BasicText("open ink", style = pixel(14.sp, Ink.ink))
            }
            Spacer(Modifier.weight(1f))
            BasicText("no. ${Moment.issue()}", style = pixel(12.sp, faint))
        }
    }
}

/** INK as a page of its own: what its place on the library holds, reached from the door on listen. */
@Composable
fun InkPage(pages: Pages) {
    val state = rememberLazyListState()
    FrostedPage(onClose = { pages.close() }) { frost, top ->
        Box(Modifier.fillMaxSize().hazeSource(frost).windowInsetsPadding(bars.only(WindowInsetsSides.Horizontal))) {
            ExplorePage(pages, PaddingValues(top = top + 6.dp, bottom = LocalFoot.current + 24.dp), state)
        }
    }
}
