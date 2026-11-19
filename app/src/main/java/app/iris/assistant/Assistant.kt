package app.iris.assistant

import android.content.Context
import android.content.Intent
import android.provider.AlarmClock
import app.iris.log.IrisLog
import app.iris.skills.CalendarService
import org.stypox.dicio.iris.nlu.Fallback
import app.iris.skills.DeviceService
import app.iris.skills.TrackerService
import app.iris.skills.SystemService
import app.iris.skills.FavoritesService
import org.stypox.dicio.iris.device.SystemCommands
import org.stypox.dicio.iris.shortcuts.UserAction
import org.stypox.dicio.iris.actions.ExtraCommandParser
import app.iris.skills.OverviewService
import app.iris.skills.UntisService
import org.stypox.dicio.iris.untis.UntisCommands
import app.iris.skills.WeatherService
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton
import org.stypox.dicio.iris.agent.PersonaDefaults
import org.stypox.dicio.iris.agent.Situation
import org.stypox.dicio.iris.calendar.CalendarDraft
import org.stypox.dicio.iris.calendar.DeviceCalendar
import org.stypox.dicio.iris.memory.ConversationLog
import org.stypox.dicio.iris.memory.ConversationLogFormat
import org.stypox.dicio.iris.memory.MemoryDoc
import org.stypox.dicio.iris.memory.MemoryStore
import org.stypox.dicio.iris.memory.SharedTurns
import org.stypox.dicio.iris.memory.TurnRoute
import org.stypox.dicio.iris.dialogue.DialogReply
import org.stypox.dicio.iris.nlu.DateExtractor
import org.stypox.dicio.iris.nlu.Normalizer
import org.stypox.dicio.iris.nlu.nluRegex
import org.stypox.dicio.iris.nlu.TimeExtractor
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import org.stypox.dicio.iris.classic.AlarmActions
import org.stypox.dicio.iris.lumo.LumoReply
import org.stypox.dicio.iris.lumo.LumoUnavailable
import org.stypox.dicio.iris.nlu.Clarification
import org.stypox.dicio.iris.nlu.IntentKind
import org.stypox.dicio.iris.nlu.IntentRouter
import org.stypox.dicio.iris.nlu.RoutedIntent
import org.stypox.dicio.iris.provider.CloudBrain
import org.stypox.dicio.iris.provider.CloudException
import org.stypox.dicio.iris.provider.CloudFailure

/** What Iris says back. [text] is shown in the chat and spoken. */
data class Reply(
    val text: String,
    val ok: Boolean = true,
    val card: ChatCard? = null,
    /** What is read aloud when it should differ from [text] (shorter, or only what sounds right). Null: read [text]. */
    val spoken: String? = null,
    /** The [card] says it all: no text bubble is shown (the spoken text still plays). */
    val quiet: Boolean = false,
    /** The language to read [spoken] in when it is not the phone's (German subject names under an English phone). */
    val spokenLanguage: String? = null,
    /** Stored interpretations for explicit UI selection; labels are never submitted as new utterances. */
    val suggestions: List<Clarifier.Offer> = emptyList(),
)

/**
 * The assistant: turns one line of text into one reply. Small talk, time and date, alarms and timers are
 * answered on the phone; everything else goes to the AI provider the user set up, if any. Nothing here
 * claims an action happened unless Android reported it, and nothing is sent anywhere unless the user
 * enabled a provider.
 *
 * The routing rules and phrase packs are the ported Iris logic ([IntentRouter], [LocalChat],
 * [PersonaDefaults]); this class is the one place that connects them to the phone.
 */
@Singleton
class Assistant @Inject constructor(
    @ApplicationContext private val context: Context,
    private val appSettings: com.anisync.android.data.AppSettings = com.anisync.android.data.AppSettings(context),
) {
    private val alarms = AlarmActions(context)
    /** The online AI tidies up reminders, tasks, notes and lists (titles, lists); the core checks every proposal. */
    private val organizer = EntryOrganizer(context)

    private val weather = WeatherService(context)
    private val calendar = CalendarService(context)
    private val untis = UntisService(context)
    private val device = DeviceService(context)
    private val tracker = TrackerService(context)
    private val system = SystemService(context)
    private val favorites = FavoritesService(context)
    private val overview = OverviewService(context, alarms, weather)
    val contacts = app.iris.skills.ContactsService(context)
    /** A card shown while a long task runs (listening to a song). */
    val progress = kotlinx.coroutines.flow.MutableStateFlow<ChatCard?>(null)
    /** What is happening right now, in the user's words ("Lumo wird befragt …"); null when nothing worth naming. */
    val status = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)
    /** Short lines said out loud while a task starts ("Ich höre zu."), before the final answer exists. */
    val announce = kotlinx.coroutines.flow.MutableSharedFlow<String>(extraBufferCapacity = 8)
    suspend fun glance(): app.iris.skills.Glance = overview.glance(java.util.Locale.getDefault().let { if (it.language == "de") Locale.GERMAN else Locale.ENGLISH })

    /** What Iris asked the user back, until it is answered or the user says something else. */
    private sealed interface Pending {
        data class Slot(val intent: RoutedIntent) : Pending
        /** A function was chosen but one detail is missing; the next sentence is that detail. */
        data class Fill(val frame: org.stypox.dicio.iris.dialog.Frame, val slot: String) : Pending
        data class Draft(val draft: CalendarDraft) : Pending
        data class Choose(val draft: CalendarDraft, val calendars: List<DeviceCalendar>, val start: Instant) : Pending
        data class RunAction(val action: UserAction) : Pending
        /** Asked once before the first online lookup (lyrics, translation); a yes is remembered. [rerun] is the original sentence. */
        data class Online(val rerun: String) : Pending
        /** The network could not decide between two functions; the next sentence picks one ("the first", "Timer", "yes"). */
        data class Choose2(val first: String, val second: String, val text: String) : Pending
        /** An anime list change waits for the user's yes; nothing is sent before. */
        data class ConfirmAction(val action: app.iris.skills.TrackerContract.Action, val title: String) : Pending
        data class AppChoose(val heard: String, val apps: List<Pair<String, String>>) : Pending
        data class CallChoose(val entries: List<ChatCard.Contacts.Entry>) : Pending
        data class Confirm(val draft: CalendarDraft, val calendar: DeviceCalendar, val start: Instant, val zone: ZoneId) : Pending
        /** The online AI proposed clean titles / lists; nothing changes before the user's yes. */
        data class Organize(val changes: List<EntryOrganizer.Change>) : Pending
    }
    private var pending: Pending? = null

    /** True while Iris has asked something back and waits for the answer (so voice mode can reopen the microphone). */
    val awaitingAnswer: Boolean get() = pending != null || planQuestion != null || app.iris.core.CoreBridge.awaitingAnswer()

    /** The answer to one line, also noted in the short shared memory and (only if the user turned it on) the on-device log. */
    suspend fun respond(input: String): Reply = respondTurn(input, null)

    /** A tap selects an exact, still-current offer; it is not transcribed or classified again. */
    suspend fun chooseSuggestion(token: String): Reply = respondTurn("", token)
    fun dismissSuggestions() { offers = emptyList() }

    private suspend fun respondTurn(input: String, pickedToken: String?): Reply {
        status.value = null
        route = "local"; reason = ""; skill = ""; places.clear(); netTop = ""; netPlan = ""; netPath = ""; netHeads = ""
        val inDialog = awaitingAnswer
        val answered = try {
            if (pickedToken != null) {
                val chosen = offers.firstOrNull { it.token == pickedToken }
                if (chosen == null || android.os.SystemClock.elapsedRealtime() - offeredAt > 120_000L || !cloudsEnabled()) {
                    offers = emptyList()
                    Reply("", ok = false, quiet = true, spoken = "")
                } else { selectedOffer = chosen; respondInternal(chosen.text) }
            } else respondInternal(input)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Throwable) {
            // Never leave the chat empty: say what failed (the class, not the content) and keep it in the log for debugging.
            IrisLog.w("Assistant", "skill crashed: ${e.javaClass.name}: ${e.message?.take(120)}")
            route = "error"; reason = e.javaClass.simpleName.take(24)
            val de = Locale.getDefault().language == "de"
            Reply(if (de) "Dabei ist etwas schiefgegangen (${e.javaClass.simpleName}). Versuch es bitte noch einmal." else "Something went wrong there (${e.javaClass.simpleName}). Please try again.", ok = false)
        } finally {
            progress.value = null
        }
        // Never an empty bubble without anything else to show (offers to tap are shown instead of text).
        val reply = if (answered.text.isBlank() && answered.suggestions.isEmpty() && answered.card == null)
            answered.copy(text = notUnderstood(if (Locale.getDefault().language == "de") "de" else "en").text, ok = false, quiet = false, spoken = null) else answered
        // "Sag das nochmal" repeats this answer, whoever gave it; the core forgets its own last answer when someone else spoke
        dialog.said(reply.spoken ?: reply.text)
        if (skill != "core") app.iris.core.CoreBridge.answeredElsewhere()
        if (skill.isNotBlank()) lastTopic.remember(skill)
        val lang = Locale.getDefault().language
        // Personal answers (school, places, calendar, ...) reach neither the on-device log nor the online AI's recent-turns context.
        val netInfo = netNote()
        val loggedInput = Privacy.question(skill, input, inDialog, places)
        val loggedReply = Privacy.answer(skill, reply.text, inDialog)
        SharedTurns.add(if (route == "ai") TurnRoute.CLOUD else TurnRoute.LOCAL, loggedInput, loggedReply)
        ConversationLog.append(context, ConversationLogFormat.entry(System.currentTimeMillis(), lang, route, reason.trim(), skill, loggedInput, loggedReply, netInfo))
        // Which way the turn went and why, for a shared log: no question, no answer.
        IrisLog.d("Assistant", "turn route=$route reason=${reason.trim()} skill=$skill path=$netPath plan=$netPlan ai_on=${org.stypox.dicio.iris.lumo.LumoPreferences.isEnabled(context)}" +
            " sending_allowed=${org.stypox.dicio.iris.provider.IrisCloudPreferences.openRouterConsent(context)} provider=${org.stypox.dicio.iris.provider.IrisCloudPreferences.provider(context)}" +
            " research=${org.stypox.dicio.iris.provider.IrisCloudPreferences.researchProvider(context)}")
        return reply
    }

    // What answered the current line, for the optional log: local, ai or ai_failed.
    private var route = "local"
    private var reason = ""
    private var skill = ""
    /** Place names said in the current line; masked in the log. */
    private val places = mutableListOf<String>()
    /** Typed things shown earlier and carried values (place), 7 days; and which topic the last turn was about (10 minutes). */
    val workingMemory = app.iris.memory.WorkingMemory()
    private val lastTopic = org.stypox.dicio.iris.dialogue.DialogMemory<String>(ttlMillis = 600_000)

    /** Below this the network is not sure enough to act: a question back, or the online AI (only with the user's consent). */
    private val NET_MIN_CONFIDENCE = 0.60f
    private val PLAN_QUESTION_MS = 5 * 60_000L
    private val PLAN_ANSWER_WORDS = 8


    private fun cloudsEnabled() = appSettings.clarificationClouds.value
    private var offers: List<Clarifier.Offer> = emptyList()
    private var selectedOffer: Clarifier.Offer? = null
    private var offeredAt = 0L
    private fun offer(found: List<Clarifier.Offer>, reply: Reply): Reply {
        offers = if (cloudsEnabled()) found else emptyList()
        if (offers.isEmpty()) return reply
        offeredAt = android.os.SystemClock.elapsedRealtime()
        return Reply("", ok = false, quiet = true, spoken = "", suggestions = offers)
    }
    /** Everything the conversation remembers between turns: last request, shown lists (lessons), recent contact / song / place. */
    private val dialog = org.stypox.dicio.iris.dialog.DialogState()

    /** A card for a lesson that was answered out of memory ("and after that?"). */
    private fun lessonCard(e: org.stypox.dicio.iris.dialog.Entity, nav: org.stypox.dicio.iris.dialog.ListTalk.Nav?, de: Boolean): ChatCard {
        val a = e.attrs
        val label = when (nav) { is org.stypox.dicio.iris.dialog.ListTalk.Nav.After, is org.stypox.dicio.iris.dialog.ListTalk.Nav.AfterSubject -> if (de) "Danach" else "After that"
            is org.stypox.dicio.iris.dialog.ListTalk.Nav.Before -> if (de) "Davor" else "Before that"; else -> if (de) "Stunde" else "Lesson" }
        return ChatCard.Lesson(label, a["day"].orEmpty(), e.title, a["start"].orEmpty(), a["end"].orEmpty(), a["room"]?.takeIf { it.isNotBlank() }, a["teacher"]?.takeIf { it.isNotBlank() },
            runCatching { LessonMark.valueOf(a["mark"].orEmpty()) }.getOrDefault(LessonMark.REGULAR), a["info"]?.takeIf { it.isNotBlank() })
    }

    /**
     * Questions about what was just shown, answered from memory: the network said "op_list" plus which item (nav) and what about it (attr).
     * Null when there is nothing on screen to refer to.
     */
    private fun askShown(heads: Map<String, String>, text: String, de: Boolean): Reply? {
        val attrName = heads["attr"].orEmpty()
        // The weather answer on screen: "do I need an umbrella?", "how warm is it?"
        dialog.recent("weather")?.takeIf { dialog.lastFrameFresh()?.label == "weather" && attrName in setOf("rain", "temp", "clothes", "condition") }?.let { w ->
            val a = when (attrName) {
                "rain" -> org.stypox.dicio.iris.dialog.WeatherTalk.Attr.RAIN; "temp" -> org.stypox.dicio.iris.dialog.WeatherTalk.Attr.TEMPERATURE
                "clothes" -> org.stypox.dicio.iris.dialog.WeatherTalk.Attr.CLOTHES; else -> org.stypox.dicio.iris.dialog.WeatherTalk.Attr.CONDITION
            }
            skill = "weather"
            return Reply(org.stypox.dicio.iris.dialog.WeatherTalk.say(w, a, de))
        }
        val list = dialog.shownFresh() ?: return null
        val nav = org.stypox.dicio.iris.dialog.ListTalk.navOf(heads["nav"].orEmpty(), text, list.items)
        val attr = org.stypox.dicio.iris.dialog.ListTalk.attrOf(attrName)
        if (nav == null && attr == null) return null
        val ask = org.stypox.dicio.iris.dialog.ListTalk.Ask(nav, attr)
        val idx = org.stypox.dicio.iris.dialog.ListTalk.target(ask, list)
            ?: return if (nav == null) null else Reply(if (de) "Danach kommt in der Liste nichts mehr." else "Nothing more comes in that list.", ok = false)
        val e = list.items[idx]
        dialog.refocus(idx)
        val say = org.stypox.dicio.iris.dialog.ListTalk.say(e, ask, de)
        skill = when (e.type) { "anime" -> "tracker"; else -> "untis" }
        return if (ask.attr == null && e.type == "lesson") Reply(say, card = lessonCard(e, ask.nav, de), spoken = say, quiet = true) else Reply(say)
    }

    /**
     * Questions beyond "next lesson": a day part, the nth lesson, after the big break, the longest day, the end of school, a subject's days, free periods.
     * The network chose the kind (head tt); answered from the fetched weeks; the result is a lesson list again, so "and after that?", "which room?" keep working.
     * Null = ordinary question.
     */
    private suspend fun timetableQuery(heads: Map<String, String>, text: String, de: Boolean, locale: Locale): Reply? {
        if (heads["tt"] == null) return null
        val today = LocalDate.now()
        var fetched: List<org.stypox.dicio.iris.dialog.Slot>? = null
        if (heads["tt"] == "subject_days") fetched = untis.slotsBetween(today, today.plusDays(13), locale).first
        val q = org.stypox.dicio.iris.dialog.TimetableQuery.fromHeads(heads, text, today, fetched.orEmpty().map { it.subject }.distinct()) ?: return null
        val (from, to) = org.stypox.dicio.iris.dialog.TimetableQuery.range(q, today)
        val (slots, error) = if (fetched != null && q.day == null) fetched to null else untis.slotsBetween(from, if (q.day == null) to else from.plusDays(0), locale)
        if (slots == null) return Reply(error ?: (if (de) "Der Stundenplan ist gerade nicht erreichbar." else "The timetable is not reachable right now."), ok = false)
        val r = org.stypox.dicio.iris.dialog.TimetableQuery.answer(q, slots, today, de)
        if (r.lessons.isNotEmpty()) dialog.show(org.stypox.dicio.iris.dialog.ShownList("lesson", r.lessons.map { org.stypox.dicio.iris.dialog.TimetableQuery.toEntity(it, today, de) }, r.focus))
        netPath = "timetable query"; netPlan = "tt=${heads["tt"]}"
        return Reply(r.text, spoken = r.text)
    }

    /** Where Iris asks for a missing detail ("Who should I call?") and the next sentence fills it. */
    private fun missing(label: String, de: Boolean): String? = when (label) {
        "call" -> if (de) "Wen soll ich anrufen?" else "Who should I call?"
        "navigation" -> if (de) "Wohin soll ich dich navigieren?" else "Where should I navigate to?"
        "open_app" -> if (de) "Welche App soll ich öffnen?" else "Which app should I open?"
        "lyrics" -> if (de) "Von welchem Lied soll ich den Text suchen?" else "Which song's lyrics should I look up?"
        "memory_remember" -> if (de) "Was soll ich mir merken?" else "What should I remember?"
        "tasks_create" -> if (de) "Wie soll die Aufgabe heißen?" else "What should the task be called?"
        "translate" -> if (de) "Was soll ich übersetzen, und in welche Sprache?" else "What should I translate, and into which language?"
        else -> null
    }

    // --- the network's turn ------------------------------------------------------------------------------------------------

    /** What the network saw for this line: its best guesses with confidence, the plan, which path answered. No text, no conversation content. */
    private var netTop = ""; private var netPlan = ""; private var netPath = ""; private var netHeads = ""

    /** What answered the last line (for tests and diagnostics): route, skill and the network's view. */
    fun lastLogNote(): String = "route=$route reason=$reason skill=$skill ${netNote()}"

    private fun netNote(): String =
        "top3: ${netTop.ifBlank { "-" }} | heads: ${netHeads.ifBlank { "-" }} | plan: ${netPlan.ifBlank { "-" }} | path: ${netPath.ifBlank { "-" }} | model: ${app.iris.brain.BrainInfo.line(context)}"

    /** Loads the network ahead of the first sentence (the overlay and chat call this when they open). */
    fun warmUpNlu() { app.iris.brain.BrainRuntime.warmUp(context) }

    /** What Iris is waiting for, as the network is told: an answer to a question for a value, a yes/no, or one of several offered options. */
    private fun expectation(open: Pending?): Pair<String, String> = when (open) {
        null -> "" to ""
        is Pending.Slot -> "slot" to when (open.intent.clarification) {
            Clarification.TIME, Clarification.INVALID_TIME -> "time"; Clarification.DURATION -> "duration"
            Clarification.PLACE, Clarification.PLACE_UNCLEAR -> "place"; else -> "date"
        }
        is Pending.Fill -> "slot" to when (open.slot) { "dest" -> "place"; "query", "text" -> "text"; "song", "fact" -> "title"; else -> open.slot }
        is Pending.Draft -> "slot" to when { open.draft.date == null -> "date"; open.draft.time == null -> "time"; else -> "title" }
        is Pending.Choose, is Pending.Choose2, is Pending.CallChoose, is Pending.AppChoose -> "choice" to ""
        is Pending.ConfirmAction, is Pending.Confirm, is Pending.RunAction, is Pending.Online, is Pending.Organize -> "confirm" to ""
    }

    private fun done(frame: org.stypox.dicio.iris.dialog.Frame, r: Reply): Reply {
        if (r.ok) {
            dialog.done(frame, r.text)
            frame.slots["person"]?.let { dialog.remember(org.stypox.dicio.iris.dialog.Entity("contact", it)) }
            frame.slots["song"]?.let { dialog.remember(org.stypox.dicio.iris.dialog.Entity("song", it)) }
            (frame.slots["dest"] ?: frame.routed?.place)?.let { dialog.remember(org.stypox.dicio.iris.dialog.Entity("place", it)) }
        }
        return r.copy(spoken = r.spoken ?: r.text.takeIf { it.isNotBlank() })
    }

    /** Runs a function: asks for the one missing detail if there is one, otherwise executes and remembers. */
    private suspend fun runStep(frame: org.stypox.dicio.iris.dialog.Frame, text: String, lang: String, locale: Locale, say: (Situation, Map<String, String>) -> String): Reply? {
        skill = ""
        val gap = org.stypox.dicio.iris.dialog.FrameBuilder.primarySlot(frame.label)?.takeIf { frame.slots[it].isNullOrBlank() && frame.label != "search_web" }
        if (gap != null) { missing(frame.label, lang == "de")?.let { pending = Pending.Fill(frame, gap); return Reply(it, ok = false) } }
        return runFrame(frame, text, lang, locale, say)?.let { done(frame, it) }
    }

    /**
     * One turn: the conversation state and the sentence go to the network; it names the function or the context operation and, per value, where it comes from.
     * This only carries out that decision: no keyword decides anything here.
     */
    private suspend fun brainTurn(text: String, lang: String, locale: Locale, say: (Situation, Map<String, String>) -> String, originalInput: String = text): Reply {
        val de = lang == "de"
        val today = LocalDate.now()
        val open = pending; pending = null
        val (exp, slot) = expectation(open)
        var u = app.iris.brain.BrainRuntime.understand(context, dialog.brainContext(exp, slot), text)
            ?: return Reply(if (de) "Das Netz konnte nicht geladen werden." else "The network could not be loaded.", ok = false).also { route = "error"; reason = "net_unavailable"; netPath = "net unavailable" }
        // A whole new question while one of ours is open ("Brauche ich heute einen Regenschirm?" after "Für welche Stadt?"):
        // the network, asked without the open question, knows what it is; then the question is dropped.
        if (open != null && u.act.label.startsWith("op_") && u.act.label !in setOf("op_confirm", "op_deny", "op_answer", "op_pick")) {
            app.iris.brain.BrainRuntime.understand(context, dialog.brainContext(), text)
                ?.takeIf { !it.act.label.startsWith("op_") && it.act.label != "none" && it.act.p >= NET_MIN_CONFIDENCE }
                ?.let { u = it; netPath = "question dropped for a new request" }
        }
        netTop = u.acts.joinToString(" ") { "${it.label}@${(it.p * 100).toInt()}" }
        val heads = u.heads.filterValues { it.p >= 0.5f && it.label != "none" }.mapValues { it.value.label }
        netHeads = (if (exp.isNotEmpty()) "expect=$exp${if (slot.isNotEmpty()) ":$slot" else ""} " else "") + heads.entries.joinToString(" ") { "${it.key}=${it.value}" } + " | ctx: " + dialog.summary(exp, slot)
        netPath = "net"
        val online = org.stypox.dicio.iris.provider.IrisCloudPreferences.openRouterConsent(context)
        val lastLabel = dialog.lastFrameFresh()?.label
        val act = u.act
        IrisLog.d("Brain", "act=${act.label} p=${"%.2f".format(act.p)} exp=$exp")
        val ranking = u.acts.map { org.stypox.dicio.iris.nlu.Prediction(it.label, it.p) }
        // A follow-up to an answer of the online AI ("and the fifth one?") belongs to that conversation, not to a local list or a question back.
        val aiTurn = SharedTurns.lastRoute() == TurnRoute.CLOUD && System.currentTimeMillis() - lastAiAt < FOLLOW_UP_MS
        val vague = act.label == "none" || act.p < NET_MIN_CONFIDENCE || act.label in setOf("op_list", "op_revise", "op_repeat", "op_say_again", "op_pick", "op_answer") || act.label.startsWith("smalltalk")
        if (open == null && online && aiTurn && vague && org.stypox.dicio.iris.provider.IrisCloudPreferences.followUpsToAi(context)) {
            netPath = "online AI (follow-up)"; netPlan = "follow-up of the AI turn"
            // a follow-up to a researched answer goes to the research AI again, with the question it refers to
            val prev = lastResearch?.takeIf { System.currentTimeMillis() - lastAiAt < FOLLOW_UP_MS && CloudBrain.researchEnabled(context) }
            if (prev != null) return askResearch(originalInput, lang, previous = prev).also { reason = "follow_up_research" }
            return askProvider(originalInput, lang, say).also { route = if (route == "ai_failed") route else "ai"; reason = "follow_up" }
        }
        if (open == null && !act.label.startsWith("op_") && (act.p < NET_MIN_CONFIDENCE || act.label == "none" || Clarifier.ambiguous(ranking))) {
            val candidates = Clarifier.offers(ranking, originalInput, de, heads)
            if (cloudsEnabled() && candidates.isNotEmpty()) return offer(candidates, Reply("", ok = false))
        }
        if (act.p < NET_MIN_CONFIDENCE || act.label == "none") {
            // Not sure: a short reply to an open question stays open; everything else is asked back or goes to the online AI.
            if (open != null && Fallback.wordCount(text) <= 3) pending = open
            return unsure(u, originalInput, lang, online, say)
        }
        fun nothingToRefer(): Reply = Reply(fallbackMessage(Fallback.Plan.Fragment, de, online, lastLabel), ok = false).also { netPlan = "nothing to refer to" }
        return when (act.label) {
            "op_confirm", "op_deny", "op_answer", "op_pick" -> answerOpen(open, act.label, text, lang, locale, say, online, lastLabel)
            "op_repeat" -> dialog.lastFrameFresh()?.let { last -> netPath = "repeat action ${last.label}"; netPlan = "op_repeat"; runStep(last, text, lang, locale, say) } ?: nothingToRefer()
            "op_say_again" -> dialog.replyFresh()?.let { netPath = "repeat text"; netPlan = "op_say_again"; Reply(it) } ?: nothingToRefer()
            "op_list" -> askShown(heads, text, de)?.also { netPath = "list memory"; netPlan = "op_list nav=${heads["nav"]} attr=${heads["attr"]}" } ?: nothingToRefer()
            "op_revise" -> {
                val last = dialog.lastFrameFresh()
                val merged = last?.let { org.stypox.dicio.iris.dialog.Ellipsis.apply(it, text, today, heads) }
                if (merged == null) nothingToRefer()
                else { netPath = "revise ${last.label}"; netPlan = "op_revise"; runStep(merged, text, lang, locale, say) ?: nothingToRefer() }
            }
            else -> {
                val frame = org.stypox.dicio.iris.dialog.Carry.apply(org.stypox.dicio.iris.dialog.FrameBuilder.fill(org.stypox.dicio.iris.dialog.FrameBuilder.build(act.label, text, today, heads), dialog), dialog)
                netPlan = "Run ${act.label}"
                // Uncertain choices have already returned above; this path runs the selected function once.
                runStep(frame, text, lang, locale, say) ?: Reply((if (de) "Das Netz hat „${act.label}“ erkannt, dafür kann ich noch nichts ausführen." else "The network recognised “${act.label}”, but I cannot run that yet."), ok = false)
            }
        }
    }

    /** The network is not sure: ask back between two near candidates, say what is missing, or hand over to the online AI (only with consent). */
    private suspend fun unsure(u: app.iris.brain.Understanding, text: String, lang: String, online: Boolean, say: (Situation, Map<String, String>) -> String): Reply {
        val de = lang == "de"
        val top = u.acts.filter { !it.label.startsWith("op_") }.map { org.stypox.dicio.iris.nlu.Prediction(it.label, it.p) }
        val last = dialog.lastFrameFresh()?.label
        val plan = Fallback.plan(top, text, last)
        val readings = Clarifier.offers(top, text, de, u.heads.filterValues { it.p >= .5f && it.label != "none" }.mapValues { it.value.label })
        netPlan = when (plan) { is Fallback.Plan.Clarify -> "Clarify ${plan.first}/${plan.second}"; is Fallback.Plan.Suggest -> "Suggest ${plan.labels.joinToString("/")}"; is Fallback.Plan.Knowledge -> "Knowledge"; is Fallback.Plan.Fragment -> "Fragment"; is Fallback.Plan.Unknown -> "Unknown"; is Fallback.Plan.Run -> "Run" }
        // Knowledge and web questions: with the online AI allowed they go there straight away, whatever the near misses were.
        if (online && org.stypox.dicio.iris.provider.IrisCloudPreferences.knowledgeToAi(context) && plan !is Fallback.Plan.Run && askedKnowledge(text))
            return askProvider(text, lang, say, research = true).also { netPath = "online AI (knowledge)"; reason = "ai_knowledge" }
        // "Smart" and "AI first": a sentence nobody placed is planned by the online AI, which knows what Iris can do and asks one short
        // question back; the chat answer below ("sorry, I cannot help") would not. Real knowledge questions keep their own way.
        val level = org.stypox.dicio.iris.provider.IrisCloudPreferences.aiLevel(context)
        if (level >= 3 && online && plan !is Fallback.Plan.Run && plan !is Fallback.Plan.Knowledge && !askedKnowledge(text) && Fallback.wordCount(text) >= 2) {
            planWithAi(text, lang, say, level, rounds = 0)?.let { return it }
        }
        return when (plan) {
            is Fallback.Plan.Clarify -> { pending = Pending.Choose2(plan.first, plan.second, text); offer(readings, Reply(fallbackMessage(plan, de, online), ok = false)) }
            // Paid requests only for what is worth one: noise from the recogniser is asked back locally.
            is Fallback.Plan.Knowledge, is Fallback.Plan.Unknown, is Fallback.Plan.Suggest ->
                if (online && Fallback.worthCloud(plan, text)) askProvider(text, lang, say, research = plan is Fallback.Plan.Knowledge).also { netPath = "online AI" }.let { if (plan is Fallback.Plan.Suggest) offer(readings, it) else it }
                else if (online) offer(readings, Reply(fallbackMessage(plan, de, false, last), ok = false)).also { route = "local"; reason = "not_worth_cloud" }
                else offer(readings, Reply(fallbackMessage(plan, de, false, last), ok = false)).also { route = "no_online"; reason = "no_local_match" }
            else -> offer(readings, Reply(fallbackMessage(plan, de, online, last), ok = false)).also { route = "no_local"; reason = "unsure" }
        }
    }

    /** A real question or an explicit request to look something up: several words, a question word or "search", and none of the phone's own topics. */
    private fun askedKnowledge(text: String): Boolean {
        val t = text.trim()
        if (Fallback.wordCount(t) < 4) return false
        if (OWN_TOPICS.containsMatchIn(t)) return false
        return Fallback.isQuestion(t) || WEB_REQUEST.containsMatchIn(t)
    }

    /** Yes / no / the answer / the pick for the question Iris asked. With nothing open: an option offered earlier may still be on the table. */
    private suspend fun answerOpen(open: Pending?, op: String, text: String, lang: String, locale: Locale, say: (Situation, Map<String, String>) -> String, online: Boolean, last: String?): Reply {
        val de = lang == "de"
        netPath = "answer to open question"; netPlan = op
        if (open == null) {
            if (op == "op_pick") dialog.choiceFresh()?.let { c ->
                org.stypox.dicio.iris.dialog.PickTalk.pick(text, c.items)?.let { i ->
                    dialog.clearChoice()
                    if (c.kind == "contact") offeredContacts.getOrNull(i)?.let { netPath = "pick contact"; skill = "call"; return callEntry(it, de) }
                }
            }
            return Reply(fallbackMessage(Fallback.Plan.Fragment, de, online, last), ok = false)
        }
        return continueDialog(open, op, text, lang, locale, say) ?: run {
            pending = open
            Reply(question(open, de, say), ok = false)
        }
    }

    /** The question again, when the answer did not fit. */
    private fun question(open: Pending, de: Boolean, say: (Situation, Map<String, String>) -> String): String = when (open) {
        is Pending.Fill -> missing(open.frame.label, de) ?: (if (de) "Was genau meinst du?" else "What exactly do you mean?")
        is Pending.Slot -> when (open.intent.clarification) {
            Clarification.TIME, Clarification.INVALID_TIME -> say(Situation.ASK_TIME, emptyMap()); Clarification.DURATION -> say(Situation.ASK_DURATION, emptyMap()); else -> say(Situation.ASK_PLACE, emptyMap())
        }
        is Pending.Draft -> say(when { open.draft.date == null -> Situation.CALENDAR_ASK_DATE; open.draft.time == null -> Situation.ASK_TIME; else -> Situation.CALENDAR_ASK_TITLE }, emptyMap())
        is Pending.Choose, is Pending.Choose2, is Pending.CallChoose, is Pending.AppChoose -> if (de) "Welche meinst du? Sag zum Beispiel „die zweite“." else "Which one do you mean? Say for example “the second one”."
        else -> if (de) "Sag bitte ja oder nein." else "Please say yes or no."
    }

    /**
     * One sentence, with the plan that may be waiting on the app: when a step of a plan asked the user something itself (which
     * contact, which app), the answer is handled as always and then reported to the core, which decides whether the rest of the
     * plan goes on (exactly once) or is dropped (anything but a completed step: a no, another request, a failure).
     */
    private suspend fun respondInternal(input: String, forcedLang: String? = null): Reply {
        val waiting = planOnHost
        planOnHost = false; planResume = false; localGaveUp = false
        val reply = respondInner(input, forcedLang)
        if (!waiting) return handOffIfLocalGaveUp(input, forcedLang, reply)
        if (pending != null) { planOnHost = true; return reply }   // still asking: the rest keeps waiting
        val lang = forcedLang ?: app.iris.skills.SpokenLanguage.detect(input, Locale.getDefault().language.let { if (it == "de") "de" else "en" })
        if (!planResume) { app.iris.core.CoreBridge.planDrop(); return reply }
        planResume = false
        val next = app.iris.core.CoreBridge.planContinue(context, reply.ok, lang) ?: return reply
        return drive(next, lang, org.stypox.dicio.iris.provider.IrisCloudPreferences.aiLevel(context), first = reply)
    }

    /**
     * "Smart" and "AI first": what the local side could not place is not answered with "I did not understand, for example ...": it
     * goes to the online AI, which carries it out as a plan or asks one short question back. The sparing levels keep the canned
     * local answer. Nothing is handed over unless the provider is set up and allowed (same consent as every other request).
     */
    private suspend fun handOffIfLocalGaveUp(input: String, forcedLang: String?, local: Reply): Reply {
        // a canned "did not understand", or no answer at all (a sentence the network took for small talk without anything to say)
        val silent = local.text.isBlank() && local.card == null && skill.isBlank()
        if (!(localGaveUp || silent) || planQuestion != null || planOnHost) return local
        val level = org.stypox.dicio.iris.provider.IrisCloudPreferences.aiLevel(context)
        if (level < 3 || (local.ok && !silent) || Fallback.wordCount(input) < 2) return local
        if (!org.stypox.dicio.iris.provider.IrisCloudPreferences.openRouterConsent(context) || !org.stypox.dicio.iris.lumo.LumoPreferences.isEnabled(context)) return local
        val lang = forcedLang ?: app.iris.skills.SpokenLanguage.detect(input, Locale.getDefault().language.let { if (it == "de") "de" else "en" })
        val persona = PersonaDefaults.pack(lang)
        fun say(situation: Situation, slots: Map<String, String> = emptyMap()): String = persona.render(situation, slots) ?: ""
        localGaveUp = false
        // the local question or offer that went with the canned answer is gone: the AI's question replaces it
        val before = pending; val offersBefore = offers
        pending = null; offers = emptyList()
        val handed = planWithAi(input, lang, ::say, level, rounds = 0)
        if (handed == null) { pending = before; offers = offersBefore; return local }
        netPath = "handed over: the local side did not understand it ($netPath)"; reason = "ai_first_setting"
        return handed
    }

    private suspend fun respondInner(input: String, forcedLang: String? = null): Reply {
        val text = app.iris.skills.Polite.clean(input)
        // The phone may be set to English while you speak German: judge each sentence by its words.
        val lang = forcedLang ?: app.iris.skills.SpokenLanguage.detect(input, Locale.getDefault().language.let { if (it == "de") "de" else "en" })
        val locale = if (lang == "de") Locale.GERMAN else Locale.ENGLISH
        val persona = PersonaDefaults.pack(lang)
        fun say(situation: Situation, slots: Map<String, String> = emptyMap()): String =
            persona.render(situation, slots) ?: ""

        // "Ordne meine Erinnerungen / Aufgaben / Listen": the online AI proposes, Iris shows it and changes nothing before a yes.
        if (pending == null && organizer.enabled()) uniffi.iris_ffi.organizeRequest(text)?.let { what -> return organizeAll(what, text, lang) }

        // The answer to a question the planner asked completes the sentence it was about (one more round at most).
        planQuestion?.let { (asked, at, rounds) ->
            planQuestion = null
            // A dismissal of any length ends the question: nothing goes to the AI and nothing else is touched.
            val dismissed = app.iris.core.EntryCards.isDismissal(input)
            // a long sentence is a new request, not the answer to the question
            val answerLike = org.stypox.dicio.iris.nlu.Fallback.wordCount(input) <= PLAN_ANSWER_WORDS
            if (dismissed) return Reply(if (lang == "de") "Okay, vergessen." else "Okay, forgotten.")
            if (pending == null && answerLike && rounds < 2 && System.currentTimeMillis() - at <= PLAN_QUESTION_MS) {
                val joined = asked + (if (lang == "de") " Antwort auf die Rückfrage: " else " Answer to the question: ") + input
                planWithAi(joined, lang, ::say, org.stypox.dicio.iris.provider.IrisCloudPreferences.aiLevel(context), rounds + 1)?.let { return it }
            }
        }
        // AI use (Settings, AI assistant): the core decides where this sentence goes at the chosen level.
        if (pending == null) aiLevelRoute(input, text, lang, ::say)?.let { return it }

        // The Rust core answers first: timers, reminders, lists, notes, alarms, the clock, undo and its own questions.
        // What it does not claim goes to the services below (weather, calendar, school, calls, the online AI, ...).
        if (pending == null) {
            val before = if (organizer.enabled()) knownIds() else null
            val askedAt = System.currentTimeMillis()
            app.iris.core.CoreBridge.ask(context, input, lang)?.let { r ->
                skill = "core"; netPath = "rust core ${r.skill}/${r.intent}"
                // the answer confirmed a step of a plan and the plan reached a step of the app: run it, and the rest
                if (r.host != null) return drive(r, lang, org.stypox.dicio.iris.provider.IrisCloudPreferences.aiLevel(context))
                val reply = Reply(r.text, ok = r.ok, card = r.entries.takeIf { it.isNotEmpty() }?.let { app.iris.core.EntryCards.card(context, it, lang == "de", r.cardTitle) })
                if (before != null && r.ok && r.skill in setOf("reminder", "lists", "notes")) return organizeNew(reply, before, askedAt, input, lang)
                return reply
            }
        }
        // Backing out works everywhere: whatever the network was waiting for is dropped (a question of the lists has its own, gentler ending).
        if (pending != null && org.stypox.dicio.iris.nlu.Fallback.wordCount(input) <= 4 && app.iris.core.EntryCards.isCancelWord(input)) {
            pending = null; offers = emptyList()
            return Reply(if (lang == "de") "Abgebrochen." else "Cancelled.")
        }
        // Only the explicit tap callback can pick an offer; ordinary text never impersonates a UI selection.
        val picked = selectedOffer
        selectedOffer = null
        offers = emptyList()
        if (picked != null) {
            pending = null
            netPath = "picked reading"; netPlan = "Run ${picked.label}"
            val frame = Clarifier.frame(picked)
            return runStep(frame, picked.text, lang, locale, ::say) ?: Reply(fallbackMessage(Fallback.Plan.Unknown, lang == "de", false), ok = false)
        }

        // The user's own phrases (favorites) are exact data, not language: they run before the network decides.
        if (favoritesList.matches(text.trim().trimEnd('.', '!', '?'))) {
            pending = null
            skill = "favorites"
            val all = favorites.all()
            if (all.isEmpty()) return Reply(say(Situation.FAVORITES_EMPTY))
            val items = all.map { a ->
                ChatCard.Apps.Item(a.name, a.aliases.firstOrNull(), a.target.takeIf { a.type == org.stypox.dicio.iris.shortcuts.UserActionType.OPEN_APP }, a.target.takeIf { a.type == org.stypox.dicio.iris.shortcuts.UserActionType.OPEN_URL })
            }
            val spoken = say(Situation.FAVORITES_LIST, mapOf("items" to all.joinToString(", ") { it.name }))
            return Reply(spoken, card = ChatCard.Apps(items), spoken = spoken, quiet = true)
        }
        if (pending == null) favorites.match(text)?.let { m ->
            skill = "favorite"
            if (!m.action.confirm) return runFavorite(m.action, ::say)
            pending = Pending.RunAction(m.action)
            return Reply(say(Situation.USER_ACTION_CONFIRM, mapOf("action" to m.action.name)))
        }

        return brainTurn(text, lang, locale, ::say, originalInput = input.trim())
    }

    private fun knownIds(): Set<String> = app.iris.local.LocalStore(context).all().map { it.id }.toSet()

    /** A reminder, task, note or list item was just created: the AI may propose a clean title and the right list. */
    private suspend fun organizeNew(reply: Reply, before: Set<String>, askedAt: Long, sentence: String, lang: String): Reply {
        // what this sentence created: new since the question, and created by it (not something that arrived meanwhile)
        val created = app.iris.local.LocalStore(context).all().filter { it.id !in before && it.createdAt >= askedAt - 1_000 }
        if (created.isEmpty()) return reply
        val de = lang == "de"
        val changes = try { organizer.propose(sentence, lang, created) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { emptyList() }
        if (changes.isEmpty()) return reply
        netPlan = "organize ${changes.size}"
        return if (org.stypox.dicio.iris.provider.IrisCloudPreferences.aiOrganizeConfirm(context)) {
            if (pending != null) return reply  // something else is being asked meanwhile: leave the entry as said
            pending = Pending.Organize(changes)
            val ask = if (de) "Soll ich es als ${organizer.summary(changes, true)} speichern?" else "Shall I save it as ${organizer.summary(changes, false)}?"
            reply.copy(text = reply.text + " " + ask, spoken = (reply.spoken ?: reply.text) + " " + ask)
        } else {
            val done = organizer.apply(changes)
            if (done.isEmpty()) return reply
            val told = if (de) "Gespeichert als ${organizer.summary(done, true)}." else "Saved as ${organizer.summary(done, false)}."
            reply.copy(text = reply.text + " " + told, spoken = (reply.spoken ?: reply.text) + " " + told)
        }
    }

    /** "Ordne meine Erinnerungen": a proposal for all open entries of that kind, applied only after a yes. */
    private suspend fun organizeAll(what: String, sentence: String, lang: String): Reply {
        val de = lang == "de"
        skill = "organize"; netPath = "online AI (organize $what)"
        val entries = organizer.entriesFor(what)
        if (entries.isEmpty()) return Reply(if (de) "Da gibt es gerade nichts zu ordnen." else "There is nothing to tidy up right now.")
        val changes = try { organizer.propose(sentence, lang, entries) }
            catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (_: Exception) { route = "ai_failed"; return Reply(if (de) "${providerName()} hat nicht geantwortet. Es bleibt alles, wie es ist." else "${providerName()} did not answer. Everything stays as it is.", ok = false) }
        route = "ai"
        if (changes.isEmpty()) return Reply(if (de) "Ich habe nichts gefunden, das besser benannt oder einsortiert werden müsste." else "I found nothing that needs a better name or list.")
        if (pending != null) return Reply(if (de) "Das ordne ich gleich, beantworte erst meine Frage." else "I will sort that in a moment; answer my question first.", ok = false)
        pending = Pending.Organize(changes)
        return Reply(if (de) "Mein Vorschlag (${changes.size}): ${organizer.summary(changes, true)}. Soll ich das so übernehmen?" else "My proposal (${changes.size}): ${organizer.summary(changes, false)}. Shall I apply it?")
    }

    private val OWN_TOPICS = Regex("(?iu)\\b(wecker|timer|erinner\\w*|termin\\w*|kalender|wetter|stundenplan|stunde|hausaufgabe\\w*|raum|anime|folge|lied|song|musik|anruf\\w*|ruf\\w* an|navig\\w*|aufgabe\\w*|liste|notiz|alarm|reminder|weather|timetable|lesson|homework|calendar|appointment|call|navigate|task|note)\\b")
    private val WEB_REQUEST = Regex("(?iu)\\b(such\\w*|googl\\w*|recherch\\w*|find\\w* heraus|im (?:internet|web|netz)|online|nachschlag\\w*|search|look up|google|find out)\\b")
    private var lastAiAt = 0L
    private val FOLLOW_UP_MS = 5 * 60 * 1000L

    private val favoritesList = Regex("(?iu)^(?:(?:welche|was sind|zeig mir|nenn mir|nenne mir|liste|lies mir)\\s+(?:mir\\s+)?(?:meine\\s+|deine\\s+)?(?:favoriten|favoriten apps|favoriten app|lieblings apps|lieblingsapps|lieblings app|eigenen aktionen|aktionen)(?:\\s+auf|\\s+vor|\\s+habe ich|\\s+hab ich|\\s+gibt es)?|(?:hast|kennst) du meine (?:app )?(?:favoriten|lieblings apps)|what are my (?:favorites|favourites|favorite apps|actions)|show (?:me )?my (?:favorites|favourites|actions)|list my (?:favorites|favourites|actions)|which favorites do i have)$")



    private suspend fun handle(
        intent: RoutedIntent,
        raw: String,
        lang: String,
        locale: Locale,
        say: (Situation, Map<String, String>) -> String,
    ): Reply {
        skill = intent.kind.name.lowercase()
        IrisLog.d("Assistant", "route ${intent.kind} clarification=${intent.clarification}")

        // A weather question without a place uses the saved default (or the only place Breezy shared).
        @Suppress("NAME_SHADOWING")
        val intent = if (intent.kind == IntentKind.WEATHER && intent.clarification == Clarification.PLACE) {
            // The place of the weather question just before wins over the saved default.
            val carried = if (lastTopic.current() == "weather") workingMemory.get("place") else null
            (carried ?: weather.fallbackCity())?.let { intent.copy(place = it, clarification = null) } ?: intent
        } else intent
        if (intent.kind == IntentKind.WEATHER) intent.place?.let { places += it; workingMemory.put("place", it) }
        intent.clarification?.let { c ->
            return when (c) {
                Clarification.TIME -> ask(intent, say(Situation.ASK_TIME, emptyMap()))
                Clarification.DURATION -> ask(intent, say(Situation.ASK_DURATION, emptyMap()))
                Clarification.PLACE, Clarification.PLACE_UNCLEAR -> ask(intent, say(Situation.ASK_PLACE, emptyMap()))
                Clarification.INVALID_TIME -> ask(intent, say(Situation.INVALID_TIME, emptyMap()))
                Clarification.INVALID_DATE -> Reply(say(Situation.INVALID_DATE, emptyMap()), ok = false)
            }
        }
        return when (intent.kind) {
            IntentKind.TIME -> {
                val now = app.iris.skills.ClockFormat.format(context, LocalTime.now(), locale)
                val said = say(Situation.TIME, mapOf("time" to now)).replace(Regex("(?<=[AP]M) Uhr"), "")
                Reply(said, card = ChatCard.Status(StatusKind.TIME, now, LocalDate.now().format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale))), spoken = said, quiet = true)
            }
            IntentKind.DATE -> Reply(
                say(Situation.DATE, mapOf("date" to LocalDate.now().format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale)))),
            )
            IntentKind.ALARM_SET -> {
                val time = intent.time ?: return ask(intent, say(Situation.ASK_TIME, emptyMap()))
                val r = alarms.set(time.hour, time.minute, intent.date?.date?.takeIf { it != LocalDate.now() }, locale)
                IrisLog.d("Assistant", "alarm set ok=${r.ok}")
                if (r.ok) Reply(r.text, card = ChatCard.Status(StatusKind.ALARM, app.iris.skills.ClockFormat.format(context, java.time.LocalTime.of(time.hour, time.minute), locale), intent.date?.date?.takeIf { it != LocalDate.now() }?.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale))))
                else Reply(r.text, false)
            }
            IntentKind.ALARM_NEXT -> alarms.describeNext().let { Reply(it.text, it.ok) }
            IntentKind.ALARM_LIST -> alarms.showAll(locale).let { Reply(it.text, it.ok) }
            // Timers are the Rust core's: a sentence that reaches this point is one the core did not understand.
            IntentKind.TIMER_SET, IntentKind.TIMER_QUERY, IntentKind.TIMER_CANCEL -> notUnderstood(lang)
            IntentKind.WEATHER -> {
                // "Hour by hour": the chart of the next hours the weather app really sent.
                if (intent.date?.period == org.stypox.dicio.iris.nlu.Period.NEXT_HOURS || wantsHourly(raw)) weather.hourly(locale)?.let { hourly ->
                    val say = (if (locale.language == "de") "Der Verlauf der nächsten Stunden in ${hourly.city}." else "The next hours in ${hourly.city}.")
                    return Reply(say, card = hourly, spoken = say, quiet = true)
                }
                val card = weather.card(intent, locale)
                if (card != null) { val say = weather.spoken(card, locale.language != "de"); dialog.remember(org.stypox.dicio.iris.dialog.Entity("weather", card.city, mapOf("period" to card.period, "condition" to card.condition, "temperature" to card.temperature, "range" to card.range.orEmpty(), "rain" to (card.rainChance?.toString().orEmpty())))); Reply(say, card = card, spoken = say, quiet = true) }
                else Reply(weather.answer(intent, locale))
            }
            IntentKind.CALENDAR_QUERY -> when (val r = calendar.agenda(intent, locale)) {
                is CalendarService.Result.Text -> Reply(r.text)
                is CalendarService.Result.Agenda -> {
                    if (r.events.isNotEmpty()) dialog.show(org.stypox.dicio.iris.dialog.ShownList("event", r.events.map { (title, time, allDay) -> org.stypox.dicio.iris.dialog.Entity("event", title, buildMap { time?.let { put("time", it) }; put("allDay", allDay.toString()) }) }, -1))
                    Reply(r.text, card = r.card, spoken = r.text, quiet = true)
                }
                is CalendarService.Result.NeedsPermission -> Reply(r.text, ok = false)
            }
            IntentKind.CALENDAR_CREATE -> advance(CalendarDraft.parse(raw, LocalDate.now()), locale, say)
        }
    }

    private fun wantsHourly(text: String): Boolean = Regex("(?iu)(stündlich|stunde(n)?(verlauf|vorhersage|diagramm)|hourly|hour by hour|nächsten stunden|next (few )?hours)").containsMatchIn(text)

    private fun runFavorite(action: UserAction, say: (Situation, Map<String, String>) -> String): Reply {
        val ok = favorites.run(action)
        IrisLog.d("Assistant", "favorite run ok=$ok")
        return if (ok) Reply(say(Situation.ACTION_SENT, mapOf("action" to action.name)), quiet = true, card = ChatCard.OpenedApp(action.name, action.target.takeIf { action.type == org.stypox.dicio.iris.shortcuts.UserActionType.OPEN_APP }, if (action.type == org.stypox.dicio.iris.shortcuts.UserActionType.OPEN_URL) action.target else null))
        else Reply(say(Situation.ERROR, mapOf("reason" to action.name)), ok = false)
    }

    private fun ask(intent: RoutedIntent, question: String): Reply {
        pending = Pending.Slot(intent)
        return Reply(question)
    }

    // --- dialogs ---------------------------------------------------------------------------------

    /**
     * "What song is this?": Iris recognises nothing itself. The same question starts the external app Audile (found by its name among the installed apps),
     * which listens and shows the result. More recognition apps may be added later.
     */
    private suspend fun songReply(lang: String): Reply {
        val de = lang == "de"
        val installed = favorites.launchableApps().any { it.first.contains("audile", ignoreCase = true) }
        if (!installed) return Reply(
            if (de) "Iris erkennt Lieder nicht selbst. Dafür nutze ich die App Audile, die ist aber auf diesem Handy nicht installiert."
            else "Iris does not recognise songs itself. I use the app Audile for that, but it is not installed on this phone.", ok = false,
        )
        return openApp("Audile", de)
    }

    private fun navigateReply(dest: String, de: Boolean): Reply {
        return try {
            context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("geo:0,0?q=" + android.net.Uri.encode(dest))).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
            Reply(listOf(if (de) "Ich suche $dest in deiner Karten-App." else "Looking up $dest in your maps app.", if (de) "Okay, $dest wird auf der Karte geöffnet." else "Okay, opening $dest on the map.").random())
        } catch (e: Exception) {
            Reply(if (de) "Ich habe keine Karten-App gefunden." else "I could not find a maps app.", ok = false)
        }
    }

    private suspend fun extraReply(cmd: org.stypox.dicio.iris.actions.ExtraCommand, locale: Locale): Reply {
        skill = cmd.kind.name.lowercase()
        if (cmd.kind == org.stypox.dicio.iris.actions.ExtraKind.MUSIC && cmd.text.isNotBlank()) lastMusic = cmd.text
        val text = device.run(cmd, locale)
        val de = locale.language == "de"
        val card: ChatCard? = when (cmd.kind) {
            org.stypox.dicio.iris.actions.ExtraKind.BATTERY -> device.batteryStatus()?.let { (pct, charging) ->
                ChatCard.Status(StatusKind.BATTERY, "$pct %", if (charging) (if (de) "lädt" else "charging") else null, pct / 100f)
            }
            org.stypox.dicio.iris.actions.ExtraKind.CALCULATE -> device.calculation(cmd.text, locale)?.let { (expr, res) ->
                ChatCard.Status(StatusKind.CALCULATION, res, expr)
            }
            else -> null
        }
        return if (card != null) Reply(text, card = card, spoken = text, quiet = true) else Reply(text)
    }

    /**
     * Net-first execution: the network chose [label]; the details come from SlotReader; the function runs on typed input.
     * No made-up sentence is parsed again. Returns null only for a label that has nothing to run.
     */
    /** The step in plain words for functions that talk to something outside the phone; null for instant ones. */
    private fun statusFor(label: String, de: Boolean): String? = when {
        label.startsWith("school_") -> if (de) "Untis wird abgefragt …" else "Asking Untis …"
        label.startsWith("weather") || label == "day_overview" -> if (de) "Wetterdaten werden abgerufen …" else "Fetching the weather …"
        label.startsWith("anime_") -> if (de) "Anime-Tracker wird abgefragt …" else "Asking the anime tracker …"
        label.startsWith("calendar_") -> if (de) "Kalender wird durchsucht …" else "Searching the calendar …"
        label.startsWith("tasks_") -> if (de) "Aufgaben werden geladen …" else "Loading tasks …"
        label == "translate" -> if (de) "Übersetzung wird erstellt …" else "Translating …"
        label == "lyrics" -> if (de) "Liedtext wird gesucht …" else "Looking up the lyrics …"
        label == "song_recognize" -> if (de) "Lied wird erkannt …" else "Recognising the song …"
        label == "navigation" -> if (de) "Route wird vorbereitet …" else "Preparing the route …"
        else -> null
    }

    private fun providerName(): String = when (org.stypox.dicio.iris.provider.IrisCloudPreferences.provider(context)) {
        org.stypox.dicio.iris.provider.CloudProviderId.LUMO -> "Lumo"
        org.stypox.dicio.iris.provider.CloudProviderId.OPENROUTER -> "OpenRouter"
        org.stypox.dicio.iris.provider.CloudProviderId.CUSTOM -> "dein KI-Server"
        org.stypox.dicio.iris.provider.CloudProviderId.VENICE -> "Venice AI"
    }

    private suspend fun runFrame(frame: org.stypox.dicio.iris.dialog.Frame, text: String, lang: String, locale: Locale, say: (Situation, Map<String, String>) -> String): Reply? {
        val label = frame.label
        val de = lang == "de"
        statusFor(label, de)?.let { status.value = it }
        fun extra(kind: org.stypox.dicio.iris.actions.ExtraKind, t: String) = org.stypox.dicio.iris.actions.ExtraCommand(kind, t)
        org.stypox.dicio.iris.nlu.SlotReader.flashlight(label)?.let { on -> skill = "flashlight"; return flashlightReply(on, lang, locale) }
        // "My next appointment": only the next one, not the whole day.
        if (label == "calendar_query" && frame.heads["fut"] == "next") {
            skill = "calendar"
            return when (val r = calendar.nextAppointment(locale)) {
                is CalendarService.Result.Text -> Reply(r.text)
                is CalendarService.Result.Agenda -> {
                    if (r.events.isNotEmpty()) dialog.show(org.stypox.dicio.iris.dialog.ShownList("event", r.events.map { (title, time, allDay) -> org.stypox.dicio.iris.dialog.Entity("event", title, buildMap { time?.let { put("time", it) }; put("allDay", allDay.toString()) }) }, 0))
                    Reply(r.text, card = r.card, spoken = r.text, quiet = true)
                }
                is CalendarService.Result.NeedsPermission -> Reply(r.text, ok = false)
            }
        }
        // Several days of weather (week overview, next rainy / sunny day, rainy / sunny days): the network said so with the head "wx".
        if (label == "weather" && frame.heads["wx"] != null) frame.routed?.let { r0 ->
            skill = "weather"
            val carried = if (r0.place == null) (weather.fallbackCity()) else null
            val r = if (carried != null) r0.copy(place = carried, clarification = null) else r0
            r.place?.let { places += it; workingMemory.put("place", it) }
            val w = weather.week(r, frame.heads.getValue("wx"), locale)
            if (w.ok) dialog.show(org.stypox.dicio.iris.dialog.ShownList("weatherday", w.days, -1))
            return Reply(w.text, ok = w.ok, card = w.card, spoken = w.text)
        }
        frame.routed?.let { return handle(it, text, lang, locale, say) }
        frame.untis?.let { request0 ->
            skill = "untis"
            // Homework / exams / room for ONE subject: named in the sentence, the lesson on screen, or (homework) the next lesson; the network says which.
            val hint = subjectHint(frame, text, locale)
            val request = if (hint != null) request0.copy(subjectHint = hint) else request0
            if (frame.heads["tt"] != null && label in setOf("school_timetable", "school_next_lesson", "school_room")) timetableQuery(frame.heads, text, de, locale)?.let { return it }
            val a = untis.answerStructured(request, locale)
            a.shown?.let { dialog.show(it) }
            return if (a.card != null) Reply(a.text, card = a.card, spoken = a.spoken, quiet = true) else Reply(a.text, ok = a.spoken != null, spoken = a.spoken)
        }
        return when (label) {
            "day_overview" -> { skill = "overview"
                val request = org.stypox.dicio.iris.chat.OverviewRequest(org.stypox.dicio.iris.nlu.SlotReader.wantsTomorrow(text))
                val spoken = overview.speak(request, locale)
                // The same panel as on the start screen, for the day asked about; the full text is what is read aloud.
                val glance = runCatching { overview.glance(locale, request.day(LocalDate.now())) }.getOrNull()
                if (glance != null && (glance.weather != null || glance.events != null || glance.nextAlarm != null || glance.weatherNotice != null)) Reply(spoken, card = ChatCard.Overview(glance), spoken = spoken, quiet = true)
                else Reply(spoken) }
            "battery" -> extraReply(extra(org.stypox.dicio.iris.actions.ExtraKind.BATTERY, ""), locale).let { r ->
                if (frame.heads["attr"] != "length" || r.card == null) r else {
                    val left = device.batteryTimeLeft(!de) ?: (if (de) "Wie lange der Akku noch hält, sagt Android mir gerade nicht." else "Android does not tell me right now how long the battery will last.")
                    val say = r.text.trimEnd() + " " + left
                    r.copy(text = say, spoken = say, quiet = false)
                }
            }
            "calculator" -> extraReply(extra(org.stypox.dicio.iris.actions.ExtraKind.CALCULATE, org.stypox.dicio.iris.nlu.NetCommands.clean(text)), locale)
            // Browser search and the online AI are separate choices; SearchRoute holds the precedence (named provider, then consented AI, then the saved browser engine).
            "search_web" -> { skill = "search"
                val saved = org.stypox.dicio.iris.actions.SearchProvider.find(context.getSharedPreferences("iris-search", Context.MODE_PRIVATE).getString("engine", null))
                when (val route = org.stypox.dicio.iris.actions.SearchRoute.decide(text, lang, frame.slots["query"], org.stypox.dicio.iris.provider.IrisCloudPreferences.openRouterConsent(context), saved)) {
                    is org.stypox.dicio.iris.actions.SearchRoute.OnlineAi -> askProvider(route.query, lang, say, research = true)
                    is org.stypox.dicio.iris.actions.SearchRoute.Browser -> { netPath = "browser search"; Reply(device.run(org.stypox.dicio.iris.actions.ExtraCommand(org.stypox.dicio.iris.actions.ExtraKind.SEARCH, route.query, route.provider), locale)) }
                } }
            "music_pause" -> extraReply(extra(org.stypox.dicio.iris.actions.ExtraKind.MEDIA, "pause"), locale)
            "music_next" -> extraReply(extra(org.stypox.dicio.iris.actions.ExtraKind.MEDIA, "next"), locale)
            "music_previous" -> extraReply(extra(org.stypox.dicio.iris.actions.ExtraKind.MEDIA, "previous"), locale)
            "music_play" -> org.stypox.dicio.iris.nlu.SlotReader.musicQuery(text)?.let { q -> lastMusic = q; extraReply(extra(org.stypox.dicio.iris.actions.ExtraKind.MUSIC, q), locale) }
                ?: extraReply(extra(org.stypox.dicio.iris.actions.ExtraKind.MEDIA, "play"), locale)
            "open_app" -> { skill = "open_app"; openApp(frame.slots["app"].orEmpty(), de).also { r -> if (r.ok) dialog.remember(org.stypox.dicio.iris.dialog.Entity("app", frame.slots["app"].orEmpty())) } }
            "call" -> { skill = "call"; callRequest(frame.slots["person"].orEmpty(), de) }
            "navigation" -> { skill = "navigation"; navigateReply(frame.slots["dest"].orEmpty(), de) }
            "song_recognize" -> { skill = "song"; songReply(lang) }
            "lyrics" -> { skill = "lyrics"
                val song = frame.slots["song"]?.takeIf { it.isNotBlank() }?.let { app.iris.skills.LyricsCommands.parse(it, lang) ?: app.iris.skills.LyricsCommands.parse("lyrics $it", lang) ?: it } ?: dialog.recent("song")?.title
                if (song == null) Reply(if (de) "Von welchem Lied soll ich den Text suchen?" else "Which song's lyrics should I look up?", ok = false)
                else if (!onlineAllowed()) askOnline(text, de, if (de) "den Titel an genius.com" else "the title to genius.com") else lyricsReply(song, de).also { dialog.remember(org.stypox.dicio.iris.dialog.Entity("song", song)) } }
            "translate" -> { skill = "translation"
                val req = app.iris.skills.TranslationCommands.parse(text, lang)
                if (req == null) Reply(if (de) "Was soll ich übersetzen, und in welche Sprache?" else "What should I translate, and into which language?", ok = false)
                else if (!onlineAllowed()) askOnline(text, de, if (de) "den Text an lingva.ml" else "the text to lingva.ml") else translationReply(req, de) }
            "system_settings" -> { skill = "system"; SystemCommands.parse(text, lang)?.let { Reply(system.run(it, locale)) }
                ?: Reply(if (de) "Welche Einstellung meinst du?" else "Which setting do you mean?", ok = false) }
            // Iris' own lists come first. The Tasks app is only used when the user switched it on in the settings and names it ("in Tasks", "Tasks-App").
            "tasks_list" -> if (!namesTasksApp(text)) notUnderstood(lang) else { skill = "tasks"
                val localTasks = app.iris.skills.TasksOrg(context)
                if (!app.iris.skills.TasksChoice.enabled(context)) localTasks.say(com.anisync.android.R.string.tasks_org_switched_off, locale)
                else if (app.iris.skills.TaskCommands.editsExisting(text)) localTasks.say(com.anisync.android.R.string.tasks_org_edit_unsupported, locale)
                else {
                    val request = app.iris.skills.TaskCommands.read(text) ?: app.iris.skills.TaskReadRequest(null)
                    if (localTasks.installed || request.invalidDate || request.day != null) localTasks.answer(request, locale) else Reply(device.openTasks(!de))
                } }
            "tasks_create" -> { skill = "tasks"
                if (!namesTasksApp(text)) notUnderstood(lang)
                else if (!app.iris.skills.TasksChoice.enabled(context)) app.iris.skills.TasksOrg(context).say(com.anisync.android.R.string.tasks_org_switched_off, locale)
                else Reply(device.run(extra(org.stypox.dicio.iris.actions.ExtraKind.TASK, frame.slots["title"].orEmpty()), locale)) }
            "memory_remember" -> { skill = "memory"
                val fact = frame.slots["fact"]
                if (fact.isNullOrBlank()) Reply(if (de) "Was soll ich mir merken?" else "What should I remember?", ok = false)
                else { MemoryStore.add(context, fact); Reply(say(Situation.MEMORY_SAVED, mapOf("fact" to fact))) } }
            "memory_recall" -> { skill = "memory"
                // answered from the memory on the phone, without a paid request: "Weißt du noch, wie ich heiße?" finds the name
                val doc = MemoryStore.read(context)
                val found = MemoryDoc.recall(doc, text)
                // a specific question with nothing on it: say so, do not read out the whole memory
                if (found.isEmpty() && uniffi.iris_ffi.memorySpecific(text) && doc.isNotBlank()) return Reply(if (de) "Dazu habe ich mir nichts gemerkt." else "I have nothing noted about that.")
                val facts = found.ifEmpty { MemoryDoc.bullets(doc).map { it.substringAfter(": ") } }
                Reply(if (facts.isEmpty()) say(Situation.MEMORY_EMPTY, emptyMap()) else say(Situation.MEMORY_RECALL, mapOf("facts" to facts.joinToString("; ")))) }
            "joke" -> { skill = "joke"
                val asked = Regex("(?iu)\\b(?:in|auf)\\s+(\\p{L}+)\\s*$").find(text.trim().trimEnd('.', '!', '?'))?.groupValues?.get(1)?.let { app.iris.skills.TranslationCommands.languageCode(it) }
                val l = asked?.takeIf { it == "de" || it == "en" } ?: lang
                PersonaDefaults.pack(l).render(Situation.SMALLTALK_JOKE, emptyMap())?.let { Reply(it) } }
            "smalltalk_greeting", "smalltalk_howareyou", "smalltalk_thanks", "smalltalk_farewell", "smalltalk_identity", "smalltalk_help", "smalltalk_compliment",
            "smalltalk_love", "smalltalk_insult", "smalltalk_feeling_bad", "smalltalk_feeling_good" -> {
                skill = "smalltalk"
                // a real conversation goes to the online AI (with the memory); set phrases keep Iris's own answer
                if (org.stypox.dicio.iris.provider.IrisCloudPreferences.openRouterConsent(context) && org.stypox.dicio.iris.provider.IrisCloudPreferences.conversationsToAi(context) && Fallback.conversation(label, text))
                    return askProvider(text, lang, say).also { netPath = "online AI (conversation)" }
                val kind = when (label) {
                    "smalltalk_greeting" -> org.stypox.dicio.iris.chat.ChatKind.GREETING
                    "smalltalk_howareyou" -> org.stypox.dicio.iris.chat.ChatKind.HOW_ARE_YOU
                    "smalltalk_thanks" -> org.stypox.dicio.iris.chat.ChatKind.THANKS
                    "smalltalk_farewell" -> org.stypox.dicio.iris.chat.ChatKind.FAREWELL
                    "smalltalk_identity" -> org.stypox.dicio.iris.chat.ChatKind.INTRO
                    "smalltalk_help" -> org.stypox.dicio.iris.chat.ChatKind.HELP
                    "smalltalk_compliment" -> org.stypox.dicio.iris.chat.ChatKind.COMPLIMENT
                    "smalltalk_love" -> org.stypox.dicio.iris.chat.ChatKind.LOVE
                    "smalltalk_insult" -> org.stypox.dicio.iris.chat.ChatKind.INSULT
                    "smalltalk_feeling_bad" -> org.stypox.dicio.iris.chat.ChatKind.MOOD_BAD
                    else -> org.stypox.dicio.iris.chat.ChatKind.MOOD_GOOD
                }
                Reply(say(kind.situation, emptyMap()))
            }
            // Chatter without a canned answer of its own: the online AI if allowed, otherwise a friendly acknowledgement.
            "smalltalk" -> { skill = "smalltalk"
                if (org.stypox.dicio.iris.provider.IrisCloudPreferences.openRouterConsent(context) && org.stypox.dicio.iris.provider.IrisCloudPreferences.conversationsToAi(context) && Fallback.conversation(label, text)) askProvider(text, lang, say)
                else say(Situation.SMALLTALK_ACK, emptyMap()).takeIf { it.isNotBlank() }?.let { Reply(it) } }
            "anime_airing", "anime_next", "anime_behind", "anime_title", "anime_changes" -> { skill = "tracker"
                val a = when (label) {
                    "anime_next" -> tracker.nextAnswer(locale)
                    "anime_behind" -> tracker.behindAnswer(locale)
                    "anime_changes" -> tracker.changesAnswer(locale)
                    "anime_title" -> tracker.titleAnswer(frame.slots["title"] ?: org.stypox.dicio.iris.nlu.NetCommands.clean(text), locale)
                    else -> {
                        val today = LocalDate.now()
                        val from = frame.slots["from"]?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: today
                        val to = frame.slots["to"]?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: from.plusDays(1)
                        tracker.calendarAnswer(from, to, frame.slots["scope"] == "all", animeDayLabel(from, to, today, de), locale, upcomingOnly = frame.slots["fut"] == "upcoming")
                    }
                }
                a.shown?.let { dialog.show(it) }
                Reply(a.text, a.ok, a.card, a.spoken) }
            "anime_progress", "anime_status", "anime_refresh" -> { skill = "tracker"; animeWrite(frame, text, de) }
            else -> null
        }
    }

    /** The subject a school question is about: spelled as the school spells it. Null = all subjects. */
    private suspend fun subjectHint(frame: org.stypox.dicio.iris.dialog.Frame, text: String, locale: Locale): String? {
        val today = LocalDate.now()
        val h = frame.heads
        return when {
            h["src_subject"] == "ctx" -> dialog.shownFresh()?.takeIf { it.type == "lesson" }?.let { l -> l.items.getOrNull(l.focus)?.title } ?: dialog.recent("lesson")?.title
            h["src_subject"] == "utt" -> {
                val subjects = untis.slotsBetween(today, today.plusDays(13), locale).first?.map { it.subject }?.distinct().orEmpty()
                org.stypox.dicio.iris.dialog.SubjectMatch.find(text, subjects) ?: text
            }
            frame.label == "school_homework" && (h["fut"] == "next" || h["nav"] == "after") -> {
                val now = java.time.LocalDateTime.now()
                untis.slotsBetween(today, today.plusDays(7), locale).first?.firstOrNull { !it.cancelled && it.date.atTime(it.start).isAfter(now) }?.subject
            }
            else -> null
        }
    }

    private fun flashlightReply(on: Boolean, lang: String, locale: Locale): Reply {
        val said = system.flashlight(if (on) SystemService.Flashlight.On else SystemService.Flashlight.Off, locale)
        val pack = PersonaDefaults.pack(lang)
        val onOk = pack.responses[Situation.FLASHLIGHT_ON]?.contains(said) == true
        val offOk = pack.responses[Situation.FLASHLIGHT_OFF]?.contains(said) == true
        return if (onOk || offOk) Reply(said, card = ChatCard.Status(if (onOk) StatusKind.FLASHLIGHT_ON else StatusKind.FLASHLIGHT_OFF, said), spoken = said, quiet = true) else Reply(said, ok = false)
    }

    /** "heute", "gestern", "am Freitag" or "vom 3. bis 9. November": the days of an anime calendar question as said. */
    private fun animeDayLabel(from: LocalDate, to: LocalDate, today: LocalDate, de: Boolean): String {
        if (to.isAfter(from.plusDays(1))) {
            val f = java.time.format.DateTimeFormatter.ofPattern("d. MMM", if (de) Locale.GERMAN else Locale.ENGLISH)
            return if (de) "vom ${from.format(f)} bis ${to.minusDays(1).format(f)}" else "from ${from.format(f)} to ${to.minusDays(1).format(f)}"
        }
        return when (from) {
            today -> if (de) "heute" else "today"
            today.plusDays(1) -> if (de) "morgen" else "tomorrow"
            today.plusDays(2) -> if (de) "übermorgen" else "the day after tomorrow"
            today.minusDays(1) -> if (de) "gestern" else "yesterday"
            today.minusDays(2) -> if (de) "vorgestern" else "the day before yesterday"
            else -> (if (de) "am " else "on ") + from.format(java.time.format.DateTimeFormatter.ofPattern(if (de) "EEEE, d. MMMM" else "EEEE, MMMM d", if (de) Locale.GERMAN else Locale.ENGLISH))
        }
    }

    /**
     * Changing the anime list: only with the switch on, Android's permission given, the tracker's version able, and a yes from the user for exactly
     * this change. The tracker receives the show's number and one value; titles and account data never leave Iris.
     */
    private suspend fun animeWrite(frame: org.stypox.dicio.iris.dialog.Frame, text: String, de: Boolean): Reply {
        tracker.writeBlocker()?.let { return Reply(app.iris.skills.TrackerContract.refusal(it, de), ok = false) }
        if (frame.label == "anime_refresh") {
            pending = Pending.ConfirmAction(app.iris.skills.TrackerContract.Action.Refresh, "")
            return Reply(app.iris.skills.TrackerContract.describe(app.iris.skills.TrackerContract.Action.Refresh, "", de))
        }
        val list = tracker.watchingList()
        var item: app.iris.skills.WatchingItem? = null
        // 1. A show pointed at in the list just shown ("the second one").
        dialog.shownFresh()?.takeIf { it.type == "anime" }?.let { shown ->
            org.stypox.dicio.iris.dialog.ListTalk.detect(text, shown.items)?.let { ask ->
                org.stypox.dicio.iris.dialog.ListTalk.target(ask, shown)?.let { i -> item = list.firstOrNull { it.id.toString() == shown.items[i].attrs["id"] } }
            }
        }
        // 2. A spoken title, matched forgivingly against the user's own list.
        if (item == null) frame.slots["title"]?.let { q ->
            app.iris.skills.FuzzyTitle.best(q, list.flatMap { listOfNotNull(it.english, it.romaji) })?.let { best -> item = list.firstOrNull { it.english == best || it.romaji == best } }
        }
        // 3. The show talked about last.
        if (item == null) dialog.recent("anime")?.let { e -> item = list.firstOrNull { it.id.toString() == e.attrs["id"] } }
        val target = item ?: run {
            pending = Pending.Fill(frame, "title")
            return Reply(if (de) "Welchen Anime meinst du?" else "Which show do you mean?", ok = false)
        }
        val action = if (frame.label == "anime_progress") {
            val next = frame.slots["episode"]?.toIntOrNull() ?: (target.progress + (frame.slots["delta"]?.toIntOrNull() ?: 1))
            app.iris.skills.TrackerContract.Action.SetProgress(target.id, next)
        } else app.iris.skills.TrackerContract.Action.SetStatus(target.id, frame.slots["status"] ?: return Reply(app.iris.skills.TrackerContract.refusal("bad_status", de), ok = false))
        app.iris.skills.TrackerContract.check(action, target, target.total)?.let { return Reply(app.iris.skills.TrackerContract.refusal(it, de), ok = false) }
        pending = Pending.ConfirmAction(action, target.title)
        return Reply(app.iris.skills.TrackerContract.describe(action, target.title, de))
    }

    /** Reminder data and delivery belong to Iris; task integrations remain separate. */
    /** True when the sentence asks for the Tasks app itself rather than for a list or an entry. */
    private fun namesTasksApp(text: String) = Regex("(?iu)\\b(?:tasks(?:[ .-]?org)?|tasks-?app|aufgaben-?app)\\b").containsMatchIn(text)

    private suspend fun continueDialog(
        open: Pending, op: String, input: String, lang: String, locale: Locale,
        say: (Situation, Map<String, String>) -> String,
    ): Reply? {
        val yes = op == "op_confirm"; val no = op == "op_deny"; val answer = op == "op_answer"; val pick = op == "op_pick"
        fun cancelled() = Reply(say(Situation.DIALOG_CANCELLED, emptyMap()))
        val de = lang == "de"
        return when (open) {
            is Pending.Slot -> if (no) cancelled() else if (answer) org.stypox.dicio.iris.dialog.SlotFill.apply(open.intent, input)?.let { handle(it, input, lang, locale, say) } else null
            is Pending.Draft -> if (no) cancelled() else if (!answer) null else {
                val d = open.draft
                val n = Normalizer.normalize(input)
                val parsed = CalendarDraft.parse(input, LocalDate.now())
                val updated = when {
                    d.date == null -> DateExtractor.extract(n, LocalDate.now()).takeUnless { it.invalid }?.slot?.date
                        ?.let { d.copy(date = it, time = d.time ?: parsed.time, title = d.title ?: parsed.title) }
                    d.time == null -> TimeExtractor.extract(n).takeUnless { it.invalid || it.ambiguous }?.time
                        ?.let { d.copy(time = it, title = d.title ?: parsed.title) }
                    else -> (parsed.title ?: input.trim()).takeIf { it.isNotBlank() && it.length <= 120 }?.let { d.copy(title = it) }
                }
                updated?.let { advance(it, locale, say) }
            }
            is Pending.Choose -> if (no) cancelled() else if (!pick) null else
                org.stypox.dicio.iris.dialog.PickTalk.pick(input, open.calendars.map { org.stypox.dicio.iris.dialog.Entity("calendar", it.name) })
                    ?.let { confirmation(open.draft, open.calendars[it], open.start, open.zone(), locale, say) }
            is Pending.ConfirmAction -> if (yes) {
                val err = tracker.perform(open.action)
                Reply(
                    if (err != null) app.iris.skills.TrackerContract.refusal(err, de) else when (val a = open.action) {
                        is app.iris.skills.TrackerContract.Action.SetProgress -> if (de) "Gesendet: „${open.title}“ auf Folge ${a.progress}. Kiyori führt es selbst aus, schau bei Gelegenheit dort nach." else "Sent: “${open.title}” to episode ${a.progress}. The tracker carries it out itself; check there when convenient."
                        is app.iris.skills.TrackerContract.Action.SetStatus -> if (de) "Gesendet: „${open.title}“ auf ${app.iris.skills.TrackerContract.statusWord(a.status, true)}. Kiyori führt es selbst aus, schau bei Gelegenheit dort nach." else "Sent: “${open.title}” to ${app.iris.skills.TrackerContract.statusWord(a.status, false)}. The tracker carries it out itself; check there when convenient."
                        app.iris.skills.TrackerContract.Action.Refresh -> if (de) "Ich habe Kiyori gebeten zu aktualisieren. Das kann etwas dauern; frag danach noch einmal." else "I asked the tracker to refresh. That can take a moment; ask again afterwards."
                    }, ok = err == null,
                )
            } else if (no) cancelled() else null
            is Pending.Fill -> if (no) cancelled() else if (!answer || input.length > 120) null else {
                val value = org.stypox.dicio.iris.nlu.NetCommands.clean(input).takeIf { it.length >= 2 }
                val frame = open.frame.copy(slots = open.frame.slots + (open.slot to (value ?: input.trim())))
                skill = ""
                runFrame(frame, input, lang, locale, say)?.also { if (it.ok) dialog.done(frame, it.text) }
            }
            is Pending.Choose2 -> if (no) cancelled() else {
                val i = when {
                    yes -> 0
                    pick -> org.stypox.dicio.iris.dialog.PickTalk.pick(input, listOf(open.first, open.second).map { org.stypox.dicio.iris.dialog.Entity("function", Fallback.name(it, de)) })
                    else -> null
                }
                i?.let { n ->
                    val label = if (n == 0) open.first else open.second
                    val frame = org.stypox.dicio.iris.dialog.FrameBuilder.fill(org.stypox.dicio.iris.dialog.FrameBuilder.build(label, open.text), dialog)
                    runStep(frame, open.text, lang, locale, say) ?: Reply(fallbackMessage(Fallback.Plan.Unknown, de, false), ok = false)
                }
            }
            is Pending.Online -> if (yes) { setOnlineAllowed(true); respondInternal(open.rerun) } else if (no) cancelled() else null
            is Pending.AppChoose -> if (no) cancelled() else if (!pick) null else
                org.stypox.dicio.iris.dialog.PickTalk.pick(input, open.apps.map { org.stypox.dicio.iris.dialog.Entity("app", it.first) })?.let { index ->
                    val chosen = open.apps[index]
                    openChosenApp(chosen.first, chosen.second, de).also { if (it.ok) app.iris.skills.AppMatch.learn(context, open.heard, chosen.first) }
                }
            is Pending.CallChoose -> if (no) cancelled() else if (!pick) null else
                org.stypox.dicio.iris.dialog.PickTalk.pick(input, open.entries.map { org.stypox.dicio.iris.dialog.Entity("contact", it.name, mapOf("label" to it.label.orEmpty())) })
                    ?.let { callEntry(open.entries[it], de) }
            is Pending.RunAction -> if (yes) runFavorite(open.action, say) else if (no) cancelled() else null
            is Pending.Confirm -> if (yes) save(open, locale, say) else if (no) cancelled() else null
            is Pending.Organize -> if (yes) {
                val done = organizer.apply(open.changes)
                skill = "organize"
                Reply(if (done.isEmpty()) (if (de) "Die Einträge gibt es nicht mehr, ich habe nichts geändert." else "Those entries are gone, I changed nothing.")
                    else if (de) "Erledigt: ${organizer.summary(done, true)}." else "Done: ${organizer.summary(done, false)}.")
            } else if (no) Reply(if (de) "Okay, ich lasse es so, wie es ist." else "Okay, I leave it as it is.") else null
        }
    }

    private fun Pending.Choose.zone(): ZoneId = ZoneId.systemDefault()

    private suspend fun advance(draft: CalendarDraft, locale: Locale, say: (Situation, Map<String, String>) -> String): Reply {
        val en = locale.language != "de"
        if (draft.invalid) return Reply(
            if (en) "The date, time or duration is not clearly valid. The appointment was not saved."
            else "Datum, Uhrzeit oder Dauer sind nicht eindeutig gültig. Der Termin wurde nicht gespeichert.", ok = false,
        )
        val missing = when {
            draft.date == null -> Situation.CALENDAR_ASK_DATE
            draft.time == null -> Situation.ASK_TIME
            draft.title == null -> Situation.CALENDAR_ASK_TITLE
            else -> null
        }
        if (missing != null) { pending = Pending.Draft(draft); return Reply(say(missing, emptyMap())) }

        if (!calendar.canWrite) return Reply(
            if (en) "I need permission to write to your calendar. Allow it in Settings, Skills."
            else "Ich brauche die Erlaubnis, in deinen Kalender zu schreiben. Erlaube sie unter Einstellungen, Fähigkeiten.", ok = false,
        )
        val zone = ZoneId.systemDefault()
        val start = org.stypox.dicio.iris.alarm.AlarmPlan.resolve(draft.date!!, draft.time!!, ZonedDateTime.now(zone))
            ?: return Reply(
                if (en) "That start time is in the past or unclear because of a clock change."
                else "Diese Startzeit liegt in der Vergangenheit oder ist durch die Zeitumstellung nicht eindeutig.", ok = false,
            )
        val calendars = try { calendar.writableCalendars() } catch (_: Exception) {
            return Reply(if (en) "Calendars could not be read." else "Die Kalender konnten nicht gelesen werden.", ok = false)
        }
        if (calendars.isEmpty()) return Reply(
            if (en) "There is no writable visible calendar." else "Es ist kein beschreibbarer, eingeblendeter Kalender vorhanden.", ok = false,
        )
        if (calendars.size == 1) return confirmation(draft, calendars.single(), start, zone, locale, say)
        pending = Pending.Choose(draft, calendars, start)
        return Reply(say(Situation.CALENDAR_CHOOSE, mapOf("choices" to calendars.mapIndexed { i, c -> "${i + 1}: ${c.name}" }.joinToString(". "))))
    }

    private fun confirmation(
        draft: CalendarDraft, cal: DeviceCalendar, start: Instant, zone: ZoneId, locale: Locale,
        say: (Situation, Map<String, String>) -> String,
    ): Reply {
        pending = Pending.Confirm(draft, cal, start, zone)
        val date = draft.date!!.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale))
        val end = start.plusSeconds(draft.minutes * 60).atZone(zone).format(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT).withLocale(locale))
        return Reply(say(Situation.CALENDAR_CONFIRM, mapOf("title" to draft.title!!, "date" to date, "time" to draft.time.toString(), "end" to end, "calendar" to cal.name)))
    }

    private suspend fun save(c: Pending.Confirm, locale: Locale, say: (Situation, Map<String, String>) -> String): Reply {
        val en = locale.language != "de"
        if (ZoneId.systemDefault() != c.zone || !c.start.isAfter(Instant.now())) return Reply(
            if (en) "The start time changed or has passed. Please ask again." else "Die Startzeit hat sich geändert oder ist vergangen. Bitte frage noch einmal.", ok = false,
        )
        val saved = calendar.create(c.draft, c.calendar, c.start)
        IrisLog.d("Assistant", "calendar create verified=$saved")
        val date = c.draft.date!!.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale))
        return if (saved) Reply(say(Situation.CALENDAR_CREATED, mapOf("title" to c.draft.title!!, "date" to date, "time" to c.draft.time.toString(), "calendar" to c.calendar.name)))
        else Reply(say(Situation.CALENDAR_UNCONFIRMED, mapOf("title" to c.draft.title!!)), ok = false)
    }

    /** Set when the local side could not place the sentence and answered with its own "did not understand" text (see [respondInternal]). */
    private var localGaveUp = false

    /** The canned local answer of a sentence nobody placed; marks that the local side gave up. */
    private fun fallbackMessage(plan: Fallback.Plan, de: Boolean, online: Boolean, last: String? = null): String {
        localGaveUp = true
        return Fallback.message(plan, de, online, last)
    }

    /** A sentence for one of the core's features that the core did not understand: say so instead of guessing. */
    private fun notUnderstood(lang: String): Reply {
        localGaveUp = true
        return Reply(if (lang == "de") "Das habe ich nicht verstanden. Sag es bitte noch einmal anders." else "I did not understand that. Please say it another way.", ok = false)
    }

    private fun durationText(seconds: Int, lang: String): String {
        val h = seconds / 3600; val m = seconds % 3600 / 60; val s = seconds % 60
        val parts = buildList {
            if (h > 0) add(if (lang == "de") "$h Std." else "$h h")
            if (m > 0) add(if (lang == "de") "$m Min." else "$m min")
            if (s > 0 || isEmpty()) add(if (lang == "de") "$s Sek." else "$s s")
        }
        return parts.joinToString(" ")
    }

    /** The one place the planner reaches the provider; tests replace it. */
    internal var planTransport: suspend (system: String, user: String) -> String = { system, user -> CloudBrain.completeText(context, system, user) }

    /** The sentence a planner question was about, when it was asked and how many rounds that took: the next answer completes it. */
    private var planQuestion: Triple<String, Long, Int>? = null

    /** A step of a plan asked its own question here (which contact, which app); the core holds the rest of the plan meanwhile. */
    private var planOnHost = false
    /** Set by the code that completes such a question; only a completed step lets the plan go on. */
    private var planResume = false

    /**
     * "AI use" (Settings, AI assistant). The Rust core decides where a sentence goes at the chosen level (`CoreBridge.route`):
     * a question about earlier turns goes to the assistant AI as text, a long or several-task sentence is planned. Null means
     * "the normal way": level 1, no consent, a simple command, or the AI failed (then nothing is lost).
     */
    private suspend fun aiLevelRoute(input: String, text: String, lang: String, say: (Situation, Map<String, String>) -> String): Reply? {
        val level = org.stypox.dicio.iris.provider.IrisCloudPreferences.aiLevel(context)
        if (level <= 1) return null
        if (!org.stypox.dicio.iris.provider.IrisCloudPreferences.openRouterConsent(context) || !org.stypox.dicio.iris.lumo.LumoPreferences.isEnabled(context)) return null
        return when (app.iris.core.CoreBridge.route(context, level, text, lang)) {
            "talk" -> talkToAi(input, lang, say, level)
            "plan" -> planWithAi(input, lang, say, level, rounds = 0)
            else -> null
        }
    }

    private suspend fun talkToAi(input: String, lang: String, say: (Situation, Map<String, String>) -> String, level: Int): Reply? {
        netPath = "online AI (level $level)"
        val reply = askProvider(input, lang, say)
        if (route == "ai_failed") { route = "local"; reason = ""; netPath = "net"; return null }
        reason = "ai_first_setting"
        return reply
    }

    /**
     * The assistant AI proposes actions in the core's contract, the core validates the whole proposal, and only then does anything
     * happen: every action is said to the engine as a sentence of its own grammar, so the existing skills do the work and report
     * their own outcomes. A question back is a dialogue turn (nothing is created with it); "not a task" goes to the AI as a
     * text question; a rejected proposal changes nothing and the sentence takes the normal local path.
     */
    private suspend fun planWithAi(sentence: String, lang: String, say: (Situation, Map<String, String>) -> String, level: Int, rounds: Int): Reply? {
        val de = lang == "de"
        val system = app.iris.core.CoreBridge.planPrompt(context, lang, sentence) ?: return null
        // What leaves the phone is the tools, the clock and this sentence with what the phone knows to be private replaced (PlannerPrivacy).
        val masked = PlannerPrivacy(context).mask(sentence)
        // The provider could not be reached (timeout, no network, a refusal): nothing was proposed, so nothing is carried out, and the
        // sentence is not read by the local interpretation either: it was handed to the planner because the local reading is not
        // trusted for it. Iris says so and asks to try again.
        val raw = try { planTransport(system, masked.text) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) {
            // No provider is set up (no key, no model, switched off): nothing was sent and the user has no assistant to ask, so Iris
            // works as at the first level. A provider that was set up but did not answer is the case below.
            val unconfigured = when (e) {
                is CloudException -> e.failure == CloudFailure.SETUP || e.failure == CloudFailure.NO_MODEL
                is LumoUnavailable -> e.code == "disabled"
                else -> false
            }
            if (unconfigured) return null
            IrisLog.w("Assistant", "plan transport failed: ${e.javaClass.simpleName}")
            route = "ai"; reason = "ai_first_setting"; netPath = "online AI (plan unreachable: ${e.javaClass.simpleName}${(e as? org.stypox.dicio.iris.provider.CloudException)?.let { " " + it.failure.code }.orEmpty()}, level $level)"
            return Reply(if (de) "Der Online-Dienst hat nicht geantwortet. Ich habe nichts geändert. Sag es bitte gleich noch einmal." else "The online service did not answer. I changed nothing. Please say it again in a moment.", ok = false)
        }
        val outcome = app.iris.core.CoreBridge.planValidate(context, raw, lang) ?: return null
        return when (outcome.optString("kind")) {
            "not_action" -> talkToAi(masked.text, lang, say, level)?.let { r -> r.copy(text = masked.restore(r.text), spoken = r.spoken?.let { masked.restore(it) }) }
            "ask" -> {
                planQuestion = Triple(sentence, System.currentTimeMillis(), rounds)
                route = "ai"; reason = "ai_first_setting"; netPath = "online AI (plan asks for ${outcome.optString("slot")}, level $level)"
                Reply(outcome.getString("question"))
            }
            "actions" -> {
                val first = app.iris.core.CoreBridge.planRun(context, masked.restore(outcome.getJSONArray("actions")), lang)
                    ?: return Reply(if (de) "Ich konnte den Plan nicht ausführen. Ich habe nichts geändert." else "I could not carry out the plan. I changed nothing.", ok = false)
                drive(first, lang, level)
            }
            // Rejected: nothing is carried out, and the sentence does not fall back to the local reading that was the reason for planning.
            else -> {
                IrisLog.d("Assistant", "plan rejected: ${outcome.optString("reason")}")
                route = "ai"; reason = "ai_first_setting"; netPath = "online AI (plan rejected: ${outcome.optString("reason")}, level $level)"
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
    private suspend fun drive(start: app.iris.core.CoreReply, lang: String, level: Int, first: Reply? = null): Reply {
        val de = lang == "de"
        val texts = mutableListOf<String>(); var ok = true; var card: ChatCard? = null
        first?.let { texts += it.text; ok = it.ok; card = it.card }
        var step = start
        var left = 0
        while (true) {
            if (step.text.isNotBlank()) texts += step.text
            ok = ok && step.ok
            step.entries.takeIf { it.isNotEmpty() }?.let { card = app.iris.core.EntryCards.card(context, it, de, step.cardTitle) }
            left = step.left
            val host = step.host ?: break
            planResume = false
            val done = try { hostAct(host, lang) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) {
                IrisLog.w("Assistant", "planned step ${host.action} failed: ${e.javaClass.simpleName}")
                Reply(if (de) "Einen Schritt konnte ich nicht ausführen." else "I could not carry out one step.", ok = false)
            }
            if (done.text.isNotBlank()) texts += done.text
            done.card?.let { card = it }
            ok = ok && done.ok
            if (pending != null) {
                // the step asked the user something itself: the rest waits in the core until that is answered
                app.iris.core.CoreBridge.planWait(); planOnHost = true; planResume = false
                break
            }
            step = app.iris.core.CoreBridge.planContinue(context, done.ok, lang) ?: break
        }
        skill = "core"; route = "ai"; reason = "ai_first_setting"; netPath = "online AI (plan, level $level)"
        return Reply(texts.joinToString("\n"), ok = ok, card = card, spoken = texts.joinToString(" "))
    }

    private fun extra(kind: org.stypox.dicio.iris.actions.ExtraKind, t: String) = org.stypox.dicio.iris.actions.ExtraCommand(kind, t)

    /**
     * A step only this app can carry out, with the values the core checked. Each goes to the code a spoken request would reach, with
     * its permission checks and questions (which contact, which app), so what the user allowed or must confirm still applies.
     */
    private suspend fun hostAct(call: app.iris.core.HostStep, lang: String): Reply {
        val de = lang == "de"
        val locale = if (de) Locale.GERMAN else Locale.ENGLISH
        val a = call.args
        suspend fun media(what: String) = extraReply(extra(org.stypox.dicio.iris.actions.ExtraKind.MEDIA, what), locale)
        return when (call.action) {
            "flashlight.set" -> { skill = "flashlight"; flashlightReply(a.getBoolean("on"), lang, locale) }
            "music.control" -> when (a.getString("action")) {
                "pause" -> media("pause")
                "next" -> media("next")
                "previous" -> media("previous")
                else -> a.optString("query").takeIf { it.isNotBlank() }?.let { q -> lastMusic = q; extraReply(extra(org.stypox.dicio.iris.actions.ExtraKind.MUSIC, q), locale) } ?: media("play")
            }
            "app.open" -> { skill = "open_app"; openApp(a.getString("app"), de) }
            "navigation.start" -> { skill = "navigation"; navigateReply(a.getString("place"), de) }
            "call.start" -> { skill = "call"; callRequest(a.getString("contact"), de) }
            "weather.show" -> {
                skill = "weather"
                val day = a.optString("date").takeIf { it.isNotBlank() }?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: LocalDate.now()
                val intent = RoutedIntent(IntentKind.WEATHER, org.stypox.dicio.iris.nlu.DateSlot(day), a.optString("place").takeIf { it.isNotBlank() })
                val card = weather.card(intent, locale)
                if (card != null) { val say = weather.spoken(card, !de); Reply(say, card = card, spoken = say, quiet = true) } else Reply(weather.answer(intent, locale), ok = false)
            }
            "calendar.show" -> {
                skill = "calendar"
                val day = a.optString("date").takeIf { it.isNotBlank() }?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: LocalDate.now()
                val intent = RoutedIntent(IntentKind.CALENDAR_QUERY, org.stypox.dicio.iris.nlu.DateSlot(day, days = a.optInt("days", 1).coerceIn(1, 14)))
                when (val r = calendar.agenda(intent, locale)) {
                    is CalendarService.Result.Text -> Reply(r.text)
                    is CalendarService.Result.Agenda -> Reply(r.text, card = r.card, spoken = r.text, quiet = true)
                    is CalendarService.Result.NeedsPermission -> Reply(r.text, ok = false)
                }
            }
            "day.overview" -> { skill = "overview"; val say = overview.speak(org.stypox.dicio.iris.chat.OverviewRequest(a.optBoolean("tomorrow")), locale); Reply(say, spoken = say) }
            "battery.show" -> extraReply(extra(org.stypox.dicio.iris.actions.ExtraKind.BATTERY, ""), locale)
            "calculator.compute" -> extraReply(extra(org.stypox.dicio.iris.actions.ExtraKind.CALCULATE, a.getString("expression")), locale)
            "joke.tell" -> { skill = "joke"; PersonaDefaults.pack(lang).render(Situation.SMALLTALK_JOKE, emptyMap())?.let { Reply(it) } ?: Reply("", ok = false) }
            else -> Reply(if (de) "Diesen Schritt kenne ich nicht." else "I do not know that step.", ok = false)
        }
    }

    /** The user dismissed whatever Iris was waiting for (a swipe, the end of the voice conversation): all open questions go, and nothing else. */
    fun cancelOpenQuestion() {
        planQuestion = null; pending = null; offers = emptyList(); planOnHost = false; planResume = false
        app.iris.core.CoreBridge.cancelQuestion()
    }

    private suspend fun askProvider(
        text: String,
        lang: String,
        say: (Situation, Map<String, String>) -> String,
        research: Boolean = false,
    ): Reply {
        val de = lang == "de"
        route = "ai"; reason = "no_local_match"
        // One consent covers whichever provider is chosen: nothing leaves the phone without it.
        if (!org.stypox.dicio.iris.provider.IrisCloudPreferences.openRouterConsent(context) || !org.stypox.dicio.iris.lumo.LumoPreferences.isEnabled(context)) {
            route = "ai_failed"; reason = "ai_off"
            return Reply(notConfigured(de, Unready.OFF), ok = false)
        }
        // A knowledge question with a research AI set up: the strong model answers, the assistant AI only gets a note.
        if (research && CloudBrain.researchEnabled(context)) return askResearch(text, lang)
        lastResearch = null
        return try {
            // Lumo can search the web when its connection offers it; a web request asks for that, and falls back to its own knowledge.
            val wantsWeb = WEB_REQUEST.containsMatchIn(text) || org.stypox.dicio.iris.lumo.LumoClaims.needsCurrentInfo(text)
            suspend fun ask(web: Boolean) = CloudBrain.plan(context, text, lang, emptyList(), SharedTurns.withReceipt(null), persona = "", currentInfo = web, knowledge = true, factual = research || wantsWeb)
            val who = providerName()
            status.value = if (wantsWeb) (if (de) "$who sucht im Web …" else "$who is searching the web …") else (if (de) "Anfrage wird an $who gesendet …" else "Sending the question to $who …")
            val answer = if (wantsWeb) try { ask(true) } catch (e: LumoUnavailable) { if (e.message == "no_search") ask(false) else throw e } else ask(false)
            when (val r = answer) {
                is LumoReply.Text -> {
                    CloudBrain.remember(text, r.text); lastAiAt = System.currentTimeMillis()
                    // memory changes the model proposed: checked in the core, visible on the Memory screen
                    // never from a web search: a page must not be able to write into the user's memory
                    val learned = if (r.memory.isNotBlank() && !wantsWeb && org.stypox.dicio.iris.memory.MemoryContext.learning()) MemoryStore.apply(context, r.memory) else emptyList()
                    val note = learned.filterNot { it.startsWith("−") }.takeIf { it.isNotEmpty() }?.let { if (de) " (Gemerkt: ${it.joinToString("; ")})" else " (Remembered: ${it.joinToString("; ")})" }.orEmpty()
                    Reply(r.text + note, spoken = r.text)
                }
                is LumoReply.Ask -> Reply(when (r.slot) {
                    org.stypox.dicio.iris.lumo.LumoSlot.TIME -> if (de) "Um wie viel Uhr?" else "At what time?"
                    org.stypox.dicio.iris.lumo.LumoSlot.DATE -> if (de) "Für welchen Tag?" else "For which day?"
                    org.stypox.dicio.iris.lumo.LumoSlot.DURATION -> if (de) "Wie lange?" else "For how long?"
                    org.stypox.dicio.iris.lumo.LumoSlot.PLACE -> if (de) "Für welchen Ort?" else "For which place?"
                    org.stypox.dicio.iris.lumo.LumoSlot.TITLE -> if (de) "Wie soll es heißen?" else "What should it be called?"
                    else -> if (de) "Dazu fehlt mir noch eine Angabe." else "I need one more detail for that."
                })
                is LumoReply.Tool -> Reply(
                    if (de) "Das kann ich noch nicht ausführen." else "I cannot do that yet.", ok = false,
                )
            }
        } catch (e: LumoUnavailable) {
            route = "ai_failed"
            IrisLog.d("Assistant", "provider unavailable: ${e.message}")
            Reply(notConfigured(de, when (e.code) { "disabled" -> Unready.OFF; "login" -> Unready.LOGIN; "limit" -> Unready.LIMIT; else -> Unready.UNREACHABLE }), ok = false)
        } catch (e: CloudException) {
            route = "ai_failed"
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

    /** The question last answered by the research AI, for a follow-up such as "und der 18.?". */
    private var lastResearch: String? = null

    /**
     * The research AI answers in a few sentences; nothing else is sent (no app rules, no memory). If it fails, Iris says so
     * honestly and does not hand the question to the weaker assistant model instead.
     */
    private suspend fun askResearch(text: String, lang: String, previous: String? = null): Reply {
        val de = lang == "de"
        route = "ai"; reason = "ai_research"; netPath = "research AI"
        val who = researchName()
        val question = if (previous == null) text else if (de) "$text (Bezug auf die vorige Frage: „$previous“)" else "$text (referring to the previous question: \"$previous\")"
        status.value = if (de) "$who recherchiert …" else "$who is researching …"
        return try {
            val answer = CloudBrain.research(context, question, lang)
            if (org.stypox.dicio.iris.provider.IrisCloudPreferences.provider(context) != org.stypox.dicio.iris.provider.CloudProviderId.LUMO) CloudBrain.noteResearch(question, de)
            lastAiAt = System.currentTimeMillis(); lastResearch = question.take(300)
            Reply(answer)
        } catch (e: kotlinx.coroutines.CancellationException) { throw e
        } catch (e: Exception) {
            route = "ai_failed"; lastResearch = null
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

    private fun researchName(): String = when (org.stypox.dicio.iris.provider.IrisCloudPreferences.researchProvider(context)) {
        org.stypox.dicio.iris.provider.CloudProviderId.LUMO -> "Lumo"
        org.stypox.dicio.iris.provider.CloudProviderId.OPENROUTER -> "OpenRouter"
        org.stypox.dicio.iris.provider.CloudProviderId.CUSTOM -> "dein KI-Server"
        org.stypox.dicio.iris.provider.CloudProviderId.VENICE -> "Venice AI"
        null -> providerName()
    }

    fun launch(pkg: String?, url: String?): Boolean = when {
        pkg != null -> try { context.packageManager.getLaunchIntentForPackage(pkg)?.let { context.startActivity(it.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)); true } ?: false } catch (_: Exception) { false }
        url != null -> try { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)); true } catch (_: Exception) { false }
        else -> false
    }

    private suspend fun openApp(name: String, de: Boolean): Reply {
        val apps = favorites.launchableApps()
        // 1. what this phone learned in the speech training, 2. sounds alike, 3. the ordinary forgiving match.
        val alias = app.iris.skills.AppMatch.alias(context, name)
        val exact = apps.filter { it.first.equals(alias ?: name, true) }
        val scored = apps.map { candidate -> candidate to maxOf(app.iris.skills.FuzzyTitle.score(name, candidate.first), app.iris.skills.AppMatch.soundScore(name, candidate.first) * .97) }.sortedByDescending { it.second }
        val top = scored.firstOrNull()?.second ?: 0.0
        val candidates = if (exact.isNotEmpty()) exact else scored.filter { it.second >= .62 && top - it.second < .07 }.map { it.first }.take(5)
        if (candidates.isEmpty()) return Reply(if (de) "Eine App wie \"$name\" finde ich nicht." else "I cannot find an app like \"$name\".", ok = false)
        if (candidates.size > 1) {
            pending = Pending.AppChoose(name, candidates)
            val prompt = if (de) "Welche App meinst du?" else "Which app do you mean?"
            return Reply(prompt + " " + candidates.mapIndexed { i, app -> "${i + 1}. ${app.first}" }.joinToString(", "), ok = false,
                card = ChatCard.Apps(candidates.map { ChatCard.Apps.Item(it.first, null, it.second, null) }))
        }
        return openChosenApp(candidates.single().first, candidates.single().second, de)
    }

    private suspend fun openChosenApp(best: String, pkg: String, de: Boolean): Reply {
        val said = if (de) listOf("Ich öffne $best.", "Okay, $best.", "Klar, $best kommt.").random() else listOf("Opening $best.", "Okay, $best.", "Sure, $best coming up.").random()
        // Said first: the other app takes the screen (and the voice) the moment it opens.
        announce.tryEmit(said)
        kotlinx.coroutines.delay(1500)
        val ok = launch(pkg, null)
        IrisLog.d("Assistant", "open app ok=$ok")
        val say = if (!ok) (if (de) "$best ließ sich nicht öffnen." else "$best would not open.") else said
        if (ok) planResume = true
        return Reply(say, ok = ok, card = ChatCard.OpenedApp(best, pkg, null), quiet = true, spoken = if (ok) "" else say)
    }

    private var lastMusic: String? = null

    private suspend fun musicFollowUp(text: String, locale: Locale): String? {
        val t = org.stypox.dicio.iris.dialogue.DialogReply.normalize(text)
        val again = Regex("^(?:(?:play |spiel |spiele )?(?:it |that |the song |the music |the track |das lied |den song |es |das )?(?:again|nochmal|noch mal|wieder)|repeat(?: that| it)?|replay|wiederhole(?: das| es)?|von vorn|noch einmal|once more)$").matches(t)
        val different = Regex("^(?:(?:play |spiel |spiele |i want |gib mir |ich will |ich möchte )?(?:a |an |the |einen |ein |noch ein |noch einen )?(?:different|another|other|anderen|anderes|nächsten|next|neuen)\\s*(?:one|song|lied|track|titel)?(?: (?:from|by|for|von|vom|mit) .+)?)$").matches(t)
        val en = locale.language != "de"
        return when {
            again -> lastMusic?.let { device.run(org.stypox.dicio.iris.actions.ExtraCommand(org.stypox.dicio.iris.actions.ExtraKind.MUSIC, it), locale) }
            different && lastMusic != null -> device.run(org.stypox.dicio.iris.actions.ExtraCommand(org.stypox.dicio.iris.actions.ExtraKind.MEDIA, "next"), locale)
            else -> null
        }
    }

    private fun onlineAllowed() = context.getSharedPreferences("iris-online", Context.MODE_PRIVATE).getBoolean("lookups", false)
    private fun setOnlineAllowed(v: Boolean) { context.getSharedPreferences("iris-online", Context.MODE_PRIVATE).edit().putBoolean("lookups", v).apply() }

    private fun askOnline(rerun: String, de: Boolean, what: String): Reply {
        pending = Pending.Online(rerun)
        return Reply(if (de) "Dafür schicke ich $what. Ist das okay? Ich merke mir deine Antwort." else "For that I send $what. Is that okay? I will remember your answer.")
    }

    private suspend fun lyricsReply(song: String, de: Boolean): Reply {
        val l = app.iris.skills.OnlineLookup.lyrics(song)
            ?: return Reply(listOf(
                if (de) "Zu \"$song\" habe ich keinen Liedtext gefunden." else "I found no lyrics for \"$song\".",
                if (de) "Den Text von \"$song\" finde ich gerade nicht." else "I cannot find the lyrics of \"$song\" right now.",
            ).random(), ok = false)
        val said = if (de) "Hier ist der Text von ${l.title} von ${l.artist}." else "Here are the lyrics of ${l.title} by ${l.artist}."
        return Reply(said, card = ChatCard.Lyrics(l.title, l.artist, l.cover, l.text.take(8000)), spoken = said, quiet = true)
    }

    private suspend fun translationReply(req: app.iris.skills.TranslationCommands.Request, de: Boolean): Reply {
        val target = req.target?.let { app.iris.skills.TranslationCommands.languageCode(it) } ?: if (de) "en" else "de"
        val out = app.iris.skills.OnlineLookup.translate(req.text, "auto", target)
            ?: return Reply(if (de) "Die Übersetzung hat gerade nicht geklappt." else "The translation did not work just now.", ok = false)
        val name = app.iris.skills.TranslationCommands.nameOf(target, de)
        val appLang = if (de) "de" else "en"
        return Reply("$name: $out", spoken = if (target == appLang) out else (if (de) "Auf $name heißt das: $out" else "In $name that is: $out"))
    }

    private suspend fun callRequest(who: String, de: Boolean): Reply {
        if (!contacts.permitted) {
            return Reply(
                if (de) "Zum Anrufen brauche ich Zugriff auf deine Kontakte. Du kannst ihn in den Einstellungen unter Fähigkeiten erlauben."
                else "To call someone I need access to your contacts. You can allow it in Settings, Skills.",
                ok = false,
            )
        }
        val found = contacts.find(who)
        if (found.isEmpty()) {
            return Reply(
                listOf(
                    if (de) "Ich habe niemanden gefunden, der wie \"$who\" heißt." else "I could not find anyone named \"$who\".",
                    if (de) "Zu \"$who\" finde ich keinen Kontakt." else "There is no contact like \"$who\".",
                ).random(),
                ok = false,
            )
        }
        if (found.size == 1) return callEntry(found.first(), de)
        pending = Pending.CallChoose(found)
        offeredContacts = found
        dialog.offer(org.stypox.dicio.iris.dialog.Choice("contact", found.map { org.stypox.dicio.iris.dialog.Entity("contact", it.name, mapOf("label" to (it.label ?: ""), "number" to it.number)) }))
        val names = found.mapIndexed { i, e -> "${i + 1}: ${e.name}" + (e.label?.let { " ($it)" } ?: "") }.joinToString(", ")
        val ask = if (de) "Welche Nummer soll ich wählen? $names." else "Which number should I dial? $names."
        return Reply(ask, card = ChatCard.Contacts(found), quiet = true, spoken = ask)
    }

    private var offeredContacts: List<ChatCard.Contacts.Entry> = emptyList()

    private fun callEntry(e: ChatCard.Contacts.Entry, de: Boolean): Reply {
        pending = null
        planResume = true
        val result = contacts.call(e.number)
        val say = when (result) {
            app.iris.skills.ContactsService.CallResult.FAILED -> if (de) "Die Telefon-App hat sich nicht öffnen lassen." else "I could not open the phone app."
            app.iris.skills.ContactsService.CallResult.DIRECT -> if (de) listOf("Ich rufe ${e.name} an.", "${e.name} wird angerufen.").random() else listOf("Calling ${e.name}.", "Dialling ${e.name} now.").random()
            // No call permission: the dialer opens with the number; the settings offer direct calling.
            app.iris.skills.ContactsService.CallResult.DIALER_ERROR -> if (de) "Der direkte Anruf hat nicht geklappt. Ich öffne die Telefon-App mit ${e.name}, du musst noch auf Anrufen drücken."
                else "The direct call did not work. Opening the phone app with ${e.name}: you still have to press call."
            app.iris.skills.ContactsService.CallResult.DIALER -> if (de) "Ich öffne die Telefon-App mit ${e.name}. Du musst noch auf Anrufen drücken. Direktes Anrufen kannst du unter Einstellungen, Fähigkeiten erlauben."
                else "Opening the phone app with ${e.name}. You still have to press call. You can allow direct calling under Settings, Skills."
        }
        return Reply(say, ok = result != app.iris.skills.ContactsService.CallResult.FAILED, card = ChatCard.Contacts(listOf(e)), quiet = true, spoken = say)
    }

    private var lastHint = false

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
}
