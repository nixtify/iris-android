package com.anisync.android.presentation.settings.voice

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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

/** Which text-to-speech engine Iris speaks with: one installed on the phone (Iris brings none of its own). */
@Composable
fun VoiceEnginesScreen(onBackClick: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var chosen by remember { mutableStateOf(SpeechChoice.engine(context)) }
    val engines = remember { SpeechChoice.engines(context) }
    SettingsScreenScaffold(title = stringResource(R.string.voice_engines_title), onBackClick = onBackClick, modifier = modifier) {
        SettingsSectionLabel(stringResource(R.string.speech_services_installed))
        SettingsGroup {
            SettingsItem(
                icon = if (chosen == null) Icons.Outlined.CheckCircle else Icons.Outlined.RecordVoiceOver,
                title = stringResource(R.string.speech_services_default),
                subtitle = stringResource(R.string.voice_engine_default_desc),
                onClick = { SpeechChoice.setEngine(context, null); chosen = null },
            )
            engines.forEach { e ->
                SettingsItem(
                    icon = if (chosen == e.id) Icons.Outlined.CheckCircle else Icons.Outlined.RecordVoiceOver,
                    title = e.label,
                    onClick = { SpeechChoice.setEngine(context, e.id); chosen = e.id },
                )
            }
        }
        if (engines.isEmpty()) SettingsSectionLabel(stringResource(R.string.speech_services_none))
    }
}
