package app.iris.agent

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONObject
import org.stypox.dicio.iris.lumo.LumoPreferences
import org.stypox.dicio.iris.provider.CloudProviderId
import org.stypox.dicio.iris.provider.IrisCloudPreferences
import org.stypox.dicio.iris.provider.VenicePrivacy

/**
 * How the assistant uses the language model: the mode, the tier, private models only, and one model per tier. The core's
 * router decides each turn from these (`settings` of `agent_turn`). Nothing goes online in [Mode.LOCAL], without the user's
 * consent to the online AI, or for a provider whose own consent or key is missing: such a provider's models are simply not
 * offered to the router.
 */
object AgentSettings {
    enum class Mode(val id: String) { LOCAL("local"), BALANCED("balanced"), AI_FIRST("ai_first"), MOSTLY_AI("mostly_ai"), ONLY_AI("only_ai") }
    enum class Tier(val id: String) { BLITZ("blitz"), STANDARD("standard"), MAX("max"), PRIVATE("private") }

    /** One model: who answers, its name there, and whether that provider keeps no prompts (from its catalog). */
    data class Model(val provider: CloudProviderId, val model: String, val private: Boolean, val baseUrl: String = "")

    /** What the user is told once after the update moved their old settings: why the mode or a model changed. */
    enum class Notice { LUMO_ASSISTANT, E2EE_MODEL, LEVEL_ONE }

    private const val VERSION = 1

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences("iris-agent", Context.MODE_PRIVATE).also { migrate(context, it) }

    fun mode(context: Context): Mode = prefs(context).getString("mode", null).let { id -> Mode.entries.firstOrNull { it.id == id } } ?: Mode.LOCAL
    fun setMode(context: Context, mode: Mode) { prefs(context).edit().putString("mode", mode.id).apply() }

    /** Null: Auto (the core picks by the request's difficulty). */
    fun tier(context: Context): Tier? = prefs(context).getString("tier", null).let { id -> Tier.entries.firstOrNull { it.id == id } }
    fun setTier(context: Context, tier: Tier?) { prefs(context).edit().apply { if (tier == null) remove("tier") else putString("tier", tier.id) }.apply() }

    fun privateOnly(context: Context): Boolean = prefs(context).getBoolean("private_only", false)
    fun setPrivateOnly(context: Context, on: Boolean) { prefs(context).edit().putBoolean("private_only", on).apply() }

    fun model(context: Context, tier: Tier): Model? = prefs(context).getString("model-${tier.id}", null)?.let(::parse)
    fun setModel(context: Context, tier: Tier, model: Model?) {
        prefs(context).edit().apply { if (model == null) remove("model-${tier.id}") else putString("model-${tier.id}", write(model).toString()) }.apply()
    }

    /** The notice the update left for the user, until it was shown. */
    fun notice(context: Context): Notice? = prefs(context).getString("notice", null)?.let { n -> Notice.entries.firstOrNull { it.name == n } }
    fun clearNotice(context: Context) { prefs(context).edit().remove("notice").apply() }

    /** Whether a provider may be reached now: the online AI is on and allowed, and this provider has its own consent and key. */
    fun usable(context: Context, m: Model): Boolean {
        if (!LumoPreferences.isEnabled(context) || !IrisCloudPreferences.openRouterConsent(context)) return false
        return when (m.provider) {
            CloudProviderId.OPENROUTER -> IrisCloudPreferences.apiKey(context) != null
            CloudProviderId.VENICE -> IrisCloudPreferences.veniceConsent(context) && IrisCloudPreferences.veniceKey(context) != null &&
                // only plaintext models: the end-to-end encrypted ones are not used by the assistant
                IrisCloudPreferences.venicePrivacy(context, m.model).let { p -> p == VenicePrivacy.PRIVATE || (p == VenicePrivacy.ANONYMIZED && IrisCloudPreferences.veniceAnonymized(context)) }
            CloudProviderId.CUSTOM -> m.baseUrl.isNotBlank() && IrisCloudPreferences.validCustomUrl(m.baseUrl)
            CloudProviderId.LUMO -> false
        }
    }

    /** The mode the router gets: local whenever nothing may go online. */
    fun effectiveMode(context: Context): Mode =
        if (!LumoPreferences.isEnabled(context) || !IrisCloudPreferences.openRouterConsent(context)) Mode.LOCAL else mode(context)

    /** `settings` of `agent_turn`. */
    fun settingsJson(context: Context): JSONObject {
        val models = JSONObject()
        Tier.entries.forEach { t -> model(context, t)?.takeIf { usable(context, it) }?.let { models.put(t.id, write(it)) } }
        return JSONObject()
            .put("mode", effectiveMode(context).id)
            .put("tier", tier(context)?.let { JSONObject().put("fixed", it.id) } ?: "auto")
            .put("private_only", privateOnly(context))
            .put("models", models)
    }

    /** `options` of `agent_turn`: OpenRouter's "no data collection" switch and Venice's reasoning level for its model. */
    fun optionsJson(context: Context): JSONObject {
        val venice = Tier.entries.firstNotNullOfOrNull { t -> model(context, t)?.takeIf { it.provider == CloudProviderId.VENICE } }
        return JSONObject()
            .put("deny_data_collection", IrisCloudPreferences.denyDataCollection(context))
            .put("reasoning", venice?.let { IrisCloudPreferences.veniceReasoning(context, it.model) }.orEmpty())
            .put("max_tokens", 0)
    }

    internal fun write(m: Model): JSONObject = JSONObject()
        .put("provider", JSONObject().put("kind", when (m.provider) {
            CloudProviderId.OPENROUTER -> "open_router"; CloudProviderId.VENICE -> "venice"; else -> "custom"
        }).apply { if (m.provider == CloudProviderId.CUSTOM) put("base_url", m.baseUrl) })
        .put("model", m.model).put("private", m.private)

    private fun parse(raw: String): Model? = runCatching {
        val o = JSONObject(raw)
        val p = o.getJSONObject("provider")
        val provider = when (p.getString("kind")) { "open_router" -> CloudProviderId.OPENROUTER; "venice" -> CloudProviderId.VENICE; "custom" -> CloudProviderId.CUSTOM; else -> return null }
        Model(provider, o.getString("model"), o.optBoolean("private"), p.optString("base_url"))
    }.getOrNull()

    /**
     * Once, after the update: the old "AI use" level becomes a mode (1 and 2 Balanced, 3 AI first, 4 Mostly AI), the provider's
     * model fills every tier. A new install, or one that never allowed the online AI, starts in Local. Lumo as the assistant
     * and Venice's end-to-end encrypted models are gone: such a user starts in Local and is told why.
     */
    @Synchronized
    private fun migrate(context: Context, p: SharedPreferences) {
        if (p.getInt("version", 0) >= VERSION) return
        val e = p.edit().putInt("version", VERSION)
        val allowed = LumoPreferences.isEnabled(context) && IrisCloudPreferences.openRouterConsent(context)
        val old = context.applicationContext.getSharedPreferences("iris-cloud", Context.MODE_PRIVATE)
        val level = if (old.contains("ai-level")) IrisCloudPreferences.aiLevel(context) else 2
        var mode = when (level) { 3 -> Mode.AI_FIRST; 4 -> Mode.MOSTLY_AI; else -> Mode.BALANCED }
        var notice: Notice? = if (level == 1) Notice.LEVEL_ONE else null
        val model: Model? = when (IrisCloudPreferences.provider(context)) {
            CloudProviderId.LUMO -> { if (allowed) notice = Notice.LUMO_ASSISTANT; mode = Mode.LOCAL; null }
            CloudProviderId.OPENROUTER -> IrisCloudPreferences.model(context).takeIf { it.isNotBlank() }?.let { Model(CloudProviderId.OPENROUTER, it, false) }
            CloudProviderId.CUSTOM -> IrisCloudPreferences.customModel(context).takeIf { it.isNotBlank() && IrisCloudPreferences.customUrl(context).isNotBlank() }
                ?.let { Model(CloudProviderId.CUSTOM, it, false, IrisCloudPreferences.customUrl(context)) }
            CloudProviderId.VENICE -> {
                val id = IrisCloudPreferences.veniceModel(context)
                when (IrisCloudPreferences.venicePrivacy(context, id)) {
                    VenicePrivacy.E2EE -> { if (allowed) notice = Notice.E2EE_MODEL; mode = Mode.LOCAL; null }
                    VenicePrivacy.PRIVATE -> Model(CloudProviderId.VENICE, id, true)
                    VenicePrivacy.ANONYMIZED -> Model(CloudProviderId.VENICE, id, false)
                }
            }
        }
        if (!allowed) { mode = Mode.LOCAL; notice = null }
        if (model != null) Tier.entries.filter { it != Tier.PRIVATE || model.private }.forEach { e.putString("model-${it.id}", write(model).toString()) }
        e.putString("mode", mode.id)
        if (notice != null) e.putString("notice", notice.name)
        e.commit()
    }
}
