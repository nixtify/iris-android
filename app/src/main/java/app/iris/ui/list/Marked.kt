package app.iris.ui.list

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle

/** A piece of a text that a search looked at, as the core cuts it. [hit]: this is what was searched for. */
data class Piece(val text: String, val hit: Boolean = false)

/** A text with what was searched for in another colour. */
@Composable
fun MarkedText(pieces: List<Piece>, style: TextStyle, color: Color, modifier: Modifier = Modifier, maxLines: Int = 2) {
    val mark = SpanStyle(color = MaterialTheme.colorScheme.onTertiaryContainer, background = MaterialTheme.colorScheme.tertiaryContainer)
    val text = buildAnnotatedString { pieces.forEach { if (it.hit) withStyle(mark) { append(it.text) } else append(it.text) } }
    Text(text, modifier, color = color, style = style, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
}
