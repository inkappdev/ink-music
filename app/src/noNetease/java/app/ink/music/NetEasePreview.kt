package app.ink.music

import androidx.compose.runtime.Composable
import java.io.File

internal object NetEasePreview {
    fun sources(dir: File, track: YourExtensions.Track, report: (String) -> Unit): List<() -> String?> = emptyList()
    fun result(detail: String, message: String) = message
    @Composable fun Setting(dir: File) {}
}
