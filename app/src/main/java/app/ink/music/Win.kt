package app.ink.music

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * The window (2026-12-04, Bronson: listen as windows, one block everywhere): a title bar in a colour holding a file name
 * and three buttons (the last filled), a black body, a rim in the same colour. 1.5 dp rim, 8 dp corner, 20 dp bar; the
 * gap between windows is 10 dp. `inverted`: a light body under a black bar (INK's, the page's one light thing).
 */
val WIN = RoundedCornerShape(8.dp)

@Composable
fun Win(name: String, colour: Color, modifier: Modifier = Modifier, inverted: Boolean = false, onClick: (() -> Unit)? = null, body: @Composable ColumnScope.() -> Unit) {
    val bar = if (inverted) Ink.black else colour
    val onBar = if (inverted) colour else Color.Black
    Column(
        modifier.pressScale().clip(WIN).background(if (inverted) colour else Ink.black).border(1.5.dp, colour, WIN)
            .then(if (onClick != null) Modifier.clickable(remember { MutableInteractionSource() }, indication = null, onClick = felt(then = onClick)) else Modifier),
    ) {
        Row(Modifier.fillMaxWidth().height(20.dp).background(bar).padding(horizontal = 7.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            BasicText(name, style = pixel(12.sp, onBar), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Row(Modifier.padding(start = 6.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                repeat(3) { Box(Modifier.size(7.dp).then(if (it == 2) Modifier.background(onBar) else Modifier.border(1.dp, onBar))) }
            }
        }
        body()
    }
}

/** A shelf's head as a prompt: "> made_for_you", its line, if any, dim at the right. */
@Composable
fun Prompt(text: String, line: String? = null) {
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 26.dp, bottom = 10.dp), verticalAlignment = Alignment.Bottom) {
        BasicText("> ", style = pixel(12.sp, Ink.mid))
        BasicText(text.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_'), style = pixel(12.sp), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
        if (line != null) { Box(Modifier.weight(1f)); BasicText(line, style = pixel(12.sp, Ink.mid), maxLines = 1, overflow = TextOverflow.Ellipsis) }
    }
}
