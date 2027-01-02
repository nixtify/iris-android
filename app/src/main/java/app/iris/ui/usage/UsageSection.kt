package app.iris.ui.usage

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DataUsage
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.iris.usage.Period
import app.iris.usage.Source
import app.iris.usage.Sums
import app.iris.usage.UsageMeter
import app.iris.usage.UsageOverview
import app.iris.usage.Use
import com.anisync.android.R
import com.anisync.android.presentation.settings.SettingsBlock
import com.anisync.android.presentation.settings.SettingsGroup
import com.anisync.android.presentation.settings.SettingsItem
import com.anisync.android.presentation.settings.SettingsSectionLabel
import com.anisync.android.presentation.settings.ai.Note
import com.anisync.android.presentation.settings.ai.providerName
import com.anisync.android.presentation.settings.components.IrisDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What the online AIs took: today, in the last 30 days and for the last request. With the online AI off ([on]) only while there is something to see or delete. */
@Composable
internal fun UsageSection(on: Boolean) {
    val context = LocalContext.current
    val changes by UsageMeter.changes.collectAsStateWithLifecycle()
    // back on the page it may be another day
    var visits by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { visits++ }
    var usage by remember { mutableStateOf<UsageOverview?>(null) }
    LaunchedEffect(changes, visits) { usage = withContext(Dispatchers.IO) { UsageMeter.overview(context) } }
    val scope = rememberCoroutineScope()
    usage?.let { if (on || !it.empty) UsageGroup(it) { scope.launch(Dispatchers.IO) { UsageMeter.clear(context) } } }
}

@Composable
internal fun UsageGroup(usage: UsageOverview, onDelete: () -> Unit) {
    var details by rememberSaveable { mutableStateOf(false) }
    var asks by rememberSaveable { mutableStateOf(false) }
    SettingsSectionLabel(stringResource(R.string.usage_title))
    SettingsGroup(Modifier.testTag("usage")) {
        if (usage.empty) SettingsBlock(contentPadding = PaddingValues(16.dp)) { Text(stringResource(R.string.usage_empty), style = MaterialTheme.typography.bodyLarge) }
        else {
            PeriodBlock(stringResource(R.string.usage_today), usage.today)
            PeriodBlock(stringResource(R.string.usage_month), usage.month)
            usage.last?.let { last ->
                SettingsItem(icon = Icons.Outlined.DataUsage, title = stringResource(R.string.usage_last), onClick = { details = true },
                    subtitle = listOf(tokens(last.sums), if (last.sums.cost == null) stringResource(R.string.usage_last_no_cost) else cost(last.sums)).joinToString(" · "))
            }
            SettingsItem(icon = Icons.Outlined.Delete, title = stringResource(R.string.usage_delete), onClick = { asks = true })
        }
    }
    Note(stringResource(R.string.usage_note))
    usage.last?.takeIf { details }?.let { LastRequestSheet(it) { details = false } }
    if (asks) IrisDialog(
        title = stringResource(R.string.usage_delete_title), confirmLabel = stringResource(R.string.usage_delete_confirm), cancelLabel = stringResource(android.R.string.cancel),
        confirmEnabled = true, onConfirm = { asks = false; details = false; onDelete() }, onDismiss = { asks = false },
    ) { Text(stringResource(R.string.usage_delete_message)) }
}

/** The sums of some days; below them those of each source, when there are several. */
@Composable
private fun PeriodBlock(title: String, period: Period) = SettingsBlock(contentPadding = PaddingValues(16.dp)) {
    val total = period.total
    Entry {
        NameAndValue(title, if (total.requests == 0) null else cost(total), MaterialTheme.typography.titleMedium)
        if (total.requests == 0) Quiet(stringResource(R.string.usage_none)) else { Counted(total); Missing(total) }
    }
    if (period.lines.size > 1) period.lines.forEach { (source, sums) ->
        Entry {
            NameAndValue(name(source.use), cost(sums), MaterialTheme.typography.bodyLarge)
            Quiet(modelName(source))
            Counted(sums)
        }
    }
}

/** What TalkBack reads in one go. */
@Composable
private fun Entry(content: @Composable () -> Unit) = Column(Modifier.semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(2.dp)) { content() }

@Composable
private fun Counted(sums: Sums) = Quiet(listOfNotNull(counted(R.plurals.usage_requests, sums.requests), tokens(sums), listPrice(sums)).joinToString(" · "))

@Composable
private fun Missing(sums: Sums) {
    // where nothing is known, the sum says so itself
    val tokens = if (sums.tokens > 0) sums.noTokens else 0
    val cost = if (sums.cost != null) sums.noCost else 0
    val missing = if (tokens == cost) listOf(R.plurals.usage_no_numbers to tokens) else listOf(R.plurals.usage_no_tokens to tokens, R.plurals.usage_no_cost to cost)
    missing.filter { it.second > 0 }.forEach { (words, requests) -> Quiet(counted(words, requests)) }
}

@Composable
private fun name(use: Use): String = stringResource(when (use) { Use.ASSISTANT -> R.string.usage_assistant; Use.RESEARCH -> R.string.usage_research; Use.TIDYING -> R.string.usage_tidying })

/** The model's id, or the provider where it names none. */
@Composable
internal fun modelName(source: Source): String = source.model.ifBlank { providerName(source.provider) }
