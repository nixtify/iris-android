package app.iris.ui

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.test.core.app.ApplicationProvider
import app.iris.core.CoreWorkspace
import app.iris.core.CoreWorkspace.Part
import app.iris.local.EntryKind
import app.iris.notes.Answer
import app.iris.notes.NotesCore
import app.iris.notes.change
import app.iris.notes.query
import com.anisync.android.R
import java.io.File
import org.json.JSONObject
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

/** The page of the lists over the core's store: what stands there, and that ticking, adding, changing and deleting reach it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "de-rDE-w393dp-h850dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V2UiRenderTestItemLists {
    @get:Rule val compose = createComposeRule()
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val stage by lazy { MenuStage(compose, context) }
    private val lists get() = stage.lists
    private val core = NotesCore(context, Part.Lists)

    @Before fun fill() {
        stage.clear()
        lists.fill("Brot", "Kuchen für Samstag")
        val shopping = lists.book.all().lists.single().id
        val rewe = section(shopping, "Rewe")
        item("Milch", "section_id" to rewe, JSONObject().put("quantity", 2).put("unit", "l"))
        item("Käse", "section_id" to rewe, JSONObject().put("remark", "im Angebot"))
        item("Mehl", "parent_id" to lists.item("Kuchen für Samstag").id, JSONObject().put("quantity", 1.5).put("unit", "kg").put("remark", "Type 405"))
        lists.fill("Taschenlampe", "Sonnencreme", list = "Urlaub")
        lists.book.check(lists.item("Taschenlampe").id, true)
    }
    @After fun leave() = stage.clear()

    private fun section(list: String, name: String): String {
        check(core.apply(change("section.create", "list_id" to list, "name" to name)) is Answer.Done)
        return core.ask(query("list", "id" to list, "here" to CoreWorkspace.here())).getJSONArray("sections").getJSONObject(0).getString("id")
    }
    private fun item(title: String, place: Pair<String, String>, content: JSONObject) = check(core.apply(change("item.create", place, "title" to title, "content" to content)) is Answer.Done)

    private fun row(title: String) = compose.onNodeWithTag("entry-${lists.item(title).id}")
    private fun until(what: () -> Boolean) = compose.waitUntil(20_000) { compose.mainClock.advanceTimeBy(50); what() }
    private fun picture(name: String) {
        val dir = File(System.getProperty("iris.screenshotDir") ?: return).apply { mkdirs() }
        File(dir, "item-lists-$name.png").outputStream().use { compose.onNodeWithTag("library-window").captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun amountRemarkAndSectionStandBelowTheTitle() {
        stage.show(EntryKind.LIST_ITEM)
        row("Milch").assertTextContains("2 l · Rewe")
        row("Käse").assertTextContains("im Angebot · Rewe")
        row("Mehl").assertTextContains("1,5 kg · Type 405")
        picture("light"); stage.change { dark = true }; picture("dark")
        stage.change { dark = false; fontScale = 1.5f }; picture("large")
    }

    @Test fun theTickBoxTicksInTheStore() {
        stage.show(EntryKind.LIST_ITEM)
        compose.onNode(isToggleable() and hasAnyAncestor(hasTestTag("entry-${lists.item("Milch").id}")), useUnmergedTree = true).performClick()
        until { lists.item("Milch").done }
    }

    @Test fun whatIsWrittenInTheEditorGoesToTheStore() {
        stage.show(EntryKind.LIST_ITEM)
        compose.onNodeWithTag("library-add").performClick(); stage.settle()
        compose.onNodeWithTag("entry-list-name").performTextReplacement("Baumarkt")
        compose.onNodeWithTag("entry-title").performTextInput("Schrauben\nDübel")
        compose.onNodeWithTag("entry-save").performClick()
        until { "Dübel" in lists.titles() }
        assertEquals(listOf("Schrauben", "Dübel"), lists.items().filter { it.first == "Baumarkt" }.map { it.second.title })
        stage.settle(); compose.onNodeWithTag("list-Baumarkt").assertExists()
    }

    @Test fun anEntryKeepsItsAmountWhenItIsRenamed() {
        stage.show(EntryKind.LIST_ITEM)
        stage.edit("entry-${lists.item("Milch").id}")
        picture("editor")
        compose.onNodeWithTag("entry-title").performTextReplacement("Hafermilch")
        compose.onNodeWithTag("entry-save").performClick()
        until { "Hafermilch" in lists.titles() }
        assertEquals("2 l · Rewe", lists.item("Hafermilch").detail)
    }

    @Test fun aSwipeDeletesAndTheBarBringsItBack() {
        stage.show(EntryKind.LIST_ITEM)
        row("Käse").performTouchInput { swipeLeft() }
        until { "Käse" !in lists.titles() }
        until { compose.onAllNodesWithText(context.getString(R.string.local_undo)).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(context.getString(R.string.local_undo)).performClick()
        until { "Käse" in lists.titles() }
        assertEquals("im Angebot · Rewe", lists.item("Käse").detail)
        stage.settle(); row("Käse").assertIsDisplayed()
    }

    @Test fun oldListsThatCouldNotMoveCanOnlyBeRead() {
        lists.clear(); lists.old("a", "Milch")
        stage.notes.stuck {
            stage.show(EntryKind.LIST_ITEM)
            compose.onNodeWithTag("entry-a").assertIsDisplayed()
            compose.onNodeWithText(context.getString(R.string.lists_read_only)).assertIsDisplayed()
            assertFalse(stage.has("library-add"))
            picture("read-only")
        }
    }

    @Test fun aListWithNothingOnItCanGo() {
        lists.clear(); lists.fill("Milch"); lists.book.delete(listOf(lists.item("Milch").id))
        stage.show(EntryKind.LIST_ITEM)
        compose.onNodeWithContentDescription(context.getString(R.string.list_delete)).performClick()
        until { lists.names().isEmpty() }
        assertTrue(lists.titles().isEmpty())
    }
}
