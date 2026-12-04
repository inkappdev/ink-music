package app.ink.music

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * A made-for-you mix as a little program window (the soft look, 2026-12-04, Bronson's pick of three): a title bar in
 * the lead cover's colour with the mix's file name, the cover dithered to that one colour on black, the first songs
 * listed like a directory and a row of blocks for how long the mix is. Sharp-edged pixels in a soft frame; the colour
 * is the art's. The file name types itself out once; a tap (`glitch` counting up) tears the print into bands that slide home.
 */
@Composable
fun TerminalCover(mix: Discover.Mix, modifier: Modifier = Modifier, glitch: Int = 0) {
    // the first song whose cover has a picture (one with none is a name on grey); the first, till one is found
    val lead by produceState(mix.songs.firstOrNull(), mix) {
        repeat(40) {
            mix.songs.take(12).firstOrNull { Covers.kept(it.albumId) != null }?.let { value = it; return@produceState }
            kotlinx.coroutines.delay(250)
        }
    }
    val cover = rememberCover(lead, 320)
    val ink = (cover?.accent ?: Ink.ink).let { lerp(it, Color.White, .22f) }
    val frame = RoundedCornerShape(8.dp)
    val still = Moves.less.collectAsState().value
    // the cursor and the last block blink on a hard step; the print develops from the top, a scan line leading it
    val blink by rememberInfiniteTransition(label = "tm").animateFloat(0f, 1f, infiniteRepeatable(keyframes { durationMillis = 1000; 1f at 0; 1f at 499; 0f at 500; 0f at 999 }, RepeatMode.Restart), label = "blink")
    val on = still || blink > .5f
    // the cover as 1 bit: ordered dither (a 4 by 4 grid of thresholds) at 70 by 34, the colour on, black off
    val print by produceState<ImageBitmap?>(null, cover, ink) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            val w = 70; val h = 34
            // no picture yet (or none to be had): a ramp, dithered, as a screen with no signal
            val small = cover?.let { c ->
                val src = c.image.asAndroidBitmap().let { if (it.config == android.graphics.Bitmap.Config.HARDWARE) it.copy(android.graphics.Bitmap.Config.ARGB_8888, false) else it }
                val cut = android.graphics.Bitmap.createBitmap(src, 0, (src.height * .2f).toInt(), src.width, (src.height * .5f).toInt())
                android.graphics.Bitmap.createScaledBitmap(cut, w, h, true)
            } ?: android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888).also { b ->
                for (y in 0 until h) for (x in 0 until w) { val g = (x * 255 / w * (.35f + .65f * y / h)).toInt().coerceIn(0, 255); b.setPixel(x, y, (255 shl 24) or (g shl 16) or (g shl 8) or g) }
            }
            val out = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
            val on = (255 shl 24) or ((ink.red * 255).toInt() shl 16) or ((ink.green * 255).toInt() shl 8) or (ink.blue * 255).toInt()
            for (y in 0 until h) for (x in 0 until w) {
                val p = small.getPixel(x, y)
                val l = ((p shr 16 and 255) * 299 + (p shr 8 and 255) * 587 + (p and 255) * 114) / 255_000f
                out.setPixel(x, y, if (l * 1.25f > (BAYER[y % 4][x % 4] + .5f) / 16f) on else 0xFF000000.toInt())
            }
            out.asImageBitmap()
        }
    }
    val develop by animateFloatAsState(if (print != null) 1f else 0f, tween(if (still) 0 else 900, easing = Motion.expo), label = "dev")
    val name = mix.title.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_') + ".mix"
    val typed = remember(name) { Animatable(if (still) name.length.toFloat() else 0f) }
    LaunchedEffect(name) { if (!still) typed.animateTo(name.length.toFloat(), tween(name.length * 45, easing = LinearEasing)) }
    val tear = remember { Animatable(0f) }
    LaunchedEffect(glitch) { if (glitch > 0 && !still) { tear.snapTo(1f); tear.animateTo(0f, tween(340, easing = LinearEasing)) } }
    Column(modifier.aspectRatio(1f).clip(frame).background(Ink.black).border(1.5.dp, ink, frame)) {
        Row(Modifier.fillMaxWidth().background(ink).padding(horizontal = 7.dp, vertical = 2.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            BasicText(name.take(typed.value.toInt()) + if (typed.value < name.length && on) "_" else "", style = pixel(12.sp, Color.Black), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).offset { IntOffset((tear.value * 7f * (if (glitch % 2 == 0) 1 else -1)).toInt(), 0) })
            // the window's three buttons: two hollow, the last filled
            Row(Modifier.padding(start = 6.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                repeat(3) { Box(Modifier.size(7.dp).then(if (it == 2) Modifier.background(Color.Black) else Modifier.border(1.dp, Color.Black))) }
            }
        }
        Box(Modifier.fillMaxWidth().weight(1f).border(1.dp, ink)) {
            print?.let { p ->
                Canvas(Modifier.fillMaxSize()) {
                    val y = size.height * develop
                    if (tear.value > 0f) {
                        // torn: eight bands, each thrown sideways by a random amount that settles to nothing
                        val rnd = kotlin.random.Random(glitch); val bands = 8; val rows = p.height / bands; val bh = size.height / bands
                        for (b in 0 until bands) {
                            val dx = ((rnd.nextFloat() - .5f) * 2f * size.width * .22f * tear.value).toInt()
                            drawImage(p, srcOffset = IntOffset(0, b * rows), srcSize = IntSize(p.width, rows), dstOffset = IntOffset(dx, (b * bh).toInt()), dstSize = IntSize(size.width.toInt(), bh.toInt() + 1), filterQuality = FilterQuality.None)
                            if (b % 3 == 1) drawRect(ink.copy(alpha = .4f * tear.value), Offset(0f, b * bh), Size(size.width, bh))
                        }
                    } else clipRect(0f, 0f, size.width, y) { drawImage(p, dstSize = IntSize(size.width.toInt(), size.height.toInt()), filterQuality = FilterQuality.None) }
                    if (develop < 1f) drawRect(ink, Offset(0f, (y - 1.dp.toPx()).coerceAtLeast(0f)), Size(size.width, 2.dp.toPx()))
                    // scan lines over it, and a corner tick at each end of the window
                    var l = 0f; while (l < size.height) { drawRect(Color.Black.copy(alpha = .38f), Offset(0f, l), Size(size.width, 1.dp.toPx())); l += 3.dp.toPx() }
                }
            }
        }
        Column(Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
            mix.songs.take(2).forEachIndexed { i, s -> BasicText("0${i + 1} ${s.title.lowercase()}", style = pixel(12.sp, ink), maxLines = 1, overflow = TextOverflow.Ellipsis) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                // a play triangle, drawn (the font has none), then the word
                Box(Modifier.padding(end = 5.dp).size(8.dp, 9.dp).drawBehind {
                    drawPath(Path().apply { moveTo(0f, 0f); lineTo(size.width, size.height / 2f); lineTo(0f, size.height); close() }, ink)
                })
                BasicText("play", style = pixel(12.sp, ink), maxLines = 1)
                Box(Modifier.padding(start = 4.dp).size(6.dp, 10.dp).background(if (on) ink else Color.Transparent))
            }
        }
        // how long the mix is, in ten blocks (a long one fills them)
        val lit = (mix.songs.size / 4).coerceIn(1, 10)
        Row(Modifier.padding(start = 8.dp, end = 8.dp, bottom = 7.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            repeat(10) { Box(Modifier.weight(1f).height(6.dp).background(if (it < lit - 1 || (it == lit - 1 && on)) ink else Color.White.copy(alpha = .22f))) }
        }
    }
}

private val BAYER = arrayOf(intArrayOf(0, 8, 2, 10), intArrayOf(12, 4, 14, 6), intArrayOf(3, 11, 1, 9), intArrayOf(15, 7, 13, 5))
