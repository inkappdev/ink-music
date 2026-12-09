package app.ink.music

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject
import java.io.File

/**
 * A song's YouTube version, chosen by hand (the phone's, 2026-11-01, after Meld's "change YouTube version"; here
 * 2026-12-01): when the YouTube song playing is the wrong one (a live take, a cover, the music video), the right one's
 * link pasted in, and kept. The song stays the song (its loves, its place in lists, its words); only what's streamed for
 * it is the chosen one, and a song found by its words (a Spotify search's, a pick, an import) finds the chosen one too.
 */
object Versions {
    private val file get() = File(Home.dir, "youtube-versions.json")
    @Volatile private var all: JSONObject? = null

    @Synchronized private fun read(): JSONObject = all ?: runCatching { JSONObject(file.readText()) }.getOrDefault(JSONObject()).also { all = it }
    private fun words(title: String, artist: String) = "w:" + title.trim().lowercase() + "|" + artist.substringBefore(',').trim().lowercase()

    /** The video chosen for a YouTube song ("y" and its id), or null: its own. */
    fun of(id: String): String? = read().optString(id).takeIf { it.isNotEmpty() }

    /** The video chosen for a song by these words, or null. */
    fun byWords(title: String, artist: String): String? = read().optString(words(title, artist)).takeIf { it.isNotEmpty() }

    /** The song's version chosen (a video id), or let go of (null: its own again). */
    @Synchronized fun set(s: Song, video: String?) {
        val o = read()
        if (video == null) { o.remove(s.id); o.remove(words(s.title, s.artist)) }
        else { o.put(s.id, video); o.put(words(s.title, s.artist), video) }
        runCatching { file.parentFile?.mkdirs(); file.writeText(o.toString()) }
    }

    /** A video's id from a link as it's pasted (youtube.com, music.youtube.com, youtu.be, shorts), or the id itself. */
    fun idOf(link: String): String? {
        val t = link.trim()
        Regex("""(?:[?&]v=|youtu\.be/|/shorts/|/live/)([A-Za-z0-9_-]{11})""").find(t)?.let { return it.groupValues[1] }
        return t.takeIf { Regex("^[A-Za-z0-9_-]{11}$").matches(it) }
    }
}

/** The page: the song, a line to paste the right one's link on, USE THIS (or enter); and back to its own, if one's chosen. */
@Composable
fun VersionPage(s: Song, onClose: () -> Unit) {
    var link by remember { mutableStateOf("") }
    val chosen = remember { Versions.of(s.id) }
    val id = Versions.idOf(link)
    fun done(video: String?) {
        Versions.set(s, video)
        // a copy kept offline is the old version: let go, so the chosen one plays (and can be kept again)
        if (s.id in Offline.kept.value) Offline.remove(listOf(s.id))
        // playing now: taken up again where it is, so the chosen one's what's heard at once
        Player.now.value?.takeIf { it.song.id == s.id }?.let { n -> Player.takeBack(Player.queue.value, n.index, Player.position.value, n.playing) }
        onClose()
    }
    Column(Modifier.fillMaxSize()) {
        Close(onClose)
        val down = rememberScrollState()
        Column(Modifier.fillMaxSize().feather(down as androidx.compose.foundation.gestures.ScrollableState, TOP_FADE).verticalScroll(down).padding(start = SIDE, end = SIDE, top = 16.dp, bottom = PLAYER_ROOM)) {
            Column(Modifier.widthIn(max = 640.dp)) {
                BasicText("YOUTUBE VERSION", style = headline(56.sp), maxLines = 2)
                Spacer(Modifier.height(8.dp))
                BasicText("${s.title}  ·  ${s.artist}".lowercase(), style = pixel(12.sp, Ink.mid), maxLines = 2)
                Spacer(Modifier.height(18.dp))
                BasicText("the wrong one playing (a live take, a cover, the video)? find the right one on youtube or youtube music, " +
                    "copy its link, and paste it here. it's kept: this song plays that one from now on", style = pixel(12.sp, Ink.mid))
                Spacer(Modifier.height(22.dp))
                Box(Modifier.fillMaxWidth()) {
                    if (link.isEmpty()) BasicText("music.youtube.com/watch?v=…", style = pixel(14.sp, Ink.dim))
                    BasicTextField(
                        link, { link = it }, singleLine = true, textStyle = pixel(14.sp), cursorBrush = SolidColor(Ink.ink),
                        modifier = Modifier.fillMaxWidth().typing().onPreviewKeyEvent { k ->
                            if (k.type == KeyEventType.KeyDown && k.key == Key.Enter) { id?.let(::done); true } else false
                        },
                    )
                }
                Spacer(Modifier.height(8.dp))
                Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.line))
                if (link.isNotBlank() && id == null) BasicText("that's not a youtube link", style = pixel(12.sp, Ink.mid), modifier = Modifier.padding(top = 6.dp))
                Spacer(Modifier.height(14.dp))
                Pill("USE THIS", filled = id != null, off = id == null) { if (id != null) done(id) }
                if (chosen != null) {
                    Spacer(Modifier.height(28.dp))
                    BasicText("chosen by hand now: $chosen", style = pixel(12.sp, Ink.mid))
                    Spacer(Modifier.height(6.dp))
                    Word("back to its own", pixel(14.sp), touch = 8.dp) { done(null) }
                }
            }
        }
    }
}
