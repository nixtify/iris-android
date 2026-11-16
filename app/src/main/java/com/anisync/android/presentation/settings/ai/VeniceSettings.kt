package com.anisync.android.presentation.settings.ai

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.anisync.android.R
import com.anisync.android.presentation.settings.SettingsGroup
import com.anisync.android.presentation.settings.SettingsItem
import com.anisync.android.presentation.settings.SettingsSectionLabel
import com.anisync.android.presentation.settings.SwitchSettingsItem
import com.anisync.android.presentation.settings.components.IrisDialog
import com.anisync.android.presentation.settings.components.IrisTextField

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VeniceSettings(state: AiProviderUiState, viewModel: AiProviderViewModel) {
    val context = LocalContext.current
    // API keys must not be saved into the Activity's saved instance state.
    var key by remember { mutableStateOf("") }
    var keyDialog by remember { mutableStateOf(false) }
    var models by remember { mutableStateOf(false) }

    SettingsSectionLabel(stringResource(R.string.ai_provider_venice))
    SettingsGroup {
        SwitchSettingsItem(icon = Icons.Outlined.PrivacyTip, title = stringResource(R.string.venice_consent),
            subtitle = stringResource(R.string.venice_consent_detail), checked = state.veniceConsent, onCheckedChange = viewModel::setVeniceConsent)
        SettingsItem(icon = Icons.AutoMirrored.Outlined.OpenInNew, title = stringResource(R.string.venice_account), subtitle = stringResource(R.string.venice_account_detail),
            onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://venice.ai/settings/api"))) })
        SettingsItem(icon = Icons.Outlined.Key, title = stringResource(R.string.ai_key_label),
            subtitle = stringResource(if (state.veniceHasKey) R.string.ai_key_saved else R.string.ai_key_missing), onClick = { keyDialog = true },
            trailingContent = { if (state.veniceHasKey) IconButton(onClick = viewModel::clearVeniceKey) { Icon(Icons.Outlined.Delete, stringResource(R.string.ai_key_remove)) } })
        SettingsItem(icon = Icons.Outlined.Memory, title = stringResource(R.string.ai_model), subtitle = state.veniceModel,
            enabled = state.veniceHasKey && !state.veniceBusy, onClick = { models = true; viewModel.loadVeniceModels() })
        SettingsItem(icon = Icons.Outlined.PrivacyTip, title = stringResource(R.string.venice_verify),
            subtitle = stringResource(if (state.veniceTrust.isBlank()) R.string.venice_trust_missing else R.string.venice_trust_saved),
            enabled = state.veniceHasKey && !state.veniceBusy, onClick = viewModel::inspectVenice,
            trailingContent = { if (state.veniceTrust.isNotBlank()) IconButton(onClick = viewModel::clearVeniceTrust) { Icon(Icons.Outlined.Delete, stringResource(R.string.venice_forget_trust)) } })
    }
    if (state.veniceBusy) LinearProgressIndicator(Modifier.fillMaxWidth())
    if (state.veniceFailed) Text(stringResource(R.string.venice_failed), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
    Text(stringResource(R.string.venice_privacy_scope), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

    if (keyDialog) IrisDialog(
        title = stringResource(R.string.ai_key_label), confirmLabel = stringResource(R.string.ai_key_save), cancelLabel = stringResource(android.R.string.cancel),
        confirmEnabled = key.isNotBlank(),
        onConfirm = { if (viewModel.saveVeniceKey(key)) { key = ""; keyDialog = false } },
        onDismiss = { key = ""; keyDialog = false },
    ) {
        IrisTextField(key, { key = it }, stringResource(R.string.ai_key_label), secret = true, isError = state.veniceKeyError)
        if (state.veniceKeyError) Text(stringResource(R.string.ai_key_invalid), color = MaterialTheme.colorScheme.error)
    }

    if (models) ModalBottomSheet(onDismissRequest = { models = false }, sheetState = rememberModalBottomSheetState()) {
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 480.dp).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (state.veniceBusy) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            if (state.veniceFailed) item { Text(stringResource(R.string.venice_failed), color = MaterialTheme.colorScheme.error) }
            if (!state.veniceBusy && state.veniceModels.isEmpty()) item { Text(stringResource(R.string.venice_models_empty)) }
            items(state.veniceModels) { model ->
                SettingsItem(title = model.name, subtitle = model.id, onClick = { viewModel.selectVeniceModel(model.id); models = false })
            }
        }
    }

    state.veniceInspection?.let { identity ->
        IrisDialog(title = stringResource(R.string.venice_trust_title), confirmLabel = stringResource(R.string.venice_trust_approve), cancelLabel = stringResource(android.R.string.cancel), confirmEnabled = true,
            onConfirm = viewModel::trustVeniceInspection, onDismiss = viewModel::dismissVeniceInspection) {
            Text(stringResource(R.string.venice_trust_explanation), style = MaterialTheme.typography.bodySmall)
            Text(identity.model, style = MaterialTheme.typography.titleSmall)
            androidx.compose.foundation.text.selection.SelectionContainer {
                Text(identity.fingerprint, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
            }
            Text(stringResource(R.string.venice_measurements), style = MaterialTheme.typography.titleSmall)
            androidx.compose.foundation.text.selection.SelectionContainer {
                Text("MRTD: ${identity.mrtd}\n" + identity.rtmrs.mapIndexed { i, value -> "RTMR$i: $value" }.joinToString("\n"),
                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
