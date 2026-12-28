package app.iris.agent.host

import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext

/**
 * Why a line of the chat ended before its answer was there: the user went on, or the chat only went out of sight, perhaps behind an app
 * Iris opened herself. It travels in the context of the line's coroutine, because being cancelled says nothing about the reason. Without
 * it, the user ended the line.
 */
class LineEnd : AbstractCoroutineContextElement(LineEnd) {
    private var byUser = false
    private val waiting = mutableListOf<() -> Unit>()

    /** The chat went out of sight, and the user has not ended the line since. */
    @Volatile var onlyCovered = false
        private set

    @Synchronized fun covered() { onlyCovered = !byUser }
    /** Counts more than [covered], before it and after. */
    fun byUser() { synchronized(this) { byUser = true; onlyCovered = false; waiting.toList().also { waiting.clear() } }.forEach { it() } }

    /** [act] runs when the user ends the line, at once if they have. */
    internal fun whenByUser(act: () -> Unit) { if (synchronized(this) { if (!byUser) waiting += act; byUser }) act() }

    companion object Key : CoroutineContext.Key<LineEnd>
}
