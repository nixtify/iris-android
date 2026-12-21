@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
package com.anisync.android.presentation.onboarding

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.iris.voice.SpeechChoice
import com.anisync.android.R
import com.anisync.android.presentation.components.orion.*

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
internal fun RecognizerSetup(state: OnboardingUiState, onChoose: (String?) -> Unit, onTest: () -> Unit, onMicrophone: () -> Unit) {
    val choices = listOf(Triple(null, stringResource(R.string.speech_services_default), stringResource(R.string.setup_system_detail))) +
        state.recognizers.map { Triple(it.id, it.label.substringBefore(" ("), it.packageName) }
    Column {
        choices.forEachIndexed { i, (id, title, detail) ->
            SetupChoice(title, detail, Icons.Outlined.Mic, state.recognizerId == id, i, choices.size) { onChoose(id) }
        }
    }
    if (state.recognizers.isEmpty()) Text(stringResource(R.string.speech_services_none), style = MaterialTheme.typography.bodySmall)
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
