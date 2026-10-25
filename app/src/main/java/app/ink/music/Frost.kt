package app.ink.music

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeProgressive
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.blur.hazeBlur

/** How tall the mini player is (0 when nothing plays): lists leave that much room at their foot to scroll under it. */
val LocalFoot = compositionLocalOf { 0.dp }

/**
 * Frost: a bar shows what scrolls under it, ever so slightly blurred and darkened enough to read
 * the bar's words (Bronson's call, 2026-10-25, over a fade to black; ink's no-blur rule bends here,
 * as for the desk clock's cover). Its `band`, on the side the content comes from, grades from sharp
 * into the frost, so there's no edge. `bandAtTop`: a bar at the foot (the band above it); else a bar
 * at the top (the band below it).
 */
@Composable
fun Modifier.frost(state: HazeState, band: Dp, bandAtTop: Boolean): Modifier {
    var height by remember { mutableIntStateOf(0) }
    val px = with(LocalDensity.current) { band.toPx() }
    val shade = Ink.black.copy(alpha = .62f)
    val style = remember(height, px, bandAtTop) {
        val h = height.toFloat().coerceAtLeast(px + 1f)
        // where the frost is whole, and where it has faded to nothing
        val (from, to) = if (bandAtTop) 0f to px else h to h - px
        HazeBlurStyle {
            blurRadius(10.dp)
            noiseFactor(.05f)
            progressive(HazeProgressive.verticalGradient(startY = from, startIntensity = 0f, endY = to, endIntensity = 1f))
            colorEffects(listOf(HazeColorEffect.tint(Brush.verticalGradient(listOf(Color.Transparent, shade), startY = from, endY = to))))
        }
    }
    return this.onSizeChanged { height = it.height }.hazeBlur(HazeInput.Sources(state), style)
}
