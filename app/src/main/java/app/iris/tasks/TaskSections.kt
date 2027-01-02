package app.iris.tasks

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DragHandle
import androidx.compose.material.icons.outlined.EventBusy
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.unit.dp
import com.anisync.android.R
import sh.calvin.reorderable.DragGestureDetector
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.ReorderableLazyListState

/**
 * How the lines are moved by hand. [onStep] moves the item with this key one place and says whether that worked; [onDrop] is called when the
 * finger lets go of one. Lines can be dragged only while [isOn].
 */
class TaskMoves(val state: ReorderableLazyListState, val isOn: Boolean, val canStep: (key: String, down: Boolean) -> Boolean, val onStep: (key: String, down: Boolean) -> Unit, val onDrop: (key: String) -> Unit)

/** The handle takes a finger that goes up or down. One that goes sideways swipes the line, also when it starts here. */
private object UpAndDown : DragGestureDetector {
    override suspend fun PointerInputScope.detect(onDragStart: (Offset) -> Unit, onDragEnd: () -> Unit, onDragCancel: () -> Unit, onDrag: (PointerInputChange, Offset) -> Unit) =
        detectVerticalDragGestures(onDragStart, onDragEnd, onDragCancel) { change, by -> onDrag(change, Offset(0f, by)) }
}

/**
 * The lines of a list. A line that moves, such as one that is done, glides to its new place. [selected] is null while nothing is being
 * selected. A new [attempt] shows a row anew that slid away although its item is still there. [sectionMenu] is what can be done with a section.
 */
fun LazyListScope.taskLines(
    lines: List<TaskLine>, words: TaskWords, actions: TaskActions, selected: Set<String>? = null, isFixed: Boolean = false, attempt: Int = 0, moves: TaskMoves? = null,
    sectionMenu: (@Composable (TaskLine.Section, onClose: () -> Unit) -> Unit)? = null,
) {
    items(lines, key = { it.key }, contentType = { it::class }) { line ->
        when (line) {
            is TaskLine.Item -> {
                val row = @Composable { modifier: Modifier, steps: List<CustomAccessibilityAction>, handle: (@Composable () -> Unit)? ->
                    key(attempt) { TaskRow(line, words, actions, modifier, TaskRowState(selected?.contains(line.item.id), isFixed, steps, handle)) }
                }
                if (moves == null) row(Modifier.animateItem(), emptyList(), null)
                else ReorderableItem(moves.state, line.key, Modifier, enabled = moves.isOn) { dragged ->
                    val up = stringResource(R.string.sort_up)
                    val down = stringResource(R.string.sort_down)
                    val steps = if (!moves.isOn) emptyList() else listOfNotNull(
                        CustomAccessibilityAction(up) { moves.onStep(line.key, false); true }.takeIf { moves.canStep(line.key, false) },
                        CustomAccessibilityAction(down) { moves.onStep(line.key, true); true }.takeIf { moves.canStep(line.key, true) },
                    )
                    val handle: (@Composable () -> Unit)? = if (!moves.isOn) null else {
                        {
                            // TalkBack has "up" and "down" on the line itself
                            Box(Modifier.size(48.dp).draggableHandle(onDragStopped = { moves.onDrop(line.key) }, dragGestureDetector = UpAndDown).clearAndSetSemantics { testTag = "handle-${line.item.id}" }, Alignment.Center) {
                                Icon(Icons.Outlined.DragHandle, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    row(if (dragged) Modifier.shadow(6.dp, RoundedCornerShape(4.dp)) else Modifier, steps, handle)
                }
            }
            is TaskLine.Section -> {
                val head = @Composable { modifier: Modifier ->
                    SectionHead(line.name, words.counts(line.open, empty = line.empty), line.unfolded, modifier.testTag("section-${line.id}"), words.overdue(line.hidden).takeIf { line.hidden > 0 }, sectionMenu?.let { menu -> { menu(line, it) } }) { actions.onSection(line.id) }
                }
                // an item can be dragged over it, into the section or out of it
                if (moves == null) head(Modifier.animateItem()) else ReorderableItem(moves.state, line.key) { head(Modifier) }
            }
            is TaskLine.Done -> SectionHead(stringResource(R.string.tasks_done), line.count.toString(), line.unfolded, Modifier.animateItem().testTag("section-done"), onToggle = actions.onDone)
        }
    }
}

/** The head of a section. All of it but its [menu] folds and unfolds the section. [overdue] is said in the colour for that. */
@Composable
private fun SectionHead(name: String, count: String, unfolded: Boolean, modifier: Modifier, overdue: String? = null, menu: (@Composable (onClose: () -> Unit) -> Unit)? = null, onToggle: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.weight(1f).clip(RoundedCornerShape(20.dp)).clickable(onClick = onToggle)
                .semantics {
                    heading()
                    if (unfolded) collapse { onToggle(); true } else expand { onToggle(); true }
                }
                .heightIn(min = 48.dp).padding(start = 4.dp, end = if (menu == null) 16.dp else 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FlowRow(Modifier.weight(1f), itemVerticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(name, style = MaterialTheme.typography.titleMediumEmphasized.copy(hyphens = Hyphens.Auto))
                Text(count, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                if (overdue != null) Detail(Icons.Outlined.EventBusy, overdue, colors.error)
            }
            Icon(if (unfolded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null, tint = colors.onSurfaceVariant)
        }
        if (menu != null) Box {
            var isOpen by remember { mutableStateOf(false) }
            IconButton({ isOpen = true }) { Icon(Icons.Outlined.MoreVert, stringResource(R.string.tasks_section_more, name), tint = colors.onSurfaceVariant) }
            DropdownMenu(isOpen, { isOpen = false }) { menu { isOpen = false } }
        }
    }
}
