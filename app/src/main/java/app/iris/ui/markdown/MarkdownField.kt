package app.iris.ui.markdown

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import androidx.compose.ui.util.fastForEachIndexed
import app.iris.markdown.LineHead
import app.iris.markdown.Mark
import app.iris.markdown.Part
import app.iris.markdown.marksOf
import app.iris.markdown.whileWriting

/**
 * The text of [part] as it is typed, and formatted at the same time. Over each `- [ ]` lies a box to tick; its characters stay in the
 * text and keep their width, so the cursor never jumps. [onLaidOut] gets the layout after each change.
 */
@Composable
internal fun MarkdownField(part: Part, looks: MarkdownLooks, focus: FocusRequester, onLaidOut: (() -> TextLayoutResult?) -> Unit, modifier: Modifier = Modifier) {
    var layout by remember(part) { mutableStateOf<(() -> TextLayoutResult?)?>(null) }
    val boxes by remember(part) { derivedStateOf { val text = part.field.text.toString(); part.marksOf(text).filter { it.kind is Mark.Kind.Box }.map { it to text } } }
    val styled = remember(part, looks) { OutputTransformation { looks.write(this, part.marksOf(asCharSequence().toString())) } }
    Layout(
        content = {
            BasicTextField(
                part.field, Modifier.fillMaxWidth().focusRequester(focus).testTag("note-field"), textStyle = looks.text,
                inputTransformation = remember { InputTransformation { whileWriting() } }, outputTransformation = styled,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences), cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                onTextLayout = { layout = it; onLaidOut(it) },
            )
            boxes.fastForEachIndexed { i, (mark, text) ->
                key(i) { Tick((mark.kind as Mark.Kind.Box).done, text.lineOf(mark.end), onTick = { part.tick(mark.end) }) }
            }
        },
        modifier = modifier,
    ) { measurables, constraints ->
        val edge = PageEdge.roundToPx()
        val field = measurables[0].measure(constraints.offset(horizontal = -2 * edge))
        layout(field.width + 2 * edge, field.height) {
            field.place(edge, 0)
            val lines = layout?.invoke() ?: return@layout
            val length = lines.layoutInput.text.length
            val half = looks.text.fontSize.toPx() * HalfCapital
            boxes.fastForEachIndexed { i, (mark, _) ->
                if (mark.end > length || i + 1 > measurables.lastIndex) return@fastForEachIndexed
                val line = lines.getLineForOffset(mark.start)
                val height = (lines.getLineBottom(line) - lines.getLineTop(line)).toInt().coerceAtLeast(1)
                // in the middle of the capitals: below a larger first line the words do not stand in the middle of their lines
                val top = (lines.getLineBaseline(line) - half - height / 2f).toInt()
                val start = lines.getHorizontalPosition(mark.start, true).toInt()
                val sign = lines.getHorizontalPosition(mark.end, true).toInt() - start
                // from the edge before the sign to its end
                measurables[i + 1].measure(Constraints.fixed((edge + sign).coerceAtLeast(48.dp.roundToPx()), height)).place(start, top)
            }
        }
    }
}

/** Half the height of a capital, as a share of the font size. */
private const val HalfCapital = .35f

private fun String.lineOf(at: Int): String {
    val start = lastIndexOf('\n', at - 1) + 1
    val line = substring(start, indexOf('\n', at).let { if (it < 0) length else it })
    return line.substring(LineHead.of(line).length)
}
