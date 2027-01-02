package app.iris.ui

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.test.core.app.ApplicationProvider
import app.iris.lists.ListFixtures
import app.iris.local.EntryKind
import app.iris.tasks.StoredTasks
import java.io.File
import java.util.concurrent.TimeUnit
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

/** The lists on their page: over the core's store, changed by hand and taken back. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "de-rDE-w393dp-h850dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V2UiRenderTestTasksPage {
    @get:Rule val compose = createComposeRule()
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val tasks = StoredTasks(context)
    private val stage by lazy { MenuStage(compose, context) }

    @Before fun empty() = tasks.clear()
    @After fun leave() = tasks.clear()

    /** The page waits on the screen's clock, what outlives a turn of the phone on the main thread's: both go on alike. */
    private fun until(what: () -> Boolean) { try { compose.waitUntil(10_000) { compose.mainClock.advanceTimeBy(50); ShadowLooper.idleMainLooper(50, TimeUnit.MILLISECONDS); what() } } catch (e: Throwable) { throw AssertionError(compose.onAllNodes(androidx.compose.ui.test.SemanticsMatcher("text") { true }, true).fetchSemanticsNodes().mapNotNull { it.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Text)?.joinToString() }.toString().take(900), e) }; compose.waitForIdle() }
    private fun shown(text: String) = compose.onAllNodes(hasText(text), useUnmergedTree = true).fetchSemanticsNodes().any { it.layoutInfo.isPlaced }
    private fun tap(text: String) { compose.onNodeWithText(text).performClick(); compose.waitForIdle() }
    private fun title() = compose.onNodeWithTag("page-title").fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.Text].single().text
    private fun show(dark: Boolean = false, font: Float = 1f, list: String? = null) {
        stage.dark = dark; stage.fontScale = font
        stage.show(EntryKind.LIST_ITEM)
        if (list != null) { compose.onNodeWithTag("list-$list").performClick(); until { stage.has("task-list") }; stage.settle() }
    }
    private fun capture(name: String) {
        compose.waitForIdle()
        val dir = File(System.getProperty("iris.screenshotDir")!!); dir.mkdirs()
        // the window on top is drawn over the page, as it stands on the phone
        val views = compose.onAllNodes(isRoot()).fetchSemanticsNodes().map { (it.root as ViewRootForTest).view.rootView }.distinct()
        val page = views.first()
        val shot = Bitmap.createBitmap(page.width, page.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { val canvas = android.graphics.Canvas(shot); views.forEach { view -> val at = IntArray(2).also(view::getLocationOnScreen); canvas.save(); canvas.translate(at[0].toFloat(), at[1].toFloat()); view.draw(canvas); canvas.restore() } }
        File(dir, "tasks-page-$name.png").outputStream().use { shot.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    private fun id(list: String, title: String) = tasks.core.list(list)!!.contents.all.single { it.title == title }.id
    private fun fold(list: String) { compose.mainClock.advanceTimeBy(2_500); stage.settle(); assertTrue(tasks.core.list(list) != null) }

    @Test fun overview() { tasks.shopping(); tasks.school(); tasks.list("Garten"); show(); assertEquals("Aufgaben", title()); capture("overview") }
    @Test @Config(qualifiers = "de-rDE-w320dp-h640dp-xhdpi") fun overviewLarge() { tasks.shopping(); tasks.school(); show(dark = true, font = 1.6f); capture("overview-large") }
    @Test fun noList() { show(); assertTrue(shown("Noch keine Liste")); capture("none") }
    @Test fun shopping() { val list = tasks.shopping(); show(list = list); assertEquals("Einkauf", title()); capture("shopping") }
    @Test fun schoolDark() { val list = tasks.school(); show(dark = true, list = list); capture("school-dark") }
    @Test @Config(qualifiers = "de-rDE-w320dp-h640dp-xhdpi") fun shoppingLarge() { val list = tasks.shopping(); show(font = 1.6f, list = list); capture("shopping-large") }
    @Test fun emptyList() { val list = tasks.list("Garten"); show(list = list); assertTrue(shown("Hier ist noch nichts")); capture("empty") }

    @Test fun whatIsTickedStaysForAMomentAndGoesBackTogether() {
        val list = tasks.shopping(); show(list = list)
        val before = stage.top("task-${id(list, "Batterien")}")
        for (title in listOf("Geschenkpapier", "Batterien", "Mehl")) compose.onNodeWithTag("tick-${id(list, title)}").performClick()
        assertEquals("nothing moved", before, stage.top("task-${id(list, "Batterien")}"), .5f)
        compose.onNodeWithTag("tick-${id(list, "Batterien")}").assertIsOn()
        until { shown("3 erledigt") }
        capture("ticked")
        // Only what is on the screen is asked here: the bar stays six seconds of the test's clock, and every round of waiting takes some of it.
        val flour = id(list, "Mehl")
        until { !stage.has("task-$flour") }
        assertEquals(3, tasks.done(list).size); assertTrue(stage.has("section-done"))
        tap("Rückgängig"); until { tasks.done(list).isEmpty() && stage.has("task-${id(list, "Mehl")}") }
        assertTrue(shown("Zurückgenommen"))
    }

    @Test fun newItemsGoIntoTheChosenSection() {
        val list = tasks.shopping(); show(list = list)
        compose.onNodeWithTag("add-field").performClick(); until { stage.has("add-target") }
        assertTrue(shown("Nach: Ohne Abschnitt"))
        compose.onNodeWithTag("add-target").performClick(); compose.waitForIdle()
        compose.onAllNodes(hasText("Bäcker"))[1].performClick(); until { shown("Nach: Bäcker") }
        compose.onNodeWithTag("add-field").performTextInput("Brezeln"); capture("adding")
        compose.onNodeWithTag("add-field").performImeAction(); until { "Brezeln" in tasks.titles(list).last() && shown("Brezeln") }
        // several lines at once are several items, and Enter by itself stores too
        compose.onNodeWithTag("add-field").performTextInput("Kuchen\n Hörnchen"); compose.onNodeWithTag("add-store").performClick(); until { tasks.titles(list).last().size == 4 }
        compose.onNodeWithTag("add-field").performTextInput("Baguette"); compose.onNodeWithTag("add-field").performTextInput("\n"); until { tasks.titles(list).last().size == 5 }
        assertEquals(listOf("Brötchen", "Brezeln", "Kuchen", "Hörnchen", "Baguette"), tasks.titles(list).last())
        until { stage.has("task-${id(list, "Baguette")}") }
        compose.onNodeWithTag("add-field").performTextInput("x".repeat(501)); compose.onNodeWithTag("add-store").performClick()
        until { shown("Ein Eintrag darf höchstens 500 Zeichen haben.") }
        assertTrue("what was written is still there", shown("x".repeat(501)))
    }

    @Test fun aSwipeDeletesWithSubtasksAndUndoBringsTheRowBack() {
        val list = tasks.school(); show(list = list); val talk = id(list, "Referat über Gezeiten")
        compose.onNodeWithTag("task-$talk").performTouchInput { swipeLeft() }
        until { shown("Referat über Gezeiten und 2 Unteraufgaben gelöscht") }
        assertEquals(3, tasks.core.list(list)!!.list.total)
        tap("Rückgängig"); until { stage.has("task-$talk") }; stage.settle()
        assertTrue(stage.bottom("task-$talk") - stage.top("task-$talk") > 50)
        // gone behind the page's back: it says so, and does not pretend
        tasks.core.delete(listOf(talk)); until { !stage.has("task-$talk") }
    }

    @Test fun aNewListOpensAndIsNamedOnlyOnce() {
        tasks.shopping(); show()
        compose.onNodeWithTag("library-add").performClick(); until { stage.has("task-window") }
        compose.onNodeWithTag("name-field").performTextInput("einkauf"); compose.onNodeWithTag("finish").performClick()
        until { shown("Es gibt schon eine Liste „einkauf“.") }; capture("new-list")
        compose.onNodeWithTag("name-field").performTextReplacement("Umzug"); compose.onNodeWithTag("color-orange").performClick(); compose.onNodeWithTag("finish").performClick()
        until { stage.has("task-list") && title() == "Umzug" }
        assertEquals("orange", tasks.core.lists().lists.last().color)
        assertTrue(shown("Liste „Umzug“ angelegt"))
        // back leads to the overview, by the way above the list too
        compose.onNodeWithTag("page-back").performClick(); until { stage.has("task-overview") }
        assertEquals("Aufgaben", title())
    }

    @Test fun severalAreMovedAtOnce() {
        val shop = tasks.shopping(); val trip = tasks.list("Urlaub"); show(list = shop)
        compose.onNodeWithTag("task-${id(shop, "Batterien")}").performTouchInput { longClick() }; until { stage.has("selection-bar") }
        compose.onNodeWithTag("task-${id(shop, "Mehl")}").performClick(); until { shown("2 ausgewählt") }; capture("selecting")
        compose.onNodeWithContentDescription("Verschieben").performClick(); until { stage.has("goals") }; capture("goals")
        tap("Urlaub"); until { tasks.titles(trip).single() == listOf("Batterien", "Mehl") }
        until { shown("2 Einträge nach „Urlaub“ verschoben") }
        assertFalse(stage.has("selection-bar"))
    }

    @Test fun aHandleDragsIntoAnotherSection() {
        val shop = tasks.shopping(); show(list = shop); val wrap = id(shop, "Batterien")
        compose.onNodeWithTag("handle-$wrap", useUnmergedTree = true).performTouchInput { down(center); repeat(30) { moveBy(androidx.compose.ui.geometry.Offset(0f, 8f)); advanceEventTime(16) }; up() }
        until { tasks.titles(shop).first() == listOf("Geschenkpapier") }
        assertTrue(tasks.titles(shop).toString(), "Batterien" in tasks.titles(shop)[1])
        // sorted by something else there is nothing to drag
        compose.onNodeWithContentDescription("Sortieren").performClick(); until { stage.has("sort") }; tap("Titel")
        // the store has the new order before the page shows it
        until { tasks.titles(shop)[1].first() == "Äpfel" && compose.onAllNodesWithTag("handle-$wrap", useUnmergedTree = true).fetchSemanticsNodes().isEmpty() }
    }

    @Test fun talkBackMovesWithoutDragging() {
        val shop = tasks.shopping(); show(list = shop); val wrap = id(shop, "Batterien")
        fun offers() = compose.onNodeWithTag("task-$wrap").fetchSemanticsNode().config[SemanticsActions.CustomActions]
        assertEquals(listOf("Nach oben", "Verschieben nach …", "Eintrag löschen"), offers().map { it.label })
        compose.runOnUiThread { offers().first().action() }; until { tasks.titles(shop).first() == listOf("Batterien", "Geschenkpapier") }
        compose.runOnUiThread { offers().single { it.label == "Verschieben nach …" }.action() }; until { stage.has("goals") }
        compose.onAllNodes(hasText("Bäcker"))[compose.onAllNodes(hasText("Bäcker")).fetchSemanticsNodes().size - 1].performClick()
        until { tasks.titles(shop).last() == listOf("Brötchen", "Batterien") }
    }

    @Test fun aSectionThatIsDeletedLeavesItsItemsAndIsAskedAbout() {
        val shop = tasks.shopping(); show(list = shop)
        compose.onNodeWithContentDescription("Mehr zu „Supermarkt“").performClick(); compose.waitForIdle(); tap("Löschen")
        until { shown("Seine 3 Einträge bleiben in der Liste und rücken nach oben, über die Abschnitte.") }; capture("delete-section")
        compose.onAllNodes(hasText("Löschen"))[0].performClick(); until { tasks.titles(shop).size == 2 }
        assertEquals(5, tasks.titles(shop).first().size)
        until { shown("Abschnitt „Supermarkt“ gelöscht, seine Einträge bleiben") }
    }

    @Test fun aListIsDeletedAfterAYesAndComesBack() {
        tasks.shopping(); val shop = tasks.core.lists().lists.single().id; show(list = shop)
        compose.onNodeWithContentDescription("Mehr").performClick(); compose.waitForIdle(); tap("Löschen")
        until { shown("Auf der Liste sind 6 Einträge. Sie werden mitgelöscht.") }
        compose.onAllNodes(hasText("Löschen"))[0].performClick(); until { stage.has("task-overview") && shown("Noch keine Liste") }
        tap("Rückgängig"); until { stage.has("list-$shop") }
    }

    @Test fun oldListsThatCouldNotMoveCanOnlyBeRead() {
        ListFixtures(context).old("a", "Milch")
        stage.notes.stuck {
            show()
            assertTrue(shown("Listen sind gerade nur lesbar"))
            assertFalse(stage.has("library-add"))
            compose.onAllNodes(hasText("Einkauf"))[0].performClick(); until { shown("Milch") }
            assertFalse(stage.has("add-field"))
            capture("read-only")
        }
    }

    @Test fun tickedOnesGoAtOnceAndAnEmptyListWithoutAQuestion() {
        val list = tasks.shopping(); tasks.core.tick(listOf(id(list, "Mehl"), id(list, "Batterien")), true, null); show(list = list)
        compose.onNodeWithContentDescription("Mehr").performClick(); compose.waitForIdle(); tap("Abgehakte entfernen")
        until { tasks.core.list(list)!!.list.total == 4 && shown("2 Einträge gelöscht") }
        tap("Rückgängig"); until { tasks.core.list(list)!!.list.total == 6 }
        val garden = tasks.list("Garten"); compose.onNodeWithTag("page-back").performClick(); until { stage.has("list-$garden") }
        compose.onNodeWithTag("list-$garden").performClick(); until { title() == "Garten" }
        compose.onNodeWithContentDescription("Mehr").performClick(); compose.waitForIdle(); tap("Löschen")
        until { stage.has("task-overview") && !stage.has("list-$garden") }
    }

    @Test fun renamingKeepsTheAmount() {
        val list = tasks.shopping(); show(list = list); val flour = id(list, "Mehl")
        compose.onNodeWithTag("task-$flour").performClick(); until { stage.has("name-field") }
        compose.onNodeWithTag("name-field").performTextReplacement("Vollkornmehl"); compose.onNodeWithTag("finish").performClick()
        until { shown("2 kg Vollkornmehl") }
    }

    // --- search ---

    private fun search(text: String) {
        compose.onNodeWithContentDescription("Suchen").performClick(); until { stage.has("search-field") }
        compose.onNodeWithTag("search-field").performTextInput(text)
    }

    @Test fun aSearchFromOneListFindsInAll() {
        val shop = tasks.shopping(); val school = tasks.school(); show(list = shop)
        val book = id(school, "Buch zurückgeben"); val rolls = id(shop, "Brötchen")
        search("körner"); until { stage.has("hit-$rolls") }
        assertTrue("found in the remark, which is shown", shown("die mit Körnern"))
        compose.onNodeWithTag("search-field").performTextReplacement("buch"); until { stage.has("hit-$book") }
        assertTrue(shown("Schule")); assertFalse(stage.has("hit-$rolls"))
        compose.onNodeWithTag("search-field").performTextReplacement("zzz"); until { shown("Nichts gefunden zu „zzz“") || stage.has("search-says") && !stage.has("hit-$book") }
        capture("search-nothing")
        compose.onNodeWithContentDescription("Zurück").performClick(); until { stage.has("task-list") }
        assertEquals("Einkauf", title())
    }

    @Test fun hitsKeepTheirPlaceWhileTheyAreTicked() {
        val shop = tasks.shopping(); show()
        tasks.add(shop, "Mehl Type 1050", "Mehlschwitze")
        val ids = listOf("Mehl", "Mehl Type 1050", "Mehlschwitze").map { id(shop, it) }
        search("mehl"); until { ids.all { stage.has("hit-$it") } }
        val places = ids.map { stage.top("hit-$it") }
        compose.onNodeWithTag("tick-${ids[0]}").performClick(); compose.onNodeWithTag("tick-${ids[1]}").performClick()
        until { tasks.done(shop).size == 2 && shown("2 erledigt") }; compose.waitForIdle()
        assertEquals(places, ids.map { stage.top("hit-$it") })
        compose.onNodeWithTag("tick-${ids[0]}").assertIsOn(); capture("search")
        tap("Rückgängig"); until { tasks.done(shop).isEmpty() }; compose.waitForIdle()
        // deleted behind the page's back: it goes, the others stay where they are in the order
        tasks.core.delete(listOf(ids[1])); until { !stage.has("hit-${ids[1]}") }
        assertTrue(stage.has("hit-${ids[0]}") && stage.has("hit-${ids[2]}"))
    }

    @Test fun aTapOnAHitOpensIt() {
        val shop = tasks.shopping(); show()
        search("batterien"); val wanted = id(shop, "Batterien"); until { stage.has("hit-$wanted") }
        compose.onNodeWithTag("hit-$wanted").performClick(); until { stage.has("name-field") }
        compose.onNodeWithTag("name-field").performTextReplacement("Akkus für die Lampe"); compose.onNodeWithTag("finish").performClick()
        until { tasks.core.list(shop)!!.contents.all.any { it.id == wanted && it.title == "Akkus für die Lampe" } }
        until { !stage.has("name-field") }
    }

    @Test fun moreThanFiftyHitsSayHowManyThereAre() {
        val list = tasks.list("Lager"); tasks.add(list, *Array(60) { "Kiste ${it + 1}" }); show()
        search("kiste"); until { shown("Die ersten 50 von 60 Treffern") }
    }

    @Test @Config(qualifiers = "de-rDE-w320dp-h640dp-xhdpi") fun searchLargeAndDark() {
        tasks.shopping(); tasks.school(); show(dark = true, font = 1.6f)
        search("auf"); until { stage.has("search-says") }; capture("search-large")
    }
}
