package app.iris.ui.usage

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.iris.usage.LastRequest
import app.iris.usage.Part
import com.anisync.android.R
import com.anisync.android.presentation.settings.components.SettingsSheet

/** What the last request took, and an estimate of what it was made of, the largest part first. */
@Composable
internal fun LastRequestSheet(last: LastRequest, onDismiss: () -> Unit) = SettingsSheet(stringResource(R.string.usage_last), onDismiss, Modifier.testTag("usage-last")) {
    Column(Modifier.padding(horizontal = 24.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val unknown = stringResource(R.string.usage_cost_unknown)
        @Composable fun Value(name: String, value: String) = Column(Modifier.semantics(mergeDescendants = true) {}) { NameAndValue(name, value) }
        Column(Modifier.semantics(mergeDescendants = true) {}) { NameAndValue(stringResource(R.string.usage_cost), cost(last.sums)); listPrice(last.sums)?.let { Quiet(it) } }
        Value(stringResource(R.string.usage_model), modelName(last.source))
        Value(stringResource(R.string.usage_sent), last.spent.input?.let { number(it) } ?: unknown)
        last.spent.cached?.takeIf { it > 0 }?.let { Value(stringResource(R.string.usage_cached), number(it)) }
        Value(stringResource(R.string.usage_received), last.spent.output?.let { number(it) } ?: unknown)
        Value(stringResource(R.string.usage_rounds), number(last.spent.rounds.toLong()))
        if (last.sums.noTokens > 0 && last.sums.tokens > 0 || last.sums.noCost > 0 && last.sums.cost != null) Quiet(stringResource(R.string.usage_last_partly))
        if (last.spent.parts.isNotEmpty()) {
            Text(stringResource(R.string.usage_parts), Modifier.padding(top = 12.dp).semantics { heading() }, style = MaterialTheme.typography.titleMedium)
            last.spent.parts.entries.sortedByDescending { it.value }.forEach { (part, size) -> Value(name(part), stringResource(R.string.usage_about, number(size))) }
            Quiet(stringResource(R.string.usage_parts_note))
        }
    }
}

@Composable
private fun name(part: Part): String = stringResource(when (part) {
    Part.CHARACTER -> R.string.usage_part_character
    Part.GUIDANCE -> R.string.usage_part_guidance
    Part.MEMORY -> R.string.usage_part_memory
    Part.HISTORY -> R.string.usage_part_history
    Part.TOOLS -> R.string.usage_part_tools
    Part.RESULTS -> R.string.usage_part_results
    Part.OTHER -> R.string.usage_part_other
})
