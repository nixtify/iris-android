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
    val remoteModel: String = "",
    val remoteKeySet: Boolean = false,
    val remoteModels: List<org.stypox.dicio.iris.provider.RemoteProtocol.Model> = emptyList(),
    val remoteBusy: Boolean = false,
    val remoteError: Boolean = false,
    val lumoModel: String = "lumo-lite",
    val lumoResponse: String = "fast",
    val lumoCleanup: Boolean = true,
    val lumoApplying: Boolean = false,
    val lumoApplied: Boolean? = null,
)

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

    private fun read(old: AiProviderUiState? = null) = AiProviderUiState(
        provider = IrisCloudPreferences.provider(context),
        remoteModel = IrisCloudPreferences.remoteModel(context),
        remoteKeySet = IrisCloudPreferences.hasRemoteKey(context),
        remoteModels = old?.takeIf { it.provider == IrisCloudPreferences.provider(context) }?.remoteModels.orEmpty(),
        remoteBusy = old?.takeIf { it.provider == IrisCloudPreferences.provider(context) }?.remoteBusy ?: false,
        remoteError = old?.takeIf { it.provider == IrisCloudPreferences.provider(context) }?.remoteError ?: false,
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
        customKeySet = IrisCloudPreferences.hasCustomKey(context),
        models = old?.models.orEmpty(),
        modelsLoading = old?.modelsLoading ?: false,
        modelsFailed = old?.modelsFailed ?: false,
    )

    init { viewModelScope.launch { LumoPreferences.desiredSelection.collect { refresh() } } }
    private fun refresh() { _state.value = read(_state.value) }

    fun refreshPreferences() { refresh() }
    fun saveRemote(model: String, key: String = "") {
        try { IrisCloudPreferences.saveRemote(context,_state.value.provider,model,key); refresh(); _state.value=_state.value.copy(remoteError=false) }
        catch (_:Exception) { _state.value = _state.value.copy(remoteError=true) }
    }
    fun clearRemoteKey() { IrisCloudPreferences.clearRemoteKey(context); refresh() }
    fun loadRemoteModels() {
        val provider=_state.value.provider
        if(_state.value.remoteBusy || !_state.value.enabled || !_state.value.consent) return
        _state.value=_state.value.copy(remoteBusy=true,remoteError=false)
        viewModelScope.launch {
            try {
                val models=CloudBrain.listRemoteModels(context,provider)
                if(_state.value.provider==provider) _state.value=_state.value.copy(remoteModels=models,remoteBusy=false)
            } catch(e:kotlinx.coroutines.CancellationException) { throw e }
            catch(_:Exception) { if(_state.value.provider==provider) _state.value=_state.value.copy(remoteBusy=false,remoteError=true) }
        }
    }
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

    fun setProvider(p: CloudProviderId) { IrisCloudPreferences.setProvider(context, p); refresh() }

    fun setEnabled(on: Boolean) {
        LumoPreferences.setEnabled(context, on)
        refresh()
    }

    fun setConsent(on: Boolean) { IrisCloudPreferences.setConsent(context, on); refresh() }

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
        if (!_state.value.enabled || !_state.value.consent || _state.value.modelsLoading) return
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
