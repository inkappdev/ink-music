package app.ink.music

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.File

object InkLauncher {
    private const val PACKAGE = "app.ink.launcher"
    const val PLAY = "https://play.google.com/store/apps/details?id=$PACKAGE"
    val offer = MutableStateFlow(false)

    internal fun eligible(first: Long, now: Long, shown: Boolean, installed: Boolean) =
        !shown && !installed && now - first >= 48 * 60 * 60 * 1000L

    // Keep the old INK issue marker so readers who saw that recommendation never get another.
    private fun marker(c: Context) = File(c.filesDir, "ink-launcher-said")

    fun visit(c: Context) {
        val prefs = c.getSharedPreferences("settings", Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        val first = prefs.getLong("launcher-first-visit", now)
        if (!prefs.contains("launcher-first-visit")) prefs.edit().putLong("launcher-first-visit", now).apply()
        val installed = runCatching { c.packageManager.getPackageInfo(PACKAGE, 0); true }.getOrDefault(false)
        offer.value = eligible(first, now, marker(c).exists(), installed)
    }

    fun shown(c: Context) {
        runCatching { marker(c).createNewFile() }
    }
}

@Composable
internal fun LauncherTip() {
    val ctx = LocalContext.current
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 20.dp),
        verticalAlignment = Alignment.CenterVertically) {
        // First screenshot from the launcher listing. Keep the full frame and load it locally.
        Image(painterResource(R.drawable.ink_launcher_play), "Ink Launcher home screen",
            Modifier.fillMaxWidth(.32f).aspectRatio(9f / 16f))
        Column(Modifier.weight(1f).padding(start = 16.dp)) {
            BasicText("INK LAUNCHER", style = headline(20.sp))
            BasicText("Bring this look to your home screen.", style = pixel(13.sp, Ink.mid),
                modifier = Modifier.padding(vertical = 8.dp))
            Do("google play") {
                InkLauncher.shown(ctx)
                InkLauncher.offer.value = false
                runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(InkLauncher.PLAY))) }
            }
            Word("dismiss", pixel(13.sp, Ink.mid), touch = 14.dp) {
                InkLauncher.shown(ctx)
                InkLauncher.offer.value = false
            }
        }
    }
}
