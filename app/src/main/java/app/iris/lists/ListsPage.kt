@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package app.iris.lists

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.ListItemShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.iris.core.CoreWorkspace.Access
import app.iris.core.CoreWorkspace.Part
import app.iris.local.EntryKind
import app.iris.notes.AccessNotice
import app.iris.ui.library.LibraryGap
import app.iris.ui.library.atStart
import com.anisync.android.R
import com.anisync.android.presentation.components.orion.OrionEmptyState
import com.anisync.android.presentation.components.orion.OrionSectionTitle
import com.anisync.android.presentation.components.orion.OrionSwipeAction
import com.anisync.android.presentation.components.orion.OrionSwipeRow
import com.anisync.android.presentation.components.orion.orionReveal
import com.anisync.android.presentation.home.cards.entryIcon

/** How far an item stands in for each one it is below, and for how many at most. */
private val Step = 20.dp
private const val STEPS = 4

/** Every list with what is on it, one below the other. [topPadding] is what the header and the tabs cover. */
@Composable
internal fun ListsPage(model: ListsModel, state: LazyListState, topPadding: Dp, onEdit: (OpenedItem) -> Unit) {
    // The rows rise into place on a page that opens at its start; one that is found where it was left is simply there.
    val entrance = remember { state.atStart }
    val canChange = model.access == Access.Full
    LazyColumn(
        state = state,
        modifier = Modifier.fillMaxSize().testTag(if (model.loaded) "library-content-ready" else "library-content-loading"),
        // The bottom keeps the last entry clear of the add button.
        contentPadding = PaddingValues(start = 16.dp, top = topPadding + LibraryGap - ListItemDefaults.SegmentedGap, end = 16.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
    ) {
        // The page holds on to its first line. This one is empty and always there, so the notice comes up in sight and not above the edge.
        item(key = "start") {}
        item(key = "rebuild") { app.iris.draft.RebuildHint(Modifier.padding(bottom = 8.dp)) }
        if (!canChange) item(key = "access") { AccessNotice(model.access, Modifier.animateItem().padding(bottom = 8.dp), Part.Lists) }
        model.lists.forEach { list ->
            item(key = "list:${list.id}") {
                OrionSectionTitle(list.name, Modifier.animateItem().testTag("list-${list.name}"), subtitle = pluralStringResource(R.plurals.library_entry_count, list.open, list.open)) {
                    if (canChange && list.items.isEmpty()) IconButton(onClick = { model.delete(list) }) { Icon(Icons.Outlined.DeleteOutline, stringResource(R.string.list_delete)) }
                    if (canChange && list.open < list.items.size) IconButton(onClick = { model.clearDone(list) }) { Icon(Icons.Outlined.DeleteSweep, stringResource(R.string.local_clear_done)) }
                }
            }
            itemsIndexed(list.shown, key = { _, item -> "${item.id}:${model.generation}" }) { index, item ->
                val open = { onEdit(OpenedItem(item.id, item.title, list.name)) }
                ItemRow(item, ListItemDefaults.segmentedShapes(index, list.items.size), model, open.takeIf { canChange }, Modifier.animateItem().orionReveal(index, entrance))
            }
        }
        if (model.loaded && model.lists.isEmpty() && canChange) item(key = "empty") {
            OrionEmptyState(entryIcon(EntryKind.LIST_ITEM), stringResource(R.string.local_empty_lists), Modifier.animateItem(), body = stringResource(R.string.local_hint_lists))
        }
    }
}

/** A tap opens the editor, the tick box ticks the item off, a swipe to the left deletes it. Null [onOpen]: it can only be read. */
@Composable
private fun ItemRow(item: ListItem, shapes: ListItemShapes, model: ListsModel, onOpen: (() -> Unit)?, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val delete = OrionSwipeAction(Icons.Outlined.DeleteOutline, stringResource(R.string.local_delete), colors.errorContainer, colors.onErrorContainer, removes = true) { model.delete(item.id) }
    OrionSwipeRow(shapes.shape, modifier.padding(start = Step * item.depth.coerceAtMost(STEPS)), left = delete.takeIf { onOpen != null }) {
        SegmentedListItem(
            onClick = { onOpen?.invoke() }, enabled = onOpen != null,
            shapes = shapes,
            modifier = Modifier.testTag("entry-${item.id}"),
            colors = ListItemDefaults.segmentedColors(containerColor = colors.surfaceContainer, disabledContainerColor = colors.surfaceContainer, disabledContentColor = colors.onSurface),
            verticalAlignment = Alignment.CenterVertically,
            leadingContent = { Checkbox(checked = item.done, onCheckedChange = { model.check(item) }, enabled = onOpen != null) },
            supportingContent = item.detail.takeIf { it.isNotEmpty() }?.let { { Text(it, maxLines = 2, overflow = TextOverflow.Ellipsis) } },
        ) {
            Text(
                item.title,
                style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis,
                color = if (item.done) colors.onSurfaceVariant else colors.onSurface,
                textDecoration = if (item.done) TextDecoration.LineThrough else null,
            )
        }
    }
}
