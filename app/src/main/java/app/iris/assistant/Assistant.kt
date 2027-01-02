package app.iris.assistant

import android.content.Context
import android.os.SystemClock
import app.iris.history.KeptHistory
import app.iris.agent.AgentText
import app.iris.agent.AiConsent
import app.iris.brain.BrainRuntime
import app.iris.core.CoreBridge
import app.iris.core.EntryCards
import app.iris.core.wellFormed
import app.iris.log.IrisLog
import app.iris.skills.CalendarService
import app.iris.skills.ContactsService
import app.iris.skills.DeviceService
import app.iris.skills.FavoritesService
import app.iris.skills.Glance
import app.iris.skills.Polite
import app.iris.skills.SpokenLanguage
import app.iris.skills.TrackerService
import app.iris.skills.UntisService
import app.iris.skills.WeatherService
import com.anisync.android.data.AppSettings
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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
import uniffi.iris_ffi.Interjection

/**
 * The assistant: turns one line of text into one reply. The core's agent decides who answers, the language model the user set up or
 * the phone itself. Nothing here claims an action happened unless Android reported it, and nothing is sent anywhere unless the user
 * enabled a provider.
 *
 * This class holds the order in which a line is tried (the agent, then on the phone the Rust core, favorites, the network) and the
 * bookkeeping around a turn (log, shared memory). The answers themselves come from the parts it wires together:
 * [AgentAnswers] for the model, [BrainTurn] for the network's decision, [FrameRunner] for the function it names, [OpenQuestions] for answers to Iris's
 * own questions, [OnlineAi] for the online AI. They share one [Conversation] and one [TurnLog].
 */
@Singleton
class Assistant internal constructor(
    private val context: Context,
    appSettings: AppSettings,
    untis: UntisService,
) {
    @Inject constructor(@ApplicationContext context: Context, appSettings: AppSettings = AppSettings(context)) : this(context, appSettings, UntisService(context))

    private val alarms = AlarmActions(context)
    private val weather = WeatherService(context)
    private val device = DeviceService(context)
    private val favoritesService = FavoritesService(context)
    val contacts = ContactsService(context)
    /** The card of an app that is about to cover the conversation, shown before the answer is there. */
    val progress = MutableStateFlow<ChatCard?>(null)
    /** What Iris is working on, in a word ("Homework", [Steps]); null while the app does not know. */
    val status = MutableStateFlow<String?>(null)
    /** Short lines said out loud while a task starts ("Ich höre zu."), before the final answer exists. */
    val announce = MutableSharedFlow<String>(extraBufferCapacity = 8)

    private val log = TurnLog(context)
    private val conv = Conversation(appSettings)
    private val answers = DeviceAnswers(context, conv, log, announce)
    private val own = OwnActions(context)
    private val phone = PhoneActions(context, conv, contacts, own)
    private val lookups = OnlineLookups(context, conv)
    private val agent = AgentAnswers(context, conv, log, lookups, status, progress)
    private val ai = OnlineAi(context, log, status, agent)
    private val favorites = FavoriteAnswers(favoritesService, conv, log, own)
    private val calendarAnswers = CalendarAnswers(CalendarService(context), conv, own)
    private val day = DayAnswers(context, conv)
    private val intents = IntentAnswers(context, alarms, weather, day, calendarAnswers, conv, log, own)
    private val school = SchoolAnswers(untis, conv, log)
    private val anime = AnimeAnswers(TrackerService(context), conv, log, own)
    /** The online AI tidies up reminders, tasks, notes and lists (titles, lists); the core checks every proposal. */
    private val organizing = OrganizeAnswers(context, EntryOrganizer(context), conv, log, ai)
    private val frames = FrameRunner(context, conv, log, status, ai, phone, answers, lookups, intents, school, anime, day, weather, device, own)
    private val questions = OpenQuestions(context, conv, log, intents, frames, calendarAnswers, anime, phone, answers, lookups, favorites, organizing, rerun = { respondInternal(it) })
    private val brain = BrainTurn(context, conv, log, ai, frames, questions, ShownAnswers(conv, log))

    /** True while Iris has asked something back and waits for the answer (so voice mode can reopen the microphone). */
    val awaitingAnswer: Boolean get() = conv.awaitingAnswer || agent.asked() != null
    /** Whether the microphone opens again by itself after what Iris said: she asked something, if only in passing. */
    val listensOn: Boolean get() = awaitingAnswer || expectsReply
    @Volatile private var expectsReply = false

    /**
     * The answer to one line, also noted in the short shared memory and (only if the user turned it on) the on-device log. The chat and
     * the assistant window share this one assistant; [window] tells them apart (any object of the window's own). While the model writes
     * the answer, it grows in [text], which belongs to this line alone; the reply is what counts in the end.
     */
    suspend fun respond(input: String, window: Any? = null, text: AgentText = AgentText(), onKept: (KeptHistory.Kept) -> Unit = {}): Reply =
        respondTurn(input, null, window, text, onKept)

    /** A tap selects an exact, still-current offer; it is not transcribed or classified again. */
    suspend fun chooseSuggestion(token: String, window: Any? = null, text: AgentText = AgentText(), onKept: (KeptHistory.Kept) -> Unit = {}): Reply =
        respondTurn("", token, window, text, onKept)
    fun dismissSuggestions() { conv.offers = emptyList() }

    /**
     * The user dismissed whatever Iris was waiting for in [window] (a swipe, the end of the voice conversation): all open questions go,
     * and nothing else. A question asked in the other window stays, because it can still be read and answered there.
     */
    fun cancelOpenQuestion(window: Any? = null) {
        agent.cancelIn(window)
        if (conv.window !== window) return
        conv.cancelOpenQuestion()
    }

    /** What the model asked and the windows show, each with the window it belongs to. */
    internal val openQuestions: StateFlow<List<AgentQuestions.Asked>> = agent.shown

    /** Asks the core again which questions are still open, after the app was away. Returns at once. */
    fun lookAgain() = agent.lookAgain()

    /** Iris begins a text: what she carried out or closed before it is no question any more. Returns at once. */
    fun dropClosed() = agent.dropClosed()

    /**
     * The user says [words] while Iris works on the line whose answer grows in [text]: they still count in it. [Interjection.REFUSED] when
     * the model has just finished, and null when it does not work on that line: then they are a request of their own.
     */
    internal suspend fun interject(text: AgentText, words: String, stops: () -> Unit): Interjection? = agent.interject(text, words, stops)

    /**
     * The user stops the work on the line whose answer grows in [text]. Its reply comes as soon as the action that runs is done, and says
     * how far Iris got. False: the model does not have the line, so whoever waits for it is cancelled.
     */
    internal suspend fun stop(text: AgentText): Boolean = agent.stop(text)

    /** Whether the model works on the line whose answer grows in [text], or is about to. Otherwise the phone does by itself. */
    internal fun isWithModel(text: AgentText): Boolean = agent.has(text)

    /** The user dismissed the question [id]: it is closed at once, also while Iris is still answering something else. */
    fun cancel(id: String) = agent.cancel(id)

    /**
     * The user ticked the question [id]. The core knows it when this returns or a moment later, also while Iris is still answering
     * something else; [respond] says what came of it, and it grows in [text]. Null: it is not open any more, or was ticked before.
     */
    internal fun confirm(id: String, text: AgentText = AgentText()): AgentAnswers.Tick? = agent.confirm(id, text)

    /** Iris's answer to the [tick], after what she is still answering. Null: nothing came of it, and the panel has gone or says why. */
    internal suspend fun respond(tick: AgentAnswers.Tick, window: Any? = null, onKept: (KeptHistory.Kept) -> Unit = {}): Reply? = try {
        one.withLock {
            conv.window = window
            log.reset(); agent.begin(tick); agent.writeDown(agent.ticked(tick), hidden = true)?.let(onKept)
            try { agent.respond(tick)?.let { stillWanted(it); finished(agent.ticked(tick), it) } } finally { progress.value = null }
        }
    } catch (e: CancellationException) { agent.leave(tick); throw e }

    /** What answered the last line (for tests and diagnostics): route, skill and the network's view. */
    fun lastLogNote(): String = log.note()

    /** Loads the network ahead of the first sentence (the overlay and chat call this when they open). */
    fun warmUpNlu() { BrainRuntime.warmUp(context) }

    fun launch(pkg: String?, url: String?): Boolean = phone.launch(pkg, url)

    /** One line after the other: a cancelled one may still finish an action, and only then the next begins. */
    private val one = Mutex()

    private suspend fun respondTurn(input: String, pickedToken: String?, window: Any?, text: AgentText, onKept: (KeptHistory.Kept) -> Unit): Reply {
        status.value = null
        if (pickedToken == null) agent.expect(text)
        return try { one.withLock { answer(input.wellFormed(), pickedToken, window, text, onKept) } } finally { agent.expectNoMore(text) }
    }

    private suspend fun answer(input: String, pickedToken: String?, window: Any?, text: AgentText, onKept: (KeptHistory.Kept) -> Unit): Reply {
        status.value = null
        conv.window = window
        log.reset(); agent.begin(text); expectsReply = false
        if (awaitingAnswer || agent.waiting) log.holds += Privacy.DIALOG
        // a tapped offer stands for the line it was made to
        agent.writeDown(if (pickedToken == null) input else conv.offers.firstOrNull { it.token == pickedToken }?.text.orEmpty())?.let(onKept)
        val answered = try {
            (if (pickedToken != null) {
                val chosen = conv.offers.firstOrNull { it.token == pickedToken }
                if (chosen == null || SystemClock.elapsedRealtime() - conv.offeredAt > 120_000L || !conv.cloudsEnabled()) {
                    conv.offers = emptyList()
                    Reply("", ok = false, quiet = true, spoken = "")
                } else { conv.selectedOffer = chosen; respondInternal(chosen.text) }
            } else respondInternal(input)).also { stillWanted(it) }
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
        return finished(input, answered)
    }

    /** The bookkeeping after [input] was [answered], and the reply as the user gets it. */
    private fun finished(input: String, answered: Reply): Reply {
        // Never an empty bubble without anything else to show (offers to tap are shown instead of text, a question of the model in the panel, and what the
        // model said on the way stands already).
        val reply = if (answered.told.isBlank() && answered.suggestions.isEmpty() && answered.card == null && agent.interims().isEmpty())
            answered.copy(text = conv.notUnderstood(if (Locale.getDefault().language == "de") "de" else "en").text, ok = false, quiet = false, spoken = null) else answered
        // "Sag das nochmal" repeats this answer, whoever gave it; the core forgets its own last answer when someone else spoke
        conv.dialog.said(reply.aloud(talks = true))
        expectsReply = reply.expectsReply
        if (log.skill != "core") CoreBridge.answeredElsewhere()
        if (log.skill.isNotBlank()) conv.lastTopic.remember(log.skill)
        val lang = Locale.getDefault().language
        // Personal answers (school, places, calendar, ...) reach neither the on-device log nor the online AI's recent-turns context.
        val netInfo = log.netNote()
        val loggedInput = Privacy.question(log.skills, agent.said(input), log.places)
        val loggedReply = Privacy.answer(log.skills, reply.told)
        conv.lastSkills = log.skills
        conv.lastAction = PhoneLookup.action(log).orEmpty()
        conv.phoneAnswered = log.route == "local"
        // what she said on the way stands in the chat, so it stands in the log too, held back like the answer; the model is told the answer only
        val loggedTurn = Privacy.answer(log.skills, (agent.interims() + reply.told).joinToString(" "))
        // what was deleted while the line ran does not come back through the recent turns or the log
        if (!agent.deletedMeanwhile) {
            SharedTurns.add(if (log.route == "ai") TurnRoute.CLOUD else TurnRoute.LOCAL, loggedInput, loggedReply)
            ConversationLog.append(context, ConversationLogFormat.entry(System.currentTimeMillis(), lang, log.route, log.reason.trim(), log.skill, loggedInput, loggedTurn, netInfo))
        }
        // Which way the turn went and why, for a shared log: no question, no answer.
        IrisLog.d("Assistant", "turn route=${log.route} reason=${log.reason.trim()} skill=${log.skill} path=${log.netPath} plan=${log.netPlan} ai_on=${LumoPreferences.isEnabled(context)}" +
            " sending_allowed=${AiConsent.given(context)} provider=${IrisCloudPreferences.provider(context)}" +
            " research=${IrisCloudPreferences.researchProvider(context)}")
        agent.remember(reply)
        return agent.withNotice(reply, ModelHint.next(context, Locale.getDefault()))
    }

    /** A cancelled line leaves no trace in what follows. */
    private suspend fun stillWanted(reply: Reply) = try { currentCoroutineContext().ensureActive() } catch (e: CancellationException) { unseen(reply); throw e }

    /** The user ended the line before [reply] was shown. If it asks something, that is closed: a yes to the next thing must not mean it. */
    fun unseen(reply: Reply) = agent.unseen(reply)

    /** The phone may be set to English while you speak German: each sentence is judged by its words, and one that tells nothing ("ok") by the question it answers. */
    private fun languageOf(input: String): String = SpokenLanguage.detect(input, agent.asked()?.lang ?: if (Locale.getDefault().language == "de") "de" else "en")

    private suspend fun respondInternal(input: String, forcedLang: String? = null): Reply {
        val text = Polite.clean(input)
        val lang = forcedLang ?: languageOf(input)
        val locale = if (lang == "de") Locale.GERMAN else Locale.ENGLISH
        val persona = PersonaDefaults.pack(lang)
        fun say(situation: Situation, slots: Map<String, String>): String = persona.render(situation, slots) ?: ""

        // The model asked whether it may do something. What is said right after that goes to the core, always: only there is known what counts
        // as an answer, and that Iris said something else since. Later on, only what stays out for its exact words does so as usual.
        val asked = agent.asked() != null

        // "Ordne meine Erinnerungen / Aufgaben / Listen": the online AI proposes, Iris shows it and changes nothing before a yes.
        if (conv.pending == null && !asked && organizing.enabled()) organizing.asked(text)?.let { what -> agent.thePhonesTurn(); return organizing.organizeAll(what, text, lang) }

        // Every request goes to the core's agent, which decides by the user's settings whether the model or the phone answers. Exact things
        // stay out of it: the answer to a question of the phone's own, a tapped reading, a phrase the user made up. So does, where the model
        // is only asked for what the phone does not understand, "und übermorgen?" after an answer of the phone.
        if (conv.pending == null && conv.selectedOffer == null && (asked || !favorites.knows(text) && !(agent.balanced && !agent.waiting && brain.refersBack(text, lang))))
            agent.turn(input, lang)?.let { return it }

        // words said from here on are not for the model: it gets them only if the phone hands the line over to it
        agent.thePhonesTurn()

        // The phone answers. The Rust core's skills first: timers, reminders, lists, notes, alarms, the clock, undo and its own questions.
        // What it does not claim goes to the services below (weather, calendar, school, calls, the online AI, ...).
        if (conv.pending == null) {
            val before = if (organizing.enabled() && agent.reachable()) organizing.knownIds() else null
            val askedAt = System.currentTimeMillis()
            CoreBridge.ask(context, input, lang, agent.beganAt)?.let { r ->
                log.skill = "core"; log.netPath = "rust core ${r.skill}/${r.intent}"
                log.holds += if (r.intent == "say_again") conv.lastSkills else setOf(Privacy.ofCore(r.skill, r.intent))
                if (r.intent == "say_again") log.action = conv.lastAction
                // the words of other people: the history keeps the answer without them, and no log gets to see them
                if (r.readOut) { log.action = PhoneLookup.READ_OUT; log.holds += Privacy.LOCAL }
                val reply = Reply(r.text, ok = r.ok, card = r.entries.takeIf { it.isNotEmpty() }?.let { EntryCards.card(context, it, lang == "de", r.cardTitle) }).withCard(PermissionCards(context).ring(r.rings))
                if (before != null && r.ok && r.skill == "reminder") return organizing.organizeNew(reply, before, askedAt, input, lang)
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
