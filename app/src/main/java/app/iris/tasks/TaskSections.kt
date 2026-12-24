package app.iris.tasks

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.unit.dp
import com.anisync.android.R

/** The lines of a list. A line that moves, such as one that is done, glides to its new place. */
fun LazyListScope.taskLines(lines: List<TaskLine>, words: TaskWords, actions: TaskActions) {
    items(lines, key = { it.key }, contentType = { it::class }) { line ->
        when (line) {
            is TaskLine.Item -> TaskRow(line, words, actions, Modifier.animateItem())
            is TaskLine.Section -> SectionHead(line.name, words.counts(line.open, empty = line.empty), line.unfolded, Modifier.animateItem().testTag("section-${line.id}")) { actions.onSection(line.id) }
            is TaskLine.Done -> SectionHead(stringResource(R.string.tasks_done), line.count.toString(), line.unfolded, Modifier.animateItem().testTag("section-done"), actions.onDone)
        }
    }
}

/** The head of a section. All of it folds and unfolds the section. */
@Composable
private fun SectionHead(name: String, count: String, unfolded: Boolean, modifier: Modifier, onToggle: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier.fillMaxWidth().padding(top = 6.dp).clip(RoundedCornerShape(20.dp)).clickable(onClick = onToggle)
            .semantics {
                heading()
                if (unfolded) collapse { onToggle(); true } else expand { onToggle(); true }
            }
            .heightIn(min = 48.dp).padding(start = 4.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FlowRow(Modifier.weight(1f), itemVerticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(name, style = MaterialTheme.typography.titleMediumEmphasized.copy(hyphens = Hyphens.Auto))
            Text(count, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
        }
        Icon(if (unfolded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null, tint = colors.onSurfaceVariant)
    }
}
