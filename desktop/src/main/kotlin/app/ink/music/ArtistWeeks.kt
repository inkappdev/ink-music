package app.ink.music

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * The artists of the weeks before, kept (`artist-weeks.json`: week, name, page, photo) so the strip beside this week's
 * can be browsed. The first time, the weeks before are filled from the same turn through the names (the chart's and the
 * critics' picks); after that each week's own is kept as it's chosen.
 */
object ArtistWeeks {
    data class Past(val week: Long, val name: String, val id: String, val photo: String)
    private val file = File(Home.dir, "artist-weeks.json")

    private fun read(): List<Past> = runCatching {
        val a = JSONArray(file.readText())
        (0 until a.length()).map { a.getJSONObject(it).let { o -> Past(o.getLong("week"), o.getString("name"), o.optString("id"), o.getString("photo")) } }
    }.getOrDefault(emptyList())

    private fun write(all: List<Past>) = runCatching {
        Home.write(file, JSONArray(all.map { JSONObject().put("week", it.week).put("name", it.name).put("id", it.id).put("photo", it.photo) }).toString())
    }

    /** This week's kept, and up to [count] weeks before it found where missing; the earlier ones, newest first. */
    suspend fun before(week: Long, now: ArtistInfo, names: List<String>, count: Int = 12): List<Past> = withContext(Dispatchers.IO) {
        val all = read().toMutableList()
        fun add(p: Past) { if (all.none { it.week == p.week }) { all += p; write(all) } }
        now.photo?.let { add(Past(week, now.name, now.id, it)) }
        for (k in 1..count) {
            if (names.isEmpty() || all.any { it.week == week - k }) continue
            val name = names[Math.floorMod(week - k, names.size.toLong()).toInt()]
            if (all.any { it.name.equals(name, true) }) continue
            val a = withTimeoutOrNull(8_000) { Artists.of(name, "").firstOrNull { it != null } } ?: continue
            a.photo?.let { add(Past(week - k, a.name, a.id, it)) }
        }
        all.filter { it.week < week }.sortedByDescending { it.week }
    }
}

/** The earlier artists of the weeks as small covers to scroll along; the name under the one the pointer's on. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PastArtists(past: List<ArtistWeeks.Past>, modifier: Modifier = Modifier, open: (Page) -> Unit) {
    var named by remember { mutableStateOf("") }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        BasicText("Before this week", style = headline(16.sp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(past, key = { it.week }) { p ->
                val src = remember { MutableInteractionSource() }
                val over by src.collectIsHoveredAsState()
                androidx.compose.runtime.LaunchedEffect(over) { if (over) named = p.name else if (named == p.name) named = "" }
                ArtistPhoto(
                    remember(p.photo) { faceSong(p.name, p.photo, photo = true) },
                    Modifier.size(92.dp).scale(if (over) 1.08f else 1f).soft().hoverable(src)
                        .clickable(remember { MutableInteractionSource() }, indication = null, onClick = felt { open(Page.Artist(p.name, p.id)) }),
                )
            }
        }
        BasicText(named.lowercase(), style = pixel(12.sp, Ink.mid), modifier = Modifier.height(16.dp), maxLines = 1)
    }
}

/** An artist's top songs as rows to click straight into: cover, title, time. */
@Composable
fun TopOfArtist(top: List<Song>) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        BasicText("Their top songs", style = headline(16.sp), modifier = Modifier.padding(bottom = 6.dp))
        top.forEachIndexed { n, s ->
            val src = remember { MutableInteractionSource() }
            val over by src.collectIsHoveredAsState()
            androidx.compose.foundation.layout.Row(
                Modifier.widthIn(max = 560.dp).fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(14.dp))
                    .background(if (over) Ink.raised else androidx.compose.ui.graphics.Color.Transparent).hoverable(src)
                    .clickable(remember { MutableInteractionSource() }, indication = null, onClick = felt { Player.play(top, n) })
                    .padding(6.dp),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                CoverOf(s, s.album.ifEmpty { s.title }, Modifier.size(44.dp))
                BasicText(s.title, style = pixel(14.sp), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                if (s.duration > 0) BasicText(clock(s.duration), style = pixel(12.sp, Ink.mid))
            }
        }
    }
}
