package com.anisync.android.presentation.settings

import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.anisync.android.R

@Composable
fun ClockFormatSettings() {
    val context = LocalContext.current
    SettingsGroup {
        var mode by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(app.iris.skills.ClockFormat.mode(context)) }
        var sheet by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
        SettingsItem(
            icon = Icons.Outlined.Schedule,
            title = stringResource(R.string.services_time_format),
            subtitle = stringResource(when (mode) { app.iris.skills.ClockFormat.H24 -> R.string.time_24; app.iris.skills.ClockFormat.H12 -> R.string.time_12; else -> R.string.time_auto }),
            onClick = { sheet = true },
        )
        if (sheet) {
            @OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
            androidx.compose.material3.ModalBottomSheet(onDismissRequest = { sheet = false }) {
                Column(Modifier.padding(horizontal = 8.dp, vertical = 8.dp)) {
                    listOf(app.iris.skills.ClockFormat.AUTO to R.string.time_auto, app.iris.skills.ClockFormat.H24 to R.string.time_24, app.iris.skills.ClockFormat.H12 to R.string.time_12).forEach { (value, label) ->
                        SettingsItem(
                            title = stringResource(label),
                            onClick = { app.iris.skills.ClockFormat.setMode(context, value); mode = value; sheet = false },
                            trailingContent = { if (mode == value) Icon(Icons.Filled.CheckCircle, null, tint = MaterialTheme.colorScheme.primary) },
                        )
                    }
                }
            }
        }
    }

}
