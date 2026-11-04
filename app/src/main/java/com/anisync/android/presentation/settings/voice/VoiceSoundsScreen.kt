package com.anisync.android.presentation.settings.voice

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.Equalizer
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.anisync.android.R
import com.anisync.android.presentation.settings.SettingsGroup
import com.anisync.android.presentation.settings.SettingsItem
import com.anisync.android.presentation.settings.SettingsScreenScaffold
import com.anisync.android.presentation.settings.SettingsSectionLabel

/** Sounds: a sound effect on the voice (telephone, cave, robot ...). Applies to the active profile; each can be tried. */
@Composable
fun VoiceSoundsScreen(
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: VoiceSettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var dialog by rememberSaveable { mutableStateOf(false) }
    var newName by rememberSaveable { mutableStateOf("") }
    var picked by remember { mutableStateOf(emptyList<app.marmalade.tts.data.db.Effect>()) }
    val sample = stringResource(R.string.voice_sample_en)
    SettingsScreenScaffold(
        title = stringResource(R.string.voice_sounds_title),
        onBackClick = onBackClick,
        modifier = modifier,
    ) {
        if (state.active == null) {
            SettingsGroup {
                SettingsItem(
                    icon = Icons.Outlined.Equalizer,
                    title = stringResource(R.string.voice_none_title),
                    subtitle = stringResource(R.string.voice_none_desc2),
                    onClick = {}, enabled = false,
                )
            }
            return@SettingsScreenScaffold
        }
        SettingsSectionLabel(stringResource(R.string.voice_sounds_section))
        SettingsGroup {
            SettingsItem(
                icon = Icons.Outlined.Equalizer,
                title = stringResource(R.string.voice_sounds_none),
                subtitle = stringResource(R.string.voice_sounds_none_desc),
                onClick = { viewModel.setEffect(null) },
                trailingContent = {
                    androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Box(Modifier.size(40.dp))
                        IconButton(onClick = { viewModel.preview(sample, null) }) {
                            Icon(if (state.previewKey == "") Icons.Filled.Stop else Icons.Filled.PlayArrow, stringResource(R.string.voice_preview))
                        }
                        Box(Modifier.size(28.dp), contentAlignment = androidx.compose.ui.Alignment.Center) {
                            if (state.active?.effectId == null) Icon(Icons.Filled.CheckCircle, null, tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                },
            )
            state.effects.sortedWith(compareBy({ it.isBuiltin }, { it.name })).forEach { fx ->
                SettingsItem(
                    icon = Icons.Outlined.Equalizer,
                    title = fx.name,
                    onClick = { viewModel.setEffect(fx.id) },
                    trailingContent = {
                        androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            // Fixed slots, so every row lines up: trash (own sounds), play, selected.
                            Box(Modifier.size(40.dp), contentAlignment = androidx.compose.ui.Alignment.Center) {
                                if (!fx.isBuiltin) IconButton(onClick = { viewModel.deleteSound(fx.id) }) {
                                    Icon(Icons.Outlined.Delete, stringResource(R.string.memory_delete))
                                }
                            }
                            IconButton(onClick = { viewModel.preview(sample, fx.id) }) {
                                Icon(if (state.previewKey == fx.id) Icons.Filled.Stop else Icons.Filled.PlayArrow, stringResource(R.string.voice_preview))
                            }
                            Box(Modifier.size(28.dp), contentAlignment = androidx.compose.ui.Alignment.Center) {
                                if (state.active?.effectId == fx.id) Icon(Icons.Filled.CheckCircle, null, tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    },
                )
            }
            SettingsItem(
                icon = Icons.Outlined.Add,
                title = stringResource(R.string.voice_sound_new),
                subtitle = stringResource(R.string.voice_sound_new_desc),
                onClick = { newName = ""; picked = emptyList(); dialog = true },
            )
        }
    }

    if (dialog) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { dialog = false },
            title = { androidx.compose.material3.Text(stringResource(R.string.voice_sound_new)) },
            text = {
                androidx.compose.foundation.layout.Column(
                    Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
                ) {
                    androidx.compose.material3.OutlinedTextField(
                        value = newName, onValueChange = { newName = it.take(40) }, singleLine = true,
                        label = { androidx.compose.material3.Text(stringResource(R.string.voice_sound_name)) }, isError = state.nameError,
                    )
                    androidx.compose.material3.Text(stringResource(R.string.voice_sound_pick), style = MaterialTheme.typography.labelLarge)
                    state.effects.sortedBy { it.name }.forEach { fx ->
                        androidx.compose.material3.FilterChip(
                            selected = fx in picked,
                            onClick = { picked = if (fx in picked) picked - fx else picked + fx },
                            label = { androidx.compose.material3.Text(fx.name + (picked.indexOf(fx).takeIf { it >= 0 }?.let { " · ${it + 1}" } ?: "")) },
                        )
                    }
                }
            },
            confirmButton = {
                androidx.compose.material3.TextButton(
                    enabled = newName.isNotBlank() && picked.isNotEmpty(),
                    onClick = { viewModel.createSound(newName, picked); dialog = false },
                ) { androidx.compose.material3.Text(stringResource(R.string.voice_profile_save)) }
            },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { dialog = false }) { androidx.compose.material3.Text(stringResource(android.R.string.cancel)) } },
        )
    }
}
