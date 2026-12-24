package app.iris.ui.markdown

import androidx.compose.foundation.text.input.TextFieldBuffer
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.em
import app.iris.markdown.Look
import app.iris.markdown.Mark
import app.iris.markdown.Mark.Kind
import app.iris.markdown.Shown

/** How Markdown looks, the same while it is read and while it is written, so nothing changes its size in between (docs/design/notes-ui.md). */
@Immutable
internal class MarkdownLooks(val text: TextStyle, private val headings: List<TextStyle>, val code: TextStyle, private val codeSurface: Color, private val sign: Color, private val quiet: Color, private val link: Color) {
    /** Deeper headings look like the third. */
    fun heading(level: Int) = headings[(level - 1).coerceIn(0, headings.lastIndex)]

    private val codeSpan = SpanStyle(fontFamily = FontFamily.Monospace, background = codeSurface)
    // every character is equally wide, so words stand in line behind ticked and open boxes
    private val boxSpan = SpanStyle(color = Color.Transparent, fontFamily = FontFamily.Monospace, fontSize = .62.em)
    private val linkSpan = SpanStyle(color = link, textDecoration = TextDecoration.Underline)
    val done = SpanStyle(color = quiet, textDecoration = TextDecoration.LineThrough)
    val quote = SpanStyle(color = quiet)

    private fun of(look: Look) = when (look) {
        Look.Bold -> SpanStyle(fontWeight = FontWeight.Bold)
        Look.Italic -> SpanStyle(fontStyle = FontStyle.Italic)
        Look.Struck -> SpanStyle(textDecoration = TextDecoration.LineThrough)
        Look.Code -> codeSpan
        is Look.Link -> linkSpan
    }

    /** [shown] with its looks; a tap on a link goes to [onLink] with its words and its target. */
    fun read(shown: Shown, whole: SpanStyle?, onLink: (String, String) -> Unit): AnnotatedString = buildAnnotatedString {
        append(shown.text)
        whole?.let { addStyle(it, 0, shown.text.length) }
        for ((start, end, look) in shown.looks) {
            if (look is Look.Link) {
                val words = shown.text.substring(start, end)
                addLink(LinkAnnotation.Clickable(look.target, TextLinkStyles(of(look))) { onLink(words, look.target) }, start, end)
            } else addStyle(of(look), start, end)
        }
    }

    /** Styles the text of a field, in which the signs stay but step back. A box is drawn over its sign, which keeps its width. */
    fun write(buffer: TextFieldBuffer, marks: List<Mark>) = with(buffer) {
        for ((start, end, kind) in marks) {
            if (end > length) continue
            val style = when (kind) {
                is Kind.Heading -> heading(kind.level).toSpanStyle()
                Kind.Bold -> of(Look.Bold)
                Kind.Italic -> of(Look.Italic)
                Kind.Struck -> of(Look.Struck)
                Kind.Code, Kind.CodeBlock -> codeSpan
                Kind.Link -> linkSpan
                Kind.Quote -> quote
                Kind.Done -> done
                Kind.Sign -> SpanStyle(color = sign, fontWeight = FontWeight.Normal, fontStyle = FontStyle.Normal, textDecoration = TextDecoration.None)
                is Kind.Box -> boxSpan
                Kind.Number -> null
            }
            style?.let { addStyle(it, start, end) }
        }
    }
}

@Composable
internal fun rememberMarkdownLooks(): MarkdownLooks {
    val type = MaterialTheme.typography
    val colors = MaterialTheme.colorScheme
    return remember(type, colors) {
        MarkdownLooks(
            text = type.bodyLarge.copy(color = colors.onSurface), headings = listOf(type.headlineSmall, type.titleLarge, type.titleMedium).map { it.copy(color = colors.onSurface) },
            code = type.bodyMedium.copy(fontFamily = FontFamily.Monospace, color = colors.onSurface), codeSurface = colors.surfaceContainerHigh,
            sign = colors.outline, quiet = colors.onSurfaceVariant, link = colors.primary,
        )
    }
}
