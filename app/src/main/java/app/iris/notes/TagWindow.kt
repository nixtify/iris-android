package app.iris.notes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.triStateToggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import app.iris.ui.list.FinishButton
import app.iris.ui.list.NameField
import app.iris.ui.list.SheetTitle
import com.anisync.android.R

/** A field for a new tag and all there are to tick. What only some of the notes carry has a dash, and stays that way unless it is tapped. */
@Composable
internal fun TagWindow(changes: NotesChanges, window: NotesWindow.Tags) {
    val choice = window.choice
    Column(Modifier.fillMaxWidth().imePadding().padding(start = 16.dp, end = 16.dp, bottom = 24.dp).testTag("notes-window")) {
        val add = @Composable { IconButton(choice::take, enabled = choice.field.text.isNotBlank()) { Icon(Icons.Outlined.Add, stringResource(R.string.notes_tag_add)) } }
        // the button keeps its height, whatever is left beside the keyboard: the rest scrolls
        LazyColumn(Modifier.weight(1f, fill = false).fillMaxWidth().testTag("tags")) {
            item(key = Title) { SheetTitle(stringResource(R.string.notes_tags)) }
            item(key = Field) { NameField(choice.field, stringResource(R.string.notes_tag_new), changes.trouble(), changes::corrected, Modifier.padding(bottom = 8.dp), end = add) { choice.take() } }
            items(choice.tags, key = { "tag ${it.first}" }) { (name, state) -> TagRow(name, state) { choice.toggle(name) } }
        }
        FinishButton(stringResource(R.string.notes_tags_done), !changes.isBusy) { changes.tag(window) }
    }
}

private const val Title = "title"
private const val Field = "field"

@Composable
private fun TagRow(name: String, state: ToggleableState, onToggle: () -> Unit) {
    val some = stringResource(R.string.notes_tag_some)
    Row(
        Modifier.fillMaxWidth().triStateToggleable(state, role = Role.Checkbox, onClick = onToggle).semantics { if (state == ToggleableState.Indeterminate) stateDescription = some }.heightIn(min = 52.dp).padding(horizontal = 8.dp),
        Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
    ) {
        TriStateCheckbox(state, onClick = null)
        Text(name, style = MaterialTheme.typography.bodyLarge)
    }
}
