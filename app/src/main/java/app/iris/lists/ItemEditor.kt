@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package app.iris.lists

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.iris.core.EntryCards
import app.iris.local.EntryKind
import app.iris.notes.Refusal
import app.iris.notes.sentence
import app.iris.ui.library.Choice
import app.iris.ui.library.EditorFrame
import app.iris.ui.library.Label
import app.iris.ui.library.SoftField
import com.anisync.android.R

/** What the store takes (`iris-store`, lists/list.rs and content.rs). */
private const val NAME_MAX = 80
private const val TITLE_MAX = 500

/**
 * Changes [item], or takes new ones for a list, one per line. It names the list, with the existing ones one tap away; [list] is the one to
 * begin with. Save stays reachable at the bottom.
 */
@Composable
internal fun ItemEditor(item: OpenedItem?, list: String, model: ListsModel, topInset: Dp, onClose: () -> Unit, onSaved: (list: String) -> Unit, onFooter: (heightPx: Int) -> Unit) {
    val shopping = stringResource(R.string.local_default_list)
    var name by rememberSaveable(item) { mutableStateOf(item?.list ?: list.ifBlank { model.names.firstOrNull() ?: shopping }) }
    var title by rememberSaveable(item) { mutableStateOf(item?.title.orEmpty()) }
    var isMissing by rememberSaveable(item) { mutableStateOf(false) }
    var refusal by remember(item) { mutableStateOf<Refusal?>(null) }
    fun corrected() { isMissing = false; refusal = null }
    fun save() {
        val lines = title.lines().map(String::trim).filter(String::isNotEmpty)
        val titles = if (item == null) lines else listOf(lines.joinToString(" ")).filter(String::isNotEmpty)
        isMissing = titles.isEmpty() || name.isBlank()
        if (!isMissing) model.save(item, titles, name, refused = { refusal = it }) { onSaved(name) }
    }
    EditorFrame(
        EntryKind.LIST_ITEM, stringResource(if (item == null) R.string.list_add_items else R.string.local_edit), topInset, onClose,
        onDelete = item?.let { { onClose(); model.delete(it.id) } }, onSave = ::save,
        error = if (isMissing) stringResource(R.string.local_required) else refusal?.sentence(), onFooter,
    ) {
        // Once a name stands in the field its hint is gone, so the field is named above it.
        Label(stringResource(R.string.local_collection))
        SoftField(
            value = name, onChange = { name = it.take(NAME_MAX); corrected() },
            hint = stringResource(R.string.local_collection), singleLine = true, modifier = Modifier.testTag("entry-list-name"),
        )
        val names = model.names
        if (names.any { !it.equals(name, true) }) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            names.take(8).forEach { other -> Choice(other.equals(name, true), other) { name = other; corrected() } }
        }
        SoftField(
            value = title, onChange = { if (it.length <= TITLE_MAX) { title = it; corrected() } },
            hint = stringResource(R.string.local_title_item), singleLine = false, minLines = 4, maxLines = 10, modifier = Modifier.testTag("entry-title"),
        )
        if (item == null) Text(
            stringResource(R.string.list_multiline_hint), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 12.dp),
        )
    }
}
