package com.anisync.android.presentation.settings.voice

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.anisync.android.R
import com.anisync.android.presentation.settings.SettingsGroup
import com.anisync.android.presentation.settings.SettingsItem
import com.anisync.android.presentation.settings.SettingsScreenScaffold
import com.anisync.android.presentation.settings.SettingsSectionLabel
import java.util.Locale

/**
 * Voice profiles: named sets of voice, speed, tone and sound. Pick the one Iris speaks with, make a new one from the
 * active one, rename or delete. Every change in Voice and speech or Sounds edits the active profile.
 */
@Composable
fun VoiceProfilesScreen(
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: VoiceSettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var newDialog by rememberSaveable { mutableStateOf(false) }
    var renameId by rememberSaveable { mutableStateOf<String?>(null) }
    var text by rememberSaveable { mutableStateOf("") }

    SettingsScreenScaffold(
        title = stringResource(R.string.voice_profiles_title),
        onBackClick = onBackClick,
        modifier = modifier,
    ) {
        SettingsSectionLabel(stringResource(R.string.voice_profiles_section))
        SettingsGroup {
            if (state.profiles.isEmpty()) {
                SettingsItem(
                    icon = Icons.Outlined.Person,
                    title = stringResource(R.string.voice_profiles_none),
                    subtitle = stringResource(R.string.voice_profiles_none_desc),
                    onClick = {},
                    enabled = false,
                )
            }
            state.profiles.forEach { p ->
                val voiceName = state.voices.firstOrNull { it.id == p.voiceId }?.spokenName ?: p.voiceId.substringAfterLast(':')
                SettingsItem(
                    icon = Icons.Outlined.Person,
                    title = p.name,
                    subtitle = "$voiceName · " + String.format(Locale.US, "%.2f×", p.speed),
                    onClick = { viewModel.activate(p.id) },
                    trailingContent = {
                        if (p.id == state.active?.id) Icon(Icons.Filled.CheckCircle, stringResource(R.string.voice_selected), tint = MaterialTheme.colorScheme.primary)
                        IconButton(onClick = { renameId = p.id; text = p.name }) {
                            Icon(androidx.compose.material.icons.Icons.Outlined.Person, stringResource(R.string.voice_profile_rename))
                        }
                        if (state.profiles.size > 1) IconButton(onClick = { viewModel.delete(p.id) }) {
                            Icon(Icons.Outlined.Delete, stringResource(R.string.memory_delete))
                        }
                    },
                )
            }
            SettingsItem(
                icon = Icons.Outlined.Add,
                title = stringResource(R.string.voice_profile_new),
                subtitle = stringResource(R.string.voice_profile_new_desc),
                onClick = { text = ""; viewModel.clearNameError(); newDialog = true },
                enabled = state.voices.isNotEmpty(),
            )
        }
    }

    if (newDialog || renameId != null) {
        AlertDialog(
            onDismissRequest = { newDialog = false; renameId = null },
            title = { Text(stringResource(if (renameId != null) R.string.voice_profile_rename else R.string.voice_profile_new)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = text, onValueChange = { text = it.take(50) }, singleLine = true,
                        label = { Text(stringResource(R.string.voice_profile_name)) }, isError = state.nameError,
                    )
                    if (state.nameError) Text(stringResource(R.string.voice_profile_name_error), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val id = renameId
                    if (id != null) viewModel.rename(id, text) else viewModel.createProfile(text)
                    // The dialog closes unless the name was refused; the screen shows the error and keeps it open.
                    if (text.isNotBlank()) { newDialog = false; renameId = null }
                }) { Text(stringResource(R.string.voice_profile_save)) }
            },
            dismissButton = { TextButton(onClick = { newDialog = false; renameId = null }) { Text(stringResource(android.R.string.cancel)) } },
        )
    }
}
