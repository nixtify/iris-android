package com.anisync.android.presentation.settings.ai

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.anisync.android.R
import com.anisync.android.presentation.settings.SettingsBlock
import com.anisync.android.presentation.settings.SettingsGroup
import com.anisync.android.presentation.settings.SettingsItem
import com.anisync.android.presentation.settings.SettingsSectionLabel
import kotlinx.coroutines.launch
import org.stypox.dicio.iris.lumo.LumoPhase
import org.stypox.dicio.iris.lumo.LumoSession

/**
 * Lumo (Proton), the provider that uses your own Lumo web session. Iris keeps one hidden web page open, you sign in once
 * on Proton's page, and Iris sends your question through it. There is no key, and Proton's terms and limits for Lumo
 * apply. Shown instead of the OpenRouter settings when Lumo is the chosen provider.
 */
@Composable
fun LumoSettings(state: AiProviderUiState, viewModel: AiProviderViewModel, onSignIn: () -> Unit) {
    val connection by LumoSession.connection.collectAsStateWithLifecycle()
    val phase by LumoSession.phase.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    SettingsSectionLabel(stringResource(R.string.ai_section_lumo))
    SettingsGroup {
        SettingsItem(
            icon = Icons.Outlined.AutoAwesome,
            title = stringResource(R.string.lumo_status),
            subtitle = when {
                !state.enabled -> stringResource(R.string.lumo_status_off)
                connection.error != null -> stringResource(R.string.lumo_status_error, connection.error ?: "")
                connection.pageReady -> stringResource(R.string.lumo_status_ready)
                else -> stringResource(R.string.lumo_status_waiting)
            },
            onClick = {},
            enabled = false,
        )
        SettingsBlock {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.lumo_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (busy || phase != LumoPhase.IDLE) LinearProgressIndicator(Modifier.fillMaxWidth())
                Button(onClick = { LumoSession.openLogin(); onSignIn() }, enabled = state.enabled) {
                    Text(stringResource(R.string.lumo_sign_in))
                }
                OutlinedButton(
                    enabled = state.enabled && !busy && phase == LumoPhase.IDLE,
                    onClick = {
                        busy = true
                        scope.launch {
                            message = try {
                                if (LumoSession.test()) "ok" else "fail"
                            } catch (e: Exception) { "fail" }
                            busy = false
                        }
                    },
                ) { Text(stringResource(R.string.lumo_test)) }
                OutlinedButton(
                    enabled = state.enabled && !busy,
                    onClick = { scope.launch { runCatching { LumoSession.newConversation() }; message = "" } },
                ) { Text(stringResource(R.string.lumo_new_chat)) }
                OutlinedButton(onClick = { LumoSession.reload() }, enabled = state.enabled) { Text(stringResource(R.string.lumo_reload)) }
                OutlinedButton(
                    enabled = !busy,
                    onClick = { scope.launch { runCatching { LumoSession.clearLocalWebData() }; message = "" } },
                ) { Text(stringResource(R.string.lumo_clear)) }
                when (message) {
                    "ok" -> Text(stringResource(R.string.lumo_test_ok), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
                    "fail" -> Text(stringResource(R.string.lumo_test_failed), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}
