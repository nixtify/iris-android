package com.anisync.android.presentation.settings.speech

import android.content.Intent
import android.provider.Settings
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import app.iris.voice.ListenEnvironment
import app.iris.voice.SpeechChoice
import com.anisync.android.R
import com.anisync.android.presentation.settings.SettingsGroup
import com.anisync.android.presentation.settings.SettingsItem
import com.anisync.android.presentation.settings.SettingsScreenScaffold
import com.anisync.android.presentation.settings.SettingsSectionLabel
import com.anisync.android.presentation.settings.SwitchSettingsItem

/** Speech recognition: which external recogniser, how long Iris waits at the end of a sentence, and whether it should work offline. */
@Composable
fun SpeechRecognitionScreen(onBackClick: () -> Unit, onOpenModels: () -> Unit, onOpenBuiltIn: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    SettingsScreenScaffold(title = stringResource(R.string.speech_title), onBackClick = onBackClick, modifier = modifier) {
        SettingsSectionLabel(stringResource(R.string.speech_services_title))
        SettingsGroup {
            SettingsItem(icon = Icons.Outlined.Mic, title = stringResource(R.string.speech_services_title), subtitle = SpeechChoice.recognizerName(context), onClick = onOpenModels)
            if (SpeechChoice.useInternal(context)) SettingsItem(icon = Icons.Outlined.GraphicEq, title = stringResource(R.string.speech_builtin_settings), subtitle = stringResource(R.string.speech_builtin_settings_desc), onClick = onOpenBuiltIn)
            SettingsItem(
                icon = Icons.Outlined.Settings, title = stringResource(R.string.speech_open_system), subtitle = stringResource(R.string.speech_open_system_desc),
                onClick = {
                    val intents = listOf(Intent(Settings.ACTION_VOICE_INPUT_SETTINGS), Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS), Intent(Settings.ACTION_SETTINGS))
                    for (i in intents) { try { context.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); break } catch (_: Exception) { } }
                },
            )
        }
        var offline by rememberSaveable { mutableStateOf(SpeechChoice.preferOffline(context)) }
        SettingsGroup {
            SwitchSettingsItem(
                icon = Icons.Outlined.GraphicEq, title = stringResource(R.string.speech_prefer_offline), subtitle = stringResource(R.string.speech_prefer_offline_desc),
                checked = offline, onCheckedChange = { offline = it; SpeechChoice.setPreferOffline(context, it) },
            )
        }
        SettingsSectionLabel(stringResource(R.string.speech_section_environment))
        SettingsGroup {
            var env by rememberSaveable { mutableStateOf(ListenEnvironment.get(context)) }
            SettingsItem(
                icon = Icons.Outlined.GraphicEq,
                title = stringResource(R.string.speech_environment),
                subtitle = stringResource(when (env) { ListenEnvironment.QUIET -> R.string.speech_environment_quiet; ListenEnvironment.NOISY -> R.string.speech_environment_noisy; else -> R.string.speech_environment_normal }),
                onClick = { env = (env + 1) % 3; ListenEnvironment.set(context, env) },
            )
        }
    }
}
