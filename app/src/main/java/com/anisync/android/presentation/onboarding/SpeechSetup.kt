@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
package com.anisync.android.presentation.onboarding

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.iris.voice.SpeechChoice
import app.marmalade.stt.install.InstallState
import com.anisync.android.R
import com.anisync.android.presentation.components.orion.*
import com.anisync.android.presentation.settings.ai.ChoiceSheet
import com.anisync.android.presentation.settings.speech.SpeechRecognitionUiState
import java.util.Locale

@Composable
internal fun SetupChoice(title: String, detail: String?, icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean, index: Int, total: Int, onChoose: () -> Unit) {
    OrionGroupItem(index, total, selected = selected, onClick = onChoose,
        modifier = Modifier.orionReveal(index).testTag("setup-choice-$index")) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OrionMorphBlob(listOf(MaterialShapes.Circle, MaterialShapes.Cookie9Sided), if (selected) 1 else 0, 40.dp,
                MaterialTheme.colorScheme.primaryContainer) { Icon(icon, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer) }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                detail?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            if (selected) Icon(Icons.Outlined.CheckCircle, stringResource(R.string.setup_selected), Modifier.size(22.dp))
        }
    }
}

@Composable
internal fun RecognizerSetup(state: OnboardingUiState, models: SpeechRecognitionUiState, onChoose: (String?) -> Unit,
    onLanguage: (String) -> Unit, onDownload: (String) -> Unit, onCancel: (String) -> Unit, onModels: () -> Unit,
    onTest: () -> Unit, onMicrophone: () -> Unit) {
    val locale = LocalConfiguration.current.locales[0]
    val choices = listOf(Triple(SpeechChoice.INTERNAL, stringResource(R.string.speech_builtin), stringResource(R.string.setup_internal_detail)),
        Triple(null, stringResource(R.string.speech_services_default), stringResource(R.string.setup_system_detail))) +
        state.recognizers.map { Triple(it.id, it.label.substringBefore(" ("), it.packageName) }
    Column {
        choices.forEachIndexed { i, (id, title, detail) ->
            SetupChoice(title, detail, if (id == SpeechChoice.INTERNAL) Icons.Outlined.Memory else Icons.Outlined.Mic,
                if (id == SpeechChoice.INTERNAL) state.builtIn else !state.builtIn && state.recognizerId == id,
                i, choices.size) { onChoose(id) }
        }
    }
    if (state.builtIn) {
        var languages by remember { mutableStateOf(false) }
        val language = if (models.language.isBlank()) stringResource(R.string.speech_services_default) else Locale.forLanguageTag(models.language).getDisplayName(locale)
        SetupChoice(stringResource(R.string.speech_language), language, Icons.Outlined.Language, false, 0, 1) { languages = true }
        if (languages) ChoiceSheet(stringResource(R.string.speech_language), listOf("" to stringResource(R.string.speech_services_default)) +
            models.languageChoices.map { it to Locale.forLanguageTag(it).getDisplayName(locale) }, models.language, onLanguage, { languages = false })
        models.engines.firstOrNull { it.selected }?.let { row ->
            Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.orionReveal(2).animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec())) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(row.engine.displayName, style = MaterialTheme.typography.titleSmall)
                            Text("${row.engine.sizeBytes / 1_000_000} MB", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = onModels) { Icon(Icons.Outlined.Tune, stringResource(R.string.setup_models)) }
                    }
                    Text(stringResource(when (row.install) { InstallState.Installed -> R.string.speech_state_installed; is InstallState.Downloading -> R.string.speech_state_downloading; is InstallState.Failed, is InstallState.Corrupt -> R.string.speech_state_failed; else -> R.string.setup_model_needed }), style = MaterialTheme.typography.bodySmall)
                    if (row.downloading) {
                        val progress = row.install as? InstallState.Downloading
                        if (progress != null && progress.totalBytes > 0) LinearWavyProgressIndicator(
                            progress = { (progress.bytesDone.toFloat() / progress.totalBytes).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
                        else LinearWavyProgressIndicator(Modifier.fillMaxWidth())
                        FilledTonalIconButton(onClick = { onCancel(row.engine.id) }) { Icon(Icons.Outlined.Close, stringResource(R.string.local_cancel)) }
                    } else if (row.install !is InstallState.Installed) {
                        OrionCtaButton(stringResource(R.string.speech_download), { onDownload(row.engine.id) }, tonal = true, icon = Icons.Outlined.Download)
                    }
                }
            }
        }
    } else if (state.recognizers.isEmpty()) Text(stringResource(R.string.speech_services_none), style = MaterialTheme.typography.bodySmall)
    SetupTestRow(state.listenCheck, state.sample, state.listenAvailable && state.micGranted, onTest,
        if (state.micGranted) null else stringResource(R.string.onb_perm_mic), onMicrophone)
}

@Composable
internal fun SpeakerSetup(state: OnboardingUiState, onChoose: (String?) -> Unit, onSettings: () -> Unit, onTest: () -> Unit) {
    val choices = listOf(null to stringResource(R.string.speech_services_default)) + state.engines.map { it.id to it.label.substringBefore(" (") }
    Column {
        choices.forEachIndexed { i, (id, name) ->
            SetupChoice(name, if (id == null) stringResource(R.string.setup_tts_system) else id, Icons.Outlined.RecordVoiceOver,
                state.engineId == id, i, choices.size) { onChoose(id) }
        }
    }
    if (state.engines.isEmpty()) Text(stringResource(R.string.speech_services_none), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    SetupChoice(stringResource(R.string.voice_open_system), stringResource(R.string.setup_tts_settings), Icons.Outlined.Tune,
        false, 0, 1, onSettings)
    SetupTestRow(state.speakCheck, "", state.speakAvailable, onTest)
}

@Composable
private fun SetupTestRow(check: SetupCheck, sample: String, enabled: Boolean, onTest: () -> Unit,
    permission: String? = null, onPermission: () -> Unit = {}) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.testTag("setup-test")) {
        if (permission != null) OrionCtaButton(permission, onPermission, icon = Icons.Outlined.Mic, tonal = true)
        OrionCtaButton(stringResource(R.string.setup_test), onTest, enabled = enabled, loading = check == SetupCheck.RUNNING,
            icon = Icons.Outlined.PlayArrow, tonal = true)
        if (check != SetupCheck.IDLE) Text(stringResource(when(check) {
            SetupCheck.RUNNING -> R.string.setup_testing; SetupCheck.SUCCESS -> R.string.setup_test_ok; else -> R.string.setup_test_failed
        }), style = MaterialTheme.typography.bodySmall, color = if (check == SetupCheck.FAILED) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
        if (sample.isNotBlank()) Text(sample, style = MaterialTheme.typography.bodyMedium)
    }
}
