package app.iris.assistant

import android.content.Context
import app.iris.core.CoreBridge
import app.iris.core.CoreReply
import app.iris.core.EntryCards
import app.iris.core.HostStep
import app.iris.log.IrisLog
import app.iris.skills.CalendarService
import app.iris.skills.OverviewService
import app.iris.skills.WeatherService
import java.time.LocalDate
import java.util.Locale
import kotlinx.coroutines.CancellationException
import org.stypox.dicio.iris.actions.ExtraKind
import org.stypox.dicio.iris.agent.PersonaDefaults
import org.stypox.dicio.iris.agent.Situation
import org.stypox.dicio.iris.chat.OverviewRequest
import org.stypox.dicio.iris.lumo.LumoPreferences
import org.stypox.dicio.iris.lumo.LumoUnavailable
import org.stypox.dicio.iris.nlu.DateSlot
import org.stypox.dicio.iris.nlu.Fallback
import org.stypox.dicio.iris.nlu.IntentKind
import org.stypox.dicio.iris.nlu.RoutedIntent
import org.stypox.dicio.iris.provider.CloudBrain
import org.stypox.dicio.iris.provider.CloudException
import org.stypox.dicio.iris.provider.CloudFailure
import org.stypox.dicio.iris.provider.IrisCloudPreferences

/**
 * "AI use" (Settings, AI assistant): the assistant AI plans a sentence in the core's contract, the core validates the whole
 * proposal and runs it, and the steps only the app can carry out run here ([hostAct]). A question back is a dialogue turn
 * (nothing is created with it); a rejected proposal changes nothing.
 */
internal class AiPlanner(
    private val context: Context,
    private val conv: Conversation,
    private val log: TurnLog,
    private val ai: OnlineAi,
    private val phone: PhoneActions,
    private val weather: WeatherService,
    private val calendar: CalendarService,
    private val overview: OverviewService,
) {
    /** The one place the planner reaches the provider; tests replace it. */
    var transport: suspend (system: String, user: String) -> String = { system, user -> CloudBrain.completeText(context, system, user) }

    private fun level() = IrisCloudPreferences.aiLevel(context)

    private fun allowed() = IrisCloudPreferences.openRouterConsent(context) && LumoPreferences.isEnabled(context)

    /**
     * The Rust core decides where a sentence goes at the chosen level (`CoreBridge.route`): a question about earlier turns
     * goes to the assistant AI as text, a long or several-task sentence is planned. Null means "the normal way": level 1,
     * no consent, a simple command, or the AI failed (then nothing is lost).
     */
    suspend fun route(input: String, text: String, lang: String, say: Say): Reply? {
        val level = level()
        if (level <= 1) return null
        if (!allowed()) return null
        return when (CoreBridge.route(context, level, text, lang)) {
            "talk" -> talkToAi(input, lang, level)
            "plan" -> planWithAi(input, lang, say, level, rounds = 0)
            else -> null
        }
    }

    /** The answer to a question the planner asked completes the sentence it was about (one more round at most). Null: not an answer. */
    suspend fun answerToQuestion(input: String, lang: String, say: Say): Reply? {
        val (asked, at, rounds) = conv.planQuestion ?: return null
        conv.planQuestion = null
        // A dismissal of any length ends the question: nothing goes to the AI and nothing else is touched.
        val dismissed = EntryCards.isDismissal(input)
        // a long sentence is a new request, not the answer to the question
        val answerLike = Fallback.wordCount(input) <= PLAN_ANSWER_WORDS
        if (dismissed) return Reply(if (lang == "de") "Okay, vergessen." else "Okay, forgotten.")
        if (conv.pending == null && answerLike && rounds < 2 && System.currentTimeMillis() - at <= PLAN_QUESTION_MS) {
            val joined = asked + (if (lang == "de") " Antwort auf die Rückfrage: " else " Answer to the question: ") + input
            return planWithAi(joined, lang, say, level(), rounds + 1)
        }
        return null
    }

    /**
     * "Smart" and "AI first": what the local side could not place is not answered with "I did not understand, for example ...": it
     * goes to the online AI, which carries it out as a plan or asks one short question back. The sparing levels keep the canned
     * local answer. Nothing is handed over unless the provider is set up and allowed (same consent as every other request).
     */
    suspend fun handOffIfLocalGaveUp(input: String, forcedLang: String?, local: Reply): Reply {
        // a canned "did not understand", or no answer at all (a sentence the network took for small talk without anything to say)
        val silent = local.text.isBlank() && local.card == null && log.skill.isBlank()
        if (!(conv.localGaveUp || silent) || conv.planQuestion != null || conv.planOnHost) return local
        val level = level()
        if (level < 3 || (local.ok && !silent) || Fallback.wordCount(input) < 2) return local
        if (!allowed()) return local
        val lang = forcedLang ?: app.iris.skills.SpokenLanguage.detect(input, Locale.getDefault().language.let { if (it == "de") "de" else "en" })
        val persona = PersonaDefaults.pack(lang)
        fun say(situation: Situation, slots: Map<String, String>): String = persona.render(situation, slots) ?: ""
        conv.localGaveUp = false
        // the local question or offer that went with the canned answer is gone: the AI's question replaces it
        val before = conv.pending; val offersBefore = conv.offers
        conv.pending = null; conv.offers = emptyList()
        val handed = planWithAi(input, lang, ::say, level, rounds = 0)
        if (handed == null) { conv.pending = before; conv.offers = offersBefore; return local }
        log.netPath = "handed over: the local side did not understand it (${log.netPath})"; log.reason = "ai_first_setting"
        return handed
    }

    /**
     * A step of a plan asked the user something itself (which contact, which app) and this turn answered it: the core goes on
     * with the rest (exactly once) after a completed step, and drops it otherwise (a no, another request, a failure).
     */
    suspend fun afterHostQuestion(reply: Reply, lang: String): Reply {
        if (conv.pending != null) { conv.planOnHost = true; return reply }   // still asking: the rest keeps waiting
        if (!conv.planResume) { CoreBridge.planDrop(); return reply }
        conv.planResume = false
        val next = CoreBridge.planContinue(context, reply.ok, lang) ?: return reply
        return drive(next, lang, level(), first = reply)
    }

    private suspend fun talkToAi(input: String, lang: String, level: Int): Reply? {
        log.netPath = "online AI (level $level)"
        val reply = ai.askProvider(input, lang)
        if (log.route == "ai_failed") { log.route = "local"; log.reason = ""; log.netPath = "net"; return null }
        log.reason = "ai_first_setting"
        return reply
    }

    /**
     * Every action is said to the engine as a sentence of its own grammar, so the existing skills do the work and report their
     * own outcomes. "Not a task" goes to the AI as a text question; a rejected proposal changes nothing.
     */
    suspend fun planWithAi(sentence: String, lang: String, say: Say, level: Int, rounds: Int): Reply? {
        val de = lang == "de"
        val system = CoreBridge.planPrompt(context, lang, sentence) ?: return null
        // What leaves the phone is the tools, the clock and this sentence with what the phone knows to be private replaced (PlannerPrivacy).
        val masked = PlannerPrivacy(context).mask(sentence)
        // The provider could not be reached (timeout, no network, a refusal): nothing was proposed, so nothing is carried out, and the
        // sentence is not read by the local interpretation either: it was handed to the planner because the local reading is not
        // trusted for it. Iris says so and asks to try again.
        val raw = try { transport(system, masked.text) } catch (e: CancellationException) { throw e } catch (e: Exception) {
            // No provider is set up (no key, no model, switched off): nothing was sent and the user has no assistant to ask, so Iris
            // works as at the first level. A provider that was set up but did not answer is the case below.
            val unconfigured = when (e) {
                is CloudException -> e.failure == CloudFailure.SETUP || e.failure == CloudFailure.NO_MODEL
                is LumoUnavailable -> e.code == "disabled"
                else -> false
            }
            if (unconfigured) return null
            IrisLog.w("Assistant", "plan transport failed: ${e.javaClass.simpleName}")
            log.route = "ai"; log.reason = "ai_first_setting"; log.netPath = "online AI (plan unreachable: ${e.javaClass.simpleName}${(e as? CloudException)?.let { " " + it.failure.code }.orEmpty()}, level $level)"
            return Reply(if (de) "Der Online-Dienst hat nicht geantwortet. Ich habe nichts geändert. Sag es bitte gleich noch einmal." else "The online service did not answer. I changed nothing. Please say it again in a moment.", ok = false)
        }
        val outcome = CoreBridge.planValidate(context, raw, lang) ?: return null
        return when (outcome.optString("kind")) {
            "not_action" -> talkToAi(masked.text, lang, level)?.let { r -> r.copy(text = masked.restore(r.text), spoken = r.spoken?.let { masked.restore(it) }) }
            "ask" -> {
                conv.planQuestion = Triple(sentence, System.currentTimeMillis(), rounds)
                log.route = "ai"; log.reason = "ai_first_setting"; log.netPath = "online AI (plan asks for ${outcome.optString("slot")}, level $level)"
                Reply(outcome.getString("question"))
            }
            "actions" -> {
                val first = CoreBridge.planRun(context, masked.restore(outcome.getJSONArray("actions")), lang)
                    ?: return Reply(if (de) "Ich konnte den Plan nicht ausführen. Ich habe nichts geändert." else "I could not carry out the plan. I changed nothing.", ok = false)
                drive(first, lang, level)
            }
            // Rejected: nothing is carried out, and the sentence does not fall back to the local reading that was the reason for planning.
            else -> {
                IrisLog.d("Assistant", "plan rejected: ${outcome.optString("reason")}")
                log.route = "ai"; log.reason = "ai_first_setting"; log.netPath = "online AI (plan rejected: ${outcome.optString("reason")}, level $level)"
                Reply(if (de) "Das konnte ich nicht sicher verstehen. Sag es bitte noch einmal anders." else "I could not be sure what you meant. Please say it another way.", ok = false)
            }
        }
    }

    /**
     * Follows a plan the core is running. The core runs its own actions with their checked values; a step only the app can carry
     * out comes back in `host`, runs here with the typed values ([hostAct]) and is reported back, so the core goes on exactly once.
     * A question (the core's or the app's) ends the run there: the rest waits in the core and goes on after a completed answer.
     * A step that did not work ends the plan; what was done is reported and the rest is counted as not carried out.
     */
    suspend fun drive(start: CoreReply, lang: String, level: Int, first: Reply? = null): Reply {
        val de = lang == "de"
        val texts = mutableListOf<String>(); var ok = true; var card: ChatCard? = null
        first?.let { texts += it.text; ok = it.ok; card = it.card }
        var step = start
        while (true) {
            if (step.text.isNotBlank()) texts += step.text
            ok = ok && step.ok
            step.entries.takeIf { it.isNotEmpty() }?.let { card = EntryCards.card(context, it, de, step.cardTitle) }
            val host = step.host ?: break
            conv.planResume = false
            val done = try { hostAct(host, lang) } catch (e: CancellationException) { throw e } catch (e: Exception) {
                IrisLog.w("Assistant", "planned step ${host.action} failed: ${e.javaClass.simpleName}")
                Reply(if (de) "Einen Schritt konnte ich nicht ausführen." else "I could not carry out one step.", ok = false)
            }
            if (done.text.isNotBlank()) texts += done.text
            done.card?.let { card = it }
            ok = ok && done.ok
            if (conv.pending != null) {
                // the step asked the user something itself: the rest waits in the core until that is answered
                CoreBridge.planWait(); conv.planOnHost = true; conv.planResume = false
                break
            }
            step = CoreBridge.planContinue(context, done.ok, lang) ?: break
        }
        log.skill = "core"; log.route = "ai"; log.reason = "ai_first_setting"; log.netPath = "online AI (plan, level $level)"
        return Reply(texts.joinToString("\n"), ok = ok, card = card, spoken = texts.joinToString(" "))
    }

    /**
     * A step only this app can carry out, with the values the core checked. Each goes to the code a spoken request would reach, with
     * its permission checks and questions (which contact, which app), so what the user allowed or must confirm still applies.
     */
    private suspend fun hostAct(call: HostStep, lang: String): Reply {
        val de = lang == "de"
        val locale = if (de) Locale.GERMAN else Locale.ENGLISH
        val a = call.args
        suspend fun media(what: String) = phone.extraReply(ExtraKind.MEDIA, what, locale)
        return when (call.action) {
            "flashlight.set" -> { log.skill = "flashlight"; phone.flashlightReply(a.getBoolean("on"), lang, locale) }
            "music.control" -> when (a.getString("action")) {
                "pause" -> media("pause")
                "next" -> media("next")
                "previous" -> media("previous")
                else -> a.optString("query").takeIf { it.isNotBlank() }?.let { q -> phone.extraReply(ExtraKind.MUSIC, q, locale) } ?: media("play")
            }
            "app.open" -> { log.skill = "open_app"; phone.openApp(a.getString("app"), de) }
            "navigation.start" -> { log.skill = "navigation"; phone.navigateReply(a.getString("place"), de) }
            "call.start" -> { log.skill = "call"; phone.callRequest(a.getString("contact"), de) }
            "weather.show" -> {
                log.skill = "weather"
                val day = a.optString("date").takeIf { it.isNotBlank() }?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: LocalDate.now()
                val intent = RoutedIntent(IntentKind.WEATHER, DateSlot(day), a.optString("place").takeIf { it.isNotBlank() })
                val card = weather.card(intent, locale)
                if (card != null) { val said = weather.spoken(card, !de); Reply(said, card = card, spoken = said, quiet = true) } else Reply(weather.answer(intent, locale), ok = false)
            }
            "calendar.show" -> {
                log.skill = "calendar"
                val day = a.optString("date").takeIf { it.isNotBlank() }?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: LocalDate.now()
                val intent = RoutedIntent(IntentKind.CALENDAR_QUERY, DateSlot(day, days = a.optInt("days", 1).coerceIn(1, 14)))
                when (val r = calendar.agenda(intent, locale)) {
                    is CalendarService.Result.Text -> Reply(r.text)
                    is CalendarService.Result.Agenda -> Reply(r.text, card = r.card, spoken = r.text, quiet = true)
                    is CalendarService.Result.NeedsPermission -> Reply(r.text, ok = false)
                }
            }
            "day.overview" -> { log.skill = "overview"; val said = overview.speak(OverviewRequest(a.optBoolean("tomorrow")), locale); Reply(said, spoken = said) }
            "battery.show" -> phone.extraReply(ExtraKind.BATTERY, "", locale)
            "calculator.compute" -> phone.extraReply(ExtraKind.CALCULATE, a.getString("expression"), locale)
            "joke.tell" -> { log.skill = "joke"; PersonaDefaults.pack(lang).render(Situation.SMALLTALK_JOKE, emptyMap())?.let { Reply(it) } ?: Reply("", ok = false) }
            else -> Reply(if (de) "Diesen Schritt kenne ich nicht." else "I do not know that step.", ok = false)
        }
    }

    private companion object {
        const val PLAN_QUESTION_MS = 5 * 60_000L
        const val PLAN_ANSWER_WORDS = 8
    }
}
