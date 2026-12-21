package app.iris.assistant

import android.content.Context
import app.iris.skills.CalendarService
import app.iris.skills.DeviceService
import app.iris.skills.LyricsCommands
import app.iris.skills.OnlineService
import app.iris.skills.OverviewService
import app.iris.skills.SystemService
import app.iris.skills.TaskCommands
import app.iris.skills.TaskReadRequest
import app.iris.skills.TasksChoice
import app.iris.skills.TasksOrg
import app.iris.skills.TranslationCommands
import app.iris.skills.WeatherService
import com.anisync.android.R
import java.time.LocalDate
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import org.stypox.dicio.iris.actions.ExtraCommand
import org.stypox.dicio.iris.actions.ExtraKind
import org.stypox.dicio.iris.actions.SearchProvider
import org.stypox.dicio.iris.actions.SearchRoute
import org.stypox.dicio.iris.agent.PersonaDefaults
import org.stypox.dicio.iris.agent.Situation
import org.stypox.dicio.iris.chat.ChatKind
import org.stypox.dicio.iris.chat.OverviewRequest
import org.stypox.dicio.iris.device.SystemCommands
import org.stypox.dicio.iris.dialog.Entity
import org.stypox.dicio.iris.dialog.Frame
import org.stypox.dicio.iris.dialog.FrameBuilder
import org.stypox.dicio.iris.dialog.ShownList
import org.stypox.dicio.iris.memory.MemoryDoc
import org.stypox.dicio.iris.memory.MemoryStore
import org.stypox.dicio.iris.nlu.Fallback
import org.stypox.dicio.iris.nlu.NetCommands
import org.stypox.dicio.iris.nlu.SlotReader
import org.stypox.dicio.iris.provider.IrisCloudPreferences

/**
 * Net-first execution: the network chose the function (the frame's label); the details come from SlotReader; the function
 * runs on typed input. No made-up sentence is parsed again.
 */
internal class FrameRunner(
    private val context: Context,
    private val conv: Conversation,
    private val log: TurnLog,
    /** What is happening right now, in the user's words; shown while a function talks to something outside the phone. */
    private val status: MutableStateFlow<String?>,
    private val ai: OnlineAi,
    private val phone: PhoneActions,
    private val lookups: OnlineLookups,
    private val intents: IntentAnswers,
    private val school: SchoolAnswers,
    private val anime: AnimeAnswers,
    private val calendarAnswers: CalendarAnswers,
    private val calendar: CalendarService,
    private val weather: WeatherService,
    private val overview: OverviewService,
    private val device: DeviceService,
    private val system: SystemService,
) {
    /** Runs a function: asks for the one missing detail if there is one, otherwise executes and remembers. */
    suspend fun runStep(frame: Frame, text: String, lang: String, locale: Locale, say: Say): Reply? {
        log.skill = ""
        val gap = FrameBuilder.primarySlot(frame.label)?.takeIf { frame.slots[it].isNullOrBlank() && frame.label != "search_web" }
        if (gap != null) { missing(frame.label, lang == "de")?.let { conv.pending = Pending.Fill(frame, gap); return Reply(it, ok = false) } }
        return runFrame(frame, text, lang, locale, say)?.let { done(frame, it) }
    }

    private fun done(frame: Frame, r: Reply): Reply {
        if (r.ok) {
            val dialog = conv.dialog
            dialog.done(frame, r.text)
            frame.slots["person"]?.let { dialog.remember(Entity("contact", it)) }
            frame.slots["song"]?.let { dialog.remember(Entity("song", it)) }
            (frame.slots["dest"] ?: frame.routed?.place)?.let { dialog.remember(Entity("place", it)) }
        }
        return r.copy(spoken = r.spoken ?: r.text.takeIf { it.isNotBlank() })
    }

    /** Where Iris asks for a missing detail ("Who should I call?") and the next sentence fills it. */
    fun missing(label: String, de: Boolean): String? = when (label) {
        "call" -> if (de) "Wen soll ich anrufen?" else "Who should I call?"
        "navigation" -> if (de) "Wohin soll ich dich navigieren?" else "Where should I navigate to?"
        "open_app" -> if (de) "Welche App soll ich öffnen?" else "Which app should I open?"
        "lyrics" -> if (de) "Von welchem Lied soll ich den Text suchen?" else "Which song's lyrics should I look up?"
        "memory_remember" -> if (de) "Was soll ich mir merken?" else "What should I remember?"
        "tasks_create" -> if (de) "Wie soll die Aufgabe heißen?" else "What should the task be called?"
        "translate" -> if (de) "Was soll ich übersetzen, und in welche Sprache?" else "What should I translate, and into which language?"
        else -> null
    }

    /** Runs the function the frame names. Returns null only for a label that has nothing to run. */
    suspend fun runFrame(frame: Frame, text: String, lang: String, locale: Locale, say: Say): Reply? {
        val label = frame.label
        val de = lang == "de"
        statusFor(label, de)?.let { status.value = it }
        SlotReader.flashlight(label)?.let { on -> log.skill = "flashlight"; return phone.flashlightReply(on, lang, locale) }
        // "My next appointment": only the next one, not the whole day.
        if (label == "calendar_query" && frame.heads["fut"] == "next") {
            log.skill = "calendar"
            return calendarAnswers.agendaReply(calendar.nextAppointment(locale), focus = 0)
        }
        // Several days of weather (week overview, next rainy / sunny day, rainy / sunny days): the network said so with the head "wx".
        if (label == "weather" && frame.heads["wx"] != null) frame.routed?.let { r0 ->
            log.skill = "weather"
            val carried = if (r0.place == null) (weather.fallbackCity()) else null
            val r = if (carried != null) r0.copy(place = carried, clarification = null) else r0
            r.place?.let { log.places += it; conv.workingMemory.put("place", it) }
            val w = weather.week(r, frame.heads.getValue("wx"), locale)
            if (w.ok) conv.dialog.show(ShownList("weatherday", w.days, -1))
            return Reply(w.text, ok = w.ok, card = w.card, spoken = w.text)
        }
        frame.routed?.let { return intents.handle(it, text, lang, locale, say) }
        frame.untis?.let { return school.answer(frame, it, text, de, locale) }
        return when (label) {
            "day_overview" -> { log.skill = "overview"
                val request = OverviewRequest(SlotReader.wantsTomorrow(text))
                val spoken = overview.speak(request, locale)
                // The same panel as on the start screen, for the day asked about; the full text is what is read aloud.
                val glance = runCatching { overview.glance(locale, request.day(LocalDate.now())) }.getOrNull()
                if (glance != null && (glance.weather != null || glance.events != null || glance.nextAlarm != null || glance.weatherNotice != null)) Reply(spoken, card = ChatCard.Overview(glance), spoken = spoken, quiet = true)
                else Reply(spoken) }
            "battery" -> phone.extraReply(ExtraKind.BATTERY, "", locale).let { r ->
                if (frame.heads["attr"] != "length" || r.card == null) r else {
                    val left = device.batteryTimeLeft(!de) ?: (if (de) "Wie lange der Akku noch hält, sagt Android mir gerade nicht." else "Android does not tell me right now how long the battery will last.")
                    val said = r.text.trimEnd() + " " + left
                    r.copy(text = said, spoken = said, quiet = false)
                }
            }
            "calculator" -> phone.extraReply(ExtraKind.CALCULATE, NetCommands.clean(text), locale)
            // Browser search and the online AI are separate choices; SearchRoute holds the precedence (named provider, then consented AI, then the saved browser engine).
            "search_web" -> { log.skill = "search"
                val saved = SearchProvider.find(context.getSharedPreferences("iris-search", Context.MODE_PRIVATE).getString("engine", null))
                when (val route = SearchRoute.decide(text, lang, frame.slots["query"], IrisCloudPreferences.openRouterConsent(context), saved)) {
                    is SearchRoute.OnlineAi -> ai.askProvider(route.query, lang, research = true)
                    is SearchRoute.Browser -> { log.netPath = "browser search"; Reply(device.run(ExtraCommand(ExtraKind.SEARCH, route.query, route.provider), locale)) }
                } }
            "music_pause" -> phone.extraReply(ExtraKind.MEDIA, "pause", locale)
            "music_next" -> phone.extraReply(ExtraKind.MEDIA, "next", locale)
            "music_previous" -> phone.extraReply(ExtraKind.MEDIA, "previous", locale)
            "music_play" -> SlotReader.musicQuery(text)?.let { q -> phone.extraReply(ExtraKind.MUSIC, q, locale) }
                ?: phone.extraReply(ExtraKind.MEDIA, "play", locale)
            "open_app" -> { log.skill = "open_app"; phone.openApp(frame.slots["app"].orEmpty(), de).also { r -> if (r.ok) conv.dialog.remember(Entity("app", frame.slots["app"].orEmpty())) } }
            "call" -> { log.skill = "call"; phone.callRequest(frame.slots["person"].orEmpty(), de) }
            "navigation" -> { log.skill = "navigation"; phone.navigateReply(frame.slots["dest"].orEmpty(), de) }
            "song_recognize" -> { log.skill = "song"; phone.songReply(lang) }
            "lyrics" -> { log.skill = "lyrics"
                val song = frame.slots["song"]?.takeIf { it.isNotBlank() }?.let { LyricsCommands.parse(it, lang) ?: LyricsCommands.parse("lyrics $it", lang) ?: it } ?: conv.dialog.recent("song")?.title
                if (song == null) Reply(if (de) "Von welchem Lied soll ich den Text suchen?" else "Which song's lyrics should I look up?", ok = false)
                else if (!lookups.allowed(OnlineService.LYRICS)) lookups.askOnline(text, de, OnlineService.LYRICS, if (de) "den Titel" else "the title") else lookups.lyricsReply(song, de).also { conv.dialog.remember(Entity("song", song)) } }
            "translate" -> { log.skill = "translation"
                val req = TranslationCommands.parse(text, lang)
                if (req == null) Reply(if (de) "Was soll ich übersetzen, und in welche Sprache?" else "What should I translate, and into which language?", ok = false)
                else if (!lookups.allowed(OnlineService.TRANSLATION)) lookups.askOnline(text, de, OnlineService.TRANSLATION, if (de) "den Text" else "the text") else lookups.translationReply(req, de) }
            "system_settings" -> { log.skill = "system"; SystemCommands.parse(text, lang)?.let { Reply(system.run(it, locale)) }
                ?: Reply(if (de) "Welche Einstellung meinst du?" else "Which setting do you mean?", ok = false) }
            // Iris' own lists come first. The Tasks app is only used when the user switched it on in the settings and names it ("in Tasks", "Tasks-App").
            "tasks_list" -> if (!namesTasksApp(text)) conv.notUnderstood(lang) else { log.skill = "tasks"
                val localTasks = TasksOrg(context)
                if (!TasksChoice.enabled(context)) localTasks.say(R.string.tasks_org_switched_off, locale)
                else if (TaskCommands.editsExisting(text)) localTasks.say(R.string.tasks_org_edit_unsupported, locale)
                else {
                    val request = TaskCommands.read(text) ?: TaskReadRequest(null)
                    if (localTasks.installed || request.invalidDate || request.day != null) localTasks.answer(request, locale) else Reply(device.openTasks(!de))
                } }
            "tasks_create" -> { log.skill = "tasks"
                if (!namesTasksApp(text)) conv.notUnderstood(lang)
                else if (!TasksChoice.enabled(context)) TasksOrg(context).say(R.string.tasks_org_switched_off, locale)
                else Reply(device.run(ExtraCommand(ExtraKind.TASK, frame.slots["title"].orEmpty()), locale)) }
            "memory_remember" -> { log.skill = "memory"
                val fact = frame.slots["fact"]
                if (fact.isNullOrBlank()) Reply(if (de) "Was soll ich mir merken?" else "What should I remember?", ok = false)
                else { MemoryStore.add(context, fact); Reply(say(Situation.MEMORY_SAVED, mapOf("fact" to fact))) } }
            "memory_recall" -> { log.skill = "memory"
                // answered from the memory on the phone, without a paid request: "Weißt du noch, wie ich heiße?" finds the name
                val doc = MemoryStore.read(context)
                val found = MemoryDoc.recall(doc, text)
                // a specific question with nothing on it: say so, do not read out the whole memory
                if (found.isEmpty() && uniffi.iris_ffi.memorySpecific(text) && doc.isNotBlank()) return Reply(if (de) "Dazu habe ich mir nichts gemerkt." else "I have nothing noted about that.")
                val facts = found.ifEmpty { MemoryDoc.bullets(doc).map { it.substringAfter(": ") } }
                Reply(if (facts.isEmpty()) say(Situation.MEMORY_EMPTY, emptyMap()) else say(Situation.MEMORY_RECALL, mapOf("facts" to facts.joinToString("; ")))) }
            "joke" -> { log.skill = "joke"
                val asked = Regex("(?iu)\\b(?:in|auf)\\s+(\\p{L}+)\\s*$").find(text.trim().trimEnd('.', '!', '?'))?.groupValues?.get(1)?.let { TranslationCommands.languageCode(it) }
                val l = asked?.takeIf { it == "de" || it == "en" } ?: lang
                PersonaDefaults.pack(l).render(Situation.SMALLTALK_JOKE, emptyMap())?.let { Reply(it) } }
            in SMALLTALK -> {
                log.skill = "smalltalk"
                // a real conversation goes to the online AI (with the memory); set phrases keep Iris's own answer
                if (conversationToAi(label, text)) return ai.askProvider(text, lang).also { log.netPath = "online AI (conversation)" }
                Reply(say(SMALLTALK.getValue(label).situation, emptyMap()))
            }
            // Chatter without a canned answer of its own: the online AI if allowed, otherwise a friendly acknowledgement.
            "smalltalk" -> { log.skill = "smalltalk"
                if (conversationToAi(label, text)) ai.askProvider(text, lang)
                else say(Situation.SMALLTALK_ACK, emptyMap()).takeIf { it.isNotBlank() }?.let { Reply(it) } }
            "anime_airing", "anime_next", "anime_behind", "anime_title", "anime_changes" -> anime.query(frame, text, de, locale)
            "anime_progress", "anime_status", "anime_refresh" -> anime.write(frame, text, de)
            else -> null
        }
    }

    private fun conversationToAi(label: String, text: String): Boolean =
        IrisCloudPreferences.openRouterConsent(context) && IrisCloudPreferences.conversationsToAi(context) && Fallback.conversation(label, text)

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

    /** True when the sentence asks for the Tasks app itself rather than for a list or an entry. */
    private fun namesTasksApp(text: String) = Regex("(?iu)\\b(?:tasks(?:[ .-]?org)?|tasks-?app|aufgaben-?app)\\b").containsMatchIn(text)

    private companion object {
        /** The small-talk functions with a set phrase of Iris's own. */
        val SMALLTALK = mapOf(
            "smalltalk_greeting" to ChatKind.GREETING,
            "smalltalk_howareyou" to ChatKind.HOW_ARE_YOU,
            "smalltalk_thanks" to ChatKind.THANKS,
            "smalltalk_farewell" to ChatKind.FAREWELL,
            "smalltalk_identity" to ChatKind.INTRO,
            "smalltalk_help" to ChatKind.HELP,
            "smalltalk_compliment" to ChatKind.COMPLIMENT,
            "smalltalk_love" to ChatKind.LOVE,
            "smalltalk_insult" to ChatKind.INSULT,
            "smalltalk_feeling_bad" to ChatKind.MOOD_BAD,
            "smalltalk_feeling_good" to ChatKind.MOOD_GOOD,
        )
    }
}
