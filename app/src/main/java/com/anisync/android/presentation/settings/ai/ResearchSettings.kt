package com.anisync.android.presentation.settings.ai

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import org.stypox.dicio.iris.lumo.LumoOptions
import org.stypox.dicio.iris.provider.CloudProviderId
import org.stypox.dicio.iris.provider.IrisCloudPreferences

/**
 * The research AI: an optional, stronger model only for knowledge questions. It uses the chosen provider's own key and address;
 * here only the provider and the model are picked.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ResearchSettings(onOpenLumoSignIn: () -> Unit) {
    val context = LocalContext.current
    var provider by remember { mutableStateOf(IrisCloudPreferences.researchProvider(context)) }
    var model by remember { mutableStateOf(IrisCloudPreferences.researchModel(context)) }
    var providerSheet by remember { mutableStateOf(false) }
    var modelDialog by remember { mutableStateOf(false) }
    var lumoSheet by remember { mutableStateOf(false) }
    fun save(p: CloudProviderId?, m: String) {
        runCatching { IrisCloudPreferences.setResearch(context, p, m) }.onSuccess { provider = p; model = m }
    }

    SettingsSectionLabel(stringResource(R.string.ai_section_research))
    SettingsGroup {
        SettingsItem(
            icon = Icons.Outlined.Search,
            title = stringResource(R.string.ai_research_provider),
            subtitle = provider?.let { researchProviderName(it) } ?: stringResource(R.string.ai_research_off),
            onClick = { providerSheet = true },
        )
        if (provider != null) {
            SettingsItem(
                icon = Icons.Outlined.Memory,
                title = stringResource(R.string.ai_research_model),
                subtitle = model.ifBlank { stringResource(R.string.ai_research_model_default) },
                onClick = { if (provider == CloudProviderId.LUMO) lumoSheet = true else modelDialog = true },
            )
        }
        if (provider == CloudProviderId.LUMO) {
            SettingsItem(icon = Icons.Outlined.Key, title = stringResource(R.string.ai_research_lumo_sign_in), subtitle = stringResource(R.string.ai_research_lumo_sign_in_desc), onClick = onOpenLumoSignIn)
        }
    }
    androidx.compose.material3.Text(
        stringResource(if (provider == CloudProviderId.VENICE) R.string.ai_research_venice_note else R.string.ai_research_explain_desc),
        Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    if (providerSheet) {
        ModalBottomSheet(onDismissRequest = { providerSheet = false }, sheetState = rememberModalBottomSheetState()) {
            Column(Modifier.padding(horizontal = 8.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                (listOf<CloudProviderId?>(null) + CloudProviderId.entries).forEach { p ->
                    SettingsItem(
                        title = p?.let { researchProviderName(it) } ?: stringResource(R.string.ai_research_off),
                        subtitle = if (p == null) stringResource(R.string.ai_research_off_desc) else null,
                        onClick = { save(p, if (p == CloudProviderId.LUMO) "lumo-max:thinking" else ""); providerSheet = false },
                        trailingContent = { if (p == provider) Icon(Icons.Filled.CheckCircle, null, tint = MaterialTheme.colorScheme.primary) },
                    )
                }
            }
        }
    }
    if (lumoSheet) {
        ModalBottomSheet(onDismissRequest = { lumoSheet = false }, sheetState = rememberModalBottomSheetState()) {
            Column(Modifier.padding(horizontal = 8.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                LumoOptions.presets.forEach { c ->
                    val id = c.model + ":" + c.response
                    SettingsItem(
                        title = id,
                        onClick = { save(CloudProviderId.LUMO, id); lumoSheet = false },
                        trailingContent = { if (id == model) Icon(Icons.Filled.CheckCircle, null, tint = MaterialTheme.colorScheme.primary) },
                    )
                }
            }
        }
    }
    if (modelDialog) {
        var draft by remember { mutableStateOf(model) }
        com.anisync.android.presentation.settings.components.IrisDialog(
            title = stringResource(R.string.ai_research_model),
            confirmLabel = stringResource(R.string.ai_key_save), cancelLabel = stringResource(android.R.string.cancel),
            confirmEnabled = true,
            onConfirm = { save(provider, draft.trim()); modelDialog = false },
            onDismiss = { modelDialog = false },
        ) { com.anisync.android.presentation.settings.components.IrisTextField(draft, { draft = it.take(200) }, stringResource(R.string.ai_research_model_hint)) }
    }
}

@Composable
private fun researchProviderName(p: CloudProviderId): String = stringResource(
    when (p) {
        CloudProviderId.OPENROUTER -> R.string.ai_provider_openrouter
        CloudProviderId.LUMO -> R.string.ai_provider_lumo
        CloudProviderId.CUSTOM -> R.string.ai_provider_custom
        CloudProviderId.VENICE -> R.string.ai_provider_venice
    },
)
