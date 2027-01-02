package app.iris.notes

import app.iris.ui.list.Found
import app.iris.ui.list.Piece
import app.iris.ui.list.Sorting
import java.time.LocalDateTime
import java.time.ZoneId

/** Invented notes in the way the core keeps them. Today is Wednesday, 23 December 2026. [asked] is called with each question, on its thread. */
internal class SampleShelf(private val asked: (String) -> Unit = {}) : NoteShelf {
    private class Dir(val id: String, val parent: String?, val name: String, var sorting: Sorting<NoteSort>)
    private val top = TopLevelSorting
    private var topSorting = top
    private val dirs = mutableListOf<Dir>()
    private val notes = mutableListOf<Pair<String?, NoteLine>>()
    var refuses = false

    fun dir(id: String, parent: String?, name: String, sorting: Sorting<NoteSort> = top) { dirs += Dir(id, parent, name, sorting) }
    fun note(id: String, dir: String?, title: String, preview: String = "", modified: String = "2026-12-22T10:00", pinned: Boolean = false, vararg tags: String, created: String = modified) {
        notes += dir to NoteLine(id, title, preview, at(created), at(modified), pinned, tags.toList())
    }
    /** Tags no note carries, besides those that notes have. */
    private val loose = mutableListOf("Rezept")
    private var states = 0
    private val steps = mutableMapOf<String, Triple<List<Dir>, List<Pair<String?, NoteLine>>, List<String>>>()
    private var last = ""
    /** Runs [what] as one step. */
    private fun step(asked: String, what: () -> Refusal?): Answer {
        asked(asked)
        check(!refuses) { "full" }
        val before = Triple(dirs.toList(), notes.toList(), loose.toList())
        what()?.let { return Answer.Refused(it) }
        last = "step${states++}"; steps[last] = before
        return Answer.Done(last)
    }
    private fun nameTaken(name: String, parent: String?, but: String? = null) = dirs.any { it.parent == parent && it.id != but && it.name.equals(name, true) }
    private fun fault(name: String, parent: String?, but: String? = null) = if (name.length > 80) Refusal.NameTooLong(name, 80) else if (nameTaken(name, parent, but)) Refusal.NameTaken(name) else null
    private fun below(id: String): Set<String> = setOf(id) + dirs.filter { it.parent == id }.flatMap { below(it.id) }

    override fun folders(): List<FolderName> {
        asked("folders")
        fun of(parent: String?, depth: Int): List<FolderName> = dirs.filter { it.parent == parent }.flatMap { listOf(FolderName(it.id, it.name, depth)) + of(it.id, depth + 1) }
        return of(null, 0)
    }
    override fun tags(notes: Set<String>): List<TagUse> {
        asked("tags")
        return (this.notes.flatMap { it.second.tags } + loose).distinct().sorted().map { tag -> TagUse(tag, this.notes.count { it.second.id in notes && tag in it.second.tags }) }
    }
    override fun create(parent: String?, name: String) = step("create $name in $parent") { fault(name, parent) ?: null.also { dir("new$states", parent, name) } }
    override fun rename(folder: String, name: String) = step("rename $folder $name") {
        val dir = dirs.firstOrNull { it.id == folder } ?: return@step Refusal.Gone
        fault(name, dir.parent, folder) ?: null.also { dirs[dirs.indexOf(dir)] = Dir(dir.id, dir.parent, name, dir.sorting) }
    }
    override fun move(ids: Set<String>, to: String?) = step("move $ids to $to") {
        val moved = dirs.filter { it.id in ids }
        if (moved.any { to in below(it.id) }) return@step Refusal.InItself
        moved.firstOrNull { nameTaken(it.name, to, it.id) }?.let { return@step Refusal.NameTaken(it.name) }
        dirs.replaceAll { if (it.id in ids) Dir(it.id, to, it.name, it.sorting) else it }
        notes.replaceAll { if (it.second.id in ids) to to it.second else it }
        null
    }
    override fun tag(notes: Set<String>, add: Set<String>, remove: Set<String>) = step("tag $notes +$add -$remove") {
        add.firstOrNull { it.length > 40 }?.let { return@step Refusal.NameTooLong(it, 40) }
        this.notes.replaceAll { (dir, n) -> dir to if (n.id in notes) n.copy(tags = (n.tags + add - remove).distinct()) else n }
        null
    }
    override fun delete(ids: Set<String>) = step("delete $ids") {
        val gone = ids.filter { id -> dirs.any { it.id == id } }.flatMap { below(it) }.toSet()
        dirs.removeAll { it.id in gone }
        notes.removeAll { it.first in gone || it.second.id in ids }
        null
    }
    /** Only the last step can be taken back here. */
    override fun undo(step: String): Undone {
        asked("undo $step")
        val before = steps[step].takeIf { step == last } ?: return Undone.Late
        step("undone") { dirs.clear(); dirs += before.first; notes.clear(); notes += before.second; loose.clear(); loose += before.third; null }
        return Undone.Back(last, emptyList())
    }
    override fun pin(note: String, pinned: Boolean) = step("pin $note $pinned") { notes.replaceAll { (dir, n) -> dir to if (n.id == note) n.copy(pinned = pinned) else n }; null }
    private fun written(id: String, asked: String, what: () -> Unit): Written { step(asked) { what(); null }; return Written.Done(checkNotNull(note(id)), last) }
    override fun begin(folder: String?, title: String, text: String) = "new$states".let { id -> written(id, "begin in $folder") { note(id, folder, title, text) } }
    override fun write(id: String, title: String?, text: String?, step: String?) =
        written(id, "write $id") { notes.replaceAll { (dir, n) -> dir to if (n.id == id) n.copy(name = title ?: n.name, preview = text ?: n.preview) else n } }
    override fun again(note: Note) = "new$states".let { id -> written(id, "again ${note.id}") { note(id, note.folder, note.title, note.text, pinned = note.pinned, tags = note.tags.toTypedArray()) } }
    override fun end(step: String) { asked("end $step") }
    override fun note(id: String): Note? = notes.firstOrNull { it.second.id == id }?.second?.let { Note(id, it.name, it.preview, it.created, it.modified, it.pinned, it.tags) }

    fun remove(id: String) { notes.removeAll { it.second.id == id }; dirs.removeAll { it.id == id } }

    private fun count(id: String): Int = notes.count { it.first == id } + dirs.filter { it.parent == id }.sumOf { count(it.id) }
    private fun way(id: String?): List<Place> = id?.let { dirs.first { d -> d.id == it } }?.let { way(it.parent) + Place(it.id, it.name) } ?: listOf(Place(null, ""))

    override fun folder(id: String?): Folder? {
        asked("folder $id")
        val dir = dirs.firstOrNull { it.id == id }
        if (id != null && dir == null) return null
        val sorting = dir?.sorting ?: topSorting
        fun <T> List<T>.arranged(name: (T) -> String, made: (T) -> Long, changed: (T) -> Long) = when (sorting.by) {
            NoteSort.Manual -> this; NoteSort.Name -> sortedBy(name); NoteSort.Created -> sortedBy(made); NoteSort.Modified -> sortedBy(changed)
        }.let { if (sorting.desc) it.reversed() else it }
        return Folder(
            Place(id, dir?.name.orEmpty()), way(id).dropLast(1), sorting,
            dirs.filter { it.parent == id }.map { FolderLine(it.id, it.name, count(it.id)) },
            notes.filter { it.first == id }.map { it.second }.arranged({ it.name }, { it.created.epochSecond }, { it.modified.epochSecond }).sortedBy { !it.pinned },
        )
    }

    override fun search(query: String): Found<NoteHit> {
        asked("search $query")
        val (short, long) = query.trim().split(' ').partition { it.length < 3 }
        val leftOut = if (long.isEmpty()) emptyList() else short.filter { word -> notes.none { it.second.preview.contains(word, true) } }
        val word = (long.ifEmpty { short }).joinToString(" ")
        fun mark(text: String): List<Piece> {
            val at = text.indexOf(word, ignoreCase = true)
            return if (at < 0) listOf(Piece(text)) else listOf(Piece(text.take(at)), Piece(text.substring(at, at + word.length), true), Piece(text.drop(at + word.length))).filter { it.text.isNotEmpty() }
        }
        val hits = notes.filter { (_, n) -> n.name.contains(word, true) || n.preview.contains(word, true) }.sortedBy { !it.second.name.contains(word, true) }
        return Found(query, hits.take(50).map { (dir, n) -> NoteHit(n.id, mark(n.name), if (n.name.contains(word, true)) emptyList() else mark(n.preview), way(dir).drop(1).map { it.name }) }, hits.size, leftOut)
    }

    override fun sort(folder: String?, sorting: Sorting<NoteSort>) {
        asked("sort $folder ${sorting.by} ${sorting.desc}")
        check(!refuses) { "full" }
        if (folder == null) topSorting = sorting else dirs.first { it.id == folder }.sorting = sorting
    }

    override fun place(line: Line, folder: String?, behind: String?) {
        val id = line.id
        asked("place $id behind $behind")
        check(!refuses) { "full" }
        fun <T> MutableList<T>.put(key: (T) -> String) {
            val item = first { key(it) == id }
            remove(item)
            add(if (behind == null) 0 else indexOfFirst { key(it) == behind } + 1, item)
        }
        if (dirs.any { it.id == id }) dirs.put { it.id } else notes.put { it.second.id }
    }

    companion object {
        val zone: ZoneId = ZoneId.of("Europe/Berlin")
        fun at(time: String) = LocalDateTime.parse(time).atZone(zone).toInstant()!!

        fun filled(asked: (String) -> Unit = {}) = SampleShelf(asked).apply {
            dir("home", null, "Haushalt"); dir("school", null, "Schule"); dir("trip", null, "Urlaub Ostsee")
            dir("recipes", "home", "Rezepte"); dir("maths", "school", "Mathe"); dir("geometry", "maths", "Geometrie", Sorting(NoteSort.Manual, false))
            dir("exam", "geometry", "Klausur Januar"); dir("empty", "trip", "Karten")
            note("wifi", null, "WLAN für Gäste", "Netz Birkenhof, das Passwort hängt am Kühlschrank", "2026-12-03T18:00", true)
            note("gifts", null, "Geschenkideen", "Für Mira: Puzzle mit 1000 Teilen", "2026-12-23T09:12", tags = arrayOf("Weihnachten"))
            note("films", null, "Film-Liste", "Der stille Hafen, Nordlicht, Die Uhrmacherin", "2026-12-22T20:00")
            note("shelf", null, "Maße vom Regal", "80 breit, 30 tief, 202 hoch", "2026-12-12T11:00", tags = arrayOf("Wohnung"))
            note("rice", "recipes", "Milchreis", "Einen Liter, 250 g Rundkornreis"); note("breakfast", "home", "Frühstück für Gäste", "Brötchen, Hafermilch, Butter, zwei Sorten Käse")
            note("pack", "trip", "Packliste", "Sonnencreme, Sonnenmilch für Kinder, Hut")
            note("pythagoras", "geometry", "Pythagoras", "In jedem rechtwinkligen Dreieck gilt a² + b² = c²", "2026-12-23T14:20", tags = arrayOf("Klausur"))
            note("rays", "geometry", "Strahlensätze", "Zwei Geraden durch einen Punkt", "2026-12-21T16:00")
            note("questions", "geometry", "Hausaufgaben, Fragen an die Lehrkraft", "Aufgabe 4b verstehe ich nicht", "2026-12-17T16:00")
            repeat(4) { note("exam$it", "exam", "Übung ${it + 1}") }
        }
    }
}
