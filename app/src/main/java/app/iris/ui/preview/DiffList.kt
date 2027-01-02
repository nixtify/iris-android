package app.iris.ui.preview

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.iris.draft.CoreDrafts
import app.iris.draft.DraftConflicts
import app.iris.draft.DraftDiff
import app.iris.draft.DraftRow
import app.iris.draft.DraftSource
import com.anisync.android.R

/** Tests read a draft from here instead of from the core. */
internal val LocalDraftSource = compositionLocalOf<DraftSource?> { null }

/** From this many changes on they are shown in groups, one for each folder or list, that open on a tap. */
internal const val GROUPS_FROM = 50

private sealed interface Read {
    data object Loading : Read
    data object Failed : Read
    data class Done(val diff: DraftDiff) : Read
}

/** The rows of a rebuild: what a yes would change, in the order of the tree (docs/DESIGN.md, section 7). */
@Composable
internal fun DraftContent(summary: DraftSummary, compact: Boolean) {
    val context = LocalContext.current
    val given = LocalDraftSource.current
    val source = remember(given, context) { given ?: CoreDrafts(context.applicationContext) }
    // a changed draft has another revision, and is read again
    val read by produceState<Read>(Read.Loading, source, summary.draft.id, summary.draft.revision) {
        value = source.diff(summary.draft.id)?.let(Read::Done) ?: Read.Failed
    }
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 8.dp).clip(RoundedCornerShape(20.dp)).background(colors.surfaceContainerHigh)
            .testTag("preview-content").verticalScroll(rememberScrollState()).padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        summary.conflicts?.let { Blocked(it) }
        CountChips(summary, compact)
        when (val now = read) {
            Read.Loading -> Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(12.dp))
                Text(stringResource(R.string.draft_loading), style = MaterialTheme.typography.bodyMedium)
            }
            Read.Failed -> Text(stringResource(R.string.draft_unreadable), Modifier.padding(8.dp), style = MaterialTheme.typography.bodyMedium)
            is Read.Done -> Rows(source, summary, now.diff, compact)
        }
    }
}

@Composable
private fun Rows(source: DraftSource, summary: DraftSummary, diff: DraftDiff, compact: Boolean) {
    if (diff.rows.size <= GROUPS_FROM) MovingRows(summary.draft.id, summary.draft.revision, diff.rows, compact) { row, moving -> DiffRow(source, summary.draft.id, row, compact, moving) }
    else {
        val top = stringResource(R.string.draft_top)
        // moved things are found under their new place, which is where they are after a yes
        diff.rows.groupBy { it.path.joinToString(" / ").ifEmpty { top } }.forEach { (folder, rows) -> Group(source, summary.draft.id, folder, rows, compact) }
    }
    val unchanged = diff.total.unchanged
    if (unchanged > 0) Text(
        stringResource(R.string.draft_unchanged, unchanged), Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (diff.done.isNotEmpty() || summary.done.isNotEmpty()) {
        Text(stringResource(R.string.draft_done_title), Modifier.padding(start = 8.dp, top = 8.dp).semantics { heading() }, style = MaterialTheme.typography.labelLarge)
        diff.done.forEach { DoneRow(it.title) }
        summary.done.forEach { DoneRow(it) }
    }
}

@Composable
private fun Group(source: DraftSource, draft: String, folder: String, rows: List<DraftRow>, compact: Boolean) {
    var open by rememberSaveable(draft, folder) { mutableStateOf(false) }
    val label = stringResource(if (open) R.string.draft_close_group else R.string.draft_open_group)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp)).clickable(onClickLabel = label) { open = !open }.padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(R.string.draft_group, folder, rows.size), Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleSmall)
        Icon(if (open) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null)
    }
    if (open) rows.forEach { DiffRow(source, draft, it, compact) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CountChips(summary: DraftSummary, compact: Boolean) {
    if (compact) {
        Text(summary.marked(summary.symbols), Modifier.padding(horizontal = 8.dp).clearAndSetSemantics { contentDescription = summary.inWords }, style = MaterialTheme.typography.titleSmall)
        return
    }
    val counts = summary.counts
    val chips = listOf(
        DiffLook.ADDED to (R.string.draft_count_added to counts.added), DiffLook.REMOVED to (R.string.draft_count_removed to counts.removed),
        DiffLook.CHANGED to (R.string.draft_count_changed to counts.changed), DiffLook.MOVED to (R.string.draft_count_moved to counts.moved),
        DiffLook.MERGED to (R.string.draft_count_merged to counts.merged),
    ).filter { it.second.second > 0 }
    FlowRow(Modifier.padding(horizontal = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        chips.forEach { (look, words) ->
            val (ground, text) = look.colors()
            Surface(shape = RoundedCornerShape(8.dp), color = ground, contentColor = text) {
                Text("${look.sign} ${stringResource(words.first, words.second)}", Modifier.padding(horizontal = 8.dp, vertical = 4.dp), style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

/** Why the last yes did not go through, above the rows. */
@Composable
private fun Blocked(conflicts: DraftConflicts) {
    val colors = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxWidth().testTag("draft-blocked"), shape = RoundedCornerShape(12.dp), color = colors.errorContainer, contentColor = colors.onErrorContainer) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.draft_blocked), style = MaterialTheme.typography.titleSmall)
            conflicts.rows.forEach { row ->
                val words = when (row.reason) {
                    "changed" -> R.string.draft_blocked_changed
                    "name_taken" -> R.string.draft_blocked_name
                    "missing" -> R.string.draft_blocked_missing
                    else -> R.string.draft_blocked_other
                }
                Text(stringResource(words, row.title), style = MaterialTheme.typography.bodyMedium)
            }
            if (conflicts.more > 0) Text(pluralStringResource(R.plurals.draft_blocked_more, conflicts.more, conflicts.more), style = MaterialTheme.typography.bodyMedium)
        }
    }
}
