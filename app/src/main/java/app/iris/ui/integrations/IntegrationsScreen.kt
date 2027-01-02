package app.iris.ui.integrations

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.iris.integrations.KnownApp
import app.iris.integrations.ServerAddress
import app.iris.ui.persona.SmallPrint
import com.anisync.android.R
import com.anisync.android.presentation.settings.SettingsGroup
import com.anisync.android.presentation.settings.SettingsItem
import com.anisync.android.presentation.settings.SettingsScreenScaffold
import com.anisync.android.presentation.settings.SettingsSectionLabel
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** Settings › Integrations: the apps and services that Iris may use through their MCP server (docs/design/integrations.md). */
@Composable
fun IntegrationsScreen(onBackClick: () -> Unit, onOpen: (id: String) -> Unit, onGuide: (KnownApp) -> Unit, viewModel: IntegrationsViewModel, modifier: Modifier = Modifier) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var adding by rememberSaveable { mutableStateOf(false) }
    SettingsScreenScaffold(stringResource(R.string.integrations_title), onBackClick, modifier) {
        val servers = state.servers ?: return@SettingsScreenScaffold
        if (servers.isNotEmpty()) SettingsSectionLabel(stringResource(R.string.integrations_connected))
        SettingsGroup {
            servers.forEach { listed ->
                val it = listed.integration
                val local = it.url.toHttpUrlOrNull()?.let(ServerAddress::isLocal) == true
                SettingsItem(
                    it.name, { onOpen(it.id) }, subtitle = place(it) + "\n" + standing(listed, it.id in state.checking),
                    icon = if (local) Icons.Outlined.Smartphone else Icons.Outlined.Public,
                    trailingContent = { Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                )
            }
        }
        SettingsSectionLabel(stringResource(R.string.integrations_new))
        SettingsGroup {
            KnownApp.entries.filterNot(state::connected).forEach { app ->
                SettingsItem(app.label, { onGuide(app) }, subtitle = stringResource(knownAppAbout(app)), icon = knownAppIcon(app), trailingContent = { Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) })
            }
            SettingsItem(stringResource(R.string.integrations_add), { adding = true }, subtitle = stringResource(R.string.integrations_add_desc), icon = Icons.Outlined.Add)
        }
        SmallPrint(stringResource(R.string.integrations_small_print))
    }
    if (adding) ServerDialog(null, state.kept, viewModel, onDone = { adding = false; onOpen(it) }, onDismiss = { adding = false })
}
