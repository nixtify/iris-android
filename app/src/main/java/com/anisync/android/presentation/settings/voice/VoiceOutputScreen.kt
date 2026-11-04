package com.anisync.android.presentation.settings.voice

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.marmalade.tts.install.InstallState
import app.marmalade.tts.install.QualityGrade
import app.marmalade.tts.install.SpeedTier
import com.anisync.android.R
import com.anisync.android.presentation.settings.SettingsGroup
import com.anisync.android.presentation.settings.SettingsItem
import com.anisync.android.presentation.settings.SettingsScreenScaffold
import com.anisync.android.presentation.settings.SettingsSectionLabel
import java.util.Locale

/**
 * Voice output: which voice engines are installed and which voice Iris speaks with. One page for
 * install, remove, choose and listen. The engines, voices and their ratings are Marmalade TTS's.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoiceOutputScreen(
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: VoiceOutputViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var openEngine by rememberSaveable { mutableStateOf<String?>(null) }

    SettingsScreenScaffold(
        title = stringResource(R.string.voice_title),
        onBackClick = onBackClick,
        modifier = modifier,
    ) {
        SettingsSectionLabel(stringResource(R.string.voice_section_voices))
        if (state.voices.isEmpty()) {
            SettingsGroup {
                SettingsItem(
                    icon = Icons.Outlined.RecordVoiceOver,
                    title = stringResource(R.string.voice_none_title),
                    subtitle = stringResource(R.string.voice_none_desc),
                    onClick = {},
                    enabled = false,
                )
            }
        } else {
            val sampleEn = stringResource(R.string.voice_sample_en)
            val sampleDe = stringResource(R.string.voice_sample_de)
            SettingsGroup {
                state.voices.forEach { voice ->
                    val isDe = voice.languageCode.startsWith("de", true)
                    SettingsItem(
                        icon = Icons.Outlined.RecordVoiceOver,
                        title = voice.spokenName,
                        subtitle = Locale.forLanguageTag(voice.languageCode).getDisplayName(Locale.getDefault()),
                        onClick = { viewModel.select(voice.id) },
                        trailingContent = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = { viewModel.preview(voice, if (isDe) sampleDe else sampleEn) }) {
                                    Icon(
                                        if (state.previewingVoiceId == voice.id) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                                        contentDescription = stringResource(R.string.voice_preview),
                                    )
                                }
                                if (voice.id == state.selectedVoiceId) {
                                    Icon(Icons.Filled.CheckCircle, stringResource(R.string.voice_selected), tint = MaterialTheme.colorScheme.primary)
                                }
                            }
                        },
                    )
                }
            }
        }

        SettingsSectionLabel(stringResource(R.string.voice_section_engines))
        SettingsGroup {
            state.engines.forEach { row ->
                SettingsItem(
                    icon = Icons.Outlined.Speed,
                    title = row.engine.displayName,
                    subtitle = engineSubtitle(row),
                    onClick = { openEngine = row.engine.name },
                    trailingContent = { EngineStatus(row) },
                )
            }
        }
    }

    val open = state.engines.firstOrNull { it.engine.name == openEngine }
    if (open != null) {
        ModalBottomSheet(onDismissRequest = { openEngine = null }, sheetState = rememberModalBottomSheetState()) {
            EngineSheet(
                row = open,
                onDownload = { viewModel.download(open.engine.name) },
                onCancel = { viewModel.cancelDownload(open.engine.name) },
                onRemove = { viewModel.remove(open.engine.name); openEngine = null },
                onDiscard = { viewModel.discard(open.engine.name) },
            )
        }
    }
}

@Composable
private fun EngineStatus(row: VoiceEngineRow) {
    val s = row.install
    when {
        s is InstallState.Installed -> Icon(Icons.Filled.CheckCircle, stringResource(R.string.speech_state_installed), tint = MaterialTheme.colorScheme.primary)
        row.downloading && s is InstallState.Downloading && s.totalBytes > 0 ->
            Text("${100L * s.bytesFetched / s.totalBytes} %", style = MaterialTheme.typography.labelLarge)
        s is InstallState.Extracting -> Text("…", style = MaterialTheme.typography.labelLarge)
        row.downloading -> Text("…", style = MaterialTheme.typography.labelLarge)
        else -> Icon(Icons.Outlined.CloudDownload, stringResource(R.string.speech_download), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun engineSubtitle(row: VoiceEngineRow): String {
    val e = row.engine
    val parts = mutableListOf<String>()
    if (e.isRecommended) parts += stringResource(R.string.speech_recommended)
    parts += sizeText(e.downloadSizeBytes)
    parts += qualityText(e.quality)
    parts += when (row.install) {
        is InstallState.Installed -> stringResource(R.string.speech_state_installed)
        is InstallState.Downloading -> stringResource(R.string.speech_state_downloading)
        is InstallState.Extracting -> stringResource(R.string.voice_state_extracting)
        is InstallState.Outdated -> stringResource(R.string.voice_state_outdated)
        is InstallState.Failed -> stringResource(R.string.speech_state_failed)
        is InstallState.Corrupt -> stringResource(R.string.speech_state_corrupt)
        InstallState.NotInstalled -> stringResource(R.string.speech_state_not_installed)
    }
    return parts.joinToString(" · ")
}

@Composable
private fun EngineSheet(
    row: VoiceEngineRow,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    onRemove: () -> Unit,
    onDiscard: () -> Unit,
) {
    val e = row.engine
    val s = row.install
    Column(
        modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp).fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(e.displayName, style = MaterialTheme.typography.headlineSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AssistChip(onClick = {}, label = { Text(sizeText(e.downloadSizeBytes)) })
            AssistChip(onClick = {}, label = { Text(qualityText(e.quality)) })
            AssistChip(onClick = {}, label = { Text(speedText(e.speedTier)) })
        }
        if (e.isRecommended) {
            Text(stringResource(R.string.speech_recommended), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
        }
        Text(
            stringResource(R.string.speech_languages, e.languageCodes.joinToString(", ") {
                Locale.forLanguageTag(it).getDisplayLanguage(Locale.getDefault())
            }),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(e.licenseNotice, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

        if (s is InstallState.Downloading) {
            LinearProgressIndicator(
                progress = { if (s.totalBytes > 0) s.bytesFetched.toFloat() / s.totalBytes else 0f },
                modifier = Modifier.fillMaxWidth(),
            )
            Text("${sizeText(s.bytesFetched)} / ${sizeText(s.totalBytes)}", style = MaterialTheme.typography.labelMedium)
        }
        if (s is InstallState.Failed) Text(s.reason, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            when {
                row.downloading -> OutlinedButton(onClick = onCancel) { Text(stringResource(R.string.speech_cancel)) }
                s is InstallState.Installed -> OutlinedButton(onClick = onRemove) { Text(stringResource(R.string.speech_remove)) }
                else -> {
                    Button(onClick = onDownload) {
                        Text(stringResource(if (s is InstallState.Failed && s.partialDownloadBytes > 0) R.string.speech_resume else R.string.speech_download))
                    }
                    if (s is InstallState.Failed && s.partialDownloadBytes > 0) {
                        OutlinedButton(onClick = onDiscard) { Text(stringResource(R.string.speech_discard)) }
                    }
                }
            }
        }
        Text(
            stringResource(R.string.voice_download_note),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.size(16.dp))
    }
}

@Composable
private fun qualityText(q: QualityGrade): String = stringResource(
    when (q) {
        QualityGrade.EXCELLENT -> R.string.voice_quality_excellent
        QualityGrade.GOOD -> R.string.voice_quality_good
        QualityGrade.BASIC -> R.string.voice_quality_basic
        else -> R.string.voice_quality_experimental
    }
)

@Composable
private fun speedText(t: SpeedTier): String = stringResource(
    when (t) {
        SpeedTier.FASTEST -> R.string.voice_speed_fastest
        SpeedTier.FAST -> R.string.voice_speed_fast
        SpeedTier.MODERATE -> R.string.voice_speed_moderate
        SpeedTier.HEAVY -> R.string.voice_speed_heavy
    }
)

private fun sizeText(bytes: Long): String = when {
    bytes >= 1_000_000_000L -> String.format(Locale.US, "%.1f GB", bytes / 1e9)
    else -> "${(bytes / 1_000_000L).coerceAtLeast(1)} MB"
}
