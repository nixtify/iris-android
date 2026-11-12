package com.anisync.android.presentation.settings.voice

import android.content.Intent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import app.iris.voice.SpeechChoice
import com.anisync.android.R
import com.anisync.android.presentation.settings.SettingsGroup
import com.anisync.android.presentation.settings.SettingsItem
import com.anisync.android.presentation.settings.SettingsScreenScaffold
import com.anisync.android.presentation.settings.SettingsSectionLabel

/** Voice output: which external engine speaks, its own settings (voices, languages) in the system, and the speaking speed. */
@Composable
fun VoiceOutputScreen(onBackClick: () -> Unit, onOpenEngines: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    SettingsScreenScaffold(title = stringResource(R.string.voice_title), onBackClick = onBackClick, modifier = modifier) {
        SettingsSectionLabel(stringResource(R.string.voice_engines_title))
        SettingsGroup {
            SettingsItem(icon = Icons.Outlined.RecordVoiceOver, title = stringResource(R.string.voice_engines_title), subtitle = SpeechChoice.engineName(context), onClick = onOpenEngines)
            SettingsItem(
                icon = Icons.Outlined.Settings, title = stringResource(R.string.voice_open_system), subtitle = stringResource(R.string.voice_open_system_desc),
                onClick = {
                    val intents = listOf(Intent("com.android.settings.TTS_SETTINGS"), Intent(android.provider.Settings.ACTION_SETTINGS))
                    for (i in intents) { try { context.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); break } catch (_: Exception) { } }
                },
            )
        }
        var rate by rememberSaveable { mutableStateOf(SpeechChoice.rate(context)) }
        SettingsGroup {
            SettingsItem(
                icon = Icons.Outlined.Speed, title = stringResource(R.string.voice_speed), subtitle = String.format(java.util.Locale.US, "%.2f×", rate) + " · " + stringResource(R.string.voice_speed_tap),
                onClick = { rate = when { rate < 0.8f -> 0.8f; rate < 1.0f -> 1.0f; rate < 1.2f -> 1.2f; rate < 1.5f -> 1.5f; else -> 0.8f }; SpeechChoice.setRate(context, rate) },
            )
        }
    }
}
