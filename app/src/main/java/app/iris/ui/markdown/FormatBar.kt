package app.iris.ui.markdown

import androidx.annotation.StringRes
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatIndentIncrease
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material.icons.rounded.FormatItalic
import androidx.compose.material.icons.rounded.FormatListNumbered
import androidx.compose.material.icons.rounded.Title
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import app.iris.markdown.Change
import app.iris.markdown.LineFormat
import app.iris.markdown.LineHead
import app.iris.markdown.Mark
import app.iris.markdown.Part
import app.iris.markdown.WordFormat
import app.iris.markdown.marksOf
import com.anisync.android.R

/** The buttons in their order. Each acts on the selection, and takes back what it did when it is tapped again. */
internal enum class FormatTool(val icon: ImageVector, @StringRes val label: Int, val change: (String, TextRange) -> Change?) {
    Heading(Icons.Rounded.Title, R.string.notes_format_heading, LineFormat::heading),
    Bold(Icons.Rounded.FormatBold, R.string.notes_format_bold, WordFormat::bold),
    Italic(Icons.Rounded.FormatItalic, R.string.notes_format_italic, WordFormat::italic),
    Check(Icons.Outlined.CheckBox, R.string.notes_format_check, { text, at -> LineFormat.list(text, at, LineHead.Kind.Check) }),
    Bullet(Icons.AutoMirrored.Rounded.FormatListBulleted, R.string.notes_format_bullet, { text, at -> LineFormat.list(text, at, LineHead.Kind.Bullet) }),
    Number(Icons.Rounded.FormatListNumbered, R.string.notes_format_number, { text, at -> LineFormat.list(text, at, LineHead.Kind.Number) }),
    Indent(Icons.AutoMirrored.Rounded.FormatIndentIncrease, R.string.notes_format_indent, LineFormat::indent),
}

/** What holds where the person writes. */
private data class Here(val on: Set<FormatTool>, val canIndent: Boolean)

private fun Part.here(): Here {
    val text = field.text.toString()
    val at = field.selection
    val marks = marksOf(text)
    val on = buildSet {
        if (WordFormat.isOn(marks, at, Mark.Kind.Bold)) add(FormatTool.Bold)
        if (WordFormat.isOn(marks, at, Mark.Kind.Italic)) add(FormatTool.Italic)
        when (LineFormat.kindAt(text, at)) {
            LineHead.Kind.Heading -> add(FormatTool.Heading)
            LineHead.Kind.Check -> add(FormatTool.Check)
            LineHead.Kind.Bullet -> add(FormatTool.Bullet)
            LineHead.Kind.Number -> add(FormatTool.Number)
            null -> Unit
        }
    }
    return Here(on, LineFormat.indent(text, at) != null)
}

/** The bar above the keyboard: nobody needs to know Markdown. When it does not fit, all but the undo button scrolls. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun FormatBar(part: Part, modifier: Modifier = Modifier) {
    val here by remember(part) { derivedStateOf { part.here() } }
    Surface(modifier.fillMaxWidth().testTag("format-bar"), color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(Modifier.height(52.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).horizontalScroll(rememberScrollState())) {
                FormatTool.entries.forEach { tool ->
                    val tap = { tool.change(part.field.text.toString(), part.field.selection)?.let(part::change); Unit }
                    val label = stringResource(tool.label)
                    if (tool == FormatTool.Indent) IconButton(tap, Modifier.size(48.dp), enabled = here.canIndent) { Icon(tool.icon, label) }
                    else IconToggleButton(
                        tool in here.on, { tap() }, Modifier.size(48.dp), shape = RoundedCornerShape(14.dp),
                        colors = IconButtonDefaults.iconToggleButtonColors(checkedContainerColor = MaterialTheme.colorScheme.secondaryContainer, checkedContentColor = MaterialTheme.colorScheme.onSecondaryContainer),
                    ) { Icon(tool.icon, label) }
                }
            }
            VerticalDivider(Modifier.height(24.dp).padding(horizontal = 4.dp))
            IconButton({ part.field.undoState.undo() }, Modifier.size(48.dp), enabled = part.field.undoState.canUndo) { Icon(Icons.AutoMirrored.Rounded.Undo, stringResource(R.string.local_undo)) }
        }
    }
}
