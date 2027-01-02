package app.iris.tasks

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.iris.core.CoreWorkspace
import app.iris.core.CoreWorkspace.Part
import app.iris.lists.ListFixtures
import app.iris.notes.Answer
import app.iris.notes.NotesCore
import app.iris.notes.Refusal
import app.iris.notes.Undone
import app.iris.notes.change
import app.iris.ui.list.Sorting
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The page's questions and changes against the core itself. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class CoreTasksTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val fixtures = ListFixtures(context)
    private var zone = ZoneId.of("Europe/Berlin")
    private val tasks = CoreTasks(context) { Clock.fixed(Instant.parse("2026-12-18T11:00:00Z"), zone) }

    @Before fun empty() = fixtures.clear()
    @After fun leave() = fixtures.clear()

    private fun Answer.done() = this as Answer.Done
    private fun why(answer: Answer) = (answer as Answer.Refused).why
    private fun list(name: String, color: TaskColor = TaskColor.NONE) = tasks.createList(name, color).done().made.single()
    private fun section(list: String, name: String) = tasks.createSection(list, name).done().made.single()
    private fun add(to: Spot, vararg titles: String) = tasks.add(titles.toList(), to).done().made
    private fun apply(what: JSONObject) = NotesCore(context, Part.Lists).apply(what).done().made
    private fun below(item: String, title: String) = apply(change("item.create", "parent_id" to item, "title" to title)).single()
    private fun set(item: String, vararg fields: Pair<String, Any?>) = apply(change("item.update", "id" to item, "content" to JSONObject(fields.toMap())))
    private fun titles(list: String) = tasks.list(list)!!.contents.groups.map { group -> group.map { it.title } }
    private fun done(list: String) = tasks.list(list)!!.contents.all.filter { it.done }.map { it.title }

    @Test fun anItemComesWithAllThatIsSet() {
        val school = list("Schule", TaskColor.BLUE)
        val (essay) = add(Spot(school, section(school, "Bio")), "Referat")
        set(essay, "quantity" to 0.5, "unit" to "kg", "remark" to "zu zweit", "priority" to 3, "due" to JSONObject().put("date", "2026-12-17").put("time", "23:30").put("zone", "Europe/Berlin"))
        apply(change("item.tag", "id" to essay, "add" to org.json.JSONArray(listOf("Referate"))))
        below(essay, "Quellen")
        val open = tasks.list(school)!!
        assertEquals(TaskList(school, "Schule", "blue", open = 2, overdue = 1, total = 2), open.list)
        assertEquals(listOf(open.list), tasks.lists().lists)
        val (first, second) = open.contents.sections.single().items
        assertEquals(TaskItem(essay, "Referat", due = TaskDue(LocalDate.of(2026, 12, 17), LocalTime.of(23, 30)), overdue = true, priority = TaskPriority.HIGH, quantity = 0.5, unit = "kg", remark = "zu zweit", tags = listOf("Referate")), first)
        assertEquals("Quellen" to 1, second.title to second.depth)
        // the time where the person is, which may be another day
        zone = ZoneId.of("Asia/Tokyo")
        assertEquals(TaskDue(LocalDate.of(2026, 12, 18), LocalTime.of(7, 30)), tasks.list(school)!!.contents.all.first().due)
        assertNull(tasks.list("weg"))
    }

    @Test fun listsHaveNamesColoursAndAnOrder() {
        val a = list("Einkauf"); val b = list("Schule"); val c = list("Umzug")
        tasks.placeList(a, c); tasks.placeList(c, null)
        assertEquals(listOf("Umzug", "Schule", "Einkauf"), tasks.lists().lists.map { it.name })
        tasks.changeList(b, "Uni", TaskColor.PINK)
        assertEquals("Uni" to "pink", tasks.list(b)!!.list.let { it.name to it.color })
        assertEquals(Refusal.NameTaken("UNI"), why(tasks.createList("UNI", TaskColor.NONE)))
        assertEquals(Refusal.NameTooLong("x".repeat(81), 80), why(tasks.changeList(a, "x".repeat(81), TaskColor.NONE)))
        add(Spot(a), "Milch")
        val gone = tasks.deleteList(a).done().step!!
        assertEquals(Refusal.Gone, why(tasks.deleteList(a)))
        assertEquals(Undone.Back::class, tasks.undo(gone)::class)
        assertEquals(listOf(listOf("Milch")), titles(a))
    }

    @Test fun aSectionThatGoesLeavesItsItems() {
        val shop = list("Einkauf"); val market = section(shop, "Markt"); val baker = section(shop, "Bäcker")
        add(Spot(shop, market), "Milch", "Reis"); add(Spot(shop, baker), "Brot"); add(Spot(shop), "Batterien")
        assertEquals(Refusal.NameTaken("markt"), why(tasks.createSection(shop, "markt")))
        tasks.placeSection(baker, null); tasks.renameSection(baker, "Bäckerei")
        assertEquals(listOf("Bäckerei", "Markt"), tasks.list(shop)!!.contents.sections.map { it.name })
        val step = tasks.deleteSection(market).done().step!!
        assertEquals(listOf(listOf("Batterien", "Milch", "Reis"), listOf("Brot")), titles(shop))
        tasks.undo(step)
        assertEquals(listOf(listOf("Batterien"), listOf("Brot"), listOf("Milch", "Reis")), titles(shop))
    }

    @Test fun ticksOfOneStepGoBackTogether() {
        val shop = list("Einkauf"); val (milk, bread, rice) = add(Spot(shop), "Milch", "Brot", "Reis"); below(milk, "Hafer")
        val step = tasks.tick(listOf(milk), true, null).done().step!!
        assertEquals(step, tasks.tick(listOf(bread), true, step).done().step)
        assertEquals(listOf("Milch", "Hafer", "Brot"), done(shop))
        tasks.endTicks(step); tasks.endTicks(step)
        // closed: there is a new one, and only that goes back
        val next = tasks.tick(listOf(rice), true, step).done().step!!
        assertNotEquals(step, next)
        tasks.endTicks(next)
        assertEquals(Undone.Back::class, tasks.undo(next)::class); assertEquals(listOf("Milch", "Hafer", "Brot"), done(shop))
        assertEquals(Undone.Back::class, tasks.undo(step)::class); assertEquals(emptyList<String>(), done(shop))
    }

    /** What the page shows at once is what the core makes of it. */
    @Test fun aTickMeansTheSameToThePageAndToTheCore() {
        val trip = list("Urlaub"); val chance = java.util.Random(7)
        val ids = add(Spot(trip), "a", "b").toMutableList()
        repeat(12) { ids += below(ids[chance.nextInt(ids.size)], "$it") }
        repeat(60) {
            val before = tasks.list(trip)!!.contents
            val chosen = ids.shuffled(chance).take(1 + chance.nextInt(3)).toSet(); val done = chance.nextBoolean()
            tasks.tick(before.tops(chosen).map { it.id }.takeIf { done } ?: chosen.toList(), done, null)
            fun states(contents: TaskContents) = contents.all.map { it.id to it.done }
            assertEquals(states(tasks.list(trip)!!.contents), states(before.ticked(chosen, done, 5)))
        }
    }

    @Test fun itemsMoveInTheirOrderAndGoWithTheirSubtasks() {
        val shop = list("Einkauf"); val market = section(shop, "Markt"); val trip = list("Urlaub")
        val (tent, lamp, rope) = add(Spot(shop), "Zelt", "Lampe", "Seil"); below(tent, "Heringe")
        tasks.move(listOf(rope, tent), Spot(trip))
        assertEquals(listOf(listOf("Seil", "Zelt", "Heringe")), titles(trip))
        tasks.place(lamp, Spot(shop, market), null); assertEquals(listOf(emptyList(), listOf("Lampe")), titles(shop))
        tasks.place(tent, Spot(trip), null); assertEquals(listOf(listOf("Zelt", "Heringe", "Seil")), titles(trip))
        val gone = tasks.delete(listOf(tent, lamp)).done().step!!
        assertEquals(listOf(listOf("Seil")), titles(trip))
        tasks.undo(gone); assertEquals(listOf(listOf("Zelt", "Heringe", "Seil")), titles(trip))
        assertEquals(Refusal.TitleTooLong, why(tasks.add(listOf("gut", "x".repeat(501)), Spot(trip))))
        assertEquals("all of them or none", 3, tasks.list(trip)!!.list.total)
    }

    @Test fun aListKeepsItsOrder() {
        val shop = list("Einkauf"); add(Spot(shop), "Brot", "Apfel", "Milch")
        tasks.sort(shop, Sorting(TaskSort.TITLE, true))
        assertEquals(Sorting(TaskSort.TITLE, true), tasks.list(shop)!!.sorting)
        assertEquals(listOf(listOf("Milch", "Brot", "Apfel")), titles(shop))
    }

    @Test fun aSearchFindsRemarksAndWhatIsDone() {
        val shop = list("Einkauf"); val (milk) = add(Spot(shop), "Milch"); set(milk, "remark" to "Angebot bis Samstag")
        tasks.tick(listOf(milk), true, null)
        val found = tasks.search("angebot")
        val hit = found.first.single()
        assertEquals(Triple(shop, "Einkauf", true), Triple(hit.list, hit.listName, hit.item.done))
        assertEquals("Angebot", hit.found.single { it.hit }.text)
        assertEquals("Milch", hit.title.joinToString("") { it.text })
    }
    /** What is told of a change comes through the same counter as for the notes. */
    @Test fun aChangeIsHeardOf() {
        val before = CoreWorkspace.changes.value
        list("Einkauf")
        assertNotEquals(before, CoreWorkspace.changes.value)
    }
}
