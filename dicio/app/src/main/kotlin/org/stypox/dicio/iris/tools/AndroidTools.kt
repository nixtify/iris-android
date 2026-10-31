package org.stypox.dicio.iris.tools

import android.Manifest
import android.app.AlarmManager
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.AlarmClock
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.stypox.dicio.iris.agent.ParamType
import org.stypox.dicio.iris.agent.SpokenNumbers
import org.stypox.dicio.iris.agent.Tool
import org.stypox.dicio.iris.agent.ToolParam
import org.stypox.dicio.iris.agent.ToolResult
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.TimeZone

/** Asks the user for a runtime permission; returns whether it is granted afterwards. */
fun interface PermissionAsker { suspend fun ask(permission: String): Boolean }

private val DE_DATE = DateTimeFormatter.ofPattern("EEEE, d. MMMM", Locale.GERMAN)
private val TIME = DateTimeFormatter.ofPattern("HH:mm")

class TimeTool(private val clock: () -> ZonedDateTime = { ZonedDateTime.now() }) : Tool {
    override val name = "get_time"
    override val keywords = listOf("spät", "uhrzeit", "wie viel uhr", "wieviel uhr", "datum", "welcher tag", "welches datum", "wochentag", "wievielte")
    override val description = "Aktuelle Uhrzeit und aktuelles Datum abfragen."
    override val params = emptyList<ToolParam>()
    override suspend fun execute(args: JSONObject): ToolResult {
        val now = clock()
        return ToolResult(true, "${now.format(DE_DATE)} ${now.year}, ${now.format(TIME)} Uhr")
    }
}

class SetAlarmTool(private val context: Context, private val clock: () -> ZonedDateTime = { ZonedDateTime.now() }) : Tool {
    override val name = "set_alarm"
    override val keywords = listOf("wecker", "weck", "aufwachen", "aufstehen")
    override val description = "Stellt einen Wecker in der Uhr-App auf eine genaue Uhrzeit (24-Stunden-Format). " +
        "Uhrzeit muss bekannt sein, sonst erst nachfragen."
    override val params = listOf(
        ToolParam("hour", ParamType.INT, "Stunde 0-23", min = 0, max = 23),
        ToolParam("minute", ParamType.INT, "Minute 0-59", min = 0, max = 59),
        ToolParam("label", ParamType.STRING, "Optionale Bezeichnung", required = false, maxLength = 60),
    )
    override val changesState = true
    override fun precheck(userText: String) =
        if (SpokenNumbers.containsNumber(userText)) null else "Der Nutzer hat keine Uhrzeit genannt. Frage ihn, für wann der Wecker sein soll."

    override suspend fun execute(args: JSONObject): ToolResult {
        val hour = args.getInt("hour")
        val minute = args.getInt("minute")
        val intent = Intent(AlarmClock.ACTION_SET_ALARM)
            .putExtra(AlarmClock.EXTRA_HOUR, hour).putExtra(AlarmClock.EXTRA_MINUTES, minute)
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            .putExtra(AlarmClock.EXTRA_MESSAGE, args.optString("label", "Iris"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            withContext(Dispatchers.Main) { context.startActivity(intent) }
        } catch (_: android.content.ActivityNotFoundException) {
            return ToolResult(false, "Es ist keine Uhr-App installiert. Es wurde kein Wecker gestellt.")
        } catch (_: SecurityException) {
            return ToolResult(false, "Android hat den Zugriff auf die Uhr-App verweigert. Es wurde kein Wecker gestellt.")
        }
        // The clock app gives no result. The only evidence Android offers without special
        // permissions is the next alarm: if it is exactly the requested time, it is confirmed.
        delay(1200)
        val next = nextAlarm()
        val expected = clock().withHour(hour).withMinute(minute).withSecond(0).withNano(0)
            .let { if (it.isBefore(clock())) it.plusDays(1) else it }
        val confirmed = next != null && next.toEpochSecond() == expected.toEpochSecond()
        val hhmm = "%02d:%02d".format(hour, minute)
        return if (confirmed) ToolResult(true, "Wecker für $hhmm Uhr ist gestellt und bestätigt.")
        else ToolResult(true, "Wecker für $hhmm Uhr wurde an die Uhr-App übergeben, eine Bestätigung ist nicht möglich. " +
            "Der nächste Wecker ist " + (next?.let { "um ${it.format(TIME)} Uhr" } ?: "nicht vorhanden") + ".")
    }

    private fun nextAlarm(): ZonedDateTime? = nextAlarm(context)
}

fun nextAlarm(context: Context): ZonedDateTime? {
    val am = context.getSystemService(AlarmManager::class.java) ?: return null
    val info = am.nextAlarmClock ?: return null
    return Instant.ofEpochMilli(info.triggerTime).atZone(ZoneId.systemDefault())
}

class NextAlarmTool(private val context: Context) : Tool {
    override val name = "get_next_alarm"
    override val keywords = listOf("wecker", "weck")
    override val description = "Fragt ab, wann der nächste Wecker klingelt. Android gibt nur den nächsten Wecker heraus, nicht die ganze Liste."
    override val params = emptyList<ToolParam>()
    override suspend fun execute(args: JSONObject): ToolResult {
        val n = nextAlarm(context) ?: return ToolResult(true, "Es ist kein Wecker gestellt.")
        return ToolResult(true, "Der nächste Wecker klingelt ${n.format(DE_DATE)} um ${n.format(TIME)} Uhr.")
    }
}

class ShowAlarmsTool(private val context: Context) : Tool {
    override val name = "open_alarm_list"
    override val keywords = listOf("wecker")
    override val description = "Öffnet die Wecker-Liste der Uhr-App, damit der Nutzer alle Wecker sieht."
    override val params = emptyList<ToolParam>()
    override suspend fun execute(args: JSONObject): ToolResult = try {
        withContext(Dispatchers.Main) { context.startActivity(Intent(AlarmClock.ACTION_SHOW_ALARMS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        ToolResult(true, "Die Wecker-Liste der Uhr-App wurde geöffnet.")
    } catch (_: android.content.ActivityNotFoundException) {
        ToolResult(false, "Es ist keine Uhr-App installiert.")
    }
}

class CalendarReadTool(
    private val context: Context,
    private val asker: PermissionAsker,
    private val clock: () -> ZonedDateTime = { ZonedDateTime.now() },
) : Tool {
    override val name = "get_calendar_events"
    override val keywords = listOf("termin", "kalender", "ansteh", "verabredung", "meeting", "besprechung", "was habe ich")
    override val description = "Liest Termine aus dem Kalender für einen Tag oder die nächsten Tage."
    override val params = listOf(
        ToolParam("date", ParamType.STRING, "Startdatum als YYYY-MM-DD; weglassen für heute", required = false, maxLength = 10),
        ToolParam("days", ParamType.INT, "Anzahl Tage ab Startdatum (1 = nur dieser Tag)", required = false, min = 1, max = 31),
    )

    override suspend fun execute(args: JSONObject): ToolResult {
        if (!has(context, Manifest.permission.READ_CALENDAR) && !asker.ask(Manifest.permission.READ_CALENDAR)) {
            return ToolResult(false, "Ohne Kalender-Berechtigung kann ich keine Termine lesen.")
        }
        val zone = ZoneId.systemDefault()
        val start = args.optString("date", "").takeIf { it.isNotEmpty() }?.let {
            try { LocalDate.parse(it) } catch (_: Exception) { return ToolResult(false, "Das Datum '$it' ist ungültig, erwartet wird YYYY-MM-DD.") }
        } ?: clock().toLocalDate()
        val days = if (args.has("days")) args.getInt("days") else 1
        val from = start.atStartOfDay(zone).toInstant().toEpochMilli()
        val to = start.plusDays(days.toLong()).atStartOfDay(zone).toInstant().toEpochMilli()
        val events = withContext(Dispatchers.IO) { queryInstances(from, to) }
        val label = if (days == 1) start.format(DE_DATE) else "${start.format(DE_DATE)} und die folgenden ${days - 1} Tage"
        if (events.isEmpty()) return ToolResult(true, "Im Kalender steht für $label nichts an.")
        return ToolResult(true, "Termine für $label: " + events.joinToString("; ") { e ->
            if (e.allDay) "${e.title} (ganztägig, ${e.start.format(DE_DATE)})"
            else "${e.title} ${e.start.format(DE_DATE)} um ${e.start.format(TIME)} Uhr"
        })
    }

    private data class Ev(val title: String, val start: ZonedDateTime, val allDay: Boolean)

    private fun queryInstances(from: Long, to: Long): List<Ev> {
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().also {
            ContentUris.appendId(it, from); ContentUris.appendId(it, to)
        }.build()
        val out = ArrayList<Ev>()
        context.contentResolver.query(
            uri,
            arrayOf(CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN, CalendarContract.Instances.ALL_DAY),
            null, null, CalendarContract.Instances.BEGIN + " ASC",
        )?.use { c ->
            while (c.moveToNext() && out.size < 25) {
                val allDay = c.getInt(2) == 1
                val begin = c.getLong(1)
                // all-day events are stored in UTC
                val zone = if (allDay) ZoneId.of("UTC") else ZoneId.systemDefault()
                out.add(Ev(c.getString(0)?.takeIf { it.isNotBlank() } ?: "(ohne Titel)", Instant.ofEpochMilli(begin).atZone(zone), allDay))
            }
        }
        return out
    }
}

class CalendarAddTool(
    private val context: Context,
    private val asker: PermissionAsker,
) : Tool {
    override val name = "add_calendar_event"
    override val keywords = listOf("termin", "kalender", "eintragen", "verabred", "meeting", "besprechung")
    override val description = "Legt einen neuen Termin im Kalender an."
    override val params = listOf(
        ToolParam("title", ParamType.STRING, "Titel des Termins", maxLength = 120),
        ToolParam("start", ParamType.STRING, "Beginn als YYYY-MM-DDTHH:MM (lokale Zeit)", maxLength = 16),
        ToolParam("duration_minutes", ParamType.INT, "Dauer in Minuten", required = false, min = 5, max = 1440),
    )
    override val changesState = true

    override suspend fun execute(args: JSONObject): ToolResult {
        val start = try { LocalDateTime.parse(args.getString("start")) } catch (_: Exception) {
            return ToolResult(false, "Der Beginn muss das Format YYYY-MM-DDTHH:MM haben.")
        }
        val title = args.getString("title")
        val minutes = if (args.has("duration_minutes")) args.getInt("duration_minutes") else 60
        val zone = ZoneId.systemDefault()
        val startMs = start.atZone(zone).toInstant().toEpochMilli()
        val endMs = startMs + minutes * 60_000L
        val `when` = "${start.toLocalDate().format(DE_DATE)} um ${start.format(TIME)} Uhr"

        if (has(context, Manifest.permission.WRITE_CALENDAR) || asker.ask(Manifest.permission.WRITE_CALENDAR)) {
            val id = withContext(Dispatchers.IO) { insert(title, startMs, endMs) }
            if (id != null) return ToolResult(true, "Termin '$title' am $`when` ist im Kalender gespeichert.")
        }
        // No permission or no writable calendar: hand over to the calendar editor, user must save.
        val intent = Intent(Intent.ACTION_INSERT).setData(CalendarContract.Events.CONTENT_URI)
            .putExtra(CalendarContract.Events.TITLE, title)
            .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, startMs)
            .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, endMs)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            withContext(Dispatchers.Main) { context.startActivity(intent) }
            ToolResult(true, "Ich habe den Termin '$title' am $`when` im Kalender-Editor vorbereitet. Er ist erst gespeichert, wenn der Nutzer dort bestätigt.")
        } catch (_: android.content.ActivityNotFoundException) {
            ToolResult(false, "Es gibt keine Kalender-App. Der Termin wurde nicht angelegt.")
        }
    }

    private fun insert(title: String, startMs: Long, endMs: Long): Long? {
        val cr = context.contentResolver
        val calendarId = cr.query(
            CalendarContract.Calendars.CONTENT_URI, arrayOf(CalendarContract.Calendars._ID),
            "${CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL} >= ${CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR} AND ${CalendarContract.Calendars.VISIBLE} = 1",
            null, "${CalendarContract.Calendars.IS_PRIMARY} DESC",
        )?.use { if (it.moveToFirst()) it.getLong(0) else null } ?: return null
        val values = ContentValues().apply {
            put(CalendarContract.Events.CALENDAR_ID, calendarId)
            put(CalendarContract.Events.TITLE, title)
            put(CalendarContract.Events.DTSTART, startMs)
            put(CalendarContract.Events.DTEND, endMs)
            put(CalendarContract.Events.EVENT_TIMEZONE, TimeZone.getDefault().id)
        }
        val uri = cr.insert(CalendarContract.Events.CONTENT_URI, values) ?: return null
        val id = ContentUris.parseId(uri)
        // verify by reading the row back
        val ok = cr.query(uri, arrayOf(CalendarContract.Events.TITLE), null, null, null)?.use { it.moveToFirst() } == true
        return if (ok) id else null
    }
}

/** Local notes kept in app-private storage; honest, inspectable and removable by the user. */
class NotesStore(private val file: File) {
    @Synchronized fun all(): List<Pair<Long, String>> = try {
        val arr = JSONArray(if (file.isFile) file.readText() else "[]")
        (0 until arr.length()).map { arr.getJSONObject(it).let { o -> o.getLong("time") to o.getString("text") } }
    } catch (_: Exception) { emptyList() }

    @Synchronized fun add(text: String, time: Long = System.currentTimeMillis()) {
        val arr = JSONArray()
        all().forEach { arr.put(JSONObject().put("time", it.first).put("text", it.second)) }
        arr.put(JSONObject().put("time", time).put("text", text))
        file.parentFile?.mkdirs()
        file.writeText(arr.toString())
    }
}

class AddNoteTool(private val store: NotesStore) : Tool {
    override val name = "add_note"
    override val keywords = listOf("notiz", "notier", "merk dir", "merke dir", "schreib auf", "schreib das auf", "aufschreiben")
    override val description = "Speichert eine kurze Notiz in der Iris-Notizliste."
    override val params = listOf(ToolParam("text", ParamType.STRING, "Inhalt der Notiz", maxLength = 1000))
    override val changesState = true
    override suspend fun execute(args: JSONObject): ToolResult {
        withContext(Dispatchers.IO) { store.add(args.getString("text")) }
        return ToolResult(true, "Notiz gespeichert: ${args.getString("text")}")
    }
}

class ListNotesTool(private val store: NotesStore) : Tool {
    override val name = "list_notes"
    override val keywords = listOf("notiz")
    override val description = "Liest die letzten Notizen aus der Iris-Notizliste vor."
    override val params = emptyList<ToolParam>()
    override suspend fun execute(args: JSONObject): ToolResult {
        val notes = withContext(Dispatchers.IO) { store.all() }.takeLast(10)
        return if (notes.isEmpty()) ToolResult(true, "Es gibt keine Notizen.")
        else ToolResult(true, "Notizen: " + notes.joinToString("; ") { it.second })
    }
}

/** Tasks.org accepts shared text and opens its task editor; there is no confirmation of saving. */
class TasksOrgTool(private val context: Context) : Tool {
    override val name = "add_task"
    override val keywords = listOf("aufgabe", "task", "todo", "to-do", "to do", "einkaufsliste", "erinner", "liste")
    override val description = "Bereitet eine neue Aufgabe in der App Tasks.org vor."
    override val params = listOf(ToolParam("title", ParamType.STRING, "Titel der Aufgabe", maxLength = 200))
    override val changesState = true
    override suspend fun execute(args: JSONObject): ToolResult {
        val title = args.getString("title")
        val intent = Intent(Intent.ACTION_SEND).setType("text/plain").setPackage(PACKAGE)
            .putExtra(Intent.EXTRA_TEXT, title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            withContext(Dispatchers.Main) { context.startActivity(intent) }
            ToolResult(true, "Die Aufgabe '$title' ist in Tasks.org vorbereitet. Gespeichert ist sie erst, wenn der Nutzer dort bestätigt.")
        } catch (_: android.content.ActivityNotFoundException) {
            ToolResult(false, "Tasks.org ist nicht installiert. Es wurde keine Aufgabe angelegt.")
        }
    }
    private companion object { const val PACKAGE = "org.tasks" }
}

fun has(context: Context, permission: String) =
    ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
