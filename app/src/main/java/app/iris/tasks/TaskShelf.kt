package app.iris.tasks

import app.iris.core.CoreWorkspace.Access
import app.iris.notes.Answer
import app.iris.notes.Undone
import app.iris.ui.list.Found
import app.iris.ui.list.Piece
import app.iris.ui.list.Sorting

/** Every list, in the order the person gave them, and what can be done with them. */
internal data class Overview(val lists: List<TaskList>, val access: Access = Access.Full)

/** A list that was opened, with what is in it, in the order it is shown. */
data class OpenList(val list: TaskList, val sorting: Sorting<TaskSort>, val contents: TaskContents)

/** Where items stand together at the top level: in [section] of [list], or above all sections when that is null. */
data class Spot(val list: String, val section: String? = null)

/** An item that a search found in [list]. [found] is the place in its description or remark, empty when all words are in the title. */
data class TaskHit(val item: TaskItem, val title: List<Piece>, val found: List<Piece>, val list: String, val listName: String)

/** A list with its sections, as a place to move items to. */
data class Goal(val list: TaskList, val sections: List<Pair<String, String>>)

/** Where lists come from: the core's store ([CoreTasks]), or one of a test. Every function may take its time and is never called on the main thread. */
internal interface TaskShelf {
    fun lists(): Overview
    /** Null when there is no such list (any more). */
    fun list(id: String): OpenList?
    fun search(query: String): Found<TaskHit>
    /** Every list with its sections. */
    fun goals(): List<Goal>

    // Each of these is one step, however many items it is about.
    fun createList(name: String, color: TaskColor): Answer
    fun changeList(id: String, name: String, color: TaskColor): Answer
    fun sort(list: String, sorting: Sorting<TaskSort>): Answer
    /** Puts a list right behind [behind], or first. */
    fun placeList(id: String, behind: String?): Answer
    /** With everything in it. */
    fun deleteList(id: String): Answer
    fun createSection(list: String, name: String): Answer
    fun renameSection(id: String, name: String): Answer
    fun placeSection(id: String, behind: String?): Answer
    /** What is in it stays, above all sections. */
    fun deleteSection(id: String): Answer
    /** New items behind the others at [to], in this order. */
    fun add(titles: List<String>, to: Spot): Answer
    fun rename(item: String, title: String): Answer
    /** Puts an item right behind [behind], or first, among those at [to], or where it is when that is null: beside the subtasks of its task. */
    fun place(item: String, to: Spot?, behind: String?): Answer
    /** Behind what is at [to], in this order. None of [items] may be below another one of them. */
    fun move(items: List<String>, to: Spot): Answer
    /** Subtasks go with their tasks. None of [items] may be below another one of them. */
    fun delete(items: List<String>): Answer
    /**
     * Ticks [items], or opens them again. The step stays open, so that the next tick can go into the same [step]. When that one is closed by
     * now, there is a new one. [endTicks] closes it.
     */
    fun tick(items: List<String>, done: Boolean, step: String?): Answer
    fun endTicks(step: String)
    /** [step] may be an undo itself. */
    fun undo(step: String): Undone
}
