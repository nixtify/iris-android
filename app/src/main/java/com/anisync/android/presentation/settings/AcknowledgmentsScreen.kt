package com.anisync.android.presentation.settings

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.anisync.android.R
import com.anisync.android.util.launchUrl

/**
 * Acknowledgments screen.
 * Credits non-library contributors: data providers and the community.
 * Library credits live in Open Source Licenses.
 */
@Composable
fun AcknowledgmentsScreen(
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    // What Iris is based on or talks to. Each one is a separate project with its own licence (the libraries are listed under Licenses).
    val basedOn = listOf(
        "AniSync" to ("User interface base (GPL-3.0)" to "https://github.com/Marco-9456/AniSync"),
        "Dicio" to ("Assistant base, ported parts (GPL-3.0)" to "https://github.com/Stypox/dicio-android"),
        "Marmalade" to ("Speech recognition and voice output (see Licenses)" to "https://github.com/maxwhipw/marmalade-stt-engines"),
    )
    val worksWith = listOf(
        "Kiyori" to ("Anime tracker (own app)" to "https://github.com/animine-ai/Anihyou"),
        "Breezy Weather" to ("Weather forecast source" to "https://github.com/breezy-weather/breezy-weather"),
        "Tasks.org" to ("Task app for reminders" to "https://github.com/tasks/tasks"),
        "WebUntis" to ("School timetable (your own school account)" to "https://www.untis.at"),
    )

    SettingsScreenScaffold(
        title = stringResource(R.string.settings_acknowledgments),
        onBackClick = onBackClick,
        modifier = modifier
    ) {
        SettingsSectionLabel("Based on")
        SettingsGroup {
            basedOn.forEachIndexed { i, (name, d) ->
                if (i > 0) SettingsDivider()
                SettingsItem(title = name, subtitle = d.first, onClick = { context.launchUrl(d.second) })
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        SettingsSectionLabel("Works with")
        SettingsGroup {
            worksWith.forEachIndexed { i, (name, d) ->
                if (i > 0) SettingsDivider()
                SettingsItem(title = name, subtitle = d.first, onClick = { context.launchUrl(d.second) })
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
    }
}
