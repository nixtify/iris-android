package com.anisync.android.presentation.settings

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.anisync.android.R

/**
 * Assistant settings, built from the same AniSync building blocks as every other settings page
 * ([SettingsScreenScaffold], [SettingsGroup], [SettingsItem]). The entries below are the planned
 * Iris sections; none of them is wired to a backend in this build yet, and each one says so.
 */
@Composable
fun AssistantSettingsScreen(
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val notYet = stringResource(R.string.not_ported_yet)
    SettingsScreenScaffold(
        title = stringResource(R.string.settings_assistant),
        onBackClick = onBackClick,
        modifier = modifier,
    ) {
        SettingsSectionLabel(stringResource(R.string.assistant_section_ai))
        SettingsGroup {
            SettingsItem(
                icon = Icons.Outlined.Cloud,
                title = stringResource(R.string.assistant_providers),
                subtitle = notYet,
                onClick = {},
            )
        }
        SettingsSectionLabel(stringResource(R.string.assistant_section_voice))
        SettingsGroup {
            SettingsItem(
                icon = Icons.Outlined.GraphicEq,
                title = stringResource(R.string.assistant_speech_recognition),
                subtitle = notYet,
                onClick = {},
            )
            SettingsItem(
                icon = Icons.Outlined.RecordVoiceOver,
                title = stringResource(R.string.assistant_voice_output),
                subtitle = notYet,
                onClick = {},
            )
            SettingsItem(
                icon = Icons.Outlined.MusicNote,
                title = stringResource(R.string.assistant_song_recognition),
                subtitle = notYet,
                onClick = {},
            )
        }
    }
}
