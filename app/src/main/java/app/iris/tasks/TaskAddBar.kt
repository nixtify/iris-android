package app.iris.tasks

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.anisync.android.R

/**
 * The field below a list for new items. Enter and "+" store what stands in it, and it stays open for the next one. Several lines, as they
 * come out of another app, are several items. While somebody writes, the field says which section they go to; a tap there chooses another.
 */
@Composable
internal fun TaskAddBar(browser: TasksBrowser, field: TextFieldState, modifier: Modifier = Modifier) {
    val sections = browser.open?.contents?.sections.orEmpty()
    val changes = browser.changes
    val colors = MaterialTheme.colorScheme
    var isWriting by remember { mutableStateOf(false) }
    // what could not be stored stands in front of what was written since
    fun store(text: String) = changes.add(text) { back -> field.setTextAndPlaceCursorAtEnd(listOf(back, field.text.toString()).filter { it.isNotBlank() }.joinToString("\n")) }
    fun add() {
        val text = field.text.toString()
        if (text.isBlank()) return
        field.clearText()
        store(text)
    }
    Surface(modifier.fillMaxWidth(), color = colors.surfaceContainer) {
        Column(Modifier.navigationBarsPadding().imePadding().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp)) {
            if (sections.isNotEmpty() && (isWriting || field.text.isNotEmpty())) Target(browser, sections)
            changes.addRefusal?.let {
                Text(it.sentence(), Modifier.padding(horizontal = 12.dp, vertical = 4.dp).semantics { liveRegion = LiveRegionMode.Polite }, color = colors.error, style = MaterialTheme.typography.bodySmall)
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Surface(Modifier.weight(1f), RoundedCornerShape(28.dp), colors.surfaceContainerHighest) {
                    val hint = stringResource(R.string.tasks_add_hint)
                    val style = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface)
                    BasicTextField(
                        field, Modifier.fillMaxWidth().onFocusChanged { isWriting = it.isFocused }.semantics { if (field.text.isEmpty()) contentDescription = hint }.testTag("add-field"), textStyle = style,
                        inputTransformation = remember(field) { EnterStores({ changes.addRefusal = null }, ::store) },
                        // a field for one line would make one item of several pasted ones
                        lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = 4),
                        keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done), onKeyboardAction = { add() },
                        cursorBrush = SolidColor(colors.primary),
                        decorator = { inner ->
                            Box(Modifier.heightIn(min = 52.dp).padding(horizontal = 20.dp, vertical = 14.dp), Alignment.CenterStart) {
                                if (field.text.isEmpty()) Text(hint, color = colors.onSurfaceVariant, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                inner()
                            }
                        },
                    )
                }
                FilledIconButton(::add, Modifier.padding(start = 8.dp).size(52.dp).testTag("add-store"), enabled = field.text.isNotBlank()) { Icon(Icons.Outlined.Add, stringResource(R.string.tasks_add)) }
            }
        }
    }
}

/**
 * A single line break that is typed at the end stores the item, also from a keyboard that has no button for it. Only what a person writes
 * comes through here, not text that is given back to the field: with [onWritten] what was said about it goes away.
 */
private class EnterStores(private val onWritten: () -> Unit, private val store: (String) -> Unit) : InputTransformation {
    override fun androidx.compose.foundation.text.input.TextFieldBuffer.transformInput() {
        onWritten()
        val before = originalText.toString()
        if (before.isBlank() || asCharSequence().toString() != before + "\n") return
        // the field takes what this leaves behind, so it is emptied here and not by what stores the text
        replace(0, length, "")
        store(before)
    }
}

@Composable
private fun Target(browser: TasksBrowser, sections: List<TaskSection>) {
    var isOpen by remember { mutableStateOf(false) }
    val none = stringResource(R.string.tasks_no_section)
    Box(Modifier.padding(bottom = 4.dp)) {
        val name = sections.find { it.id == browser.target }?.name ?: none
        AssistChip(
            { isOpen = true }, { Text(stringResource(R.string.tasks_add_to, name), maxLines = 1, overflow = TextOverflow.Ellipsis) }, Modifier.testTag("add-target"),
            trailingIcon = { Icon(Icons.Outlined.ArrowDropDown, null) },
        )
        DropdownMenu(isOpen, { isOpen = false }) {
            DropdownMenuItem({ Text(none) }, { isOpen = false; browser.aim(null) })
            sections.forEach { section -> DropdownMenuItem({ Text(section.name) }, { isOpen = false; browser.aim(section.id) }) }
        }
    }
}
