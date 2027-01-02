package app.iris.ui.today

import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.provider.CalendarContract
import app.iris.capabilities.launch
import app.iris.capabilities.task.TaskShow
import app.iris.local.EntryKind
import app.iris.today.DayEntry
import app.iris.today.Part
import app.iris.today.Time
import java.time.ZoneId

/**
 * Where a thing of the day can be seen in full: an appointment in the calendar, a task in Tasks.org, timers and reminders in Iris' own
 * menu ([library]). Lessons, homework, the alarm and the tasks of a server have no such place, and null says so.
 */
internal class DayOpener(private val context: Context, private val library: (EntryKind) -> Unit, private val failed: () -> Unit) {
    private val tasksHaveAnApp = TaskShow.fromApp(context)

    operator fun get(part: Part): ((DayEntry) -> Unit)? = when (part) {
        Part.EVENTS -> { entry -> started(Intent(Intent.ACTION_VIEW, dayInCalendar(entry))) }
        Part.TASKS -> if (tasksHaveAnApp) { _ -> started(context.packageManager.getLaunchIntentForPackage("org.tasks")) } else null
        Part.TIMERS -> { _ -> library(EntryKind.TIMER) }
        Part.REMINDERS -> { _ -> library(EntryKind.REMINDER) }
        Part.LESSONS, Part.HOMEWORK, Part.ALARM -> null
    }

    private fun started(intent: Intent?) { if (intent == null || !context.launch(intent)) failed() }

    /** The calendar at the time the appointment begins: which one it is there, the lookup does not say. */
    private fun dayInCalendar(entry: DayEntry) = CalendarContract.CONTENT_URI.buildUpon().appendPath("time").let {
        val begin = when (val time = entry.time) { is Time.At -> time.begin; is Time.On -> time.day.atStartOfDay(ZoneId.systemDefault()).toInstant() }
        ContentUris.appendId(it, begin.toEpochMilli()).build()
    }
}
