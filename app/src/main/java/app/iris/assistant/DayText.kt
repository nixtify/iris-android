package app.iris.assistant

import android.content.Context
import app.iris.capabilities.HostResult
import app.iris.capabilities.objects
import app.iris.skills.ClockFormat
import app.iris.skills.localized
import com.anisync.android.R
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import org.json.JSONObject

/** The day overview's data as sentences: every part it has, then the ones that could not be read. */
internal class DayText(private val context: Context, private val locale: Locale) {
    private val strings = context.localized(locale)
    private fun text(id: Int, vararg args: Any): String = strings.getString(id, *args)
    private fun clock(time: String) = ClockFormat.withSuffix(context, LocalTime.parse(time), locale)

    /** [weather] is the sentence of the weather that [data] has. */
    fun of(data: JSONObject, weather: String?): String {
        val missing = data.optJSONObject("missing") ?: JSONObject()
        val sentences = listOfNotNull(
            data.optJSONArray("lessons")?.let { lessons(it.objects()) },
            data.optJSONArray("exams")?.let { text(R.string.day_exams, subjects(it.objects())) },
            data.optJSONArray("events")?.let { events(it.objects()) },
            data.optJSONArray("tasks")?.let { tasks(it.objects()) },
            if (data.has("alarm")) alarm(data.optJSONObject("alarm")) else null,
            weather,
        )
        fun unread(part: String) = when (part) {
            "alarm" -> data.optBoolean("hidden_by_timer")
            // a school that does not share its exams never will: not worth a word every day
            "exams" -> missing.optString(part).let { it.isNotEmpty() && it != HostResult.Code.DENIED.id }
            else -> missing.has(part)
        }
        val names = PARTS.filterKeys(::unread).values.map { text(it) }
        return (sentences + if (names.isEmpty()) emptyList() else listOf(text(R.string.day_missing, names.joinToString(", ")))).joinToString(" ")
    }

    private fun lessons(all: List<JSONObject>): String {
        fun cancelled(it: JSONObject) = it.getString("state") == "cancelled"
        val on = all.filterNot(::cancelled)
        // one that is cancelled under another lesson is only named there
        val off = all.filter(::cancelled) + on.flatMap { it.optJSONArray("replaces")?.objects().orEmpty().filter(::cancelled) }
        val held = if (on.isEmpty()) text(R.string.day_no_lessons)
            else text(R.string.day_lessons, clock(on.minOf { it.getString("start") }), clock(on.maxOf { it.getString("end") }), subjects(on))
        return if (off.isEmpty()) held else held + " " + text(R.string.day_lessons_cancelled, subjects(off))
    }

    private fun subjects(of: List<JSONObject>) = of.map { it.getString("subject") }.distinct().joinToString(", ")

    private fun events(all: List<JSONObject>): String = if (all.isEmpty()) text(R.string.day_no_events) else text(R.string.day_events, shown(all) {
        if (it.getBoolean("all_day")) text(R.string.calendar_all_day, it.getString("title")) else text(R.string.day_event_at, it.getString("title"), clock(it.getString("start")))
    })

    private fun tasks(all: List<JSONObject>): String = if (all.isEmpty()) text(R.string.day_no_tasks) else text(R.string.day_tasks, shown(all) { it.getString("title") })

    private fun shown(all: List<JSONObject>, one: (JSONObject) -> String): String =
        all.take(READ_OUT).joinToString("; ", transform = one) + if (all.size > READ_OUT) " " + text(R.string.day_more, all.size - READ_OUT) else ""

    private fun alarm(next: JSONObject?): String = if (next == null) text(R.string.day_no_alarm)
        else text(R.string.day_alarm, LocalDate.parse(next.getString("date")).format(DateTimeFormatter.ofPattern("EEEE", locale)), clock(next.getString("time")))

    private companion object {
        const val READ_OUT = 8
        val PARTS = linkedMapOf("lessons" to R.string.day_part_lessons, "exams" to R.string.day_part_exams, "events" to R.string.day_part_events, "tasks" to R.string.day_part_tasks,
            "alarm" to R.string.day_part_alarm, "weather" to R.string.day_part_weather)
    }
}
