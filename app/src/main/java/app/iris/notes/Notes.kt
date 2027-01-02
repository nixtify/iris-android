package app.iris.notes

import app.iris.core.CoreWorkspace.Access
import app.iris.ui.list.Found
import app.iris.ui.list.Piece
import app.iris.ui.list.Sorting
import java.time.Instant

/** The names of the core (`iris-store`, notes/listing.rs) are the same in small letters. */
enum class NoteSort { Manual, Name, Created, Modified }

/** Newest change first: what the top level starts with, which has no folder that could keep it. */
val TopLevelSorting = Sorting(NoteSort.Modified, desc = true)

/** A folder on the way to another one. [id] null: the top level, which the page names. */
data class Place(val id: String?, val name: String)

/** What stands as a line in a folder. */
sealed interface Line { val id: String; val name: String }

/** [notes] counts those in the folders below it too. [isInbox]: notes without a place go there, the old ones and what is dictated. */
data class FolderLine(override val id: String, override val name: String, val notes: Int, val isInbox: Boolean = false) : Line {
    /** Deleting it only empties it: the next note without a place would make a new one of the same name, and the old one could not come back. */
    val stays get() = isInbox && notes > 0
}

/** [preview] is the first line of the text without the signs of Markdown, empty when there is none or when the title says the same. */
data class NoteLine(
    override val id: String, override val name: String, val preview: String, val created: Instant, val modified: Instant,
    val pinned: Boolean = false, val tags: List<String> = emptyList(),
) : Line

/** What a folder holds, in the order it is shown. [above] leads from the top level to the folder this one lies in; at the top it is empty. */
internal data class Folder(
    val at: Place, val above: List<Place>, val sorting: Sorting<NoteSort>, val folders: List<FolderLine>, val notes: List<NoteLine>,
    /** What can be done with the notes. Short of [Access.Full] all of them that can be read stand at the top level, and nothing can be changed. */
    val access: Access = Access.Full,
    val isInbox: Boolean = false,
) {
    val isTop get() = at.id == null
    val count get() = folders.sumOf { it.notes } + notes.size
    /** The groups of the page: folders, what is pinned, the other notes. */
    val groups: List<List<Line>> get() = listOf(folders, notes.filter { it.pinned }, notes.filterNot { it.pinned })
    fun line(id: String): Line? = folders.firstOrNull { it.id == id } ?: notes.firstOrNull { it.id == id }
}

/** A note that a search found. [found] is the place in its text, empty when all words are in the title; [folder] names the way to it. */
data class NoteHit(val id: String, val title: List<Piece>, val found: List<Piece>, val folder: List<String>)

/** A folder in the tree of all of them, [depth] levels below the top. */
data class FolderName(val id: String, val name: String, val depth: Int)

/** Every tag there is, and for the notes that were asked about how many of them carry it. */
data class TagUse(val name: String, val carriers: Int)

/** Where notes come from: the core's store ([CoreShelf]), or one of a test. Every function may take its time and is never called on the main thread. */
internal interface NoteShelf {
    /** Null when there is no such folder (any more). */
    fun folder(id: String?): Folder?
    fun search(query: String): Found<NoteHit>
    fun sort(folder: String?, sorting: Sorting<NoteSort>)
    /** Puts [line] of [folder] right behind [behind] in the order of the person's own hand, or first. */
    fun place(line: Line, folder: String?, behind: String?)
    /** Null when there is no such note (any more). */
    fun note(id: String): Note?

    /** All folders, each right before those in it, neighbours in the order their folder shows them in. */
    fun folders(): List<FolderName>
    /** Every tag by name, and how many of [notes] carry it. */
    fun tags(notes: Set<String>): List<TagUse>

    // Each of these is one step, however many notes and folders it is about.
    fun create(parent: String?, name: String): Answer
    fun rename(folder: String, name: String): Answer
    /** [ids] are folders and notes. */
    fun move(ids: Set<String>, to: String?): Answer
    /** Gives all of [notes] the tags [add], which may be new ones, and takes [remove] from those that have them. */
    fun tag(notes: Set<String>, add: Set<String>, remove: Set<String>): Answer
    /** Folders go with all that is in them. */
    fun delete(ids: Set<String>): Answer
    fun pin(note: String, pinned: Boolean): Answer

    // What is written on the page of a note goes into one step, however often it is stored. The step stays open until [end].
    /** A new note in [folder], at the top level when that is gone. */
    fun begin(folder: String?, title: String, text: String): Written
    /** Gives the note [id] another [title] or [text]; null leaves it. Goes on with [step], or begins one. */
    fun write(id: String, title: String?, text: String?, step: String?): Written
    /** Makes [note] again, which was deleted, where it was and with its tags. */
    fun again(note: Note): Written
    fun end(step: String)

    /** [step] may be an undo itself. */
    fun undo(step: String): Undone
}
