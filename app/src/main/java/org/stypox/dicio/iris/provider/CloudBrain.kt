package org.stypox.dicio.iris.provider

import android.content.Context
import org.stypox.dicio.iris.lumo.LumoCapability
import org.stypox.dicio.iris.lumo.LumoPlanner
import org.stypox.dicio.iris.lumo.LumoPreferences
import org.stypox.dicio.iris.lumo.LumoReply
import org.stypox.dicio.iris.lumo.LumoSession
import org.stypox.dicio.iris.lumo.LumoUnavailable

/**
 * One entry point for "ask the online AI". Every provider returns the same validated LumoReply (text, question or
 * ONE tool proposal); Iris validates it again locally, asks for confirmation and performs it with real results.
 * No provider can execute anything and nothing switches providers or models silently.
 */
object CloudBrain {
    private val lock = Any()
    private val history = ArrayDeque<OpenRouterProtocol.Message>()
    private val client by lazy { OpenRouterClient() }

    /** Stateless providers (OpenRouter) get a short local history; Lumo keeps its own chat. */
    fun remember(input: String, reply: String) = synchronized(lock) {
        history.addLast(OpenRouterProtocol.Message("user", input.take(1500))); history.addLast(OpenRouterProtocol.Message("assistant", reply.take(1500)))
        while (history.size > 8 || history.sumOf { it.content.length } > OpenRouterProtocol.MAX_HISTORY_CHARS) history.removeFirst()
    }
    fun forgetConversation() = synchronized(lock) { history.clear() }
    private fun snapshot() = synchronized(lock) { history.toList() }

    suspend fun plan(context: Context, input: String, language: String, capabilities: List<LumoCapability>, receipt: String?, persona: String, currentInfo: Boolean, knowledge: Boolean = false): LumoReply =
        when (IrisCloudPreferences.provider(context)) {
            CloudProviderId.LUMO -> LumoSession.plan(input, language, capabilities, receipt, persona, currentInfo, knowledge)
            CloudProviderId.OPENROUTER -> planOpenRouter(context, input, language, capabilities, receipt, persona, currentInfo, knowledge)
            CloudProviderId.CUSTOM -> planCustom(context, input, language, capabilities, receipt, persona, currentInfo, knowledge)
        }

    private suspend fun planOpenRouter(context: Context, input: String, language: String, capabilities: List<LumoCapability>, receipt: String?, persona: String, currentInfo: Boolean, knowledge: Boolean = false): LumoReply {
        if (!LumoPreferences.isEnabled(context)) throw LumoUnavailable("disabled")
        val key = IrisCloudPreferences.apiKey(context)
        val model = IrisCloudPreferences.model(context)
        if (key == null || !IrisCloudPreferences.openRouterConsent(context)) throw CloudException(CloudFailure.SETUP)
        if (model.isBlank()) throw CloudException(CloudFailure.NO_MODEL)
        // This connection has no live web search: say so instead of letting a model guess about current events.
        if (currentInfo) throw LumoUnavailable("no_search")
        val useTools = IrisCloudPreferences.modelTools(context)
        val deny = IrisCloudPreferences.denyDataCollection(context)
        val skillIds = capabilities.take(40).map { it.id }
        return LumoPlanner.plan(input, language, capabilities, receipt, nativeTools = useTools, compact = false, persona = persona, currentInfo = false, knowledge = knowledge) { prompt, request ->
            val (system, user) = OpenRouterProtocol.split(prompt)
            val body = OpenRouterProtocol.requestBody(model, system, snapshot(), user, skillIds, useTools, deny)
            OpenRouterProtocol.toProtocol(client.complete(key, body), request)
        }
    }

    private suspend fun planCustom(context: Context, input: String, language: String, capabilities: List<LumoCapability>, receipt: String?, persona: String, currentInfo: Boolean, knowledge: Boolean = false): LumoReply {
        if (!LumoPreferences.isEnabled(context)) throw LumoUnavailable("disabled")
        val url = IrisCloudPreferences.customUrl(context)
        val model = IrisCloudPreferences.customModel(context)
        if (!IrisCloudPreferences.validCustomUrl(url) || !IrisCloudPreferences.openRouterConsent(context)) throw CloudException(CloudFailure.SETUP)
        if (model.isBlank()) throw CloudException(CloudFailure.NO_MODEL)
        if (currentInfo) throw LumoUnavailable("no_search")
        val key = IrisCloudPreferences.customKey(context)
        val skillIds = capabilities.take(40).map { it.id }
        return LumoPlanner.plan(input, language, capabilities, receipt, nativeTools = false, compact = false, persona = persona, currentInfo = false, knowledge = knowledge) { prompt, request ->
            val (system, user) = OpenRouterProtocol.split(prompt)
            val body = OpenRouterProtocol.requestBody(model, system, snapshot(), user, skillIds, false, false)
            OpenRouterProtocol.toProtocol(client.complete(key, body, "$url/chat/completions"), request)
        }
    }

    suspend fun listModels(context: Context): List<OpenRouterModel> = client.models(IrisCloudPreferences.apiKey(context))
}
