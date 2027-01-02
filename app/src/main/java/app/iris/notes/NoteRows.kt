package app.iris.notes

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.iris.ui.list.DayWords
import app.iris.ui.list.MarkedText
import com.anisync.android.R
import com.anisync.android.presentation.components.orion.OrionAccent
import com.anisync.android.presentation.components.orion.OrionGroupItem
import com.anisync.android.presentation.components.orion.OrionTonalIcon
import com.anisync.android.presentation.components.orion.orionTonal
import java.time.ZoneId

/** The hue of the notes, for their header and their folders. */
internal val NotesAccent = OrionAccent.Purple

/** What a tap and a long press on a line do. [selected] is null while nothing is being selected; then a tap opens. Without [onSelect] nothing can be. TalkBack offers [spoken] too. */
internal class LineTaps(val selected: Boolean?, val onOpen: () -> Unit, val onSelect: (() -> Unit)?, val spoken: List<CustomAccessibilityAction> = emptyList())

@Composable
internal fun notesCount(count: Int) = if (count == 0) stringResource(R.string.notes_none) else pluralStringResource(R.plurals.notes_count, count, count)

/** A folder: name, how many notes are in it and below it. [handle] stands at its end when it can be dragged. */
@Composable
internal fun FolderRow(folder: FolderLine, i: Int, n: Int, taps: LineTaps, handle: (@Composable () -> Unit)? = null) = LineRow(folder.id, i, n, taps) { quiet ->
    val (container, content) = orionTonal(NotesAccent)
    OrionTonalIcon(Icons.Outlined.Folder, container = container, content = content)
    Column(Modifier.weight(1f)) {
        Text(folder.name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(notesCount(folder.notes), color = quiet, style = MaterialTheme.typography.bodySmall)
    }
    if (taps.selected == null) { handle?.invoke() ?: Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, Modifier.size(24.dp), tint = quiet) }
}

/** A note: title, first line, then the day it is sorted by and its tags. */
@Composable
internal fun NoteRow(note: NoteLine, sort: NoteSort, days: DayWords, zone: ZoneId, i: Int, n: Int, taps: LineTaps, handle: (@Composable () -> Unit)? = null) = LineRow(note.id, i, n, taps) { quiet ->
    Column(Modifier.weight(1f)) {
        Text(note.name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (note.preview.isNotEmpty()) Text(note.preview, color = quiet, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(dayOf(note, sort, days, zone), color = quiet, style = MaterialTheme.typography.bodySmall)
            note.tags.forEach { Small(Icons.AutoMirrored.Outlined.Label, stringResource(R.string.notes_tag), it, quiet) }
        }
    }
    if (note.pinned) Icon(Icons.Outlined.PushPin, stringResource(R.string.notes_pinned), Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
    if (taps.selected == null) handle?.invoke()
}

/** The day a note was made when it is sorted by that, else the day of its last change. Today with the time. */
private fun dayOf(note: NoteLine, sort: NoteSort, days: DayWords, zone: ZoneId): String {
    val at = (if (sort == NoteSort.Created) note.created else note.modified).atZone(zone)
    return days.sayPast(at.toLocalDate(), at.toLocalTime())
}

/** A note that was found: title and place with the words marked, and the folder it lies in. */
@Composable
internal fun NoteHitRow(hit: NoteHit, i: Int, n: Int, onOpen: () -> Unit) = LineRow(hit.id, i, n, LineTaps(null, onOpen, null)) { quiet ->
    Column(Modifier.weight(1f)) {
        MarkedText(hit.title, MaterialTheme.typography.titleMedium, MaterialTheme.colorScheme.onSurface)
        if (hit.found.isNotEmpty()) MarkedText(hit.found, MaterialTheme.typography.bodyMedium, quiet)
        val top = stringResource(R.string.local_notes)
        Small(Icons.Outlined.Folder, stringResource(R.string.notes_in_folder), hit.folder.joinToString(" › ").ifEmpty { top }, quiet)
    }
}

/** A small symbol with a word behind it. [means] is what TalkBack says for the symbol. */
@Composable
internal fun Small(icon: ImageVector, means: String, text: String, color: Color) = Row(verticalAlignment = Alignment.CenterVertically) {
    Icon(icon, means, Modifier.padding(end = 4.dp).size(16.dp), tint = color)
    Text(text, color = color, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/** What all lines share: the surface of a group, the tick while selecting, and what taps do. [content] gets the colour of its quieter text. */
@Composable
private fun LineRow(id: String, i: Int, n: Int, taps: LineTaps, content: @Composable RowScope.(Color) -> Unit) {
    val selected = taps.selected == true
    val colors = MaterialTheme.colorScheme
    val state = taps.selected?.let { stringResource(if (it) R.string.select_on else R.string.select_off) }
    val select = stringResource(R.string.select_start)
    OrionGroupItem(i, n, selected = selected, gap = 0.dp) {
        Row(
            Modifier.fillMaxWidth().combinedClickable(
                onClickLabel = if (taps.selected != null) select else null, onLongClickLabel = select.takeIf { taps.onSelect != null },
                onLongClick = taps.onSelect, onClick = taps.onSelect.takeIf { taps.selected != null } ?: taps.onOpen,
            ).semantics(mergeDescendants = true) { state?.let { stateDescription = it }; if (taps.spoken.isNotEmpty()) customActions = taps.spoken }.testTag("entry-$id").heightIn(min = 60.dp).padding(horizontal = 16.dp, vertical = 10.dp),
            Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
        ) {
            if (taps.selected != null) Checkbox(selected, onCheckedChange = null)
            content(if (selected) colors.onSecondaryContainer else colors.onSurfaceVariant)
        }
    }
}
