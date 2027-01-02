package app.iris.tasks

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.EventBusy
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.unit.dp
import com.anisync.android.R
import com.anisync.android.presentation.components.orion.OrionEmptyState
import com.anisync.android.presentation.components.orion.OrionTonalIcon
import com.anisync.android.presentation.components.orion.orionTonal
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.ReorderableLazyListState

/** How the lists are moved by hand. [onStep] moves the one with this id one place, [onDrop] is called when the finger lets go of it. */
class ListMoves(val state: ReorderableLazyListState, val onStep: (id: String, down: Boolean) -> Unit, val onDrop: (id: String) -> Unit)

/** The key of a list as a line of the overview. */
internal val TaskList.key get() = "list:$id"

/** All lists, in the order the person gave them. A long press lifts one, to drag it to another place. */
fun LazyListScope.taskOverview(lists: List<TaskList>, words: TaskWords, moves: ListMoves? = null, onOpen: (TaskList) -> Unit) {
    if (lists.isEmpty()) item(key = "empty") {
        OrionEmptyState(Icons.Outlined.Checklist, stringResource(R.string.tasks_no_list), Modifier.animateItem(), body = stringResource(R.string.tasks_no_list_hint))
    }
    itemsIndexed(lists, key = { _, list -> list.key }) { index, list ->
        if (moves == null) TaskListRow(list, index, lists.size, words, Modifier.animateItem()) { onOpen(list) }
        else ReorderableItem(moves.state, list.key) { dragged ->
            val up = stringResource(R.string.sort_up)
            val down = stringResource(R.string.sort_down)
            val steps = listOfNotNull(
                CustomAccessibilityAction(up) { moves.onStep(list.id, false); true }.takeIf { index > 0 },
                CustomAccessibilityAction(down) { moves.onStep(list.id, true); true }.takeIf { index < lists.lastIndex },
            )
            val lifted = if (dragged) Modifier.shadow(6.dp, RoundedCornerShape(4.dp)) else Modifier
            TaskListRow(list, index, lists.size, words, lifted.longPressDraggableHandle(enabled = lists.size > 1, onDragStopped = { moves.onDrop(list.id) }).semantics { customActions = steps }) { onOpen(list) }
        }
    }
}

/** A list with its colour, its name and what is open. What is overdue is said only when there is something. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun TaskListRow(list: TaskList, index: Int, count: Int, words: TaskWords, modifier: Modifier, onOpen: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val (container, sign) = orionTonal(TaskColor.of(list.color).accent)
    Surface(
        onClick = onOpen, shape = ListItemDefaults.segmentedShapes(index, count).shape, color = colors.surfaceContainer,
        modifier = modifier.fillMaxWidth().testTag("list-${list.id}"),
    ) {
        Row(Modifier.heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            OrionTonalIcon(Icons.Outlined.Checklist, container = container, content = sign, shape = MaterialShapes.Gem.toShape())
            Column(Modifier.weight(1f)) {
                Text(list.name, style = MaterialTheme.typography.titleMedium.copy(hyphens = Hyphens.Auto))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Detail(null, words.counts(list.open, empty = list.total == 0))
                    if (list.overdue > 0) Detail(Icons.Outlined.EventBusy, words.overdue(list.overdue), colors.error)
                }
            }
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = colors.onSurfaceVariant)
        }
    }
}
