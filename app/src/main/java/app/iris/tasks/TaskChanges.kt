package app.iris.tasks

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import app.iris.notes.Answer
import app.iris.notes.Refusal
import app.iris.notes.Undone
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** The window that is open over the page, with what was entered in it so far. */
internal sealed interface TaskWindow {
    /** Asks for name and colour of the list [id], or of a new one. */
    class List(val id: String?, name: String, color: TaskColor) : TaskWindow {
        val field = TextFieldState(name, TextRange(0, name.length))
        var color by mutableStateOf(color)
    }
    /** Asks for the name of the section [id], or of a new one, of [list]. */
    class Section(val list: String, val id: String?, name: String) : TaskWindow {
        val field = TextFieldState(name, TextRange(0, name.length))
    }
    /** Asks for the title of an item. */
    class Title(val item: String, title: String) : TaskWindow {
        val field = TextFieldState(title)
    }
    /** Asks where [items] shall go. [here] is where all of them are, if that is one place. */
    class Move(val items: kotlin.collections.List<TaskItem>, val goals: kotlin.collections.List<Goal>, val here: Spot?) : TaskWindow
}

/** What the bar at the bottom says once. */
internal sealed interface TaskSaid {
    /** [step] is done and can be taken back. [name] is that of a list, a section or a single item, [count] how many items it is about and [below] how many went along. */
    data class Done(val step: String, val deed: TaskDeed, val name: String = "", val count: Int = 0, val below: Int = 0) : TaskSaid
    /** [what] was taken back with [step], which can be taken back too. [lost] are tags that are gone since and did not come back. */
    data class Undone(val step: String, val what: Done, val lost: List<String>) : TaskSaid
    /** What the person ticked one after the other. It grows, and goes back together. */
    class Ticks(val ticks: TaskTicks) : TaskSaid
    /** What was to be taken back has been changed since. */
    data object TooLate : TaskSaid
    /** A list or an item that is not there any more. */
    data object Gone : TaskSaid
}

internal enum class TaskDeed { CreateList, ChangeList, DeleteList, CreateSection, RenameSection, DeleteSection, Rename, Move, Delete, Tick, Untick }

/** Ticks that belong together, as one open [step] of the store. */
@Stable
internal class TaskTicks {
    var step: String? = null
    /** Every item that is not as it was before the first tick, with whether it was done then. */
    private var was by mutableStateOf(emptyMap<String, Boolean>())
    private var tapped by mutableStateOf(emptySet<String>())
    /** What the person tapped counts; when all of that is as it was, what went along and stayed changed does. */
    private val counted get() = was.filterKeys { it in tapped }.ifEmpty { was }
    val done get() = counted.count { !it.value }
    val opened get() = counted.count { it.value }
    /** Everything is as it was before the first tick. */
    val isNothing get() = was.isEmpty()

    /** [ids] were tapped, and that turned [turned] around: ticking takes along what is below, opening what is above. */
    fun add(ids: Set<String>, isDone: Boolean, turned: Set<String> = ids) {
        tapped = tapped + ids
        was = was.filterNot { it.key in turned && it.value == isDone } + turned.filter { it !in was }.map { it to !isDone }
    }
}

/** What the person does to lists and items. One change after the other goes to [shelf], each is one step, and each can be taken back. */
@Stable
internal class TaskChanges(private val shelf: TaskShelf, private val browser: TasksBrowser, private val scope: CoroutineScope, private val background: CoroutineContext) {
    var window by mutableStateOf<TaskWindow?>(null)
        private set
    /** Why the change of [window] was refused. It stays open with what was entered. */
    var refusal by mutableStateOf<Refusal?>(null)
        private set
    /** The change of [window] could not be stored. */
    var isUnsaved by mutableStateOf(false)
        private set
    /** The change of [window] is being stored. */
    var isBusy by mutableStateOf(false)
        private set
    var said by mutableStateOf<TaskSaid?>(null)
        private set
    /** Why the last new items were refused, until something else is written. */
    var addRefusal by mutableStateOf<Refusal?>(null)

    /** Ticks are on their way to the store, and the page is ahead of it. */
    internal val isTicking get() = waiting > 0
    private var waiting = 0
    /** The ticks the next one joins, from the first tap on, for a hit of the search is counted only after its list is read. */
    private var gathering: TaskTicks? = null
    private val queue = Mutex()

    fun close() = show(null)
    fun corrected() { refusal = null; isUnsaved = false }
    fun heard(what: TaskSaid) { if (said === what) say(null) }

    fun askNewList() = show(TaskWindow.List(null, "", TaskColor.NONE))
    fun askList(list: TaskList) = show(TaskWindow.List(list.id, list.name, TaskColor.of(list.color)))
    fun askNewSection(list: String) = show(TaskWindow.Section(list, null, ""))
    fun askSection(list: String, section: TaskLine.Section) = show(TaskWindow.Section(list, section.id, section.name))
    fun askTitle(item: TaskItem) = show(TaskWindow.Title(item.id, item.title))

    /** Asks where [ids] of the open list shall go. */
    fun askGoal(ids: Set<String>) {
        val list = browser.open ?: return
        val items = list.contents.tops(ids)
        val spots = items.map { item -> Spot(list.list.id, list.contents.sections.find { item in it.items }?.id) to (item.depth == 0) }.distinct()
        val here = spots.singleOrNull()?.takeIf { it.second }?.first
        scope.launch { stored(null) { val goals = withContext(background) { shelf.goals() }; if (window == null && browser.open?.list?.id == list.list.id) show(TaskWindow.Move(items, goals, here)) } }
    }

    fun name(window: TaskWindow.List) {
        val name = window.field.text.trim().toString()
        if (name.isEmpty()) return
        run({ if (window.id == null) createList(name, window.color) else changeList(window.id, name, window.color) }, { answer -> if (window.id == null) answer.made.firstOrNull()?.let(browser::open) }) {
            TaskSaid.Done(it, if (window.id == null) TaskDeed.CreateList else TaskDeed.ChangeList, name)
        }
    }

    fun name(window: TaskWindow.Section) {
        val name = window.field.text.trim().toString()
        if (name.isEmpty()) return
        run({ if (window.id == null) createSection(window.list, name) else renameSection(window.id, name) }, { answer -> if (window.id == null) answer.made.firstOrNull()?.let(browser::aim) }) {
            TaskSaid.Done(it, if (window.id == null) TaskDeed.CreateSection else TaskDeed.RenameSection, name)
        }
    }

    fun name(window: TaskWindow.Title) {
        val title = window.field.text.lines().joinToString(" ") { it.trim() }.trim()
        if (title.isEmpty()) return
        run({ rename(window.item, title) }) { TaskSaid.Done(it, TaskDeed.Rename, title) }
    }

    fun move(window: TaskWindow.Move, to: Spot, name: String) = run({ move(window.items.map { it.id }, to) }) { TaskSaid.Done(it, TaskDeed.Move, name, window.items.size) }

    /** Puts the item where the person dragged it to. */
    fun place(item: String, to: TaskPlace) {
        val list = browser.open ?: return
        // An order that runs the other way around is shown from its end.
        val behind = if (list.sorting.desc) to.after else to.before
        val isBelow = list.contents.all.find { it.id == item }?.depth != 0
        quietly { place(item, if (isBelow) null else Spot(list.list.id, to.section), behind) }
    }
    fun placeList(id: String, behind: String?) = quietly { placeList(id, behind) }
    fun placeSection(id: String, behind: String?) = quietly { placeSection(id, behind) }

    fun delete(list: TaskList) = run({ deleteList(list.id) }, { if (browser.open?.list?.id == list.id) browser.open(null) }) { TaskSaid.Done(it, TaskDeed.DeleteList, list.name) }
    fun delete(section: TaskLine.Section) = run({ deleteSection(section.id) }) { TaskSaid.Done(it, TaskDeed.DeleteSection, section.name) }

    /** With their subtasks. */
    fun delete(ids: Set<String>) {
        val contents = browser.open?.contents ?: return
        val items = contents.tops(ids).ifEmpty { return }
        browser.endSelection()
        run({ delete(items.map { it.id }) }) { TaskSaid.Done(it, TaskDeed.Delete, items.singleOrNull()?.title.orEmpty(), items.size, items.sumOf { item -> contents.below(item.id).size }) }
    }

    /** Every done item of the open list that has nothing open below it. */
    fun clearDone() {
        val contents = browser.open?.contents ?: return
        delete(contents.finished())
    }

    /** One item for each line of [text]. [refused] gives back what could not be stored. */
    fun add(text: String, refused: (String) -> Unit) {
        val list = browser.open?.list?.id ?: return
        val titles = text.lines().map { it.trim() }.filter { it.isNotEmpty() }.ifEmpty { return }
        val section = browser.target
        browser.aim(section)
        addRefusal = null
        scope.launch {
            var answer: Answer? = null
            stored(null) { answer = withContext(background) { shelf.add(titles, Spot(list, section)) } }
            when (val now = answer) {
                is Answer.Done -> { now.made.firstOrNull()?.let { browser.arrived(it, section) }; browser.reload() }
                // the section went away meanwhile: the person says anew where to
                is Answer.Refused -> { if (now.why == Refusal.Gone) say(TaskSaid.Gone) else if (browser.open?.list?.id == list) addRefusal = now.why; refused(titles.joinToString("\n")); browser.reload() }
                // only a note is compared before it is written
                is Answer.Changed, null -> refused(titles.joinToString("\n"))
            }
        }
    }

    /**
     * Ticks [ids], or opens them again. The page shows it at once. [of] is their list, when that may not be the open one: it is read first
     * then, for only the list knows what goes along.
     */
    fun tick(ids: Set<String>, done: Boolean, of: String? = null) {
        if (ids.isEmpty()) return
        browser.endSelection()
        val ticks = gathering ?: TaskTicks().also { gathering = it }
        val here = browser.open?.contents?.takeIf { shown -> ids.all { id -> shown.all.any { it.id == id } } }
        var turned = here?.turned(ids, done) ?: ids
        fun count() {
            ticks.add(ids, done, turned)
            if (ticks.isNothing) { if ((said as? TaskSaid.Ticks)?.ticks === ticks) say(null) } else if ((said as? TaskSaid.Ticks)?.ticks !== ticks) say(TaskSaid.Ticks(ticks))
        }
        val atOnce = here != null || of == null
        var isCounted = atOnce
        browser.ticked(ids, done, System.currentTimeMillis())
        waiting++
        scope.launch {
            var isStored = false
            try {
                stored(null) {
                    if (!atOnce) {
                        withContext(background) { of?.let(shelf::list) }?.let { turned = it.contents.turned(ids, done) }
                        count()
                        isCounted = true
                    }
                    val answer = withContext(background) { shelf.tick(ids.toList(), done, ticks.step) }
                    isStored = true
                    when (answer) {
                        is Answer.Done -> {
                            // the step was closed by somebody else: what is said from here on is about the new one
                            if (ticks.step != null && answer.step != null && answer.step != ticks.step) began(ids, done, turned, answer.step) else ticks.step = answer.step ?: ticks.step
                        }
                        is Answer.Refused -> { browser.endHold(); say(TaskSaid.Gone) }
                        is Answer.Changed -> browser.failed()
                    }
                }
                if (!isStored) {
                    browser.endHold()
                    // what was ticked before this one is stored, and can still be taken back
                    if (isCounted) { ticks.add(ids, !done, turned); if (ticks.isNothing && (said as? TaskSaid.Ticks)?.ticks === ticks) say(null) }
                }
            } finally { if (--waiting == 0) browser.reload() }
        }
        // after the change is on its way: the bar that goes ends the step, and that waits for the change
        if (atOnce) count()
    }
    private fun began(ids: Set<String>, done: Boolean, turned: Set<String>, step: String) {
        if (said !is TaskSaid.Ticks) return
        val anew = TaskTicks().also { it.step = step; it.add(ids, done, turned) }
        gathering = anew
        said = TaskSaid.Ticks(anew)
    }

    /** Takes back what was done, or that undo. */
    fun undo(what: TaskSaid) {
        browser.endHold()
        scope.launch {
            stored(null) {
                val done = when (what) {
                    is TaskSaid.Done -> what
                    is TaskSaid.Undone -> what.what.copy(step = what.step)
                    // all of them are stored by now, because one change waits for the other
                    is TaskSaid.Ticks -> what.ticks.run { step?.let { if (done > 0) TaskSaid.Done(it, TaskDeed.Tick, count = done) else TaskSaid.Done(it, TaskDeed.Untick, count = opened) } }
                    TaskSaid.TooLate, TaskSaid.Gone -> null
                } ?: return@stored
                say(null)
                val undone = withContext(background) { if (what is TaskSaid.Ticks) shelf.endTicks(done.step); shelf.undo(done.step) }
                browser.renew()
                say(when (undone) {
                    is Undone.Back -> if (what is TaskSaid.Undone) done.copy(step = undone.step) else TaskSaid.Undone(undone.step, done, undone.lost)
                    Undone.Late -> TaskSaid.TooLate
                })
                browser.reload()
            }
        }
    }

    /** A change that is seen where it happens, and needs no words. */
    internal fun quietly(what: TaskShelf.() -> Answer) {
        scope.launch { stored(null) { if (withContext(background) { shelf.what() } is Answer.Refused) say(TaskSaid.Gone); browser.renew(); browser.reload() } }
    }

    /** Ticks go on in one step until the bar at the bottom says something else, or nothing. */
    private fun say(next: TaskSaid?) {
        val ticks = (said as? TaskSaid.Ticks)?.ticks
        said = next
        gathering = (next as? TaskSaid.Ticks)?.ticks
        if (ticks != null) scope.launch { queue.withLock { ticks.step?.let { step -> try { withContext(background) { shelf.endTicks(step) } } catch (cancelled: CancellationException) { throw cancelled } catch (_: Exception) { } } } }
    }

    private fun show(next: TaskWindow?) { window = next; refusal = null; isUnsaved = false; isBusy = false }

    private fun run(what: TaskShelf.() -> Answer, then: (Answer.Done) -> Unit = {}, done: (step: String) -> TaskSaid) {
        val from = window
        if (from != null && isBusy) return
        isBusy = from != null
        refusal = null
        isUnsaved = false
        scope.launch {
            stored(from) {
                when (val answer = withContext(background) { shelf.what() }) {
                    is Answer.Done -> { if (window === from) close(); browser.endSelection(); answer.step?.let { say(done(it)) }; browser.reload(); then(answer) }
                    is Answer.Refused -> when {
                        answer.why == Refusal.Gone -> { if (window === from) close(); say(TaskSaid.Gone); browser.renew(); browser.reload() }
                        window === from && from != null -> refusal = answer.why
                        else -> browser.failed()
                    }
                    is Answer.Changed -> browser.failed()
                }
            }
        }
    }

    /** One at a time, in the order they were asked for. */
    private suspend fun stored(from: TaskWindow?, change: suspend () -> Unit) = queue.withLock {
        try {
            change()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            if (from != null && window === from) isUnsaved = true else { browser.failed(); browser.reload() }
        } finally {
            if (from != null && window === from) isBusy = false
        }
    }
}
