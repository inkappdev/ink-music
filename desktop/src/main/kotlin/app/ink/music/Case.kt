package app.ink.music

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow

/**
 * Headlines in the soft look are sentence case, not capitals (2026-12-04, the face picked, Bricolage Grotesque, reads
 * better so). ink's own (Archivo Black) stays in capitals. Two parts: a headline's own text keeps its case where the
 * code asks for it with [head]; and this BasicText, in this package ahead of Compose's, sentence-cases whatever
 * headline text still arrives in capitals (the words written as capitals in the code).
 */
fun String.head(): String = if (Hand.headline != null) this else uppercase()

/** Words that stay in capitals: acronyms, roman numerals. */
private val KEEP = setOf("DJ", "NTS", "FM", "TV", "UK", "US", "EP", "LP", "II", "III", "IV", "VI", "VII", "VIII", "IX", "XI", "XII", "USB", "AI", "NPR", "OK", "NYC", "LA")

internal fun sentence(text: String): String {
    if (text.none { it.isLetter() }) return text
    // already lower case ("picked for you"): only its first letter lifted; a mix of cases is the code's own, left as it is
    if (text.any { it.isLowerCase() }) {
        if (text.any { it.isUpperCase() }) return text
        val j = text.indexOfFirst { it.isLetter() }
        return text.substring(0, j) + text[j].uppercaseChar() + text.substring(j + 1)
    }
    val out = text.split(' ').joinToString(" ") { w -> if (w.filter { it.isLetter() } in KEEP) w else w.lowercase() }
    val i = out.indexOfFirst { it.isLetter() }
    return if (i < 0) out else out.substring(0, i) + out[i].uppercaseChar() + out.substring(i + 1)
}

@Composable
fun BasicText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = TextStyle.Default,
    onTextLayout: ((TextLayoutResult) -> Unit)? = null,
    overflow: TextOverflow = TextOverflow.Clip,
    softWrap: Boolean = true,
    maxLines: Int = Int.MAX_VALUE,
    minLines: Int = 1,
) {
    val shown = if (Hand.headline != null && style.fontFamily === Hand.headline) sentence(text) else text
    androidx.compose.foundation.text.BasicText(shown, modifier, style, onTextLayout, overflow, softWrap, maxLines, minLines)
}

@Composable
fun BasicText(
    text: androidx.compose.ui.text.AnnotatedString,
    modifier: Modifier = Modifier,
    style: TextStyle = TextStyle.Default,
    onTextLayout: ((TextLayoutResult) -> Unit)? = null,
    overflow: TextOverflow = TextOverflow.Clip,
    softWrap: Boolean = true,
    maxLines: Int = Int.MAX_VALUE,
    minLines: Int = 1,
) = androidx.compose.foundation.text.BasicText(text, modifier, style, onTextLayout, overflow, softWrap, maxLines, minLines)

/** A place as it's said: "lists" is called playlists (2026-12-04); its key stays "lists". */
fun String.place(): String = if (this == "lists") "playlists" else this
