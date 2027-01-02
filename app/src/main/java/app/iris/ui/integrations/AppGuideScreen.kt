package app.iris.ui.integrations

import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.iris.integrations.CheckFault
import app.iris.integrations.Kept
import app.iris.integrations.KnownApp
import app.iris.integrations.ServerAddress
import app.iris.integrations.TokenState
import app.iris.ui.persona.PersonaNotice
import com.anisync.android.R
import com.anisync.android.presentation.components.orion.OrionCtaButton
import com.anisync.android.presentation.settings.SettingsBlock
import com.anisync.android.presentation.settings.SettingsGroup
import com.anisync.android.presentation.settings.SettingsItem
import com.anisync.android.presentation.settings.SettingsScreenScaffold
import com.anisync.android.presentation.settings.SettingsSectionLabel
import com.anisync.android.presentation.settings.components.IrisTextField
import com.anisync.android.presentation.settings.settingsLook
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

@StringRes internal fun knownAppAbout(app: KnownApp): Int = when (app) { KnownApp.METROLIST -> R.string.integrations_metrolist_desc }
internal fun knownAppIcon(app: KnownApp): ImageVector = when (app) { KnownApp.METROLIST -> Icons.Outlined.MusicNote }

/**
 * Sets up an app Iris knows: what to do over there, then the token, then [onDone] once its server answered. Leaving for the other app and
 * coming back keeps what was typed, and so does a wrong port: the other app shows its token only once.
 */
@Composable
fun AppGuideScreen(app: KnownApp, onBackClick: () -> Unit, onDone: (id: String) -> Unit, viewModel: IntegrationsViewModel, modifier: Modifier = Modifier) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var port by rememberSaveable { mutableStateOf(state.known(app, app.port)?.integration?.url?.toHttpUrlOrNull()?.port?.toString() ?: app.port.toString()) }
    /** The user sent the form off here; what an earlier check said is not about it. */
    var sent by rememberSaveable { mutableStateOf(false) }
    val number = port.toIntOrNull()?.takeIf { it in 1..65535 }
    val listed = state.known(app, number ?: app.port)
    val known = listed?.integration
    val checking = known != null && known.id in state.checking
    // another port may be another app: the kept token does not go there
    val stays = listed?.token == TokenState.KEPT && number != null && ServerAddress.sameServer(listed.integration.url, app.address(number))
    fun touched() { sent = false; viewModel.onAction(IntegrationsAction.FormTouched) }
    fun leave() { viewModel.token = ""; touched(); onBackClick() }
    BackHandler(onBack = ::leave)
    LaunchedEffect(sent, known, checking, state.kept) {
        if (sent && state.kept is Kept.Done && known?.checkedAt != null && known.fault == null && !checking) { viewModel.token = ""; touched(); onDone(known.id) }
    }
    SettingsScreenScaffold(
        app.label, ::leave, modifier, partOf = settingsLook("integrations"), description = stringResource(R.string.integrations_guide_desc, app.label),
        bottom = {
            ConnectBar(enabled = number != null && !checking && (viewModel.token.isNotBlank() || stays), checking) {
                sent = true
                viewModel.onAction(if (known == null) IntegrationsAction.Add(app.label, app.address(number!!), app) else IntegrationsAction.Edit(known.id, known.name, app.address(number!!), app))
            }
        },
    ) {
        Steps(app, context)
        SettingsSectionLabel(stringResource(R.string.integrations_guide_here))
        SettingsGroup {
            SettingsBlock {
                IrisTextField(viewModel.token, { viewModel.token = it; touched() }, stringResource(R.string.integrations_token), secret = true, paste = true, isError = state.kept == Kept.BadToken)
                IrisTextField(port, { port = it.filter(Char::isDigit).take(5); touched() }, stringResource(R.string.integrations_guide_port), isError = number == null, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                val fault = when {
                    number == null -> R.string.integrations_guide_bad_port
                    keptFault(state.kept) != null -> keptFault(state.kept)
                    !sent || checking || state.kept == null -> null
                    known?.fault == CheckFault.UNREACHABLE -> R.string.integrations_guide_closed
                    else -> known?.fault?.let(::faultHelp)
                }
                Text(
                    if (fault != null) stringResource(fault, app.label) else stringResource(if (stays && viewModel.token.isBlank()) R.string.integrations_token_stays else R.string.integrations_guide_paste) + " " + stringResource(R.string.integrations_guide_port_desc, app.label, app.port),
                    Modifier.padding(horizontal = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
                    style = MaterialTheme.typography.bodySmall, color = if (fault != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** What to do in the other app, in its own words. */
@Composable
private fun Steps(app: KnownApp, context: Context) {
    val browser = LocalUriHandler.current
    // it may be installed while this page waits behind another one
    var looked by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { looked++ }
    val start = remember(looked) { launch(context, app) }
    if (start == null) PersonaNotice(Icons.Outlined.Info, stringResource(R.string.integrations_guide_missing, app.label), stringResource(R.string.integrations_guide_get)) { runCatching { browser.openUri(app.home) } }
    SettingsSectionLabel(stringResource(R.string.integrations_guide_there, app.label))
    SettingsGroup {
        SettingsItem(stringResource(R.string.integrations_guide_open, app.label), { start?.let(context::startActivity) }, subtitle = stringResource(R.string.integrations_guide_open_desc), icon = Icons.AutoMirrored.Outlined.OpenInNew, enabled = start != null)
        listOf(
            R.string.integrations_guide_switch to R.string.integrations_guide_switch_desc,
            R.string.integrations_guide_mcp to R.string.integrations_guide_mcp_desc,
            R.string.integrations_guide_client to R.string.integrations_guide_client_desc,
        ).forEachIndexed { at, (title, text) -> Step(at + 1, stringResource(title), stringResource(text)) }
    }
}

/** Something to do elsewhere: it looks like a row, but there is nothing to tap. */
@Composable
private fun Step(number: Int, title: String, text: String) = Surface(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surfaceContainer, shape = RoundedCornerShape(4.dp)) {
    Row(Modifier.semantics(mergeDescendants = true) {}.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        val said = stringResource(R.string.integrations_guide_step, number)
        Box(Modifier.padding(end = 14.dp).size(40.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape).clearAndSetSemantics { contentDescription = said }, Alignment.Center) {
            Text(number.toString(), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ConnectBar(enabled: Boolean, checking: Boolean, onConnect: () -> Unit) =
    Surface(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surfaceContainerLow, shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp), shadowElevation = 3.dp) {
        Box(Modifier.navigationBarsPadding().padding(16.dp)) {
            OrionCtaButton(stringResource(if (checking) R.string.integrations_checking else R.string.integrations_connect), onConnect, enabled = enabled, loading = checking)
        }
    }

private fun launch(context: Context, app: KnownApp): Intent? = app.packages.firstNotNullOfOrNull(context.packageManager::getLaunchIntentForPackage)
