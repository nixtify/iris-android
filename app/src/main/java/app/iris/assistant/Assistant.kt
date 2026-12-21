package app.iris.assistant

import android.content.Context
import android.os.SystemClock
import app.iris.brain.BrainRuntime
import app.iris.core.CoreBridge
import app.iris.core.EntryCards
import app.iris.log.IrisLog
import app.iris.skills.CalendarService
import app.iris.skills.ContactsService
import app.iris.skills.DeviceService
import app.iris.skills.FavoritesService
import app.iris.skills.Glance
import app.iris.skills.OverviewService
import app.iris.skills.Polite
import app.iris.skills.SpokenLanguage
import app.iris.skills.SystemService
import app.iris.skills.TrackerService
import app.iris.skills.UntisService
import app.iris.skills.WeatherService
import com.anisync.android.data.AppSettings
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import org.stypox.dicio.iris.agent.PersonaDefaults
import org.stypox.dicio.iris.agent.Situation
import org.stypox.dicio.iris.classic.AlarmActions
import org.stypox.dicio.iris.lumo.LumoPreferences
import org.stypox.dicio.iris.memory.ConversationLog
import org.stypox.dicio.iris.memory.ConversationLogFormat
import org.stypox.dicio.iris.memory.SharedTurns
import org.stypox.dicio.iris.memory.TurnRoute
import org.stypox.dicio.iris.nlu.Fallback
import org.stypox.dicio.iris.provider.IrisCloudPreferences

/**
 * The assistant: turns one line of text into one reply. Small talk, time and date, alarms and timers are
 * answered on the phone; everything else goes to the AI provider the user set up, if any. Nothing here
 * claims an action happened unless Android reported it, and nothing is sent anywhere unless the user
 * enabled a provider.
 *
 * This class holds the order in which a line is tried (the Rust core, the AI-use level, favorites, the network) and the
 * bookkeeping around a turn (log, shared memory). The answers themselves come from the parts it wires together:
 * [BrainTurn] for the network's decision, [FrameRunner] for the function it names, [OpenQuestions] for answers to Iris's
 * own questions, [AiPlanner] and [OnlineAi] for the online AI. They share one [Conversation] and one [TurnLog].
 */
@Singleton
class Assistant @Inject constructor(
    @ApplicationContext private val context: Context,
    appSettings: AppSettings = AppSettings(context),
) {
    private val alarms = AlarmActions(context)
    private val weather = WeatherService(context)
    private val calendar = CalendarService(context)
    private val device = DeviceService(context)
    private val system = SystemService(context)
    private val favoritesService = FavoritesService(context)
    private val overview = OverviewService(context, alarms, weather)
    val contacts = ContactsService(context)
    /** A card shown while a long task runs (listening to a song). */
    val progress = MutableStateFlow<ChatCard?>(null)
    /** What is happening right now, in the user's words ("Lumo wird befragt …"); null when nothing worth naming. */
    val status = MutableStateFlow<String?>(null)
    /** Short lines said out loud while a task starts ("Ich höre zu."), before the final answer exists. */
    val announce = MutableSharedFlow<String>(extraBufferCapacity = 8)

    private val log = TurnLog(context)
    private val conv = Conversation(appSettings)
    private val ai = OnlineAi(context, log, status)
    private val phone = PhoneActions(context, conv, log, announce, favoritesService, device, system, contacts)
    private val lookups = OnlineLookups(context, conv)
    private val favorites = FavoriteAnswers(favoritesService, conv, log)
    private val calendarAnswers = CalendarAnswers(calendar, conv)
    private val intents = IntentAnswers(context, alarms, weather, calendar, calendarAnswers, conv, log)
    private val school = SchoolAnswers(UntisService(context), conv, log)
    private val anime = AnimeAnswers(TrackerService(context), conv, log)
    /** The online AI tidies up reminders, tasks, notes and lists (titles, lists); the core checks every proposal. */
    private val organizing = OrganizeAnswers(context, EntryOrganizer(context), conv, log, ai)
    private val frames = FrameRunner(context, conv, log, status, ai, phone, lookups, intents, school, anime, calendarAnswers, calendar, weather, overview, device, system)
    private val planner = AiPlanner(context, conv, log, ai, phone, weather, calendar, overview)
    private val questions = OpenQuestions(context, conv, log, intents, frames, calendarAnswers, anime, phone, lookups, favorites, organizing, rerun = { respondInternal(it) })
    private val brain = BrainTurn(context, conv, log, ai, planner, frames, questions, ShownAnswers(conv, log))

    suspend fun glance(): Glance = overview.glance(Locale.getDefault().let { if (it.language == "de") Locale.GERMAN else Locale.ENGLISH })

    /** True while Iris has asked something back and waits for the answer (so voice mode can reopen the microphone). */
    val awaitingAnswer: Boolean get() = conv.awaitingAnswer

    /** The one place the planner reaches the provider; tests replace it. */
    internal var planTransport: suspend (system: String, user: String) -> String
        get() = planner.transport
        set(value) { planner.transport = value }

    /** The answer to one line, also noted in the short shared memory and (only if the user turned it on) the on-device log. */
    suspend fun respond(input: String): Reply = respondTurn(input, null)

    /** A tap selects an exact, still-current offer; it is not transcribed or classified again. */
    suspend fun chooseSuggestion(token: String): Reply = respondTurn("", token)
    fun dismissSuggestions() { conv.offers = emptyList() }

    /** The user dismissed whatever Iris was waiting for (a swipe, the end of the voice conversation): all open questions go, and nothing else. */
    fun cancelOpenQuestion() = conv.cancelOpenQuestion()

    /** What answered the last line (for tests and diagnostics): route, skill and the network's view. */
    fun lastLogNote(): String = log.note()

    /** Loads the network ahead of the first sentence (the overlay and chat call this when they open). */
    fun warmUpNlu() { BrainRuntime.warmUp(context) }

    fun launch(pkg: String?, url: String?): Boolean = phone.launch(pkg, url)

    private suspend fun respondTurn(input: String, pickedToken: String?): Reply {
        status.value = null
        log.reset()
        val inDialog = awaitingAnswer
        val answered = try {
            if (pickedToken != null) {
                val chosen = conv.offers.firstOrNull { it.token == pickedToken }
                if (chosen == null || SystemClock.elapsedRealtime() - conv.offeredAt > 120_000L || !conv.cloudsEnabled()) {
                    conv.offers = emptyList()
                    Reply("", ok = false, quiet = true, spoken = "")
                } else { conv.selectedOffer = chosen; respondInternal(chosen.text) }
            } else respondInternal(input)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            // Never leave the chat empty: say what failed (the class, not the content) and keep it in the log for debugging.
            IrisLog.w("Assistant", "skill crashed: ${e.javaClass.name}: ${e.message?.take(120)}")
            log.route = "error"; log.reason = e.javaClass.simpleName.take(24)
            val de = Locale.getDefault().language == "de"
            Reply(if (de) "Dabei ist etwas schiefgegangen (${e.javaClass.simpleName}). Versuch es bitte noch einmal." else "Something went wrong there (${e.javaClass.simpleName}). Please try again.", ok = false)
        } finally {
            progress.value = null
        }
        // Never an empty bubble without anything else to show (offers to tap are shown instead of text).
        val reply = if (answered.text.isBlank() && answered.suggestions.isEmpty() && answered.card == null)
            answered.copy(text = conv.notUnderstood(if (Locale.getDefault().language == "de") "de" else "en").text, ok = false, quiet = false, spoken = null) else answered
        // "Sag das nochmal" repeats this answer, whoever gave it; the core forgets its own last answer when someone else spoke
        conv.dialog.said(reply.spoken ?: reply.text)
        if (log.skill != "core") CoreBridge.answeredElsewhere()
        if (log.skill.isNotBlank()) conv.lastTopic.remember(log.skill)
        val lang = Locale.getDefault().language
        // Personal answers (school, places, calendar, ...) reach neither the on-device log nor the online AI's recent-turns context.
        val netInfo = log.netNote()
        val loggedInput = Privacy.question(log.skill, input, inDialog, log.places)
        val loggedReply = Privacy.answer(log.skill, reply.text, inDialog)
        SharedTurns.add(if (log.route == "ai") TurnRoute.CLOUD else TurnRoute.LOCAL, loggedInput, loggedReply)
        ConversationLog.append(context, ConversationLogFormat.entry(System.currentTimeMillis(), lang, log.route, log.reason.trim(), log.skill, loggedInput, loggedReply, netInfo))
        // Which way the turn went and why, for a shared log: no question, no answer.
        IrisLog.d("Assistant", "turn route=${log.route} reason=${log.reason.trim()} skill=${log.skill} path=${log.netPath} plan=${log.netPlan} ai_on=${LumoPreferences.isEnabled(context)}" +
            " sending_allowed=${IrisCloudPreferences.openRouterConsent(context)} provider=${IrisCloudPreferences.provider(context)}" +
            " research=${IrisCloudPreferences.researchProvider(context)}")
        return reply
    }

    /**
     * One sentence, with the plan that may be waiting on the app: when a step of a plan asked the user something itself (which
     * contact, which app), the answer is handled as always and then reported to the core, which decides whether the rest of the
     * plan goes on (exactly once) or is dropped (anything but a completed step: a no, another request, a failure).
     */
    private suspend fun respondInternal(input: String, forcedLang: String? = null): Reply {
        val waiting = conv.planOnHost
        conv.planOnHost = false; conv.planResume = false; conv.localGaveUp = false
        val reply = respondInner(input, forcedLang)
        if (!waiting) return planner.handOffIfLocalGaveUp(input, forcedLang, reply)
        return planner.afterHostQuestion(reply, forcedLang ?: languageOf(input))
    }

    /** The phone may be set to English while you speak German: each sentence is judged by its words. */
    private fun languageOf(input: String): String = SpokenLanguage.detect(input, Locale.getDefault().language.let { if (it == "de") "de" else "en" })

    private suspend fun respondInner(input: String, forcedLang: String? = null): Reply {
        val text = Polite.clean(input)
        val lang = forcedLang ?: languageOf(input)
        val locale = if (lang == "de") Locale.GERMAN else Locale.ENGLISH
        val persona = PersonaDefaults.pack(lang)
        fun say(situation: Situation, slots: Map<String, String>): String = persona.render(situation, slots) ?: ""

        // "Ordne meine Erinnerungen / Aufgaben / Listen": the online AI proposes, Iris shows it and changes nothing before a yes.
        if (conv.pending == null && organizing.enabled()) uniffi.iris_ffi.organizeRequest(text)?.let { what -> return organizing.organizeAll(what, text, lang) }

        // The answer to a question the planner asked completes the sentence it was about (one more round at most).
        planner.answerToQuestion(input, lang, ::say)?.let { return it }
        // AI use (Settings, AI assistant): the core decides where this sentence goes at the chosen level.
        if (conv.pending == null) planner.route(input, text, lang, ::say)?.let { return it }

        // The Rust core answers first: timers, reminders, lists, notes, alarms, the clock, undo and its own questions.
        // What it does not claim goes to the services below (weather, calendar, school, calls, the online AI, ...).
        if (conv.pending == null) {
            val before = if (organizing.enabled()) organizing.knownIds() else null
            val askedAt = System.currentTimeMillis()
            CoreBridge.ask(context, input, lang)?.let { r ->
                log.skill = "core"; log.netPath = "rust core ${r.skill}/${r.intent}"
                // the answer confirmed a step of a plan and the plan reached a step of the app: run it, and the rest
                if (r.host != null) return planner.drive(r, lang, IrisCloudPreferences.aiLevel(context))
                val reply = Reply(r.text, ok = r.ok, card = r.entries.takeIf { it.isNotEmpty() }?.let { EntryCards.card(context, it, lang == "de", r.cardTitle) })
                if (before != null && r.ok && r.skill in setOf("reminder", "lists", "notes")) return organizing.organizeNew(reply, before, askedAt, input, lang)
                return reply
            }
        }
        // Backing out works everywhere: whatever the network was waiting for is dropped (a question of the lists has its own, gentler ending).
        if (conv.pending != null && Fallback.wordCount(input) <= 4 && EntryCards.isCancelWord(input)) {
            conv.pending = null; conv.offers = emptyList()
            return Reply(if (lang == "de") "Abgebrochen." else "Cancelled.")
        }
        // Only the explicit tap callback can pick an offer; ordinary text never impersonates a UI selection.
        val picked = conv.selectedOffer
        conv.selectedOffer = null
        conv.offers = emptyList()
        if (picked != null) {
            conv.pending = null
            log.netPath = "picked reading"; log.netPlan = "Run ${picked.label}"
            val frame = Clarifier.frame(picked)
            return frames.runStep(frame, picked.text, lang, locale, ::say) ?: Reply(conv.fallbackMessage(Fallback.Plan.Unknown, lang == "de", false), ok = false)
        }

        // The user's own phrases (favorites) are exact data, not language: they run before the network decides.
        favorites.answer(text, ::say)?.let { return it }

        return brain.turn(text, lang, locale, ::say, originalInput = input.trim())
    }
}
