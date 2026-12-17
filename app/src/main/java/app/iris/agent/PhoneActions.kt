package app.iris.agent

import android.content.Context
import android.content.Intent
import android.net.Uri
import app.iris.assistant.ChatCard
import app.iris.assistant.StatusKind
import app.iris.log.IrisLog
import app.iris.skills.CalendarService
import app.iris.skills.ContactsService
import app.iris.skills.DeviceService
import app.iris.skills.FavoritesService
import app.iris.skills.FuzzyTitle
import app.iris.skills.OverviewService
import app.iris.skills.SystemService
import app.iris.skills.TasksChoice
import app.iris.skills.TasksOrg
import app.iris.skills.TasksOrgResult
import app.iris.skills.TrackerContract
import app.iris.skills.TrackerData
import app.iris.skills.TrackerService
import app.iris.skills.UntisService
import app.iris.skills.WeatherService
import com.anisync.android.R
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Collections
import java.util.Locale
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.stypox.dicio.iris.agent.PersonaDefaults
import org.stypox.dicio.iris.agent.Situation
import org.stypox.dicio.iris.chat.OverviewRequest
import org.stypox.dicio.iris.classic.AlarmActions
import org.stypox.dicio.iris.device.SystemPanel
import org.stypox.dicio.iris.memory.MemoryDoc
import org.stypox.dicio.iris.memory.MemoryStore
import org.stypox.dicio.iris.nlu.DateSlot
import org.stypox.dicio.iris.nlu.IntentKind
import org.stypox.dicio.iris.nlu.RoutedIntent
import org.stypox.dicio.iris.provider.CloudBrain
import org.stypox.dicio.iris.shortcuts.UserAction
import org.stypox.dicio.iris.shortcuts.UserActionType
import org.stypox.dicio.iris.untis.UntisView

/**
 * The phone's own actions, as the assistant's model calls them (`exec = "host"` in the core's actions.toml, `Phone::call`).
 * Each goes to the same service a spoken request reaches, with its permission checks; the model gets plain data back
 * (the contract in iris-core docs/AI_INTEGRATION.md, "What the phone returns") and the app shows its usual card at the same time.
 * An action that needs the user's yes was confirmed by the core before it gets here.
 */
class PhoneActions(context: Context) {
    private val context = context.applicationContext

    /** What the user sees and hears while a turn runs: the start of a long step, a line said before another app takes over. */
    interface Listener {
        fun status(text: String?)
        fun announce(text: String)
    }

    @Volatile var listener: Listener? = null
    /** The language of the current turn ("de" or "en"); the core sends it with the request, the phone's actions answer in it. */
    @Volatile var lang: String = if (Locale.getDefault().language == "de") "de" else "en"
    /** Waits before an app is opened, so the line announcing it is heard first. Tests set it to 0. */
    @Volatile var announceDelayMs = 1500L

    private val cards = Collections.synchronizedList(mutableListOf<ChatCard>())
    /** The choices offered last (apps, contacts, memory entries): a call with exactly one of them picks it. */
    private val offered = Collections.synchronizedMap(mutableMapOf<String, List<String>>())

    private val weather by lazy { WeatherService(this.context) }
    private val calendar by lazy { CalendarService(this.context) }
    private val untis by lazy { UntisService(this.context) }
    private val device by lazy { DeviceService(this.context) }
    private val tracker by lazy { TrackerService(this.context) }
    private val system by lazy { SystemService(this.context) }
    private val favorites by lazy { FavoritesService(this.context) }
    private val contacts by lazy { ContactsService(this.context) }
    private val overview by lazy { OverviewService(this.context, AlarmActions(this.context), weather) }

    /** The cards shown during the turn, in order; the list is emptied. */
    fun takeCards(): List<ChatCard> = synchronized(cards) { cards.toList().also { cards.clear() } }

    private val de get() = lang == "de"
    private val locale get() = if (de) Locale.GERMAN else Locale.ENGLISH
    private fun string(id: Int, vararg args: Any): String =
        context.createConfigurationContext(android.content.res.Configuration(context.resources.configuration).apply { setLocale(locale) }).getString(id, *args)

    /** A favorite the user marked "ask first" waits for a yes, whoever asks for it. */
    fun asksFirst(action: String, args: String): Boolean =
        action == "favorite.run" && runCatching { favorite(JSONObject(args).getString("name")).singleOrNull()?.confirm }.getOrNull() == true

    /** Carries out [action] with the core's checked [args]; never throws. */
    fun call(action: String, args: String): String = try {
        val a = JSONObject(args)
        runBlocking { run(action, a) }.toString()
    } catch (e: Exception) {
        IrisLog.w("Agent", "phone action $action failed: ${e.javaClass.simpleName}")
        error("failed").toString()
    } finally {
        listener?.status(null)
    }

    private fun ok() = JSONObject().put("ok", true)
    private fun error(code: String, message: String? = null) = JSONObject().put("ok", false).put("error", code).apply { message?.let { put("message", it) } }
    private fun ambiguous(kind: String, choices: List<String>): JSONObject {
        offered[kind] = choices
        return error("ambiguous").put("choices", JSONArray(choices))
    }
    private fun show(card: ChatCard?) { card?.let { cards += it } }
    private fun date(a: JSONObject, name: String): LocalDate? = a.optString(name).takeIf { it.isNotBlank() }?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    private fun text(a: JSONObject, name: String): String? = a.optString(name).trim().takeIf { it.isNotBlank() && !a.isNull(name) }
    private fun status(id: Int, vararg args: Any) { listener?.status(string(id, *args)) }

    private suspend fun run(action: String, a: JSONObject): JSONObject = when (action) {
        "flashlight.set" -> flashlight(a.getBoolean("on"))
        "music.control" -> music(a.getString("action"), text(a, "query"))
        "app.open" -> openApp(a.getString("app"))
        "navigation.start" -> navigate(a.getString("place"))
        "call.start" -> call(a.getString("contact"))
        "weather.show" -> weatherDay(date(a, "date"), text(a, "place"))
        "weather.forecast" -> { status(R.string.agent_status_weather); weatherDays(text(a, "place"), a.optInt("days", 7)) }
        "weather.hourly" -> weatherHours(a.optInt("hours", 12))
        "calendar.show" -> { status(R.string.agent_status_calendar); calendarDays(date(a, "date") ?: LocalDate.now(), a.optInt("days", 1)) }
        "calendar.next" -> { status(R.string.agent_status_calendar); calendarNext() }
        "task.show" -> { status(R.string.agent_status_tasks); tasks(date(a, "date"), a.optInt("days", 1)) }
        "day.overview" -> dayOverview(a.optBoolean("tomorrow"))
        "battery.show" -> battery()
        "calculator.compute" -> calculate(a.getString("expression"))
        "joke.tell" -> PersonaDefaults.pack(lang).render(Situation.SMALLTALK_JOKE, emptyMap())?.let { ok().put("text", it) } ?: error("failed")
        "school.next_lesson" -> school(UntisView.NEXT_LESSON, LocalDate.now(), LocalDate.now().plusDays(13), text(a, "subject"))
        "school.timetable" -> (date(a, "date") ?: LocalDate.now()).let { d -> school(UntisView.TIMETABLE, d, d.plusDays(a.optInt("days", 1).coerceAtLeast(1) - 1L), null) }
        "school.homework" -> school(UntisView.HOMEWORK, LocalDate.now(), LocalDate.now().plusDays(a.optInt("days", 7).toLong()), text(a, "subject"))
        "school.exams" -> school(UntisView.EXAMS, LocalDate.now(), LocalDate.now().plusDays(a.optInt("days", 30).toLong()), text(a, "subject"))
        "school.cancelled" -> (date(a, "date") ?: LocalDate.now()).let { d -> school(UntisView.CANCELLED, d, d.plusDays(a.optInt("days", 1).coerceAtLeast(1) - 1L), null) }
        "school.messages" -> school(UntisView.MESSAGES, LocalDate.now(), LocalDate.now(), null)
        "research.ask" -> research(a.getString("question"))
        "anime.airing" -> (date(a, "date") ?: LocalDate.now()).let { d -> animeAiring(d, d.plusDays(a.optInt("days", 1).coerceAtLeast(1).toLong()), a.optBoolean("all")) }
        "anime.next" -> animeNext()
        "anime.behind" -> animeBehind()
        "anime.changes" -> animeChanges()
        "anime.info" -> animeInfo(a.getString("title"))
        "anime.progress" -> animeWrite(a.getString("title")) { TrackerContract.Action.SetProgress(it.id, a.getInt("episode")) }
        "anime.status" -> animeWrite(a.getString("title")) { TrackerContract.Action.SetStatus(it.id, if (a.getString("status") == "watching") "CURRENT" else a.getString("status").uppercase(Locale.ROOT)) }
        "anime.refresh" -> tracker.perform(TrackerContract.Action.Refresh)?.let { error(it, TrackerContract.refusal(it, de)) } ?: ok()
        "lyrics.show" -> lyrics(a.getString("song"))
        "song.recognize" -> recognizeSong()
        "settings.open" -> panel(a.getString("panel"))?.let { p -> if (system.openPanel(p)) ok() else error("failed") } ?: error("unavailable")
        "settings.state" -> panel(a.getString("panel"))?.let { p -> system.state(p)?.let { ok().put("on", it) } } ?: error("unavailable")
        "favorite.list" -> favoriteList()
        "favorite.run" -> favoriteRun(a.getString("name"))
        "memory.remember" -> if (!MemoryStore.useMemory(context)) error("disabled") else { MemoryStore.add(context, a.getString("fact")); ok() }
        "memory.recall" -> memoryRecall(text(a, "about"))
        "memory.forget" -> memoryForget(a.getString("fact"))
        else -> error("unknown_action")
    }

    // ---- the phone ----

    private fun flashlight(on: Boolean): JSONObject {
        val said = system.flashlight(if (on) SystemService.Flashlight.On else SystemService.Flashlight.Off, locale)
        val pack = PersonaDefaults.pack(lang)
        val done = pack.responses[if (on) Situation.FLASHLIGHT_ON else Situation.FLASHLIGHT_OFF]?.contains(said) == true
        if (!done) return error(if (system.hasFlashlight()) "failed" else "unavailable", said)
        show(ChatCard.Status(if (on) StatusKind.FLASHLIGHT_ON else StatusKind.FLASHLIGHT_OFF, said))
        return ok()
    }

    private suspend fun music(what: String, query: String?): JSONObject {
        if (what == "play" && query != null) {
            val intent = Intent(android.provider.MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).putExtra(android.app.SearchManager.QUERY, query)
            // the music app decides what the search finds; Iris only knows that it took the request
            return if (start(intent)) ok().put("confirmed", false) else error("unavailable")
        }
        val r = app.iris.local.DeviceControls(context).media(what, de)
        return if (r.ok) ok().put("confirmed", false) else error("failed", r.text)
    }

    private suspend fun openApp(name: String): JSONObject {
        val apps = favorites.launchableApps()
        val chosen = offered["app"]?.firstOrNull { it.equals(name.trim(), true) }?.let { c -> apps.firstOrNull { it.first == c } }
        val candidates = if (chosen != null) listOf(chosen) else {
            val alias = app.iris.skills.AppMatch.alias(context, name)
            val exact = apps.filter { it.first.equals(alias ?: name, true) }
            val scored = apps.map { it to maxOf(FuzzyTitle.score(name, it.first), app.iris.skills.AppMatch.soundScore(name, it.first) * .97) }.sortedByDescending { it.second }
            val top = scored.firstOrNull()?.second ?: 0.0
            exact.ifEmpty { scored.filter { it.second >= .62 && top - it.second < .07 }.map { it.first }.take(5) }
        }
        if (candidates.isEmpty()) return error("not_found")
        if (candidates.size > 1) {
            show(ChatCard.Apps(candidates.map { ChatCard.Apps.Item(it.first, null, it.second, null) }))
            return ambiguous("app", candidates.map { it.first })
        }
        val (label, pkg) = candidates.single()
        if (chosen != null) app.iris.skills.AppMatch.learn(context, name, label)
        // said first: the other app takes the screen, and the voice, the moment it opens
        listener?.announce(string(R.string.agent_opening, label))
        if (announceDelayMs > 0) kotlinx.coroutines.delay(announceDelayMs)
        val opened = try { context.packageManager.getLaunchIntentForPackage(pkg)?.let { context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true } ?: false } catch (_: Exception) { false }
        if (!opened) return error("failed")
        show(ChatCard.OpenedApp(label, pkg, null))
        return ok().put("app", label)
    }

    private fun navigate(place: String): JSONObject =
        if (start(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(place))))) ok() else error("unavailable")

    private suspend fun call(who: String): JSONObject {
        if (!contacts.permitted) return error("denied")
        val found = contacts.find(who)
        fun label(e: ChatCard.Contacts.Entry) = e.name + (e.label?.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: "")
        // the user picked one of the numbers offered before: exactly that one
        val picked = offered["contact"]?.firstOrNull { it.equals(who.trim(), true) }?.let { c -> found.firstOrNull { label(it) == c } }
        val entry = picked ?: when (found.size) {
            0 -> return error("not_found")
            1 -> found.single()
            else -> { show(ChatCard.Contacts(found)); return ambiguous("contact", found.map(::label)) }
        }
        val result = contacts.call(entry.number)
        show(ChatCard.Contacts(listOf(entry)))
        return when (result) {
            ContactsService.CallResult.FAILED -> error("failed")
            ContactsService.CallResult.DIRECT -> ok().put("contact", label(entry))
            // without the call permission the dialer opens with the number; the user still presses call
            ContactsService.CallResult.DIALER, ContactsService.CallResult.DIALER_ERROR -> ok().put("contact", label(entry)).put("dialer_opened", true)
        }
    }

    private fun battery(): JSONObject {
        val (percent, charging) = device.batteryStatus() ?: return error("unavailable")
        show(ChatCard.Status(StatusKind.BATTERY, "$percent %", if (charging) string(R.string.agent_charging) else null, percent / 100f))
        return ok().put("percent", percent).put("charging", charging).put("time_left", device.batteryTimeLeft(!de) ?: JSONObject.NULL)
    }

    private fun calculate(expression: String): JSONObject {
        val (expr, result) = device.calculation(expression, locale) ?: return error("failed")
        show(ChatCard.Status(StatusKind.CALCULATION, result, expr))
        return ok().put("expression", expr).put("result", result)
    }

    private suspend fun dayOverview(tomorrow: Boolean): JSONObject {
        status(R.string.agent_status_overview)
        val request = OverviewRequest(tomorrow)
        val said = overview.speak(request, locale)
        val glance = runCatching { overview.glance(locale, request.day(LocalDate.now())) }.getOrNull()
        if (glance != null && (glance.weather != null || glance.events != null || glance.nextAlarm != null || glance.weatherNotice != null)) show(ChatCard.Overview(glance))
        return ok().put("text", said)
    }

    private fun panel(id: String): SystemPanel? = SystemPanel.entries.firstOrNull { it.name.equals(id, true) }

    private suspend fun recognizeSong(): JSONObject {
        val audile = favorites.launchableApps().firstOrNull { it.first.contains("audile", ignoreCase = true) } ?: return error("no_app")
        listener?.announce(string(R.string.agent_opening, audile.first))
        if (announceDelayMs > 0) kotlinx.coroutines.delay(announceDelayMs)
        val opened = try { context.packageManager.getLaunchIntentForPackage(audile.second)?.let { context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true } ?: false } catch (_: Exception) { false }
        if (!opened) return error("failed")
        show(ChatCard.OpenedApp(audile.first, audile.second, null))
        return ok().put("app", audile.first)
    }

    private suspend fun lyrics(song: String): JSONObject {
        if (!context.getSharedPreferences("iris-online", Context.MODE_PRIVATE).getBoolean("lookups", false)) return error("denied")
        status(R.string.agent_status_lyrics)
        val l = app.iris.skills.OnlineLookup.lyrics(song) ?: return ok().put("found", false)
        show(ChatCard.Lyrics(l.title, l.artist, l.cover, l.text.take(8000)))
        return ok().put("found", true).put("title", l.title).put("artist", l.artist)
    }

    private fun start(intent: Intent): Boolean = try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true
    } catch (_: RuntimeException) { false }

    // ---- weather ----

    private fun weatherDay(day: LocalDate?, place: String?): JSONObject {
        val intent = RoutedIntent(IntentKind.WEATHER, day?.let { DateSlot(it) }, place)
        val card = weather.card(intent, locale) ?: return error(if (place != null) "not_found" else "unavailable", weather.answer(intent, locale))
        show(card)
        val range = card.range?.split(" / ")
        return ok().put("place", card.city).put("date", (day ?: LocalDate.now()).toString()).put("condition", card.condition)
            .put("temperature", card.temperature).put("low", range?.getOrNull(0) ?: JSONObject.NULL).put("high", range?.getOrNull(1) ?: JSONObject.NULL)
            .put("rain_chance", card.rainChance ?: JSONObject.NULL)
    }

    private fun weatherDays(place: String?, days: Int): JSONObject {
        val json = weather.forecastJson(place, days, locale)
        if (json.optBoolean("ok")) show(weather.week(RoutedIntent(IntentKind.WEATHER, null, place), "week", locale).card)
        return json
    }

    private fun weatherHours(hours: Int): JSONObject {
        val card = weather.hourly(locale, hours.coerceIn(2, 24))
            ?: return error("unavailable", weather.answer(RoutedIntent(IntentKind.WEATHER, null, null), locale))
        show(card)
        return ok().put("place", card.city).put("unit", card.unit).put("hours", JSONArray(card.points.map { p ->
            JSONObject().put("time", p.hour).put("temperature", p.temperature).put("condition", p.kind.name.lowercase(Locale.ROOT)).put("rain_chance", p.rain ?: JSONObject.NULL)
        }))
    }

    // ---- calendar and tasks ----

    private fun eventJson(e: org.stypox.dicio.iris.calendar.DeviceEvent): JSONObject {
        // all-day events are stored at midnight UTC; timed ones in the phone's zone
        val zone = if (e.allDay) java.time.ZoneOffset.UTC else ZoneId.systemDefault()
        val start = Instant.ofEpochMilli(e.begin).atZone(zone); val end = Instant.ofEpochMilli(e.end).atZone(zone)
        return JSONObject().put("date", start.toLocalDate().toString()).put("all_day", e.allDay)
            .put("start", if (e.allDay) JSONObject.NULL else start.toLocalTime().withNano(0).toString().take(5))
            .put("end", if (e.allDay) JSONObject.NULL else end.toLocalTime().withNano(0).toString().take(5))
            .put("title", e.title.ifBlank { string(R.string.agent_untitled) })
    }

    private suspend fun calendarDays(day: LocalDate, days: Int): JSONObject {
        val events = calendar.events(day, days) ?: return error("denied")
        (calendar.agenda(RoutedIntent(IntentKind.CALENDAR_QUERY, DateSlot(day, days = days.coerceIn(1, 14))), locale) as? CalendarService.Result.Agenda)?.let { show(it.card) }
        return ok().put("events", JSONArray(events.map(::eventJson)))
    }

    private suspend fun calendarNext(): JSONObject {
        val now = System.currentTimeMillis()
        val events = calendar.events(LocalDate.now(), 31) ?: return error("denied")
        val next = events.filter { it.end > now || it.allDay }.minByOrNull { it.begin }
        return ok().put("event", next?.let(::eventJson) ?: JSONObject.NULL)
    }

    private suspend fun tasks(day: LocalDate?, days: Int): JSONObject {
        val org = TasksOrg(context)
        if (TasksChoice.enabled(context) && org.installed) {
            return when (val r = org.read(day, days.coerceIn(1, 14))) {
                TasksOrgResult.Missing -> error("no_app")
                TasksOrgResult.Denied -> error("denied")
                TasksOrgResult.Unavailable -> error("unavailable")
                is TasksOrgResult.Ready -> {
                    show(org.answer(app.iris.skills.TaskReadRequest(day, days = days.coerceIn(1, 14)), locale).card)
                    ok().put("tasks", JSONArray(r.tasks.take(30).map { t ->
                        JSONObject().put("title", t.title).put("due", t.due?.let { Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate().toString() } ?: JSONObject.NULL).put("done", t.completed)
                    }))
                }
            }
        }
        val caldav = app.iris.skills.CalDavTasks(context)
        if (!caldav.configured) return error("unavailable")
        return when (val r = caldav.open(30)) {
            // the server's list carries no due dates: the model is told what was read, no more
            is app.iris.skills.TaskResult.Ok -> ok().put("tasks", JSONArray(r.value.map { JSONObject().put("title", it).put("due", JSONObject.NULL).put("done", false) }))
            is app.iris.skills.TaskResult.Failed -> error(if (r.failure == app.iris.skills.TaskFailure.NETWORK) "network" else "failed")
        }
    }

    // ---- school ----

    private suspend fun school(view: UntisView, from: LocalDate, to: LocalDate, subject: String?): JSONObject {
        status(R.string.agent_status_school)
        val r = untis.forAgent(view, from, to, subject, locale)
        show(r.card)
        return r.json
    }

    // ---- research ----

    private suspend fun research(question: String): JSONObject {
        if (!CloudBrain.researchEnabled(context)) return error("unavailable")
        status(R.string.agent_status_research)
        return try {
            ok().put("answer", CloudBrain.research(context, question, lang))
        } catch (e: kotlinx.coroutines.CancellationException) { throw e
        } catch (e: Exception) {
            IrisLog.w("Agent", "research failed: ${e.javaClass.simpleName}")
            error("failed")
        }
    }

    // ---- anime tracker ----

    private fun trackerError(r: TrackerData<*>): JSONObject = error(when (r) {
        TrackerData.NoApp -> "no_app"; TrackerData.NoPermission -> "no_permission"; else -> "unavailable"
    }, tracker.failureText(r, locale))

    private fun at(epoch: Long): String = Instant.ofEpochSecond(epoch).atZone(ZoneId.systemDefault()).toLocalDateTime().withSecond(0).toString()

    private suspend fun animeAiring(from: LocalDate, toExclusive: LocalDate, all: Boolean): JSONObject {
        status(R.string.agent_status_tracker)
        val rows = when (val r = tracker.airingRows(from, toExclusive, all)) { is TrackerData.Ok -> r.value; else -> return trackerError(r) }
        val label = from.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)) +
            if (toExclusive.isAfter(from.plusDays(1))) " – " + toExclusive.minusDays(1).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)) else ""
        if (rows.isNotEmpty()) show(tracker.calendarAnswer(from, toExclusive, all, label, locale).card)
        return ok().put("episodes", JSONArray(rows.take(40).map { JSONObject().put("title", it.title).put("episode", it.episode).put("at", at(it.airingAt)) }))
    }

    private suspend fun animeNext(): JSONObject {
        status(R.string.agent_status_tracker)
        val now = Instant.now()
        val rows = when (val r = tracker.airing(now, now.plusSeconds(14 * 86_400L), true)) { is TrackerData.Ok -> r.value; else -> return trackerError(r) }
        val next = rows.firstOrNull { it.inMyList && (it.listStatus == null || it.listStatus in setOf("CURRENT", "REPEATING")) }
        if (next != null) show(tracker.nextAnswer(locale).card)
        return ok().put("episodes", JSONArray(listOfNotNull(next).map { JSONObject().put("title", it.title).put("episode", it.episode).put("at", at(it.airingAt)) }))
    }

    private suspend fun animeBehind(): JSONObject {
        status(R.string.agent_status_tracker)
        val list = when (val r = tracker.watching()) { is TrackerData.Ok -> r.value; else -> return trackerError(r) }
        val behind = list.filter { it.behindBy > 0 }.sortedByDescending { it.behindBy }
        if (behind.isEmpty() && list.any { it.latestEpisode == null }) return trackerError(TrackerData.CacheMissing)
        if (behind.isNotEmpty()) show(tracker.behindAnswer(locale).card)
        return ok().put("shows", JSONArray(behind.map { JSONObject().put("title", it.title).put("watched", it.progress).put("aired", it.latestEpisode ?: JSONObject.NULL) }))
    }

    private suspend fun animeChanges(): JSONObject {
        status(R.string.agent_status_tracker)
        val list = when (val r = tracker.watching()) { is TrackerData.Ok -> r.value; else -> return trackerError(r) }
        val moved = list.filter { it.previousAiringAt != null && it.nextAiringAt != null && it.previousAiringAt != it.nextAiringAt }
        if (moved.isNotEmpty()) show(tracker.changesAnswer(locale).card)
        return ok().put("changes", JSONArray(moved.map {
            JSONObject().put("title", it.title).put("episode", it.nextEpisode ?: (it.progress + 1)).put("was", at(it.previousAiringAt!!)).put("now", at(it.nextAiringAt!!))
        }))
    }

    private suspend fun animeInfo(query: String): JSONObject {
        status(R.string.agent_status_tracker)
        val list = when (val r = tracker.watching()) { is TrackerData.Ok -> r.value; else -> return trackerError(r) }
        val now = Instant.now()
        val airing = (tracker.airing(now, now.plusSeconds(21 * 86_400L), false) as? TrackerData.Ok)?.value.orEmpty()
        val names = (list.flatMap { listOfNotNull(it.english, it.romaji) } + airing.flatMap { listOfNotNull(it.english, it.romaji) }).distinct()
        val best = FuzzyTitle.best(query, names) ?: return error("not_found")
        val w = list.firstOrNull { it.english == best || it.romaji == best }
        val next = airing.firstOrNull { it.english == best || it.romaji == best }
        show(tracker.titleAnswer(query, locale).card)
        return ok().put("show", JSONObject().put("title", w?.title ?: next?.title ?: best)
            .put("progress", w?.progress ?: JSONObject.NULL).put("total", w?.total ?: JSONObject.NULL)
            .put("status", if (w != null) "watching" else if (next?.inMyList == true) next.listStatus?.lowercase(Locale.ROOT) ?: JSONObject.NULL else "not_in_list")
            .put("next_episode", next?.episode ?: w?.nextEpisode ?: JSONObject.NULL)
            .put("next_at", (next?.airingAt ?: w?.nextAiringAt)?.let(::at) ?: JSONObject.NULL))
    }

    /** A confirmed change of the user's list: the tracker's own switch, permission and rate limit still apply. */
    private suspend fun animeWrite(title: String, action: (app.iris.skills.WatchingItem) -> TrackerContract.Action): JSONObject {
        tracker.writeBlocker()?.let { return error(it, TrackerContract.refusal(it, de)) }
        val list = tracker.watchingList()
        val best = FuzzyTitle.best(title, list.flatMap { listOfNotNull(it.english, it.romaji) })
        val item = list.firstOrNull { it.english == best || it.romaji == best } ?: return error("not_in_list", TrackerContract.refusal("not_in_list", de))
        val change = action(item)
        TrackerContract.check(change, item, item.total)?.let { return error(it, TrackerContract.refusal(it, de)) }
        return tracker.perform(change)?.let { error(it, TrackerContract.refusal(it, de)) } ?: ok().put("title", item.title)
    }

    // ---- favorites ----

    private fun favorite(name: String): List<UserAction> {
        val all = favorites.all()
        val n = name.trim()
        val exact = all.filter { a -> a.name.equals(n, true) || a.aliases.any { it.equals(n, true) } }
        if (exact.isNotEmpty()) return exact
        favorites.match(n)?.let { return listOf(it.action) }
        val best = FuzzyTitle.best(n, all.map { it.name }) ?: return emptyList()
        return all.filter { it.name == best }
    }

    private fun favoriteList(): JSONObject {
        val all = favorites.all()
        if (all.isNotEmpty()) show(ChatCard.Apps(all.map { a ->
            ChatCard.Apps.Item(a.name, a.aliases.firstOrNull(), a.target.takeIf { a.type == UserActionType.OPEN_APP }, a.target.takeIf { a.type == UserActionType.OPEN_URL })
        }))
        return ok().put("favorites", JSONArray(all.map { JSONObject().put("name", it.name).put("kind", if (it.type == UserActionType.OPEN_URL) "link" else "app") }))
    }

    private fun favoriteRun(name: String): JSONObject {
        val found = favorite(name)
        val action = when (found.size) { 0 -> return error("not_found"); 1 -> found.single(); else -> return ambiguous("favorite", found.map { it.name }) }
        if (!favorites.run(action)) return error("failed")
        show(ChatCard.OpenedApp(action.name, action.target.takeIf { action.type == UserActionType.OPEN_APP }, action.target.takeIf { action.type == UserActionType.OPEN_URL }))
        return ok().put("name", action.name)
    }

    // ---- memory ----

    private fun memoryRecall(about: String?): JSONObject {
        if (!MemoryStore.useMemory(context)) return error("disabled")
        val doc = MemoryStore.read(context)
        val facts = if (about == null) MemoryDoc.bullets(doc).map { it.substringAfter(": ") } else MemoryDoc.recall(doc, about)
        return ok().put("facts", JSONArray(facts))
    }

    private fun memoryForget(fact: String): JSONObject {
        if (!MemoryStore.useMemory(context)) return error("disabled")
        val lines = MemoryDoc.bullets(MemoryStore.read(context))
        val values = lines.map { it.substringAfter(": ") }
        val picked = offered["memory"]?.firstOrNull { it.equals(fact.trim(), true) }
        val hits = lines.filterIndexed { i, line ->
            if (picked != null) values[i] == picked
            else values[i].equals(fact.trim(), true) || values[i].contains(fact.trim(), true) || FuzzyTitle.score(fact, values[i]) >= .75 || line.equals(fact.trim(), true)
        }
        return when (hits.size) {
            0 -> error("not_found")
            1 -> { MemoryStore.remove(context, hits.single()); ok() }
            else -> ambiguous("memory", hits.map { it.substringAfter(": ") })
        }
    }

    companion object {
        @Volatile private var instance: PhoneActions? = null
        /** The one dispatcher of the app: the core's phone and the assistant share it (cards, listener, language). */
        fun get(context: Context): PhoneActions = instance ?: synchronized(this) { instance ?: PhoneActions(context).also { instance = it } }
    }
}
