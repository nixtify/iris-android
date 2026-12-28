package app.iris.ui

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.automirrored.outlined.StickyNote2
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.iris.ui.header.BarAction
import app.iris.ui.header.PageHeader
import app.iris.ui.header.PageHeaderHeight
import app.iris.ui.header.PageTitle
import app.iris.ui.list.Found
import app.iris.ui.list.MarkedText
import app.iris.ui.list.Piece
import app.iris.ui.list.SearchPage
import app.iris.ui.list.SearchTexts
import app.iris.ui.list.SelectionBar
import app.iris.ui.list.SortChoices
import app.iris.ui.list.SortOption
import app.iris.ui.list.SortWay
import app.iris.ui.list.Sorting
import app.iris.ui.motion.LocalMotionLevel
import app.iris.ui.motion.MotionLevel
import com.anisync.android.R
import com.anisync.android.presentation.components.orion.OrionAccent
import com.anisync.android.presentation.components.orion.OrionGroupItem
import com.anisync.android.ui.theme.AppTheme
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** What the lists of notes and of tasks share, over invented entries, drawn on Android's host runtime, not on a phone. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "de-rDE-w393dp-h850dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V2UiRenderTestLists {
    private enum class By { Name, Created, Manual }

    @get:Rule val compose = createComposeRule()
    private var dark = false
    private var fontScale = 1f
    private val done = mutableListOf<String>()

    private fun show(content: @Composable () -> Unit) {
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale), LocalMotionLevel provides MotionLevel.CALM) {
                AppTheme(darkTheme = dark, dynamicColor = false) { Surface(Modifier.testTag("shown"), color = MaterialTheme.colorScheme.background, content = content) }
            }
        }
        settle()
    }
    private fun settle() { compose.waitForIdle(); compose.mainClock.advanceTimeBy(1_500); compose.waitForIdle() }
    private fun capture(name: String) {
        settle()
        val dir = File(System.getProperty("iris.screenshotDir")!!); dir.mkdirs()
        File(dir, "lists-$name.png").outputStream().use { compose.onNodeWithTag("shown").captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    private fun tap(text: String) { compose.onNodeWithText(text).performClick(); settle() }
    private fun button(name: String) = compose.onNodeWithContentDescription(name)
    private fun isGone(text: String) = compose.onAllNodesWithText(text).fetchSemanticsNodes().isEmpty()

    // Sorting

    private var sorting by mutableStateOf(Sorting(By.Created, true))
    private fun showSorting() = show {
        SortChoices(
            listOf(
                SortOption(By.Created, R.string.sort_created, SortWay(R.string.sort_newest, true) to SortWay(R.string.sort_oldest, false)),
                SortOption(By.Name, R.string.fav_name, SortWay(R.string.sort_a_to_z, false) to SortWay(R.string.sort_z_to_a, true)),
                SortOption(By.Manual, R.string.sort_manual),
            ),
            sorting, { sorting = it },
        )
    }

    @Test fun aChoiceBringsItsOwnDirections() {
        showSorting(); capture("sort")
        compose.onNodeWithText("Erstellt").assertIsSelected(); compose.onNodeWithText("Neueste zuerst").assertIsOn()
        tap("Name"); assertEquals(Sorting(By.Name, false), sorting)
        tap("Z bis A"); assertEquals(Sorting(By.Name, true), sorting)
        // what is chosen already keeps its direction
        tap("Name"); assertEquals(Sorting(By.Name, true), sorting)
        tap("Manuell"); assertEquals(Sorting(By.Manual, false), sorting)
        // the own order has no direction to choose, so one that is stored there goes with the next tap
        compose.runOnIdle { sorting = Sorting(By.Manual, true) }; tap("Manuell"); assertEquals(Sorting(By.Manual, false), sorting)
        assertTrue(isGone("A bis Z") && isGone("Neueste zuerst"))
    }

    @Test @Config(qualifiers = "de-rDE-w320dp-h700dp-xhdpi") fun directionsStandBelowEachOtherInLargeType() {
        fontScale = 1.6f; dark = true
        showSorting(); capture("sort-large")
        val (first, second) = listOf("Neueste zuerst", "Älteste zuerst").map { compose.onNodeWithText(it).fetchSemanticsNode().boundsInRoot }
        assertTrue("$first, $second", first.bottom <= second.top)
    }

    // Searching

    private var found by mutableStateOf<Found<String>?>(null)
    private fun showSearch() = show {
        SearchPage(
            rememberTextFieldState(), found, SearchTexts(R.string.search_open, R.plurals.select_count, R.string.day_time), 0.dp, { done += "close" }, { it }, Modifier,
        ) { i, n, hit ->
            OrionGroupItem(i, n) { MarkedText(listOf(Piece("Einkauf "), Piece("Milch", true), Piece(" $hit")), MaterialTheme.typography.bodyLarge, MaterialTheme.colorScheme.onSurface, Modifier.padding(16.dp)) }
        }
    }
    private fun search(text: String, hits: List<String>, total: Int = hits.size, leftOut: List<String> = emptyList()) {
        compose.onNodeWithTag("search-field").performTextReplacement(text)
        compose.runOnIdle { found = Found(text, hits, total, leftOut) }; settle()
    }

    @Test fun aSearchSaysWhatItFound() {
        showSearch()
        compose.onNodeWithTag("search-field").performTextInput("milch")
        settle(); assertTrue("no answer yet, so nothing about hits", isGone("Nichts gefunden für „milch“."))
        search("milch", listOf("eins", "zwei")); capture("search")
        compose.onNodeWithText("2 ausgewählt").assertIsDisplayed()
        search("milch", listOf("eins", "zwei"), 80); compose.onNodeWithText("2, 80").assertIsDisplayed()
        search("ab milch", emptyList(), leftOut = listOf("ab"))
        compose.onNodeWithText("Nichts gefunden für „ab milch“.").assertIsDisplayed()
        compose.onNodeWithText("Ohne „ab“ gesucht.").assertIsDisplayed()
        // a word that was typed twice is named once
        search("am 8 Am zu milch", listOf("eins"), leftOut = listOf("am", "8", "Am", "zu")); compose.onNodeWithText("Ohne „am“, „8“ und „zu“ gesucht.").assertIsDisplayed()
        search("ab", emptyList()); compose.onNodeWithText("So kurze Wörter werden nur in Titeln gesucht.").assertIsDisplayed()
        // an emptied field shows nothing, even with the old answer still there
        search("milch", listOf("eins")); compose.onNodeWithTag("search-field").performTextReplacement(""); settle()
        assertTrue(isGone("1 ausgewählt") && isGone("Einkauf Milch eins"))
        button("Zurück").performClick(); assertEquals(listOf("close"), done)
    }

    @Test fun comingBackFromAHitFindsThePlaceAgain() {
        var hitIsOpen by mutableStateOf(false)
        show {
            val field = rememberTextFieldState()
            val pages = rememberSaveableStateHolder()
            if (hitIsOpen) Text("Ein Treffer")
            else pages.SaveableStateProvider("search") {
                SearchPage(field, found, SearchTexts(R.string.search_open, R.plurals.select_count, R.string.day_time), 0.dp, { done += "close" }, { it }) { i, n, hit ->
                    OrionGroupItem(i, n) { Text(hit, Modifier.padding(16.dp)) }
                }
            }
        }
        compose.onNodeWithTag("search-field").assertIsFocused()
        search("milch", List(50) { "Treffer $it" })
        compose.onNodeWithTag("search-hits").performScrollToNode(hasText("Treffer 40")); settle()
        compose.runOnIdle { hitIsOpen = true }; settle()
        compose.runOnIdle { hitIsOpen = false }; settle()
        compose.onNodeWithText("Treffer 40").assertIsDisplayed()
        compose.onNodeWithTag("search-field").assertIsNotFocused()
        // what is new is read from its start
        search("zucker", List(50) { "Fund $it" }); compose.onNodeWithText("Fund 0").assertIsDisplayed()
    }

    /** With text in it, TalkBack must read that and not the hint. */
    @Test fun theHintIsOnlyTheNameOfAnEmptyField() {
        showSearch()
        val field = compose.onNodeWithTag("search-field")
        field.assert(hasContentDescription("Suchen")); field.performTextInput("milch"); field.assert(!hasContentDescription("Suchen"))
    }

    @Test @Config(qualifiers = "de-rDE-w320dp-h700dp-xhdpi") fun aSearchWithLargeText() {
        fontScale = 1.6f; dark = true
        showSearch(); search("ab milch", listOf("mit einem langen Rest, der umbricht und dann aufhört", "zwei")); capture("search-large")
    }

    // Selecting, and the header it stands in for

    private fun actions(any: Boolean) = listOf(
        BarAction(Icons.Outlined.Search, R.string.search_open) { done += "search" },
        BarAction(Icons.AutoMirrored.Outlined.Sort, R.string.sort_title) { done += "sort" },
        BarAction(Icons.Outlined.Delete, R.string.select_start, any) { done += "third" },
    )

    @Test @Config(qualifiers = "de-rDE-w320dp-h700dp-xhdpi") fun theSelectionBarCounts() {
        var count by mutableIntStateOf(0)
        fontScale = 1.6f
        show { SelectionBar(count, 0.dp, { done += "end" }, actions(count > 0)) }
        button("Auswählen").assertIsNotEnabled(); button("Auswählen").performClick()
        compose.runOnIdle { count = 12 }; capture("select-large")
        compose.onNodeWithText("12 ausgewählt").assertIsDisplayed()
        button("Auswählen").performClick(); button("Auswahl beenden").performClick()
        assertEquals(listOf("third", "end"), done)
    }

    @Test @Config(qualifiers = "de-rDE-w320dp-h700dp-xhdpi") fun aLongNameFitsBesideTheActions() {
        var collapsed by mutableFloatStateOf(0f)
        fontScale = 1.6f; dark = true
        show {
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxWidth().height(if (collapsed == 0f) PageHeaderHeight.Open else PageHeaderHeight.Bar)) {
                    PageHeader(PageTitle("Unterlagen für die Steuererklärung", "30 Notizen", Icons.AutoMirrored.Outlined.StickyNote2, OrionAccent.Purple, MaterialShapes.Flower), collapsed, 0.dp, { done += "back" }, actions = actions(true))
                }
            }
        }
        capture("header-large")
        for (at in listOf(0f, 1f)) {
            compose.runOnIdle { collapsed = at }; settle()
            button("Suchen").performClick(); button("Sortieren").performClick(); button("Zurück").performClick()
        }
        capture("header-large-bar")
        assertEquals(listOf("search", "sort", "back", "search", "sort", "back"), done)
        val title = compose.onNodeWithTag("page-title").fetchSemanticsNode().boundsInRoot
        val search = button("Suchen").fetchSemanticsNode().boundsInRoot
        assertTrue("$title, $search", title.width > 0 && title.right <= search.left + 1 && title.center.y in search.top..search.bottom)
    }
}
