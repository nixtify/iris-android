package app.iris.ui.preview

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import app.iris.skills.ClockFormat
import app.iris.tasks.TaskColor
import app.iris.ui.list.DayWords
import com.anisync.android.R
import java.text.NumberFormat
import java.time.LocalDate
import java.time.LocalTime

/**
 * What differs in a changed thing besides its title, text and tags: "Fällig: Morgen statt Heute". The names are the columns of the core's
 * workspace. One that is not known here is not passed over: then it says that something else differs.
 */
internal class FieldWords(private val context: Context, today: LocalDate = LocalDate.now()) {
    private val locale = context.resources.configuration.locales[0]
    private val days = DayWords(context, today, ClockFormat.formatter(context, locale))

    fun of(fields: Map<String, Pair<Any?, Any?>>): List<String> {
        val left = fields.toMutableMap()
        fun take(name: String) = left.remove(name)
        val words = mutableListOf<String>()
        moment(R.string.tasks_sort_due, take("due_date"), take("due_time"))?.let(words::add)
        moment(R.string.draft_field_ring, take("date"), take("time"))?.let(words::add)
        // the zone goes with the time it belongs to
        if (words.isNotEmpty()) { take("due_zone"); take("zone") }
        take("priority")?.let { words += said(R.string.tasks_sort_priority, it, ::priority) }
        take("quantity")?.let { words += said(R.string.draft_field_quantity, it, ::number) }
        take("unit")?.let { words += said(R.string.draft_field_unit, it) }
        take("remark")?.let { words += said(R.string.draft_field_remark, it) }
        take("place_id")?.let { words += said(R.string.draft_field_place, it) }
        take("address")?.let { words += said(R.string.draft_field_address, it) }
        take("color")?.let { words += said(R.string.draft_field_color, it, ::color) }
        take("completed_at")?.let { (_, now) -> words += context.getString(if (now == null) R.string.tasks_said_not_done else R.string.tasks_said_done) }
        take("pinned")?.let { (_, now) -> words += context.getString(if (isOn(now)) R.string.draft_field_pinned else R.string.draft_field_unpinned) }
        val sorted = listOf(take("sort"), take("sort_desc")).any { it != null }
        if (sorted) words += context.getString(R.string.draft_field_sorted)
        if (left.isNotEmpty()) words += context.getString(R.string.draft_field_other)
        return words
    }

    private fun said(name: Int, change: Pair<Any?, Any?>, word: (Any) -> String? = { it.toString() }): String {
        val was = change.first?.let(word)
        val now = change.second?.let(word)
        val field = context.getString(name)
        return when {
            now == null -> context.getString(R.string.draft_field_gone, field)
            was == null -> context.getString(R.string.draft_field_now, field, now)
            else -> context.getString(R.string.draft_field_instead, field, now, was)
        }
    }

    /** A day and a time in one. Where only the time differs, the core does not say which day it is. */
    private fun moment(name: Int, date: Pair<Any?, Any?>?, time: Pair<Any?, Any?>?): String? {
        if (date == null && time == null) return null
        if (date == null) return said(R.string.draft_field_time, time!!) { LocalTime.parse(it.toString()).format(ClockFormat.formatter(context, locale)) }
        fun at(day: Any?, hour: Any?): String? = day?.let { days.say(LocalDate.parse(it.toString()), DayWords.Weekdays.Ahead, hour?.let { h -> LocalTime.parse(h.toString()) }) }
        return said(name, at(date.first, time?.first) to at(date.second, time?.second))
    }

    private fun priority(value: Any): String? = when ((value as? Number)?.toInt()) {
        1 -> R.string.tasks_priority_low
        2 -> R.string.tasks_priority_medium
        3 -> R.string.tasks_priority_high
        else -> null
    }?.let(context::getString)

    private fun color(value: Any): String? = TaskColor.entries.firstOrNull { it.key == value && it != TaskColor.NONE }?.let { context.getString(it.label) }

    private fun number(value: Any): String = (value as? Number)?.let { NumberFormat.getNumberInstance(locale).apply { isGroupingUsed = false; maximumFractionDigits = 6 }.format(it) } ?: value.toString()

    private fun isOn(value: Any?): Boolean = (value as? Number)?.toInt() == 1
}

@Composable
internal fun rememberFieldWords(): FieldWords {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    return remember(context, configuration) { FieldWords(context) }
}
