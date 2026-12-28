package app.iris.ui

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.iris.tasks.TaskActions
import app.iris.tasks.TaskColor
import app.iris.tasks.TaskColorChoice
import app.iris.tasks.TaskContents
import app.iris.tasks.TaskFolds
import app.iris.tasks.TaskItem
import app.iris.tasks.TaskSamples
import app.iris.tasks.TaskSort
import app.iris.tasks.TaskWords
import app.iris.tasks.lines
import app.iris.tasks.taskLines
import app.iris.tasks.taskOverview
import app.iris.ui.list.SortChoices
import app.iris.ui.list.Sorting
import com.anisync.android.presentation.components.orion.OrionAccent
import com.anisync.android.presentation.components.orion.orionTonal
import com.anisync.android.ui.theme.AppTheme
import java.io.File
import java.time.format.DateTimeFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The lists, their items and sections and the colours, without a store behind them. Everything in the pictures is invented. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "de-rDE-w393dp-h850dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V2UiRenderTestTasks {
    @get:Rule val compose = createComposeRule()
    private var folds by mutableStateOf(TaskFolds())
    private var contents by mutableStateOf(TaskSamples.shopping)
    private val calls = mutableStateListOf<String>()
    private val actions = TaskActions(
        onTick = { calls += "tick ${it.id}" }, onOpen = { calls += "open ${it.id}" }, onDelete = { calls += "delete ${it.id}" },
        onSubtasks = { folds = folds.toggleSubtasks(it.id) }, onSection = { folds = folds.toggleSection(it) }, onDone = { folds = folds.toggleDone() },
    )

    private fun capture(name: String) {
        compose.waitForIdle()
        val dir = File(System.getProperty("iris.screenshotDir")!!); dir.mkdirs()
        File(dir, "tasks-$name.png").outputStream().use { compose.onNodeWithTag("window").captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun window(dark: Boolean = false, font: Float = 1f, content: @Composable () -> Unit) = compose.setContent {
        CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, font)) {
            AppTheme(darkTheme = dark, dynamicColor = false) { Surface(Modifier.fillMaxSize().testTag("window"), color = MaterialTheme.colorScheme.background, content = content) }
        }
    }

    private fun page(dark: Boolean = false, font: Float = 1f, content: LazyListScope.(TaskWords) -> Unit) = window(dark, font) {
        val words = TaskWords(LocalContext.current, TaskSamples.today, DateTimeFormatter.ofPattern("HH:mm"))
        LazyColumn(Modifier.testTag("page"), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) { content(words) }
    }

    private fun list(shown: TaskContents, dark: Boolean = false, font: Float = 1f) {
        contents = shown
        page(dark, font) { taskLines(contents.lines(folds), it, actions) }
    }

    private fun overview(name: String, dark: Boolean = false, font: Float = 1f) { page(dark, font) { words -> taskOverview(TaskSamples.lists, words) { calls += "list ${it.id}" } }; capture("overview-$name") }
    private fun shopping(name: String, dark: Boolean = false, font: Float = 1f) { folds = TaskFolds(held = mapOf("butter" to null)); list(TaskSamples.shopping, dark, font); capture("shopping-$name") }
    private fun school(name: String, dark: Boolean = false, font: Float = 1f) { folds = TaskFolds(subtasks = setOf("talk", "slides", "pictures")); list(TaskSamples.school, dark, font); capture("school-$name") }
    private fun full(name: String, dark: Boolean = false, font: Float = 1f) { list(TaskSamples.full, dark, font); capture("full-$name") }

    // --- pictures ---

    @Test fun overviewLight() = overview("light")
    @Test fun overviewDark() = overview("dark", dark = true)
    @Test @Config(qualifiers = "de-rDE-w320dp-h640dp-xhdpi") fun overviewLarge() = overview("large", font = 1.6f)
    @Test fun shoppingLight() = shopping("light")
    @Test fun shoppingDark() = shopping("dark", dark = true)
    @Test @Config(qualifiers = "de-rDE-w320dp-h1000dp-xhdpi") fun shoppingLarge() = shopping("large", font = 1.6f)
    @Test fun schoolLight() = school("light")
    @Test fun schoolDark() = school("dark", dark = true)
    @Test @Config(qualifiers = "de-rDE-w320dp-h1200dp-xhdpi") fun schoolLarge() = school("large", font = 1.6f)
    @Test fun fullLight() = full("light")
    @Test @Config(qualifiers = "de-rDE-w320dp-h1000dp-xhdpi") fun fullLarge() = full("large", font = 1.6f)
    @Test @Config(qualifiers = "en-rUS-w393dp-h850dp-xhdpi") fun schoolEnglish() = school("english")
    @Test fun noList() { page { words -> taskOverview(emptyList(), words, onOpen = {}) }; compose.onNodeWithText("Noch keine Liste").assertExists(); capture("overview-empty") }

    // --- what a person does ---

    @Test fun theBoxTicksAndTheLineOpens() {
        list(TaskSamples.shopping)
        compose.onNodeWithTag("tick-flour").assertIsOff().performClick()
        compose.onNodeWithTag("task-flour").performClick()
        assertEquals(listOf("tick flour", "open flour"), calls.toList())
    }

    @Test fun aSwipeToTheLeftDeletes() {
        list(TaskSamples.shopping)
        compose.onNodeWithTag("task-flour").performTouchInput { swipeLeft() }
        compose.waitUntil(5_000) { calls.isNotEmpty() }
        assertEquals(listOf("delete flour"), calls.toList())
    }

    @Test fun aSectionFoldsAsAWhole() {
        list(TaskSamples.shopping)
        compose.onNodeWithTag("section-market").assertHeightIsAtLeast(48.dp).performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("task-flour").fetchSemanticsNodes().isEmpty() }
        compose.onNodeWithTag("section-drugstore").assertExists()
        compose.onNodeWithTag("section-done").performClick()
        compose.onNodeWithTag("page").performScrollToNode(hasTestTag("task-butter"))
        compose.onNodeWithTag("tick-butter").assertIsOn()
    }

    @Test fun subtasksUnfoldBelowTheirTask() {
        list(TaskSamples.school)
        assertTrue(compose.onAllNodesWithTag("task-slides").fetchSemanticsNodes().isEmpty())
        compose.onNodeWithTag("subtasks-talk").assertContentDescriptionEquals("2 von 5, Unteraufgaben zeigen").performClick()
        compose.onNodeWithTag("task-slides").assertExists()
        assertTrue("the level below stays folded", compose.onAllNodesWithTag("task-pictures").fetchSemanticsNodes().isEmpty())
    }

    @Test fun aBareItemIsLowAndItsBoxIsLargeEnough() {
        list(TaskSamples.shopping)
        compose.onNodeWithTag("task-paper").assertHeightIsEqualTo(52.dp)
        compose.onNodeWithTag("tick-paper").assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
    }

    @Test fun talkBackReadsALineAsOneSentence() {
        list(TaskSamples.school)
        compose.onNodeWithTag("task-vocabulary").assertContentDescriptionEquals("Vokabeln Unit 4, überfällig seit 18. Dezember, Priorität hoch, nicht erledigt")
        compose.onNodeWithTag("tick-vocabulary").assertContentDescriptionEquals("Vokabeln Unit 4")
        compose.onNodeWithTag("task-talk").assertContentDescriptionEquals("Referat über Gezeiten, fällig morgen, 08:00, mit Erinnerung, Priorität mittel, 2 von 5 Unteraufgaben erledigt, nicht erledigt")
    }

    @Test fun aLineOffersTalkBackWhatElseCanBeDoneWithIt() {
        list(TaskSamples.school)
        fun offers(id: String) = compose.onNodeWithTag("task-$id").fetchSemanticsNode().config[SemanticsActions.CustomActions]
        assertEquals(listOf("Verschieben nach …", "Eintrag löschen"), offers("vocabulary").map { it.label })
        assertEquals(listOf("Verschieben nach …", "Eintrag löschen", "Unteraufgaben zeigen"), offers("talk").map { it.label })
        compose.runOnUiThread { offers("talk").last().action() }
        compose.waitForIdle()
        compose.onNodeWithTag("task-slides").assertExists()
        assertEquals(listOf("Verschieben nach …", "Eintrag löschen", "Unteraufgaben verbergen"), offers("talk").map { it.label })
        compose.runOnUiThread { offers("talk")[1].action() }
        assertEquals("delete talk", calls.last())
    }

    @Test fun fiveHundredItemsAreComposedOnlyWhereTheyAreSeen() {
        list(TaskContents(List(500) { TaskItem("$it", "Eintrag $it") }))
        assertTrue(compose.onAllNodesWithTag("page").fetchSemanticsNodes().single().children.size < 40)
        compose.onNodeWithTag("page").performScrollToNode(hasTestTag("task-499"))
        compose.onNodeWithTag("task-499").assertExists()
    }

    // --- sorting ---

    @Test fun eachOrderStartsWithTheDirectionThatFitsIt() {
        var chosen by mutableStateOf(Sorting(TaskSort.MANUAL, false))
        window { SortChoices(TaskSort.options, chosen) { chosen = it } }
        fun started(choice: String, way: String, desc: Boolean) {
            compose.onNodeWithText(choice).performClick()
            compose.onNodeWithText(way).assertIsOn()
            assertEquals(choice, desc, chosen.desc)
        }
        started("Fällig", "Früheste zuerst", false)
        started("Priorität", "Wichtigste zuerst", false)
        started("Titel", "A bis Z", false)
        started("Erstellt", "Neueste zuerst", true)
        compose.onNodeWithText("Manuell").performClick()
        assertEquals(Sorting(TaskSort.MANUAL, false), chosen)
        assertEquals("the names of the core", listOf("manual", "due", "priority", "title", "created"), TaskSort.entries.map { it.named })
    }
    @Test @Config(qualifiers = "de-rDE-w320dp-h700dp-xhdpi") fun sortingLarge() { window(dark = true, font = 1.6f) { SortChoices(TaskSort.options, Sorting(TaskSort.PRIORITY, true)) {} }; capture("sort-large") }

    // --- colours ---

    @Test fun aColourIsChosenByItsName() {
        var chosen by mutableStateOf(TaskColor.TEAL)
        window { TaskColorChoice(chosen, { chosen = it }) }
        compose.onNodeWithTag("color-teal").assertIsSelected().assertContentDescriptionEquals("Türkis").assertHeightIsAtLeast(48.dp)
        capture("colors-light")
        compose.onNodeWithTag("color-none").performClick()
        compose.waitForIdle()
        assertEquals(TaskColor.NONE, chosen)
    }
    @Test @Config(qualifiers = "de-rDE-w320dp-h640dp-xhdpi") fun colorsDarkAndLarge() { window(dark = true, font = 1.6f) { TaskColorChoice(TaskColor.RED, {}) }; capture("colors-large") }

    private fun contrast(a: Color, b: Color): Float { val (hi, lo) = listOf(a.luminance(), b.luminance()).sortedDescending(); return (hi + .05f) / (lo + .05f) }

    /** 3 : 1 is what a sign needs. Each stands on its own colour, on a row, and the circles of the choice on the page. */
    private fun signsAreSeen(dark: Boolean) {
        val low = mutableListOf<String>()
        window(dark) {
            val grounds = listOf(MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.colorScheme.background)
            (TaskColor.entries.map { it.name to it.accent } + listOf("low" to OrionAccent.Blue, "medium" to OrionAccent.Yellow, "high" to OrionAccent.Orange)).forEach { (name, accent) ->
                val (container, sign) = orionTonal(accent)
                (grounds + container).map { contrast(sign, it) }.filter { it < 3f }.forEach { low += "$name $it" }
            }
        }
        compose.waitForIdle()
        assertEquals(emptyList<String>(), low.toList())
    }
    @Test fun signsAreSeenInLight() = signsAreSeen(dark = false)
    @Test fun signsAreSeenInDark() = signsAreSeen(dark = true)
}
