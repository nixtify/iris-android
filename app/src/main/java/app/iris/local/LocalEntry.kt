package app.iris.local

import java.time.DateTimeException
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.UUID

enum class EntryKind { REMINDER, TIMER, NOTE, LIST_ITEM }

/** Iris-owned data, independent of installed task or clock apps. Times are absolute instants. */
data class LocalEntry(
    val id: String = UUID.randomUUID().toString(),
    val kind: EntryKind,
    val title: String,
    val collection: String = "",
    val dueAt: Long? = null,
    val zone: String = ZoneId.systemDefault().id,
    val repeat: String = "",
    val pending: Boolean = true,
    val atTime: String = dueAt?.let { Instant.ofEpochMilli(it).atZone(zoneHere(zone)).toLocalTime().toString() }.orEmpty(),
    /** When the entry was made; a timer's progress is measured from here. 0 for entries from before this was stored. */
    val createdAt: Long = System.currentTimeMillis(),
    /** Timers: more than 0 means paused with this much time left; [dueAt] is then not planned. */
    val remainingMs: Long = 0,
    /** Timers: the whole length, for the progress bar and for starting again. */
    val durationMs: Long = 0,
    /** Timers: the steps when several run one after the other. The times above are then those of the step that runs. */
    val sequence: TimerSequence? = null,
) {
    val paused: Boolean get() = kind == EntryKind.TIMER && pending && remainingMs > 0

    /** The step of a sequence is over, and the next one begins when the user says so. */
    val waits: Boolean get() = sequence != null && pending && dueAt == null && remainingMs == 0L

    /** Time left on a timer at [now]: the stored rest while paused, otherwise up to [dueAt]. */
    fun leftAt(now: Long): Long = if (paused) remainingMs else ((dueAt ?: now) - now).coerceAtLeast(0)

    /** Rings: open, with a time, and not paused. */
    val rings: Boolean get() = (kind == EntryKind.TIMER || kind == EntryKind.REMINDER) && pending && dueAt != null && !paused

    /** The times this entry rings, the next first; only a repeating one has more than one, and then without an end. */
    fun times(): Sequence<Long> = generateSequence(this) { entry -> entry.dueAt?.let(entry::nextAfter) }.mapNotNull { it.dueAt }

    /** The last of these times that is not after [now], null when none has come yet. */
    fun lastDue(now: Long): Long? = times().takeWhile { it <= now }.lastOrNull()

    private fun anchor(): LocalTime? = try { LocalTime.parse(atTime) } catch (_: DateTimeException) { null }

    fun nextAfter(now: Long): LocalEntry? {
        val days = if (repeat.startsWith("days:")) repeat.removePrefix("days:").split(',').mapNotNull(String::toIntOrNull).filter { it in 1..7 }.toSet() else emptySet()
        if (dueAt == null || (repeat !in setOf("daily", "weekdays", "weekly") && days.isEmpty())) return null
        var next = Instant.ofEpochMilli(dueAt).atZone(zoneHere(zone))
        val anchor = anchor() ?: next.toLocalTime()
        val today = Instant.ofEpochMilli(now).atZone(next.zone).toLocalDate()
        if (next.toLocalDate().isBefore(today)) {
            next = ZonedDateTime.of(today, anchor, next.zone)
            if (repeat == "weekly") while (next.dayOfWeek != Instant.ofEpochMilli(dueAt).atZone(next.zone).dayOfWeek) next = next.plusDays(1)
        }
        while (next.toInstant().toEpochMilli() <= now || (repeat == "weekdays" && next.dayOfWeek.value > 5) || (days.isNotEmpty() && next.dayOfWeek.value !in days)) {
            next = ZonedDateTime.of(next.toLocalDate().plusDays(if (repeat == "weekly") 7 else 1), anchor, next.zone)
        }
        return copy(dueAt = next.toInstant().toEpochMilli(), pending = true)
    }
}

/**
 * The time zone an entry was made in, or the phone's own where the phone does not know that one: the entries move to a new phone, and its
 * list of zones can be older. One such entry must not keep the others from being planned.
 */
private fun zoneHere(zone: String): ZoneId = try { ZoneId.of(zone) } catch (_: DateTimeException) { ZoneId.systemDefault() }
