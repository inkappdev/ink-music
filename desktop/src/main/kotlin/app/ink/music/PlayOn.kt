package app.ink.music

import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.draw.clip
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Where it plays (the phone's play on): this computer, or a speaker or TV found on the network, the one playing lit.
 * Picked, what's playing moves there from where it was; this computer picked, it comes back. A speaker's volume,
 * while it plays there, in steps.
 */
@Composable
fun PlayOnPage(onClose: () -> Unit) {
    val speakers by Casting.speakers.collectAsState()
    Column(Modifier.fillMaxSize()) {
        Close(onClose)
        Column(Modifier.padding(start = SIDE, end = SIDE, top = 16.dp)) {
            BasicText("Play on", style = headline(64.sp))
            Spacer(Modifier.height(6.dp))
            BasicText(if (speakers.isEmpty()) "looking for speakers on your network" else "speakers and tvs on your network",
                style = pixel(12.sp, Ink.mid))
            Spacer(Modifier.height(20.dp))
            Box(Modifier.widthIn(max = 720.dp)) { PlayOnList(onClose) }
        }
    }
}

/** This computer and each speaker found, the one playing lit; a speaker's volume under it while it plays there. */
@Composable
fun PlayOnList(onPicked: () -> Unit = {}, small: Boolean = false) {
    LaunchedEffect(Unit) { Casting.find() }
    val speakers by Casting.speakers.collectAsState()
    val on by Casting.on.collectAsState()
    val connecting by Casting.connecting.collectAsState()
    val volume by Casting.volume.collectAsState()
    Column {
        Place(if (Home.mac) "THIS MAC" else "THIS COMPUTER", "here", on == null, small) {
            if (on != null) Casting.bringBack()
            onPicked()
        }
        // your phones paired (#18): what plays here carries on there, where ink music is open
        val peers by SyncHub.peers.collectAsState()
        var handing by remember { androidx.compose.runtime.mutableStateOf<String?>(null) }
        if (on == null && Player.now.value != null) peers.filter { !it.hub }.forEach { p ->
            Place(p.name.uppercase(), if (handing == p.id) "moving it there: ink music open on it takes it" else "ink music", false, small) {
                handing = p.id; SyncHub.handTo(p.id)
            }
        }
        // none paired (#18, the phone's): pairing offered here, its code and QR shown in place
        if (on == null && peers.none { !it.hub }) {
            val code by TubeAccount.code.collectAsState()
            val link by TubeAccount.link.collectAsState()
            val c = code
            if (c == null) Place("YOUR PHONE", "pair one to move music there", false, small) { TubeAccount.await() }
            else Column(Modifier.padding(vertical = 10.dp)) {
                BasicText("PAIR YOUR PHONE", style = headline(16.sp), modifier = Modifier.padding(bottom = 10.dp))
                link?.let { QrCode(it, Modifier.size(140.dp)) }
                BasicText(c, style = pixel(12.sp, Ink.mid), modifier = Modifier.padding(top = 8.dp))
            }
        }
        speakers.forEach { s ->
            val lit = on?.key == s.key
            Place(s.name.uppercase(), listOfNotNull(
                if (s.group) "group" else null, s.model.lowercase().takeIf { it.isNotEmpty() }, s.maker.lowercase().takeIf { it.isNotEmpty() && s.kind == "dlna" },
                if (lit && connecting) "connecting" else null,
            ).joinToString(" · "), lit, small) {
                if (lit) return@Place
                val n = Player.now.value
                val q = Player.queue.value
                if (on != null) Casting.moveTo(s)
                else if (n != null && q.isNotEmpty()) Casting.play(s, q, n.index, Player.position.value)
                onPicked()
            }
            // its volume, while it plays there
            if (lit) volume?.let { v ->
                Row(Modifier.padding(start = 2.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Word("quieter", pixel(13.sp, Ink.mid), touch = 8.dp) { Casting.setVolume(v - .05f) }
                    Spacer(Modifier.width(18.dp))
                    BasicText("${Math.round(v * 100)}%", style = pixel(13.sp))
                    Spacer(Modifier.width(18.dp))
                    Word("louder", pixel(13.sp, Ink.mid), touch = 8.dp) { Casting.setVolume(v + .05f) }
                }
            }
        }
    }
}

/**
 * A place to play: its name (lit where it plays), and what it is; a step brighter under the mouse, its name and its
 * words both, as ink's words are (2026-11-10, Bronson).
 */
@Composable
private fun Place(name: String, said: String, lit: Boolean, small: Boolean, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val over by src.collectIsHoveredAsState()
    val named by androidx.compose.animation.animateColorAsState(if (lit || over) Ink.ink else Ink.mid,
        androidx.compose.animation.core.tween(Motion.FADE), label = "place")
    val words by androidx.compose.animation.animateColorAsState(if (over) brighter(Ink.mid) else Ink.mid,
        androidx.compose.animation.core.tween(Motion.FADE), label = "said")
    // the dropdown (small): on the sheet's own surface, so no card of a darker step round each row; a dot where it plays,
    // the row under the mouse a step up, 2 dp apart (2026-12-08, Bronson: it needed a lot of work: rows twice this tall,
    // the playing one the sheet's own color so it looked the odd one out)
    if (small) {
        Row(Modifier.fillMaxWidth().padding(bottom = 2.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
            .background(if (lit) Ink.raised else if (over) Ink.raised.copy(alpha = .6f) else androidx.compose.ui.graphics.Color.Transparent).hoverable(src)
            .pointerHoverIcon(androidx.compose.ui.input.pointer.PointerIcon.Hand)
            .clickable(src, indication = null, onClick = felt(then = onClick)).padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(7.dp).clip(androidx.compose.foundation.shape.CircleShape).background(if (lit) Ink.ink else androidx.compose.ui.graphics.Color.Transparent))
            Column(Modifier.padding(start = 12.dp)) {
                BasicText(name, style = headline(14.sp, named), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                if (said.isNotEmpty()) BasicText(said, style = pixel(12.sp, words), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            }
        }
        return
    }
    // the soft look: each place a raised card (lit or under the mouse, a step up), 8 dp apart
    Column(Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(16.dp))
        .background(if (lit) Ink.high else if (over) Ink.high.copy(alpha = .6f) else Ink.raised).hoverable(src)
        .pointerHoverIcon(androidx.compose.ui.input.pointer.PointerIcon.Hand)
        .clickable(src, indication = null, onClick = felt(then = onClick)).padding(horizontal = 18.dp, vertical = 12.dp)) {
        BasicText(name, style = headline(if (small) 18.sp else 26.sp, named))
        if (said.isNotEmpty()) BasicText(said, style = pixel(12.sp, words))
    }
}
