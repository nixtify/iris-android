package app.iris.ui.today

import android.content.Context
import android.text.format.DateFormat
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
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

/** Whether the whole day tells more than the header may. */
internal val DayNow.hasMore: Boolean get() = whole.next.isNotEmpty() || whole.sections.isNotEmpty() || weather?.hourly != null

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
    Part.HOMEWORK -> Icons.AutoMirrored.Outlined.MenuBook
}

private fun Context.clock(at: Instant): String = clock(at.atZone(ZoneId.systemDefault()).toLocalTime())
private fun Context.clock(time: LocalTime): String = ClockFormat.format(this, time, Locale.getDefault())

private fun LocalDate.text(skeleton: String): String =
    Locale.getDefault().let { format(DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(it, skeleton), it)) }

/** "15:30", "Tomorrow 08:00", "Until 18:00", "All day", "Overdue": what stands in front of the title on [today]. */
internal fun UpNext.Row.time(context: Context, today: LocalDate): String = when (val time = entry.time) {
    is Time.At -> {
        val zone = ZoneId.systemDefault()
        val begins = time.begin.atZone(zone).toLocalDate(); val ends = time.end?.atZone(zone)?.toLocalDate()
        when {
            tomorrow -> context.getString(R.string.today_tomorrow_at, context.clock(time.begin))
            begins > today -> begins.text("EEE") + " " + context.clock(time.begin)
            begins == today || ends == null -> context.clock(time.begin)
            // it began before today, and when that was says nothing about today
            ends == today -> context.getString(R.string.today_until, context.clock(time.end))
            else -> context.getString(R.string.glance_all_day)
        }
    }
    is Time.On -> when {
        tomorrow -> context.getString(R.string.today_tomorrow)
        entry.part == Part.HOMEWORK && time.day > today -> time.day.text("EEEE")
        // an exam of which only the day is known does not take all of it
        entry.part == Part.HOMEWORK || entry.part == Part.LESSONS -> context.getString(R.string.today_today)
        entry.part != Part.TASKS -> context.getString(R.string.glance_all_day)
        time.day < today -> context.getString(R.string.today_overdue)
        else -> context.getString(R.string.today_due)
    }
}

/** The same where a heading already says "due": since when a task is overdue, or that it is for today. */
internal fun UpNext.Row.timeUnderHeading(context: Context, today: LocalDate): String {
    val due = (entry.time as? Time.On)?.day?.takeIf { entry.part == Part.TASKS } ?: return time(context, today)
    return if (due < today) context.getString(R.string.today_overdue_since, due.text("ddMM")) else context.getString(R.string.today_today)
}

/** Whether the bar shows [time] too: it has room for one thing, and "All day" is not worth it. */
internal val UpNext.Row.timeInBar: Boolean get() = entry.time is Time.At || tomorrow || entry.part == Part.HOMEWORK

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

internal fun Part.name(context: Context): String = context.getString(when (this) {
    Part.LESSONS -> R.string.today_part_lessons
    Part.TASKS -> R.string.today_part_tasks
    Part.HOMEWORK -> R.string.today_part_homework
    Part.EVENTS -> R.string.today_part_events
    Part.REMINDERS -> R.string.local_reminders
    Part.TIMERS -> R.string.local_timers
    Part.ALARM -> R.string.today_alarm
})

/** What is wrong with the parts that could not be read, in one line; null when nothing is. */
internal fun UpNext.trouble(context: Context, today: LocalDate): String? {
    // both come from the same server, and one line has room for one reason
    val named = if (Part.LESSONS in unreadable) unreadable - Part.HOMEWORK else unreadable
    val (part, reading) = named.entries.firstOrNull() ?: return null
    return if (named.size > 1) context.getString(R.string.today_not_read, named.keys.joinToString { it.name(context) }) else reading.trouble(context, part, today)
}

/** Why [part] could not be read, and how old is what stands there instead. */
internal fun Reading.Unreadable.trouble(context: Context, part: Part, today: LocalDate): String {
    val name = part.name(context)
    if (why == Reading.Why.BEHIND_TIMER) return context.getString(R.string.today_behind_timer, name)
    // what lies on the phone is never out of reach
    if (part in OnThePhone) return context.getString(R.string.today_not_read, name)
    if (why == Reading.Why.NO_ACCESS) return context.getString(R.string.today_no_access, name)
    if (why == Reading.Why.NOT_SHARED) return context.getString(R.string.today_not_shared, name)
    val asOf = last?.asOf?.atZone(ZoneId.systemDefault()) ?: return context.getString(R.string.today_not_reached, name)
    // from another day, the hour alone would pass for today's
    if (asOf.toLocalDate() != today) return context.getString(R.string.today_not_reached, name)
    return context.getString(R.string.today_not_reached_since, name, context.clock(asOf.toLocalTime()))
}

/** Everything the bar may have had to leave out, for a screen reader. */
internal fun DayNow.spoken(context: Context): String = listOfNotNull(
    weather?.card?.let { "${it.condition}, ${it.temperature}" },
    next.rows.firstOrNull()?.let { "${it.time(context, date)} ${it.entry.title(context).text}" },
    next.trouble(context, date),
).joinToString(". ").ifEmpty { context.getString(R.string.home_title) }
