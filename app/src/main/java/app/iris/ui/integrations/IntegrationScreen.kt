package app.iris.ui.integrations

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.NetworkCheck
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.VpnKey
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.iris.integrations.KnownApp
import app.iris.integrations.Listed
import app.iris.integrations.TokenState
import app.iris.ui.persona.PersonaNotice
import app.iris.ui.persona.SmallPrint
import com.anisync.android.R
import com.anisync.android.presentation.settings.SettingsGroup
import com.anisync.android.presentation.settings.SettingsItem
import com.anisync.android.presentation.settings.SettingsScreenScaffold
import com.anisync.android.presentation.settings.SettingsSectionLabel
import com.anisync.android.presentation.settings.SwitchSettingsItem
import com.anisync.android.presentation.settings.components.IrisDialog
import com.anisync.android.presentation.settings.settingsLook

/** One integration: how it stands, what Iris may do with it, and how to change or remove it. */
@Composable
fun IntegrationScreen(id: String, onBackClick: () -> Unit, viewModel: IntegrationsViewModel, modifier: Modifier = Modifier) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var editing by rememberSaveable { mutableStateOf(false) }
    var removing by rememberSaveable { mutableStateOf(false) }
    val listed = state.server(id)
    // it was removed, here or from another window
    val gone = state.servers != null && listed == null
    LaunchedEffect(gone) { if (gone) onBackClick() }
    val act = viewModel::onAction
    SettingsScreenScaffold(listed?.integration?.name.orEmpty(), onBackClick, modifier, partOf = settingsLook("integrations"), description = listed?.let { place(it.integration) }) {
        if (listed == null) return@SettingsScreenScaffold
        val integration = listed.integration
        Notices(listed, state.noRoom[id].orEmpty().size) { editing = true }
        SettingsGroup {
            Connection(listed, id in state.checking) { act(IntegrationsAction.Check(id)) }
            SwitchSettingsItem(stringResource(R.string.integrations_use), integration.on, { act(IntegrationsAction.Switch(id, it)) }, subtitle = stringResource(R.string.integrations_use_desc), icon = Icons.Outlined.PowerSettingsNew)
            SettingsItem(stringResource(R.string.integrations_last_used), {}, subtitle = integration.usedAt?.let { ago(it) } ?: stringResource(R.string.integrations_never_used), icon = Icons.Outlined.Schedule, enabled = false)
        }
        ActionGroups(integration, state.noRoom[id].orEmpty()) { use, names -> act(IntegrationsAction.Decide(id, use, names)) }
        KnownApp.of(integration.app)?.takeIf { integration.tools.isNotEmpty() }?.let { SmallPrint(stringResource(R.string.integrations_known_first, it.label)) }
        SettingsSectionLabel(stringResource(R.string.integrations_manage))
        SettingsGroup {
            SettingsItem(stringResource(R.string.integrations_edit), { editing = true }, subtitle = integration.url, icon = Icons.Outlined.Edit)
            SettingsItem(stringResource(R.string.integrations_remove), { removing = true }, subtitle = stringResource(R.string.integrations_remove_desc), icon = Icons.Outlined.DeleteOutline)
        }
    }
    if (editing && listed != null) ServerDialog(listed, state.kept, viewModel, onDone = { editing = false }, onDismiss = { editing = false })
    if (removing && listed != null) IrisDialog(
        stringResource(R.string.integrations_remove_title, listed.integration.name), stringResource(R.string.integrations_remove_confirm), stringResource(android.R.string.cancel), confirmEnabled = true,
        onConfirm = { removing = false; act(IntegrationsAction.Remove(id)) }, onDismiss = { removing = false },
    ) { Text(stringResource(R.string.integrations_remove_text)) }
}

/** What needs the user, before everything else. */
@Composable
private fun Notices(listed: Listed, noRoom: Int, onEdit: () -> Unit) {
    if (listed.token == TokenState.LOST) PersonaNotice(Icons.Outlined.VpnKey, stringResource(R.string.integrations_token_lost), stringResource(R.string.integrations_token_enter), onEdit)
    if (noRoom > 0) PersonaNotice(Icons.Outlined.Info, pluralStringResource(R.plurals.integrations_no_room, noRoom, noRoom))
}

/** Whether the server answers; a tap asks it again. */
@Composable
private fun Connection(listed: Listed, checking: Boolean, onCheck: () -> Unit) {
    val it = listed.integration
    val fault = it.fault
    SettingsItem(
        title = stringResource(
            when {
                checking -> R.string.integrations_checking
                fault != null -> faultTitle(fault)
                it.checkedAt == null -> R.string.integrations_unchecked
                else -> R.string.integrations_works
            },
        ),
        subtitle = when {
            checking -> null
            fault != null -> stringResource(faultHelp(fault))
            else -> it.checkedAt?.let { at -> stringResource(R.string.integrations_checked_at, ago(at)) }
        },
        onClick = onCheck, enabled = !checking, icon = Icons.Outlined.NetworkCheck,
        trailingContent = { if (checking) CircularProgressIndicator(Modifier.size(24.dp)) else Icon(Icons.Outlined.Refresh, stringResource(R.string.integrations_check), tint = MaterialTheme.colorScheme.primary) },
    )
}
