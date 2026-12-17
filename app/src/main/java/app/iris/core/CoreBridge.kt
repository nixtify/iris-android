package app.iris.core

import android.content.Context
import app.iris.brain.BrainRuntime
import app.iris.local.EntryKind
import app.iris.local.LocalEntry
import app.iris.local.LocalStore
import app.iris.local.ReminderScheduler
import app.iris.log.IrisLog
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import uniffi.iris_ffi.IrisCore
import uniffi.iris_ffi.Phone
import java.time.ZoneId

/** Where a reminder is kept: "local" (Iris), "tasks" (CalDAV list), "calendar", or "both". The core reads it as the setting `reminder.destination`. */
object CoreChoice {
    private fun prefs(context: Context) = context.getSharedPreferences("iris-local", Context.MODE_PRIVATE)
    fun destination(context: Context): String = prefs(context).getString("reminder.destination", "local") ?: "local"
    fun setDestination(context: Context, value: String) { prefs(context).edit().putString("reminder.destination", value).apply() }
}

/** What the core answered, in the app's own types. */
class CoreReply(
    val text: String, val ok: Boolean, val skill: String, val intent: String, val entries: List<LocalEntry>, val cardTitle: String,
    /** The core asked a question of its own (a confirmation); the answer goes back to the core. */
    val asks: Boolean = false,
)

/** The Rust core (core/ in this repository), loaded on first use. */
object CoreBridge {
    private var core: IrisCore? = null
    private var broken = false

    /** Whether a skill of the core is waiting for an answer (the microphone should open again). */
    @Synchronized
    fun awaitingAnswer(): Boolean = core?.awaitsAnswer() ?: false

    /** Something other than the core answered: its "say that again" and "do that again" must not reach back past it. */
    @Synchronized
    fun answeredElsewhere() {
        try { core?.answeredElsewhere() } catch (e: Throwable) { if (e is LinkageError) broken = true }
    }

    /**
     * One turn of the assistant (`agent_turn`): the core's router decides between the local brain and the model, and the model's
     * tool loop runs with the core's skills and this phone's actions. JSON in and out as documented on `IrisCore::agent_turn`; null
     * when the core is not available. Not synchronized on this object: the turn waits for the network, and the rest of the app
     * keeps reaching the core meanwhile (the core locks its own state only briefly). Call it off the main thread.
     */
    fun agentTurn(context: Context, request: JSONObject): JSONObject? {
        val engine = synchronized(this) { if (broken) return null; try { engine(context) } catch (e: Throwable) { unavailable(e); return null } }
        return try { JSONObject(engine.agentTurn(request.toString())) } catch (e: Throwable) { unavailable(e); null }
    }

    /** The user's yes or no to the action a turn waits for (`agent_confirm`). Off the main thread. */
    fun agentConfirm(context: Context, yes: Boolean): JSONObject? {
        val engine = synchronized(this) { if (broken) return null; try { engine(context) } catch (e: Throwable) { unavailable(e); return null } }
        return try { JSONObject(engine.agentConfirm(yes)) } catch (e: Throwable) { unavailable(e); null }
    }

    /** Whether a turn waits for the user's yes. */
    fun agentWaiting(): Boolean = try { core?.agentWaiting() ?: false } catch (e: Throwable) { unavailable(e); false }

    /** Stops the running model request (the core then ends the turn as cancelled). Returns at once. */
    fun agentStop() { http?.cancelAll() }

    /** Drops a turn that waits for a yes: its action is not carried out. Waits for a running turn to end; off the main thread. */
    fun agentDrop() { http?.cancelAll(); try { core?.agentCancel() } catch (e: Throwable) { unavailable(e) } }

    @Volatile private var http: app.iris.agent.AgentHttp? = null

    /** Tests carry the model requests themselves (a fake model). */
    @androidx.annotation.VisibleForTesting
    var httpForTests: uniffi.iris_ffi.Http? = null

    /** The user dismissed the question the core waits on: it goes, and only it. Entries and running timers stay. */
    @Synchronized
    fun cancelQuestion(): Boolean = try { core?.cancelQuestion() ?: false } catch (e: Throwable) { unavailable(e); false }

    /** Tests write calendar events here instead of to a device calendar. */
    @androidx.annotation.VisibleForTesting
    var eventWriterForTests: ((JSONObject) -> String?)? = null

    /** The one core of the app, made on first use and told where the trained network is. */
    private fun engine(context: Context): IrisCore = core ?: IrisCore(AndroidPhone(context.applicationContext)).also {
        core = it
        BrainFiles.dir(context.applicationContext)?.let { dir -> it.setBrain(dir.absolutePath, BrainFiles.library()) }
        // the model's requests go through the app, which adds the provider's key; the core never sees one
        it.setHttp(httpForTests ?: app.iris.agent.AgentHttp(context.applicationContext).also { h -> http = h })
    }

    /** A reminder just rang (the app's scheduler did it): the core remembers it for "erinnere mich in 10 Minuten nochmal". */
    @Synchronized
    fun rang(context: Context, id: String) {
        if (broken) return
        try {
            engine(context).rang(id)
        } catch (e: Throwable) {
            IrisLog.w("Core", "rust core unavailable: ${e.javaClass.simpleName}")
            if (e is LinkageError) broken = true
        }
    }

    /** What the network makes of a sentence (JSON of `IrisCore.understand`), or null when it cannot run. */
    @Synchronized
    fun understand(context: Context, brainContext: String, text: String): String? {
        if (broken) return null
        return try { engine(context).understand(text, brainContext) } catch (e: Throwable) { unavailable(e); null }
    }

    /** Loads the network now. False when it cannot be loaded. */
    @Synchronized
    fun warmUp(context: Context): Boolean {
        if (broken) return false
        return try { engine(context).warmUp() } catch (e: Throwable) { unavailable(e); false }
    }

    @Synchronized
    fun releaseBrain() { try { core?.releaseBrain() } catch (e: Throwable) { unavailable(e) } }

    @Synchronized
    fun brainLoaded(): Boolean = try { core?.brainLoaded() ?: false } catch (e: Throwable) { unavailable(e); false }

    /** Why the network could not be loaded, if it could not (no sentence content, only the kind of failure). */
    @Synchronized
    fun brainError(context: Context): String? = if (broken) "core unavailable" else try { engine(context).brainError() } catch (e: Throwable) { unavailable(e); e.javaClass.simpleName }

    private fun unavailable(e: Throwable) {
        IrisLog.w("Core", "rust core unavailable: ${e.javaClass.simpleName}: ${e.message?.take(120)}")
        if (e is LinkageError) broken = true
    }

    /** Drops the loaded core and everything it remembers (open questions, the list talked about last). For tests. */
    @Synchronized
    internal fun reset() { core = null }

    /** The core's answer, or null when it is not available or did not claim the sentence. */
    fun ask(context: Context, text: String, lang: String): CoreReply? = run(context) { it.process(text, lang) }

    @Synchronized
    private fun run(context: Context, call: (IrisCore) -> String): CoreReply? {
        if (broken) return null
        return try {
            val engine = engine(context)
            val json = JSONObject(call(engine))
            // the core's own classifier may have loaded the network for this sentence: its idle time starts again
            if (engine.brainLoaded()) BrainRuntime.used()
            if (json.getString("kind") == "unhandled") return null
            reply(json)
        } catch (e: Throwable) {
            // A missing or broken native library must never take the assistant down: the Kotlin path answers.
            IrisLog.w("Core", "rust core unavailable: ${e.javaClass.simpleName}: ${e.message?.take(120)}")
            if (e is LinkageError) broken = true
            null
        }
    }

    /** A reply of the core's skills (JSON of `iris_core::Reply`) in the app's types. */
    fun reply(json: JSONObject): CoreReply {
        val card = json.optJSONObject("card")
        val entries = when (card?.optString("type")) {
            "entries" -> card.getJSONArray("items").let { a -> List(a.length()) { entryOf(a.getJSONObject(it)) } }
            "timer" -> listOf(entryOf(card.getJSONObject("entry")))
            else -> emptyList()
        }
        return CoreReply(json.getString("text"), json.getString("kind") != "failed", json.optString("skill"), json.optString("intent"), entries, card?.optString("title").orEmpty(),
            asks = json.getString("kind") == "question")
    }

    internal fun entryOf(o: JSONObject) = LocalEntry(
        id = o.getString("id"), kind = EntryKind.valueOf(o.getString("kind")), title = o.getString("title"),
        collection = o.optString("collection"), dueAt = if (o.isNull("due_at")) null else o.getLong("due_at"),
        zone = o.optString("zone").ifBlank { ZoneId.systemDefault().id }, repeat = o.optString("repeat"), pending = o.optBoolean("pending", true),
        createdAt = o.optLong("created_at"), remainingMs = o.optLong("remaining_ms"), durationMs = o.optLong("duration_ms"),
    )

    internal fun json(e: LocalEntry): JSONObject = JSONObject()
        .put("id", e.id).put("kind", e.kind.name).put("title", e.title).put("collection", e.collection)
        .put("due_at", e.dueAt ?: JSONObject.NULL).put("zone", e.zone).put("repeat", e.repeat).put("pending", e.pending)
        .put("created_at", e.createdAt).put("remaining_ms", e.remainingMs).put("duration_ms", e.durationMs)
}

/** The phone, as the core sees it. */
private class AndroidPhone(private val context: Context) : Phone {
    private val store = LocalStore(context)
    private val scheduler = ReminderScheduler(context)

    override fun nowMs(): Long = System.currentTimeMillis()
    override fun zone(): String = ZoneId.systemDefault().id
    override fun setting(key: String): String? = context.getSharedPreferences("iris-local", Context.MODE_PRIVATE).getString(key, null)

    override fun schedule(entry: String): Boolean = scheduler.schedule(CoreBridge.entryOf(JSONObject(entry)))
    override fun unschedule(id: String) { store.get(id)?.let(scheduler::cancel) }

    /** What this phone can do right now. The model is offered only actions that can be carried out. */
    override fun hasCapability(name: String): Boolean = when (name) {
        "alarm" -> android.content.Intent(android.provider.AlarmClock.ACTION_SET_ALARM).resolveActivity(context.packageManager) != null
        // reading tasks also works from Tasks.org; creating one needs the CalDAV server (the core asks `createTask`)
        "tasks" -> caldav.configured || (app.iris.skills.TasksChoice.enabled(context) && app.iris.skills.TasksOrg(context).installed)
        "school" -> org.stypox.dicio.iris.untis.UntisPrefs.configured(context)
        "research" -> org.stypox.dicio.iris.provider.CloudBrain.researchEnabled(context)
        "tracker" -> app.iris.skills.TrackerService(context).authority() != null
        "lookups" -> context.getSharedPreferences("iris-online", Context.MODE_PRIVATE).getBoolean("lookups", false)
        "memory" -> org.stypox.dicio.iris.memory.MemoryStore.useMemory(context)
        "favorites" -> app.iris.skills.FavoritesService(context).all().isNotEmpty()
        // the calendar is offered once the user allowed Iris to write (or, to read it out, to read) it in Settings, Abilities
        "calendar" -> granted(android.Manifest.permission.WRITE_CALENDAR)
        "calendar_read" -> granted(android.Manifest.permission.READ_CALENDAR)
        "contacts" -> granted(android.Manifest.permission.READ_CONTACTS)
        "flashlight" -> context.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_CAMERA_FLASH)
        "maps" -> android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("geo:0,0?q=x")).resolveActivity(context.packageManager) != null
        "weather" -> org.stypox.dicio.iris.weather.WeatherStore.enabled(context) && org.stypox.dicio.iris.weather.WeatherStore.places(context).isNotEmpty()
        "notifications" -> app.iris.skills.IrisNotificationListener.current() != null
        else -> true
    }

    private val actions by lazy { app.iris.agent.PhoneActions.get(context) }
    override fun call(action: String, args: String): String = actions.call(action, args)
    override fun asksFirst(action: String, args: String): Boolean = actions.asksFirst(action, args)

    private fun granted(permission: String) = context.checkSelfPermission(permission) == android.content.pm.PackageManager.PERMISSION_GRANTED

    // Where a reminder may go besides Iris itself: the CalDAV task list and the device calendar. The destination is a setting.
    private val caldav by lazy { app.iris.skills.CalDavTasks(context) }

    override fun taskLists(): String? =
        if (caldav.configured) JSONArray().put(JSONObject().put("id", "caldav").put("name", "CalDAV")).toString() else null

    override fun createTask(task: String): String? {
        if (!caldav.configured) return null
        val t = JSONObject(task)
        val due = if (t.isNull("due_at")) null else java.time.Instant.ofEpochMilli(t.getLong("due_at")).atZone(ZoneId.systemDefault()).toLocalDate()
        val result = runBlocking { caldav.add(t.getString("title"), due) }
        return if (result is app.iris.skills.TaskResult.Ok<*>) "CalDAV" else null
    }

    override fun createEvent(event: String): String? {
        val e = JSONObject(event)
        CoreBridge.eventWriterForTests?.let { return it(e) }
        return runBlocking {
            val service = app.iris.skills.CalendarService(context)
            val calendar = service.writableCalendars().firstOrNull() ?: return@runBlocking null
            val title = e.getString("title")
            val start = java.time.Instant.ofEpochMilli(e.getLong("start_at"))
            val draft = org.stypox.dicio.iris.calendar.CalendarDraft(title = title, minutes = e.optLong("minutes", 30))
            if (service.create(draft, calendar, start)) calendar.name else null
        }
    }

    // Alarms go through the clock app, exactly as the Kotlin assistant does it (AlarmActions).
    private val alarms by lazy { org.stypox.dicio.iris.classic.AlarmActions(context) }

    override fun setAlarm(alarm: String): Boolean? {
        val a = JSONObject(alarm)
        val days = a.optJSONArray("days")?.let { d -> (0 until d.length()).map { d.getInt(it) } }.orEmpty()
        if (days.isNotEmpty()) {
            // a repeating alarm: the clock app repeats it on these days (ISO Monday = 1, Android's Calendar Sunday = 1)
            val intent = android.content.Intent(android.provider.AlarmClock.ACTION_SET_ALARM)
                .putExtra(android.provider.AlarmClock.EXTRA_HOUR, a.getInt("hour")).putExtra(android.provider.AlarmClock.EXTRA_MINUTES, a.getInt("minute"))
                .putExtra(android.provider.AlarmClock.EXTRA_MESSAGE, "Iris")
                .putIntegerArrayListExtra(android.provider.AlarmClock.EXTRA_DAYS, ArrayList(days.map { it % 7 + 1 }))
            return if (start(intent)) false else null
        }
        val result = runBlocking { alarms.set(a.getInt("hour"), a.getInt("minute")) }
        // AlarmActions says "sent to the clock app, unconfirmed" with status text; only a confirmed alarm is reported as such.
        return if (!result.ok) null else result.status?.contains("next alarm", ignoreCase = true) == true || result.status?.contains("nächste", ignoreCase = true) == true
    }
    override fun nextAlarm(): Long? = alarms.nextAlarm()?.toInstant()?.toEpochMilli()
    override fun showAlarms(): Boolean = runBlocking { alarms.showAll(java.util.Locale.getDefault()).ok }

    override fun keep(key: String, value: String?) {
        context.getSharedPreferences("iris-local", Context.MODE_PRIVATE).edit().apply { if (value == null) remove(key) else putString(key, value) }.apply()
    }

    // ---- the phone itself, for the core's device skill ----
    private val controls by lazy { app.iris.local.DeviceControls(context) }
    /** Ways back for "rückgängig", by token; they only live as long as the process, the core forgets them after ten minutes anyway. */
    private val undos = java.util.concurrent.ConcurrentHashMap<String, () -> Unit>()

    override fun device(action: String): String {
        val a = JSONObject(action)
        val percent = if (a.isNull("percent")) null else a.optInt("percent")
        val change = when (a.getString("action")) {
            "volume" -> controls.volume(a.optBoolean("ring"), a.optString("change"), percent)
            "brightness" -> controls.brightness(a.optString("change"), percent)
            "sound_mode" -> controls.soundMode(a.optString("mode"))
            "do_not_disturb" -> controls.doNotDisturb(a.optBoolean("on"))
            "web_search" -> if (start(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://duckduckgo.com/?q=" + android.net.Uri.encode(a.optString("query")))))) app.iris.local.DeviceControls.Change.Done() else return """{"ok":false,"error":"missing"}"""
            "dismiss_alarm" -> {
                // with a time: the alarm at that time; without: the next one
                val intent = android.content.Intent(android.provider.AlarmClock.ACTION_DISMISS_ALARM)
                if (a.has("hour")) intent.putExtra(android.provider.AlarmClock.EXTRA_ALARM_SEARCH_MODE, android.provider.AlarmClock.ALARM_SEARCH_MODE_TIME)
                    .putExtra(android.provider.AlarmClock.EXTRA_HOUR, a.getInt("hour")).putExtra(android.provider.AlarmClock.EXTRA_MINUTES, a.optInt("minute"))
                else intent.putExtra(android.provider.AlarmClock.EXTRA_ALARM_SEARCH_MODE, android.provider.AlarmClock.ALARM_SEARCH_MODE_NEXT)
                if (start(intent)) app.iris.local.DeviceControls.Change.Done() else return """{"ok":false,"error":"missing"}"""
            }
            else -> return """{"ok":false,"error":"missing"}"""
        }
        return when (change) {
            is app.iris.local.DeviceControls.Change.Done -> JSONObject().put("ok", true).apply {
                change.percent?.let { put("percent", it) }
                change.undo?.let { undo -> val token = java.util.UUID.randomUUID().toString(); undos[token] = undo; put("restore", token) }
            }.toString()
            app.iris.local.DeviceControls.Change.Denied -> """{"ok":false,"error":"denied"}"""
            app.iris.local.DeviceControls.Change.Failed -> """{"ok":false,"error":"failed"}"""
        }
    }

    override fun restore(token: String): Boolean = undos.remove(token)?.let { runCatching { it() }.isSuccess } ?: false

    override fun nowPlaying(): String? = controls.nowPlaying()?.let { (title, artist) -> if (title.isBlank()) "{}" else JSONObject().put("title", title).put("artist", artist).toString() }

    private fun matching(from: String): List<android.service.notification.StatusBarNotification>? = app.iris.skills.IrisNotificationListener.current()?.filter { n ->
        val label = appName(n.packageName)
        n.packageName != context.packageName && !n.isOngoing && (from.isBlank() || label.contains(from, true) || n.notification.extras.getCharSequence("android.title")?.contains(from, true) == true)
    }?.sortedByDescending { it.postTime }

    private fun appName(pkg: String) = runCatching { context.packageManager.getApplicationLabel(context.packageManager.getApplicationInfo(pkg, 0)).toString() }.getOrDefault(pkg)
    private fun replyAction(n: android.service.notification.StatusBarNotification) = n.notification.actions?.firstOrNull { a -> a.remoteInputs?.any { it.allowFreeFormInput } == true }

    override fun notifications(from: String): String? = matching(from)?.let { list ->
        JSONArray(list.map { n ->
            JSONObject().put("key", n.key + "|" + n.postTime).put("app", appName(n.packageName))
                .put("title", n.notification.extras.getCharSequence("android.title")?.toString().orEmpty())
                .put("text", n.notification.extras.getCharSequence("android.text")?.toString().orEmpty())
                .put("can_reply", replyAction(n) != null)
        }).toString()
    }

    override fun replyTo(key: String, message: String): Boolean {
        // the notification must still be the one that was shown: same key, same time
        val fresh = app.iris.skills.IrisNotificationListener.current()?.firstOrNull { it.key + "|" + it.postTime == key } ?: return false
        val action = replyAction(fresh) ?: return false
        return try {
            val data = android.content.Intent()
            val inputs = action.remoteInputs.filter { it.allowFreeFormInput }.toTypedArray()
            android.app.RemoteInput.addResultsToIntent(inputs, data, android.os.Bundle().apply { inputs.forEach { putCharSequence(it.resultKey, message) } })
            action.actionIntent.send(context, 0, data)
            true
        } catch (_: android.app.PendingIntent.CanceledException) { false }
    }

    private fun start(intent: android.content.Intent): Boolean = try {
        context.startActivity(intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)); true
    } catch (_: RuntimeException) { false }

    override fun entries(kind: String?): String = JSONArray(store.all(kind?.let(EntryKind::valueOf)).map(CoreBridge::json)).toString()
    override fun entry(id: String): String? = store.get(id)?.let { CoreBridge.json(it).toString() }
    override fun putEntry(entry: String) { store.put(CoreBridge.entryOf(JSONObject(entry))) }
    override fun deleteEntry(id: String): Boolean = store.delete(id)

}
