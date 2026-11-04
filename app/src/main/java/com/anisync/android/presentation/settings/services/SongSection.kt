package com.anisync.android.presentation.settings.services

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.anisync.android.R
import com.anisync.android.presentation.settings.SettingsGroup
import com.anisync.android.presentation.settings.SettingsItem
import com.anisync.android.presentation.settings.SettingsSectionLabel
import com.anisync.android.presentation.settings.components.IrisDialog
import com.anisync.android.presentation.settings.components.IrisTextField
import org.stypox.dicio.iris.music.SongProvider

/** Song recognition: off, Shazam, or AudD (with your own token, entered in a pop-up). */
@Composable
fun SongSection(state: ServicesUiState, viewModel: ServicesViewModel) {
    var token by rememberSaveable { mutableStateOf("") }
    var dialog by rememberSaveable { mutableStateOf(false) }
    SettingsSectionLabel(stringResource(R.string.services_section_songs))
    SettingsGroup {
        listOf(
            SongProvider.OFF to R.string.song_provider_off,
            SongProvider.SHAZAM to R.string.song_provider_shazam,
            SongProvider.AUDD to R.string.song_provider_audd,
        ).forEach { (p, title) ->
            SettingsItem(
                icon = Icons.Outlined.MusicNote,
                title = stringResource(title),
                onClick = { viewModel.setSongProvider(p) },
                trailingContent = {
                    if (state.songProvider == p) Icon(Icons.Filled.CheckCircle, null, tint = MaterialTheme.colorScheme.primary)
                },
            )
        }
        if (state.songProvider == SongProvider.AUDD) {
            SettingsItem(
                icon = Icons.Outlined.Key,
                title = stringResource(R.string.song_audd_token),
                subtitle = stringResource(if (state.auddTokenSet) R.string.song_audd_token_saved else R.string.song_audd_token_missing),
                onClick = { dialog = true },
            )
        }
    }
    if (dialog) {
        IrisDialog(
            title = stringResource(R.string.song_audd_token),
            confirmLabel = stringResource(R.string.ai_key_save),
            cancelLabel = stringResource(android.R.string.cancel),
            confirmEnabled = token.isNotBlank(),
            onConfirm = { viewModel.saveAuddToken(token); token = ""; dialog = false },
            onDismiss = { dialog = false },
        ) {
            IrisTextField(token, { token = it }, stringResource(R.string.song_audd_token), secret = true, isError = state.auddTokenInvalid)
        }
    }
}
