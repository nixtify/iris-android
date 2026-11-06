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

    fun lastFrameFresh(): Frame? = lastFrame?.takeIf { clock() - lastFrameAt <= ttlMs }
    fun shownFresh(): ShownList? = shown?.takeIf { clock() - shownAt <= ttlMs }
    fun recent(type: String): Entity? = recent[type]?.takeIf { clock() - it.second <= 4 * ttlMs }?.first
    fun replyFresh(): String? = lastReplyText?.takeIf { clock() - lastReplyAt <= ttlMs }

    fun done(frame: Frame, replyText: String) { lastFrame = frame; lastFrameAt = clock(); lastReplyText = replyText; lastReplyAt = lastFrameAt }
    fun show(list: ShownList) { shown = list; shownAt = clock(); list.items.getOrNull(list.focus)?.let { remember(it) } }
    fun remember(e: Entity) { recent[e.type] = e to clock() }
    fun refocus(index: Int) { shown?.let { shown = ShownList(it.type, it.items, index); shownAt = clock(); it.items.getOrNull(index)?.let { e -> remember(e) } } }
    fun clear() { lastFrame = null; shown = null; recent.clear(); lastReplyText = null; choice = null }
}
