package app.ink.music

import android.content.Context

/** A song's own words (#21, #22): the server's, or its file's tags (TagWords, shared with the computer). */
object FileWords {
    /** The words; "" for none; null when they couldn't be asked (the server out of reach), so they're asked again. */
    fun of(c: Context, s: Song): String? = when {
        s.station || s.episode || s.tube -> ""
        s.server -> Server.lyrics(s) ?: Offline.file(c, s.id)?.inputStream()?.buffered()?.use(TagWords::read)
        else -> runCatching { c.contentResolver.openInputStream(s.uri)?.buffered()?.use(TagWords::read) }.getOrNull() ?: ""
    }

}
