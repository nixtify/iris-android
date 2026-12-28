package app.iris.tasks

/** Where an item was put: in [section], or above all of them, right behind [before] and in front of [after], as the page shows them. */
data class TaskPlace(val section: String?, val before: String?, val after: String?)

/**
 * The lines while the person drags the item with the key [from] over the line with the key [to]; null when it cannot go there. An item of
 * the top level goes anywhere above what is done, also into another section, and never between a task and its subtasks. A subtask stays
 * with its task.
 */
fun List<TaskLine>.moved(from: Any, to: Any): List<TaskLine>? {
    val source = block(indexOfFirst { it.key == from }) ?: return null
    val at = indexOfFirst { it.key == to }
    if (at < 0 || at in source) return null
    val end = indexOfFirst { it is TaskLine.Done }.let { if (it < 0) size else it }
    val isDown = at > source.first
    val target = when {
        at >= end || source.first >= end -> return null
        depth(source.first) == 0 -> when (val line = this[at]) {
            is TaskLine.Item -> block(root(at)) ?: return null
            // nothing is above the first section but the lines without one
            is TaskLine.Section -> at..at
            is TaskLine.Done -> return null
        }
        else -> block(sibling(source.first, at) ?: return null) ?: return null
    }
    val moving = slice(source)
    val rest = filterIndexed { i, _ -> i !in source }
    val behind = if (isDown) target.last + 1 - moving.size else target.first
    return (rest.take(behind) + moving + rest.drop(behind)).numbered()
}

/** The lines with the item [key] one place further up or down among those it stands with, for whoever cannot drag. */
fun List<TaskLine>.stepped(key: String, down: Boolean): List<TaskLine>? {
    val source = block(indexOfFirst { it.key == key }) ?: return null
    val next = if (down) source.last + 1 else (source.first - 1 downTo 0).firstOrNull { this[it] !is TaskLine.Item || depth(it) <= depth(source.first) } ?: return null
    val other = getOrNull(next) as? TaskLine.Item ?: return null
    return if (other.item.depth == depth(source.first)) moved(key, other.key) else null
}

/** Where the item [key] stands now. */
fun List<TaskLine>.placeOf(key: String): TaskPlace? {
    val source = block(indexOfFirst { it.key == key }) ?: return null
    val depth = depth(source.first)
    val section = subList(0, source.first).filterIsInstance<TaskLine.Section>().lastOrNull()?.id
    val before = subList(0, source.first).takeLastWhile { it is TaskLine.Item && it.item.depth >= depth }.lastOrNull { (it as TaskLine.Item).item.depth == depth }
    val after = (getOrNull(source.last + 1) as? TaskLine.Item)?.takeIf { it.item.depth == depth }
    return TaskPlace(section, (before as? TaskLine.Item)?.item?.id, after?.item?.id)
}

private fun List<TaskLine>.depth(at: Int) = (this[at] as TaskLine.Item).item.depth

/** The item at [at] with the subtasks that are shown below it. */
private fun List<TaskLine>.block(at: Int): IntRange? {
    if (getOrNull(at) !is TaskLine.Item) return null
    var last = at
    while (last + 1 < size && (this[last + 1] as? TaskLine.Item)?.let { it.item.depth > depth(at) } == true) last++
    return at..last
}

private fun List<TaskLine>.root(at: Int): Int = (at downTo 0).first { depth(it) == 0 }

/** The subtask beside that of [at] which [over] is, or belongs to; null when they are not of one task. */
private fun List<TaskLine>.sibling(at: Int, over: Int): Int? {
    val depth = depth(at)
    val parent = (at downTo 0).first { depth(it) < depth }
    if (over !in block(parent)!! || over == parent) return null
    return (over downTo parent).first { depth(it) == depth }
}

private fun List<TaskLine>.numbered(): List<TaskLine> {
    val lines = toMutableList()
    var from = 0
    while (from < size) {
        var end = from
        while (end < size && this[end] is TaskLine.Item) end++
        for (i in from until end) lines[i] = (lines[i] as TaskLine.Item).copy(index = i - from, count = end - from)
        from = end + 1
    }
    return lines
}
