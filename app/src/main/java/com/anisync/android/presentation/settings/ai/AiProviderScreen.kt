package com.anisync.android.presentation.settings.ai

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.PlaylistAdd
import androidx.compose.material.icons.automirrored.outlined.Rule
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.automirrored.outlined.Reply
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.iris.agent.AiConsent
import app.iris.ui.OnlineConsentDialog
import com.anisync.android.R
import com.anisync.android.presentation.settings.SettingsGroup
import com.anisync.android.presentation.settings.SettingsItem
import com.anisync.android.presentation.settings.SettingsScreenScaffold
import com.anisync.android.presentation.settings.SettingsSectionLabel
import com.anisync.android.presentation.settings.SwitchSettingsItem
import com.anisync.android.presentation.settings.components.IrisDialog
import com.anisync.android.presentation.settings.components.IrisTextField
import org.stypox.dicio.iris.provider.CloudProviderId
import org.stypox.dicio.iris.provider.IrisCloudPreferences

/** The sheets and dialogs this page can show; one at a time. */
internal enum class AiSheet { CONSENT, PROVIDER, RESEARCH, RESEARCH_MODEL, OPENROUTER_KEY, OPENROUTER_MODELS, CUSTOM, RULES, VENICE_KEY, VENICE_MODELS, VENICE_REASONING, VENICE_RESEARCH_MODELS, VENICE_RESEARCH_REASONING, LUMO_MODEL, LUMO_RESPONSE }

/**
 * The online AI, in the order a person decides it: whether at all, who answers (assistant AI), who answers knowledge
 * questions (research AI), what the AI takes on, then tidying up entries and the memory. With the AI off only the switch
 * is shown. Each provider's own settings sit directly under the provider they belong to.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiProviderScreen(
    onBackClick: () -> Unit,
    onOpenLumoSignIn: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenMemory: () -> Unit = {},
    viewModel: AiProviderViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var sheet by rememberSaveable { mutableStateOf<AiSheet?>(null) }

    SettingsScreenScaffold(title = stringResource(R.string.ai_title), onBackClick = onBackClick, modifier = modifier) {
        AiProviderBody(state, viewModel, onOpenLumoSignIn, onOpenMemory, compact = false) { sheet = it }
    }
    AiSheets(sheet, state, viewModel) { sheet = it }
}

/**
 * The AI settings as setup shows them: the same rows as the settings page (switch, assistant AI with its key and model, research
 * AI), without tidying up and memory, which are for later. Everything here is live; nothing is a link to another page.
 */
@Composable
fun AiProviderCompact(onOpenLumoSignIn: () -> Unit, viewModel: AiProviderViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var sheet by rememberSaveable { mutableStateOf<AiSheet?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        AiProviderBody(state, viewModel, onOpenLumoSignIn, onOpenMemory = {}, compact = true) { sheet = it }
    }
    AiSheets(sheet, state, viewModel) { sheet = it }
}

/** The page's content. [compact] leaves out routing, tidying up and memory. */
@Composable
internal fun AiProviderBody(
    state: AiProviderUiState,
    viewModel: AiProviderViewModel,
    onOpenLumoSignIn: () -> Unit,
    onOpenMemory: () -> Unit,
    compact: Boolean,
    open: (AiSheet) -> Unit,
) {
    SettingsSectionLabel(stringResource(R.string.ai_section_online))
    SettingsGroup {
        SwitchSettingsItem(
            icon = Icons.Outlined.AutoAwesome,
            title = stringResource(R.string.ai_enable),
            subtitle = if (compact) null else stringResource(R.string.ai_enable_desc),
            checked = state.online,
            // who answers comes first, because the question that follows names the service
            onCheckedChange = { if (!it) viewModel.turnOff() else open(if (state.providerChosen) question(state.provider, state) else AiSheet.PROVIDER) },
        )
    }
    if (!state.online) return
    // Who answers
    SettingsSectionLabel(stringResource(R.string.ai_section_provider))
    SettingsGroup {
        SettingsItem(icon = Icons.Outlined.Cloud, title = stringResource(R.string.ai_provider), subtitle = providerName(state.provider), onClick = { open(AiSheet.PROVIDER) })
        ProviderAccess(state.provider, state, viewModel, onOpenLumoSignIn, open)
        ProviderModel(state.provider, state, viewModel, open)
    }
    if (!compact) Note(stringResource(if (state.limit == null) R.string.ai_assistant_note else R.string.ai_assistant_note_talks))

    // Who answers knowledge questions
    SettingsSectionLabel(stringResource(R.string.ai_section_research))
    SettingsGroup {
        SettingsItem(
            icon = Icons.Outlined.Search, title = stringResource(R.string.ai_research_provider),
            subtitle = state.research?.let { if (state.researchConsent) providerName(it) else stringResource(R.string.ai_research_not_allowed, providerName(it)) }
                ?: stringResource(R.string.ai_research_off),
            onClick = { open(AiSheet.RESEARCH) },
        )
        state.research?.let { research ->
            // its access only when it is not already set up above
            if (research != state.provider) ProviderAccess(research, state, viewModel, onOpenLumoSignIn, open)
            ResearchModel(research, state, open)
        }
    }
    if (compact) return
    Note(stringResource(R.string.ai_research_explain_desc))

    // What it takes on
    if (state.limit == null) AiUse() else TalkRouting()
    Organizing(open)

    SettingsSectionLabel(stringResource(R.string.ai_section_memory))
    SettingsGroup {
        SettingsItem(icon = Icons.Outlined.Psychology, title = stringResource(R.string.ai_memory_link), subtitle = stringResource(R.string.ai_memory_link_desc), onClick = onOpenMemory)
    }
}

/** What comes before a provider may be used: the question whether it may, and before that the address the question names. */
private fun question(provider: CloudProviderId, state: AiProviderUiState): AiSheet =
    if (provider == CloudProviderId.CUSTOM && state.customUrl.isBlank()) AiSheet.CUSTOM else AiSheet.CONSENT

/** The dialogs and sheets of the AI settings, one at a time. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AiSheets(sheet: AiSheet?, state: AiProviderUiState, viewModel: AiProviderViewModel, setSheet: (AiSheet?) -> Unit) {
    // the provider just picked and what for, while its question is open; it is not in use before the yes
    var asked by rememberSaveable { mutableStateOf<CloudProviderId?>(null) }
    var use by rememberSaveable { mutableStateOf(AiConsent.Use.ASSISTANT) }
    val done = { asked = null; use = AiConsent.Use.ASSISTANT; setSheet(null) }
    fun pick(provider: CloudProviderId, forUse: AiConsent.Use) {
        if (state.online && viewModel.agreed(provider, forUse)) { viewModel.choose(provider, forUse); done() }
        else { asked = provider; use = forUse; setSheet(question(provider, state)) }
    }
    when (sheet) {
        AiSheet.CONSENT -> (asked ?: state.provider).let { provider ->
            OnlineConsentDialog(provider, use = use, onAllow = { viewModel.allow(provider, use); done() }, onRefuse = done)
        }
        AiSheet.PROVIDER -> ProviderSheet(stringResource(R.string.ai_provider), state.provider.takeIf { state.providerChosen }, offLabel = null,
            onPick = { it?.let { picked -> pick(picked, AiConsent.Use.ASSISTANT) } }, onDismiss = done)
        AiSheet.RESEARCH -> ProviderSheet(stringResource(R.string.ai_research_provider), state.research, offLabel = stringResource(R.string.ai_research_off),
            onPick = { if (it == null) { viewModel.setResearch(null); done() } else pick(it, AiConsent.Use.RESEARCH) }, onDismiss = done)
        AiSheet.RESEARCH_MODEL -> ResearchModelSheet(state, viewModel) { setSheet(null) }
        AiSheet.OPENROUTER_KEY -> OpenRouterKeyDialog(state, viewModel) { setSheet(null) }
        AiSheet.OPENROUTER_MODELS -> OpenRouterModelSheet(state, viewModel) { setSheet(null) }
        AiSheet.CUSTOM -> CustomServerDialog(state, viewModel, onDismiss = done, onSaved = {
            // a new address is a new receiver: whoever is to use it needs a yes for it
            if (asked == null && state.provider != CloudProviderId.CUSTOM && state.research == CloudProviderId.CUSTOM) use = AiConsent.Use.RESEARCH
            when {
                !viewModel.agreed(CloudProviderId.CUSTOM, use) -> { asked = CloudProviderId.CUSTOM; setSheet(AiSheet.CONSENT) }
                asked != null -> { viewModel.choose(CloudProviderId.CUSTOM, use); done() }
                else -> done()
            }
        })
        AiSheet.RULES -> RulesDialog { setSheet(null) }
        else -> Unit
    }
    ProviderSheets(sheet, state, viewModel) { setSheet(null) }
}

/** A short explanation under a group, in the page's quiet text style. */
@Composable
internal fun Note(text: String) {
    Text(text, Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
internal fun Busy(on: Boolean) { if (on) LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) }

/** For a model that can act: how much of the work it gets. The core decides the rest. */
@Composable
private fun AiUse() {
    val context = LocalContext.current
    var level by remember { mutableStateOf(IrisCloudPreferences.aiLevel(context)) }
    SettingsSectionLabel(stringResource(R.string.ai_section_routing))
    SettingsGroup { AiLevelSlider(level) { level = it; IrisCloudPreferences.setAiLevel(context, it) } }
}

/** For a model that can only talk: what the phone's assistant asks it. */
@Composable
private fun TalkRouting() {
    val context = LocalContext.current
    var knowledge by remember { mutableStateOf(IrisCloudPreferences.knowledgeToAi(context)) }
    var followUps by remember { mutableStateOf(IrisCloudPreferences.followUpsToAi(context)) }
    var talk by remember { mutableStateOf(IrisCloudPreferences.conversationsToAi(context)) }
    SettingsSectionLabel(stringResource(R.string.ai_section_routing))
    SettingsGroup {
        SwitchSettingsItem(icon = Icons.Outlined.Lightbulb, title = stringResource(R.string.ai_knowledge_title), subtitle = stringResource(R.string.ai_knowledge_desc),
            checked = knowledge, onCheckedChange = { knowledge = it; IrisCloudPreferences.setKnowledgeToAi(context, it) })
        SwitchSettingsItem(icon = Icons.AutoMirrored.Outlined.Reply, title = stringResource(R.string.ai_followups_title), subtitle = stringResource(R.string.ai_followups_desc),
            checked = followUps, onCheckedChange = { followUps = it; IrisCloudPreferences.setFollowUpsToAi(context, it) })
        SwitchSettingsItem(icon = Icons.Outlined.Forum, title = stringResource(R.string.ai_conversations_title), subtitle = stringResource(R.string.ai_conversations_desc),
            checked = talk, onCheckedChange = { talk = it; IrisCloudPreferences.setConversationsToAi(context, it) })
    }
}

/** How much the online AI takes on: four steps, the label and one short line say what the step means. */
@Composable
private fun AiLevelSlider(level: Int, onChange: (Int) -> Unit) {
    val names = listOf(R.string.ai_level_1, R.string.ai_level_2, R.string.ai_level_3, R.string.ai_level_4)
    val hints = listOf(R.string.ai_level_1_hint, R.string.ai_level_2_hint, R.string.ai_level_3_hint, R.string.ai_level_4_hint)
    val index = (level - 1).coerceIn(0, 3)
    androidx.compose.material3.Surface(color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        // with large text the level goes below the title instead of breaking inside the word
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(stringResource(R.string.ai_level_title), modifier = Modifier.padding(end = 12.dp), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(names[index]), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        }
        androidx.compose.material3.Slider(
            value = index.toFloat(), onValueChange = { onChange(it.toInt() + 1) }, valueRange = 0f..3f, steps = 2,
        )
        Text(stringResource(hints[index]), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    }
}

@Composable
private fun Organizing(open: (AiSheet) -> Unit) {
    val context = LocalContext.current
    var organize by remember { mutableStateOf(IrisCloudPreferences.aiOrganize(context)) }
    var confirm by remember { mutableStateOf(IrisCloudPreferences.aiOrganizeConfirm(context)) }
    var newLists by remember { mutableStateOf(IrisCloudPreferences.aiNewLists(context)) }
    SettingsSectionLabel(stringResource(R.string.ai_section_organize))
    SettingsGroup {
        SwitchSettingsItem(icon = Icons.Outlined.AutoFixHigh, title = stringResource(R.string.ai_organize_title), subtitle = stringResource(R.string.ai_organize_desc),
            checked = organize, onCheckedChange = { organize = it; IrisCloudPreferences.setAiOrganize(context, it) })
        // the rest only matters while tidying up is on
        SwitchSettingsItem(icon = Icons.Outlined.Checklist, title = stringResource(R.string.ai_organize_confirm_title), subtitle = stringResource(R.string.ai_organize_confirm_desc),
            checked = confirm, enabled = organize, onCheckedChange = { confirm = it; IrisCloudPreferences.setAiOrganizeConfirm(context, it) })
        SwitchSettingsItem(icon = Icons.AutoMirrored.Outlined.PlaylistAdd, title = stringResource(R.string.ai_new_lists_title), subtitle = stringResource(R.string.ai_new_lists_desc),
            checked = newLists, enabled = organize, onCheckedChange = { newLists = it; IrisCloudPreferences.setAiNewLists(context, it) })
        val rules = IrisCloudPreferences.aiRules(context)
        SettingsItem(icon = Icons.AutoMirrored.Outlined.Rule, title = stringResource(R.string.ai_rules_title), subtitle = rules.ifBlank { stringResource(R.string.ai_rules_desc) },
            enabled = organize, onClick = { open(AiSheet.RULES) })
    }
}

@Composable
private fun RulesDialog(onDone: () -> Unit) {
    val context = LocalContext.current
    var draft by remember { mutableStateOf(IrisCloudPreferences.aiRules(context)) }
    IrisDialog(
        title = stringResource(R.string.ai_rules_title),
        confirmLabel = stringResource(R.string.ai_rules_save), cancelLabel = stringResource(android.R.string.cancel), confirmEnabled = true,
        onConfirm = { IrisCloudPreferences.setAiRules(context, draft.take(600)); onDone() }, onDismiss = onDone,
    ) {
        Text(stringResource(R.string.ai_rules_desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        IrisTextField(draft, { draft = it.take(600) }, stringResource(R.string.ai_rules_hint))
    }
}

/** The providers to choose from; [offLabel] adds a first "none" choice (the research AI). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProviderSheet(title: String, selected: CloudProviderId?, offLabel: String?, onPick: (CloudProviderId?) -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState()) {
        Column(Modifier.padding(horizontal = 8.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            val choices: List<CloudProviderId?> = (if (offLabel != null) listOf<CloudProviderId?>(null) else emptyList()) + CloudProviderId.entries
            choices.forEach { p ->
                SettingsItem(
                    title = p?.let { providerName(it) } ?: offLabel.orEmpty(),
                    subtitle = p?.let { providerDescription(it) } ?: stringResource(R.string.ai_research_off_desc),
                    onClick = { onPick(p) },
                    trailingContent = { if (p == selected) Icon(Icons.Filled.CheckCircle, null, tint = MaterialTheme.colorScheme.primary) },
                )
            }
        }
    }
}

@Composable
internal fun providerName(p: CloudProviderId): String = stringResource(
    when (p) {
        CloudProviderId.OPENROUTER -> R.string.ai_provider_openrouter
        CloudProviderId.LUMO -> R.string.ai_provider_lumo
        CloudProviderId.CUSTOM -> R.string.ai_provider_custom
        CloudProviderId.VENICE -> R.string.ai_provider_venice
    },
)

@Composable
private fun providerDescription(p: CloudProviderId): String = stringResource(
    when (p) {
        CloudProviderId.OPENROUTER -> R.string.ai_provider_openrouter_desc
        CloudProviderId.LUMO -> R.string.ai_provider_lumo_desc
        CloudProviderId.CUSTOM -> R.string.ai_provider_custom_desc
        CloudProviderId.VENICE -> R.string.ai_provider_venice_desc
    },
)
