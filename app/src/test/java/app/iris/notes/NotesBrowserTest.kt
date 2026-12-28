package app.iris.notes

import app.iris.ui.list.Sorting
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.snapshots.Snapshot

/** One thread stands for the main one, as in the app; the shelf is asked on others and may be slow. */
class NotesBrowserTest : StringSpec({
    val main = Executors.newSingleThreadExecutor { Thread(it, "main-of-test") }.asCoroutineDispatcher()
    afterSpec { main.close() }

    class Stage(val shelf: SampleShelf, val browser: NotesBrowser) {
        suspend fun until(what: NotesBrowser.() -> Boolean) = withTimeout(5_000) { while (!browser.what()) delay(2) }
        suspend fun at(id: String?) = until { folder?.at?.id == id && folder != null }
    }
    /** [asked] runs on the thread of the question, so it can hold up the answer. */
    suspend fun stage(asked: (String) -> Unit = {}, test: suspend Stage.() -> Unit) = withContext(main) {
        val scope = CoroutineScope(main + SupervisorJob())
        val shelf = SampleShelf.filled { check(Thread.currentThread().name != "main-of-test") { "asked on the main thread: $it" }; asked(it) }
        try { Stage(shelf, NotesBrowser(shelf, scope, Dispatchers.IO)).test() } finally { scope.cancel() }
    }

    "levels open one after the other, and up leads back" {
        stage {
            browser.open(null); at(null)
            browser.folder!!.folders.map { it.name to it.notes } shouldContainExactly listOf("Haushalt" to 2, "Schule" to 7, "Urlaub Ostsee" to 1)
            browser.folder!!.count shouldBe 14
            for (id in listOf("school", "maths", "geometry")) { browser.open(id); at(id) }
            browser.folder!!.above.map { it.name } shouldContainExactly listOf("", "Schule", "Mathe")
            browser.up() shouldBe true; at("maths")
            browser.open(null); at(null)
            browser.up() shouldBe false
            browser.failures shouldBe 0
        }
    }
    "an answer that comes late never replaces a newer one" {
        val hold = CountDownLatch(1)
        val gone = CountDownLatch(1)
        stage({ if (it == "folder home") { hold.await(); gone.countDown() } }) {
            browser.open(null); at(null)
            browser.open("home"); delay(30)
            browser.folder!!.at.id shouldBe null
            browser.open("school"); at("school")
            hold.countDown(); withContext(Dispatchers.IO) { gone.await() }; delay(50)
            browser.folder!!.at.id shouldBe "school"
        }
    }
    "a slow answer is announced after a moment, a quick one never" {
        val hold = CountDownLatch(1)
        stage({ if (it == "folder home") hold.await() }) {
            browser.open(null); at(null)
            browser.isSlow shouldBe false
            browser.open("home"); delay(60)
            browser.isSlow shouldBe false
            until { isSlow }
            hold.countDown(); at("home"); until { !isSlow }
        }
    }
    "hits belong to what was typed last" {
        val hold = CountDownLatch(1)
        stage({ if (it == "search mil") hold.await() }) {
            fun type(text: String) { browser.query.setTextAndPlaceCursorAtEnd(text); Snapshot.sendApplyNotifications() }
            val scope = CoroutineScope(main + SupervisorJob())
            browser.startSearch()
            scope.launch { browser.search() }
            type("mil"); delay(30); type("milch")
            hold.countDown()
            until { found?.query == "milch" }; delay(50)
            browser.found!!.query shouldBe "milch"
            browser.found!!.first.map { it.id } shouldContainExactly listOf("rice", "breakfast", "pack")
            type(" "); until { found == null }
            browser.endSearch(); browser.query.text.toString() shouldBe ""
            scope.cancel()
        }
    }
    "a folder that is gone gives way to the nearest one above it" {
        stage {
            browser.open("geometry"); at("geometry")
            shelf.remove("geometry"); shelf.remove("maths")
            browser.reload(); at("school")
        }
    }
    "what is selected is let go with the folder, and when it is gone" {
        stage {
            browser.open(null); at(null)
            browser.select("films"); browser.toggle("shelf"); browser.toggle("gifts"); browser.toggle("gifts")
            browser.selected shouldBe setOf("films", "shelf")
            shelf.remove("shelf"); browser.reload(); until { selected == setOf("films") }
            browser.open("home"); at("home")
            browser.selected shouldBe null
        }
    }
    "a line lands where the page showed it, in either direction" {
        val asked = mutableListOf<String>()
        stage({ synchronized(asked) { asked += it } }) {
            browser.open("geometry"); at("geometry")
            browser.place(browser.folder!!.line("questions")!!, "pythagoras", "rays"); until { folder!!.notes[1].id == "questions" }
            browser.sort(Sorting(NoteSort.Manual, true)); until { folder!!.notes.map { it.id } == listOf("rays", "questions", "pythagoras") }
            browser.place(browser.folder!!.line("pythagoras")!!, null, "rays"); until { folder!!.notes.map { it.id } == listOf("pythagoras", "rays", "questions") }
            synchronized(asked) { asked.filter { it.startsWith("place") } } shouldContainExactly listOf("place questions behind pythagoras", "place pythagoras behind rays")
        }
    }
    "changes are stored one after the other, off the main thread, and each can be taken back" {
        val asked = mutableListOf<String>()
        val hold = CountDownLatch(1)
        stage({ synchronized(asked) { asked += it }; if (it == "delete [films]") hold.await() }) {
            browser.open(null); at(null)
            browser.changes.delete(setOf("films")); browser.changes.delete(setOf("shelf")); delay(50)
            synchronized(asked) { asked.count { it.startsWith("delete") } } shouldBe 1
            hold.countDown(); until { folder!!.notes.map { it.id } == listOf("wifi", "gifts") && (changes.said as? Said.Done)?.step == "step1" }
            browser.changes.undo(browser.changes.said!!); until { folder!!.notes.size == 3 && changes.said is Said.Undone }
            // and that too
            browser.changes.undo(browser.changes.said!!); until { folder!!.notes.size == 2 }
            (browser.changes.said as Said.Done).deed shouldBe Deed.Delete
        }
    }
    "a window that takes long to open does not come up on another page" {
        val hold = CountDownLatch(1)
        stage({ if (it == "folders") hold.await() }) {
            browser.open(null); at(null)
            browser.changes.askTarget(setOf("films")); delay(20)
            browser.open("home"); at("home")
            hold.countDown(); delay(60)
            browser.changes.window shouldBe null
            browser.changes.askTarget(setOf("home")); until { changes.window != null }
            val targets = (browser.changes.window as NotesWindow.Move).targets
            targets.filter { it.isHere }.map { it.id } shouldContainExactly listOf(null)
            targets.filter { it.isInside }.map { it.id } shouldContainExactly listOf("home", "recipes")
        }
    }
    "a refusal stays with its window, and what was entered too" {
        stage {
            browser.open("school"); at("school")
            browser.changes.askNewFolder()
            val window = browser.changes.window as NotesWindow.Name
            window.field.setTextAndPlaceCursorAtEnd("MATHE"); browser.changes.name(window)
            until { changes.refusal == Refusal.NameTaken("MATHE") }
            browser.changes.window shouldBe window
            browser.changes.close(); browser.changes.refusal shouldBe null
            // it is gone by now
            browser.changes.askName(); shelf.remove("school")
            browser.changes.name(browser.changes.window as NotesWindow.Name); until { changes.said == Said.Gone }
            at(null)
        }
    }
    "the last choice of an order wins, however slow the first was" {
        val hold = CountDownLatch(1)
        stage({ if (it.startsWith("sort") && hold.count > 0) hold.await() }) {
            browser.open("geometry"); at("geometry")
            browser.sort(Sorting(NoteSort.Name, false)); delay(20); browser.sort(Sorting(NoteSort.Name, true)); delay(20)
            hold.countDown(); until { folder!!.sorting == Sorting(NoteSort.Name, true) }; delay(50)
            browser.folder!!.sorting shouldBe Sorting(NoteSort.Name, true)
        }
    }
    "reading anew does not lose the folder that was tapped" {
        val hold = CountDownLatch(1)
        stage({ if (it == "folder home") hold.await() }) {
            browser.open(null); at(null)
            browser.open("home"); delay(20); browser.reload(); delay(20)
            hold.countDown(); at("home")
            // and that tap is over then
            browser.up(); at(null); browser.reload(); delay(50)
            browser.folder!!.at.id shouldBe null
        }
    }
    "a change that fails is counted and changes nothing" {
        stage {
            browser.open("geometry"); at("geometry")
            val before = browser.folder
            shelf.refuses = true
            browser.sort(Sorting(NoteSort.Name, false)); until { failures == 1 }
            browser.folder shouldBe before
        }
    }
})
