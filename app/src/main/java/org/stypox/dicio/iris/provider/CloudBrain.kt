package org.stypox.dicio.iris.provider

import android.content.Context
import androidx.annotation.VisibleForTesting
import app.iris.agent.AiConsent
import app.iris.agent.Thinking
import app.iris.agent.CurrentTime
import app.iris.usage.Use
import app.iris.usage.UsageMeter
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CancellationException
import org.stypox.dicio.iris.lumo.LumoChoice
import org.stypox.dicio.iris.lumo.LumoPreferences
import org.stypox.dicio.iris.lumo.LumoSession
import org.stypox.dicio.iris.lumo.LumoUnavailable
import org.stypox.dicio.iris.memory.MemoryContext

/**
 * The online AI where only text is wanted: conversation with a model that can talk but not act, tidying up entries, research. A model
 * that can act answers through the core's agent instead (`app.iris.agent`). Nothing here carries out an action, and nothing switches
 * providers or models silently.
 */
object CloudBrain {
    private val lock = Any()
    private val history = ArrayDeque<OpenRouterProtocol.Message>()
    private val online by lazy { OpenRouterClient() }
    /** Tests answer here in place of OpenRouter and of a server of the user's own. */
    @VisibleForTesting internal var clientForTests: OpenRouterClient? = null
    private val client get() = clientForTests ?: online
    /** Lumo is a web page, which tests do not have: they answer the question here as Lumo would. */
    @VisibleForTesting internal var lumoForTests: ((String) -> String)? = null

    /** A conversation ends after this long without a question to the online AI. */
    private val SESSION_IDLE_MS = TimeUnit.MINUTES.toMillis(30)
    private const val MAX_TURNS = 4
    private var lastAskAt = 0L

    /** Lumo keeps its own chat, which may still hold a memory that has changed since; its next question starts a new chat first. */
    @Volatile private var lumoMemoryStale = false

    /** Stateless providers (OpenRouter, a server of the user's own, Venice) get a short history from here; Lumo keeps its own chat. */
    fun remember(input: String, reply: String) = synchronized(lock) {
        history.addLast(OpenRouterProtocol.Message("user", input.take(1500))); history.addLast(OpenRouterProtocol.Message("assistant", reply.take(1500)))
        while (history.size > 2 * MAX_TURNS || history.sumOf { it.content.length } > OpenRouterProtocol.MAX_HISTORY_CHARS) history.removeFirst()
    }

    fun forgetConversation() = synchronized(lock) { history.clear() }

    /** An entry was added, deleted or switched off. Only Lumo has to be told: everyone else gets the memory anew with each request. */
    fun memoryChanged() { lumoMemoryStale = true }

    /**
     * One turn of a conversation with a model that can only talk: the user's words, the memory as background, no app rules. [factual]: a
     * question of knowledge, asked without the memory. Such a model has no clock, so date and time go along. [currentInfo]: it needs the web, which only Lumo has; the others throw `no_search`.
     * Returns prose ready to show and speak. Throws [CloudException] / [LumoUnavailable].
     */
    suspend fun talk(context: Context, input: String, language: String, currentInfo: Boolean, factual: Boolean): String {
        requireOn(context)
        val now = CurrentTime.line(context, language)
        if (IrisCloudPreferences.provider(context) == CloudProviderId.LUMO) {
            requireAgreed(AiConsent.given(context, CloudProviderId.LUMO))
            if (lumoMemoryStale) {
                lumoMemoryStale = false
                try { LumoSession.newConversation() } catch (e: CancellationException) { throw e } catch (_: Exception) { }
            }
            return prose(lumo(context, Use.ASSISTANT) { lumoForTests?.invoke(input) ?: LumoSession.talk(input, language, currentInfo, factual, now) })
        }
        if (currentInfo) throw LumoUnavailable("no_search")
        val (system, user) = if (factual) question(language, input) else uniffi.iris_ffi.researchChat(language, "", MemoryContext.current()).trim() to input
        return prose(assistant(context, Use.ASSISTANT, "$now\n$system", conversation(), user))
    }

    /** One plain text exchange with the chosen provider for work that is not a conversation (tidying up entries): no history, no memory. */
    suspend fun completeText(context: Context, system: String, user: String): String {
        requireOn(context)
        if (IrisCloudPreferences.provider(context) != CloudProviderId.LUMO) return assistant(context, Use.TIDYING, system, emptyList(), user)
        requireAgreed(AiConsent.given(context, CloudProviderId.LUMO))
        return lumo(context, Use.TIDYING) { LumoSession.askText(system + "\n\n" + user) }
    }

    /** Lumo names no tokens and no price: only that it answered is counted. */
    private inline fun lumo(context: Context, use: Use, ask: () -> String): String = ask().also { UsageMeter.request(context, use, CloudProviderId.LUMO, "", null) }

    /** Whether a research AI is set up; knowledge questions then go there instead of to the assistant AI. */
    fun researchEnabled(context: Context): Boolean = IrisCloudPreferences.researchProvider(context) != null

    /**
     * A knowledge question for the research AI: the bare question with the core's answer instruction, nothing else (no memory, no
     * history). It needs the user's yes to this receiver, not only to the assistant AI. Returns prose ready to show and speak. Throws [CloudException] / [LumoUnavailable].
     */
    suspend fun research(context: Context, question: String, language: String): String {
        requireOn(context)
        val provider = IrisCloudPreferences.researchProvider(context) ?: throw CloudException(CloudFailure.SETUP)
        val chosen = IrisCloudPreferences.researchModel(context)
        if (provider == CloudProviderId.LUMO) {
            requireAgreed(AiConsent.givenForResearch(context, provider))
            val choice = chosen.takeIf { it.isNotBlank() }?.let { runCatching { LumoChoice(it.substringBefore(':'), it.substringAfter(':', "fast")) }.getOrNull() }
            return prose(lumo(context, Use.RESEARCH) { LumoSession.research(uniffi.iris_ffi.researchPrompt(language, question), choice) })
        }
        val (system, user) = question(language, question)
        return prose(complete(context, Use.RESEARCH, provider, chosen, hard = true, system, emptyList(), user) { IrisCloudPreferences.researchProvider(context) == provider && AiConsent.givenForResearch(context, provider) })
    }

    /** Whether [e] means that something is missing in the settings, not that the service failed. */
    fun notSetUp(e: Exception): Boolean =
        (e as? CloudException)?.failure in setOf(CloudFailure.SETUP, CloudFailure.NO_MODEL) || (e as? LumoUnavailable)?.code in setOf("disabled", "login", "connect")

    /**
     * The assistant AI learns that the user looked [question] up, without an extra request: a note in the local history that goes
     * along with its next turn. Lumo keeps its own chat, so as the assistant it gets no note (that would cost a message).
     */
    fun noteResearch(question: String, de: Boolean) {
        val q = question.take(300)
        remember(
            if (de) "(Nur zur Info, keine Antwort nötig: Ich habe nachgeschlagen: „$q“)" else "(Just for your information, no answer needed: I looked up \"$q\")",
            if (de) "(Die Recherche-KI hat das beantwortet.)" else "(The research AI answered that.)",
        )
    }

    suspend fun listModels(context: Context): List<OpenRouterModel> = client.models(IrisCloudPreferences.apiKey(context))

    /** How many models the user's own server lists. It is asked at its own address, with its own key, and only after the user's yes to it. */
    suspend fun ownServerModels(context: Context): Int {
        requireOn(context)
        requireAgreed(AiConsent.given(context, CloudProviderId.CUSTOM, AiConsent.Use.RESEARCH))
        val url = IrisCloudPreferences.customUrl(context)
        if (!IrisCloudPreferences.validCustomUrl(url)) throw CloudException(CloudFailure.SETUP)
        return client.modelCount(IrisCloudPreferences.customKey(context, url), "$url/models")
    }

    private fun requireOn(context: Context) { if (!LumoPreferences.isEnabled(context)) throw LumoUnavailable("disabled") }
    private fun requireAgreed(yes: Boolean) { if (!yes) throw CloudException(CloudFailure.SETUP) }

    /** The core's instruction for a knowledge question as the system message, the question itself as the user's. */
    private fun question(language: String, text: String): Pair<String, String> =
        uniffi.iris_ffi.researchPrompt(language, text).let { it.substringBefore("\n\n") to it.substringAfter("\n\n") }

    private fun prose(raw: String): String = uniffi.iris_ffi.researchClean(raw) ?: throw CloudException(CloudFailure.UNREADABLE)

    /** The conversation so far; after a long pause a new one begins. */
    private fun conversation(): List<OpenRouterProtocol.Message> = synchronized(lock) {
        val now = System.currentTimeMillis()
        if (lastAskAt != 0L && now - lastAskAt > SESSION_IDLE_MS) history.clear()
        lastAskAt = now
        history.toList()
    }

    /** One request to the provider and model chosen for the assistant. */
    private suspend fun assistant(context: Context, use: Use, system: String, history: List<OpenRouterProtocol.Message>, user: String): String {
        val provider = IrisCloudPreferences.provider(context)
        return complete(context, use, provider, "", hard = false, system, history, user) { IrisCloudPreferences.provider(context) == provider && AiConsent.given(context, provider) }
    }

    /**
     * One request to [provider] (not Lumo, which is a page and no API). [model] blank: the one chosen for the assistant, with its setting for
     * thinking, for which [hard] says whether the work is worth it. [allowed]: the
     * user chose this provider for this work and agreed to sending it there; checked here, where it is sent, so that no caller can forget it.
     */
    private suspend fun complete(context: Context, use: Use, provider: CloudProviderId, model: String, hard: Boolean, system: String, history: List<OpenRouterProtocol.Message>, user: String, allowed: () -> Boolean): String {
        requireAgreed(allowed())
        return when (provider) {
            CloudProviderId.OPENROUTER -> {
                val key = IrisCloudPreferences.apiKey(context) ?: throw CloudException(CloudFailure.SETUP)
                val id = model.ifBlank { IrisCloudPreferences.model(context) }.ifBlank { throw CloudException(CloudFailure.NO_MODEL) }
                counted(context, use, provider, id) { asked -> client.complete(key, OpenRouterProtocol.requestBody(id, system, history, user, IrisCloudPreferences.denyDataCollection(context)), answered = asked) }
            }
            CloudProviderId.CUSTOM -> {
                val url = IrisCloudPreferences.customUrl(context)
                if (!IrisCloudPreferences.validCustomUrl(url)) throw CloudException(CloudFailure.SETUP)
                val id = model.ifBlank { IrisCloudPreferences.customModel(context) }.ifBlank { throw CloudException(CloudFailure.NO_MODEL) }
                counted(context, use, provider, id) { asked ->
                    client.complete(IrisCloudPreferences.customKey(context, url), OpenRouterProtocol.requestBody(id, system, history, user, denyDataCollection = false), "$url/chat/completions", asked)
                }
            }
            CloudProviderId.VENICE -> venice(context, use, model, hard, system, history, user, allowed)
            CloudProviderId.LUMO -> throw CloudException(CloudFailure.SETUP)
        }
    }

    /** Counts what [ask] sends to the model, also when no answer comes of it. [ask] hands on null when its request goes out, if that is not at once, and then the answer. */
    private inline fun counted(context: Context, use: Use, provider: CloudProviderId, model: String, sent: Boolean = true, ask: ((String?) -> Unit) -> String): String {
        // an answer may still arrive on the connection's thread while the caller is being cancelled
        val went = AtomicBoolean(sent); val body = AtomicReference<String?>()
        try { return ask { went.set(true); body.set(it) } } finally { if (went.get()) UsageMeter.request(context, use, provider, model, body.get()) }
    }

    /**
     * One Venice request through the Rust core. An E2EE model is encrypted on the phone and needs its approved runtime; any other model
     * (private or anonymized, as the catalog said when it was chosen) goes as plaintext over TLS, which the user chose in the settings.
     * Everything the user allowed is checked again before every network step; a changed switch, provider, model, key or approval ends the call.
     */
    private suspend fun venice(context: Context, use: Use, own: String, hard: Boolean, system: String, history: List<OpenRouterProtocol.Message>, user: String, agreed: () -> Boolean): String {
        val model = own.ifBlank { IrisCloudPreferences.veniceModel(context) }
        val key = IrisCloudPreferences.veniceKey(context)
        fun allowed() = key != null && LumoPreferences.isEnabled(context) && agreed() &&
            IrisCloudPreferences.veniceConsent(context) && IrisCloudPreferences.veniceUsable(context, model) && IrisCloudPreferences.veniceKey(context) == key
        if (key == null || !allowed()) throw CloudException(CloudFailure.SETUP)
        val answer = counted(context, use, CloudProviderId.VENICE, model, sent = false) { asked -> if (VeniceClient.isE2ee(model)) {
            val fingerprint = IrisCloudPreferences.veniceTrust(context, model)
            VeniceClient.complete(key, model, fingerprint, system, history, user, asked) { allowed() && IrisCloudPreferences.veniceTrust(context, model) == fingerprint }
        } else VeniceClient.completePlain(key, model, if (own.isBlank()) Thinking.forText(context, hard) else IrisCloudPreferences.researchReasoning(context, model), system, history, user, asked, ::allowed) }
        // the settings changed while the request ran: say so instead of showing an answer the user no longer wanted
        if (!allowed()) throw CloudException(CloudFailure.SETUP)
        return answer
    }
}
