package app.iris.tasks

import android.content.Context
import app.iris.core.CoreWorkspace
import app.iris.core.CoreWorkspace.Access
import app.iris.core.CoreWorkspace.Part
import app.iris.lists.ListBook
import app.iris.notes.Answer
import app.iris.notes.NotesCore
import app.iris.notes.NotesFailed
import app.iris.notes.Undone
import app.iris.notes.change
import app.iris.notes.map
import app.iris.notes.query
import app.iris.notes.text
import app.iris.notes.texts
import app.iris.ui.list.Found
import app.iris.ui.list.Piece
import app.iris.ui.list.Sorting
import java.time.Clock
import java.time.DateTimeException
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import org.json.JSONObject

/** The lists in the core's workspace. When the store cannot do it, [NotesFailed] is thrown. [clock] says when and where the person is. */
internal class CoreTasks(private val context: Context, private val clock: () -> Clock = Clock::systemDefaultZone) : TaskShelf {
    private val core = NotesCore(context, Part.Lists)
    private val book = ListBook(context)

    override fun lists(): Overview {
        val access = CoreWorkspace.now(context, Part.Lists).access
        return if (access == Access.Full) Overview(all()) else Overview(old().map { it.list }, access)
    }

    private fun all() = core.ask(here("lists")).getJSONArray("lists").map { list(it, it.getInt("overdue")) }

    /** Whatever can be read, while the lists cannot be changed. */
    private fun old(): List<OpenList> {
        val kept = try { book.all().lists } catch (_: NotesFailed) { emptyList() }
        return kept.map { list ->
            val items = list.items.map { TaskItem(it.id, it.title, it.depth, if (it.done) 0 else null, remark = it.detail) }
            OpenList(TaskList(list.id, list.name, open = list.open, total = items.size), Sorting(TaskSort.MANUAL, false), TaskContents(items))
        }
    }

    override fun list(id: String): OpenList? {
        if (CoreWorkspace.now(context, Part.Lists).access != Access.Full) return old().find { it.list.id == id }
        val found = core.find(here("list", "id" to id)) ?: return null
        val sections = found.getJSONArray("sections").map { TaskSection(it.getString("id"), it.getString("name"), items(it)) }
        val contents = TaskContents(items(found), sections)
        val list = found.getJSONObject("list")
        return OpenList(list(list, contents.all.count { it.overdue }), Sorting(TaskSort.of(list.getString("sort")), list.getBoolean("desc")), contents)
    }

    override fun search(query: String): Found<TaskHit> {
        val found = core.ask(here("search_items", "text" to query))
        val hits = found.getJSONArray("hits").map {
            val list = it.getJSONObject("list")
            TaskHit(item(it.getJSONObject("item")), pieces(it, "title"), pieces(it, "found"), list.getString("id"), list.text("name").orEmpty())
        }
        return Found(query, hits, found.getInt("total"), found.texts("left_out"))
    }

    override fun goals(): List<Goal> = all().mapNotNull { list -> list(list.id)?.let { open -> Goal(list, open.contents.sections.map { it.id to it.name }) } }

    override fun createList(name: String, color: TaskColor) = core.apply(change("list.create", "name" to name, "color" to color.key))
    override fun changeList(id: String, name: String, color: TaskColor) = core.apply(change("list.update", "id" to id, "name" to name, "color" to color.key))
    override fun sort(list: String, sorting: Sorting<TaskSort>) = core.apply(change("list.update", "id" to list, "sort" to sorting.by.named, "desc" to sorting.desc))
    override fun placeList(id: String, behind: String?) = core.apply(change("list.place", "id" to id, "slot" to slot(behind)))
    override fun deleteList(id: String) = core.apply(change("list.delete", "id" to id, "with_content" to true))
    override fun createSection(list: String, name: String) = core.apply(change("section.create", "list_id" to list, "name" to name))
    override fun renameSection(id: String, name: String) = core.apply(change("section.update", "id" to id, "name" to name))
    override fun placeSection(id: String, behind: String?) = core.apply(change("section.place", "id" to id, "slot" to slot(behind)))
    override fun deleteSection(id: String) = core.apply(change("section.delete", "id" to id))

    override fun add(titles: List<String>, to: Spot) = core.apply(titles.map { change("item.create", "title" to it).at(to) })
    override fun rename(item: String, title: String) = core.apply(change("item.update", "id" to item, "title" to title))
    override fun place(item: String, to: Spot?, behind: String?) = core.apply(change("item.place", "id" to item, "slot" to slot(behind)).also { if (to != null) it.at(to) })
    override fun move(items: List<String>, to: Spot) = core.apply(items.map { change("item.place", "id" to it, "slot" to "last").at(to) })
    override fun delete(items: List<String>) = core.apply(items.map { change("item.delete", "id" to it, "with_subtasks" to true) })

    override fun tick(items: List<String>, done: Boolean, step: String?): Answer {
        val changes = items.map { change("item.check", "id" to it, "done" to done) }
        return try { core.apply(changes, step, keepOpen = true) } catch (failed: NotesFailed) {
            if (step == null || failed.code !in Ended) throw failed
            core.apply(changes, keepOpen = true)
        }
    }

    override fun endTicks(step: String) { try { core.apply(emptyList(), step) } catch (failed: NotesFailed) { if (failed.code !in Ended) throw failed } }

    override fun undo(step: String): Undone = core.undo(step)

    private fun here(what: String, vararg with: Pair<String, Any?>) =
        query(what, *with).put("here", clock().let { JSONObject().put("now", it.millis()).put("zone", it.zone.id) })

    /** An item is either in a section or above all of them. */
    private fun JSONObject.at(spot: Spot) = if (spot.section != null) put("section_id", spot.section) else put("list_id", spot.list)
    private fun slot(behind: String?): Any = if (behind == null) "first" else JSONObject().put("after", behind)

    private fun list(o: JSONObject, overdue: Int) = TaskList(o.getString("id"), o.getString("name"), o.getString("color"), o.getInt("open"), overdue, o.getInt("total"))
    private fun items(o: JSONObject) = o.getJSONArray("items").map(::item)

    private fun item(o: JSONObject) = TaskItem(
        o.getString("id"), o.getString("title"), o.optInt("depth"), if (o.isNull("completed_at")) null else o.getLong("completed_at"),
        if (o.isNull("due")) null else due(o.getJSONObject("due")), o.getBoolean("overdue"), TaskPriority.entries.getOrElse(o.getInt("priority")) { TaskPriority.NONE },
        if (o.isNull("quantity")) null else o.getDouble("quantity"), o.getString("unit"), o.getString("remark"), o.texts("tags"),
    )

    /** In the time of the place where the person is. A zone this phone does not know leaves the time as it was written. */
    private fun due(o: JSONObject): TaskDue {
        val date = LocalDate.parse(o.getString("date"))
        val time = o.text("time")?.let(LocalTime::parse) ?: return TaskDue(date)
        val there = try { o.text("zone")?.let(ZoneId::of) } catch (_: DateTimeException) { null } ?: clock().zone
        val here = LocalDateTime.of(date, time).atZone(there).withZoneSameInstant(clock().zone)
        return TaskDue(here.toLocalDate(), here.toLocalTime())
    }

    private fun pieces(o: JSONObject, name: String): List<Piece> = o.getJSONArray(name).map { Piece(it.getString("text"), it.getBoolean("hit")) }

    private companion object {
        /** What the core says of a step that nothing can be added to any more. */
        val Ended = setOf("step_closed", "gone", "not_yours")
    }
}
