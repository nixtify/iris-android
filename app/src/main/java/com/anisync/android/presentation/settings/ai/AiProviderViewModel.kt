package com.anisync.android.presentation.settings.ai

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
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

data class AiProviderUiState(
    val provider: CloudProviderId = CloudProviderId.OPENROUTER,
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
    val lumoModel: String = "lumo-lite",
    val lumoResponse: String = "fast",
    val lumoCleanup: Boolean = true,
    val lumoApplying: Boolean = false,
    val lumoApplied: Boolean? = null,
    val veniceHasKey: Boolean = false,
    val veniceConsent: Boolean = false,
    val veniceModel: String = VeniceClient.DEFAULT_MODEL,
    val veniceTrust: String = "",
    val veniceModels: List<VeniceModel> = emptyList(),
    val veniceBusy: Boolean = false,
    val veniceFailed: Boolean = false,
    val veniceKeyError: Boolean = false,
    val veniceInspection: VeniceEnclave? = null,
    /** The research AI for knowledge questions; null: the assistant AI answers them. */
    val research: CloudProviderId? = null,
    val researchModel: String = "",
) {
    /** One switch for the person: on means the online AI is used and sending was allowed. */
    val online: Boolean get() = enabled && consent
}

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

    private fun read(old: AiProviderUiState? = null) = AiProviderUiState(
        provider = IrisCloudPreferences.provider(context),
        enabled = LumoPreferences.isEnabled(context),
        consent = IrisCloudPreferences.openRouterConsent(context),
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
        customKeySet = IrisCloudPreferences.customKey(context) != null,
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
        research = IrisCloudPreferences.researchProvider(context),
        researchModel = IrisCloudPreferences.researchModel(context),
    )

    init { viewModelScope.launch { LumoPreferences.desiredSelection.collect { refresh() } } }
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

    fun setProvider(p: CloudProviderId) { cancelVenice(); IrisCloudPreferences.setProvider(context, p); refresh() }

    private fun cancelVenice() {
        veniceGeneration++
        veniceJob?.cancel(); veniceJob = null
        _state.value = _state.value.copy(veniceBusy = false, veniceInspection = null, veniceFailed = false, veniceKeyError = false)
    }
    fun saveVeniceKey(key: String): Boolean {
        cancelVenice()
        return try { IrisCloudPreferences.setVeniceKey(context, key); refresh(); true }
        catch (_: IllegalArgumentException) { _state.value = _state.value.copy(veniceKeyError = true); false }
    }
    fun clearVeniceKey() { cancelVenice(); IrisCloudPreferences.clearVeniceKey(context); refresh() }
    fun setVeniceConsent(on: Boolean) { cancelVenice(); IrisCloudPreferences.setVeniceConsent(context, on); refresh() }
    fun selectVeniceModel(model: String) { cancelVenice(); IrisCloudPreferences.setVeniceModel(context, model); refresh() }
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
                else _state.value = _state.value.copy(veniceModels = VeniceClient.models(key))
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (_: Exception) { _state.value = _state.value.copy(veniceFailed = true) }
            finally { if (generation == veniceGeneration) _state.value = _state.value.copy(veniceBusy = false) }
        }
    }

    fun setEnabled(on: Boolean) {
        if (!on) VeniceClient.cancelActive()
        LumoPreferences.setEnabled(context, on)
        refresh()
    }

    fun setConsent(on: Boolean) { IrisCloudPreferences.setOpenRouterConsent(context, on); refresh() }

    /** The page's single switch: on after the person allowed sending in the dialog; off stops and withdraws both. */
    fun setOnline(on: Boolean) {
        if (on) { IrisCloudPreferences.setOpenRouterConsent(context, true); setEnabled(true) }
        else { setEnabled(false); IrisCloudPreferences.setOpenRouterConsent(context, false); refresh() }
    }

    /** Venice research uses the approved Venice model, so only OpenRouter, a custom server and Lumo keep a model of their own. */
    fun setResearch(provider: CloudProviderId?, model: String = "") {
        val m = when (provider) { CloudProviderId.LUMO -> model.ifBlank { "lumo-max:thinking" }; CloudProviderId.VENICE, null -> ""; else -> model }
        runCatching { IrisCloudPreferences.setResearch(context, provider, m) }
        refresh()
    }

    fun saveKey(key: String) {
        try {
            IrisCloudPreferences.setApiKey(context, key)
            refresh()
        } catch (_: IllegalArgumentException) {
            _state.value = _state.value.copy(keyError = true)
        }
    }

    fun saveCustom(url: String, model: String, key: String) {
        try { IrisCloudPreferences.setCustom(context, url, model, key); refresh() }
        catch (_: IllegalArgumentException) { _state.value = _state.value.copy(customError = true) }
    }
    fun clearCustomKey() { IrisCloudPreferences.clearCustomKey(context); refresh() }

    fun clearKey() { IrisCloudPreferences.clearApiKey(context); refresh() }
    fun setAllowPaid(on: Boolean) { IrisCloudPreferences.setAllowPaid(context, on); refresh() }
    fun setDenyDataCollection(on: Boolean) { IrisCloudPreferences.setDenyDataCollection(context, on); refresh() }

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
