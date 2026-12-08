package app.ink.music

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowScope
import androidx.compose.foundation.layout.Box as B

/**
 * The window without its system frame, on Linux (2026-12-07, Bronson, after Mochy: "no top bar, minimize and close on an
 * island"): black to the very top, a small capsule at the right with minimize, maximize and close, the strip beside it
 * dragging the window (a double click maximizes), and thin handles round the edges to size it. `framed` in the data
 * folder (or INK_FRAMED set) keeps the system's frame as it was.
 */
object Frameless {
    val on: Boolean = !Home.mac && !Home.windows && System.getenv("INK_FRAMED") == null && !java.io.File(Home.dir, "framed").exists()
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
        Row(Modifier.align(Alignment.TopEnd).padding(top = 7.dp, end = 12.dp).height(28.dp).clip(RoundedCornerShape(50)).background(Ink.high)
            .border(1.dp, Ink.line, RoundedCornerShape(50)).padding(horizontal = 4.dp), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
            IslandButton(0) { state.isMinimized = true }
            IslandButton(if (maxed) 3 else 1) { toggle() }
            IslandButton(2) { Tucked.close() }
        }
        if (!maxed) Edges(window)
    }
}

/** One of the island's round buttons: 0 minimize, 1 maximize, 3 restore, 2 close, drawn as strokes. */
@Composable
private fun IslandButton(kind: Int, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val over by src.collectIsHoveredAsState()
    Box(Modifier.size(24.dp).clip(RoundedCornerShape(50)).background(if (over) Ink.ink.copy(alpha = .14f) else androidx.compose.ui.graphics.Color.Transparent)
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

/**
 * Handles round the window's edges and corners: a drag sizes it, from the pointer's place on the screen (not in the window,
 * which moves as it's sized), never under the least size.
 */
@Composable
private fun WindowScope.Edges(win: java.awt.Window) {
    val t = 5.dp; val c = 12.dp
    @Composable fun Handle(mod: Modifier, cursor: Int, dx: Int, dy: Int) {
        Box(mod.pointerHoverIcon(PointerIcon(java.awt.Cursor(cursor))).pointerInput(Unit) {
            var from = java.awt.Point(); var b = java.awt.Rectangle()
            detectDragGestures(
                onDragStart = { from = java.awt.MouseInfo.getPointerInfo().location; b = win.bounds },
                onDrag = { change, _ ->
                    change.consume()
                    val p = java.awt.MouseInfo.getPointerInfo().location
                    val mx = p.x - from.x; val my = p.y - from.y
                    val least = win.minimumSize
                    var x = b.x; var y = b.y; var w = b.width; var h = b.height
                    if (dx > 0) w = (b.width + mx).coerceAtLeast(least.width)
                    if (dx < 0) { w = (b.width - mx).coerceAtLeast(least.width); x = b.x + b.width - w }
                    if (dy > 0) h = (b.height + my).coerceAtLeast(least.height)
                    if (dy < 0) { h = (b.height - my).coerceAtLeast(least.height); y = b.y + b.height - h }
                    win.setBounds(x, y, w, h)
                },
            )
        })
    }
    Box(Modifier.fillMaxSize()) {
        Handle(Modifier.align(Alignment.TopStart).fillMaxWidth().height(t).padding(horizontal = c), java.awt.Cursor.N_RESIZE_CURSOR, 0, -1)
        Handle(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(t).padding(horizontal = c), java.awt.Cursor.S_RESIZE_CURSOR, 0, 1)
        Handle(Modifier.align(Alignment.TopStart).fillMaxHeight().width(t).padding(vertical = c), java.awt.Cursor.W_RESIZE_CURSOR, -1, 0)
        Handle(Modifier.align(Alignment.TopEnd).fillMaxHeight().width(t).padding(vertical = c), java.awt.Cursor.E_RESIZE_CURSOR, 1, 0)
        Handle(Modifier.align(Alignment.TopStart).size(c), java.awt.Cursor.NW_RESIZE_CURSOR, -1, -1)
        Handle(Modifier.align(Alignment.TopEnd).size(c), java.awt.Cursor.NE_RESIZE_CURSOR, 1, -1)
        Handle(Modifier.align(Alignment.BottomStart).size(c), java.awt.Cursor.SW_RESIZE_CURSOR, -1, 1)
        Handle(Modifier.align(Alignment.BottomEnd).size(c), java.awt.Cursor.SE_RESIZE_CURSOR, 1, 1)
    }
}
