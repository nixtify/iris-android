package app.iris.notes

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** The window that is open over the page, with what was entered in it so far. */
internal sealed interface NotesWindow {
    /** Asks for the name of [folder], or of a new one in [parent]. */
    class Name(val folder: String?, val parent: String?, name: String) : NotesWindow {
        val field = TextFieldState(name, TextRange(0, name.length))
    }
    class Move(val ids: Set<String>, val targets: List<Target>) : NotesWindow
    class Tags(val notes: Set<String>, val choice: TagChoice) : NotesWindow
}

/** A place to move to. [id] null: the top level. [isHere]: what is moved lies there already. [isInside]: it is moved itself, or lies in what is. */
data class Target(val id: String?, val name: String, val depth: Int, val isHere: Boolean, val isInside: Boolean)

/** What the bar at the bottom says once. */
sealed interface Said {
    /** [step] is done and can be taken back. [name] is that of a folder: the new one, or where to. */
    data class Done(val step: String, val deed: Deed, val name: String = "", val folders: Int = 0, val notes: Int = 0) : Said
    /** [what] was taken back with [step], which can be taken back too. [lost] are tags that are gone since and did not come back. */
    data class Undone(val step: String, val what: Done, val lost: List<String>) : Said
    /** What was to be taken back has been changed since. */
    data object TooLate : Said
    /** A folder or a note that is not there any more. */
    data object Gone : Said
}
enum class Deed { Create, Rename, Move, Tag, Delete }

/** What the person does to folders and notes. One change after the other goes to [shelf], each is one step, and each can be taken back. */
@Stable
internal class NotesChanges(private val shelf: NoteShelf, private val browser: NotesBrowser, private val scope: CoroutineScope, private val background: CoroutineContext) {
    var window by mutableStateOf<NotesWindow?>(null)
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
    var said by mutableStateOf<Said?>(null)
        private set

    private val queue = Mutex()

    fun close() = show(null)
    /** [name] is being typed now: what was said about another one no longer holds. */
    fun corrected(name: String) {
        if (name == (refusal as? Refusal.NameTooLong)?.name || name == (refusal as? Refusal.NameUnusable)?.name) return
        refusal = null
        isUnsaved = false
    }
    fun heard(what: Said) { if (said === what) said = null }

    /** Opens the window for a new folder in the open one. */
    fun askNewFolder() = show(NotesWindow.Name(null, browser.folder?.at?.id, ""))

    /** Opens the window for the name of the open folder. */
    fun askName() { browser.folder?.at?.let { if (it.id != null) show(NotesWindow.Name(it.id, null, it.name)) } }

    /** Asks where [ids] shall go, which are lines of the open folder or that folder itself. */
    fun askTarget(ids: Set<String>) {
        val folder = browser.folder ?: return
        val here = if (folder.at.id in ids) folder.above.last().id else folder.at.id
        ask({ shelf.folders() }) { all -> NotesWindow.Move(ids, targets(all, ids, here)) }
    }

    fun askTags(notes: Set<String>) = ask({ shelf.tags(notes) }) { NotesWindow.Tags(notes, TagChoice(it, notes.size)) }

    fun name(window: NotesWindow.Name) {
        val name = window.field.text.trim().toString()
        if (name.isEmpty()) return
        run({ if (window.folder == null) create(window.parent, name) else rename(window.folder, name) }) { Said.Done(it, if (window.folder == null) Deed.Create else Deed.Rename, name) }
    }

    fun move(window: NotesWindow.Move, to: Target) {
        val (folders, notes) = counted(window.ids)
        run({ move(window.ids, to.id) }) { Said.Done(it, Deed.Move, to.name, folders, notes) }
    }

    fun tag(window: NotesWindow.Tags) {
        val choice = window.choice
        choice.take()
        if (choice.added.isEmpty() && choice.removed.isEmpty()) return close()
        run({ tag(window.notes, choice.added, choice.removed) }) { Said.Done(it, Deed.Tag, notes = window.notes.size) }
    }

    fun delete(ids: Set<String>) {
        val (folders, notes) = doomed(ids)
        browser.endSelection()
        run({ delete(ids) }) { Said.Done(it, Deed.Delete, "", folders, notes) }
    }

    /** Deletes the open note, which may lie in another folder than the open one. */
    fun delete(note: Note) = run({ delete(setOf(note.id)) }) { Said.Done(it, Deed.Delete, notes = 1) }

    /** A note that was pinned or let go, and how it is now, until its page shows it. */
    var pinned by mutableStateOf<Pair<String, Boolean>?>(null)
        private set
    fun pinIsShown() { pinned = null }

    fun pin(note: String, pinned: Boolean) = scope.launch {
        stored(null) { if (withContext(background) { shelf.pin(note, pinned) } is Answer.Done) this@NotesChanges.pinned = note to pinned else said = Said.Gone; browser.reload() }
    }

    /** A note that was tapped, with its text, until its page opens. */
    var opened by mutableStateOf<Note?>(null)
        private set
    fun takeOpened(): Note? = opened.also { opened = null }

    /** Reads the note [id] for [opened], unless the person has gone somewhere else by then. */
    fun read(id: String) {
        val from = browser.folder?.at to browser.isSearching
        pinned = null
        scope.launch {
            stored(null) {
                val note = withContext(background) { shelf.note(id) }
                if (note == null) { said = Said.Gone; browser.reload() } else if (from == browser.folder?.at to browser.isSearching) opened = note
            }
        }
    }

    /** The order of the open folder. No step of its own: whoever wants the old order back sets it. */
    fun arrange(what: NoteShelf.() -> Unit) = scope.launch { stored(null) { withContext(background) { shelf.what() }; browser.reload() } }

    /** Takes back what was done, or that undo. */
    fun undo(what: Said) {
        heard(what)
        val (step, deed) = when (what) { is Said.Done -> what.step to what; is Said.Undone -> what.step to what.what; Said.TooLate, Said.Gone -> return }
        scope.launch {
            stored(null) {
                said = when (val undone = withContext(background) { shelf.undo(step) }) {
                    is Undone.Back -> if (what is Said.Undone) deed.copy(step = undone.step) else Said.Undone(undone.step, deed, undone.lost)
                    Undone.Late -> Said.TooLate
                }
                browser.reload()
            }
        }
    }

    private fun counted(ids: Set<String>): Pair<Int, Int> = ids.count { browser.folder?.line(it) is NoteLine }.let { ids.size - it to it }

    /** A folder that is only emptied does not count, what was in it does. */
    private fun doomed(ids: Set<String>): Pair<Int, Int> {
        val (folders, notes) = counted(ids)
        val stays = browser.folder?.run { this.folders.filter { it.id in ids } + listOfNotNull(itself(ids)) }.orEmpty().firstOrNull { it.stays } ?: return folders to notes
        return folders - 1 to notes + stays.notes
    }

    private fun show(next: NotesWindow?) { window = next; refusal = null; isUnsaved = false; isBusy = false }

    /** Opens a window once what it shows was read, unless the page has gone on meanwhile. */
    private fun <T> ask(read: () -> T, open: (T) -> NotesWindow) {
        val at = browser.folder?.at
        scope.launch { stored(null) { val answer = withContext(background) { read() }; if (window == null && browser.folder?.at == at) show(open(answer)) } }
    }

    private fun run(what: NoteShelf.() -> Answer, done: (step: String) -> Said) {
        val from = window
        if (from != null && isBusy) return
        isBusy = from != null
        refusal = null
        isUnsaved = false
        scope.launch {
            stored(from) {
                when (val answer = withContext(background) { shelf.what() }) {
                    is Answer.Done -> { if (window === from) close(); browser.endSelection(); answer.step?.let { said = done(it) }; browser.reload() }
                    is Answer.Changed -> error("only for what is written")
                    is Answer.Refused -> when {
                        answer.why == Refusal.Gone -> { if (window === from) close(); said = Said.Gone; browser.reload() }
                        window === from && from != null -> { (from as? NotesWindow.Tags)?.choice?.putBack(answer.why); refusal = answer.why }
                        else -> browser.failed()
                    }
                }
            }
        }
    }

    /** One at a time, in the order they were asked for, and to the end, also when the menu is left meanwhile. */
    private suspend fun stored(from: NotesWindow?, change: suspend () -> Unit) = withContext(NonCancellable) {
        queue.withLock {
            try {
                change()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (from != null && window === from) isUnsaved = true else browser.failed()
            } finally {
                if (window === from) isBusy = false
            }
        }
    }

    internal companion object {
        fun targets(all: List<FolderName>, ids: Set<String>, here: String?): List<Target> = buildList {
            add(Target(null, "", 0, here == null, false))
            // folders below one that is moved follow right behind it, and are deeper
            var inside = Int.MAX_VALUE
            for (folder in all) {
                if (folder.depth <= inside) inside = if (folder.id in ids) folder.depth else Int.MAX_VALUE
                add(Target(folder.id, folder.name, folder.depth + 1, folder.id == here, inside != Int.MAX_VALUE))
            }
        }
    }
}
