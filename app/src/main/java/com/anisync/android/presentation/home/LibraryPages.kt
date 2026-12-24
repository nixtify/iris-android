@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.anisync.android.presentation.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.AlarmOff
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.ListItemShapes
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.toShape
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.iris.core.CoreWorkspace.Access
import app.iris.local.EntryKind
import app.iris.local.LocalEntry
import app.iris.local.LocalFormat
import app.iris.notes.Note
import app.iris.notes.NotesTab
import app.iris.notes.noteRows
import app.iris.skills.ClockFormat
import app.iris.ui.library.LibraryGap
import app.iris.ui.library.QuickTimers
import app.iris.ui.library.atStart
import com.anisync.android.R
import com.anisync.android.presentation.components.orion.OrionEmptyState
import com.anisync.android.presentation.components.orion.OrionSectionTitle
import com.anisync.android.presentation.components.orion.OrionSwipeAction
import com.anisync.android.presentation.components.orion.OrionSwipeRow
import com.anisync.android.presentation.components.orion.OrionTonalIcon
import com.anisync.android.presentation.components.orion.orionReveal
import com.anisync.android.presentation.components.orion.orionTonal
import com.anisync.android.presentation.home.cards.TimerPanel
import com.anisync.android.presentation.home.cards.entryIcon

/** One tab: its entries in segmented groups, a notice on top when something keeps reminders from arriving, or the empty state. [topPadding] is what the header and the tabs cover. */
@Composable
internal fun LibraryPage(kind: EntryKind, model: LibraryModel, notes: NotesTab, state: LazyListState, topPadding: Dp, notice: PlanNotice?, onEdit: (LocalEntry) -> Unit, onNote: (Note) -> Unit) {
    val entries = model.of(kind)
    val loaded = if (kind == EntryKind.NOTE) notes.access != null else model.loaded
    // Notes that cannot be read are not no notes.
    val isEmpty = if (kind == EntryKind.NOTE) notes.notes.isEmpty() && notes.access.let { it == Access.Full || it == Access.ReadOnly } else entries.isEmpty()
    // The rows rise into place on a page that opens at its start; one that is found where it was left is simply there.
    val entrance = remember { state.atStart }
    LazyColumn(
        state = state,
        modifier = Modifier.fillMaxSize().testTag(if (loaded) "library-content-ready" else "library-content-loading"),
        // The bottom keeps the last entry clear of the add button.
        contentPadding = PaddingValues(start = 16.dp, top = topPadding + LibraryGap - ListItemDefaults.SegmentedGap, end = 16.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
    ) {
        // The list holds on to its first line. This one is empty and always there, so what comes up below it, like the notice, is in
        // sight and not above the edge.
        item(key = "start") {}
        if (notice != null) item(key = "notice") { NoticeRow(notice, Modifier.animateItem().padding(bottom = 8.dp)) }
        when (kind) {
            EntryKind.REMINDER -> {
                val (open, done) = entries.partition { it.pending }
                // The next one leads the page in large type; the rest follow as a group.
                val upcoming = open.sortedBy { it.dueAt }
                upcoming.firstOrNull()?.let { next -> item(key = "next:${next.id}") { NextReminder(next, Modifier.animateItem().padding(bottom = 8.dp)) { onEdit(next) } } }
                group(upcoming.drop(1), model, onEdit, entrance)
                if (done.isNotEmpty()) item(key = "done") { OrionSectionTitle(stringResource(R.string.local_done), Modifier.animateItem()) }
                group(done.sortedByDescending { it.dueAt }, model, onEdit, entrance)
            }
            EntryKind.LIST_ITEM -> entries.groupBy { it.collection }.forEach { (name, items) ->
                item(key = "list:$name") {
                    val open = items.count { it.pending }
                    OrionSectionTitle(name, Modifier.animateItem().testTag("list-$name"), subtitle = pluralStringResource(R.plurals.library_entry_count, open, open)) {
                        if (open < items.size) IconButton(onClick = { model.clearDone(name) }) { Icon(Icons.Outlined.DeleteSweep, stringResource(R.string.local_clear_done)) }
                    }
                }
                group(items.sortedBy { !it.pending }, model, onEdit, entrance)
            }
            EntryKind.NOTE -> noteRows(notes, entrance, onNote)
            EntryKind.TIMER -> {
                item(key = "quick") { QuickTimers(Modifier.animateItem(), onStart = model::startTimer) }
                items(entries.sortedBy { !it.pending }, key = { it.id }) { entry ->
                    Surface(
                        shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.animateItem().padding(top = 6.dp).fillMaxWidth().testTag("timer-${entry.id}"),
                    ) { TimerPanel(entry, showTitle = !entry.title.equals("Timer", true), modifier = Modifier.padding(20.dp)) }
                }
            }
        }
        if (loaded && isEmpty) item(key = "empty") {
            OrionEmptyState(
                entryIcon(kind),
                stringResource(when (kind) { EntryKind.REMINDER -> R.string.local_empty_reminders; EntryKind.TIMER -> R.string.local_empty_timers; EntryKind.NOTE -> R.string.local_empty_notes; EntryKind.LIST_ITEM -> R.string.local_empty_lists }),
                Modifier.animateItem(),
                body = stringResource(when (kind) { EntryKind.REMINDER -> R.string.local_hint_reminders; EntryKind.TIMER -> R.string.local_hint_timers; EntryKind.NOTE -> R.string.local_hint_notes; EntryKind.LIST_ITEM -> R.string.local_hint_lists }),
            )
        }
    }
}

/** Entries that belong together: the first and the last row carry the group's round corners. */
private fun LazyListScope.group(entries: List<LocalEntry>, model: LibraryModel, onEdit: (LocalEntry) -> Unit, entrance: Boolean) {
    itemsIndexed(entries, key = { _, entry -> "${entry.id}:${model.generation}" }) { index, entry ->
        EntryRow(entry, ListItemDefaults.segmentedShapes(index, entries.size), model, onEdit, Modifier.animateItem().orionReveal(index, entrance))
    }
}

/** One reminder or list entry. A tap opens the editor, the tick box of a list entry ticks it, a swipe to the left deletes. */
@Composable
private fun EntryRow(entry: LocalEntry, shapes: ListItemShapes, model: LibraryModel, onEdit: (LocalEntry) -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val done = !entry.pending
    val delete = OrionSwipeAction(Icons.Outlined.DeleteOutline, stringResource(R.string.local_delete), colors.errorContainer, colors.onErrorContainer, removes = true) { model.delete(entry) }
    val detail = if (entry.kind == EntryKind.REMINDER) reminderDetail(entry) else ""
    OrionSwipeRow(shapes.shape, modifier, left = delete) {
        SegmentedListItem(
            onClick = { onEdit(entry) },
            shapes = shapes,
            modifier = Modifier.testTag("entry-${entry.id}"),
            colors = ListItemDefaults.segmentedColors(containerColor = colors.surfaceContainer),
            verticalAlignment = Alignment.CenterVertically,
            leadingContent = when (entry.kind) {
                EntryKind.LIST_ITEM -> { { Checkbox(checked = done, onCheckedChange = { model.toggle(entry) }) } }
                EntryKind.REMINDER -> { {
                    val cookie = MaterialShapes.Cookie9Sided.toShape()
                    if (done) OrionTonalIcon(entryIcon(entry.kind), container = colors.surfaceContainerHighest, content = colors.onSurfaceVariant, shape = cookie)
                    else OrionTonalIcon(entryIcon(entry.kind), shape = cookie)
                } }
                else -> null
            },
            supportingContent = if (detail.isEmpty()) null else { {
                Text(detail, maxLines = 2, overflow = TextOverflow.Ellipsis)
            } },
        ) {
            Text(
                entry.title,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
                color = if (done) colors.onSurfaceVariant else colors.onSurface,
                textDecoration = if (done && entry.kind == EntryKind.LIST_ITEM) TextDecoration.LineThrough else null,
            )
        }
    }
}

/** "morgen, 06:30 · Mo., Mi., Fr.": when a reminder is due and how often it comes back. */
@Composable
private fun reminderDetail(entry: LocalEntry): String {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    return listOfNotNull(
        entry.dueAt?.let { LocalFormat.whenLabel(it, entry.zone, locale, timeFormatter = ClockFormat.formatter(context, locale)) },
        LocalFormat.repeatLabel(entry.repeat, locale.language == "de").takeIf { it.isNotEmpty() },
    ).joinToString(" · ")
}

/** The reminder that is due next, as the page's centrepiece. A tap opens it. */
@Composable
private fun NextReminder(entry: LocalEntry, modifier: Modifier = Modifier, onOpen: () -> Unit) {
    // The page's own accent, so the card belongs to the hero above it.
    val tone = orionTonal(heroLook(EntryKind.REMINDER).first)
    Surface(
        onClick = onOpen, shape = MaterialTheme.shapes.extraLarge,
        color = tone.first, contentColor = tone.second,
        modifier = modifier.fillMaxWidth().testTag("reminder-next"),
    ) {
        Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(reminderDetail(entry), style = MaterialTheme.typography.labelLargeEmphasized)
                Text(entry.title, style = MaterialTheme.typography.headlineSmallEmphasized, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
            Box(Modifier.size(56.dp).background(tone.second, MaterialShapes.SoftBurst.toShape()), contentAlignment = Alignment.Center) {
                Icon(entryIcon(EntryKind.REMINDER), null, tint = tone.first)
            }
        }
    }
}

@Composable
private fun NoticeRow(notice: PlanNotice, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val content = if (notice.urgent) colors.onErrorContainer else colors.onSurface
    SegmentedListItem(
        onClick = notice.fix,
        shapes = ListItemDefaults.segmentedShapes(0, 1),
        modifier = modifier.testTag("library-notice"),
        colors = ListItemDefaults.segmentedColors(containerColor = if (notice.urgent) colors.errorContainer else colors.surfaceContainerHigh),
        verticalAlignment = Alignment.CenterVertically,
        leadingContent = { Icon(if (notice.urgent) Icons.Outlined.NotificationsOff else Icons.Outlined.AlarmOff, null, tint = content) },
        trailingContent = { Icon(Icons.AutoMirrored.Outlined.ArrowForward, null, tint = content) },
        supportingContent = { Text(stringResource(notice.text), color = content) },
    ) { Text(stringResource(notice.title), style = MaterialTheme.typography.titleMedium, color = content) }
}
