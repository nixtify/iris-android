@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.anisync.android.presentation.onboarding

import android.Manifest
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.iris.voice.SpeechService
import com.anisync.android.R
import com.anisync.android.presentation.components.orion.OrionCtaButton
import com.anisync.android.presentation.settings.SettingsGroup
import com.anisync.android.presentation.settings.SettingsItem
import com.anisync.android.presentation.settings.SettingsSectionLabel
import com.anisync.android.presentation.settings.ai.ChoiceSheet

/** Listening and speaking: the microphone, which service does it, and a try of each. */
@Composable
internal fun SpeechPage(state: OnboardingUiState, viewModel: OnboardingViewModel) {
    val microphone = rememberPermissionAsk(Manifest.permission.RECORD_AUDIO)
    PermissionCard(Icons.Outlined.Mic, stringResource(R.string.onb_perm_mic), stringResource(R.string.onb_perm_mic_desc), microphone.granted, refused = microphone.refused, onAllow = microphone.ask)
    RecognizerSetup(state, microphone.granted, viewModel::chooseRecognizer, viewModel::testInput)
    val context = LocalContext.current
    val phrase = stringResource(R.string.setup_test_phrase)
    SpeakerSetup(state, viewModel::chooseEngine, onSettings = {
        viewModel.resetOutputCheck()
        context.open(Intent("com.android.settings.TTS_SETTINGS")) || context.open(Intent(Settings.ACTION_SETTINGS))
    }, onTest = { viewModel.testOutput(phrase) })
}

@Composable
internal fun RecognizerSetup(state: OnboardingUiState, microphone: Boolean, onChoose: (String?) -> Unit, onTest: () -> Unit) = Part {
    SettingsSectionLabel(stringResource(R.string.setup_listen))
    SettingsGroup { ServiceItem(Icons.Outlined.Mic, stringResource(R.string.onb_done_listen), state.recognizers, state.recognizerId, onChoose) }
    if (state.recognizers.isEmpty()) Hint(R.string.speech_services_none)
    TryRow(state.listenCheck, stringResource(R.string.setup_try_listen), enabled = state.listenAvailable && microphone, onTest, state.sample)
}

@Composable
internal fun SpeakerSetup(state: OnboardingUiState, onChoose: (String?) -> Unit, onSettings: () -> Unit, onTest: () -> Unit) = Part {
    SettingsSectionLabel(stringResource(R.string.setup_speak))
    SettingsGroup {
        ServiceItem(Icons.Outlined.RecordVoiceOver, stringResource(R.string.onb_done_speak), state.engines, state.engineId, onChoose)
        SettingsItem(stringResource(R.string.voice_open_system), onSettings, icon = Icons.Outlined.Tune, subtitle = stringResource(R.string.setup_tts_settings))
    }
    if (state.engines.isEmpty()) Hint(R.string.speech_services_none)
    TryRow(state.speakCheck, stringResource(R.string.setup_try_speak), enabled = state.speakAvailable, onTest)
}

@Composable
private fun Part(content: @Composable () -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }

@Composable
private fun Hint(text: Int) = Text(stringResource(text), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

/** The service in use; a tap shows the others. */
@Composable
private fun ServiceItem(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, services: List<SpeechService>, chosen: String?, onChoose: (String?) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    val choices = listOf("" to stringResource(R.string.speech_services_default)) + services.map { it.id to it.label.substringBefore(" (") }
    // a service that was removed since is named by its id: it stays chosen until the user takes another one
    SettingsItem(title, { open = true }, icon = icon, subtitle = choices.firstOrNull { it.first == chosen.orEmpty() }?.second ?: chosen)
    if (open) ChoiceSheet(title, choices, chosen.orEmpty(), { id -> onChoose(id.ifEmpty { null }) }) { open = false }
}

@Composable
private fun TryRow(check: SetupCheck, label: String, enabled: Boolean, onTry: () -> Unit, heard: String = "") {
    OrionCtaButton(label, onTry, enabled = enabled, loading = check == SetupCheck.RUNNING, icon = Icons.Outlined.PlayArrow, tonal = true)
    if (check == SetupCheck.IDLE) return
    val result = when (check) {
        SetupCheck.RUNNING -> stringResource(R.string.setup_testing)
        SetupCheck.SUCCESS -> if (heard.isBlank()) stringResource(R.string.setup_test_ok) else stringResource(R.string.setup_heard, heard)
        else -> stringResource(R.string.setup_test_failed)
    }
    Text(result, Modifier.testTag("setup-result").semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodyMedium,
        color = if (check == SetupCheck.FAILED) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
}
