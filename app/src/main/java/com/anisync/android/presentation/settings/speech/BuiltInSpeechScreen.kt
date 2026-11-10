package com.anisync.android.presentation.settings.speech

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.marmalade.stt.install.InstallState
import app.marmalade.stt.speech.EndOfDictation
import com.anisync.android.R
import com.anisync.android.presentation.settings.SettingsGroup
import com.anisync.android.presentation.settings.SettingsItem
import com.anisync.android.presentation.settings.SettingsScreenScaffold
import com.anisync.android.presentation.settings.SettingsSectionLabel
import com.anisync.android.presentation.settings.SwitchSettingsItem
import java.util.Locale

/**
 * Speech recognition. One page for everything about listening: the language, which speech model is
 * used, and downloading or removing models. Built from the same blocks as every other settings page;
 * the models, their quality ratings and the installer are Marmalade STT's.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BuiltInSpeechScreen(
    onBackClick: () -> Unit,
    onOpenModels: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SpeechRecognitionViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var openEngineId by rememberSaveable { mutableStateOf<String?>(null) }
    var languageSheet by rememberSaveable { mutableStateOf(false) }
    var endSheet by rememberSaveable { mutableStateOf(false) }

    SettingsScreenScaffold(
        title = stringResource(R.string.speech_title),
        onBackClick = onBackClick,
        modifier = modifier,
    ) {
        SettingsSectionLabel(stringResource(R.string.speech_section_language))
        SettingsGroup {
            SettingsItem(
                icon = Icons.Outlined.Language,
                title = stringResource(R.string.speech_language),
                subtitle = languageName(state.language),
                onClick = { languageSheet = true },
            )
        }

        SettingsGroup {
            SettingsItem(
                icon = Icons.Outlined.GraphicEq,
                title = stringResource(R.string.speech_section_models),
                subtitle = state.engines.firstOrNull { it.selected }?.engine?.displayName,
                onClick = onOpenModels,
            )
        }

        SettingsSectionLabel(stringResource(R.string.speech_section_environment))
        SettingsGroup {
            val envContext = androidx.compose.ui.platform.LocalContext.current
            var env by rememberSaveable { mutableStateOf(app.iris.voice.ListenEnvironment.get(envContext)) }
            SettingsItem(
                icon = Icons.Outlined.GraphicEq,
                title = stringResource(R.string.speech_environment),
                subtitle = stringResource(when (env) { app.iris.voice.ListenEnvironment.QUIET -> R.string.speech_environment_quiet; app.iris.voice.ListenEnvironment.NOISY -> R.string.speech_environment_noisy; else -> R.string.speech_environment_normal }),
                onClick = { env = (env + 1) % 3; app.iris.voice.ListenEnvironment.set(envContext, env) },
            )
        }

        SettingsSectionLabel(stringResource(R.string.speech_section_behavior))
        SettingsGroup {
            SettingsItem(
                icon = Icons.Outlined.Timer,
                title = stringResource(R.string.speech_end_of_speech),
                subtitle = endName(state.endOfSpeech),
                onClick = { endSheet = true },
            )
            SwitchSettingsItem(
                icon = Icons.Outlined.Memory,
                title = stringResource(R.string.speech_keep_loaded),
                subtitle = stringResource(R.string.speech_keep_loaded_desc),
                checked = state.keepModelLoaded,
                onCheckedChange = viewModel::setKeepModelLoaded,
            )
        }
    }

    // --- language picker
    if (languageSheet) {
        ModalBottomSheet(
            onDismissRequest = { languageSheet = false },
            sheetState = rememberModalBottomSheetState(),
        ) {
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                (listOf(SpeechRecognitionViewModel.AUTO) + state.languageChoices).forEach { code ->
                    SettingsItem(
                        title = languageName(code),
                        onClick = { viewModel.setLanguage(code); languageSheet = false },
                        trailingContent = {
                            if (code == state.language) Icon(Icons.Filled.CheckCircle, null, tint = MaterialTheme.colorScheme.primary)
                        },
                    )
                }
            }
        }
    }

    // --- end of speech picker
    if (endSheet) {
        ModalBottomSheet(onDismissRequest = { endSheet = false }, sheetState = rememberModalBottomSheetState()) {
            Column(Modifier.padding(horizontal = 8.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                listOf(EndOfDictation.SMART_TURN, EndOfDictation.PAUSE).forEach { mode ->
                    SettingsItem(
                        title = endName(mode),
                        subtitle = endDescription(mode),
                        onClick = { viewModel.setEndOfSpeech(mode); endSheet = false },
                        trailingContent = {
                            if (mode == state.endOfSpeech) Icon(Icons.Filled.CheckCircle, null, tint = MaterialTheme.colorScheme.primary)
                        },
                    )
                }
            }
        }
    }

}

@Composable
private fun RowStatus(row: SttEngineRow) {
    when {
        row.selected && row.install is InstallState.Installed ->
            Icon(Icons.Filled.CheckCircle, stringResource(R.string.speech_selected), tint = MaterialTheme.colorScheme.primary)
        row.downloading -> {
            val s = row.install
            if (s is InstallState.Downloading && s.totalBytes > 0) {
                Text("${(100L * s.bytesDone / s.totalBytes)} %", style = MaterialTheme.typography.labelLarge)
            } else Text("…", style = MaterialTheme.typography.labelLarge)
        }
        row.install is InstallState.Installed -> Unit
        else -> Icon(Icons.Outlined.CloudDownload, stringResource(R.string.speech_download), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun rowSubtitle(row: SttEngineRow): String {
    val parts = mutableListOf<String>()
    if (row.recommended) parts += stringResource(R.string.speech_recommended)
    parts += formatSize(row.engine.sizeBytes)
    row.stars?.let { parts += stringResource(R.string.speech_quality_stars, it) }
    parts += when (val s = row.install) {
        is InstallState.Installed -> stringResource(R.string.speech_state_installed)
        is InstallState.Downloading -> stringResource(R.string.speech_state_downloading)
        is InstallState.Paused -> stringResource(R.string.speech_state_paused)
        is InstallState.Failed -> stringResource(R.string.speech_state_failed)
        is InstallState.Corrupt -> stringResource(R.string.speech_state_corrupt)
        InstallState.NotInstalled -> stringResource(R.string.speech_state_not_installed)
    }
    return parts.joinToString(" · ")
}

@Composable
private fun EngineSheet(
    row: SttEngineRow,
    onSelect: () -> Unit,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    onRemove: () -> Unit,
    onDiscard: () -> Unit,
) {
    val e = row.engine
    Column(
        modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp).fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(e.displayName, style = MaterialTheme.typography.headlineSmall)
        Text(stringResource(e.description), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AssistChip(onClick = {}, label = { Text(formatSize(e.sizeBytes)) })
            row.stars?.let { n ->
                AssistChip(
                    onClick = {},
                    label = { Text(stringResource(R.string.speech_quality_stars, n)) },
                    leadingIcon = { Icon(Icons.Filled.Star, null, Modifier.size(18.dp)) },
                )
            }
            if (row.recommended) AssistChip(onClick = {}, label = { Text(stringResource(R.string.speech_recommended)) })
        }
        Text(
            stringResource(R.string.speech_languages, languageList(e.languages)),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            stringResource(R.string.speech_license, e.licenseId),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        val s = row.install
        if (s is InstallState.Downloading) {
            LinearProgressIndicator(
                progress = { if (s.totalBytes > 0) s.bytesDone.toFloat() / s.totalBytes else 0f },
                modifier = Modifier.fillMaxWidth(),
            )
            Text("${formatSize(s.bytesDone)} / ${formatSize(s.totalBytes)}", style = MaterialTheme.typography.labelMedium)
        }
        if (s is InstallState.Failed) Text(s.reason, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            when {
                row.downloading -> OutlinedButton(onClick = onCancel) { Text(stringResource(R.string.speech_cancel)) }
                s is InstallState.Installed -> {
                    if (!row.selected) Button(onClick = onSelect) { Text(stringResource(R.string.speech_use)) }
                    OutlinedButton(onClick = onRemove) { Text(stringResource(R.string.speech_remove)) }
                }
                else -> {
                    Button(onClick = onDownload) {
                        Text(stringResource(if (s is InstallState.Paused) R.string.speech_resume else R.string.speech_download))
                    }
                    if (s is InstallState.Paused || s is InstallState.Failed && s.bytesOnDisk > 0) {
                        OutlinedButton(onClick = onDiscard) { Text(stringResource(R.string.speech_discard)) }
                    }
                }
            }
        }
        Text(
            stringResource(R.string.speech_download_note),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        androidx.compose.foundation.layout.Spacer(Modifier.size(16.dp))
    }
}

@Composable
private fun languageName(code: String): String =
    if (code == SpeechRecognitionViewModel.AUTO) stringResource(R.string.speech_language_auto)
    else Locale.forLanguageTag(code).getDisplayLanguage(androidx.compose.ui.platform.LocalConfiguration.current.locales[0])
        .replaceFirstChar { it.uppercase() }.ifBlank { code }

@Composable
private fun languageList(codes: List<String>): String {
    val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
    return if ("mul" in codes) stringResource(R.string.speech_many_languages)
    else codes.joinToString(", ") { Locale.forLanguageTag(it).getDisplayLanguage(locale) }
}

@Composable
private fun endName(mode: EndOfDictation): String = when (mode) {
    EndOfDictation.SMART_TURN -> stringResource(R.string.speech_end_smart)
    else -> stringResource(R.string.speech_end_pause)
}

@Composable
private fun endDescription(mode: EndOfDictation): String = when (mode) {
    EndOfDictation.SMART_TURN -> stringResource(R.string.speech_end_smart_desc)
    else -> stringResource(R.string.speech_end_pause_desc)
}

private fun formatSize(bytes: Long): String = when {
    bytes >= 1_000_000_000L -> String.format(Locale.US, "%.1f GB", bytes / 1e9)
    else -> "${(bytes / 1_000_000L).coerceAtLeast(1)} MB"
}
