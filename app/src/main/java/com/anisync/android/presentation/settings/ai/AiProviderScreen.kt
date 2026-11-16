package com.anisync.android.presentation.settings.ai

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.anisync.android.R
import org.stypox.dicio.iris.provider.CloudProviderId
import androidx.compose.animation.togetherWith
import com.anisync.android.presentation.settings.SettingsBlock
import com.anisync.android.presentation.settings.SettingsGroup
import com.anisync.android.presentation.settings.SettingsItem
import com.anisync.android.presentation.settings.SettingsScreenScaffold
import com.anisync.android.presentation.settings.SettingsSectionLabel
import com.anisync.android.presentation.settings.SwitchSettingsItem
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.QuestionAnswer

/**
 * AI assistant: the optional online AI for questions Iris cannot answer on the phone. Off by default; the user
 * turns it on, confirms where text is sent, and adds their own OpenRouter key. Nothing is sent otherwise.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiProviderScreen(
    onBackClick: () -> Unit,
    onOpenLumoSignIn: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: AiProviderViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var modelSheet by rememberSaveable { mutableStateOf(false) }
    var providerSheet by rememberSaveable { mutableStateOf(false) }
    var keyText by rememberSaveable { mutableStateOf("") }
    var keyDialog by rememberSaveable { mutableStateOf(false) }
    var customDialog by rememberSaveable { mutableStateOf(false) }
    var cUrl by rememberSaveable { mutableStateOf("") }
    var cModel by rememberSaveable { mutableStateOf("") }
    var cKey by rememberSaveable { mutableStateOf("") }

    SettingsScreenScaffold(
        title = stringResource(R.string.ai_title),
        onBackClick = onBackClick,
        modifier = modifier,
    ) {
        SettingsSectionLabel(stringResource(R.string.ai_section_online))
        SettingsGroup {
            SwitchSettingsItem(
                icon = Icons.Outlined.AutoAwesome,
                title = stringResource(R.string.ai_enable),
                subtitle = stringResource(R.string.ai_enable_desc),
                checked = state.enabled,
                onCheckedChange = viewModel::setEnabled,
            )
            SwitchSettingsItem(
                icon = Icons.Outlined.PrivacyTip,
                title = stringResource(R.string.ai_consent),
                subtitle = stringResource(R.string.ai_consent_desc),
                checked = state.consent,
                onCheckedChange = viewModel::setConsent,
            )
        }

        SettingsSectionLabel(stringResource(R.string.ai_section_routing))
        SettingsGroup {
            val context = androidx.compose.ui.platform.LocalContext.current
            var knowledge by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(org.stypox.dicio.iris.provider.IrisCloudPreferences.knowledgeToAi(context)) }
            var followUps by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(org.stypox.dicio.iris.provider.IrisCloudPreferences.followUpsToAi(context)) }
            SwitchSettingsItem(
                icon = Icons.Outlined.Search,
                title = stringResource(R.string.ai_knowledge_title),
                subtitle = stringResource(R.string.ai_knowledge_desc),
                checked = knowledge,
                onCheckedChange = { knowledge = it; org.stypox.dicio.iris.provider.IrisCloudPreferences.setKnowledgeToAi(context, it) },
            )
            SwitchSettingsItem(
                icon = Icons.Outlined.QuestionAnswer,
                title = stringResource(R.string.ai_followups_title),
                subtitle = stringResource(R.string.ai_followups_desc),
                checked = followUps,
                onCheckedChange = { followUps = it; org.stypox.dicio.iris.provider.IrisCloudPreferences.setFollowUpsToAi(context, it) },
            )
            var talk by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(org.stypox.dicio.iris.provider.IrisCloudPreferences.conversationsToAi(context)) }
            SwitchSettingsItem(
                icon = Icons.Outlined.QuestionAnswer,
                title = stringResource(R.string.ai_conversations_title),
                subtitle = stringResource(R.string.ai_conversations_desc),
                checked = talk,
                onCheckedChange = { talk = it; org.stypox.dicio.iris.provider.IrisCloudPreferences.setConversationsToAi(context, it) },
            )
        }

        ResearchSettings(onOpenLumoSignIn)

        SettingsSectionLabel(stringResource(R.string.ai_section_organize))
        SettingsGroup {
            val context = androidx.compose.ui.platform.LocalContext.current
            var organize by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(org.stypox.dicio.iris.provider.IrisCloudPreferences.aiOrganize(context)) }
            var confirm by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(org.stypox.dicio.iris.provider.IrisCloudPreferences.aiOrganizeConfirm(context)) }
            var newLists by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(org.stypox.dicio.iris.provider.IrisCloudPreferences.aiNewLists(context)) }
            var rules by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(org.stypox.dicio.iris.provider.IrisCloudPreferences.aiRules(context)) }
            var rulesDialog by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
            SwitchSettingsItem(
                icon = Icons.Outlined.AutoAwesome,
                title = stringResource(R.string.ai_organize_title),
                subtitle = stringResource(R.string.ai_organize_desc),
                checked = organize,
                onCheckedChange = { organize = it; org.stypox.dicio.iris.provider.IrisCloudPreferences.setAiOrganize(context, it) },
            )
            SwitchSettingsItem(
                icon = Icons.Outlined.PrivacyTip,
                title = stringResource(R.string.ai_organize_confirm_title),
                subtitle = stringResource(R.string.ai_organize_confirm_desc),
                checked = confirm,
                onCheckedChange = { confirm = it; org.stypox.dicio.iris.provider.IrisCloudPreferences.setAiOrganizeConfirm(context, it) },
            )
            SwitchSettingsItem(
                icon = Icons.Outlined.Memory,
                title = stringResource(R.string.ai_new_lists_title),
                subtitle = stringResource(R.string.ai_new_lists_desc),
                checked = newLists,
                onCheckedChange = { newLists = it; org.stypox.dicio.iris.provider.IrisCloudPreferences.setAiNewLists(context, it) },
            )
            SettingsItem(
                icon = Icons.Outlined.Search,
                title = stringResource(R.string.ai_rules_title),
                subtitle = rules.ifBlank { stringResource(R.string.ai_rules_desc) },
                onClick = { rulesDialog = true },
            )
            if (rulesDialog) {
                var draft by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(rules) }
                com.anisync.android.presentation.settings.components.IrisDialog(
                    title = stringResource(R.string.ai_rules_title),
                    confirmLabel = stringResource(R.string.ai_rules_save), cancelLabel = stringResource(android.R.string.cancel),
                    confirmEnabled = true,
                    onConfirm = { rules = draft.take(600); org.stypox.dicio.iris.provider.IrisCloudPreferences.setAiRules(context, rules); rulesDialog = false },
                    onDismiss = { rulesDialog = false },
                ) { com.anisync.android.presentation.settings.components.IrisTextField(draft, { draft = it.take(600) }, stringResource(R.string.ai_rules_hint)) }
            }
        }

        SettingsSectionLabel(stringResource(R.string.ai_section_provider))
        SettingsGroup {
            SettingsItem(
                icon = Icons.Outlined.AutoAwesome,
                title = stringResource(R.string.ai_provider),
                subtitle = providerName(state.provider),
                onClick = { providerSheet = true },
            )
        }

        // Only the chosen provider's settings are shown; they change when another provider is picked.
        androidx.compose.animation.AnimatedContent(
            targetState = state.provider,
            transitionSpec = {
                (androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(220, delayMillis = 60)) +
                    androidx.compose.animation.slideInVertically(androidx.compose.animation.core.spring(0.8f, 380f)) { it / 8 })
                    .togetherWith(androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(120)))
            },
            label = "provider-settings",
        ) { provider ->
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when (provider) {
                    CloudProviderId.OPENROUTER -> {
            SettingsSectionLabel(stringResource(R.string.ai_section_openrouter))
            SettingsGroup {
                SettingsItem(
                    icon = Icons.Outlined.Key,
                    title = stringResource(R.string.ai_key_label),
                    subtitle = stringResource(if (state.hasKey) R.string.ai_key_saved else R.string.ai_key_missing),
                    onClick = { keyDialog = true },
                    trailingContent = {
                        if (state.hasKey) androidx.compose.material3.IconButton(onClick = viewModel::clearKey) { Icon(Icons.Outlined.Delete, stringResource(R.string.ai_key_remove)) }
                    },
                )
                SettingsItem(
                    icon = Icons.Outlined.Memory,
                    title = stringResource(R.string.ai_model),
                    subtitle = state.model.ifBlank { stringResource(R.string.ai_model_none) },
                    onClick = { modelSheet = true; viewModel.loadModels() },
                    enabled = state.hasKey,
                )
                SwitchSettingsItem(
                    icon = Icons.Outlined.Payments,
                    title = stringResource(R.string.ai_allow_paid),
                    subtitle = stringResource(R.string.ai_allow_paid_desc),
                    checked = state.allowPaid,
                    onCheckedChange = viewModel::setAllowPaid,
                )
                SwitchSettingsItem(
                    icon = Icons.Outlined.Key,
                    title = stringResource(R.string.ai_deny_collection),
                    subtitle = stringResource(R.string.ai_deny_collection_desc),
                    checked = state.denyDataCollection,
                    onCheckedChange = viewModel::setDenyDataCollection,
                )
            }
                    }
                    CloudProviderId.CUSTOM -> {
                        SettingsSectionLabel(stringResource(R.string.ai_provider_custom))
                        SettingsGroup {
                            SettingsItem(
                                icon = Icons.Outlined.Memory,
                                title = state.customModel.ifBlank { stringResource(R.string.ai_custom_setup) },
                                subtitle = state.customUrl.ifBlank { null },
                                onClick = { customDialog = true },
                            )
                        }
                    }
                    CloudProviderId.LUMO -> LumoSettings(state, viewModel, onOpenLumoSignIn)
                    CloudProviderId.VENICE -> VeniceSettings(state, viewModel)
                }
            }
        }
    }

    if (keyDialog) {
        com.anisync.android.presentation.settings.components.IrisDialog(
            title = stringResource(R.string.ai_key_label),
            confirmLabel = stringResource(R.string.ai_key_save), cancelLabel = stringResource(android.R.string.cancel),
            confirmEnabled = keyText.isNotBlank(),
            onConfirm = { viewModel.saveKey(keyText); keyText = ""; keyDialog = false },
            onDismiss = { keyDialog = false },
        ) {
            com.anisync.android.presentation.settings.components.IrisTextField(keyText, { keyText = it }, stringResource(R.string.ai_key_label), secret = true, isError = state.keyError)
            if (state.keyError) Text(stringResource(R.string.ai_key_invalid), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
    }
    if (customDialog) {
        com.anisync.android.presentation.settings.components.IrisDialog(
            title = stringResource(R.string.ai_provider_custom),
            confirmLabel = stringResource(R.string.ai_key_save), cancelLabel = stringResource(android.R.string.cancel),
            confirmEnabled = cUrl.isNotBlank() && cModel.isNotBlank(),
            onConfirm = { viewModel.saveCustom(cUrl, cModel, cKey); cKey = ""; customDialog = false },
            onDismiss = { customDialog = false },
        ) {
            com.anisync.android.presentation.settings.components.IrisTextField(cUrl, { cUrl = it }, stringResource(R.string.ai_custom_url), isError = state.customError)
            com.anisync.android.presentation.settings.components.IrisTextField(cModel, { cModel = it }, stringResource(R.string.ai_model))
            com.anisync.android.presentation.settings.components.IrisTextField(cKey, { cKey = it }, stringResource(R.string.ai_key_label), secret = true)
        }
    }

    if (providerSheet) {
        ModalBottomSheet(onDismissRequest = { providerSheet = false }, sheetState = rememberModalBottomSheetState()) {
            Column(Modifier.padding(horizontal = 8.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                CloudProviderId.entries.forEach { p ->
                    val available = true
                    SettingsItem(
                        icon = Icons.Outlined.AutoAwesome,
                        title = providerName(p),
                        subtitle = stringResource(when (p) { CloudProviderId.OPENROUTER -> R.string.ai_provider_openrouter_desc; CloudProviderId.CUSTOM -> R.string.ai_provider_custom_desc; CloudProviderId.VENICE -> R.string.ai_provider_venice_desc; else -> R.string.ai_provider_lumo_desc }),
                        enabled = available,
                        onClick = { viewModel.setProvider(p); providerSheet = false },
                        trailingContent = {
                            if (p == state.provider) Icon(Icons.Filled.CheckCircle, null, tint = MaterialTheme.colorScheme.primary)
                        },
                    )
                }
            }
        }
    }

    if (modelSheet) {
        ModalBottomSheet(onDismissRequest = { modelSheet = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            Column(Modifier.padding(horizontal = 8.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                when {
                    state.modelsLoading -> LinearProgressIndicator(Modifier.fillMaxWidth().padding(16.dp))
                    state.modelsFailed -> Text(stringResource(R.string.ai_models_failed), Modifier.padding(16.dp), color = MaterialTheme.colorScheme.error)
                    else -> {
                        val shown = state.models.filter { state.allowPaid || it.free }.take(60)
                        if (shown.isEmpty()) Text(stringResource(R.string.ai_models_empty), Modifier.padding(16.dp))
                        shown.forEach { m ->
                            SettingsItem(
                                title = m.name,
                                subtitle = m.label(),
                                onClick = { viewModel.selectModel(m); modelSheet = false },
                                trailingContent = {
                                    if (m.id == state.model) Icon(Icons.Filled.CheckCircle, null, tint = MaterialTheme.colorScheme.primary)
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun providerName(p: CloudProviderId): String = stringResource(
    when (p) {
        CloudProviderId.OPENROUTER -> R.string.ai_provider_openrouter
        CloudProviderId.LUMO -> R.string.ai_provider_lumo
        CloudProviderId.CUSTOM -> R.string.ai_provider_custom
        CloudProviderId.VENICE -> R.string.ai_provider_venice
    }
)
