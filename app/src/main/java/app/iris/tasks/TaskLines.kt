package app.iris.tasks

/** One line of a list on the screen. [key] stays with it when it moves. */
sealed interface TaskLine {
    val key: String

    /**
     * An item. It is number [index] of the [count] lines that stand together. [below] of its subtasks, all levels counted, [ticked] are done,
     * and [hidden] are overdue and folded away.
     */
    data class Item(val item: TaskItem, val index: Int, val count: Int, val below: Int, val ticked: Int, val unfolded: Boolean, val hidden: Int = 0) : TaskLine {
        override val key get() = "item:${item.id}"
    }

    /** The head of a section, with its open items, subtasks included. [empty]: it never had one, or they are gone. [hidden] are overdue and folded away. */
    data class Section(val id: String, val name: String, val open: Int, val empty: Boolean, val unfolded: Boolean, val hidden: Int = 0) : TaskLine {
        override val key get() = "section:$id"
    }

    /** The head of what is done, at the end of the list. [count] are the lines below it, without their subtasks. */
    data class Done(val count: Int, val unfolded: Boolean) : TaskLine {
        override val key get() = "done"
    }
}

/**
 * What of a list is folded. Sections are open and subtasks and what is done are closed until the person says otherwise. [held] is when items
 * of the top level were done before the person began to tick: for now every line stays where that puts it, so that the next tap does not
 * meet another one.
 */
data class TaskFolds(val sections: Set<String> = emptySet(), val subtasks: Set<String> = emptySet(), val done: Boolean = false, val held: Map<String, Long?> = emptyMap()) {
    fun toggleSection(id: String) = copy(sections = sections.toggled(id))
    fun toggleSubtasks(id: String) = copy(subtasks = subtasks.toggled(id))
    fun toggleDone() = copy(done = !done)
}

internal fun Set<String>.toggled(id: String) = if (id in this) this - id else this + id

/** An item of the top level with everything below it. */
private class Branch(val lines: List<TaskItem>) {
    val root get() = lines.first()
}

/**
 * The lines of a list from top to bottom: what is in no section, the sections, and what is done. A subtask that is done stays with its
 * task. An empty section keeps its head. Of what is done, the last one ticked comes first.
 */
fun TaskContents.lines(folds: TaskFolds): List<TaskLine> = buildList {
    val done = mutableListOf<Branch>()
    fun doneAt(item: TaskItem) = if (item.id in folds.held) folds.held[item.id] else item.doneAt
    fun open(items: List<TaskItem>): List<Branch> {
        val (gone, here) = branches(items).partition { doneAt(it.root) != null }
        done += gone
        return here
    }
    addAll(shown(open(items), folds))
    for (section in sections) {
        val here = open(section.items)
        val unfolded = section.id !in folds.sections
        add(TaskLine.Section(section.id, section.name, section.items.count { !it.done }, section.items.isEmpty(), unfolded, if (unfolded) 0 else section.items.count { it.overdue }))
        if (unfolded) addAll(shown(here, folds))
    }
    if (done.isNotEmpty()) {
        add(TaskLine.Done(done.size, folds.done))
        if (folds.done) addAll(shown(done.sortedByDescending { doneAt(it.root) }, folds))
    }
}

private fun branches(items: List<TaskItem>): List<Branch> {
    val starts = items.indices.filter { it == 0 || items[it].depth == 0 }
    return starts.mapIndexed { i, from -> Branch(items.subList(from, starts.getOrElse(i + 1) { items.size })) }
}

/** The lines of a group: items whose task is folded are left out. */
private fun shown(branches: List<Branch>, folds: TaskFolds): List<TaskLine.Item> {
    val lines = branches.flatMap { branch ->
        buildList {
            var at = 0
            while (at < branch.lines.size) {
                val item = branch.lines[at]
                val below = branch.lines.drop(at + 1).takeWhile { it.depth > item.depth }
                val unfolded = item.id in folds.subtasks
                add(TaskLine.Item(item, 0, 0, below.size, below.count { it.done }, unfolded, if (unfolded) 0 else below.count { it.overdue }))
                at += if (unfolded) 1 else below.size + 1
            }
        }
    }
    return lines.mapIndexed { index, line -> line.copy(index = index, count = lines.size) }
}
