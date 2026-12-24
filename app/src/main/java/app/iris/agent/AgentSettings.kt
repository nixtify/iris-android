package app.iris.agent

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import org.stypox.dicio.iris.lumo.LumoPreferences
import org.stypox.dicio.iris.provider.CloudProviderId
import org.stypox.dicio.iris.provider.IrisCloudPreferences
import org.stypox.dicio.iris.provider.VeniceClient

/** Why the language model cannot take a turn, so that the assistant on the phone answers by itself. */
enum class NoModel {
    /** The online AI is off, or the user did not agree to the chosen provider. */
    OFF,
    /** A key, an address or a model is missing. */
    SETUP,
    /** Lumo can only talk: it cannot call the tools an agent works with. */
    LUMO,
    /** The same for models that are end-to-end encrypted. */
    E2EE,
    /** The chosen model does not list tool calling, or the user said that the one on their server cannot. */
    NO_TOOLS;

    /** The model can hold a conversation, only not act: it keeps answering what the phone cannot. */
    val talksOnly: Boolean get() = this == LUMO || this == E2EE || this == NO_TOOLS
}

/**
 * Turns what the user set under "AI assistant" into the `settings` and `options` of the core's `agent_turn`. The core decides from
 * these who answers; nothing here looks at the request.
 */
object AgentSettings {
    /** How much the model is used; [id] is the core's name for it. */
    enum class Mode(val id: String) { LOCAL("local"), BALANCED("balanced"), AI_FIRST("ai_first"), MOSTLY_AI("mostly_ai"), ONLY_AI("only_ai") }

    /** The mode that counts now: the user's choice ([AiMode]), but [Mode.LOCAL] without a yes and a model that can take the turn. */
    fun mode(context: Context): Mode = if (noModel(context) != null) Mode.LOCAL else AiMode.chosen(context)

    /** What keeps the chosen model from taking a turn; null when it can. */
    fun noModel(context: Context): NoModel? {
        if (!LumoPreferences.isEnabled(context) || !AiConsent.given(context)) return NoModel.OFF
        return limit(context) ?: NoModel.SETUP.takeIf { !setUp(context) }
    }

    /** Whether the model chosen for [provider] could never act, however well it is set up; null when it could. */
    fun limit(context: Context, provider: CloudProviderId = IrisCloudPreferences.provider(context)): NoModel? = when (provider) {
        CloudProviderId.LUMO -> NoModel.LUMO
        CloudProviderId.VENICE -> NoModel.E2EE.takeIf { VeniceClient.isE2ee(IrisCloudPreferences.veniceModel(context)) }
        CloudProviderId.OPENROUTER -> NoModel.NO_TOOLS.takeIf { IrisCloudPreferences.model(context).isNotBlank() && !IrisCloudPreferences.modelTools(context) }
        // a server of the user's own does not say what its model can do, so the user does
        CloudProviderId.CUSTOM -> NoModel.NO_TOOLS.takeIf { !IrisCloudPreferences.customTools(context) }
    }

    /** Whether the chosen provider has all it needs to answer, whatever its model can do. Lumo has nothing to set up here, its page knows. */
    fun setUp(context: Context): Boolean = when (IrisCloudPreferences.provider(context)) {
        CloudProviderId.OPENROUTER -> IrisCloudPreferences.apiKey(context) != null && IrisCloudPreferences.model(context).isNotBlank()
        CloudProviderId.VENICE -> IrisCloudPreferences.veniceConsent(context) && IrisCloudPreferences.veniceKey(context) != null &&
            IrisCloudPreferences.veniceUsable(context, IrisCloudPreferences.veniceModel(context))
        CloudProviderId.CUSTOM -> IrisCloudPreferences.validCustomUrl(IrisCloudPreferences.customUrl(context)) && IrisCloudPreferences.customModel(context).isNotBlank()
        CloudProviderId.LUMO -> true
    }

    /**
     * `settings` of `agent_turn`: the mode, the one model with what the catalog says about its thinking, and how much it should think. Without
     * a model that can take the turn the mode is local. [mode] is the user's, unless the phone's assistant hands a request over.
     */
    fun settings(context: Context, mode: Mode = mode(context)): JSONObject {
        val model = if (noModel(context) == null) model(context) else null
        return JSONObject().put("mode", if (model == null) Mode.LOCAL.id else mode.id).put("model", model ?: JSONObject.NULL).put("thinking", Thinking.chosen(context))
    }

    /** Who answers, as one word: another model than before starts a new conversation. */
    fun modelId(settings: JSONObject): String = settings.optJSONObject("model")?.let { "${it.getJSONObject("provider")} ${it.getString("model")}" }.orEmpty()

    private fun model(context: Context): JSONObject {
        fun model(kind: String, id: String, address: String? = null) =
            JSONObject().put("provider", JSONObject().put("kind", kind).apply { address?.let { put("base_url", it) } }).put("model", id)
        return when (IrisCloudPreferences.provider(context)) {
            CloudProviderId.VENICE -> IrisCloudPreferences.veniceModel(context).let {
                model("venice", it).put("thinks", IrisCloudPreferences.veniceCanThink(context, it)).put("levels", JSONArray(IrisCloudPreferences.veniceEfforts(context, it)))
            }
            CloudProviderId.CUSTOM -> model("custom", IrisCloudPreferences.customModel(context), IrisCloudPreferences.customUrl(context))
            else -> model("open_router", IrisCloudPreferences.model(context))
        }
    }

    /** `options` of `agent_turn`: OpenRouter's "no data collection". */
    fun options(context: Context): JSONObject = JSONObject().put("deny_data_collection", IrisCloudPreferences.denyDataCollection(context)).put("max_tokens", 0)
}
