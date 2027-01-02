@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package app.iris.notes

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import app.iris.ui.list.DayWords
import app.iris.ui.markdown.NoteTextState
import app.iris.ui.markdown.PageEdge
import com.anisync.android.R
import com.anisync.android.presentation.components.AppAlertDialog
import java.time.ZoneId
import kotlinx.coroutines.launch

/** Back on the left. While reading what can be done with the note, while writing whether it is stored and the way back to reading. */
@Composable
internal fun NoteBar(note: OpenNote, changes: NotesChanges, changeable: Boolean, onBack: () -> Unit) = Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
    IconButton(onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.local_back)) }
    val stored = note.stored
    if (note.text.isWriting) {
        val says = if (note.saving is Saving.Failed || note.elsewhere != null) null else if (note.isWaiting) R.string.note_saving else if (stored != null) R.string.note_saved else null
        Text(says?.let { stringResource(it) }.orEmpty(), Modifier.weight(1f).padding(start = 4.dp).testTag("note-state"), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        TextButton(onBack, Modifier.testTag("note-done")) { Text(stringResource(R.string.note_done)) }
    } else if (changeable && stored != null) {
        Box(Modifier.weight(1f))
        IconToggleButton(stored.pinned, { changes.pin(stored.id, it) }, Modifier.testTag("note-pin")) {
            Icon(if (stored.pinned) Icons.Filled.PushPin else Icons.Outlined.PushPin, stringResource(R.string.notes_pin))
        }
        NoteMenu(listOf(
            R.string.notes_move to { changes.askTarget(stored) }, R.string.notes_tags to { changes.askTags(setOf(stored.id)) },
            R.string.notes_delete to { note.delete() },
        ))
    }
}

@Composable
private fun NoteMenu(choices: List<Pair<Int, () -> Unit>>) = Box {
    var isOpen by remember { mutableStateOf(false) }
    IconButton({ isOpen = true }) { Icon(Icons.Outlined.MoreVert, stringResource(R.string.notes_more)) }
    DropdownMenu(isOpen, { isOpen = false }) { choices.forEach { (label, run) -> DropdownMenuItem({ Text(stringResource(label)) }, { isOpen = false; run() }) } }
}

/** What the person has to know or to decide before what is on the page can be stored. The text below stays as it is. */
@Composable
internal fun NoteNotice(note: OpenNote) {
    val colors = MaterialTheme.colorScheme
    when (note.elsewhere) {
        is Elsewhere.Changed -> Notice(stringResource(R.string.note_elsewhere), R.string.note_keep_mine to { note.keepMine() }, R.string.note_load_new to { note.loadTheirs() })
        Elsewhere.Deleted -> Notice(stringResource(R.string.note_deleted), R.string.note_restore to { note.restore() }, R.string.note_close to { note.leave() })
        null -> Unit
    }
    (note.saving as? Saving.Failed)?.let { failed ->
        Row(Modifier.fillMaxWidth().padding(start = PageEdge, end = 4.dp).testTag("note-failed"), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
                Text(stringResource(R.string.note_not_saved), color = colors.error, style = MaterialTheme.typography.labelLarge)
                failed.why?.let { Text(it.sentence(), color = colors.error, style = MaterialTheme.typography.bodySmall) }
            }
            TextButton({ note.save() }, colors = ButtonDefaults.textButtonColors(contentColor = colors.error)) { Text(stringResource(R.string.note_again)) }
        }
    }
}

@Composable
private fun Notice(says: String, vararg choices: Pair<Int, () -> Unit>) {
    val colors = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxWidth().padding(horizontal = PageEdge, vertical = 4.dp).testTag("note-notice"), MaterialTheme.shapes.large, colors.tertiaryContainer, colors.onTertiaryContainer) {
        Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp)) {
            Text(says, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodyMedium)
            FlowRow(Modifier.fillMaxWidth(), Arrangement.End) {
                choices.forEach { (label, run) -> TextButton(run, colors = ButtonDefaults.textButtonColors(contentColor = colors.onTertiaryContainer)) { Text(stringResource(label)) } }
            }
        }
    }
}

/**
 * The title, and while reading the folder, the day of the last change and the tags. Without a title of its own the note is called by its
 * first line, which stands right below; only while writing there is a field for one.
 */
@Composable
internal fun NoteHeader(note: OpenNote, text: NoteTextState, changeable: Boolean, days: DayWords) = Column(Modifier.fillMaxWidth().padding(start = PageEdge, end = PageEdge, top = 4.dp, bottom = 16.dp)) {
    val scope = rememberCoroutineScope()
    val style = MaterialTheme.typography.headlineMedium.copy(color = MaterialTheme.colorScheme.onBackground)
    val focus = remember { FocusRequester() }
    if (note.text.isWriting) {
        TitleField(note, text, Modifier.focusRequester(focus))
        LaunchedEffect(Unit) { if (text.takeHeader()) focus.requestFocus() }
        return@Column
    }
    val title = note.title.text.toString()
    val edit = stringResource(R.string.note_edit)
    if (title.isNotBlank()) Text(
        title, Modifier.fillMaxWidth().semantics { heading() }.testTag("note-heading")
            .then(if (changeable) Modifier.clickable(interactionSource = null, indication = null, onClickLabel = edit) { scope.launch { text.write(inHeader = true) } } else Modifier),
        style = style,
    )
    val stored = note.stored ?: return@Column
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    FlowRow(Modifier.padding(top = 4.dp).testTag("note-about"), Arrangement.spacedBy(12.dp), Arrangement.spacedBy(2.dp)) {
        if (stored.path.isNotEmpty()) Small(Icons.Outlined.Folder, stringResource(R.string.notes_in_folder), stored.path.joinToString(" › "), quiet)
        val at = stored.modified.atZone(ZoneId.systemDefault())
        Text(days.sayPast(at.toLocalDate(), at.toLocalTime()), color = quiet, style = MaterialTheme.typography.bodySmall)
        stored.tags.forEach { Small(Icons.AutoMirrored.Outlined.Label, stringResource(R.string.notes_tag), it, quiet) }
    }
}

/** What is typed or pasted stays a title: one paragraph, and no longer than the store takes. */
private val OnlyATitle = InputTransformation {
    val typed = asCharSequence().toString()
    val title = typed.map { if (it.isISOControl() || it == '\u2028' || it == '\u2029') ' ' else it }.joinToString("").let { if (it.codePointCount(0, it.length) > Note.TITLE_MAX) it.substring(0, it.offsetByCodePoints(0, Note.TITLE_MAX)) else it }
    if (title != typed) replace(0, length, title)
}

@Composable
private fun TitleField(note: OpenNote, text: NoteTextState, modifier: Modifier) {
    val style = MaterialTheme.typography.headlineMedium
    val colors = MaterialTheme.colorScheme
    val hint = stringResource(R.string.note_title)
    BasicTextField(
        note.title, modifier.fillMaxWidth().semantics { contentDescription = hint }.onFocusChanged { text.isInHeader = it.isFocused }.testTag("note-title"),
        inputTransformation = OnlyATitle, textStyle = style.copy(color = colors.onBackground), cursorBrush = SolidColor(colors.primary), lineLimits = TextFieldLineLimits.MultiLine(),
        keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Next), onKeyboardAction = { text.goToText() },
        decorator = { field -> Box { if (note.title.text.isEmpty()) Text(hint, style = style, color = colors.onSurfaceVariant.copy(alpha = .6f)); field() } },
    )
}

/** After one version took the place of the other: it can be put back, and that too. */
@Composable
internal fun SwapBar(note: OpenNote, modifier: Modifier) {
    val resources = LocalResources.current
    val bar = remember { SnackbarHostState() }
    LaunchedEffect(note.swap) {
        val swap = note.swap ?: return@LaunchedEffect
        val says = if (swap.isBack) R.string.note_undone else if (swap.kind == Swap.Kind.Kept) R.string.note_kept else R.string.note_loaded
        val result = bar.showSnackbar(resources.getString(says), resources.getString(if (swap.isBack) R.string.note_redo else R.string.local_undo), duration = SnackbarDuration.Long)
        if (result == SnackbarResult.ActionPerformed) note.undo(swap) else note.heard(swap)
    }
    SnackbarHost(bar, modifier.padding(bottom = 80.dp))
}

/** Asked on the way out of a page with something on it that could not be stored. */
@Composable
internal fun LeaveQuestion(isChangedElsewhere: Boolean, onStay: () -> Unit, onDrop: () -> Unit, onSave: () -> Unit) = AppAlertDialog(
    onDismissRequest = onStay,
    title = { Text(stringResource(R.string.note_leave)) },
    text = { Text(stringResource(if (isChangedElsewhere) R.string.note_leave_replaces else R.string.note_leave_why)) },
    confirmButton = { TextButton(onSave, Modifier.testTag("leave-save")) { Text(stringResource(R.string.local_save)) } },
    dismissButton = { TextButton(onDrop, Modifier.testTag("leave-drop")) { Text(stringResource(R.string.note_drop)) } },
)
