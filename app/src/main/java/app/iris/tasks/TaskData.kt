package app.iris.tasks

import java.time.LocalDate
import java.time.LocalTime

/** A list as the overview shows it. [open], [overdue] and [total] count subtasks too, as the core does. [color] is a key of [TaskColor]. */
data class TaskList(val id: String, val name: String, val color: String = "", val open: Int = 0, val overdue: Int = 0, val total: Int = open)

/** When an item is due where the person is now. Without a [time] it is due on that day. */
data class TaskDue(val date: LocalDate, val time: LocalTime? = null)

/** How much an item matters, under the numbers of the core. */
enum class TaskPriority { NONE, LOW, MEDIUM, HIGH }

/**
 * An item as a line of its list. An empty text is a field that is not set. [depth] is 0 at the top level, 1 for a subtask, 2 for one of
 * those and so on. [doneAt] is null while it is open. The core says what is [overdue].
 */
data class TaskItem(
    val id: String, val title: String, val depth: Int = 0, val doneAt: Long? = null,
    val due: TaskDue? = null, val overdue: Boolean = false, val priority: TaskPriority = TaskPriority.NONE,
    val quantity: Double? = null, val unit: String = "", val remark: String = "", val tags: List<String> = emptyList(),
    /** A reminder rings for it. */
    val rings: Boolean = false,
) {
    val done: Boolean get() = doneAt != null
}

/** A part of a list with a name, such as a shop. */
data class TaskSection(val id: String, val name: String, val items: List<TaskItem>)

/** What is in a list. [items] stand above all sections. Every item stands directly before its subtasks. */
data class TaskContents(val items: List<TaskItem>, val sections: List<TaskSection> = emptyList()) {
    /** The lines of every group: what is above all sections, then each section. */
    val groups: List<List<TaskItem>> get() = listOf(items) + sections.map { it.items }
    val all: List<TaskItem> get() = groups.flatten()
}
