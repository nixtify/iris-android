package com.anisync.android.presentation.settings.voice

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Equalizer
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.RecordVoiceOver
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
import com.anisync.android.presentation.settings.SwitchSettingsItem
import java.util.Locale

/**
 * Voice output, the menu: how Iris sounds (voice and speech, profiles, sounds), the engines that provide voices, and
 * how they are kept ready. Each entry opens its own page, so nothing is mixed with the download of engines.
 */
@Composable
fun VoiceOutputScreen(
    onBackClick: () -> Unit,
    onOpenStyle: () -> Unit,
    onOpenProfiles: () -> Unit,
    onOpenSounds: () -> Unit,
    onOpenEngines: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: VoiceSettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val active = state.active
    SettingsScreenScaffold(
        title = stringResource(R.string.voice_title),
        onBackClick = onBackClick,
        modifier = modifier,
    ) {
        SettingsSectionLabel(stringResource(R.string.voice_section_how))
        SettingsGroup {
            SettingsItem(
                icon = Icons.Outlined.RecordVoiceOver,
                title = stringResource(R.string.voice_style_title),
                subtitle = when {
                    active == null -> stringResource(R.string.voice_style_none)
                    else -> listOfNotNull(
                        state.activeVoice?.spokenName,
                        String.format(Locale.US, "%.2f×", active.speed),
                    ).joinToString(" · ")
                },
                onClick = onOpenStyle,
            )
            SettingsItem(
                icon = Icons.Outlined.People,
                title = stringResource(R.string.voice_profiles_title),
                subtitle = active?.let { stringResource(R.string.voice_profiles_summary, it.name, state.profiles.size) }
                    ?: stringResource(R.string.voice_profiles_none),
                onClick = onOpenProfiles,
            )
            SettingsItem(
                icon = Icons.Outlined.Equalizer,
                title = stringResource(R.string.voice_sounds_title),
                subtitle = state.activeEffect?.name ?: stringResource(R.string.voice_sounds_none),
                onClick = onOpenSounds,
            )
        }

        SettingsSectionLabel(stringResource(R.string.voice_section_engines))
        SettingsGroup {
            SettingsItem(
                icon = Icons.Outlined.Memory,
                title = stringResource(R.string.voice_engines_title),
                subtitle = stringResource(R.string.voice_engines_desc),
                onClick = onOpenEngines,
            )
        }

        SettingsSectionLabel(stringResource(R.string.voice_section_playback))
        SettingsGroup {
            SwitchSettingsItem(
                icon = Icons.Outlined.GraphicEq,
                title = stringResource(R.string.voice_keep_loaded),
                subtitle = stringResource(R.string.voice_keep_loaded_desc),
                checked = state.keepLoaded,
                onCheckedChange = viewModel::setKeepLoaded,
            )
        }
    }
}
