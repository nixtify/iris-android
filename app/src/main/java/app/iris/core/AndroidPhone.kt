package app.iris.core

import android.Manifest
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.AlarmClock
import android.service.notification.StatusBarNotification
import app.iris.agent.host.HostActions
import app.iris.local.ClockApp
import app.iris.local.DeviceControls
import app.iris.local.EntryKind
import app.iris.local.LocalStore
import app.iris.local.PhoneAlarms
import app.iris.local.ReminderScheduler
import app.iris.local.RingAccess
import app.iris.capabilities.day.DayOverview
import app.iris.skills.CalDavTasks
import app.iris.skills.CalendarService
import app.iris.skills.FavoritesService
import app.iris.skills.IrisNotificationListener
import app.iris.skills.TaskResult
import app.iris.skills.TrackerService
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.stypox.dicio.iris.calendar.CalendarDraft
import org.stypox.dicio.iris.classic.AlarmActions
import org.stypox.dicio.iris.memory.MemoryStore
import org.stypox.dicio.iris.provider.CloudBrain
import org.stypox.dicio.iris.untis.UntisPrefs
import org.stypox.dicio.iris.weather.WeatherStore
import uniffi.iris_ffi.Phone

/**
 * The phone, as the core sees it: the adapter of the FFI's `Phone`. It answers for the core's own actions (reminders, tasks,
 * alarms); the actions the phone carries out for the model are [HostActions].
 */
internal class AndroidPhone(private val context: Context, private val actions: HostActions, private val rings: RingNotes = RingNotes()) : Phone {
    private val store = LocalStore(context)
    private val scheduler = ReminderScheduler(context)
    private val access = RingAccess(context)

    override fun nowMs(): Long = CoreBridge.clockForTests?.invoke() ?: System.currentTimeMillis()
    override fun zone(): String = ZoneId.systemDefault().id
    override fun setting(key: String): String? = context.getSharedPreferences("iris-local", Context.MODE_PRIVATE).getString(key, null)

    override fun schedule(entry: String): Boolean {
        val planned = CoreBridge.entryOf(JSONObject(entry))
        return scheduler.scheduleHeard(planned).also { heard -> rings.note(planned, heard); if (heard) actions.turn.planned(planned) }
    }
    override fun unschedule(id: String) { store.get(id)?.let(scheduler::cancel); actions.turn.dropped(id) }

    /**
     * What this phone can do right now, by the core's names (`Capability` in iris-core). The model is offered only what can be carried
     * out. AndroidPhoneTest compares the names with the core's, so that a new one is noticed when the core is raised.
     */
    internal val capabilities: Map<String, () -> Boolean> = mapOf(
        "alarm" to { Intent(AlarmClock.ACTION_SET_ALARM).resolveActivity(context.packageManager) != null },
        "tasks" to { caldav.configured },
        // the calendar is offered once the user allowed Iris to write (or, to read it out, to read) it in Settings, Abilities
        "calendar" to { granted(Manifest.permission.WRITE_CALENDAR) },
        "calendar_read" to { granted(Manifest.permission.READ_CALENDAR) },
        "contacts" to { granted(Manifest.permission.READ_CONTACTS) },
        "flashlight" to { context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_FLASH) },
        "maps" to { Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=x")).resolveActivity(context.packageManager) != null },
        "weather" to { WeatherStore.setUp(context) },
        "notifications" to { IrisNotificationListener.current() != null },
        "school" to { UntisPrefs.configured(context) },
        "day" to { DayOverview.setUp(context) },
        "tracker" to { TrackerService(context).available },
        "research" to { CloudBrain.researchEnabled(context) },
        "memory" to { MemoryStore.useMemory(context) },
        "favorites" to { FavoritesService(context).all().isNotEmpty() },
        // how timers and reminders arrive: noticed at all, each by its own kind of notification, and at the minute
        "ring_timer" to { access.notificationsAllowed(EntryKind.TIMER) },
        "ring_reminder" to { access.notificationsAllowed(EntryKind.REMINDER) },
        "ring_exact" to { access.onTime() },
        // always there: each asks the user, or says what is missing, when it is used
        "schedule" to { true }, "device" to { true }, "media" to { true }, "apps" to { true }, "lookups" to { true }, "timer_sequence" to { true },
        // the panel shows a rebuild of notes and lists before it happens, so the core may propose one
        "preview" to { true },
        // the core has these names, but no action of it needs them from this app
        "http" to { false }, "location" to { false },
        // the core answers this one itself, as soon as it has been given a workspace (IrisCore.setWorkspace)
        "workspace" to { false },
    )

    /** A name this version of the app does not know: nothing is promised for it. */
    override fun hasCapability(name: String): Boolean = capabilities[name]?.invoke() ?: false

    // called from several threads at once when the model looks up several things
    override fun call(action: String, args: String, consent: String?): String = actions.call(action, args, consent)
    override fun prepare(action: String, args: String): String = actions.prepare(action, args)

    /** What the model says and which action runs, one event at a time, while the turn waits. What the turn comes to is its result. */
    override fun agentEvent(event: String) = actions.hear(event)

    private fun granted(permission: String) = context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    // Where a reminder may go besides Iris itself: the CalDAV task list and the device calendar. The destination is a setting.
    private val caldav by lazy { CalDavTasks(context) }

    override fun taskLists(): String? =
        if (caldav.configured) JSONArray().put(JSONObject().put("id", "caldav").put("name", "CalDAV")).toString() else null

    override fun createTask(task: String): String? {
        if (!caldav.configured) return null
        val t = JSONObject(task)
        val due = if (t.isNull("due_at")) null else Instant.ofEpochMilli(t.getLong("due_at")).atZone(ZoneId.systemDefault()).toLocalDate()
        val result = runBlocking { caldav.add(t.getString("title"), due) }
        return if (result is TaskResult.Ok<*>) "CalDAV" else null
    }

    override fun createEvent(event: String): String? {
        val e = JSONObject(event)
        CoreBridge.eventWriterForTests?.let { return it(e) }
        return runBlocking {
            val service = CalendarService(context)
            val calendar = service.writableCalendars().firstOrNull() ?: return@runBlocking null
            val title = e.getString("title")
            val start = Instant.ofEpochMilli(e.getLong("start_at"))
            val draft = CalendarDraft(title = title, minutes = e.optLong("minutes", 30))
            if (service.create(draft, calendar, start)) calendar.name else null
        }
    }

    // Alarms go through the clock app, exactly as the Kotlin assistant does it (AlarmActions).
    private val alarms by lazy { AlarmActions(context) }
    private val clock by lazy { ClockApp(context) }
    private val phoneAlarms by lazy { PhoneAlarms(context) }

    override fun setAlarm(alarm: String): Boolean? {
        val a = JSONObject(alarm)
        val days = a.optJSONArray("days")?.let { d -> (0 until d.length()).map { d.getInt(it) } }.orEmpty()
        if (days.isNotEmpty()) {
            // a repeating alarm: the clock app repeats it on these days (ISO Monday = 1, Android's Calendar Sunday = 1)
            val intent = Intent(AlarmClock.ACTION_SET_ALARM)
                .putExtra(AlarmClock.EXTRA_HOUR, a.getInt("hour")).putExtra(AlarmClock.EXTRA_MINUTES, a.getInt("minute"))
                .putExtra(AlarmClock.EXTRA_MESSAGE, "Iris")
                .putIntegerArrayListExtra(AlarmClock.EXTRA_DAYS, ArrayList(days.map { it % 7 + 1 }))
            return if (start(clock.aim(intent))) false else null
        }
        // The clock app takes no date and rings the next time the clock shows this time. On any other day than the core
        // meant, no alarm is better than a wrong one: AlarmActions refuses it.
        val date = if (a.has("at_ms")) Instant.ofEpochMilli(a.getLong("at_ms")).atZone(ZoneId.systemDefault()).toLocalDate() else null
        val result = runBlocking { alarms.set(a.getInt("hour"), a.getInt("minute"), date) }
        // AlarmActions says "sent to the clock app, unconfirmed" with status text; only a confirmed alarm is reported as such.
        return if (!result.ok) null else result.status?.contains("next alarm", ignoreCase = true) == true || result.status?.contains("nächste", ignoreCase = true) == true
    }
    override fun alarmState(): String = phoneAlarms.state().toString()
    override fun showAlarms(): Boolean = runBlocking { alarms.showAll(java.util.Locale.getDefault()).ok }

    override fun keep(key: String, value: String?) {
        context.getSharedPreferences("iris-local", Context.MODE_PRIVATE).edit().apply { if (value == null) remove(key) else putString(key, value) }.apply()
    }

    // ---- the phone itself, for the core's device skill ----
    private val controls by lazy { DeviceControls(context) }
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
            "web_search" -> if (start(Intent(Intent.ACTION_VIEW, Uri.parse("https://duckduckgo.com/?q=" + Uri.encode(a.optString("query")))))) DeviceControls.Change.Done() else return """{"ok":false,"error":"missing"}"""
            "dismiss_alarm" -> {
                // with a time: the alarm at that time; without: the next one
                val intent = Intent(AlarmClock.ACTION_DISMISS_ALARM)
                if (a.has("hour")) intent.putExtra(AlarmClock.EXTRA_ALARM_SEARCH_MODE, AlarmClock.ALARM_SEARCH_MODE_TIME)
                    .putExtra(AlarmClock.EXTRA_HOUR, a.getInt("hour")).putExtra(AlarmClock.EXTRA_MINUTES, a.optInt("minute"))
                else intent.putExtra(AlarmClock.EXTRA_ALARM_SEARCH_MODE, AlarmClock.ALARM_SEARCH_MODE_NEXT)
                if (start(clock.aim(intent))) DeviceControls.Change.Done() else return """{"ok":false,"error":"missing"}"""
            }
            else -> return """{"ok":false,"error":"missing"}"""
        }
        return when (change) {
            is DeviceControls.Change.Done -> JSONObject().put("ok", true).apply {
                change.percent?.let { put("percent", it) }
                change.undo?.let { undo -> val token = java.util.UUID.randomUUID().toString(); undos[token] = undo; put("restore", token) }
            }.toString()
            DeviceControls.Change.Denied -> """{"ok":false,"error":"denied"}"""
            DeviceControls.Change.Failed -> """{"ok":false,"error":"failed"}"""
        }
    }

    override fun restore(token: String): Boolean = undos.remove(token)?.let { runCatching { it() }.isSuccess } ?: false

    override fun nowPlaying(): String? = controls.nowPlaying()?.let { (title, artist) -> if (title.isBlank()) "{}" else JSONObject().put("title", title).put("artist", artist).toString() }

    private fun matching(from: String): List<StatusBarNotification>? = IrisNotificationListener.current()?.filter { n ->
        val label = appName(n.packageName)
        n.packageName != context.packageName && !n.isOngoing && (from.isBlank() || label.contains(from, true) || n.notification.extras.getCharSequence("android.title")?.contains(from, true) == true)
    }?.sortedByDescending { it.postTime }

    private fun appName(pkg: String) = runCatching { context.packageManager.getApplicationLabel(context.packageManager.getApplicationInfo(pkg, 0)).toString() }.getOrDefault(pkg)
    private fun replyAction(n: StatusBarNotification) = n.notification.actions?.firstOrNull { a -> a.remoteInputs?.any { it.allowFreeFormInput } == true }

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
        val fresh = IrisNotificationListener.current()?.firstOrNull { it.key + "|" + it.postTime == key } ?: return false
        val action = replyAction(fresh) ?: return false
        return try {
            val data = Intent()
            val inputs = action.remoteInputs.filter { it.allowFreeFormInput }.toTypedArray()
            RemoteInput.addResultsToIntent(inputs, data, Bundle().apply { inputs.forEach { putCharSequence(it.resultKey, message) } })
            action.actionIntent.send(context, 0, data)
            true
        } catch (_: PendingIntent.CanceledException) { false }
    }

    private fun start(intent: Intent): Boolean = try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true
    } catch (_: RuntimeException) { false }

    override fun entries(kind: String?): String = JSONArray(store.all(kind?.let(EntryKind::valueOf)).map(CoreBridge::json)).toString()
    override fun entry(id: String): String? = store.get(id)?.let { CoreBridge.json(it).toString() }
    override fun putEntry(entry: String) { store.put(CoreBridge.entryOf(JSONObject(entry))) }
    override fun deleteEntry(id: String): Boolean = store.delete(id)

}
