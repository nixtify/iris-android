package com.anisync.android.presentation.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import app.iris.agent.NoModel
import app.iris.ui.AiModeChoice
import com.anisync.android.R
import com.anisync.android.presentation.settings.SettingsGroup
import com.anisync.android.presentation.settings.SettingsItem
import com.anisync.android.presentation.settings.SettingsSectionLabel
import com.anisync.android.presentation.settings.ai.AiProviderUiState
import com.anisync.android.presentation.settings.ai.AiProviderViewModel
import com.anisync.android.presentation.settings.ai.AiSheet
import com.anisync.android.presentation.settings.ai.AiSheets
import com.anisync.android.presentation.settings.ai.Note
import com.anisync.android.presentation.settings.ai.ProviderAccess
import com.anisync.android.presentation.settings.ai.ProviderModel
import com.anisync.android.presentation.settings.ai.providerName
import com.anisync.android.presentation.settings.ai.question
import org.stypox.dicio.iris.provider.CloudProviderId

/** The provider on the page: the user's own, and Venice as long as they picked none. */
internal val AiProviderUiState.offered: CloudProviderId get() = if (providerChosen || online) provider else CloudProviderId.VENICE

/** What has to be opened before "Continue" can go on; null: nothing. A key the provider refuses holds nobody up, the last page names it. */
internal fun AiProviderUiState.missing(): AiSheet? = when {
    online -> AiSheet.VENICE_MODELS.takeIf { provider == CloudProviderId.VENICE && veniceHasKey && defaultMissing }
    offered == CloudProviderId.VENICE && !veniceHasKey -> AiSheet.VENICE_KEY
    offered == CloudProviderId.OPENROUTER && !hasKey -> AiSheet.OPENROUTER_KEY
    else -> question(offered, this)
}

/** The online AI: who answers, the key, and after the user's yes the model and what it takes on. Nothing goes online before that yes. */
@Composable
internal fun AiPage(state: AiProviderUiState, viewModel: AiProviderViewModel, onNext: () -> Unit, onBack: () -> Unit, onOpenLumoSignIn: () -> Unit) {
    var sheet by rememberSaveable { mutableStateOf<AiSheet?>(null) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.resume() }
    StepScaffold(
        index = 1, title = stringResource(R.string.setup_ai_title), body = stringResource(R.string.setup_ai_body), onBack = onBack,
        primaryText = stringResource(R.string.onboarding_continue), onPrimary = { state.missing()?.let { sheet = it } ?: onNext() },
        other = OtherWay(stringResource(R.string.setup_ai_without)) { viewModel.turnOff(); onNext() },
    ) {
        val provider = state.offered
        SettingsGroup {
            SettingsItem(icon = Icons.Outlined.Cloud, title = stringResource(R.string.ai_provider), subtitle = providerName(provider), onClick = { sheet = AiSheet.PROVIDER })
            ProviderAccess(provider, state, viewModel, onOpenLumoSignIn, setup = true) { sheet = it }
            if (state.online) ProviderModel(provider, state, viewModel) { sheet = it }
        }
        if (!state.online) return@StepScaffold Note(stringResource(if (state.missing() == AiSheet.CONSENT) R.string.setup_ai_ask else R.string.setup_ai_nothing_sent))
        if (state.defaultMissing && provider == CloudProviderId.VENICE)
            Text(stringResource(R.string.setup_ai_no_default), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
        else if (state.noModel == NoModel.SETUP) Note(stringResource(R.string.ai_mode_waits))
        if (state.limit == null) Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
            SettingsSectionLabel(stringResource(R.string.ai_section_routing))
            SettingsGroup { AiModeChoice(state.mode, viewModel::setMode) }
        }
    }
    AiSheets(sheet, state, viewModel, suggested = state.offered, billed = true, onKeySaved = { if (!state.online) sheet = question(state.offered, state) }) { sheet = it }
}
