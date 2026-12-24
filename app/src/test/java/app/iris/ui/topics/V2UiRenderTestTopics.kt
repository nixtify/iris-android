package app.iris.ui.topics

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import app.iris.history.InventedHistory
import app.iris.history.InventedTopics
import app.iris.history.Reading
import app.iris.ui.motion.LocalMotionLevel
import app.iris.ui.motion.MotionLevel
import com.anisync.android.data.AppSettings
import com.anisync.android.presentation.util.LocalAppSettings
import com.anisync.android.ui.theme.AppTheme
import java.io.File
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.MainScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The page of the topics: every action as the finger does it, and pictures of its states. Everything in it is invented. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "de-rDE-w393dp-h780dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V2UiRenderTestTopics {
    @get:Rule val compose = createComposeRule()
    private var topics = InventedTopics.some()
    private lateinit var model: TopicsModel
    private var dark by mutableStateOf(false)
    private var fontScale by mutableFloatStateOf(1f)
    private var closed = 0
    private var chats = 0

    private fun show() {
        val settings = AppSettings(ApplicationProvider.getApplicationContext<Application>())
        model = TopicsModel(topics, MainScope())
        compose.setContent {
            CompositionLocalProvider(LocalAppSettings provides settings, LocalMotionLevel provides MotionLevel.FULL, LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                AppTheme(darkTheme = dark, dynamicColor = false) { Surface(color = MaterialTheme.colorScheme.background) { TopicsPages(model, { closed++ }, { chats++ }) } }
            }
        }
        settle()
    }
    private fun settle() { compose.waitForIdle(); compose.mainClock.advanceTimeBy(1_500); compose.waitForIdle() }
    private fun change(what: () -> Unit) { compose.runOnUiThread(what); settle() }
    private fun tap(node: SemanticsNodeInteraction) { node.performClick(); settle() }
    private fun menu(id: String, choice: String) { tap(compose.onNodeWithTag("menu-$id")); tap(compose.onNodeWithText(choice)) }
    private fun shows(text: String) = compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
    private fun count(tag: String) = compose.onAllNodesWithTag(tag).fetchSemanticsNodes().size
    private fun capture(name: String, node: SemanticsNodeInteraction = compose.onNodeWithTag("topics")) {
        val file = File(System.getProperty("iris.screenshotDir")!!, "topics-$name.png").apply { parentFile!!.mkdirs() }
        file.outputStream().use { node.captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    private val dialog get() = compose.onNode(isDialog())

    private fun pictures(name: String) {
        capture("$name-list")
        tap(compose.onNodeWithTag("menu-math")); capture("$name-menu", compose.onNode(isPopup()))
        tap(compose.onNodeWithText("Umbenennen")); capture("$name-rename", dialog); change { model.dismiss() }
        menu("math", "Löschen"); capture("$name-delete", dialog); change { model.dismiss() }
        change { model.open(Reading.OfTopic("math")) }; capture("$name-topic")
        change { model.close(); model.open(Reading.OfTalk("loose2")) }; capture("$name-talk")
        change { model.close() }
        tap(compose.onNodeWithContentDescription("Suchen")); compose.onNodeWithTag("search-field").performTextInput("ma"); settle(); capture("$name-search")
    }

    @Test fun light() { show(); pictures("light") }
    @Test fun dark() { dark = true; show(); pictures("dark") }
    @Test @Config(qualifiers = "de-rDE-w320dp-h640dp-xhdpi") fun narrowWithLargeText() { fontScale = 1.6f; show(); pictures("large"); change { dark = true }; capture("large-dark") }
    @Test @Config(qualifiers = "en-rGB-w393dp-h780dp-xhdpi") fun english() { show(); capture("english"); change { model.askDelete(model.topic("math")!!) }; capture("english-delete", dialog) }

    @Test fun emptyLoadingAndFailed() {
        topics = InventedTopics()
        val gate = CompletableDeferred<Unit>().also { topics.gate = it }
        show(); capture("loading")
        topics.fails = 1; topics.gate = null; gate.complete(Unit); settle()
        capture("failed")
        tap(compose.onNodeWithText("Nochmal versuchen"))
        assertTrue(shows("Noch keine Themen")); capture("empty")
        assertEquals("there is nothing to look in", 0, compose.onAllNodesWithText("Suchen").fetchSemanticsNodes().size)
    }

    @Test fun renamingPinningAndDeleting() {
        show()
        menu("math", "Umbenennen")
        compose.onNodeWithTag("topic-title").performTextReplacement(" "); settle()
        compose.onNodeWithText("Speichern").assertIsNotEnabled()
        compose.onNodeWithTag("topic-title").performTextReplacement("Mathe 10b"); settle()
        tap(compose.onNodeWithText("Speichern"))
        assertTrue(shows("Mathe 10b")); assertFalse(shows("Matheklausur"))
        menu("trip", "Anpinnen")
        assertTrue(top("row-trip") < top("row-math"))
        menu("trip", "Löschen")
        assertTrue(compose.onAllNodesWithText("„Ausflug zum Müggelsee“ und das Gespräch darin", substring = true).fetchSemanticsNodes().isNotEmpty())
        tap(compose.onNodeWithText("Abbrechen")); assertEquals(1, count("row-trip"))
        menu("trip", "Löschen")
        val gate = CompletableDeferred<Unit>().also { topics.gate = it }
        compose.onNodeWithText("Löschen").performClick(); compose.waitForIdle(); compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithTag("row-trip").assertIsNotEnabled(); assertTrue(shows("Wird gelöscht")); capture("deleting")
        topics.gate = null; gate.complete(Unit); settle()
        assertEquals(0, count("row-trip"))
    }
    private fun top(tag: String) = compose.onNodeWithTag(tag).getUnclippedBoundsInRoot().top.value

    @Test fun movingATalkToATopic() {
        show()
        menu("loose2", "In ein Thema verschieben"); capture("places", compose.onNodeWithTag("places"))
        tap(compose.onAllNodesWithText("Einkauf")[1])
        assertEquals(0, count("row-loose2")); assertEquals(listOf("file loose2 shop"), topics.done)
        menu("loose1", "In ein Thema verschieben"); tap(compose.onNodeWithText("Neues Thema"))
        compose.onNodeWithTag("topic-title").performTextInput("Tokio"); settle(); tap(compose.onNodeWithText("Speichern"))
        assertTrue(shows("Tokio")); assertFalse("nothing is left without a topic", shows("Ohne Thema"))
    }

    @Test fun readingSendsNothingAndGoingOnLeadsToTheChat() {
        show()
        tap(compose.onNodeWithTag("row-math"))
        assertEquals(1, count("reading")); assertTrue(shows("Raum B12."))
        assertEquals(emptyList<String>(), topics.done)
        tap(compose.onNodeWithTag("page-back"))
        assertEquals(0, count("reading")); assertEquals(0, closed)
        tap(compose.onNodeWithTag("row-loose1"))
        assertEquals("a talk without a topic can only be read and moved", 0, count("go-on"))
        tap(compose.onNodeWithTag("page-back")); tap(compose.onNodeWithTag("row-math")); tap(compose.onNodeWithTag("go-on"))
        assertEquals(listOf("go on math"), topics.done); assertEquals(1, chats)
    }

    @Test fun aTopicStandsStillWhileItOpens() {
        show(); compose.mainClock.autoAdvance = false
        compose.onNodeWithTag("row-math").performClick()
        val seen = List(40) {
            compose.mainClock.advanceTimeBy(32)
            compose.onAllNodesWithText("Raum B12.").fetchSemanticsNodes().firstOrNull()?.positionInRoot?.y
        }.dropWhile { it == null }
        assertTrue(seen.size > 30); assertEquals("only sideways", 1, seen.distinct().size)
        compose.mainClock.autoAdvance = true
    }

    @Test fun aLongTopicComesWhileReading() {
        topics = InventedTopics(InventedHistory().apply { long("a", 90); long("b", 60) }).apply { topic("long", "Lange Runde", "a", "b") }
        show(); tap(compose.onNodeWithTag("row-long"))
        assertEquals(40, model.opened!!.chat.lines.size)
        assertTrue("it opens at what was said last", shows("Nachricht 60 von 60"))
        repeat(6) { compose.onNodeWithTag("said").performScrollToIndex(model.opened!!.chat.lines.size); settle() }
        assertEquals("both talks, without asking", 150, model.opened!!.chat.lines.size)
        compose.onNodeWithTag("said").performScrollToIndex(150); settle()
        compose.onNodeWithContentDescription("Das ist alles").assertExists()
    }

    @Test fun theSearchFindsTopicsAndTalks() {
        show(); tap(compose.onNodeWithContentDescription("Suchen"))
        compose.onNodeWithTag("search-field").performTextInput("mu"); settle()
        assertEquals("Müggelsee", 1, count("row-trip")); assertEquals(0, count("row-math"))
        assertFalse("titles are all there is", shows("Wörter unter drei Zeichen werden nur in Titeln gesucht."))
        compose.onNodeWithTag("search-field").performTextReplacement("tokio"); settle()
        tap(compose.onNodeWithTag("row-loose1")); assertEquals(1, count("reading"))
        tap(compose.onNodeWithTag("page-back"))
        assertEquals("the hits are still there", 1, count("row-loose1")); assertEquals("and nothing else", 0, count("row-trip"))
        assertEquals(1, count("search-field")); assertTrue(shows("tokio"))
    }

    @Test fun theListIsWhereItWasAfterReading() {
        topics = InventedTopics(InventedHistory().apply { repeat(40) { long("t$it", 4) } }).apply { repeat(40) { topic("n$it", "Thema $it", "t$it") } }
        show(); compose.onNodeWithTag("topic-list").performScrollToIndex(30); settle()
        val row = "row-${model.all[30].id}"
        fun top() = compose.onNodeWithTag(row).getUnclippedBoundsInRoot().top
        val before = top()
        tap(compose.onNodeWithTag(row)); tap(compose.onNodeWithTag("page-back"))
        assertEquals(before, top())
    }

    /** What a screen reader stops at, from top to bottom. */
    @Test fun aScreenReaderReadsTheHeaderFirstAndEveryRowBeforeItsMenu() {
        show()
        val stops = compose.onAllNodes(SemanticsMatcher("a button") { SemanticsActions.OnClick in it.config }).fetchSemanticsNodes()
            .sortedBy { it.boundsInRoot.top }.mapNotNull { n -> n.config.getOrNull(SemanticsProperties.TestTag) ?: n.config.getOrNull(SemanticsProperties.ContentDescription)?.first() }
        assertEquals(listOf("page-back", "Suchen", "row-shop", "menu-shop", "row-math", "menu-math"), stops.take(6))
        compose.onNodeWithContentDescription("Mehr zu Matheklausur").assertExists()
        compose.onNodeWithContentDescription("Angepinnt", useUnmergedTree = true).assertExists()
    }
}
