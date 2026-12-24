package app.iris.ui.today

import android.content.Context
import android.text.format.DateFormat
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.EventBusy
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import app.iris.skills.ClockFormat
import app.iris.today.DayEntry
import app.iris.today.DayNow
import app.iris.today.Mark
import app.iris.today.Part
import app.iris.today.Reading
import app.iris.today.Time
import app.iris.today.UpNext
import com.anisync.android.R
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/* How the day is worded in the header. Times become text here and nowhere before. */

/** Whether the bar has anything to say; a free day or a missing forecast is only told in the open header. */
internal val DayNow.hasLine: Boolean get() = weather?.card != null || next.rows.isNotEmpty() || next.unreadable.isNotEmpty()

/** Whether there is anything to open the header for. */
internal val DayNow.saysSomething: Boolean get() = hasLine || weather?.notice != null || next.free

/** The day without its year, which nobody looks up here. */
internal fun DayNow.dateText(): String =
    Locale.getDefault().let { date.format(DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(it, "EEEEdMMMM"), it)) }

internal fun DayEntry.icon(): ImageVector = when (part) {
    Part.LESSONS -> if (mark == Mark.CANCELLED) Icons.Outlined.EventBusy else Icons.Outlined.School
    Part.EVENTS -> Icons.Outlined.CalendarToday
    Part.REMINDERS -> Icons.Outlined.NotificationsNone
    Part.TIMERS -> Icons.Outlined.Timer
    Part.ALARM -> Icons.Outlined.Alarm
    Part.TASKS -> Icons.Outlined.TaskAlt
}

private fun Context.clock(at: Instant): String = clock(at.atZone(ZoneId.systemDefault()).toLocalTime())
private fun Context.clock(time: LocalTime): String = ClockFormat.format(this, time, Locale.getDefault())

/** "15:30", "Tomorrow 08:00", "All day", "Overdue": what stands in front of the title on [today]. */
internal fun UpNext.Row.time(context: Context, today: LocalDate): String = when (val time = entry.time) {
    is Time.At -> context.clock(time.begin).let { if (tomorrow) context.getString(R.string.today_tomorrow_at, it) else it }
    is Time.On -> context.getString(when {
        tomorrow -> R.string.today_tomorrow
        entry.part != Part.TASKS -> R.string.glance_all_day
        time.day < today -> R.string.today_overdue
        else -> R.string.today_due
    })
}

/** Whether the bar shows [time] too: it has room for one thing, and "All day" is not worth it. */
internal val UpNext.Row.timeInBar: Boolean get() = entry.time is Time.At || tomorrow

/** "Biology · B12", "Maths · Exam". A cancelled lesson is struck out, so that a title cut short does not pass for one that takes place. */
internal fun DayEntry.title(context: Context): AnnotatedString = buildAnnotatedString {
    val name = title.ifBlank {
        when (part) {
            Part.TIMERS -> context.getString(R.string.today_timer)
            Part.REMINDERS -> context.getString(R.string.today_reminder)
            Part.ALARM -> context.getString(R.string.today_alarm)
            else -> context.getString(R.string.agent_untitled)
        }
    }
    if (mark == Mark.CANCELLED) withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) { append(name) } else append(name)
    val word = when (mark) {
        Mark.CANCELLED -> R.string.today_cancelled
        Mark.CHANGED -> R.string.today_changed
        Mark.EXAM -> R.string.today_exam
        Mark.IRREGULAR -> R.string.today_irregular
        null -> null
    }
    if (word != null) append(" · " + context.getString(word))
    if (place.isNotBlank() && mark != Mark.CANCELLED) append(" · $place")
}

private val OnThePhone = setOf(Part.EVENTS, Part.REMINDERS, Part.TIMERS, Part.ALARM)

/** What is wrong with the parts that could not be read, in one line; null when nothing is. */
internal fun UpNext.trouble(context: Context, today: LocalDate): String? {
    fun name(part: Part) = context.getString(when (part) {
        Part.LESSONS -> R.string.today_part_lessons
        Part.TASKS -> R.string.today_part_tasks
        Part.EVENTS -> R.string.today_part_events
        Part.REMINDERS -> R.string.local_reminders
        Part.TIMERS -> R.string.local_timers
        Part.ALARM -> R.string.today_alarm
    })
    val (part, reading) = unreadable.entries.firstOrNull() ?: return null
    // what lies on the phone is never out of reach
    if (unreadable.size > 1 || part in OnThePhone) return context.getString(R.string.today_not_read, unreadable.keys.joinToString { name(it) })
    if (reading.why == Reading.Why.NO_ACCESS) return context.getString(R.string.today_no_access, name(part))
    val asOf = reading.last?.asOf?.atZone(ZoneId.systemDefault()) ?: return context.getString(R.string.today_not_reached, name(part))
    // from another day, the hour alone would pass for today's
    if (asOf.toLocalDate() != today) return context.getString(R.string.today_not_reached, name(part))
    return context.getString(R.string.today_not_reached_since, name(part), context.clock(asOf.toLocalTime()))
}

/** Everything the bar may have had to leave out, for a screen reader. */
internal fun DayNow.spoken(context: Context): String = listOfNotNull(
    weather?.card?.let { "${it.condition}, ${it.temperature}" },
    next.rows.firstOrNull()?.let { "${it.time(context, date)} ${it.entry.title(context).text}" },
    next.trouble(context, date),
).joinToString(". ").ifEmpty { context.getString(R.string.home_title) }
