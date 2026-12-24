package app.iris.undo

/** What was deleted from a list ([gone]) and the list as it was then ([before]): enough to bring exactly that back to its place. */
class Deleted<T>(val gone: List<T>, val before: List<T>)

/**
 * This list with [item] in it again, where it stood in [before]: right behind the nearest one in front of it that is still here, or at
 * the start. What came in since then stays, and stays behind it.
 */
fun <T> List<T>.withBack(item: T, before: List<T>): List<T> {
    val here = toHashSet()
    val inFront = before.takeWhile { it != item }.lastOrNull { it in here }
    return toMutableList().also { it.add(if (inFront == null) 0 else indexOf(inFront) + 1, item) }
}
