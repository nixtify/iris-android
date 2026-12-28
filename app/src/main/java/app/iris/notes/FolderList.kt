package app.iris.notes

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.StickyNote2
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DragHandle
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.iris.core.CoreWorkspace.Access
import app.iris.ui.list.DayWords
import com.anisync.android.R
import com.anisync.android.presentation.components.orion.OrionEmptyState
import com.anisync.android.presentation.components.orion.OrionSwipeAction
import com.anisync.android.presentation.components.orion.OrionSwipeRow
import java.time.ZoneId
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

/** What can be done with a line. [onPlace] gets the neighbours it stands between after it was moved. */
internal class FolderTaps(val onOpen: (Line) -> Unit, val onSelect: (Line) -> Unit, val onDelete: (Line) -> Unit, val onPlace: (Line, before: String?, after: String?) -> Unit)

/**
 * The lines of a folder in their three groups. While [selected] is null, a line opens with a tap, starts a selection with a long press
 * and is deleted with a swipe to the left; in the order of the person's own hand it has a handle to drag it within its group.
 * A new [attempt] shows the folder as it is, whatever was dragged or swiped away before.
 */
@Composable
internal fun FolderList(folder: Folder, list: LazyListState, selected: Set<String>?, attempt: Int, days: DayWords, zone: ZoneId, taps: FolderTaps, top: Dp, modifier: Modifier = Modifier) {
    var groups by remember(folder, attempt) { mutableStateOf(folder.groups) }
    val reorder = rememberReorderableLazyListState(list) { from, to -> groups = groups.moved(from.key, to.key) }
    val isOpen = folder.access == Access.Full
    val byHand = isOpen && folder.sorting.by == NoteSort.Manual && selected == null
    fun place(line: Line) {
        val group = groups.first { line in it }
        if (group in folder.groups) return
        val at = group.indexOf(line)
        taps.onPlace(line, group.getOrNull(at - 1)?.id, group.getOrNull(at + 1)?.id)
    }
    // below the last line there is room for the button that lies over the list
    LazyColumn(modifier.fillMaxSize().testTag("folder-list"), list, PaddingValues(start = 16.dp, end = 16.dp, top = top + 12.dp, bottom = 104.dp)) {
        item(key = "rebuild") { app.iris.draft.RebuildHint(Modifier.padding(bottom = 8.dp)) }
        if (!isOpen) item(key = "access") { AccessNotice(folder.access, Modifier.padding(bottom = 8.dp)) }
        // a store that does not open is not an empty one
        if (groups.all { it.isEmpty() } && (isOpen || folder.access == Access.ReadOnly)) item(key = "empty") {
            if (folder.isTop) OrionEmptyState(Icons.AutoMirrored.Outlined.StickyNote2, stringResource(R.string.local_empty_notes), body = stringResource(R.string.local_hint_notes))
            else OrionEmptyState(Icons.Outlined.Folder, stringResource(R.string.notes_empty))
        }
        groups.filter { it.isNotEmpty() }.forEachIndexed { g, group ->
            if (g > 0) item(key = "gap$g") { Spacer(Modifier.height(10.dp)) }
            itemsIndexed(group, key = { _, line -> line.id }, contentType = { _, line -> line::class }) { i, line ->
                ReorderableItem(reorder, line.id, enabled = byHand) { dragged ->
                    val delete = stringResource(R.string.notes_delete)
                    val up = stringResource(R.string.sort_up)
                    val down = stringResource(R.string.sort_down)
                    fun step(by: Int): Boolean { groups = groups.moved(line.id, group[i + by].id); place(line); return true }
                    val spoken = buildList {
                        if (selected != null || !isOpen) return@buildList
                        if (byHand && i > 0) add(CustomAccessibilityAction(up) { step(-1) })
                        if (byHand && i < group.lastIndex) add(CustomAccessibilityAction(down) { step(1) })
                        add(CustomAccessibilityAction(delete) { taps.onDelete(line); true })
                    }
                    val lineTaps = LineTaps(selected?.contains(line.id), { taps.onOpen(line) }, { taps.onSelect(line) }.takeIf { isOpen }, spoken)
                    val handle: (@Composable () -> Unit)? = if (!byHand || group.size < 2) null else {
                        {
                            // TalkBack has "up" and "down" on the line itself
                            Box(Modifier.size(48.dp).draggableHandle(onDragStopped = { place(line) }).clearAndSetSemantics { testTag = "handle-${line.id}" }, Alignment.Center) {
                                Icon(Icons.Outlined.DragHandle, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    val row = @Composable {
                        when (line) {
                            is FolderLine -> FolderRow(line, i, group.size, lineTaps, handle)
                            is NoteLine -> NoteRow(line, folder.sorting.by, days, zone, i, group.size, lineTaps, handle)
                        }
                    }
                    Swiped(line, i, group.size, isOpen && selected == null, delete, { taps.onDelete(line) }, if (dragged) Modifier.shadow(6.dp, RoundedCornerShape(4.dp)) else Modifier, row)
                }
            }
        }
    }
}

/** A full folder springs back and waits for the answer to the question; everything else goes at once, "Undo" brings it back. */
@Composable
private fun Swiped(line: Line, i: Int, n: Int, enabled: Boolean, label: String, onDelete: () -> Unit, modifier: Modifier, row: @Composable () -> Unit) {
    // the gap to the next line stays outside of what a swipe uncovers
    val place = modifier.padding(bottom = 2.dp)
    if (!enabled) return Box(place) { row() }
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(if (i == 0) 20.dp else 4.dp, if (i == 0) 20.dp else 4.dp, if (i == n - 1) 20.dp else 4.dp, if (i == n - 1) 20.dp else 4.dp)
    val full = line is FolderLine && line.notes > 0
    OrionSwipeRow(shape, place, left = OrionSwipeAction(Icons.Outlined.Delete, label, colors.errorContainer, colors.onErrorContainer, removes = !full, onDelete), speaks = false, content = row)
}

/** The line with key [from] in the place of the one with key [to], when both are in one group. */
internal fun List<List<Line>>.moved(from: Any, to: Any): List<List<Line>> = map { group ->
    val a = group.indexOfFirst { it.id == from }
    val b = group.indexOfFirst { it.id == to }
    if (a < 0 || b < 0) group else group.toMutableList().apply { add(b, removeAt(a)) }
}
