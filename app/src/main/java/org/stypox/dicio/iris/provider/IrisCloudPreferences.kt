package org.stypox.dicio.iris.provider

import android.content.Context
import android.content.SharedPreferences
import androidx.annotation.VisibleForTesting
import app.iris.agent.AiSettingsMigration
import app.iris.agent.Thinking
import app.iris.usage.ModelPrices
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

enum class CloudProviderId { LUMO, OPENROUTER, CUSTOM, VENICE }

/**
 * Which online AI answers questions Iris cannot solve locally, and its settings. The cloud switch itself
 * (consent, on/off) stays in LumoPreferences.enabled for every provider. The OpenRouter key is encrypted with an
 * Android Keystore key; it is never logged, never exported and never part of a prompt.
 */
object IrisCloudPreferences {
    private const val VENICE_KEY_CONTEXT = "iris-cloud/venice-key/v1"
    private var store: SharedPreferences? = null
    private val secrets by lazy { SecretStore.keystore() }
    private val _provider = MutableStateFlow(CloudProviderId.OPENROUTER)
    val provider: StateFlow<CloudProviderId> = _provider
    private val _research = MutableStateFlow<CloudProviderId?>(null)
    /** Read by the screens that host the Lumo page: Lumo is needed when it is the assistant or the research AI. */
    val research: StateFlow<CloudProviderId?> = _research

    @Synchronized fun initialize(context: Context) {
        if (store == null) {
            store = context.applicationContext.getSharedPreferences("iris-cloud", Context.MODE_PRIVATE).also(AiSettingsMigration::run)
            _provider.value = runCatching { CloudProviderId.valueOf(store!!.getString("provider", "OPENROUTER").orEmpty()) }.getOrDefault(CloudProviderId.OPENROUTER)
            _research.value = store!!.getString("research-provider", "").orEmpty().let { n -> CloudProviderId.entries.firstOrNull { it.name == n } }
        }
    }
    private fun prefs(context: Context): SharedPreferences { initialize(context); return store!! }
    /** As if the user had never set [keys]. */
    @VisibleForTesting internal fun forget(context: Context, vararg keys: String) { prefs(context).edit().apply { keys.forEach(::remove) }.commit() }

    fun provider(context: Context): CloudProviderId { initialize(context); return _provider.value }
    /** False until the user picked a provider themselves; [provider] then names a default. */
    fun providerChosen(context: Context): Boolean = prefs(context).contains("provider")
    fun setProvider(context: Context, value: CloudProviderId) { VeniceClient.cancelActive(); prefs(context).edit().putString("provider", value.name).apply(); _provider.value = value; CloudBrain.forgetConversation() }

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

    /** The online AI gives new reminders a clean title. On by default; needs the consent above. */
    fun aiOrganize(context: Context): Boolean = prefs(context).getBoolean("ai-organize", true)
    fun setAiOrganize(context: Context, value: Boolean) { prefs(context).edit().putBoolean("ai-organize", value).apply() }
    /** Iris asks before taking over the AI's title. On by default. */
    fun aiOrganizeConfirm(context: Context): Boolean = prefs(context).getBoolean("ai-organize-confirm", true)
    fun setAiOrganizeConfirm(context: Context, value: Boolean) { prefs(context).edit().putBoolean("ai-organize-confirm", value).apply() }
    /** The user's own rules for lists, given to the AI as they are ("Döner → Essen"). */
    fun aiRules(context: Context): String = prefs(context).getString("ai-rules", "").orEmpty()
    fun setAiRules(context: Context, value: String) { prefs(context).edit().putString("ai-rules", value.take(600)).putBoolean("ai-rules-every-request", true).apply() }
    /**
     * The rules as a request may carry them. Earlier versions sent them only while tidying up was on, so rules written then
     * do not leave the phone with tidying off until the user saves them again, under the words that say where they go.
     */
    fun aiRulesToSend(context: Context): String =
        if (aiOrganize(context) || prefs(context).getBoolean("ai-rules-every-request", false)) aiRules(context) else ""

    /**
     * A second, stronger AI only for knowledge questions ("Wer war der 17. Präsident der USA?"). It gets the bare question with
     * a short answer instruction, no app context and no memory; the assistant AI only gets a note that the user looked it up.
     * Null: off, the assistant AI answers as before. It uses the chosen provider's own key and address.
     */
    fun researchProvider(context: Context): CloudProviderId? = prefs(context).getString("research-provider", "").orEmpty().let { n -> CloudProviderId.entries.firstOrNull { it.name == n } }
    /** The model for research: an OpenRouter or custom model id, a Venice E2EE model, or for Lumo "model:response" (lumo-max:thinking). Empty: the provider's own model. */
    fun researchModel(context: Context): String = prefs(context).getString("research-model", "").orEmpty()
    fun setResearch(context: Context, provider: CloudProviderId?, model: String) {
        val m = model.trim()
        require(m.length <= 200 && m.all { it.isLetterOrDigit() || it in "._-:/@" })
        if (provider == CloudProviderId.LUMO && m.isNotEmpty()) require(m.substringBefore(':') in org.stypox.dicio.iris.lumo.LumoOptions.models && m.substringAfter(':', "fast") in org.stypox.dicio.iris.lumo.LumoOptions.responses)
        if (provider == CloudProviderId.VENICE && m.isNotEmpty()) require(validVeniceModel(m))
        prefs(context).edit().putString("research-provider", provider?.name.orEmpty()).putString("research-model", m).apply()
        _research.value = provider
    }

    /** Real conversations ("ich fühle mich heute mies, weil ...") go to the online AI, with the memory; set phrases stay local. On by default. */
    fun conversationsToAi(context: Context): Boolean = prefs(context).getBoolean("conversations-to-ai", true)
    fun setConversationsToAi(context: Context, value: Boolean) { prefs(context).edit().putBoolean("conversations-to-ai", value).apply() }

    /** The core's name of the mode the user chose, "" before they chose one. Read it through [app.iris.agent.AiMode]. */
    fun mode(context: Context): String = prefs(context).getString("ai-mode", "").orEmpty()
    fun setMode(context: Context, id: String) { prefs(context).edit().putString("ai-mode", id).apply() }

    /** Names, places and numbers go to the online AI as placeholders ([app.iris.agent.HiddenNames]). Off by default. */
    fun hideNames(context: Context): Boolean = prefs(context).getBoolean("hide-names", false)
    fun setHideNames(context: Context, value: Boolean) { prefs(context).edit().putBoolean("hide-names", value).apply() }

    /** Knowledge and web questions go to the online AI at once instead of being asked back first. Needs the consent above. On by default. */
    fun knowledgeToAi(context: Context): Boolean = prefs(context).getBoolean("knowledge-to-ai", true)
    fun setKnowledgeToAi(context: Context, value: Boolean) { prefs(context).edit().putBoolean("knowledge-to-ai", value).apply() }

    /** A short follow-up to an answer of the online AI ("and the fifth?") stays with the AI. On by default. */
    fun followUpsToAi(context: Context): Boolean = prefs(context).getBoolean("followups-to-ai", true)
    fun setFollowUpsToAi(context: Context, value: Boolean) { prefs(context).edit().putBoolean("followups-to-ai", value).apply() }

    /** Any OpenAI-compatible server (OpenAI, Groq, Mistral, a server of your own ...): address, model and optional key. */
    fun customUrl(context: Context): String = prefs(context).getString("custom-url", "").orEmpty()
    fun customModel(context: Context): String = prefs(context).getString("custom-model", "").orEmpty()
    /**
     * The key for a request to [address]; null when it is not the server the key was entered for. Whoever sends names the address, and
     * address and key change together ([setCustom]), so that a key never reaches another server.
     */
    @Synchronized fun customKey(context: Context, address: String): String? =
        if (!sameServer(address, customUrl(context))) null else prefs(context).getString("custom-key", null)?.let { secrets.decrypt(it) }?.takeIf { it.isNotBlank() }
    /** The same scheme, host and port. The path does not count: it is the same server. */
    fun sameServer(a: String, b: String): Boolean = sameServer(a.trim().toHttpUrlOrNull(), b.trim().toHttpUrlOrNull())
    fun sameServer(a: HttpUrl?, b: HttpUrl?): Boolean = a != null && b != null && a.scheme == b.scheme && a.host == b.host && a.port == b.port
    /** True for https addresses, and for plain http only on this phone or a private network (a local server). */
    fun validCustomUrl(url: String): Boolean {
        val u = url.trim().toHttpUrlOrNull() ?: return false
        if (u.isHttps) return true
        val h = u.host
        return h == "localhost" || h == "127.0.0.1" || h.startsWith("192.168.") || h.startsWith("10.") || Regex("172\\.(1[6-9]|2\\d|3[01])\\..*").matches(h)
    }
    /** Without a [key] the saved one stays, but only for the server it was entered for: a new server starts without. */
    @Synchronized fun setCustom(context: Context, url: String, model: String, key: String?) {
        require(validCustomUrl(url) && model.isNotBlank() && model.length <= 200) { "invalid" }
        val moved = !sameServer(url, customUrl(context))
        prefs(context).edit().putString("custom-url", url.trim().trimEnd('/')).putString("custom-model", model.trim())
            .apply { if (!key.isNullOrBlank()) putString("custom-key", secrets.encrypt(key.trim())) else if (moved) remove("custom-key") }.apply()
        CloudBrain.forgetConversation()
    }
    /** Whether the model on this server can call tools, which the server does not say. On by default; off, it is asked like any model that only talks. */
    fun customTools(context: Context): Boolean = prefs(context).getBoolean("custom-tools", true)
    fun setCustomTools(context: Context, value: Boolean) { prefs(context).edit().putBoolean("custom-tools", value).apply(); CloudBrain.forgetConversation() }
    fun clearCustomKey(context: Context) { prefs(context).edit().remove("custom-key").apply() }

    fun hasKey(context: Context): Boolean = apiKey(context) != null
    fun apiKey(context: Context): String? = prefs(context).getString("or-key", null)?.let { secrets.decrypt(it) }?.takeIf { it.isNotBlank() }
    fun setApiKey(context: Context, key: String) {
        val clean = key.trim()
        require(clean.length in 8..400 && clean.none { it.isWhitespace() || it.isISOControl() }) { "invalid key" }
        prefs(context).edit().putString("or-key", secrets.encrypt(clean)).apply()
    }
    fun clearApiKey(context: Context) { prefs(context).edit().remove("or-key").apply(); CloudBrain.forgetConversation() }

    fun veniceKey(context: Context): String? = prefs(context).getString("venice-key", null)?.let { secrets.decrypt(it, VENICE_KEY_CONTEXT) }?.takeIf(String::isNotBlank)
    fun setVeniceKey(context: Context, key: String) {
        VeniceClient.cancelActive()
        val clean = key.trim()
        require(clean.length in 8..400 && clean.none { it.isWhitespace() || it.isISOControl() })
        prefs(context).edit().putString("venice-key", secrets.encrypt(clean, VENICE_KEY_CONTEXT)).apply()
        CloudBrain.forgetConversation()
    }
    fun clearVeniceKey(context: Context) { VeniceClient.cancelActive(); prefs(context).edit().remove("venice-key").apply(); CloudBrain.forgetConversation() }
    fun veniceConsent(context: Context): Boolean = prefs(context).getBoolean("venice-consent", false)
    fun setVeniceConsent(context: Context, on: Boolean) { VeniceClient.cancelActive(); prefs(context).edit().putBoolean("venice-consent", on).apply(); CloudBrain.forgetConversation() }
    /** The model the user picked, else the default if Venice's catalog lists it, else "" ([app.iris.agent.DefaultModel]). */
    fun veniceModel(context: Context): String = prefs(context).let { p ->
        p.getString("venice-model", null) ?: VeniceClient.DEFAULT_MODEL.takeIf { p.getBoolean("venice-default-listed", false) }.orEmpty()
    }
    /** What the catalog said about the default model; null: it does not list it. */
    fun setVeniceDefault(context: Context, model: VeniceModel?) {
        if (model != null) rememberVeniceModel(context, model)
        prefs(context).edit().putBoolean("venice-default-listed", model != null).apply()
        Thinking.settle(context)
    }
    /** Any Venice model id; whether it is E2EE ("e2ee-...") decides the protocol, the catalog decides what is offered. */
    fun validVeniceModel(id: String): Boolean = id.isNotEmpty() && id.length <= 200 && id.all { it.isLetterOrDigit() || it in "._-" }
    fun setVeniceModel(context: Context, model: VeniceModel) {
        VeniceClient.cancelActive()
        rememberVeniceModel(context, model)
        prefs(context).edit().putString("venice-model", model.id).apply(); CloudBrain.forgetConversation()
        Thinking.settle(context)
    }
    /** Keeps what the catalog said about a chosen model (privacy, reasoning levels), so a request needs no catalog call. */
    fun rememberVeniceModel(context: Context, model: VeniceModel) {
        require(validVeniceModel(model.id) && (model.privacy == VenicePrivacy.E2EE) == VeniceClient.isE2ee(model.id))
        val efforts = model.effortOptions.filter { it in EFFORTS }
        prefs(context).edit().putString("venice-privacy-${model.id}", model.privacy.name).putBoolean("venice-thinks-${model.id}", model.reasoning)
            .putString("venice-efforts-${model.id}", efforts.joinToString(","))
            .putString("venice-default-effort-${model.id}", model.defaultEffort.takeIf { it in efforts }.orEmpty()).apply()
        model.price?.let { ModelPrices.learn(context, CloudProviderId.VENICE, model.id, it) }
        Thinking.settle(context)
    }
    /** The reasoning levels Venice documents; a model takes the ones its catalog entry lists. */
    val EFFORTS = listOf("none", "minimal", "low", "medium", "high", "xhigh", "max")
    /** Whether the model thinks before answering, its levels and its default level, as the catalog said when it was chosen. */
    fun veniceThinks(context: Context, model: String): Boolean = prefs(context).getBoolean("venice-thinks-$model", false)
    fun veniceEfforts(context: Context, model: String): List<String> = prefs(context).getString("venice-efforts-$model", "").orEmpty().split(',').filter { it in EFFORTS }
    fun veniceDefaultEffort(context: Context, model: String): String = prefs(context).getString("venice-default-effort-$model", "").orEmpty()
    /** Whether a request can say how much [model] thinks: not to an E2EE model, and not to one the catalog knows no thinking of. */
    fun veniceCanThink(context: Context, model: String): Boolean = !VeniceClient.isE2ee(model) && veniceThinks(context, model)

    /** The assistant's setting and the level it lost, see [Thinking]. */
    fun thinking(context: Context): String = prefs(context).getString("thinking", null) ?: Thinking.OFF
    fun lostThinking(context: Context): String = prefs(context).getString("thinking-lost", "").orEmpty()
    fun setThinking(context: Context, value: String, lost: String) { prefs(context).edit().putString("thinking", value).putString("thinking-lost", lost).apply() }

    /** The choices for a research model of its own: "" (its own default), "off" for a thinking model, and its levels without "none" (that is "off"). */
    fun researchReasoningChoices(context: Context, model: String): List<String> =
        if (!veniceCanThink(context, model)) emptyList() else listOf("", "off") + veniceEfforts(context, model).filter { it != "none" }
    /** How much a research model of its own thinks: "" its default, "off", or one of its levels. Thinking models start with "off": fastest. */
    fun researchReasoning(context: Context, model: String): String {
        val choices = researchReasoningChoices(context, model)
        if (choices.isEmpty()) return ""
        val saved = prefs(context).getString("venice-reasoning-$model", "off").orEmpty()
        return if (saved in choices) saved else ""
    }
    fun setResearchReasoning(context: Context, model: String, value: String) {
        require(value in researchReasoningChoices(context, model))
        prefs(context).edit().putString("venice-reasoning-$model", value).apply()
    }
    /** How the catalog said a model is handled when it was chosen; models without E2EE send plaintext to Venice. */
    fun venicePrivacy(context: Context, model: String = veniceModel(context)): VenicePrivacy =
        if (VeniceClient.isE2ee(model)) VenicePrivacy.E2EE
        else prefs(context).getString("venice-privacy-$model", null)?.let { n -> VenicePrivacy.entries.firstOrNull { it.name == n && it != VenicePrivacy.E2EE } } ?: VenicePrivacy.ANONYMIZED
    /** Anonymized models (Venice forwards the text to the model's maker, e.g. Anthropic, Google, OpenAI) are offered. Off by default. */
    fun veniceAnonymized(context: Context): Boolean = prefs(context).getBoolean("venice-anonymized", false)
    fun setVeniceAnonymized(context: Context, on: Boolean) { VeniceClient.cancelActive(); prefs(context).edit().putBoolean("venice-anonymized", on).apply() }
    /** Whether a model may be used now: E2EE needs its approved runtime, anonymized ones the switch above. */
    fun veniceUsable(context: Context, model: String): Boolean = model.isNotBlank() && when (venicePrivacy(context, model)) {
        VenicePrivacy.E2EE -> veniceTrust(context, model).isNotBlank()
        VenicePrivacy.PRIVATE -> true
        VenicePrivacy.ANONYMIZED -> veniceAnonymized(context)
    }
    fun veniceTrust(context: Context, model: String = veniceModel(context)): String = prefs(context).getString("venice-trust-$model", "").orEmpty()
    fun trustVenice(context: Context, model: String, fingerprint: String) {
        VeniceClient.cancelActive()
        require(VeniceClient.isE2ee(model) && model == veniceModel(context) && fingerprint.matches(Regex("[0-9a-f]{64}")))
        prefs(context).edit().putString("venice-trust-$model", fingerprint).apply(); CloudBrain.forgetConversation()
    }
    fun clearVeniceTrust(context: Context, model: String = veniceModel(context)) { VeniceClient.cancelActive(); prefs(context).edit().remove("venice-trust-$model").apply(); CloudBrain.forgetConversation() }
}
