package app.iris.core

import android.content.Context
import app.iris.brain.BrainContext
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

/**
 * Whether the Rust core answers first. On by default: the core is the assistant's front door. Switching it off falls back to the
 * old Kotlin rules (LocalCommands, LocalActions), which are deprecated and will be removed once the core has run on phones.
 */
object CoreChoice {
    private fun prefs(context: Context) = context.getSharedPreferences("iris-local", Context.MODE_PRIVATE)
    fun enabled(context: Context): Boolean = prefs(context).getBoolean("rust_core", true)
    fun set(context: Context, value: Boolean) { prefs(context).edit().putBoolean("rust_core", value).apply() }
    /** Where a reminder is kept: "local" (Iris), "tasks" (CalDAV list), "calendar", or "both". The core reads it as the setting `reminder.destination`. */
    fun destination(context: Context): String = prefs(context).getString("reminder.destination", "local") ?: "local"
    fun setDestination(context: Context, value: String) { prefs(context).edit().putString("reminder.destination", value).apply() }
}

/** What the core answered, in the app's own types. */
class CoreReply(val text: String, val ok: Boolean, val skill: String, val intent: String, val entries: List<LocalEntry>, val cardTitle: String)

/** The Rust core (core/ in this repository), loaded on first use. */
object CoreBridge {
    private var core: IrisCore? = null
    private var broken = false

    /** Whether a skill of the core is waiting for an answer (the microphone should open again). */
    @Synchronized
    fun awaitingAnswer(): Boolean = core?.awaitsAnswer() ?: false

    /** A reminder just rang (the app's scheduler did it): the core remembers it for "erinnere mich in 10 Minuten nochmal". */
    @Synchronized
    fun rang(context: Context, id: String) {
        if (broken || !CoreChoice.enabled(context)) return
        try {
            (core ?: IrisCore(AndroidPhone(context.applicationContext)).also { core = it }).rang(id)
        } catch (e: Throwable) {
            IrisLog.w("Core", "rust core unavailable: ${e.javaClass.simpleName}")
            if (e is LinkageError) broken = true
        }
    }

    /** Drops the loaded core and everything it remembers (open questions, the list talked about last). For tests. */
    @Synchronized
    internal fun reset() { core = null }

    /** The core's answer, or null when it is not available or did not claim the sentence. */
    @Synchronized
    fun ask(context: Context, text: String, lang: String): CoreReply? {
        if (broken) return null
        return try {
            val engine = core ?: IrisCore(AndroidPhone(context.applicationContext)).also { core = it }
            val json = JSONObject(engine.process(text, lang))
            if (json.getString("kind") == "unhandled") return null
            val card = json.optJSONObject("card")
            val entries = when (card?.optString("type")) {
                "entries" -> card.getJSONArray("items").let { a -> List(a.length()) { entryOf(a.getJSONObject(it)) } }
                "timer" -> listOf(entryOf(card.getJSONObject("entry")))
                else -> emptyList()
            }
            CoreReply(json.getString("text"), json.getString("kind") != "failed", json.optString("skill"), json.optString("intent"), entries, card?.optString("title").orEmpty())
        } catch (e: Throwable) {
            // A missing or broken native library must never take the assistant down: the Kotlin path answers.
            IrisLog.w("Core", "rust core unavailable: ${e.javaClass.simpleName}: ${e.message?.take(120)}")
            if (e is LinkageError) broken = true
            null
        }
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
        val result = runBlocking { alarms.set(a.getInt("hour"), a.getInt("minute")) }
        // AlarmActions says "sent to the clock app, unconfirmed" with status text; only a confirmed alarm is reported as such.
        return if (!result.ok) null else result.status?.contains("next alarm", ignoreCase = true) == true || result.status?.contains("nächste", ignoreCase = true) == true
    }
    override fun nextAlarm(): Long? = alarms.nextAlarm()?.toInstant()?.toEpochMilli()
    override fun showAlarms(): Boolean = runBlocking { alarms.showAll(java.util.Locale.getDefault()).ok }

    override fun entries(kind: String?): String = JSONArray(store.all(kind?.let(EntryKind::valueOf)).map(CoreBridge::json)).toString()
    override fun entry(id: String): String? = store.get(id)?.let { CoreBridge.json(it).toString() }
    override fun putEntry(entry: String) { store.put(CoreBridge.entryOf(JSONObject(entry))) }
    override fun deleteEntry(id: String): Boolean = store.delete(id)

    override fun classify(text: String, lang: String, context: String): String = runBlocking {
        val c = JSONObject(context)
        val ctx = BrainContext(last = c.optString("last"), last2 = c.optString("last2"), expect = c.optString("expect"), slot = c.optString("slot"), age = c.optInt("age"))
        val acts = BrainRuntime.understand(this@AndroidPhone.context, ctx, text)?.acts.orEmpty()
        JSONArray(acts.take(3).map { JSONObject().put("label", it.label).put("p", it.p.toDouble()) }).toString()
    }
}
