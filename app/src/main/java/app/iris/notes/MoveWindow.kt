package app.iris.notes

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
import androidx.compose.material.icons.automirrored.outlined.StickyNote2
import androidx.compose.material.icons.outlined.Folder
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

/** All folders as a tree. A tap moves there at once, "Undo" takes it back; where nothing can go, the reason stands below the name. */
@Composable
internal fun MoveWindow(changes: NotesChanges, window: NotesWindow.Move) {
    val here = window.targets.indexOfFirst { it.isHere }
    // two lines above the present place, so that its neighbours are seen
    val list = rememberLazyListState((here - 2).coerceAtLeast(0))
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp).testTag("notes-window")) {
        SheetTitle(stringResource(R.string.notes_move_to))
        changes.trouble()?.let { Text(it, Modifier.padding(start = 8.dp, end = 8.dp, bottom = 12.dp).semantics { liveRegion = LiveRegionMode.Polite }, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
        LazyColumn(Modifier.fillMaxWidth().padding(bottom = 16.dp).testTag("targets"), list) {
            items(window.targets, key = { it.id.orEmpty() }) { target -> TargetRow(target, enabled = !changes.isBusy) { changes.move(window, target) } }
        }
    }
}

@Composable
private fun TargetRow(target: Target, enabled: Boolean, onClick: () -> Unit) {
    val open = !target.isHere && !target.isInside
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(enabled && open, role = Role.Button, onClick = onClick).heightIn(min = 52.dp)
            // deep folders keep room for their name; how deep they are below that, the ones above them tell
            .padding(start = 8.dp + 20.dp * target.depth.coerceAtMost(DEEPEST), end = 8.dp, top = 6.dp, bottom = 6.dp).alpha(if (open) 1f else .5f),
        Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
    ) {
        Icon(if (target.id == null) Icons.AutoMirrored.Outlined.StickyNote2 else Icons.Outlined.Folder, null, tint = quiet)
        Column(Modifier.weight(1f)) {
            Text(if (target.id == null) stringResource(R.string.local_notes) else target.name, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (!open) Text(stringResource(if (target.isInside) R.string.notes_target_inside else R.string.notes_target_here), color = quiet, style = MaterialTheme.typography.bodySmall)
        }
    }
}

private const val DEEPEST = 5
