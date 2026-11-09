package org.stypox.dicio.iris.provider

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

enum class CloudProviderId { LUMO, OPENROUTER, CUSTOM, FREE, ATLAS_CLOUD, GROQ, XAI, REQUESTY, NVIDIA, GEMINI, ANTHROPIC, OPEN_AI, DEEP_SEEK, MISTRAL, CEREBRAS, OLLAMA_CLOUD, LONG_CAT, TOGETHER, HUGGING_FACE, VENICE, MOONSHOT, ZAI, ZAI_CODING_PLAN, MINIMAX, AI_HUB_MIX, DEEP_INFRA, FIREWORKS_AI, OPEN_CODE, PUBLIC_AI, AIHORDE, ONE_MIN_AI, PERPLEXITY }

/**
 * Which online AI answers questions Iris cannot solve locally, and its settings. The cloud switch itself
 * (consent, on/off) stays in LumoPreferences.enabled for every provider. The OpenRouter key is encrypted with an
 * Android Keystore key; it is never logged, never exported and never part of a prompt.
 */
object IrisCloudPreferences {
    private var store: SharedPreferences? = null
    private val secrets by lazy { SecretStore.keystore() }
    private val _consent = MutableStateFlow(false)
    val consentState: StateFlow<Boolean> = _consent
    private val _provider = MutableStateFlow(CloudProviderId.OPENROUTER)
    val provider: StateFlow<CloudProviderId> = _provider

    @Synchronized fun initialize(context: Context) {
        if (store == null) {
            store = context.applicationContext.getSharedPreferences("iris-cloud", Context.MODE_PRIVATE)
            _provider.value = runCatching { CloudProviderId.valueOf(store!!.getString("provider", "OPENROUTER").orEmpty()) }.getOrDefault(CloudProviderId.OPENROUTER)
            if (!store!!.getBoolean("consent-migrated",false)) {
                store!!.edit().putBoolean("${_provider.value.name}-consent",store!!.getBoolean("or-consent",false)).putBoolean("consent-migrated",true).apply()
            }
            _consent.value = consent(context)
        }
    }
    private fun prefs(context: Context): SharedPreferences { initialize(context); return store!! }

    fun provider(context: Context): CloudProviderId { initialize(context); return _provider.value }
    fun setProvider(context: Context, value: CloudProviderId) { prefs(context).edit().putString("provider", value.name).apply(); _provider.value = value; _consent.value = consent(context); CloudBrain.forgetConversation() }

    fun model(context: Context): String = prefs(context).getString("or-model", "").orEmpty()
    /** Whether the chosen model listed tool calling when it was selected (models change; the list is re-read on demand). */
    fun modelTools(context: Context): Boolean = prefs(context).getBoolean("or-model-tools", false)
    fun setModel(context: Context, id: String, tools: Boolean) { prefs(context).edit().putString("or-model", id).putBoolean("or-model-tools", tools).apply(); CloudBrain.forgetConversation() }

    /** Paid models can only be chosen after the user switched this on. Off by default. */
    fun allowPaid(context: Context): Boolean = prefs(context).getBoolean("or-paid", false)
    fun setAllowPaid(context: Context, value: Boolean) { prefs(context).edit().putBoolean("or-paid", value).apply() }

    /** Ask OpenRouter to use only providers that do not collect prompts. Default on; it can hide some (free) models. */
    fun denyDataCollection(context: Context): Boolean = prefs(context).getBoolean("or-deny", true)
    fun setDenyDataCollection(context: Context, value: Boolean) { prefs(context).edit().putBoolean("or-deny", value).apply() }

    /** The user confirmed that questions and short local results go to OpenRouter and the model provider behind it. */
    fun openRouterConsent(context: Context): Boolean = consent(context)
    fun setOpenRouterConsent(context: Context, value: Boolean) = setConsent(context,value)

    /** Any OpenAI-compatible server (OpenAI, Groq, Mistral, a server of your own ...): address, model and optional key. */
    fun customUrl(context: Context): String = prefs(context).getString("custom-url", "").orEmpty()
    fun customModel(context: Context): String = prefs(context).getString("custom-model", "").orEmpty()
    fun customKey(context: Context): String? = prefs(context).getString("custom-key", null)?.let { secrets.decrypt(it) }?.takeIf { it.isNotBlank() }
    /** True for https addresses, and for plain http only on this phone or a private network (a local server). */
    fun validCustomUrl(url: String): Boolean {
        val u = url.trim().toHttpUrlOrNull() ?: return false
        if (u.isHttps) return true
        val h = u.host
        return h == "localhost" || h == "127.0.0.1" || h.startsWith("192.168.") || h.startsWith("10.") || Regex("172\\.(1[6-9]|2\\d|3[01])\\..*").matches(h)
    }
    fun setCustom(context: Context, url: String, model: String, key: String?) {
        require(validCustomUrl(url) && model.isNotBlank() && model.length <= 200) { "invalid" }
        prefs(context).edit().putString("custom-url", url.trim().trimEnd('/')).putString("custom-model", model.trim())
            .apply { if (!key.isNullOrBlank()) putString("custom-key", secrets.encrypt(key.trim())) }.apply()
        CloudBrain.forgetConversation()
    }
    fun clearCustomKey(context: Context) { prefs(context).edit().remove("custom-key").apply(); CloudBrain.forgetConversation() }

    fun hasKey(context: Context): Boolean = prefs(context).contains("or-key")
    fun apiKey(context: Context): String? = prefs(context).getString("or-key", null)?.let { secrets.decrypt(it) }?.takeIf { it.isNotBlank() }
    fun setApiKey(context: Context, key: String) {
        val clean = key.trim()
        require(clean.length in 8..400 && clean.none { it.isWhitespace() || it.isISOControl() }) { "invalid key" }
        prefs(context).edit().putString("or-key", secrets.encrypt(clean)).apply(); CloudBrain.forgetConversation()
    }
    /** Skill ids (media, search, weather, calendar, alarm, timer) that the online AI decides even though Iris understood them. */
    fun cloudFirst(context: Context): Set<String> = prefs(context).getString("cloud-first", "").orEmpty().split(',').filter { it.isNotBlank() }.toSet()
    fun setCloudFirst(context: Context, id: String, on: Boolean) {
        val next = (cloudFirst(context) - id).let { if (on) it + id else it }
        prefs(context).edit().putString("cloud-first", next.joinToString(",")).apply()
    }
    fun consent(context: Context, provider: CloudProviderId = provider(context)): Boolean = prefs(context).getBoolean("${provider.name}-consent", false)
    fun setConsent(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean("${provider(context).name}-consent",value).apply()
        _consent.value = consent(context)
        if (!value) { CloudBrain.forgetConversation(); org.stypox.dicio.iris.lumo.LumoSession.abortAll() }
    }
    fun remoteModel(context: Context, id: CloudProviderId = provider(context)) = prefs(context).getString("${id.name}-model", "").orEmpty()
    fun hasRemoteKey(context: Context, id:CloudProviderId = provider(context)) = prefs(context).contains("${id.name}-key")
    fun hasCustomKey(context: Context) = prefs(context).contains("custom-key")
    fun remoteKey(context: Context, id: CloudProviderId = provider(context)): String? = prefs(context).getString("${id.name}-key", null)?.let { secrets.decrypt(it) }?.takeIf { it.isNotBlank() }
    fun saveRemote(context: Context, id: CloudProviderId, model: String, key: String) {
        require(model.length <= 200 && model.none { it.isISOControl() })
        require(key.isBlank() || (key.trim().length in 8..400 && key.none { it.isWhitespace() || it.isISOControl() }))
        prefs(context).edit().putString("${id.name}-model", model.trim()).apply { if (key.isNotBlank()) putString("${id.name}-key", secrets.encrypt(key.trim())) }.apply()
        CloudBrain.forgetConversation()
    }
    fun clearRemoteKey(context: Context, id: CloudProviderId = provider(context)) { prefs(context).edit().remove("${id.name}-key").apply(); CloudBrain.forgetConversation() }
    fun clearApiKey(context: Context) { prefs(context).edit().remove("or-key").apply(); CloudBrain.forgetConversation() }
}
