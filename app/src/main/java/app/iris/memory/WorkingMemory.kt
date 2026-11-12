package app.iris.memory

import java.time.LocalDate
import java.time.LocalTime

/** One thing Iris showed or used: an anime, a lesson, a contact. [id] is what a later action works on. */
data class MemoryItem(
    val kind: String,
    val id: String,
    val label: String,
    val date: LocalDate? = null,
    val time: LocalTime? = null,
)

/** A list Iris showed ("Anime am Dienstag": three entries), with the day it is about. */
data class MemoryList(val topic: String, val items: List<MemoryItem>, val about: LocalDate? = null, val shownAtMs: Long = 0L)

/**
 * Small working memory so a later sentence can point at what was shown earlier ("der zweite Anime von Dienstag", "alle").
 * It holds typed things with identifiers, not chat text, and expires lazily. Process memory only; persistence and the
 * privacy rules (never in logs or the online AI) are added by the caller.
 */
class WorkingMemory(private val now: () -> Long = { System.currentTimeMillis() }, private val ttlMs: Long = 7L * 24 * 3600 * 1000) {
    private val lists = ArrayDeque<MemoryList>()
    private val slots = HashMap<String, Pair<String, Long>>()

    @Synchronized fun remember(topic: String, items: List<MemoryItem>, about: LocalDate? = null) {
        if (items.isEmpty()) return
        lists.addLast(MemoryList(topic, items, about, now()))
        while (lists.size > MAX_LISTS) lists.removeFirst()
    }
    /** Newest first, expired lists dropped. */
    @Synchronized fun lists(topic: String? = null): List<MemoryList> {
        val t = now()
        lists.removeAll { t - it.shownAtMs > ttlMs }
        return lists.filter { topic == null || it.topic == topic }.asReversed()
    }
    /** A single carried value, such as the place of the last weather question. */
    @Synchronized fun put(slot: String, value: String) { slots[slot] = value to now() }
    @Synchronized fun get(slot: String): String? = slots[slot]?.takeIf { now() - it.second <= ttlMs }?.first
    @Synchronized fun clear() { lists.clear(); slots.clear() }

    private companion object { const val MAX_LISTS = 30 }
}
