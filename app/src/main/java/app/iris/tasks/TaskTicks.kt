package app.iris.tasks

/** The ids of the done items below which nothing is open. */
internal fun TaskContents.finished(): Set<String> = all.filter { it.done && below(it.id).all(TaskItem::done) }.mapTo(mutableSetOf()) { it.id }

/** The ids of the items that are done afterwards and were not, or the other way around, when [ids] are ticked or opened again. */
internal fun TaskContents.turned(ids: Set<String>, done: Boolean): Set<String> =
    all.zip(ticked(ids, done, 0).all).filter { (before, after) -> before.done != after.done }.mapTo(mutableSetOf()) { it.first.id }

/** The items of [ids] that are not below another one of them, from top to bottom: a change of those takes the others along. */
fun TaskContents.tops(ids: Set<String>): List<TaskItem> = groups.flatMap { group ->
    buildList {
        var under: Int? = null
        for (item in group) {
            if (under != null && item.depth > under) continue
            under = null
            if (item.id in ids) { add(item); under = item.depth }
        }
    }
}

/** What is below [id], all levels. */
fun TaskContents.below(id: String): List<TaskItem> {
    val group = groups.first { group -> group.any { it.id == id } }
    val at = group.indexOfFirst { it.id == id }
    return group.drop(at + 1).takeWhile { it.depth > group[at].depth }
}

/** Items of the top level and when they were done. */
fun TaskContents.doneAt(): Map<String, Long?> = all.filter { it.depth == 0 }.associate { it.id to it.doneAt }

/**
 * The list right after [ids] were ticked or opened again, before the core has said so, by the same rules: what is done takes everything
 * below it along, what is open opens what is above it.
 */
fun TaskContents.ticked(ids: Set<String>, done: Boolean, now: Long): TaskContents =
    TaskContents(items.ticked(ids, done, now), sections.map { it.copy(items = it.items.ticked(ids, done, now)) })

private fun List<TaskItem>.ticked(ids: Set<String>, done: Boolean, now: Long): List<TaskItem> {
    val changed = BooleanArray(size)
    if (done) {
        var under: Int? = null
        forEachIndexed { i, item ->
            if (under?.let { item.depth > it } != true) under = item.depth.takeIf { item.id in ids }
            changed[i] = under != null
        }
    } else indices.filter { this[it].id in ids }.forEach { from ->
        var depth = this[from].depth
        changed[from] = true
        for (i in from - 1 downTo 0) if (this[i].depth < depth) { changed[i] = true; depth = this[i].depth }
    }
    // the core says what is overdue; done, nothing is
    return mapIndexed { i, item -> if (!changed[i] || item.done == done) item else item.copy(doneAt = if (done) now else null, overdue = item.overdue && !done) }
}
