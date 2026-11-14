package com.anisync.android.presentation.settings.speech

import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme
import android.content.Intent
import android.provider.Settings
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.BubbleChart
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.anisync.android.presentation.util.LocalAppSettings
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
    val appSettings = LocalAppSettings.current
    val clouds by appSettings.clarificationClouds.collectAsStateWithLifecycle()
    var builtInTab by rememberSaveable { mutableStateOf(SpeechChoice.useInternal(context)) }
    // Listening needs the microphone; the permission sits here, with the recogniser that uses it.
    var micGranted by remember { mutableStateOf(androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED) }
    val micLauncher = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { micGranted = it }
    SettingsScreenScaffold(title = stringResource(R.string.speech_title), onBackClick = onBackClick, modifier = modifier) {
        SettingsSectionLabel(stringResource(R.string.services_section_voice))
        SettingsGroup {
            SettingsItem(
                icon = Icons.Outlined.Mic, title = stringResource(R.string.onb_perm_mic),
                onClick = {
                    if (micGranted) context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:${context.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    else micLauncher.launch(android.Manifest.permission.RECORD_AUDIO)
                },
                trailingContent = {
                    if (micGranted) androidx.compose.material3.Icon(Icons.Filled.CheckCircle, stringResource(R.string.onb_perm_granted), tint = MaterialTheme.colorScheme.primary)
                    else androidx.compose.material3.Button(onClick = { micLauncher.launch(android.Manifest.permission.RECORD_AUDIO) }) { Text(stringResource(R.string.onb_perm_allow)) }
                },
            )
        }
        // The tab is the choice itself: the side that is open is the recogniser Iris listens with.
        SettingsSectionLabel(stringResource(R.string.speech_source_title))
        com.anisync.android.presentation.components.SegmentedTabGroup(
            options = listOf(false, true), selected = builtInTab, onSelect = { builtInTab = it; SpeechChoice.setUseInternal(context, it) }, fillEqually = true,
            label = { stringResource(if (it) R.string.speech_builtin else R.string.speech_source_external) })
        Text(
            stringResource(if (builtInTab) R.string.speech_source_builtin_hint else R.string.speech_source_external_hint),
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )
        if (builtInTab) {
            SettingsGroup {
                SettingsItem(icon = Icons.Outlined.GraphicEq, title = stringResource(R.string.speech_builtin_settings), subtitle = stringResource(R.string.speech_builtin_settings_desc), onClick = onOpenBuiltIn)
                SettingsItem(icon = Icons.Outlined.Mic, title = stringResource(R.string.onb_other_models), onClick = onOpenModels)
            }
        } else {
        SettingsSectionLabel(stringResource(R.string.speech_services_title))
        SettingsGroup {
            SettingsItem(icon = Icons.Outlined.Mic, title = stringResource(R.string.speech_services_title), subtitle = SpeechChoice.recognizerName(context), onClick = onOpenModels)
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
        }
        SettingsSectionLabel(stringResource(R.string.clarify_settings_section))
        SettingsGroup {
            SwitchSettingsItem(icon = Icons.Outlined.BubbleChart,
                title = stringResource(R.string.clarify_settings_title), subtitle = stringResource(R.string.clarify_settings_desc),
                checked = clouds, onCheckedChange = appSettings::setClarificationClouds)
        }
        if (!builtInTab) {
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
}
