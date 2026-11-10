package com.anisync.android.presentation.settings.speech

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Mic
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

/** Which speech recogniser Iris uses: one of the services installed on the phone (Iris brings none of its own). */
@Composable
fun SpeechModelsScreen(onBackClick: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var builtIn by remember { mutableStateOf(SpeechChoice.useInternal(context)) }
    var chosen by remember { mutableStateOf(SpeechChoice.recognizer(context)) }
    val services = remember { SpeechChoice.recognizers(context) }
    SettingsScreenScaffold(title = stringResource(R.string.speech_services_title), onBackClick = onBackClick, modifier = modifier) {
        SettingsSectionLabel(stringResource(R.string.speech_services_installed))
        SettingsGroup {
            SettingsItem(
                icon = if (builtIn) Icons.Outlined.CheckCircle else Icons.Outlined.Mic,
                title = stringResource(R.string.speech_builtin),
                subtitle = stringResource(R.string.speech_builtin_desc),
                onClick = { SpeechChoice.setRecognizer(context, SpeechChoice.INTERNAL); builtIn = true; chosen = null },
            )
            SettingsItem(
                icon = if (chosen == null && !builtIn) Icons.Outlined.CheckCircle else Icons.Outlined.Mic,
                title = stringResource(R.string.speech_services_default),
                subtitle = stringResource(R.string.speech_services_default_desc),
                onClick = { SpeechChoice.setRecognizer(context, null); chosen = null; builtIn = false },
            )
            services.forEach { s ->
                SettingsItem(
                    icon = if (!builtIn && chosen == s.id) Icons.Outlined.CheckCircle else Icons.Outlined.Mic,
                    title = s.label,
                    onClick = { SpeechChoice.setRecognizer(context, s.id); chosen = s.id; builtIn = false },
                )
            }
        }
        if (services.isEmpty() && !builtIn) SettingsSectionLabel(stringResource(R.string.speech_services_none))
    }
}
