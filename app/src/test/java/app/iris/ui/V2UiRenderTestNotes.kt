package app.iris.ui

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.iris.local.EntryKind
import app.iris.notes.NoteSort
import app.iris.notes.NotesActions
import app.iris.notes.NotesBrowser
import app.iris.notes.NotesView
import app.iris.notes.SampleShelf
import app.iris.ui.header.FrontList
import app.iris.ui.library.LibraryFrame
import app.iris.ui.library.rememberLibraryHeader
import app.iris.ui.list.DayWords
import app.iris.ui.list.Sorting
import app.iris.ui.motion.LocalMotionLevel
import app.iris.ui.motion.MotionLevel
import com.anisync.android.ui.theme.AppTheme
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The pages of the notes over invented ones, drawn on Android's host runtime, not on a phone. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "de-rDE-w393dp-h850dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V2UiRenderTestNotes {
    @get:Rule val compose = createComposeRule()
    private lateinit var browser: NotesBrowser
    private val done = mutableListOf<String>()
    private var shelf = SampleShelf.filled { if (it.substringBefore(' ') in Changes) done += it }
    private var dark by mutableStateOf(false)
    private var fontScale by mutableStateOf(1f)

    private fun show(folder: String? = null) {
        compose.setContent {
            val scope = rememberCoroutineScope()
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale), LocalMotionLevel provides MotionLevel.CALM) {
                AppTheme(darkTheme = dark, dynamicColor = false) {
                    browser = androidx.compose.runtime.remember { NotesBrowser(shelf, scope, Dispatchers.Unconfined).also { it.open(folder) } }
                    val context = LocalContext.current
                    val days = androidx.compose.runtime.remember { DayWords(context, LocalDate.parse("2026-12-23"), DateTimeFormatter.ofPattern("HH:mm")) }
                    val view = androidx.compose.runtime.remember { NotesView(browser, NotesActions({ done += "back" }, { done += "note $it" }, { done += "new in $it" }), days, SampleShelf.zone) }
                    val list = androidx.compose.runtime.remember { FrontList { browser.list(browser.folder?.at?.id) } }
                    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).testTag("page")) {
                        LibraryFrame(listOf(EntryKind.LIST_ITEM, EntryKind.NOTE), EntryKind.NOTE, { 0 }, mapOf(EntryKind.NOTE to view), rememberLibraryHeader(list, 0.dp, browser.selected != null), 0.dp, {}, {}) { _, _ -> }
                    }
                }
            }
        }
        settle()
    }
    private fun settle() { compose.waitForIdle(); compose.mainClock.advanceTimeBy(1_500); compose.waitForIdle() }
    private fun capture(name: String) {
        settle()
        val dir = File(System.getProperty("iris.screenshotDir")!!); dir.mkdirs()
        File(dir, "notes-$name.png").outputStream().use { compose.onNodeWithTag("page").captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    /** A window over the page, like the one for sorting, is a root of its own. */
    private fun captureWindow(name: String, tag: String = "sort") {
        settle()
        File(System.getProperty("iris.screenshotDir")!!, "notes-$name.png").outputStream().use { compose.onNodeWithTag(tag).captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    private fun tap(text: String) { compose.onNodeWithText(text).performClick(); settle() }
    private fun button(name: String) = compose.onNodeWithContentDescription(name)
    private fun top(text: String) = compose.onNodeWithText(text).getUnclippedBoundsInRoot().top

    private fun pictures(name: String) {
        show(); capture(name)
        compose.runOnUiThread { browser.open("geometry") }; capture("$name-folder")
        compose.onNodeWithText("Pythagoras").performTouchInput { longClick() }; settle(); tap("Strahlensätze"); capture("$name-select")
        compose.runOnUiThread { browser.endSelection(); browser.startSearch() }; settle(); compose.onNodeWithTag("search-field").performTextInput("milch"); capture("$name-search")
    }
    @Test fun light() = pictures("light")
    @Test fun dark() { dark = true; pictures("dark") }
    @Test @Config(qualifiers = "de-rDE-w320dp-h700dp-xhdpi") fun narrowWithLargeText() { fontScale = 1.6f; dark = true; pictures("large") }
    @Test @Config(qualifiers = "en-rGB-w320dp-h700dp-xhdpi") fun narrowInEnglish() { fontScale = 1.6f; pictures("large-en") }

    @Test fun foldersOpenAsLevelsAndBackGoesUp() {
        show()
        tap("Schule"); tap("Mathe"); tap("Geometrie")
        compose.onNodeWithText("7 Notizen").assertIsDisplayed()
        tap("Schule")
        compose.onNodeWithText("Mathe").assertIsDisplayed(); assertEquals("school", browser.folder!!.at.id)
        button("Zurück").performClick(); settle()
        assertEquals(null, browser.folder!!.at.id)
        button("Zurück").performClick(); assertEquals(listOf("back"), done)
        tap("Geschenkideen"); assertEquals("note gifts", done.last())
    }

    @Test @Config(qualifiers = "de-rDE-w320dp-h700dp-xhdpi") fun aLongPathKeepsTheFolderRightAbove() {
        var parent: String? = null
        for (i in 1..6) { shelf.dir("deep$i", parent, "Ein Ordner der Ebene $i mit langem Namen"); parent = "deep$i" }
        fontScale = 1.6f
        show("deep6"); capture("deep")
        compose.onNodeWithText("Ein Ordner der Ebene 5 mit langem Namen").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        compose.onAllNodesWithText("Ein Ordner der Ebene 4 mit langem Namen").fetchSemanticsNodes().let { assertTrue(it.isEmpty()) }
        button("Weitere Ordner darüber").performClick(); settle()
        tap("Ein Ordner der Ebene 2 mit langem Namen")
        assertEquals("deep2", browser.folder!!.at.id)
    }

    @Test @Config(qualifiers = "de-rDE-w320dp-h700dp-xhdpi") fun aLongNameFitsBesideTheActions() {
        shelf.dir("long", null, "Unterlagen für die Steuererklärung"); repeat(30) { shelf.note("n$it", "long", "Beleg $it") }
        fontScale = 1.6f; dark = true
        show("long")
        compose.onNodeWithTag("folder-list").performTouchInput { swipeUp() }; capture("collapsed")
        val title = compose.onNodeWithTag("page-title").fetchSemanticsNode().boundsInRoot
        val search = button("Suchen").fetchSemanticsNode().boundsInRoot
        assertTrue("$title, $search", title.width > 0 && title.right <= search.left + 1 && title.center.y in search.top..search.bottom)
    }

    @Test fun anEmptyFolderSaysSo() {
        dark = true; show("empty"); capture("empty")
        compose.onNodeWithText("Hier ist noch nichts").assertIsDisplayed()
        compose.onNodeWithText("Keine Notizen").assertIsDisplayed()
        compose.onNodeWithTag("library-add").performClick(); assertEquals(listOf("new in empty"), done)
    }

    @Test fun sortingTakesEffectAtOnce() {
        show()
        button("Sortieren").performClick(); settle()
        compose.onNodeWithText("Geändert").assertIsSelected()
        captureWindow("sort")
        tap("Name")
        assertEquals(Sorting(NoteSort.Name, false), browser.folder!!.sorting)
        tap("Z bis A"); assertEquals(listOf("wifi", "shelf", "gifts", "films"), browser.folder!!.notes.map { it.id })
        // what is chosen already keeps its direction
        tap("Name"); assertEquals(true, browser.folder!!.sorting.desc)
        tap("Manuell"); assertEquals(Sorting(NoteSort.Manual, false), browser.folder!!.sorting)
        compose.onAllNodesWithText("A bis Z").fetchSemanticsNodes().let { assertTrue(it.isEmpty()) }
        tap("Erstellt"); assertEquals(Sorting(NoteSort.Created, true), browser.folder!!.sorting)
    }

    @Test fun draggingAndTalkBackMoveWithinTheGroup() {
        show("geometry")
        val step = with(compose.density) { (top("Strahlensätze") - top("Pythagoras")).toPx() }
        compose.onNodeWithTag("handle-pythagoras", useUnmergedTree = true).performTouchInput {
            down(center); advanceEventTime(200)
            repeat(12) { moveBy(Offset(0f, step * 1.2f / 12)); advanceEventTime(30) }
        }
        capture("drag")
        compose.onNodeWithTag("handle-pythagoras", useUnmergedTree = true).performTouchInput { up() }
        settle()
        assertEquals(listOf("rays", "pythagoras", "questions"), browser.folder!!.notes.map { it.id })
        val actions = compose.onNode(hasText("Pythagoras")).fetchSemanticsNode().config[SemanticsActions.CustomActions]
        assertEquals(listOf("Nach oben", "Nach unten", "Löschen"), actions.map { it.label })
        compose.runOnUiThread { actions[1].action() }; settle()
        assertEquals(listOf("rays", "questions", "pythagoras"), browser.folder!!.notes.map { it.id })
    }

    @Test fun aNoteIsDeletedAtOnceAndAFullFolderAfterAQuestion() {
        show()
        compose.onNodeWithText("Film-Liste").performTouchInput { swipeLeft() }; settle()
        assertEquals(listOf("delete [films]"), done)
        compose.onNodeWithText("Schule").performTouchInput { swipeLeft() }; settle()
        compose.onNodeWithText("„Schule“ löschen?").assertIsDisplayed()
        compose.onNodeWithText("Im Ordner und seinen Unterordnern sind 7 Notizen. Sie werden mitgelöscht.").assertIsDisplayed()
        compose.onNodeWithText("Schule").assertIsDisplayed()
        tap("Abbrechen"); assertEquals(1, done.size)
        compose.onNodeWithText("Schule").performTouchInput { swipeLeft() }; settle(); tap("Löschen")
        assertEquals("delete [school]", done.last())
    }

    @Test fun severalLinesAreSelected() {
        show()
        button("Mehr").performClick(); settle(); tap("Auswählen")
        compose.onNodeWithText("0 ausgewählt").assertIsDisplayed(); button("Löschen").assertIsNotEnabled()
        tap("Film-Liste"); tap("Geschenkideen")
        compose.onNodeWithText("2 ausgewählt").assertIsDisplayed(); button("Schlagworte").assertIsEnabled()
        tap("Haushalt")
        button("Schlagworte").assertIsNotEnabled()
        button("Verschieben").performClick(); settle()
        compose.onNodeWithText("Verschieben nach").assertIsDisplayed()
        compose.runOnUiThread { browser.changes.close() }; settle()
        button("Löschen").performClick(); settle()
        compose.onNodeWithText("3 Einträge löschen?").assertIsDisplayed()
        tap("Löschen"); assertEquals("delete [films, gifts, home]", done.last())
        assertEquals(null, browser.selected)
    }

    private fun swiped(text: String) { compose.onNodeWithText(text).performTouchInput { swipeLeft() }; settle() }

    @Test fun deletingIsTakenBackAsAWhole() {
        show()
        compose.onNodeWithText("Haushalt").performTouchInput { longClick() }; settle(); tap("Film-Liste")
        button("Löschen").performClick(); settle(); tap("Löschen")
        compose.onNodeWithText("2 Einträge gelöscht").assertIsDisplayed(); capture("undo")
        compose.onAllNodesWithText("Haushalt").fetchSemanticsNodes().let { assertTrue(it.isEmpty()) }
        tap("Rückgängig")
        compose.onNodeWithText("Haushalt").assertIsDisplayed(); compose.onNodeWithText("Film-Liste").assertIsDisplayed()
        // the next one takes the place of the bar, and what is behind it is too late
        swiped("Film-Liste"); compose.onNodeWithText("1 Notiz gelöscht").assertIsDisplayed()
        shelf.create(null, "Von anderswo")
        tap("Rückgängig")
        compose.onNodeWithText("Das wurde inzwischen geändert und bleibt, wie es ist.").assertIsDisplayed()
    }

    @Test fun aFolderGetsItsNameAndTheReasonWhenItCannot() {
        show("school")
        button("Mehr").performClick(); settle(); tap("Neuer Ordner")
        compose.onNodeWithTag("finish").assertIsNotEnabled()
        val field = compose.onNodeWithTag("name-field")
        field.performTextInput("mathe"); tap("Anlegen")
        compose.onNodeWithText("Hier gibt es schon einen Ordner „mathe“.").assertIsDisplayed(); captureWindow("name", "notes-window")
        field.performTextReplacement("Mathematik".repeat(9))
        compose.onAllNodesWithText("Hier gibt es schon", substring = true).fetchSemanticsNodes().let { assertTrue(it.isEmpty()) }
        tap("Anlegen"); compose.onNodeWithText("Der Name darf höchstens 80 Zeichen haben.").assertIsDisplayed()
        shelf.refuses = true; field.performTextReplacement(" Physik "); tap("Anlegen")
        compose.onNodeWithText("Das konnte nicht gespeichert werden. Ist der Speicher voll?").assertIsDisplayed()
        shelf.refuses = false; tap("Anlegen")
        assertEquals("create Physik in school", done.last())
        compose.onNodeWithText("Ordner „Physik“ angelegt").assertIsDisplayed(); compose.onNodeWithText("Physik").assertIsDisplayed()
        button("Mehr").performClick(); settle(); tap("Umbenennen")
        // the old name is selected, so typing replaces it
        field.performTextInput("Klasse 10"); compose.onNodeWithTag("finish").performClick(); settle()
        compose.onNodeWithText("Umbenannt in „Klasse 10“").assertIsDisplayed()
        assertEquals("Klasse 10", browser.folder!!.at.name)
    }

    @Test fun aFolderDoesNotGoIntoItself() {
        shelf.dir("maths2", "home", "Mathe")
        show("maths")
        button("Mehr").performClick(); settle(); tap("Verschieben")
        captureWindow("move", "notes-window")
        assertEquals("the folder and what is in it", 3, compose.onAllNodesWithText("Wird selbst verschoben").fetchSemanticsNodes().size)
        compose.onNodeWithText("Klausur Januar").assertIsNotEnabled()
        compose.onNodeWithText("Liegt schon hier").assertIsNotEnabled()
        tap("Haushalt"); compose.onNodeWithText("Dort gibt es schon einen Ordner „Mathe“.").assertIsDisplayed()
        tap("Karten")
        compose.onNodeWithText("1 Ordner nach „Karten“ verschoben").assertIsDisplayed()
        assertEquals(listOf("", "Urlaub Ostsee", "Karten"), browser.folder!!.above.map { it.name })
    }

    @Test fun tagsOfSeveralNotesAreOneStep() {
        show()
        compose.onNodeWithText("Geschenkideen").performTouchInput { longClick() }; settle(); tap("Maße vom Regal")
        button("Schlagworte").performClick(); settle()
        // one of the two has it: a tap gives it to both, the next one takes it from both
        for (tag in listOf("Wohnung", "Klausur", "Klausur", "Weihnachten", "Weihnachten")) { compose.onNode(hasText(tag) and hasAnyAncestor(hasTestTag("tags"))).performClick(); settle() }
        val field = compose.onNodeWithTag("name-field")
        field.performTextInput("Bald"); button("Schlagwort hinzufügen").performClick(); settle(); captureWindow("tags", "notes-window")
        val long = "Eins".repeat(12)
        field.performTextInput(long); tap("Übernehmen")
        compose.onNodeWithText("Der Name darf höchstens 40 Zeichen haben.").assertIsDisplayed()
        field.performTextReplacement("rezept"); tap("Übernehmen")
        assertEquals("tag [gifts, shelf] +[Bald, Rezept, Wohnung] -[Weihnachten]", done.last())
        compose.onNodeWithText("Schlagworte geändert: 2 Notizen").assertIsDisplayed()
        assertEquals(null, browser.selected)
        tap("Rückgängig"); assertEquals(listOf("Weihnachten"), browser.folder!!.notes.first { it.id == "gifts" }.tags)
    }

    @Test @Config(qualifiers = "de-rDE-w320dp-h700dp-xhdpi") fun windowsWithLargeText() {
        var parent: String? = null
        for (i in 1..9) { shelf.dir("deep$i", parent, "Ein Ordner der Ebene $i mit langem Namen"); parent = "deep$i" }
        fontScale = 1.6f; dark = true
        show()
        compose.runOnUiThread { browser.changes.askTarget(setOf("films")) }; captureWindow("large-move", "notes-window")
        compose.onNodeWithTag("targets").performTouchInput { swipeUp() }; captureWindow("large-move-deep", "notes-window")
        compose.runOnUiThread { browser.changes.close(); browser.changes.askTags(setOf("films", "gifts")) }; captureWindow("large-tags", "notes-window")
        compose.runOnUiThread { browser.changes.close(); browser.changes.askNewFolder() }; captureWindow("large-name", "notes-window")
    }

    @Test fun theSearchSaysWhatItDoesNotFind() {
        repeat(60) { shelf.note("many$it", "home", "Serie $it") }
        show()
        button("Suchen").performClick(); settle()
        val field = compose.onNodeWithTag("search-field")
        field.performTextInput("Serie"); settle()
        compose.onNodeWithText("Die ersten 50 von 60 Treffern").assertIsDisplayed()
        field.performTextReplacement("zu"); settle()
        compose.onNodeWithText("So kurze Wörter werden nur in Titeln gesucht.").assertIsDisplayed()
        field.performTextReplacement("zu xyz"); settle(); capture("search-nothing")
        compose.onNodeWithText("Nichts gefunden für „zu xyz“.").assertIsDisplayed()
        compose.onNodeWithText("Ohne „zu“ gesucht.").assertIsDisplayed()
        field.performTextReplacement("milchreis"); settle()
        compose.onNodeWithText("1 Treffer in allen Ordnern").assertIsDisplayed()
        tap("Milchreis"); assertEquals("note rice", done.last())
        button("Zurück").performClick(); settle(); compose.onNodeWithText("Haushalt").assertIsDisplayed()
    }

    @Test fun aThousandNotesKeepTheirPlaceAcrossLevels() {
        repeat(1_000) { shelf.note("n$it", "home", "Notiz $it", "Zeile dazu", tags = arrayOf("Archiv")) }
        show("home")
        compose.onNodeWithText("1002 Notizen").assertIsDisplayed()
        compose.runOnUiThread { browser.sort(Sorting(NoteSort.Manual, false)) }; settle()
        compose.onNodeWithTag("folder-list").performScrollToIndex(700); capture("many")
        val first = browser.list("home").firstVisibleItemIndex
        compose.runOnUiThread { browser.open("recipes") }; settle()
        compose.onNodeWithText("Milchreis").assertIsDisplayed()
        button("Zurück").performClick(); settle()
        assertEquals(first, browser.list("home").firstVisibleItemIndex)
        compose.onNodeWithText("Haushalt").assertIsDisplayed()
    }

    private companion object { val Changes = setOf("create", "rename", "move", "tag", "delete") }
}
