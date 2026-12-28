package app.iris.tasks

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.EventBusy
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.KeyboardDoubleArrowUp
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.anisync.android.R
import com.anisync.android.presentation.components.orion.OrionAccent
import com.anisync.android.presentation.components.orion.OrionSwipeAction
import com.anisync.android.presentation.components.orion.OrionSwipeRow
import com.anisync.android.presentation.components.orion.orionTonal

/** What a person can do with the lines of a list. */
class TaskActions(
    val onTick: (TaskItem) -> Unit, val onOpen: (TaskItem) -> Unit, val onDelete: (TaskItem) -> Unit, val onSubtasks: (TaskItem) -> Unit,
    val onSection: (String) -> Unit, val onDone: () -> Unit, val onSelect: (TaskItem) -> Unit = {}, val onMoveTo: (TaskItem) -> Unit = {},
)

/** What a line is besides its item. [selected] is null while nothing is being selected. [isFixed]: it can only be read. [steps] move it up and down for TalkBack, [handle] is for the finger. */
class TaskRowState(val selected: Boolean? = null, val isFixed: Boolean = false, val steps: List<CustomAccessibilityAction> = emptyList(), val handle: (@Composable () -> Unit)? = null)

/** How far the levels below a task move in. From the third level on they stay where they are, so a narrow screen keeps room for the title. */
private val Indent = 32.dp
private const val DEEPEST = 2

/**
 * An item of a list. It shows only what is set: a bare one is a tick box and a title. The box ticks, the rest of the line opens it, a long
 * press selects it, and a swipe to the left deletes it. TalkBack reads the line as one sentence, offers what else can be done with it as
 * actions of the line, and has the box as a second stop. While the person selects, the box says what is selected.
 */
@Composable
fun TaskRow(line: TaskLine.Item, words: TaskWords, actions: TaskActions, modifier: Modifier = Modifier, state: TaskRowState = TaskRowState()) {
    val item = line.item
    val colors = MaterialTheme.colorScheme
    val shape = ListItemDefaults.segmentedShapes(line.index, line.count).shape
    val delete = OrionSwipeAction(Icons.Outlined.DeleteOutline, stringResource(R.string.local_delete), colors.errorContainer, colors.onErrorContainer, removes = true) { actions.onDelete(item) }
    val sentence = words.sentence(line)
    val title = words.title(item)
    val toggle = stringResource(toggleLabel(line))
    val move = stringResource(R.string.tasks_move_to)
    val select = stringResource(R.string.select_start)
    val isSelecting = state.selected != null
    val chosen = state.selected?.let { stringResource(if (it) R.string.select_on else R.string.select_off) }
    val offers = buildList {
        if (!isSelecting && !state.isFixed) {
            addAll(state.steps)
            add(CustomAccessibilityAction(move) { actions.onMoveTo(item); true })
            add(CustomAccessibilityAction(delete.label) { actions.onDelete(item); true })
        }
        if (line.below > 0) add(CustomAccessibilityAction(toggle) { actions.onSubtasks(item); true })
    }
    // Large type on a narrow phone: the count of subtasks goes below the title instead of taking its room.
    val roomy = LocalConfiguration.current.screenWidthDp >= 360 * LocalDensity.current.fontScale
    OrionSwipeRow(shape, modifier, left = delete.takeIf { !isSelecting && !state.isFixed }, speaks = false) {
        Surface(shape = shape, color = if (state.selected == true) colors.secondaryContainer else colors.surfaceContainer) {
            Row(
                Modifier.fillMaxWidth().combinedClickable(
                    enabled = !state.isFixed, onClickLabel = select.takeIf { isSelecting }, onLongClickLabel = select, onLongClick = { actions.onSelect(item) },
                    onClick = { if (isSelecting) actions.onSelect(item) else actions.onOpen(item) },
                ).semantics { contentDescription = sentence; customActions = offers; if (chosen != null) stateDescription = chosen }.testTag("task-${item.id}")
                    .heightIn(min = 52.dp).padding(start = 4.dp + Indent * item.depth.coerceAtMost(DEEPEST), end = if (state.handle == null) 8.dp else 0.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (isSelecting) Checkbox(state.selected == true, onCheckedChange = null, Modifier.size(48.dp).clearAndSetSemantics {})
                else Checkbox(item.done, onCheckedChange = { actions.onTick(item) }, enabled = !state.isFixed, modifier = Modifier.size(48.dp).semantics { contentDescription = title }.testTag("tick-${item.id}"))
                Column(Modifier.weight(1f).padding(vertical = 12.dp)) {
                    // The sentence of the line says all of this.
                    Column(Modifier.clearAndSetSemantics {}) {
                        Text(
                            title, style = MaterialTheme.typography.bodyLarge.copy(hyphens = Hyphens.Auto), color = if (item.done) colors.onSurfaceVariant else colors.onSurface,
                            textDecoration = if (item.done) TextDecoration.LineThrough else null,
                        )
                        Details(item, words)
                    }
                    if (line.below > 0 && !roomy) Subtasks(line, words, below = true) { actions.onSubtasks(item) }
                }
                if (line.below > 0 && roomy) Subtasks(line, words) { actions.onSubtasks(item) }
                state.handle?.invoke()
            }
        }
    }
}

/** The second line, always in this order. It wraps instead of being cut. What is done keeps it, so that nothing jumps when the box is ticked. */
@Composable
private fun Details(item: TaskItem, words: TaskWords) {
    val colors = MaterialTheme.colorScheme
    val due = words.due(item)
    val priority = words.priority(item.priority)
    if (item.remark.isBlank() && due == null && priority == null && item.tags.isEmpty() && !item.rings) return
    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), itemVerticalAlignment = Alignment.CenterVertically) {
        if (item.remark.isNotBlank()) Detail(null, item.remark)
        if (due != null) {
            val icon = when { item.overdue -> Icons.Outlined.EventBusy; item.rings -> Icons.Outlined.NotificationsActive; else -> Icons.Outlined.Event }
            Detail(icon, due, if (item.overdue) colors.error else colors.onSurfaceVariant, if (item.overdue) colors.error else colors.onSurfaceVariant)
        }
        // where the sign of the day does not say it already
        if (item.rings && (due == null || item.overdue)) Icon(Icons.Outlined.NotificationsActive, null, Modifier.size(16.dp), tint = colors.onSurfaceVariant)
        prioritySign(item.priority)?.let { (icon, accent) -> Detail(icon, priority.orEmpty(), sign = orionTonal(accent).second) }
        item.tags.forEach { Detail(Icons.AutoMirrored.Outlined.Label, it) }
    }
}

/** The sign of a priority and its colour. None is red: that means overdue. */
internal fun prioritySign(priority: TaskPriority): Pair<ImageVector, Color>? = when (priority) {
    TaskPriority.NONE -> null
    TaskPriority.LOW -> Icons.Outlined.KeyboardArrowDown to OrionAccent.Blue
    TaskPriority.MEDIUM -> Icons.Outlined.KeyboardArrowUp to OrionAccent.Yellow
    TaskPriority.HIGH -> Icons.Outlined.KeyboardDoubleArrowUp to OrionAccent.Orange
}

@Composable
internal fun Detail(icon: ImageVector?, text: String, color: Color = MaterialTheme.colorScheme.onSurfaceVariant, sign: Color = color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        if (icon != null) Icon(icon, null, Modifier.size(16.dp), tint = sign)
        Text(text, style = MaterialTheme.typography.bodySmall, color = color)
    }
}

private fun toggleLabel(line: TaskLine.Item) = if (line.unfolded) R.string.tasks_subtasks_hide else R.string.tasks_subtasks_show

/** "1 von 3": how many subtasks are done, with a sign when one that is folded away is overdue. A tap shows or hides them. [below] the title it begins where the title does. */
@Composable
private fun Subtasks(line: TaskLine.Item, words: TaskWords, below: Boolean = false, onToggle: () -> Unit) {
    val said = listOfNotNull(words.subtasks(line), words.overdue(line.hidden).takeIf { line.hidden > 0 }, stringResource(toggleLabel(line))).joinToString(", ")
    TextButton(
        onClick = onToggle, contentPadding = if (below) PaddingValues(end = 12.dp) else ButtonDefaults.TextButtonContentPadding,
        modifier = Modifier.semantics { contentDescription = said }.testTag("subtasks-${line.item.id}"),
    ) {
        if (line.hidden > 0) Icon(Icons.Outlined.EventBusy, null, Modifier.padding(end = 4.dp).size(16.dp), tint = MaterialTheme.colorScheme.error)
        Text(words.subtasks(line))
        Icon(if (line.unfolded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null, Modifier.padding(start = 4.dp).size(18.dp))
    }
}
