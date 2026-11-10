package app.iris.local

import java.time.Instant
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
    val atTime: String = dueAt?.let { Instant.ofEpochMilli(it).atZone(ZoneId.of(zone)).toLocalTime().toString() }.orEmpty(),
    /** When the entry was made; a timer's progress is measured from here. 0 for entries from before this was stored. */
    val createdAt: Long = System.currentTimeMillis(),
) {
    fun nextAfter(now: Long): LocalEntry? {
        if (repeat !in setOf("daily", "weekdays", "weekly") || dueAt == null) return null
        var next = Instant.ofEpochMilli(dueAt).atZone(ZoneId.of(zone))
        val anchor = atTime.takeIf { it.isNotBlank() }?.let(java.time.LocalTime::parse) ?: next.toLocalTime()
        val today = Instant.ofEpochMilli(now).atZone(next.zone).toLocalDate()
        if (next.toLocalDate().isBefore(today)) {
            next = ZonedDateTime.of(today, anchor, next.zone)
            if (repeat == "weekly") while (next.dayOfWeek != Instant.ofEpochMilli(dueAt).atZone(next.zone).dayOfWeek) next = next.plusDays(1)
        }
        while (next.toInstant().toEpochMilli() <= now || (repeat == "weekdays" && next.dayOfWeek.value > 5)) {
            next = ZonedDateTime.of(next.toLocalDate().plusDays(if (repeat == "weekly") 7 else 1), anchor, next.zone)
        }
        return copy(dueAt = next.toInstant().toEpochMilli(), pending = true)
    }
}
