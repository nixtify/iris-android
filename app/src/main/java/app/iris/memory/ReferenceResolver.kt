package app.iris.memory

import java.time.DayOfWeek
import java.time.LocalDate
import java.util.Locale

/** What a sentence points at, without saying which thing it is: "der zweite von Dienstag", "alle", "den von eben". */
data class Reference(
    val ordinal: Int? = null,
    val all: Boolean = false,
    val last: Boolean = false,
    val weekday: DayOfWeek? = null,
    val date: LocalDate? = null,
    val recent: Boolean = false,
) {
    val isEmpty get() = ordinal == null && !all && !last && weekday == null && date == null && !recent
}

sealed interface Resolution {
    data class Items(val items: List<MemoryItem>, val list: MemoryList) : Resolution
    /** More than one fits and nothing narrows it: ask, listing [candidates]. */
    data class Ambiguous(val candidates: List<MemoryItem>) : Resolution
    object NotFound : Resolution
}

object ReferenceParser {
    private val ordinals = mapOf(
        "erste" to 1, "ersten" to 1, "ersten" to 1, "first" to 1, "1st" to 1,
        "zweite" to 2, "zweiten" to 2, "second" to 2, "2nd" to 2,
        "dritte" to 3, "dritten" to 3, "third" to 3, "3rd" to 3,
        "vierte" to 4, "vierten" to 4, "fourth" to 4, "4th" to 4,
        "fünfte" to 5, "fuenfte" to 5, "fünften" to 5, "fifth" to 5, "5th" to 5,
    )
    private val weekdays = mapOf(
        "montag" to DayOfWeek.MONDAY, "monday" to DayOfWeek.MONDAY, "dienstag" to DayOfWeek.TUESDAY, "tuesday" to DayOfWeek.TUESDAY,
        "mittwoch" to DayOfWeek.WEDNESDAY, "wednesday" to DayOfWeek.WEDNESDAY, "donnerstag" to DayOfWeek.THURSDAY, "thursday" to DayOfWeek.THURSDAY,
        "freitag" to DayOfWeek.FRIDAY, "friday" to DayOfWeek.FRIDAY, "samstag" to DayOfWeek.SATURDAY, "saturday" to DayOfWeek.SATURDAY,
        "sonntag" to DayOfWeek.SUNDAY, "sunday" to DayOfWeek.SUNDAY,
    )
    private val allWords = setOf("alle", "alles", "all", "both", "beide", "everything")
    private val lastWords = setOf("letzte", "letzten", "letzter", "last")
    private val recentPhrases = listOf("von eben", "von vorhin", "just now", "from before", "den von eben", "die von eben")

    fun parse(text: String, today: LocalDate): Reference {
        val t = text.lowercase(Locale.ROOT).replace(Regex("[^\\p{L}\\p{N} ]"), " ").replace(Regex("\\s+"), " ").trim()
        val words = t.split(' ')
        val ordinal = words.firstNotNullOfOrNull { ordinals[it] } ?: Regex("\\b([1-9])\\.? (?:anime|folge|eintrag|stunde)").find(t)?.groupValues?.get(1)?.toInt()
        val weekday = words.firstNotNullOfOrNull { weekdays[it] }
        val date = when {
            Regex("\\b(?:gestern|yesterday)\\b").containsMatchIn(t) -> today.minusDays(1)
            Regex("\\b(?:heute|today)\\b").containsMatchIn(t) -> today
            Regex("\\b(?:morgen|tomorrow)\\b").containsMatchIn(t) -> today.plusDays(1)
            else -> null
        }
        return Reference(
            ordinal = ordinal, all = words.any { it in allWords }, last = words.any { it in lastWords } && ordinal == null,
            weekday = weekday, date = date, recent = recentPhrases.any { t.contains(it) },
        )
    }
}

object ReferenceResolver {
    fun resolve(ref: Reference, memory: WorkingMemory, topic: String? = null): Resolution {
        val lists = memory.lists(topic)
        val list = when {
            ref.date != null -> lists.firstOrNull { it.about == ref.date }
            ref.weekday != null -> lists.firstOrNull { it.about?.dayOfWeek == ref.weekday }
            else -> lists.firstOrNull()
        } ?: return Resolution.NotFound
        val items = list.items
        return when {
            ref.all -> Resolution.Items(items, list)
            ref.ordinal != null -> items.getOrNull(ref.ordinal - 1)?.let { Resolution.Items(listOf(it), list) } ?: Resolution.NotFound
            ref.last -> Resolution.Items(listOf(items.last()), list)
            items.size == 1 -> Resolution.Items(items, list)
            else -> Resolution.Ambiguous(items)
        }
    }
}
