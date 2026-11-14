package com.anisync.android.presentation.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.padding
import com.anisync.android.R
import com.anisync.android.util.launchUrl

/**
 * Acknowledgments screen.
 * Credits non-library contributors: data providers and the community.
 * Library credits live in Open Source Licenses.
 */
private data class Credit(@StringRes val role: Int, val name: String, val license: String?, @StringRes val licenseRes: Int?, val url: String)

@Composable
fun AcknowledgmentsScreen(
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    // Kept in sync with NOTICE.md in the repository (the binding text is the licences themselves).
    val sections = listOf(
        R.string.ack_section_based_on to listOf(
            Credit(R.string.ack_role_anisync, "AniSync", "GPL-3.0", null, "https://github.com/Marco-9456/AniSync"),
            Credit(R.string.ack_role_dicio, "Dicio", "GPL-3.0", null, "https://github.com/DicioTeam/dicio-android"),
            Credit(R.string.ack_role_orion, "Orion Store", "GPL-3.0", null, "https://github.com/RookieEnough/Orion-Store"),
            Credit(R.string.ack_role_kvaesitso, "Kvaesitso", "GPL-3.0", null, "https://github.com/MM2-0/Kvaesitso"),
            Credit(R.string.ack_role_marmalade, "Marmalade STT", "MIT", null, "https://github.com/maxwhipw/marmalade-stt-android"),
        ),
        R.string.ack_section_network to listOf(
            Credit(R.string.ack_role_minilm, "paraphrase-multilingual-MiniLM-L12-v2", "Apache-2.0", null, "https://huggingface.co/sentence-transformers/paraphrase-multilingual-MiniLM-L12-v2"),
            Credit(R.string.ack_role_onnx, "ONNX Runtime", "MIT", null, "https://onnxruntime.ai"),
            Credit(R.string.ack_role_sherpa, "sherpa-onnx, Silero VAD, Smart Turn", "Apache-2.0, MIT, BSD-2-Clause", null, "https://github.com/k2-fsa/sherpa-onnx"),
            Credit(R.string.ack_role_font, "Google Sans Flex", "OFL-1.1", null, "https://github.com/googlefonts/googlesans-flex"),
        ),
        R.string.ack_section_works_with to listOf(
            Credit(R.string.ack_role_audile, "Audile", "GPL-3.0-or-later", null, "https://github.com/AudileTeam/Audile"),
            Credit(R.string.ack_role_kiyori, "Kiyori", null, R.string.ack_license_own, "https://github.com/animine-ai/Anihyou"),
            Credit(R.string.ack_role_breezy, "Breezy Weather", "LGPL-3.0", null, "https://github.com/breezy-weather/breezy-weather"),
            Credit(R.string.ack_role_tasks, "Tasks.org", "GPL-3.0", null, "https://github.com/tasks/tasks"),
            Credit(R.string.ack_role_untis, "WebUntis", null, R.string.ack_license_service, "https://www.webuntis.com"),
            Credit(R.string.ack_role_lumo, "Lumo (Proton AG)", null, R.string.ack_license_service, "https://lumo.proton.me"),
            Credit(R.string.ack_role_openrouter, "OpenRouter", null, R.string.ack_license_service, "https://openrouter.ai"),
            Credit(R.string.ack_role_online, "Odesli (song.link), Genius, Lingva", null, R.string.ack_license_services, "https://odesli.co"),
        ),
    )

    SettingsScreenScaffold(
        title = stringResource(R.string.settings_acknowledgments),
        onBackClick = onBackClick,
        modifier = modifier
    ) {
        sections.forEach { (label, items) ->
            SettingsSectionLabel(stringResource(label))
            SettingsGroup {
                items.forEachIndexed { i, q ->
                    if (i > 0) SettingsDivider()
                    SettingsItem(title = q.name, subtitle = stringResource(q.role) + " · " + (q.license ?: stringResource(q.licenseRes!!)), onClick = { context.launchUrl(q.url) })
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }

        androidx.compose.material3.Text(
            text = stringResource(R.string.ack_disclaimer),
            style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
            color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = androidx.compose.ui.Modifier.padding(horizontal = 16.dp),
        )
        Spacer(modifier = Modifier.height(24.dp))
    }
}
