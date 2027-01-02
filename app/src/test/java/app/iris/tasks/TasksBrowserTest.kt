package app.iris.tasks

import android.app.Application
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.test.core.app.ApplicationProvider
import app.iris.core.CoreWorkspace.Part
import app.iris.lists.ListFixtures
import app.iris.notes.Answer
import app.iris.notes.NotesCore
import app.iris.notes.change
import app.iris.notes.NotesFailed
import app.iris.notes.Refusal
import app.iris.ui.list.Sorting
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The page's state over the core itself. One thread stands for the main one, as in the app; the store is asked on others and may be slow. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class TasksBrowserTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val fixtures = ListFixtures(context)
    private val core = CoreTasks(context)
    private val main = Executors.newSingleThreadExecutor { Thread(it, "main-of-test") }.asCoroutineDispatcher()

    @Before fun empty() { fixtures.clear(); context.getSharedPreferences("iris-tasks", 0).edit().clear().commit() }
    @After fun leave() { main.close(); fixtures.clear() }

    /** [asked] runs on the thread of the question, so it can hold up the answer. */
    private class Watched(private val core: TaskShelf, val asked: (String) -> Unit) : TaskShelf by core {
        override fun list(id: String): OpenList? { check(Thread.currentThread().name != "main-of-test"); asked("list"); return core.list(id) }
        override fun tick(items: List<String>, done: Boolean, step: String?): Answer { asked("tick"); return core.tick(items, done, step) }
        override fun delete(items: List<String>): Answer { asked("delete"); return core.delete(items) }
    }

    private inner class Stage(val browser: TasksBrowser) {
        val changes get() = browser.changes
        suspend fun until(what: TasksBrowser.() -> Boolean) = try { withTimeout(5_000) { while (!browser.what()) delay(2) } } catch (e: Exception) { throw AssertionError("not reached; said ${changes.said}, shown ${ids()}", e) }
        suspend fun open(id: String?) { browser.open(id); until { overview != null && open?.list?.id == id } }
        /** Everything is stored and read. */
        suspend fun quiet() { delay(30); until { !changes.isTicking }; delay(60) }
        fun ids() = browser.open?.contents?.lines(browser.folds)?.map { it.key.substringAfter(":") }
        fun done() = browser.open!!.contents.all.filter { it.done }.map { it.title }
    }

    private fun stage(asked: (String) -> Unit = {}, test: suspend Stage.() -> Unit) = runBlocking {
        withContext(main) {
            val scope = CoroutineScope(main + SupervisorJob())
            try { Stage(TasksBrowser(Watched(core, asked), TaskPrefs(context), scope, Dispatchers.IO)).test() } finally { scope.cancel() }
        }
    }

    private fun list(name: String = "Einkauf") = (core.createList(name, TaskColor.GREEN) as Answer.Done).made.single()
    private fun section(list: String, name: String) = (core.createSection(list, name) as Answer.Done).made.single()
    private fun add(list: String, vararg titles: String, section: String? = null) = (core.add(titles.toList(), Spot(list, section)) as Answer.Done).made
    private fun stored(list: String) = core.list(list)!!.contents.all.filter { it.done }.map { it.title }

    @Test fun tenQuickTicksMeetExactlyThoseTen() {
        val shop = list(); val ids = add(shop, *Array(14) { "$it" })
        stage({ if (it == "tick") Thread.sleep(15) }) {
            open(shop)
            val before = ids()
            for (id in ids.take(10)) { changes.tick(setOf(id), true); assertEquals("nothing moves while ticking", before, ids()); delay(8) }
            assertEquals(List(10) { "$it" }, done())
            until { !changes.isTicking }
            assertEquals(List(10) { "$it" }, stored(shop))
            assertEquals(before, ids())
            assertEquals(10, (changes.said as TaskSaid.Ticks).ticks.done)
            until { folds.held.isEmpty() }
            assertEquals(ids.drop(10) + "done", ids())
            // all of them go back together
            changes.undo(changes.said!!); until { open!!.contents.all.none { it.done } }
            assertEquals(emptyList<String>(), stored(shop))
            assertEquals(ids, ids())
            // and forth
            until { changes.said is TaskSaid.Undone }; changes.undo(changes.said!!); until { open!!.contents.all.count { it.done } == 10 }
        }
    }

    @Test fun anAnswerFromBeforeATickIsNotShown() {
        val shop = list(); val (milk) = add(shop, "Milch", "Brot")
        val hold = CountDownLatch(1); var slow = false
        stage({ if (it == "list" && slow) { slow = false; hold.await() } }) {
            open(shop)
            slow = true; browser.reload(); delay(40)
            changes.tick(setOf(milk), true); delay(40)
            hold.countDown(); repeat(20) { assertEquals(listOf("Milch"), done()); delay(5) }
            quiet(); assertEquals(listOf("Milch"), done())
        }
    }

    @Test fun aTickThatIsTakenBackAtOnceSaysNothing() {
        val shop = list(); val (milk, bread) = add(shop, "Milch", "Brot")
        stage {
            open(shop)
            changes.tick(setOf(milk), true); changes.tick(setOf(bread), true); changes.tick(setOf(milk), false)
            assertEquals(1, (changes.said as TaskSaid.Ticks).ticks.done)
            changes.tick(setOf(bread), false); assertNull(changes.said)
            quiet(); assertEquals(emptyList<String>(), stored(shop))
            // a new one is a step of its own
            changes.tick(setOf(milk), true); quiet(); changes.undo(changes.said!!); until { changes.said is TaskSaid.Undone }
            assertEquals(emptyList<String>(), stored(shop))
        }
    }

    @Test fun anotherChangeEndsTheTicksAndGoesBackByItself() {
        val shop = list(); val (milk, bread, rice) = add(shop, "Milch", "Brot", "Reis")
        stage {
            open(shop)
            changes.tick(setOf(milk), true); changes.delete(setOf(bread)); until { changes.said is TaskSaid.Done }
            changes.undo(changes.said!!); until { changes.said is TaskSaid.Undone }; quiet()
            assertEquals(listOf("Milch"), stored(shop))
            assertEquals(setOf(milk, bread, rice), browser.open!!.contents.all.map { it.id }.toSet())
            assertTrue("the row that slid away is made anew", browser.generation > 0)
        }
    }

    @Test fun whatTheStoreRefusesIsShownAsItIs() {
        val shop = list(); val (milk) = add(shop, "Milch", "Brot")
        stage({ if (it != "list") throw NotesFailed("busy") }) {
            open(shop)
            changes.tick(setOf(milk), true); until { failures == 1 }; quiet()
            assertEquals(emptyList<String>(), done()); assertNull(changes.said)
            val before = browser.generation
            changes.delete(setOf(milk)); until { failures == 2 }
            assertTrue(browser.generation > before); assertEquals(2, browser.open!!.contents.all.size)
        }
    }

    @Test fun newItemsGoWhereTheLastOneWent() {
        val shop = list(); val market = section(shop, "Markt")
        stage {
            open(shop); assertNull(browser.target)
            browser.aim(market); browser.foldSection(market)
            val back = mutableListOf<String>()
            changes.add("Milch\n\n 2 Brote \n") { back += it }; until { arrived != null }; until { open!!.contents.all.size == 2 }
            assertEquals(listOf("Milch", "2 Brote"), browser.open!!.contents.sections.single().items.map { it.title })
            assertEquals("what is new is not hidden", emptySet<String>(), browser.folds.sections)
            assertEquals(browser.open!!.contents.all.first().id, browser.arrived)
            changes.add("x".repeat(501)) { back += it }; until { changes.addRefusal == Refusal.TitleTooLong }
            assertEquals(listOf("x".repeat(501)), back)
            browser.foldSection(market)
        }
        // the next time too
        stage { open(shop); assertEquals(market, browser.target); assertEquals(setOf(market), browser.folds.sections) }
        core.deleteSection(market)
        stage { open(shop); assertNull(browser.target) }
    }

    @Test fun aListThatIsGoneLeadsToTheOverview() {
        val shop = list(); val school = list("Schule"); add(shop, "Milch")
        stage {
            open(shop); browser.select(); core.deleteList(shop)
            browser.reload(); until { open == null }
            assertNull(browser.selected)
            assertEquals(listOf(school), browser.overview!!.lists.map { it.id })
            assertEquals(false, browser.up())
        }
    }

    @Test fun goingBackIsNotOvertakenByAReload() {
        val shop = list()
        stage { open(shop); browser.up(); browser.reload(); quiet(); assertNull(browser.open) }
    }

    @Test fun listsAndSectionsAreMadeInWindowsThatStayWhenRefused() {
        val shop = list()
        stage {
            open(null)
            changes.askNewList(); val window = changes.window as TaskWindow.List
            window.field.setTextAndPlaceCursorAtEnd("einkauf"); changes.name(window); until { changes.refusal == Refusal.NameTaken("einkauf") }
            assertEquals(window, changes.window)
            window.field.setTextAndPlaceCursorAtEnd("Schule"); window.color = TaskColor.BLUE; changes.name(window)
            until { open?.list?.name == "Schule" }
            assertNull(changes.window); assertEquals("blue", browser.open!!.list.color)
            changes.askNewSection(browser.open!!.list.id); (changes.window as TaskWindow.Section).let { it.field.setTextAndPlaceCursorAtEnd("Mathe"); changes.name(it) }
            until { open?.contents?.sections?.size == 1 && target != null }
            open(shop)
        }
    }

    @Test fun itemsAreMovedByTheirPlacesAndToOtherLists() {
        val shop = list(); val market = section(shop, "Markt"); val school = list("Schule")
        val (milk, bread, rice) = add(shop, "Milch", "Brot", "Reis"); add(shop, "Seife", section = market)
        stage {
            open(shop)
            changes.place(milk, TaskPlace(market, null, null)); until { ids() == listOf(bread, rice, market, milk, open!!.contents.sections.single().items.last().id) }
            browser.sort(Sorting(TaskSort.MANUAL, true)); until { ids()!!.take(2) == listOf(rice, bread) }
            // shown the other way around: behind means above
            changes.place(bread, TaskPlace(null, null, rice)); until { ids()!!.take(2) == listOf(bread, rice) }
            browser.select(bread); browser.toggle(milk); changes.askGoal(browser.selected!!); until { changes.window != null }
            val window = changes.window as TaskWindow.Move
            assertNull("they are not in one place", window.here)
            assertEquals(listOf("Einkauf" to 1, "Schule" to 0), window.goals.map { it.list.name to it.sections.size })
            changes.move(window, Spot(school), "Schule"); until { open!!.contents.all.size == 2 }
            assertNull(browser.selected)
            assertEquals(listOf("Brot", "Milch"), core.list(school)!!.contents.all.map { it.title })
        }
    }

    private fun below(item: String, title: String) = (NotesCore(context, Part.Lists).apply(change("item.create", "parent_id" to item, "title" to title)) as Answer.Done).made.single()

    @Test fun aTickTakenBackByTheBoxCanStillBeUndoneWhereItTookSubtasksAlong() {
        val shop = list(); val talk = add(shop, "Referat").single(); below(talk, "Quellen"); below(talk, "Folien")
        stage {
            open(shop)
            changes.tick(setOf(talk), true); quiet()
            changes.tick(setOf(talk), false); quiet()
            assertEquals("the core leaves them done", listOf("Quellen", "Folien"), stored(shop))
            assertEquals(2, (changes.said as TaskSaid.Ticks).ticks.done)
            changes.undo(changes.said!!); until { changes.said is TaskSaid.Undone }; quiet()
            assertEquals(emptyList<String>(), stored(shop))
        }
    }

    @Test fun aSubtaskOpenedAndTickedAgainLeavesItsParentToUndo() {
        val shop = list(); val talk = add(shop, "Referat").single(); val sources = below(talk, "Quellen"); core.tick(listOf(talk), true, null)
        stage {
            open(shop)
            changes.tick(setOf(sources), false); quiet()
            changes.tick(setOf(sources), true); quiet()
            assertEquals(listOf("Quellen"), stored(shop))
            assertEquals(1, (changes.said as TaskSaid.Ticks).ticks.opened)
            changes.undo(changes.said!!); until { changes.said is TaskSaid.Undone }; quiet()
            assertEquals(listOf("Referat", "Quellen"), stored(shop))
        }
    }

    /** As a hit of the search is ticked: its list is not the open one. */
    @Test fun theSameHoldsForAnItemOfAListThatIsNotOpen() {
        val shop = list(); val talk = add(shop, "Referat").single(); below(talk, "Quellen")
        stage {
            open(null)
            changes.tick(setOf(talk), true, of = shop); quiet()
            assertEquals(1, (changes.said as TaskSaid.Ticks).ticks.done)
            changes.tick(setOf(talk), false, of = shop); quiet()
            assertEquals(1, (changes.said as TaskSaid.Ticks).ticks.done)
            changes.undo(changes.said!!); until { changes.said is TaskSaid.Undone }; quiet()
            assertEquals(emptyList<String>(), stored(shop))
        }
    }

    @Test fun aLaterTickThatFailsLeavesTheEarlierOnesToUndo() {
        val shop = list(); val (milk, bread) = add(shop, "Milch", "Brot")
        var fails = false
        stage({ if (it == "tick" && fails) throw NotesFailed("busy") }) {
            open(shop)
            changes.tick(setOf(milk), true); quiet()
            fails = true; changes.tick(setOf(bread), true); quiet()
            assertEquals(1, (changes.said as TaskSaid.Ticks).ticks.done)
            changes.undo(changes.said!!); until { changes.said is TaskSaid.Undone }; quiet()
            assertEquals(emptyList<String>(), stored(shop))
        }
    }

    @Test fun twoHitsTickedAtOnceAreUndoneTogether() {
        val shop = list(); val (milk, bread) = add(shop, "Milch", "Brot")
        stage {
            open(null)
            changes.tick(setOf(milk), true, of = shop); changes.tick(setOf(bread), true, of = shop); quiet()
            assertEquals(2, (changes.said as TaskSaid.Ticks).ticks.done)
            changes.undo(changes.said!!); until { changes.said is TaskSaid.Undone }; quiet()
            assertEquals(emptyList<String>(), stored(shop))
        }
    }

    @Test fun aHitWhoseListCannotBeReadChangesNothingInTheBar() {
        val shop = list(); val (milk, bread) = add(shop, "Milch", "Brot")
        var fails = false
        stage({ if (it == "list" && fails) throw NotesFailed("busy") }) {
            open(null)
            changes.tick(setOf(milk), true, of = shop); quiet()
            fails = true; changes.tick(setOf(bread), true, of = shop); quiet()
            val ticks = (changes.said as TaskSaid.Ticks).ticks
            assertEquals(1 to 0, ticks.done to ticks.opened)
        }
    }

    @Test fun aChangeThatArrivesWhileAListOpensDoesNotSwallowTheTap() {
        val shop = list(); add(shop, "Milch")
        var hold: CountDownLatch? = null
        stage({ asked -> if (asked == "list") hold?.let { hold = null; it.await() } }) {
            open(null)
            val wait = CountDownLatch(1); hold = wait
            browser.open(shop); delay(40); browser.reload(); delay(40); wait.countDown()
            until { open?.list?.id == shop }
        }
    }

    @Test fun whatIsWrittenStaysWithItsList() {
        val shop = list(); val school = list("Schule")
        stage {
            open(shop)
            browser.adding.setTextAndPlaceCursorAtEnd("Milch"); changes.addRefusal = Refusal.TitleTooLong
            open(null); open(school)
            assertEquals("", browser.adding.text.toString())
            assertNull(changes.addRefusal)
            open(null); open(shop)
            assertEquals("Milch", browser.adding.text.toString())
        }
    }
}
