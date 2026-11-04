package com.anisync.android.presentation.settings.services

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.anisync.android.R
import com.anisync.android.presentation.settings.SettingsBlock
import com.anisync.android.presentation.settings.SettingsGroup
import com.anisync.android.presentation.settings.SettingsItem
import com.anisync.android.presentation.settings.SettingsSectionLabel
import org.stypox.dicio.iris.music.SongProvider

/**
 * Song recognition: pick the one provider that identifies songs, or none. Each says plainly what leaves the phone; nothing
 * is recorded or sent while it is off. Iris records only when you ask, only while it is on screen, for 8 seconds.
 */
@Composable
fun SongSection(state: ServicesUiState, viewModel: ServicesViewModel) {
    var token by rememberSaveable { mutableStateOf("") }
    SettingsSectionLabel(stringResource(R.string.services_section_songs))
    SettingsGroup {
        listOf(
            Triple(SongProvider.OFF, R.string.song_provider_off, R.string.song_provider_off_desc),
            Triple(SongProvider.SHAZAM, R.string.song_provider_shazam, R.string.song_provider_shazam_desc),
            Triple(SongProvider.AUDD, R.string.song_provider_audd, R.string.song_provider_audd_desc),
        ).forEach { (p, title, desc) ->
            SettingsItem(
                icon = Icons.Outlined.MusicNote,
                title = stringResource(title),
                subtitle = stringResource(desc),
                onClick = { viewModel.setSongProvider(p) },
                trailingContent = {
                    if (state.songProvider == p) Icon(Icons.Filled.CheckCircle, null, tint = MaterialTheme.colorScheme.primary)
                },
            )
        }
        if (state.songProvider == SongProvider.AUDD) {
            SettingsBlock {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        stringResource(if (state.auddTokenSet) R.string.song_audd_token_saved else R.string.song_audd_token_missing),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    OutlinedTextField(
                        value = token, onValueChange = { token = it }, singleLine = true,
                        label = { Text(stringResource(R.string.song_audd_token)) },
                        isError = state.auddTokenInvalid,
                        visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { viewModel.saveAuddToken(token); token = "" }, enabled = token.isNotBlank()) { Text(stringResource(R.string.ai_key_save)) }
                        if (state.auddTokenSet) OutlinedButton(onClick = viewModel::clearAuddToken) { Text(stringResource(R.string.ai_key_remove)) }
                    }
                }
            }
        }
    }
}
