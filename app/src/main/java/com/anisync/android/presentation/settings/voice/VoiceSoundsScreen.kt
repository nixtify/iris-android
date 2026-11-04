package com.anisync.android.presentation.settings.voice

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.Equalizer
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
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
                    if (state.active?.effectId == null) Icon(Icons.Filled.CheckCircle, null, tint = MaterialTheme.colorScheme.primary)
                },
            )
            state.effects.sortedBy { it.name }.forEach { fx ->
                SettingsItem(
                    icon = Icons.Outlined.Equalizer,
                    title = fx.name,
                    onClick = { viewModel.setEffect(fx.id) },
                    trailingContent = {
                        IconButton(onClick = { viewModel.preview(sample, fx.id) }) {
                            Icon(if (state.previewing) Icons.Filled.Stop else Icons.Filled.PlayArrow, stringResource(R.string.voice_preview))
                        }
                        if (state.active?.effectId == fx.id) Icon(Icons.Filled.CheckCircle, null, tint = MaterialTheme.colorScheme.primary)
                    },
                )
            }
        }
    }
}
