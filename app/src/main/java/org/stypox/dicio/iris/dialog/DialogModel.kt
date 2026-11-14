package org.stypox.dicio.iris.dialog

import org.stypox.dicio.iris.nlu.RoutedIntent
import org.stypox.dicio.iris.untis.UntisRequest

/**
 * One understood request: which function ([label], decided by the network) plus the typed details it needs.
 * Typed functions carry a [RoutedIntent] or [UntisRequest]; the others carry named string [slots] ("person", "app", "query", "title", ...).
 */
data class Frame(
    val label: String,
    val routed: RoutedIntent? = null,
    val untis: UntisRequest? = null,
    val slots: Map<String, String> = emptyMap(),
    /** The network's decisions for this request (nav, attr, tt, brk, rel, scope, status, ep, src_*): what the executors read instead of guessing from words. */
    val heads: Map<String, String> = emptyMap(),
    /** Which values the sentence itself carried (date, time, place, duration, person, ...): part of the context the network sees next turn. */
    val explicit: Set<String> = emptySet(),
)

/** Something Iris showed or used, which a later sentence can point at: a lesson, a contact, a song, a place. */
data class Entity(val type: String, val title: String, val attrs: Map<String, String> = emptyMap())

/** Options Iris offered and is waiting to have one chosen ("which number?"). [kind] says what picking one does. */
class Choice(val kind: String, val items: List<Entity>)

/** An ordered list Iris showed (the lessons of a day), with the item the last answer was about. */
class ShownList(val type: String, val items: List<Entity>, val focus: Int)

/**
 * Everything the conversation remembers between turns. Process memory only; nothing here is written to disk or logs.
 * Entities and the last frame expire after [ttlMs].
 */
class DialogState(private val clock: () -> Long = { System.currentTimeMillis() }, private val ttlMs: Long = 20 * 60_000L) {
    var lastFrame: Frame? = null; private set
    private var lastFrameAt = 0L
    private var prevLabel = ""
    private var shown: ShownList? = null
    private var shownAt = 0L
    private val recent = HashMap<String, Pair<Entity, Long>>()
    private var choice: Choice? = null
    private var choiceAt = 0L
    fun offer(c: Choice) { choice = c; choiceAt = clock() }
    fun choiceFresh(): Choice? = choice?.takeIf { clock() - choiceAt <= ttlMs }
    fun clearChoice() { choice = null }
    var lastReplyText: String? = null; private set
    private var lastReplyAt = 0L

    /** The conversation as the network reads it. [expect]/[slot] say what Iris is waiting for (supplied by the assistant, which owns the open question). */
    fun brainContext(expect: String = "", slot: String = ""): app.iris.brain.BrainContext {
        val last = lastFrameFresh()
        val list = shownFresh()
        val weatherOnScreen = last?.label == "weather" && recent("weather") != null
        val shownType = when { last == null -> ""; weatherOnScreen -> "weather"; list != null -> list.type; else -> "" }
        val titles = when { weatherOnScreen -> listOfNotNull(recent("weather")?.title); shownType.isNotEmpty() -> list?.items?.map { it.title }.orEmpty(); else -> emptyList() }
        val focus = when { weatherOnScreen -> 0; shownType.isNotEmpty() -> list?.focus ?: -1; else -> -1 }
        val has = buildSet {
            addAll(last?.explicit.orEmpty())
            if (recent("place") != null) add("place")
            if (recent("contact") != null) add("person")
            if (recent("song") != null) add("song")
        }.toList()
        val age = if (last == null) 0 else (clock() - lastFrameAt).let { if (it < 120_000L) 0 else if (it < 600_000L) 1 else 2 }
        val exp = expect.ifEmpty { if (choiceFresh() != null) "choice" else "" }
        return app.iris.brain.BrainContext(last?.label.orEmpty(), prevLabel.takeIf { last != null }.orEmpty(), shownType, titles, focus, has, age, exp, slot)
    }

    fun lastFrameFresh(): Frame? = lastFrame?.takeIf { clock() - lastFrameAt <= ttlMs }
    fun shownFresh(): ShownList? = shown?.takeIf { clock() - shownAt <= ttlMs }
    fun recent(type: String): Entity? = recent[type]?.takeIf { clock() - it.second <= 4 * ttlMs }?.first
    fun replyFresh(): String? = lastReplyText?.takeIf { clock() - lastReplyAt <= ttlMs }
    /** Every answer, whoever gave it, is what "sag das nochmal" repeats. */
    fun said(text: String) { if (text.isNotBlank()) { lastReplyText = text; lastReplyAt = clock() } }

    /** True once a list was put on screen during the current turn; a turn that shows no list takes the old one off the screen (it is no longer what "the second one" refers to). */
    private var shownThisTurn = false

    fun done(frame: Frame, replyText: String) {
        prevLabel = lastFrame?.label.orEmpty(); lastFrame = frame; lastFrameAt = clock(); lastReplyText = replyText; lastReplyAt = lastFrameAt
        if (!shownThisTurn) shown = null
        shownThisTurn = false
    }
    fun show(list: ShownList) { shown = list; shownAt = clock(); shownThisTurn = true; list.items.getOrNull(list.focus)?.let { remember(it) } }
    fun remember(e: Entity) { recent[e.type] = e to clock() }
    fun refocus(index: Int) { shown?.let { shown = ShownList(it.type, it.items, index); shownAt = clock(); it.items.getOrNull(index)?.let { e -> remember(e) } } }
    /** A privacy-safe description of what the network was shown (no titles): for the log. */
    fun summary(expect: String, slot: String): String {
        val c = brainContext(expect, slot)
        return "last=${c.last.ifEmpty { "-" }} before=${c.last2.ifEmpty { "-" }} screen=${c.shown.ifEmpty { "-" }}${if (c.titles.isNotEmpty()) "/${c.titles.size}" else ""} focus=${c.focus} known=${c.has.sorted().joinToString("+").ifEmpty { "-" }} age=${c.age}"
    }
    fun clear() { lastFrame = null; shown = null; recent.clear(); lastReplyText = null; choice = null }
}
