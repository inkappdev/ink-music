package app.ink.music

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * A made-for-you mix's cover (the soft look, 2026-12-04; it was the mix's first four covers, two by two): a deep card
 * in its lead cover's colour, three of its covers fanned from the top right (the first on top, each cut out of the
 * card by a line in its colour), and the mix's name big in the corner. The only colour is the art's.
 */
@Composable
fun MixCover(mix: Discover.Mix, modifier: Modifier = Modifier) {
    val three = remember(mix) { mix.songs.distinctBy { it.albumId }.take(3) }
    val lead = rememberCover(three.firstOrNull(), 320)
    val card by animateColorAsState(lead?.accent?.let { lerp(Ink.black, it, .4f) } ?: Ink.high, tween(Motion.ENTER * 2, easing = Motion.expo), label = "mix")
    val shape = RoundedCornerShape(22.dp)
    BoxWithConstraints(modifier.aspectRatio(1f).clip(shape).background(card)) {
        val side = maxWidth
        val c = side * .44f
        val edge = 10.dp
        // the last first, so the first lands on top
        three.indices.reversed().forEach { i ->
            CoverOf(
                three[i], three[i].album.ifEmpty { three[i].title },
                Modifier.offset(x = side - edge - c - c * .30f * i, y = edge + c * .17f * i).size(c)
                    .clip(RoundedCornerShape(12.dp)).border(BorderStroke(2.dp, card), RoundedCornerShape(12.dp)),
                px = 320,
            )
        }
        BasicText(
            mix.title.head(), style = headline(21.sp, Ink.ink).copy(lineHeight = 21.sp), maxLines = 3, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth(.82f).padding(start = 14.dp, bottom = 14.dp),
        )
    }
}
