package app.iris.ui.integrations

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import app.iris.integrations.Integration
import app.iris.integrations.IntegrationTool
import app.iris.integrations.Use
import app.iris.ui.persona.SmallPrint
import com.anisync.android.R
import com.anisync.android.presentation.settings.RadioSettingsItem
import com.anisync.android.presentation.settings.SettingsGroup
import com.anisync.android.presentation.settings.SettingsSectionLabel
import com.anisync.android.presentation.settings.SplitToggleSettingsItem
import com.anisync.android.presentation.settings.SwitchSettingsItem
import com.anisync.android.presentation.settings.components.SettingsSheet

/** The actions of a server, sorted by what it says about them. It is the server's word, so nothing is allowed because of it. */
private enum class Kind(val title: Int) {
    READS(R.string.integrations_reads), CHANGES(R.string.integrations_changes), DELETES(R.string.integrations_deletes), UNKNOWN(R.string.integrations_unknown);

    companion object {
        fun of(tool: IntegrationTool) = when {
            tool.destructive == true -> DELETES
            tool.readOnly == true -> READS
            tool.readOnly == false -> CHANGES
            else -> UNKNOWN
        }
    }
}

@Composable
internal fun ActionGroups(integration: Integration, noRoom: Set<String>, onDecide: (Use, Set<String>) -> Unit) {
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    val groups = integration.tools.groupBy(Kind::of).toSortedMap()
    groups.forEach { (kind, tools) ->
        val names = tools.map { it.name }.toSet()
        GroupHead(stringResource(kind.title), anyOn = tools.any { it.use != Use.OFF }) { on ->
            // what is on already keeps what the user decided about it
            if (on) onDecide(Use.ASK, tools.filter { it.use == Use.OFF }.map { it.name }.toSet()) else onDecide(Use.OFF, names)
        }
        SettingsGroup {
            if (kind == Kind.READS) {
                val on = tools.filter { it.use != Use.OFF }
                SwitchSettingsItem(
                    stringResource(R.string.integrations_read_free), on.isNotEmpty() && on.all { it.use == Use.FREE },
                    { free -> onDecide(if (free) Use.FREE else Use.ASK, on.map { it.name }.toSet()) },
                    subtitle = stringResource(R.string.integrations_read_free_desc), enabled = on.isNotEmpty(),
                )
            }
            tools.forEach { tool -> ActionRow(tool, tool.name in noRoom, { open = tool.name }) { onDecide(if (it) Use.ASK else Use.OFF, setOf(tool.name)) } }
        }
    }
    if (groups.isNotEmpty()) SmallPrint(stringResource(R.string.integrations_word_of_server, integration.name))
    integration.tools.firstOrNull { it.name == open }?.let { tool -> ActionSheet(tool, { onDecide(it, setOf(tool.name)); open = null }) { open = null } }
}

@Composable
private fun GroupHead(title: String, anyOn: Boolean, onAll: (Boolean) -> Unit) = Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
    SettingsSectionLabel(title, Modifier.weight(1f))
    TextButton({ onAll(!anyOn) }) { Text(stringResource(if (anyOn) R.string.integrations_all_off else R.string.integrations_all_on)) }
}

@Composable
private fun ActionRow(tool: IntegrationTool, noRoom: Boolean, onOpen: () -> Unit, onSwitch: (Boolean) -> Unit) = SplitToggleSettingsItem(
    title = tool.label.take(MOST_LABEL), subtitle = if (noRoom && tool.use != Use.OFF) stringResource(R.string.integrations_use_no_room) else useWord(tool),
    checked = tool.use != Use.OFF, onCheckedChange = onSwitch, onClick = onOpen,
)

/** One action: all that the server says about it, and the three ways to treat it. */
@Composable
private fun ActionSheet(tool: IntegrationTool, onDecide: (Use) -> Unit, onDismiss: () -> Unit) = SettingsSheet(tool.label.take(MOST_LABEL), onDismiss) {
    tool.description?.takeIf { it.isNotBlank() }?.let { Text(it, Modifier.padding(horizontal = 24.dp, vertical = 4.dp), style = MaterialTheme.typography.bodyMedium) }
    // the title is the server's to choose; the name is what is really called
    Text(tool.name, Modifier.padding(horizontal = 24.dp, vertical = 8.dp), style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant)
    SettingsGroup(Modifier.padding(horizontal = 16.dp).selectableGroup()) {
        RadioSettingsItem(stringResource(R.string.integrations_use_ask), tool.use == Use.ASK, { onDecide(Use.ASK) }, subtitle = stringResource(R.string.integrations_ask_desc))
        RadioSettingsItem(
            stringResource(R.string.integrations_use_free), tool.use == Use.FREE, { onDecide(Use.FREE) }, enabled = tool.mayGoFree,
            subtitle = stringResource(if (tool.mayGoFree) R.string.integrations_free_desc else R.string.integrations_free_never),
        )
        RadioSettingsItem(stringResource(R.string.integrations_use_off), tool.use == Use.OFF, { onDecide(Use.OFF) }, subtitle = stringResource(R.string.integrations_off_desc))
    }
}

/** A server may send a whole text as a title. */
private const val MOST_LABEL = 60
