package com.anisync.android.presentation.settings.ai

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.iris.agent.AgentSettings
import app.iris.agent.AiConsent
import app.iris.agent.AiMode
import app.iris.agent.DefaultModel
import app.iris.agent.KeyCheck
import app.iris.agent.KeyState
import app.iris.agent.NoModel
import app.iris.skills.ContactsService
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.stypox.dicio.iris.lumo.LumoPreferences
import org.stypox.dicio.iris.provider.CloudBrain
import org.stypox.dicio.iris.provider.CloudException
import org.stypox.dicio.iris.provider.CloudProviderId
import org.stypox.dicio.iris.provider.IrisCloudPreferences
import org.stypox.dicio.iris.provider.OpenRouterModel
import org.stypox.dicio.iris.provider.VeniceClient
import org.stypox.dicio.iris.provider.VeniceModel
import org.stypox.dicio.iris.provider.VeniceEnclave
import org.stypox.dicio.iris.provider.VenicePrivacy

data class AiProviderUiState(
    val provider: CloudProviderId = CloudProviderId.OPENROUTER,
    /** The user picked [provider] themselves; until then it is only a default. */
    val providerChosen: Boolean = false,
    /** Why the chosen model can only talk and not act; null when it can. */
    val limit: NoModel? = null,
    /** What keeps the model from answering right now, a missing key included; null when it answers. */
    val noModel: NoModel? = null,
    /** Who answers, as the user chose it. */
    val mode: AgentSettings.Mode = AgentSettings.Mode.ONLY_AI,
    /** The model reads placeholders in place of names, and whether Iris may read the contacts for that. */
    val hideNames: Boolean = false,
    val contactsReadable: Boolean = false,
    val enabled: Boolean = false,
    val consent: Boolean = false,
    val hasKey: Boolean = false,
    val model: String = "",
    val allowPaid: Boolean = false,
    val denyDataCollection: Boolean = true,
    val keyError: Boolean = false,
    val models: List<OpenRouterModel> = emptyList(),
    val modelsLoading: Boolean = false,
    val modelsFailed: Boolean = false,
    val customUrl: String = "",
    val customModel: String = "",
    val customKeySet: Boolean = false,
    val customError: Boolean = false,
    /** The user says that the model on their server can call tools. */
    val customTools: Boolean = true,
    val lumoModel: String = "lumo-lite",
    val lumoResponse: String = "fast",
    val lumoCleanup: Boolean = true,
    val lumoApplying: Boolean = false,
    val lumoApplied: Boolean? = null,
    val veniceHasKey: Boolean = false,
    val veniceConsent: Boolean = false,
    /** "" as long as the user picked none and the catalog does not list the default. */
    val veniceModel: String = "",
    val veniceTrust: String = "",
    val veniceModels: List<VeniceModel> = emptyList(),
    val veniceBusy: Boolean = false,
    val veniceFailed: Boolean = false,
    val veniceKeyError: Boolean = false,
    val veniceInspection: VeniceEnclave? = null,
    /** How Venice handles the chosen model: E2EE needs an approved runtime, the others go as text over TLS. */
    val venicePrivacy: VenicePrivacy = VenicePrivacy.E2EE,
    val veniceAnonymized: Boolean = false,
    /** The chosen model's thinking: "" its default, "off", or a level; the choices come from the catalog. */
    val veniceReasoning: String = "",
    val veniceReasoningChoices: List<String> = emptyList(),
    val veniceDefaultEffort: String = "",
    /** The same for a Venice research model of its own (empty model: the assistant's). */
    val researchReasoning: String = "",
    val researchReasoningChoices: List<String> = emptyList(),
    val researchDefaultEffort: String = "",
    /** The research AI for knowledge questions; null: the assistant AI answers them. */
    val research: CloudProviderId? = null,
    val researchModel: String = "",
    /** The user agreed to sending knowledge questions to [research]. */
    val researchConsent: Boolean = false,
    /** What [checked] said about its saved key; null when it was not asked. */
    val keyCheck: KeyState? = null,
    val checked: CloudProviderId? = null,
    /** The chosen provider has all it needs to answer, whatever its model can do ([noModel] names only the first thing in the way). */
    val ready: Boolean = false,
    /** The last look at a provider's model list, asked for on this page. */
    val connection: ConnectionState? = null,
) {
    /** One switch for the person: on means the online AI is used and sending was allowed. */
    val online: Boolean get() = enabled && consent

    /** Venice's catalog is known and does not list the default model: the user has to choose. */
    val defaultMissing: Boolean get() = veniceModels.isNotEmpty() && veniceModel.isBlank()

    fun checkOf(p: CloudProviderId): KeyState? = keyCheck.takeIf { p == checked }
}

/** Whether [provider] could be reached; [models]: how many it lists, null when it did not answer. */
data class ConnectionState(val provider: CloudProviderId, val running: Boolean = false, val models: Int? = null)

/**
 * Backs the AI assistant screen: the optional online AI that answers what Iris cannot do on the phone.
 * Everything is off until the user turns it on and confirms where questions go. The key is stored encrypted
 * with an Android Keystore key ([IrisCloudPreferences]).
 */
@HiltViewModel
class AiProviderViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
) : ViewModel() {
    private val _state = MutableStateFlow(read())
    val state: StateFlow<AiProviderUiState> = _state
    private var veniceJob: kotlinx.coroutines.Job? = null
    private var veniceGeneration = 0
    private var keyJob: kotlinx.coroutines.Job? = null
    /** The key the answer in the state is about. */
    private var question: KeyCheck.Question? = null

    private fun read(old: AiProviderUiState? = null) = AiProviderUiState(
        provider = IrisCloudPreferences.provider(context),
        limit = AgentSettings.limit(context),
        noModel = AgentSettings.noModel(context),
        mode = AiMode.chosen(context),
        hideNames = IrisCloudPreferences.hideNames(context),
        contactsReadable = ContactsService(context).permitted,
        enabled = LumoPreferences.isEnabled(context),
        consent = AiConsent.given(context),
        providerChosen = IrisCloudPreferences.providerChosen(context),
        hasKey = IrisCloudPreferences.hasKey(context),
        model = IrisCloudPreferences.model(context),
        allowPaid = IrisCloudPreferences.allowPaid(context),
        denyDataCollection = IrisCloudPreferences.denyDataCollection(context),
        keyError = false,
        lumoModel = LumoPreferences.selection().first.ifBlank { "lumo-lite" },
        lumoResponse = LumoPreferences.selection().second.ifBlank { "fast" },
        lumoCleanup = LumoPreferences.automaticGuestCleanup(),
        lumoApplying = old?.lumoApplying ?: false,
        lumoApplied = old?.lumoApplied,
        customUrl = IrisCloudPreferences.customUrl(context),
        customModel = IrisCloudPreferences.customModel(context),
        customTools = IrisCloudPreferences.customTools(context),
        customKeySet = IrisCloudPreferences.customKey(context, IrisCloudPreferences.customUrl(context)) != null,
        models = old?.models.orEmpty(),
        modelsLoading = old?.modelsLoading ?: false,
        modelsFailed = old?.modelsFailed ?: false,
        veniceHasKey = IrisCloudPreferences.veniceKey(context) != null,
        veniceConsent = IrisCloudPreferences.veniceConsent(context),
        veniceModel = IrisCloudPreferences.veniceModel(context),
        veniceTrust = IrisCloudPreferences.veniceTrust(context),
        veniceModels = old?.veniceModels.orEmpty(),
        veniceBusy = old?.veniceBusy ?: false,
        veniceFailed = old?.veniceFailed ?: false,
        veniceInspection = old?.veniceInspection,
        keyCheck = old?.keyCheck,
        checked = old?.checked,
        ready = AgentSettings.setUp(context),
        connection = old?.connection,
        research = IrisCloudPreferences.researchProvider(context),
        researchConsent = IrisCloudPreferences.researchProvider(context)?.let { AiConsent.givenForResearch(context, it) } ?: false,
        researchModel = IrisCloudPreferences.researchModel(context),
        venicePrivacy = IrisCloudPreferences.venicePrivacy(context),
        veniceAnonymized = IrisCloudPreferences.veniceAnonymized(context),
        veniceReasoning = IrisCloudPreferences.veniceModel(context).let { IrisCloudPreferences.veniceReasoning(context, it) },
        veniceReasoningChoices = IrisCloudPreferences.veniceModel(context).let { IrisCloudPreferences.veniceReasoningChoices(context, it) },
        veniceDefaultEffort = IrisCloudPreferences.veniceDefaultEffort(context, IrisCloudPreferences.veniceModel(context)),
        researchReasoning = veniceResearchModel()?.let { IrisCloudPreferences.veniceReasoning(context, it) }.orEmpty(),
        researchReasoningChoices = veniceResearchModel()?.let { IrisCloudPreferences.veniceReasoningChoices(context, it) }.orEmpty(),
        researchDefaultEffort = veniceResearchModel()?.let { IrisCloudPreferences.veniceDefaultEffort(context, it) }.orEmpty(),
    )

    /** A Venice research model of its own, or null (Venice not the research AI, or it uses the assistant's model). */
    private fun veniceResearchModel(): String? = IrisCloudPreferences.researchModel(context)
        .takeIf { it.isNotBlank() && IrisCloudPreferences.researchProvider(context) == CloudProviderId.VENICE }

    init {
        viewModelScope.launch { LumoPreferences.desiredSelection.collect { refresh() } }
        readVeniceCatalog()
    }

    /**
     * Venice may change a model's reasoning levels or privacy, and whether it lists the default model is only known from the catalog: read it
     * quietly when the page opens and when Venice was just set up (no prompt, nothing billed, and only after the user's yes).
     */
    private fun readVeniceCatalog() {
        if (CloudProviderId.VENICE !in listOf(IrisCloudPreferences.provider(context), IrisCloudPreferences.researchProvider(context))) return
        viewModelScope.launch {
            try { DefaultModel.catalog(context)?.let(::syncVeniceModels) }
            catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (_: Exception) { } // offline or a key problem: the saved capabilities stay, the model list shows the error when opened
        }
    }

    private fun syncVeniceModels(models: List<VeniceModel>) {
        DefaultModel.learn(context, models)
        _state.value = _state.value.copy(veniceModels = models)
        refresh()
    }

    /** Asks the provider in use whether it takes the saved key; no one is asked before the yes ([KeyCheck]). */
    fun checkKey() = checkKey(known = null)

    /** [known]: the earlier answer about the same key, shown until the new one is there. */
    private fun checkKey(known: KeyState?) {
        keyJob?.cancel()
        val provider = IrisCloudPreferences.provider(context)
        val asked = KeyCheck.question(context, provider)
        question = asked
        _state.value = _state.value.copy(keyCheck = if (asked == null) null else known ?: KeyState.CHECKING, checked = provider)
        if (asked == null) return
        keyJob = viewModelScope.launch {
            val result = KeyCheck.run(asked)
            // another page may have changed the key meanwhile: this answer says nothing about the new one
            _state.value = _state.value.copy(keyCheck = result.takeIf { KeyCheck.question(context, provider) == asked })
            if (result == KeyState.VALID && _state.value.veniceModels.isEmpty()) readVeniceCatalog()
        }
    }

    /** On the page, or back on it: the key may have changed elsewhere, and there may be a connection or credit now. */
    fun resume() {
        refresh()
        val same = question != null && KeyCheck.question(context, IrisCloudPreferences.provider(context)) == question
        if (same && keyJob?.isActive == true) return
        checkKey(_state.value.keyCheck.takeIf { same })
    }

    fun setMode(mode: AgentSettings.Mode) { AiMode.choose(context, mode); refresh() }
    fun setHideNames(on: Boolean) { IrisCloudPreferences.setHideNames(context, on); refresh() }
    fun setCustomTools(on: Boolean) { IrisCloudPreferences.setCustomTools(context, on); refresh() }

    private fun refresh() { _state.value = read(_state.value) }

    fun setLumoCleanup(on: Boolean) { LumoPreferences.setAutomaticGuestCleanup(context, on); refresh() }
    fun setLumoChoice(model: String = _state.value.lumoModel, response: String = _state.value.lumoResponse) {
        if (_state.value.lumoApplying) return
        LumoPreferences.setDesiredSelection(context, org.stypox.dicio.iris.lumo.LumoChoice(model, response))
        refresh()
        _state.value = _state.value.copy(lumoApplying = true, lumoApplied = null)
        viewModelScope.launch {
            val applied = try {
                if (LumoPreferences.isEnabled(context) && org.stypox.dicio.iris.lumo.LumoSession.connection.value.pageReady)
                    org.stypox.dicio.iris.lumo.LumoSession.applySavedSelection() else false
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (_: Exception) { false }
            finally { _state.value = _state.value.copy(lumoApplying = false) }
            _state.value = _state.value.copy(lumoApplied = applied)
        }
    }

    fun setProvider(p: CloudProviderId) { cancelVenice(); IrisCloudPreferences.setProvider(context, p); refresh(); checkKey() }

    private fun cancelVenice() {
        veniceGeneration++
        veniceJob?.cancel(); veniceJob = null
        _state.value = _state.value.copy(veniceBusy = false, veniceInspection = null, veniceFailed = false, veniceKeyError = false)
    }
    fun saveVeniceKey(key: String): Boolean {
        cancelVenice()
        return try { IrisCloudPreferences.setVeniceKey(context, key); refresh(); readVeniceCatalog(); checkKey(); true }
        catch (_: IllegalArgumentException) { _state.value = _state.value.copy(veniceKeyError = true); false }
    }
    fun clearVeniceKey() { cancelVenice(); IrisCloudPreferences.clearVeniceKey(context); refresh(); checkKey() }
    fun setVeniceConsent(on: Boolean) { cancelVenice(); IrisCloudPreferences.setVeniceConsent(context, on); refresh() }
    fun selectVeniceModel(model: VeniceModel) { cancelVenice(); runCatching { IrisCloudPreferences.setVeniceModel(context, model) }; refresh() }
    fun setVeniceAnonymized(on: Boolean) { cancelVenice(); IrisCloudPreferences.setVeniceAnonymized(context, on); refresh() }
    fun setVeniceReasoning(value: String) { runCatching { IrisCloudPreferences.setVeniceReasoning(context, IrisCloudPreferences.veniceModel(context), value) }; refresh() }
    fun setResearchReasoning(value: String) { veniceResearchModel()?.let { m -> runCatching { IrisCloudPreferences.setVeniceReasoning(context, m, value) } }; refresh() }
    /** A Venice research model without E2EE, or null: the assistant's model answers research questions too. */
    fun selectVeniceResearch(model: VeniceModel?) {
        if (model != null && model.privacy == VenicePrivacy.E2EE) return
        runCatching {
            model?.let { IrisCloudPreferences.rememberVeniceModel(context, it) }
            IrisCloudPreferences.setResearch(context, CloudProviderId.VENICE, model?.id.orEmpty())
        }
        refresh()
    }
    fun clearVeniceTrust() { cancelVenice(); IrisCloudPreferences.clearVeniceTrust(context); refresh() }
    fun dismissVeniceInspection() { _state.value = _state.value.copy(veniceInspection = null) }
    fun trustVeniceInspection() {
        val inspection = _state.value.veniceInspection ?: return
        if (inspection.model == IrisCloudPreferences.veniceModel(context)) IrisCloudPreferences.trustVenice(context, inspection.model, inspection.fingerprint)
        dismissVeniceInspection(); refresh()
    }
    fun loadVeniceModels() = runVenice(false)
    fun inspectVenice() = runVenice(true)
    private fun runVenice(inspect: Boolean) {
        cancelVenice()
        val key = IrisCloudPreferences.veniceKey(context) ?: return
        val model = IrisCloudPreferences.veniceModel(context)
        val generation = veniceGeneration
        _state.value = _state.value.copy(veniceBusy = true)
        veniceJob = viewModelScope.launch {
            try {
                if (inspect) _state.value = _state.value.copy(veniceInspection = VeniceClient.inspect(key, model))
                else DefaultModel.catalog(context).orEmpty().also { syncVeniceModels(it) }.let { _state.value = _state.value.copy(veniceModels = it) }
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (_: Exception) { _state.value = _state.value.copy(veniceFailed = true) }
            finally { if (generation == veniceGeneration) _state.value = _state.value.copy(veniceBusy = false) }
        }
    }

    /** Whether the user already agreed to sending [p] what this [use] takes. */
    fun agreed(p: CloudProviderId, use: AiConsent.Use): Boolean = AiConsent.given(context, p, use)

    /** [p] does this work from now on. It is asked nothing before the user agreed to it ([allow]). */
    fun choose(p: CloudProviderId, use: AiConsent.Use) {
        if (use == AiConsent.Use.RESEARCH) { if (p != IrisCloudPreferences.researchProvider(context)) setResearch(p) }
        else if (!IrisCloudPreferences.providerChosen(context) || p != IrisCloudPreferences.provider(context)) setProvider(p)
        refresh()
        if (p == CloudProviderId.VENICE) readVeniceCatalog()
    }

    /** The user said yes to the question about [p]: the online AI is on, and [p] does this work. */
    fun allow(p: CloudProviderId, use: AiConsent.Use) {
        if (use == AiConsent.Use.RESEARCH) AiConsent.give(context, p, use)
        else { AiConsent.giveWithResearch(context, p); LumoPreferences.setEnabled(context, true) }
        choose(p, use)
        if (use == AiConsent.Use.ASSISTANT) checkKey()
    }

    /** The page's single switch turned off: nothing is sent any more, and every yes is taken back. */
    fun turnOff() {
        LumoPreferences.setEnabled(context, false)
        AiConsent.withdraw(context)
        refresh()
        checkKey()
    }

    /** Choosing the provider starts Venice with the assistant's model; a model of its own is chosen with [selectVeniceResearch]. */
    fun setResearch(provider: CloudProviderId?, model: String = "") {
        val m = when (provider) { CloudProviderId.LUMO -> model.ifBlank { "lumo-max:thinking" }; CloudProviderId.VENICE, null -> ""; else -> model }
        runCatching { IrisCloudPreferences.setResearch(context, provider, m) }
        refresh()
    }

    /** False when it cannot be a key; the dialog then shows it. */
    fun saveKey(key: String): Boolean =
        try { IrisCloudPreferences.setApiKey(context, key); forgetConnection(); refresh(); checkKey(); true }
        catch (_: IllegalArgumentException) { _state.value = _state.value.copy(keyError = true); false }

    /** False when the address or the model cannot be used; the dialog then shows it. */
    fun saveCustom(url: String, model: String, key: String): Boolean =
        try { IrisCloudPreferences.setCustom(context, url, model, key); forgetConnection(); refresh(); checkKey(); true }
        catch (_: IllegalArgumentException) { _state.value = _state.value.copy(customError = true); false }
    fun clearCustomKey() { IrisCloudPreferences.clearCustomKey(context); forgetConnection(); refresh(); checkKey() }

    fun clearKey() { IrisCloudPreferences.clearApiKey(context); forgetConnection(); refresh(); checkKey() }
    fun setAllowPaid(on: Boolean) { IrisCloudPreferences.setAllowPaid(context, on); refresh() }
    fun setDenyDataCollection(on: Boolean) { IrisCloudPreferences.setDenyDataCollection(context, on); refresh() }

    private var connectionJob: kotlinx.coroutines.Job? = null
    /** What was found out about the connection was found out with another key or address. */
    private fun forgetConnection() { connectionJob?.cancel(); _state.value = _state.value.copy(connection = null) }

    /** Asks [p] itself for its model list, with its own key. */
    fun checkConnection(p: CloudProviderId) {
        forgetConnection()
        _state.value = _state.value.copy(connection = ConnectionState(p, running = true))
        connectionJob = viewModelScope.launch {
            val models = try { if (p == CloudProviderId.CUSTOM) CloudBrain.ownServerModels(context) else CloudBrain.listModels(context).size }
                catch (e: kotlinx.coroutines.CancellationException) { throw e }
                catch (_: Exception) { null }
            _state.value = _state.value.copy(connection = ConnectionState(p, models = models))
        }
    }

    fun loadModels() {
        _state.value = _state.value.copy(modelsLoading = true, modelsFailed = false)
        viewModelScope.launch {
            try {
                val models = CloudBrain.listModels(context)
                _state.value = _state.value.copy(models = models, modelsLoading = false)
            } catch (e: CloudException) {
                _state.value = _state.value.copy(modelsLoading = false, modelsFailed = true)
            } catch (e: Exception) {
                _state.value = _state.value.copy(modelsLoading = false, modelsFailed = true)
            }
        }
    }

    fun selectModel(model: OpenRouterModel) {
        IrisCloudPreferences.setModel(context, model.id, model.tools)
        refresh()
    }
}
