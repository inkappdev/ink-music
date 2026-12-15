package app.ink.music

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.window.WindowDraggableArea
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowScope

/**
 * The window without its system frame, on Linux (2026-12-07, Bronson, after Mochy: "no top bar, minimize and close on an
 * island"): black to the very top, a small capsule at the right with minimize, maximize and close, the strip beside it
 * dragging the window (a double click maximizes) (the window isn't sized by dragging its edges: 2026-12-07, Bronson; maximize and restore are the island's).
 * Only where it's known to be wanted (2026-12-15, Bronson, on Omarchy: two bars, its hyprbars' and the island under it):
 * a desktop that frames its windows and leaves one alone that asks for none (GNOME, KDE, XFCE...), where without the
 * island there'd be no buttons at all. Anywhere else, a tiling one above all (Hyprland, sway, niri, i3) or one not
 * known, the system's: its own bar where it draws one (Omarchy's), none where none is the way (plain Hyprland, sway),
 * a stacking manager's frame where it's one of those (Openbox). At worst one bar, never two, never none. Chosen in
 * settings either way (`framed` or `frameless` in the data folder); INK_FRAMED set keeps the system's.
 */
object Frameless {
    /** The desktops whose window managers frame their windows, and take a window's asking for no frame. */
    val stacking = listOf("GNOME", "KDE", "XFCE", "CINNAMON", "MATE", "UNITY", "BUDGIE", "LXQT", "LXDE", "PANTHEON", "DEEPIN")
    private val desktop = (System.getenv("XDG_CURRENT_DESKTOP") ?: "").uppercase()
    /** This desktop frames its windows (so ink's island, unless chosen otherwise). */
    val framing: Boolean = stacking.any { it in desktop }
    private val system = java.io.File(Home.dir, "framed")
    private val ink = java.io.File(Home.dir, "frameless")
    /** "ink" or "system" when chosen in settings; null: as the desktop is. */
    val wanted: String? = if (system.exists()) "system" else if (ink.exists()) "ink" else null
    fun choose(to: String) = runCatching {
        if (to == "ink") { ink.writeText(""); system.delete() } else { system.writeText(""); ink.delete() }
    }
    val on: Boolean = !Home.mac && !Home.windows && System.getenv("INK_FRAMED") == null && (wanted ?: if (framing) "ink" else "system") == "ink"
    /** The strip along the top the island and the dragging take (the pages begin under it). */
    val HEIGHT = 40.dp
}

/** The strip, the island and the edge handles, over the page. */
@Composable
fun WindowScope.FramelessChrome() {
    if (!Frameless.on || Win.full) return
    val state = Win.state ?: return
    val maxed = state.placement == WindowPlacement.Maximized
    fun toggle() { state.placement = if (state.placement == WindowPlacement.Maximized) WindowPlacement.Floating else WindowPlacement.Maximized }
    Box(Modifier.fillMaxSize()) {
        // the strip: drags the window; a double click maximizes
        WindowDraggableArea(Modifier.fillMaxWidth().height(Frameless.HEIGHT).pointerInput(Unit) { detectTapGestures(onDoubleTap = { toggle() }) }) { Box(Modifier.fillMaxSize()) }
        // the island
        Row(Modifier.align(Alignment.TopEnd).padding(top = 7.dp, end = 12.dp).height(28.dp).clip(Ink.shape(50)).background(Ink.high)
            .border(1.dp, Ink.line, Ink.shape(50)).padding(horizontal = 4.dp), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
            IslandButton(0) { state.isMinimized = true }
            IslandButton(if (maxed) 3 else 1) { toggle() }
            IslandButton(2) { Tucked.close() }
        }
    }
}

/** One of the island's round buttons: 0 minimize, 1 maximize, 3 restore, 2 close, drawn as strokes. */
@Composable
private fun IslandButton(kind: Int, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val over by src.collectIsHoveredAsState()
    Box(Modifier.size(24.dp).clip(Ink.shape(50)).background(if (over) Ink.ink.copy(alpha = .14f) else androidx.compose.ui.graphics.Color.Transparent)
        .hoverable(src).clickable(src, indication = null, onClick = felt(then = onClick)), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(10.dp)) {
            val c = if (over) Ink.ink else Ink.mid
            val w = 1.4.dp.toPx(); val s = size.width
            val cap = androidx.compose.ui.graphics.StrokeCap.Round
            when (kind) {
                0 -> drawLine(c, Offset(0f, s * .5f), Offset(s, s * .5f), w, cap)
                1 -> drawRoundRect(c, Offset(w / 2, w / 2), Size(s - w, s - w), androidx.compose.ui.geometry.CornerRadius(1.5.dp.toPx()), androidx.compose.ui.graphics.drawscope.Stroke(w))
                3 -> { drawRoundRect(c, Offset(w / 2, s * .25f), Size(s * .75f, s * .75f - w / 2), androidx.compose.ui.geometry.CornerRadius(1.dp.toPx()), androidx.compose.ui.graphics.drawscope.Stroke(w))
                    drawLine(c, Offset(s * .3f, 0f), Offset(s, 0f), w, cap); drawLine(c, Offset(s, 0f), Offset(s, s * .7f), w, cap) }
                else -> { drawLine(c, Offset(0f, 0f), Offset(s, s), w, cap); drawLine(c, Offset(s, 0f), Offset(0f, s), w, cap) }
            }
        }
    }
}
