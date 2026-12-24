package app.iris.tasks

import android.content.Context
import com.anisync.android.R
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/** How an item is written and read out, in the language of [context] and with the times as [clock] writes them. */
class TaskWords(private val context: Context, private val today: LocalDate, private val clock: DateTimeFormatter) {
    private val locale: Locale = context.resources.configuration.locales[0]

    /** "2 kg Mehl": the quantity stands before the title, as on a note of paper. */
    fun title(item: TaskItem): String = listOfNotNull(item.quantity?.let(::number), item.unit, item.title).filter { it.isNotBlank() }.joinToString(" ")

    /** The number as the person writes it, without groups of thousands: "0,5", "1500". */
    private fun number(value: Double): String = NumberFormat.getNumberInstance(locale).apply { isGroupingUsed = false; maximumFractionDigits = 6 }.format(value)

    /** "Heute", "Morgen, 08:00", "Freitag", "18. Dezember", and with the word for it when it is overdue. */
    fun due(item: TaskItem): String? = item.due?.let {
        if (item.overdue) context.getString(R.string.tasks_overdue_when, moment(it, inside = true)) else moment(it, inside = false)
    }

    /** [inside] a sentence "heute" is written small. */
    private fun moment(due: TaskDue, inside: Boolean): String {
        val near = when (ChronoUnit.DAYS.between(today, due.date)) {
            -1L -> R.string.tasks_yesterday
            0L -> R.string.tasks_today
            1L -> R.string.tasks_tomorrow
            else -> null
        }
        val day = near?.let { word -> context.getString(word).let { if (inside) it.replaceFirstChar { c -> c.lowercase(locale) } else it } } ?: date(due.date)
        return due.time?.let { context.getString(R.string.tasks_day_time, day, it.format(clock)) } ?: day
    }

    /** The weekday up to six days ahead, then the date, with its year when that is not this one. */
    private fun date(date: LocalDate): String {
        val pattern = when {
            ChronoUnit.DAYS.between(today, date) in 2..6 -> "EEEE"
            date.year == today.year -> context.getString(R.string.tasks_date)
            else -> context.getString(R.string.tasks_date_year)
        }
        return date.format(DateTimeFormatter.ofPattern(pattern, locale))
    }

    fun priority(priority: TaskPriority): String? = when (priority) {
        TaskPriority.NONE -> null
        TaskPriority.LOW -> R.string.tasks_priority_low
        TaskPriority.MEDIUM -> R.string.tasks_priority_medium
        TaskPriority.HIGH -> R.string.tasks_priority_high
    }?.let(context::getString)

    /** "7 offen, 1 überfällig", or that nothing is left. Where nothing ever was, nothing is done either: that is [empty]. */
    fun counts(open: Int, overdue: Int = 0, empty: Boolean = false): String = when {
        empty -> context.getString(R.string.tasks_empty)
        open == 0 -> context.getString(R.string.tasks_all_done)
        overdue == 0 -> context.getString(R.string.tasks_open, open)
        else -> "${context.getString(R.string.tasks_open, open)}, ${overdue(overdue)}"
    }

    fun overdue(count: Int): String = context.getString(R.string.tasks_overdue_count, count)

    fun subtasks(line: TaskLine.Item): String = context.getString(R.string.tasks_subtasks, line.ticked, line.below)

    /** The whole line as one sentence for TalkBack: "Vokabeln Unit 4, überfällig seit 18. Dezember, Priorität hoch, nicht erledigt". */
    fun sentence(line: TaskLine.Item): String {
        val item = line.item
        return listOfNotNull(
            title(item),
            context.getString(R.string.tasks_said_subtask).takeIf { item.depth > 0 },
            item.remark.takeIf { it.isNotBlank() },
            item.due?.let { context.getString(if (item.overdue) R.string.tasks_said_overdue else R.string.tasks_said_due, moment(it, inside = true)) },
            context.getString(R.string.tasks_said_rings).takeIf { item.rings },
            priority(item.priority)?.let { context.getString(R.string.tasks_said_priority, it.lowercase(locale)) },
            item.tags.takeIf { it.isNotEmpty() }?.let { context.resources.getQuantityString(R.plurals.tasks_said_tags, it.size, it.joinToString(", ")) },
            context.getString(R.string.tasks_said_subtasks, line.ticked, line.below).takeIf { line.below > 0 },
            context.getString(if (item.done) R.string.tasks_said_done else R.string.tasks_said_not_done),
        ).joinToString(", ")
    }
}
