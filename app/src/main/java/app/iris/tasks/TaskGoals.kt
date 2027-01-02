package app.iris.tasks

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.iris.ui.list.SheetTitle
import com.anisync.android.R
import com.anisync.android.presentation.components.orion.orionTonal

private class GoalLine(val spot: Spot, val name: String, val color: TaskColor?)

/** All lists with their sections. A tap moves there at once, "Undo" takes it back. */
@Composable
internal fun GoalWindow(changes: TaskChanges, window: TaskWindow.Move) {
    val lines = window.goals.flatMap { goal ->
        listOf(GoalLine(Spot(goal.list.id), goal.list.name, TaskColor.of(goal.list.color))) + goal.sections.map { (id, name) -> GoalLine(Spot(goal.list.id, id), name, null) }
    }
    // two lines above the present place, so that its neighbours are seen
    val list = rememberLazyListState((lines.indexOfFirst { it.spot == window.here } - 2).coerceAtLeast(0))
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).testTag("task-window")) {
        SheetTitle(stringResource(R.string.notes_move_to))
        changes.trouble()?.let { Text(it, Modifier.padding(start = 8.dp, end = 8.dp, bottom = 12.dp).semantics { liveRegion = LiveRegionMode.Polite }, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
        LazyColumn(Modifier.fillMaxWidth().padding(bottom = 16.dp).testTag("goals"), list) {
            items(lines, key = { it.spot.section ?: it.spot.list }) { line -> GoalRow(line, isHere = line.spot == window.here, enabled = !changes.isBusy) { changes.move(window, line.spot, line.name) } }
        }
    }
}

@Composable
private fun GoalRow(line: GoalLine, isHere: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(enabled && !isHere, role = Role.Button, onClick = onClick).heightIn(min = 52.dp)
            // the name of a section stands where that of its list does, a little further in
            .padding(start = if (line.color == null) 56.dp else 8.dp, end = 8.dp, top = 6.dp, bottom = 6.dp).alpha(if (isHere) .5f else 1f),
        Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
    ) {
        if (line.color != null) Icon(Icons.Outlined.Checklist, null, tint = orionTonal(line.color.accent).second)
        Column(Modifier.weight(1f)) {
            Text(line.name, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (isHere) Text(stringResource(R.string.notes_target_here), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
    }
}
