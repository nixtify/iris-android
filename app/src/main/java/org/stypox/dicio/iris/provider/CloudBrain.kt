package org.stypox.dicio.iris.provider

import android.content.Context
import org.stypox.dicio.iris.lumo.LumoPreferences
import org.stypox.dicio.iris.lumo.LumoSession
import org.stypox.dicio.iris.lumo.LumoUnavailable

/**
 * The online services that are not the assistant's model: tidying up entries ([completeText]) and the research AI ([research]),
 * which the model reaches as its tool `research.ask`. The assistant itself runs in the core (`iris-agent`); its requests go
 * through app.iris.agent.AgentHttp. Nothing switches providers or models silently.
 */
object CloudBrain {
    private val client by lazy { OpenRouterClient() }

    /**
     * One plain text exchange with the chosen provider, for work that is not a conversation turn (tidying up entries).
     * Same consent and settings as conversation; no history and no memory. Throws [CloudException] / [LumoUnavailable].
     */
    suspend fun completeText(context: Context, system: String, user: String): String {
        if (!LumoPreferences.isEnabled(context)) throw LumoUnavailable("disabled")
        if (!IrisCloudPreferences.openRouterConsent(context)) throw CloudException(CloudFailure.SETUP)
        return when (IrisCloudPreferences.provider(context)) {
            CloudProviderId.OPENROUTER -> {
                val key = IrisCloudPreferences.apiKey(context) ?: throw CloudException(CloudFailure.SETUP)
                val model = IrisCloudPreferences.model(context).ifBlank { throw CloudException(CloudFailure.NO_MODEL) }
                client.complete(key, OpenRouterProtocol.requestBody(model, system, user, IrisCloudPreferences.denyDataCollection(context)))
            }
            CloudProviderId.CUSTOM -> {
                val url = IrisCloudPreferences.customUrl(context)
                val model = IrisCloudPreferences.customModel(context)
                if (!IrisCloudPreferences.validCustomUrl(url)) throw CloudException(CloudFailure.SETUP)
                if (model.isBlank()) throw CloudException(CloudFailure.NO_MODEL)
                client.complete(IrisCloudPreferences.customKey(context), OpenRouterProtocol.requestBody(model, system, user, false), "$url/chat/completions")
            }
            CloudProviderId.VENICE -> {
                val model = IrisCloudPreferences.veniceModel(context)
                venice(context, model, system, emptyList(), user) { IrisCloudPreferences.provider(context) == CloudProviderId.VENICE && IrisCloudPreferences.veniceModel(context) == model }
            }
            CloudProviderId.LUMO -> LumoSession.askText(system + "\n\n" + user)
        }
    }

    /** Whether a research AI is set up; knowledge questions then go there instead of to the assistant AI. */
    fun researchEnabled(context: Context): Boolean = IrisCloudPreferences.researchProvider(context) != null

    /**
     * A knowledge question for the research AI: the bare question with the core's answer instruction, nothing else (no app
     * protocol, no memory, no history). Returns prose ready to show and speak. Throws [CloudException] / [LumoUnavailable].
     */
    suspend fun research(context: Context, question: String, language: String): String {
        if (!LumoPreferences.isEnabled(context)) throw LumoUnavailable("disabled")
        if (!IrisCloudPreferences.openRouterConsent(context)) throw CloudException(CloudFailure.SETUP)
        val provider = IrisCloudPreferences.researchProvider(context) ?: throw CloudException(CloudFailure.SETUP)
        val chosen = IrisCloudPreferences.researchModel(context)
        val prompt = uniffi.iris_ffi.researchPrompt(language, question)
        // instruction and question as one system and one user message; Lumo's chat takes them as one message
        val system = prompt.substringBeforeLast("\n\n"); val user = prompt.substringAfterLast("\n\n")
        val raw = when (provider) {
            CloudProviderId.OPENROUTER -> {
                val key = IrisCloudPreferences.apiKey(context) ?: throw CloudException(CloudFailure.SETUP)
                val model = chosen.ifBlank { IrisCloudPreferences.model(context) }.ifBlank { throw CloudException(CloudFailure.NO_MODEL) }
                client.complete(key, OpenRouterProtocol.requestBody(model, system, user, IrisCloudPreferences.denyDataCollection(context)))
            }
            CloudProviderId.CUSTOM -> {
                val url = IrisCloudPreferences.customUrl(context)
                val model = chosen.ifBlank { IrisCloudPreferences.customModel(context) }
                if (!IrisCloudPreferences.validCustomUrl(url)) throw CloudException(CloudFailure.SETUP)
                if (model.isBlank()) throw CloudException(CloudFailure.NO_MODEL)
                client.complete(IrisCloudPreferences.customKey(context), OpenRouterProtocol.requestBody(model, system, user, false), "$url/chat/completions")
            }
            CloudProviderId.VENICE -> {
                // a research model of its own (without E2EE), or the assistant's model; an E2EE model needs its approved runtime
                val model = chosen.ifBlank { IrisCloudPreferences.veniceModel(context) }
                venice(context, model, system, emptyList(), user) { IrisCloudPreferences.researchProvider(context) == CloudProviderId.VENICE }
            }
            CloudProviderId.LUMO -> {
                val choice = chosen.takeIf { it.isNotBlank() }?.let { runCatching { org.stypox.dicio.iris.lumo.LumoChoice(it.substringBefore(':'), it.substringAfter(':', "fast")) }.getOrNull() }
                LumoSession.research(prompt, choice)
            }
        }
        return uniffi.iris_ffi.researchClean(raw) ?: throw CloudException(CloudFailure.FAILED)
    }

    suspend fun listModels(context: Context): List<OpenRouterModel> = client.models(IrisCloudPreferences.apiKey(context))

    /**
     * One Venice request through the Rust core. An E2EE model is encrypted on the phone and needs its approved runtime; any other
     * model (private or anonymized, as the catalog said when it was chosen) goes as plaintext over TLS, which the user chose in the
     * settings. [stillAllowed] is checked before every network step; a changed key, consent, approval or switch cancels the call.
     */
    private suspend fun venice(context: Context, model: String, system: String, history: List<OpenRouterProtocol.Message>, user: String, stillAllowed: () -> Boolean): String {
        if (!IrisCloudPreferences.veniceConsent(context)) throw CloudException(CloudFailure.SETUP)
        val key = IrisCloudPreferences.veniceKey(context) ?: throw CloudException(CloudFailure.SETUP)
        fun common() = stillAllowed() && IrisCloudPreferences.veniceConsent(context) && IrisCloudPreferences.veniceKey(context) == key
        if (VeniceClient.isE2ee(model)) {
            val fingerprint = IrisCloudPreferences.veniceTrust(context, model).ifBlank { throw CloudException(CloudFailure.SETUP) }
            return VeniceClient.complete(key, model, fingerprint, system, history, user) { common() && IrisCloudPreferences.veniceTrust(context, model) == fingerprint }
        }
        if (!IrisCloudPreferences.veniceUsable(context, model)) throw CloudException(CloudFailure.SETUP)
        return VeniceClient.completePlain(key, model, IrisCloudPreferences.veniceReasoning(context, model), system, history, user) { common() && IrisCloudPreferences.veniceUsable(context, model) }
    }
}
