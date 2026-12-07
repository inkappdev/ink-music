package app.ink.music

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.sp

/**
 * Radio's picture (2026-12-07): the world as a field of dots (Natural Earth's land, `tools/world_dots.py`, 360 across,
 * equirectangular, 84 N to 58 S), each of ink's stations a beacon on its city in its own colour, blinking out of step,
 * always; the one you're tuned to lit steady with a ripple going out while it plays.
 */
object World {
    const val NORTH = 84.0; const val SOUTH = -58.0
    /** Where the map starts, for the screenshot harness: zoom, then the (lat, lon) in its middle. */
    /** Zoomed in: the page's words over the map step aside. */
    val zoomed = mutableStateOf(false)
    val start = mutableStateOf<Triple<Float, Double, Double>?>(null)

    /** The land, a row of 0/1 a line. */
    val land: List<String> by lazy {
        runCatching { World::class.java.getResourceAsStream("/world-dots.txt")!!.bufferedReader().readLines().filter { it.isNotBlank() } }.getOrDefault(emptyList())
    }

    // (lat, lon) of the cities ink radio keeps, by name; a country's middle where a city isn't here
    private val cities = mapOf(
        "accra" to (5.6 to -0.2), "athens" to (38.0 to 23.7), "austin" to (30.3 to -97.7), "berkeley" to (37.9 to -122.3),
        "berlin" to (52.5 to 13.4), "bethlehem" to (31.7 to 35.2), "bristol" to (51.5 to -2.6), "brussels" to (50.8 to 4.4),
        "budapest" to (47.5 to 19.0), "copenhagen" to (55.7 to 12.6), "dallas" to (32.8 to -96.8), "hamburg" to (53.6 to 10.0),
        "helsinki" to (60.2 to 24.9), "jersey city" to (40.7 to -74.1), "la clusaz" to (45.9 to 6.4), "lisbon" to (38.7 to -9.1),
        "london" to (51.5 to -0.1), "los angeles" to (34.1 to -118.2), "louisville" to (38.3 to -85.8), "lyon" to (45.8 to 4.8),
        "madrid" to (40.4 to -3.7), "milan" to (45.5 to 9.2), "milwaukee" to (43.0 to -87.9), "minneapolis" to (45.0 to -93.3),
        "minneapolis-st paul" to (45.0 to -93.2), "montréal" to (45.5 to -73.6), "munich" to (48.1 to 11.6), "nashville" to (36.2 to -86.8),
        "new york" to (40.7 to -74.0), "paradise, california" to (39.8 to -121.6), "paris" to (48.9 to 2.4), "philadelphia" to (40.0 to -75.2),
        "pittsburgh" to (40.4 to -80.0), "rotterdam" to (51.9 to 4.5), "san diego" to (32.7 to -117.2), "san francisco" to (37.8 to -122.4),
        "santa monica" to (34.0 to -118.5), "seattle" to (47.6 to -122.3), "são paulo" to (-23.6 to -46.6), "tallinn" to (59.4 to 24.8),
        "tbilisi" to (41.7 to 44.8), "the hague" to (52.1 to 4.3), "vienna" to (48.2 to 16.4), "vilnius" to (54.7 to 25.3),
    )
    private val countries = mapOf(
        "us" to (39.0 to -98.0), "gb" to (54.0 to -2.0), "de" to (51.0 to 10.0), "fr" to (46.5 to 2.5), "ca" to (56.0 to -100.0),
        "au" to (-25.0 to 134.0), "br" to (-10.0 to -52.0), "jp" to (36.0 to 138.0), "nl" to (52.2 to 5.3), "es" to (40.0 to -4.0),
        "it" to (42.8 to 12.5), "gh" to (7.9 to -1.0), "ps" to (31.9 to 35.2),
    )

    /** Where a station is: (lat, lon), or null where there's nowhere to put it. */
    fun at(city: String, country: String): Pair<Double, Double>? = cities[city.lowercase().substringBefore(" (")] ?: countries[country.lowercase()]
}

/**
 * The map: 360 dots across, so small; the wheel zooms about the pointer, a drag moves it, a beacon under the pointer says its
 * station and a click plays it. [onPlay] is given the station's song.
 */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
fun RadioWorld(stations: List<Stations.Curated>, tuned: String?, playing: Boolean, modifier: Modifier = Modifier, onPlay: (Song) -> Unit = {}) {
    val land = World.land
    // one clock for all of it, a second round a beacon's blink, the ripples in step with it
    val clock = rememberInfiniteTransition(label = "world")
    val t by clock.animateFloat(0f, 1f, infiniteRepeatable(tween(6000, easing = LinearEasing), RepeatMode.Restart), label = "t")
    val beacons = remember(stations) {
        stations.mapNotNull { c -> World.at(c.city, c.country)?.let { (lat, lon) -> Beacon(c.song, c.city, lon, lat, Color(StationSleeve.colorOf(c.song.id)), Math.floorMod(c.song.id.hashCode(), 1000) / 1000f) } }
    }
    var zoom by remember { mutableStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    var size by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
    androidx.compose.runtime.LaunchedEffect(size, World.start.value) {
        val st = World.start.value ?: return@LaunchedEffect
        if (size.width == 0) return@LaunchedEffect
        val c = land.firstOrNull()?.length ?: return@LaunchedEffect; val r = land.size
        val sp = minOf(size.width.toFloat() / c, size.height.toFloat() / r)
        val z = st.first; val x = ((st.third + 180) / 360 * c * sp).toFloat() * z; val y = ((World.NORTH - st.second) / (World.NORTH - World.SOUTH) * r * sp).toFloat() * z
        val w = c * sp * z; val h = r * sp * z
        zoom = z; pan = Offset((size.width / 2f - x).coerceIn(minOf(0f, size.width - w), 0f), (size.height / 2f - y).coerceIn(minOf(0f, size.height - h), 0f)); World.start.value = null
    }
    var hover by remember { mutableStateOf<Beacon?>(null) }
    val density = androidx.compose.ui.platform.LocalDensity.current.density
    val cols = land.firstOrNull()?.length ?: 1; val rows = land.size.coerceAtLeast(1)
    // as big as the height allows, whole, from the left edge
    val step = if (size.width == 0) 1f else minOf(size.width.toFloat() / cols, size.height.toFloat() / rows)
    val points = remember(land, step) {
        buildList { for (j in land.indices) for (i in land[j].indices) if (land[j][i] == '#') add(Offset((i + .5f) * step, (j + .5f) * step)) }
    }
    fun keep(p: Offset, z: Float): Offset {
        val w = cols * step * z; val h = rows * step * z
        return Offset(if (w > size.width) p.x.coerceIn(size.width - w, 0f) else 0f, if (h > size.height) p.y.coerceIn(size.height - h, 0f) else 0f)
    }
    fun at(b: Beacon, z: Float, p: Offset) = Offset((((b.lon + 180) / 360 * cols) * step).toFloat() * z + p.x, (((World.NORTH - b.lat) / (World.NORTH - World.SOUTH) * rows) * step).toFloat() * z + p.y)
    fun near(x: Float, y: Float): Beacon? = beacons.minByOrNull { val q = at(it, zoom, pan); (q.x - x) * (q.x - x) + (q.y - y) * (q.y - y) }
        ?.takeIf { val q = at(it, zoom, pan); (q.x - x) * (q.x - x) + (q.y - y) * (q.y - y) < (12 * density) * (12 * density) }
    androidx.compose.runtime.SideEffect { World.zoomed.value = zoom > 1.01f }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { World.zoomed.value = false } }
    Box(modifier.clipToBounds().onSizeChanged { size = it }
        .pointerHoverIcon(if (hover != null) PointerIcon.Hand else PointerIcon.Default)
        .onPointerEvent(PointerEventType.Move) { e -> val p = e.changes.first().position; hover = near(p.x, p.y) }
        .onPointerEvent(PointerEventType.Exit) { hover = null }
        // the wheel zooms about the pointer, up to 12 times
        .onPointerEvent(PointerEventType.Scroll) { e ->
            val c = e.changes.first()
            val z = (zoom * kotlin.math.exp(-c.scrollDelta.y * .18f)).coerceIn(1f, 12f)
            val k = z / zoom
            pan = keep(Offset(c.position.x - (c.position.x - pan.x) * k, c.position.y - (c.position.y - pan.y) * k), z); zoom = z
            c.consume()
        }
        .pointerInput(Unit) { detectTapGestures { o -> near(o.x, o.y)?.let { onPlay(it.song) } } }
        .pointerInput(Unit) { detectDragGestures { c, d -> c.consume(); pan = keep(pan + d, zoom) } }) {
        Canvas(Modifier.fillMaxSize()) {
            if (land.isEmpty()) return@Canvas
            withTransform({ translate(pan.x, pan.y); scale(zoom, zoom, Offset.Zero) }) {
                // the dots stay small as it zooms (their spacing opens, not their size), a bigger one to 2x, so a close view is airy and not blobs
                drawPoints(points, PointMode.Points, Ink.ink.copy(alpha = .42f), step * .55f * minOf(zoom, 2.2f) / zoom, StrokeCap.Round)
            }
            for (b in beacons) {
                val on = b.song.id == tuned
                val p = at(b, zoom, pan)
                if (p.x < -20f || p.y < -20f || p.x > size.width + 20f || p.y > size.height + 20f) continue
                val big = (2.2f + .2f * zoom).coerceAtMost(4.2f) * density
                // a blink: up fast, down slow, once a cycle, out of step with the others
                val u = (t + b.phase) % 1f
                val pulse = if (u < .12f) u / .12f else (1f - (u - .12f) / .88f).coerceAtLeast(0f).let { it * it }
                val lit = if (on || b === hover) 1f else pulse
                drawCircle(b.colour.copy(alpha = .3f + .7f * lit), big * (.7f + .3f * lit), p)
                if (lit > .02f && !on) drawCircle(b.colour.copy(alpha = .5f * lit), big * (1.2f + 1.4f * (1f - lit)), p, style = Stroke(1.dp.toPx()))
                if (on) for (k in 0..1) {
                    val w = if (playing) (t * 3 + k * .5f) % 1f else .5f * k + .25f
                    drawCircle(b.colour.copy(alpha = .9f * (1f - w)), big * (1f + 5f * w), p, style = Stroke(1.5.dp.toPx()))
                }
            }
        }
        // close in, each one's name beside it
        if (zoom >= 3f) {
            // no two names over each other: each placed only where no earlier one is (the tuned and the hovered first)
            val taken = mutableListOf<androidx.compose.ui.geometry.Rect>()
            for (b in beacons.sortedByDescending { it.song.id == tuned }) {
                val q = at(b, zoom, pan)
                if (q.x < 0f || q.y < 0f || q.x > size.width || q.y > size.height || b === hover) continue
                val box = androidx.compose.ui.geometry.Rect(q.x + 8 * density, q.y - 7 * density, q.x + (14 + b.song.title.length * 6.2f) * density, q.y + 8 * density)
                if (box.right > size.width || taken.any { it.overlaps(box) }) continue
                taken += box
                BasicText(b.song.title, style = pixel(11.sp, Ink.mid), maxLines = 1, modifier = Modifier.offset { androidx.compose.ui.unit.IntOffset(box.left.toInt(), box.top.toInt()) })
            }
        }
        // the station under the pointer, over its beacon
        hover?.let { b ->
            val q = at(b, zoom, pan)
            BasicText(b.song.title + (if (b.city.isNotEmpty()) "  ·  " + b.city.lowercase() else ""), style = pixel(12.sp, Ink.ink), maxLines = 1,
                modifier = Modifier.offset { androidx.compose.ui.unit.IntOffset((q.x + 12 * density).toInt(), (q.y - 30 * density).toInt()) }
                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(50)).background(Ink.high).padding(horizontal = 10.dp, vertical = 5.dp))
        }
        if (zoom > 1.01f) Word("reset the map", pixel(12.sp, Ink.mid), Modifier.align(Alignment.TopStart).padding(8.dp), touch = 8.dp) { zoom = 1f; pan = Offset.Zero }
    }
}

private class Beacon(val song: Song, val city: String, val lon: Double, val lat: Double, val colour: Color, val phase: Float)
