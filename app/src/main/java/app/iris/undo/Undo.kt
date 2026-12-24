package app.iris.undo

import java.io.IOException

/** What the bar at the bottom of a page has to say about the last thing that was deleted. Lives with the page's data, so it survives a rotation. */
sealed interface Undo<out T> {
    /** It can still be brought back. [failed]: the last try could not be stored, and [deleted] is the only copy there is. */
    class Offer<T>(val deleted: Deleted<T>, val failed: Boolean = false) : Undo<T>
    /** It was brought back, but [count] entries found no place any more. */
    class NoPlace(val count: Int) : Undo<Nothing>
}

/** The offer for something that was just deleted, null when nothing was. */
fun <T> Deleted<T>.offer(): Undo<T>? = if (gone.isEmpty()) null else Undo.Offer(this)

/**
 * Takes the offer: [putBack] stores the entries again and answers how many found no place. Returns what is to be said after that. The
 * offer is used up by it, unless nothing could be stored.
 */
fun <T> Undo<T>?.taken(putBack: (Deleted<T>) -> Int): Undo<T>? {
    if (this !is Undo.Offer) return this
    val lost = try { putBack(deleted) } catch (_: IOException) { return Undo.Offer(deleted, failed = true) }
    return if (lost > 0) Undo.NoPlace(lost) else null
}
