package com.anisync.android.presentation.settings.ai

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.NetworkCheck
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.iris.agent.AiConsent
import app.iris.agent.KeyState
import com.anisync.android.R
import com.anisync.android.presentation.settings.SettingsBlock
import com.anisync.android.presentation.settings.SettingsGroup
import com.anisync.android.presentation.settings.SettingsItem
import com.anisync.android.presentation.settings.SwitchSettingsItem
import com.anisync.android.presentation.settings.components.IrisDialog
import com.anisync.android.presentation.settings.components.IrisTextField
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.stypox.dicio.iris.lumo.LumoOptions
import org.stypox.dicio.iris.lumo.LumoPhase
import org.stypox.dicio.iris.lumo.LumoSession
import org.stypox.dicio.iris.provider.CloudProviderId
import org.stypox.dicio.iris.provider.IrisCloudPreferences
import org.stypox.dicio.iris.provider.VeniceModel
import org.stypox.dicio.iris.provider.VenicePrivacy

/**
 * What a provider needs before it can answer: a key, a server address, a sign-in, an approval. [setup]: only what is needed to get going, and
 * before the user's yes ([AiProviderUiState.online]) nothing that would ask the provider anything.
 */
@Composable
internal fun ProviderAccess(p: CloudProviderId, state: AiProviderUiState, viewModel: AiProviderViewModel, onLumoPage: () -> Unit, setup: Boolean = false,
    open: (AiSheet) -> Unit) {
    val context = LocalContext.current
    when (p) {
        CloudProviderId.OPENROUTER -> {
            KeyItem(stringResource(R.string.ai_key_openrouter), state.hasKey, state.checkOf(p), viewModel::checkKey, onClick = { open(AiSheet.OPENROUTER_KEY) }, onRemove = viewModel::clearKey)
            if (!setup) ConnectionCheck(p, state, viewModel, ready = state.hasKey)
        }
        CloudProviderId.CUSTOM -> {
            SettingsItem(icon = Icons.Outlined.Dns, title = stringResource(R.string.ai_custom_server),
                subtitle = state.customUrl.ifBlank { stringResource(R.string.ai_custom_setup) }, onClick = { open(AiSheet.CUSTOM) })
            // a server may do without a key; a new address starts without the old one's
            if (state.customUrl.isNotBlank()) KeyItem(stringResource(R.string.ai_key_label), state.customKeySet, state.checkOf(p), viewModel::checkKey, onClick = { open(AiSheet.CUSTOM) },
                onRemove = viewModel::clearCustomKey, missing = R.string.ai_custom_key_missing)
            if (!setup) ConnectionCheck(p, state, viewModel, ready = state.customUrl.isNotBlank() && viewModel.agreed(p, AiConsent.Use.RESEARCH))
        }
        CloudProviderId.VENICE -> {
            KeyItem(stringResource(R.string.venice_key), state.veniceHasKey, state.checkOf(p), viewModel::checkKey, onClick = { open(AiSheet.VENICE_KEY) }, onRemove = viewModel::clearVeniceKey)
            if (!state.veniceHasKey) SettingsItem(icon = Icons.AutoMirrored.Outlined.OpenInNew, title = stringResource(R.string.venice_account), subtitle = stringResource(R.string.venice_account_detail),
                onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://venice.ai/settings/api"))) })
            if (setup && !state.online) return
            SettingsItem(icon = Icons.Outlined.Memory, title = stringResource(R.string.ai_model), subtitle = if (state.veniceModel.isBlank()) stringResource(R.string.ai_model_none) else veniceModelName(state.veniceModel) + " · " + privacyName(state.venicePrivacy),
                enabled = state.veniceHasKey && !state.veniceBusy, onClick = { open(AiSheet.VENICE_MODELS); viewModel.loadVeniceModels() })
            if (state.venicePrivacy == VenicePrivacy.E2EE) {
                SettingsItem(icon = Icons.Outlined.VerifiedUser, title = stringResource(R.string.venice_verify),
                    subtitle = stringResource(if (state.veniceTrust.isBlank()) R.string.venice_trust_missing else R.string.venice_trust_saved),
                    enabled = state.veniceHasKey && !state.veniceBusy, onClick = viewModel::inspectVenice,
                    trailingContent = { if (state.veniceTrust.isNotBlank()) IconButton(onClick = viewModel::clearVeniceTrust) { Icon(Icons.Outlined.Delete, stringResource(R.string.venice_forget_trust)) } })
            } else if (state.veniceModel.isNotBlank() && !setup) {
                if (state.veniceReasoningChoices.isNotEmpty())
                    SettingsItem(icon = Icons.Outlined.Psychology, title = stringResource(R.string.venice_reasoning),
                        subtitle = reasoningName(state.veniceReasoning, state.veniceDefaultEffort), onClick = { open(AiSheet.VENICE_REASONING) })
                SettingsBlock {
                    Text(stringResource(when {
                        state.venicePrivacy == VenicePrivacy.PRIVATE -> R.string.venice_note_private
                        state.veniceAnonymized -> R.string.venice_note_anonymized
                        else -> R.string.venice_note_anonymized_off
                    }), style = MaterialTheme.typography.bodySmall,
                        color = if (state.venicePrivacy == VenicePrivacy.ANONYMIZED && !state.veniceAnonymized) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (!setup) SwitchSettingsItem(icon = Icons.Outlined.Public, title = stringResource(R.string.venice_anonymized), subtitle = stringResource(R.string.venice_anonymized_detail),
                checked = state.veniceAnonymized, onCheckedChange = viewModel::setVeniceAnonymized)
            // the yes in setup covers the bill
            if (!setup || !state.veniceConsent) SwitchSettingsItem(icon = Icons.Outlined.Payments, title = stringResource(R.string.venice_consent), subtitle = stringResource(R.string.venice_consent_detail),
                checked = state.veniceConsent, onCheckedChange = viewModel::setVeniceConsent)
            if (state.veniceBusy) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (state.veniceFailed) SettingsBlock { Text(stringResource(R.string.venice_failed), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        }
        CloudProviderId.LUMO -> {
            if (setup && !state.online) return
            val connection by LumoSession.connection.collectAsStateWithLifecycle()
            SettingsItem(icon = Icons.Outlined.Link, title = stringResource(R.string.lumo_status),
                subtitle = stringResource(when {
                    connection.error != null && connection.error != "login" && connection.error != "loading" -> R.string.cloud_session_failed
                    connection.pageReady -> R.string.lumo_status_ready
                    else -> R.string.lumo_status_waiting
                }),
                // ready: show the page; otherwise straight to Proton's sign-in
                onClick = { if (!connection.pageReady) LumoSession.openLogin(); onLumoPage() })
            if (!setup) LumoManage(state, viewModel, onLumoPage)
        }
    }
}

/** The assistant's model and the provider's own choices. */
@Composable
internal fun ProviderModel(p: CloudProviderId, state: AiProviderUiState, viewModel: AiProviderViewModel, open: (AiSheet) -> Unit) {
    when (p) {
        CloudProviderId.OPENROUTER -> {
            SettingsItem(icon = Icons.Outlined.Memory, title = stringResource(R.string.ai_model), subtitle = state.model.ifBlank { stringResource(R.string.ai_model_none) },
                enabled = state.hasKey, onClick = { open(AiSheet.OPENROUTER_MODELS); viewModel.loadModels() })
            SwitchSettingsItem(icon = Icons.Outlined.Payments, title = stringResource(R.string.ai_allow_paid), subtitle = stringResource(R.string.ai_allow_paid_desc),
                checked = state.allowPaid, onCheckedChange = viewModel::setAllowPaid)
            SwitchSettingsItem(icon = Icons.Outlined.PrivacyTip, title = stringResource(R.string.ai_deny_collection), subtitle = stringResource(R.string.ai_deny_collection_desc),
                checked = state.denyDataCollection, onCheckedChange = viewModel::setDenyDataCollection)
        }
        // the model itself is part of the server settings
        CloudProviderId.CUSTOM -> SwitchSettingsItem(icon = Icons.Outlined.Build, title = stringResource(R.string.ai_custom_tools), subtitle = stringResource(R.string.ai_custom_tools_desc),
            checked = state.customTools, onCheckedChange = viewModel::setCustomTools)
        CloudProviderId.VENICE -> Unit // model and approval are part of the access above
        CloudProviderId.LUMO -> {
            val connection by LumoSession.connection.collectAsStateWithLifecycle()
            SettingsItem(icon = Icons.Outlined.Memory, title = stringResource(R.string.ai_model), subtitle = lumoModelName(state.lumoModel),
                enabled = !state.lumoApplying, onClick = { open(AiSheet.LUMO_MODEL) })
            SettingsItem(icon = Icons.Outlined.Psychology, title = stringResource(R.string.cloud_response), subtitle = lumoResponseName(state.lumoResponse),
                enabled = !state.lumoApplying, onClick = { open(AiSheet.LUMO_RESPONSE) })
            if (state.lumoApplying) LinearProgressIndicator(Modifier.fillMaxWidth())
            else if (state.lumoApplied != null && !LumoOptions.confirmed(state.lumoModel, state.lumoResponse, connection.pageReady, connection.controls))
                SettingsBlock { Text(stringResource(R.string.cloud_choice_pending), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}

/** The research AI's model: Lumo's model and mode, the approved Venice model, or a model id. */
@Composable
internal fun ResearchModel(p: CloudProviderId, state: AiProviderUiState, open: (AiSheet) -> Unit) {
    when (p) {
        CloudProviderId.VENICE -> {
            // a model of its own without E2EE (e.g. a bigger one that thinks), or the assistant's model
            SettingsItem(icon = Icons.Outlined.Memory, title = stringResource(R.string.ai_research_model),
                subtitle = state.researchModel.ifBlank { stringResource(R.string.venice_research_same) }, onClick = { open(AiSheet.VENICE_RESEARCH_MODELS) })
            if (state.researchModel.isNotBlank() && state.researchReasoningChoices.isNotEmpty())
                SettingsItem(icon = Icons.Outlined.Psychology, title = stringResource(R.string.venice_research_reasoning),
                    subtitle = reasoningName(state.researchReasoning, state.researchDefaultEffort), onClick = { open(AiSheet.VENICE_RESEARCH_REASONING) })
        }
        CloudProviderId.LUMO -> SettingsItem(icon = Icons.Outlined.Memory, title = stringResource(R.string.ai_research_model),
            subtitle = lumoChoiceName(state.researchModel.ifBlank { "lumo-max:thinking" }), onClick = { open(AiSheet.RESEARCH_MODEL) })
        else -> SettingsItem(icon = Icons.Outlined.Memory, title = stringResource(R.string.ai_research_model),
            subtitle = state.researchModel.ifBlank { stringResource(R.string.ai_research_model_default) }, onClick = { open(AiSheet.RESEARCH_MODEL) })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ResearchModelSheet(state: AiProviderUiState, viewModel: AiProviderViewModel, onDone: () -> Unit) {
    val research = state.research ?: return onDone()
    if (research == CloudProviderId.LUMO) {
        val ids = LumoOptions.presets.map { it.model + ":" + it.response }
        ChoiceSheet(stringResource(R.string.ai_research_model), ids.map { it to lumoChoiceName(it) }, state.researchModel.ifBlank { "lumo-max:thinking" },
            { viewModel.setResearch(CloudProviderId.LUMO, it) }, onDone)
    } else {
        var draft by rememberSaveable { mutableStateOf(state.researchModel) }
        IrisDialog(title = stringResource(R.string.ai_research_model), confirmLabel = stringResource(R.string.ai_key_save), cancelLabel = stringResource(android.R.string.cancel),
            confirmEnabled = true, onConfirm = { viewModel.setResearch(research, draft.trim()); onDone() }, onDismiss = onDone) {
            IrisTextField(draft, { draft = it.take(200) }, stringResource(R.string.ai_research_model_hint))
        }
    }
}

/** The key's row: whether there is one, and below it what the provider said about it. */
@Composable
private fun KeyItem(title: String, saved: Boolean, check: KeyState?, onCheck: () -> Unit, onClick: () -> Unit, onRemove: () -> Unit, missing: Int = R.string.ai_key_missing) {
    SettingsItem(icon = Icons.Outlined.Key, title = title, subtitle = stringResource(if (saved) R.string.ai_key_saved else missing), onClick = onClick,
        trailingContent = { if (saved) IconButton(onClick = onRemove) { Icon(Icons.Outlined.Delete, stringResource(R.string.ai_key_remove)) } })
    if (saved) KeyResult(check, onCheck)
}

@Composable
private fun KeyResult(check: KeyState?, onCheck: () -> Unit) {
    val text = when (check) {
        null -> return
        KeyState.CHECKING -> R.string.setup_key_checking
        KeyState.VALID -> R.string.setup_key_valid
        KeyState.REFUSED -> R.string.setup_key_refused
        KeyState.NO_CREDIT -> R.string.setup_key_no_credit
        KeyState.OFFLINE -> R.string.setup_key_offline
        KeyState.UNCHECKED -> R.string.setup_key_unchecked
    }
    val wrong = check == KeyState.REFUSED || check == KeyState.NO_CREDIT || check == KeyState.OFFLINE
    SettingsBlock {
        // read out when it changes: the answer comes after the dialog is gone
        Text(stringResource(text), Modifier.testTag("key-result").semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodyMedium,
            color = if (wrong) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
        if (check.again) TextButton(onClick = onCheck) { Text(stringResource(R.string.setup_key_again)) }
    }
}

@Composable
internal fun OpenRouterKeyDialog(state: AiProviderUiState, viewModel: AiProviderViewModel, onSaved: () -> Unit, onDone: () -> Unit) {
    // API keys must not be saved into the Activity's saved instance state.
    var key by remember { mutableStateOf("") }
    IrisDialog(title = stringResource(R.string.ai_key_openrouter), confirmLabel = stringResource(R.string.ai_key_save), cancelLabel = stringResource(android.R.string.cancel),
        confirmEnabled = key.isNotBlank(), onConfirm = { if (viewModel.saveKey(key)) { key = ""; onDone(); onSaved() } }, onDismiss = onDone, secure = true) {
        IrisTextField(key, { key = it }, stringResource(R.string.ai_key_label), secret = true, isError = state.keyError, paste = true)
        if (state.keyError) Text(stringResource(R.string.ai_key_invalid), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun OpenRouterModelSheet(state: AiProviderUiState, viewModel: AiProviderViewModel, onDone: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDone, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.padding(horizontal = 8.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            when {
                state.modelsLoading -> LinearProgressIndicator(Modifier.fillMaxWidth().padding(16.dp))
                state.modelsFailed -> Text(stringResource(R.string.ai_models_failed), Modifier.padding(16.dp), color = MaterialTheme.colorScheme.error)
                else -> {
                    val shown = state.models.filter { state.allowPaid || it.free }.take(60)
                    if (shown.isEmpty()) Text(stringResource(R.string.ai_models_empty), Modifier.padding(16.dp))
                    shown.forEach { m ->
                        SettingsItem(title = m.name, subtitle = m.label(), onClick = { viewModel.selectModel(m); onDone() },
                            trailingContent = { if (m.id == state.model) Icon(Icons.Filled.CheckCircle, null, tint = MaterialTheme.colorScheme.primary) })
                    }
                }
            }
        }
    }
}

@Composable
internal fun CustomServerDialog(state: AiProviderUiState, viewModel: AiProviderViewModel, onDismiss: () -> Unit, onSaved: () -> Unit) {
    var url by rememberSaveable { mutableStateOf(state.customUrl) }
    var model by rememberSaveable { mutableStateOf(state.customModel) }
    var key by remember { mutableStateOf("") }
    IrisDialog(title = stringResource(R.string.ai_provider_custom), confirmLabel = stringResource(R.string.ai_key_save), cancelLabel = stringResource(android.R.string.cancel),
        confirmEnabled = url.isNotBlank() && model.isNotBlank(), onConfirm = { if (viewModel.saveCustom(url, model, key)) { key = ""; onSaved() } }, onDismiss = onDismiss, secure = true) {
        IrisTextField(url, { url = it }, stringResource(R.string.ai_custom_url), isError = state.customError)
        IrisTextField(model, { model = it }, stringResource(R.string.ai_model))
        IrisTextField(key, { key = it }, stringResource(R.string.ai_key_label), secret = true, paste = true)
        // the saved key belongs to the server it was entered for
        if (state.customKeySet && key.isBlank()) Text(
            if (IrisCloudPreferences.sameServer(url, state.customUrl)) stringResource(R.string.ai_custom_key_kept) else stringResource(R.string.ai_custom_key_other, AiConsent.ownServer(LocalContext.current).orEmpty()),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Venice's key dialog, model list and runtime approval; and Lumo's model and mode choices. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ProviderSheets(sheet: AiSheet?, state: AiProviderUiState, viewModel: AiProviderViewModel, onKeySaved: () -> Unit = {}, onDone: () -> Unit) {
    when (sheet) {
        AiSheet.VENICE_KEY -> {
            var key by remember { mutableStateOf("") }
            IrisDialog(title = stringResource(R.string.venice_key), confirmLabel = stringResource(R.string.ai_key_save), cancelLabel = stringResource(android.R.string.cancel),
                confirmEnabled = key.isNotBlank(), onConfirm = { if (viewModel.saveVeniceKey(key)) { key = ""; onDone(); onKeySaved() } }, onDismiss = { key = ""; onDone() }, secure = true) {
                IrisTextField(key, { key = it }, stringResource(R.string.ai_key_label), secret = true, isError = state.veniceKeyError, paste = true)
                if (state.veniceKeyError) Text(stringResource(R.string.ai_key_invalid), color = MaterialTheme.colorScheme.error)
            }
        }
        AiSheet.VENICE_MODELS -> VeniceModelSheet(state, state.veniceModel, sameLabel = null, e2ee = true, onPick = { it?.let(viewModel::selectVeniceModel) }, onDone = onDone)
        AiSheet.VENICE_RESEARCH_MODELS -> {
            androidx.compose.runtime.LaunchedEffect(Unit) { if (state.veniceModels.isEmpty()) viewModel.loadVeniceModels() }
            VeniceModelSheet(state, state.researchModel, sameLabel = stringResource(R.string.venice_research_same), e2ee = false, onPick = viewModel::selectVeniceResearch, onDone = onDone)
        }
        AiSheet.VENICE_REASONING -> ChoiceSheet(stringResource(R.string.venice_reasoning), state.veniceReasoningChoices.map { it to reasoningName(it, state.veniceDefaultEffort) },
            state.veniceReasoning, viewModel::setVeniceReasoning, onDone)
        AiSheet.VENICE_RESEARCH_REASONING -> ChoiceSheet(stringResource(R.string.venice_research_reasoning), state.researchReasoningChoices.map { it to reasoningName(it, state.researchDefaultEffort) },
            state.researchReasoning, viewModel::setResearchReasoning, onDone)
        AiSheet.LUMO_MODEL -> ChoiceSheet(stringResource(R.string.ai_model), LumoOptions.selectableModels.map { it to lumoModelName(it) }, state.lumoModel,
            { viewModel.setLumoChoice(model = it) }, onDone)
        AiSheet.LUMO_RESPONSE -> ChoiceSheet(stringResource(R.string.cloud_response), LumoOptions.responses.map { it to lumoResponseName(it) }, state.lumoResponse,
            { viewModel.setLumoChoice(response = it) }, onDone)
        else -> Unit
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

/** Looking after Lumo's web page, folded away under the connection: it is only needed when something is wrong. */
@Composable
internal fun LumoManage(state: AiProviderUiState, viewModel: AiProviderViewModel, onLumoPage: () -> Unit) {
    val phase by LumoSession.phase.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var expanded by rememberSaveable { mutableStateOf(false) }
    var running by remember { mutableStateOf(false) }
    var message by remember { mutableIntStateOf(0) }
    val idle = !running && !state.lumoApplying && phase == LumoPhase.IDLE
    fun perform(work: suspend () -> Unit) {
        if (!idle) return
        running = true; message = 0
        scope.launch { try { work() } catch (e: CancellationException) { throw e } catch (_: Exception) { message = R.string.cloud_session_failed } finally { running = false } }
    }
    SettingsItem(icon = Icons.Outlined.Tune, title = stringResource(R.string.lumo_manage), subtitle = stringResource(R.string.lumo_manage_desc), onClick = { expanded = !expanded },
        trailingContent = { Icon(if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null) })
    if (expanded) {
        SettingsItem(title = stringResource(R.string.cloud_show_webview), subtitle = stringResource(R.string.cloud_show_webview_detail), enabled = idle, onClick = onLumoPage)
        SettingsItem(title = stringResource(R.string.lumo_sign_in), enabled = idle, onClick = { LumoSession.openLogin(); onLumoPage() })
        SettingsItem(title = stringResource(R.string.lumo_test), enabled = idle, onClick = { perform { message = if (LumoSession.test()) R.string.lumo_test_ok else R.string.lumo_test_failed } })
        SettingsItem(title = stringResource(R.string.lumo_new_chat), enabled = idle, onClick = { perform { LumoSession.newConversation() } })
        SettingsItem(title = stringResource(R.string.lumo_reload), enabled = idle, onClick = { LumoSession.reload() })
        SwitchSettingsItem(title = stringResource(R.string.cloud_guest_cleanup), subtitle = stringResource(R.string.cloud_guest_cleanup_detail),
            checked = state.lumoCleanup, onCheckedChange = viewModel::setLumoCleanup)
        SettingsItem(title = stringResource(R.string.lumo_clear), subtitle = stringResource(R.string.cloud_clear_detail), enabled = idle, onClick = { perform { LumoSession.clearLocalWebData() } })
        if (running) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (message != 0) SettingsBlock { Text(stringResource(message), style = MaterialTheme.typography.bodySmall) }
    }
}

@Composable
private fun lumoModelName(id: String): String = stringResource(when (id) {
    "lumo-max" -> R.string.cloud_lumo_max
    "apertus-15" -> R.string.cloud_lumo_apertus
    "lumo-preview" -> R.string.cloud_lumo_preview
    else -> R.string.cloud_lumo_lite
})

@Composable
private fun lumoResponseName(id: String): String = stringResource(if (id == "thinking") R.string.cloud_response_thinking else R.string.cloud_response_fast)

/** "lumo-max:thinking" as a person reads it: "Lumo Max · Mit Nachdenken". */
@Composable
private fun lumoChoiceName(id: String): String = lumoModelName(id.substringBefore(':')) + " · " + lumoResponseName(id.substringAfter(':', "fast"))

/** Shown in full: the "e2ee-" prefix is the visible sign that the model only takes end-to-end encrypted requests. */
private fun veniceModelName(id: String): String = id

@Composable
private fun privacyName(p: VenicePrivacy): String = stringResource(when (p) {
    VenicePrivacy.E2EE -> R.string.venice_privacy_e2ee
    VenicePrivacy.PRIVATE -> R.string.venice_privacy_private
    VenicePrivacy.ANONYMIZED -> R.string.venice_privacy_anonymized
})

/** "" the model's default (with its level when the catalog names one), "off", or a level such as "high". */
@Composable
private fun reasoningName(value: String, defaultEffort: String): String = when (value) {
    "" -> if (defaultEffort.isBlank()) stringResource(R.string.venice_reasoning_default) else stringResource(R.string.venice_reasoning_default_level, reasoningName(defaultEffort, ""))
    "off", "none" -> stringResource(R.string.venice_reasoning_off)
    "minimal" -> stringResource(R.string.venice_effort_minimal)
    "low" -> stringResource(R.string.venice_effort_low)
    "medium" -> stringResource(R.string.venice_effort_medium)
    "high" -> stringResource(R.string.venice_effort_high)
    "xhigh" -> stringResource(R.string.venice_effort_xhigh)
    "max" -> stringResource(R.string.venice_effort_max)
    else -> value
}

/**
 * Venice's catalog in groups: E2EE (only for the assistant: it needs an approved runtime), private, and anonymized ones only when
 * they are switched on. [sameLabel]: an extra first entry that picks no model of its own (null is passed to [onPick]).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VeniceModelSheet(state: AiProviderUiState, selected: String, sameLabel: String?, e2ee: Boolean, onPick: (VeniceModel?) -> Unit, onDone: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDone, sheetState = rememberModalBottomSheetState()) {
        val groups = listOf(VenicePrivacy.E2EE to R.string.venice_section_e2ee, VenicePrivacy.PRIVATE to R.string.venice_section_private,
            VenicePrivacy.ANONYMIZED to R.string.venice_section_anonymized)
            .filter { (p, _) -> (p != VenicePrivacy.E2EE || e2ee) && (p != VenicePrivacy.ANONYMIZED || state.veniceAnonymized) }
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 560.dp).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (state.veniceBusy) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            if (state.veniceFailed) item { Text(stringResource(R.string.venice_failed), color = MaterialTheme.colorScheme.error) }
            if (!state.veniceBusy && state.veniceModels.isEmpty()) item { Text(stringResource(R.string.venice_models_empty)) }
            if (sameLabel != null) item {
                SettingsItem(title = sameLabel, subtitle = stringResource(R.string.venice_research_hint), onClick = { onPick(null); onDone() },
                    trailingContent = { if (selected.isBlank()) Icon(Icons.Filled.CheckCircle, null, tint = MaterialTheme.colorScheme.primary) })
            }
            groups.forEach { (privacy, label) ->
                val models = state.veniceModels.filter { it.privacy == privacy }.distinctBy { it.id }
                if (models.isNotEmpty()) {
                    item(key = "header-$privacy") {
                        Text(stringResource(label), Modifier.padding(top = 8.dp, start = 4.dp), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                    }
                    items(models, key = { it.id }) { model ->
                        SettingsItem(title = model.name, subtitle = veniceModelName(model.id), onClick = { onPick(model); onDone() },
                            trailingContent = { if (model.id == selected) Icon(Icons.Filled.CheckCircle, null, tint = MaterialTheme.colorScheme.primary) })
                    }
                }
            }
        }
    }
}

/** Asks [p] itself for its model list, with its own key: that proves the setup works. Sends no question. */
@Composable
private fun ConnectionCheck(p: CloudProviderId, state: AiProviderUiState, viewModel: AiProviderViewModel, ready: Boolean) {
    val result = state.connection?.takeIf { it.provider == p }
    val models = result?.models
    SettingsItem(
        icon = Icons.Outlined.NetworkCheck,
        title = stringResource(R.string.ai_check_connection),
        subtitle = when {
            !ready -> stringResource(R.string.ai_check_not_ready)
            result == null -> stringResource(R.string.ai_check_detail)
            result.running -> stringResource(R.string.ai_check_running)
            models == null -> stringResource(R.string.ai_check_failed)
            models == 0 -> stringResource(R.string.ai_check_no_models)
            else -> stringResource(R.string.ai_check_ok, models)
        },
        enabled = ready && result?.running != true,
        onClick = { viewModel.checkConnection(p) },
    )
}
