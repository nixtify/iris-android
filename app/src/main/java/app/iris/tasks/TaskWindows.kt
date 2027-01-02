package app.iris.tasks

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.iris.notes.Refusal
import app.iris.ui.list.FinishButton
import app.iris.ui.list.NameField
import app.iris.ui.list.SheetTitle
import com.anisync.android.R
import com.anisync.android.presentation.components.AppAlertDialog
import com.anisync.android.presentation.components.AppModalBottomSheet

/** The window of [changes] that is open, at the bottom of the page. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TaskWindows(changes: TaskChanges) {
    val window = changes.window ?: return
    // whole at once: the button at its end must not lie below the edge
    AppModalBottomSheet(changes::close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        when (window) {
            is TaskWindow.List -> NameSheet(changes, window.field, if (window.id == null) R.string.tasks_new_list else R.string.tasks_name_color, R.string.tasks_list_name, window.id == null, { changes.name(window) }) {
                TaskColorChoice(window.color, { window.color = it }, Modifier.padding(top = 8.dp))
            }
            is TaskWindow.Section -> NameSheet(changes, window.field, if (window.id == null) R.string.tasks_new_section else R.string.tasks_rename, R.string.tasks_section_name, window.id == null, { changes.name(window) })
            is TaskWindow.Title -> NameSheet(changes, window.field, R.string.tasks_change, R.string.tasks_title, false, { changes.name(window) }, TextFieldLineLimits.MultiLine(maxHeightInLines = 6))
            is TaskWindow.Move -> GoalWindow(changes, window)
        }
    }
}

/** A field for a name, below it [more], then the button that stores both. */
@Composable
private fun NameSheet(
    changes: TaskChanges, field: TextFieldState, @StringRes title: Int, @StringRes label: Int, isNew: Boolean, store: () -> Unit,
    lines: TextFieldLineLimits = TextFieldLineLimits.SingleLine, more: @Composable ColumnScope.() -> Unit = {},
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(field) { focus.requestFocus() }
    Column(Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 24.dp).testTag("task-window")) {
        SheetTitle(stringResource(title))
        NameField(field, stringResource(label), changes.trouble(), { changes.corrected() }, Modifier.focusRequester(focus), lines, onEnter = store)
        more()
        FinishButton(stringResource(if (isNew) R.string.tasks_create else R.string.tasks_store), field.text.isNotBlank() && !changes.isBusy, store)
    }
}

/** Why the change of the open window did not work, as a sentence. */
@Composable
internal fun TaskChanges.trouble(): String? = if (isUnsaved) stringResource(R.string.undo_failed) else refusal?.sentence(isSection = window is TaskWindow.Section)

@Composable
internal fun Refusal.sentence(isSection: Boolean = false): String = when (this) {
    is Refusal.NameTaken -> stringResource(if (isSection) R.string.tasks_section_taken else R.string.tasks_list_taken, name)
    is Refusal.NameTooLong -> stringResource(R.string.notes_too_long, max)
    is Refusal.NameUnusable -> stringResource(R.string.notes_unusable)
    Refusal.TitleTooLong -> stringResource(R.string.tasks_title_too_long)
    Refusal.TitleUnusable -> stringResource(R.string.note_title_unusable)
    Refusal.InItself, Refusal.Gone -> stringResource(R.string.notes_gone)
}

/** What is only deleted after a yes. */
internal sealed interface TaskQuestion {
    data class OfList(val list: TaskList) : TaskQuestion
    data class OfSection(val section: TaskLine.Section, val items: Int) : TaskQuestion
}

/** Says how many items go with a list, or that those of a section stay. */
@Composable
internal fun TaskDeleteQuestion(question: TaskQuestion, onNo: () -> Unit, onYes: () -> Unit) {
    val (name, text) = when (question) {
        is TaskQuestion.OfList -> question.list.name to pluralStringResource(R.plurals.tasks_delete_list_holds, question.list.total, question.list.total)
        is TaskQuestion.OfSection -> question.section.name to pluralStringResource(R.plurals.tasks_delete_section_holds, question.items, question.items)
    }
    AppAlertDialog(
        onDismissRequest = onNo, title = { Text(stringResource(R.string.notes_delete_one, name)) }, text = { Text(text) },
        confirmButton = { TextButton(onYes) { Text(stringResource(R.string.notes_delete)) } }, dismissButton = { TextButton(onNo) { Text(stringResource(R.string.cancel)) } },
    )
}
