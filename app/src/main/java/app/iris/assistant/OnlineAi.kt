package app.iris.assistant

import android.content.Context
import app.iris.agent.AgentSettings
import app.iris.agent.AiConsent
import app.iris.agent.NoModel
import app.iris.log.IrisLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import org.stypox.dicio.iris.lumo.LumoClaims
import org.stypox.dicio.iris.lumo.LumoPreferences
import org.stypox.dicio.iris.lumo.LumoReply
import org.stypox.dicio.iris.lumo.LumoSlot
import org.stypox.dicio.iris.lumo.LumoUnavailable
import org.stypox.dicio.iris.memory.MemoryContext
import org.stypox.dicio.iris.memory.MemoryStore
import org.stypox.dicio.iris.memory.SharedTurns
import org.stypox.dicio.iris.provider.CloudBrain
import org.stypox.dicio.iris.provider.CloudException
import org.stypox.dicio.iris.provider.CloudFailure
import org.stypox.dicio.iris.provider.CloudProviderId
import org.stypox.dicio.iris.provider.IrisCloudPreferences

/**
 * Questions answered by the online AI the user set up: the assistant AI for conversation and knowledge, the research AI for
 * questions worth a strong model. Nothing leaves the phone without the user's consent, and a failure is said plainly with
 * where to fix it instead of a made-up answer.
 */
internal class OnlineAi(
    private val context: Context,
    private val log: TurnLog,
    private val status: MutableStateFlow<String?>,
    private val agent: AgentAnswers,
) {
    /** The chosen model holds conversations but cannot act (Lumo, end-to-end encrypted ones), so every request reaches the phone's assistant first. */
    private val talksOnly: Boolean get() = AgentSettings.noModel(context)?.talksOnly == true

    // Where the phone's assistant asks the online AI by itself. A model that can act had its chance at the request before; one that only
    // talks is asked for what its switches in the settings say.
    val takesKnowledge: Boolean get() = !talksOnly || IrisCloudPreferences.knowledgeToAi(context)
    val takesFollowUps: Boolean get() = talksOnly && IrisCloudPreferences.followUpsToAi(context)
    val takesConversations: Boolean get() = talksOnly && IrisCloudPreferences.conversationsToAi(context)

    private var lastAiAt = 0L

    /** The question last answered by the research AI, for a follow-up such as "und der 18.?". */
    var lastResearch: String? = null
        private set

    /** The online AI answered within the last few minutes: a vague next sentence may be a follow-up to it. */
    fun answeredRecently(): Boolean = System.currentTimeMillis() - lastAiAt < FOLLOW_UP_MS

    suspend fun askProvider(text: String, lang: String, research: Boolean = false): Reply {
        val de = lang == "de"
        log.route = "ai"; log.reason = "no_local_match"
        // One consent covers whichever provider is chosen: nothing leaves the phone without it.
        if (!AiConsent.given(context) || !LumoPreferences.isEnabled(context)) {
            log.route = "ai_failed"; log.reason = "ai_off"
            return Reply(notConfigured(de, Unready.OFF), ok = false)
        }
        // A knowledge question with a research AI set up: the strong model answers, the assistant AI only gets a note.
        if (research && CloudBrain.researchEnabled(context)) return askResearch(text, lang)
        when (AgentSettings.noModel(context)) {
            null -> return agent.handOver(text, lang)
            NoModel.SETUP -> { log.route = "ai_failed"; log.reason = "ai_setup"; return Reply(notConfigured(de, Unready.SETUP), ok = false) }
            else -> Unit
        }
        lastResearch = null
        return try {
            // Lumo can search the web when its connection offers it; a web request asks for that, and falls back to its own knowledge.
            val wantsWeb = WEB_REQUEST.containsMatchIn(text) || LumoClaims.needsCurrentInfo(text)
            suspend fun ask(web: Boolean) = CloudBrain.plan(context, text, lang, emptyList(), SharedTurns.withReceipt(null), persona = "", currentInfo = web, knowledge = true, factual = research || wantsWeb)
            val who = providerName()
            status.value = if (wantsWeb) (if (de) "$who sucht im Web …" else "$who is searching the web …") else (if (de) "Anfrage wird an $who gesendet …" else "Sending the question to $who …")
            val answer = if (wantsWeb) try { ask(true) } catch (e: LumoUnavailable) { if (e.message == "no_search") ask(false) else throw e } else ask(false)
            when (val r = answer) {
                is LumoReply.Text -> {
                    CloudBrain.remember(text, r.text); lastAiAt = System.currentTimeMillis()
                    // memory changes the model proposed: checked in the core, visible on the Memory screen
                    // never from a web search: a page must not be able to write into the user's memory
                    val learned = if (r.memory.isNotBlank() && !wantsWeb && MemoryContext.learning()) MemoryStore.apply(context, r.memory) else emptyList()
                    val note = learned.filterNot { it.startsWith("−") }.takeIf { it.isNotEmpty() }?.let { if (de) " (Gemerkt: ${it.joinToString("; ")})" else " (Remembered: ${it.joinToString("; ")})" }.orEmpty()
                    Reply(r.text + note, spoken = r.text)
                }
                is LumoReply.Ask -> Reply(when (r.slot) {
                    LumoSlot.TIME -> if (de) "Um wie viel Uhr?" else "At what time?"
                    LumoSlot.DATE -> if (de) "Für welchen Tag?" else "For which day?"
                    LumoSlot.DURATION -> if (de) "Wie lange?" else "For how long?"
                    LumoSlot.PLACE -> if (de) "Für welchen Ort?" else "For which place?"
                    LumoSlot.TITLE -> if (de) "Wie soll es heißen?" else "What should it be called?"
                    else -> if (de) "Dazu fehlt mir noch eine Angabe." else "I need one more detail for that."
                })
                is LumoReply.Tool -> Reply(
                    if (de) "Das kann ich noch nicht ausführen." else "I cannot do that yet.", ok = false,
                )
            }
        } catch (e: LumoUnavailable) {
            log.route = "ai_failed"
            IrisLog.d("Assistant", "provider unavailable: ${e.message}")
            Reply(notConfigured(de, when (e.code) { "disabled" -> Unready.OFF; "login" -> Unready.LOGIN; "limit" -> Unready.LIMIT; else -> Unready.UNREACHABLE }), ok = false)
        } catch (e: CloudException) {
            log.route = "ai_failed"
            IrisLog.w("Assistant", "provider failure: ${e.failure}")
            Reply(
                when (e.failure) {
                    CloudFailure.SETUP, CloudFailure.NO_MODEL -> notConfigured(de, Unready.SETUP)
                    CloudFailure.SECURITY -> if (de) "Die Sicherheitsprüfung für Venice AI ist fehlgeschlagen. Bitte prüfe die KI-Einstellungen." else "The Venice AI security check failed. Please check the AI settings."
                    else -> if (de) "${providerName()} hat nicht geantwortet. Versuche es später noch einmal."
                    else "${providerName()} did not answer. Try again later."
                },
                ok = false,
            )
        } catch (e: Exception) {
            IrisLog.w("Assistant", "provider error: ${e.javaClass.simpleName}")
            Reply(if (de) "${providerName()} hat geantwortet, aber ich konnte die Antwort nicht lesen. Frag bitte noch einmal." else "${providerName()} answered, but I could not read the answer. Please ask again.", ok = false)
        }
    }

    /**
     * The research AI answers in a few sentences; nothing else is sent (no app rules, no memory). If it fails, Iris says so
     * honestly and does not hand the question to the weaker assistant model instead.
     */
    suspend fun askResearch(text: String, lang: String, previous: String? = null): Reply {
        val de = lang == "de"
        log.route = "ai"; log.reason = "ai_research"; log.netPath = "research AI"
        val who = researchName()
        val question = if (previous == null) text else if (de) "$text (Bezug auf die vorige Frage: „$previous“)" else "$text (referring to the previous question: \"$previous\")"
        status.value = if (de) "$who recherchiert …" else "$who is researching …"
        return try {
            val answer = CloudBrain.research(context, question, lang)
            if (IrisCloudPreferences.provider(context) != CloudProviderId.LUMO) CloudBrain.noteResearch(question, de)
            lastAiAt = System.currentTimeMillis(); lastResearch = question.take(300)
            Reply(answer)
        } catch (e: CancellationException) { throw e
        } catch (e: Exception) {
            log.route = "ai_failed"; lastResearch = null
            IrisLog.w("Assistant", "research failure: ${(e as? CloudException)?.failure ?: (e as? LumoUnavailable)?.code ?: e.javaClass.simpleName}")
            val setup = (e as? CloudException)?.failure in setOf(CloudFailure.SETUP, CloudFailure.NO_MODEL) || (e as? LumoUnavailable)?.code in setOf("disabled", "login", "connect")
            Reply(when {
                setup && de -> "Die Recherche-KI ($who) ist nicht fertig eingerichtet. Prüfe die KI-Einstellungen, Abschnitt Recherche-KI."
                setup -> "The research AI ($who) is not fully set up. Check the AI settings, section research AI."
                (e as? LumoUnavailable)?.code == "limit" -> if (de) "$who hat sein Tageslimit erreicht. Ich frage dafür kein schwächeres Modell." else "$who has reached its daily limit. I will not ask a weaker model instead."
                de -> "$who hat gerade nicht geantwortet. Ich frage dafür kein schwächeres Modell; versuch es gleich noch einmal."
                else -> "$who did not answer just now. I will not ask a weaker model instead; try again in a moment."
            }, ok = false)
        }
    }

    fun providerName(): String = when (IrisCloudPreferences.provider(context)) {
        CloudProviderId.LUMO -> "Lumo"
        CloudProviderId.OPENROUTER -> "OpenRouter"
        CloudProviderId.CUSTOM -> "dein KI-Server"
        CloudProviderId.VENICE -> "Venice AI"
    }

    private fun researchName(): String = when (IrisCloudPreferences.researchProvider(context)) {
        CloudProviderId.LUMO -> "Lumo"
        CloudProviderId.OPENROUTER -> "OpenRouter"
        CloudProviderId.CUSTOM -> "dein KI-Server"
        CloudProviderId.VENICE -> "Venice AI"
        null -> providerName()
    }

    private enum class Unready { OFF, SETUP, LOGIN, LIMIT, UNREACHABLE }

    /**
     * Why the online AI could not answer, said plainly with where to fix it. Never a made-up "I don't know": that would
     * pass off a missing setting as Iris's own answer.
     */
    private fun notConfigured(de: Boolean, why: Unready): String {
        val who = providerName()
        return when (why) {
            Unready.OFF -> if (de) "Das kann ich nur mit der Online-KI beantworten, und die ist aus. Einschalten kannst du sie unter Einstellungen, KI-Assistent."
                else "I can only answer that with the online AI, and it is off. You can turn it on in Settings, AI assistant."
            Unready.SETUP -> if (de) "$who ist noch nicht fertig eingerichtet, es fehlt ein Schlüssel, ein Modell oder eine Freigabe. Schau unter Einstellungen, KI-Assistent."
                else "$who is not fully set up yet: a key, a model or an approval is missing. See Settings, AI assistant."
            Unready.LOGIN -> if (de) "Lumo ist nicht verbunden. Melde dich unter Einstellungen, KI-Assistent, Lumo-Verbindung an."
                else "Lumo is not connected. Sign in under Settings, AI assistant, Lumo connection."
            Unready.LIMIT -> if (de) "$who hat sein Tageslimit erreicht. Morgen geht es wieder, oder du wählst einen anderen Anbieter."
                else "$who has reached its daily limit. It works again tomorrow, or choose another provider."
            Unready.UNREACHABLE -> if (de) "$who antwortet gerade nicht. Versuch es gleich noch einmal."
                else "$who is not answering right now. Try again in a moment."
        }
    }

    companion object {
        /** An explicit request to look something up on the web. */
        val WEB_REQUEST = Regex("(?iu)\\b(such\\w*|googl\\w*|recherch\\w*|find\\w* heraus|im (?:internet|web|netz)|online|nachschlag\\w*|search|look up|google|find out)\\b")
        private const val FOLLOW_UP_MS = 5 * 60 * 1000L
    }
}
