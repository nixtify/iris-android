package app.iris.draft

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.unit.dp
import app.iris.ui.ChatMeasures
import com.anisync.android.R
import kotlinx.coroutines.launch

/** The notice about a decided draft. It stays in the conversation; when the way back is gone, it says why and turns grey. */
@Composable
internal fun RebuiltLine(notice: RebuildNotice) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = MaterialTheme.colorScheme
    val kept = notice as? RebuildNotice.Kept
    val gone = kept != null && !kept.canUndo
    val words = when (notice) {
        is RebuildNotice.TakenBack -> stringResource(R.string.draft_also_taken_back, named(notice.titles))
        is RebuildNotice.Kept -> if (notice.state == RebuildNotice.Kept.State.UNDONE) stringResource(R.string.draft_undone) else stringResource(R.string.draft_kept)
    }
    val why = kept?.refused?.let {
        when (it) {
            "changed_since" -> stringResource(R.string.draft_undo_changed)
            "gone" -> stringResource(R.string.draft_undo_gone)
            "draft_open" -> stringResource(R.string.draft_undo_open)
            else -> stringResource(R.string.draft_undo_failed)
        }
    }
    Surface(
        Modifier.widthIn(max = ChatMeasures.MaxWidth).testTag("rebuilt"), shape = RoundedCornerShape(16.dp),
        color = if (gone) colors.surfaceContainerLow else colors.surfaceContainer, contentColor = colors.onSurfaceVariant,
    ) {
        Column(Modifier.padding(end = 4.dp)) {
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(start = 16.dp, end = 12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Icon(if (kept?.state == RebuildNotice.Kept.State.UNDONE) Icons.AutoMirrored.Outlined.Undo else Icons.Outlined.TaskAlt, null, Modifier.size(20.dp))
                Column(Modifier.weight(1f).padding(vertical = 8.dp).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
                    Text(words, style = MaterialTheme.typography.bodyMedium.copy(hyphens = Hyphens.Auto))
                    why?.let { Text(it, style = MaterialTheme.typography.labelMedium.copy(hyphens = Hyphens.Auto)) }
                }
            }
            // below the words: large type on a narrow phone leaves no room beside them
            if (kept != null && kept.canUndo && kept.state != RebuildNotice.Kept.State.UNDONE) TextButton(
                { scope.launch { kept.undo(context) } }, Modifier.align(Alignment.End), enabled = kept.state == RebuildNotice.Kept.State.OFFERED,
            ) { Text(stringResource(R.string.local_undo)) }
        }
    }
}

/** The first few by name, the rest as a number. */
@Composable
private fun named(titles: List<String>): String {
    val more = titles.size - NAMED
    val first = titles.take(NAMED).joinToString(", ")
    return if (more <= 0) first else "$first ${pluralStringResource(R.plurals.draft_blocked_more, more, more)}"
}

private const val NAMED = 3
