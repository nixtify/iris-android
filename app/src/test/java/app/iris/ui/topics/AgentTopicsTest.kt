package app.iris.ui.topics

import android.app.Application
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import app.iris.history.GoesOn
import app.iris.history.InventedHistory
import app.iris.history.InventedTopics
import app.iris.history.NoTopics
import app.iris.history.Topics
import app.iris.ui.ChatStage
import app.iris.ui.TodayStage
import com.anisync.android.data.AppSettings
import com.anisync.android.presentation.components.alert.ProvideToastManager
import com.anisync.android.presentation.components.alert.ToastManager
import com.anisync.android.presentation.home.HomeScreen
import com.anisync.android.presentation.util.LocalAppSettings
import com.anisync.android.ui.theme.AppTheme
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The way from the start screen to the topics, and what the chat says about the one that goes on. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "de-rDE-w393dp-h780dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AgentTopicsTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private lateinit var stage: ChatStage
    private var opened = 0
    private var dark by mutableStateOf(false)
    private var fontScale by mutableFloatStateOf(1f)

    @After fun tearDown() = stage.close()

    private fun show(topics: Topics) {
        stage = if (topics is InventedTopics) ChatStage(topics.history, topics).also { it.open() } else ChatStage(topics = topics).also { it.open() }
        compose.runOnUiThread { stage.chat.start.watch(compose.activity.lifecycle) }
        val settings = AppSettings(stage.context)
        val toasts = ToastManager(stage.context)
        compose.setContent {
            CompositionLocalProvider(LocalAppSettings provides settings, LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                AppTheme(darkTheme = dark, dynamicColor = false) {
                    ProvideToastManager(toasts) { Surface { Box(Modifier.fillMaxSize()) { HomeScreen({}, {}, {}, {}, viewModel = stage.chat, onOpenTopics = { opened++ }, today = TodayStage.day()) } } }
                }
            }
        }
        settle()
    }
    private fun settle() { compose.waitForIdle(); compose.mainClock.advanceTimeBy(2_000); compose.waitForIdle() }
    private fun shows(text: String) = compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
    private fun capture(name: String) {
        val file = File(System.getProperty("iris.screenshotDir")!!, "topics-chat-$name.png").apply { parentFile!!.mkdirs() }
        file.outputStream().use { compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun goingOnFromADividerIsSaidAndTakenBack() {
        val topics = InventedTopics.some()
        show(topics)
        capture("start")
        compose.onNodeWithContentDescription("Themen").performClick(); assertEquals(1, opened)
        compose.runOnUiThread { stage.chat.earlier.load() }; settle()
        compose.runOnUiThread { stage.chat.earlier.load() }; settle()
        // the talk without a topic has nothing to go on with, the one above it has
        compose.onAllNodesWithTag("talk").onFirst().performClick(); settle()
        if (!shows("Hier weitermachen")) { compose.onAllNodesWithTag("talk")[1].performClick(); settle() }
        compose.onNodeWithText("Hier weitermachen").performClick(); settle()
        assertEquals(listOf("go on math"), topics.done)
        assertTrue(shows("Weiter bei: Matheklausur"))
        capture("goes-on")
        stage.model.says("Am Donnerstag."); stage.say("Wann war die noch mal?"); settle()
        assertTrue("it can be taken back later too", shows("Rückgängig"))
        compose.onNodeWithText("Rückgängig").performClick(); settle()
        assertFalse(shows("Weiter bei: Matheklausur"))
        assertEquals(listOf("go on math", "take back"), topics.done)
    }

    @Test @Config(qualifiers = "de-rDE-w320dp-h640dp-xhdpi") fun narrowWithLargeText() {
        fontScale = 1.6f
        val topics = InventedTopics.some()
        show(topics)
        compose.runOnUiThread { stage.chat.goOnWith("trip") }; settle()
        capture("large"); compose.runOnUiThread { dark = true }; settle(); capture("large-dark")
        repeat(2) { compose.runOnUiThread { stage.chat.earlier.load() }; settle() }
        compose.runOnUiThread { stage.chat.goOnWith("math") }; settle()
        capture("large-bar")
    }

    /** One long talk of a topic, brought back, and the reader at its divider. */
    private fun readerAtTheTop(): InventedTopics {
        val topics = InventedTopics(InventedHistory().apply { long("a", 36) }).apply { topic("long", "Lange Runde", "a") }
        show(topics)
        compose.runOnUiThread { stage.chat.earlier.load() }; settle()
        fun divider() = compose.onAllNodesWithTag("talk").fetchSemanticsNodes().firstOrNull()?.boundsInRoot?.top ?: 0f
        var pulls = 0
        while (divider() < 200f && pulls++ < 40) {
            compose.onNode(hasScrollToIndexAction()).performTouchInput { down(Offset(centerX, height * .4f)); repeat(10) { moveBy(Offset(0f, 40f)) }; advanceEventTime(300); up() }
            settle()
        }
        assertTrue("the divider is on screen", divider() >= 200f)
        return topics
    }

    @Test fun whoReadsAtTheTopSeesThatTheTopicGoesOn() {
        val topics = readerAtTheTop()
        repeat(2) {
            compose.onAllNodesWithTag("talk").onFirst().performClick(); settle()
            compose.onNodeWithText("Hier weitermachen").performClick(); settle()
            compose.onNodeWithText("Weiter bei: Lange Runde").assertIsDisplayed()
            compose.onNode(hasScrollToIndexAction()).performScrollToIndex(36); settle()
        }
        assertEquals("it goes on already", listOf("go on long"), topics.done)
    }

    @Test fun whoReadsStaysThereWhenIrisTakesATopicUp() {
        val topics = readerAtTheTop()
        topics.goesOn.value = GoesOn("x", "long", "Lange Runde"); settle()
        assertEquals(1, stage.chat.lines.size)
        compose.onAllNodesWithTag("talk").onFirst().assertIsDisplayed()
    }

    @Test fun goingOnFromThePageOfTheTopicsLeadsToTheNoticeToo() {
        val topics = readerAtTheTop()
        runBlocking { topics.goOn("long") }; settle()
        compose.onNodeWithText("Weiter bei: Lange Runde").assertIsDisplayed()
    }

    @Test fun whatWasDeletedIsNotInTheChatAnyMore() {
        val topics = InventedTopics(InventedHistory().apply { long("a", 36) }).apply { topic("long", "Lange Runde", "a") }
        show(topics)
        compose.runOnUiThread { stage.chat.earlier.load() }; settle()
        assertTrue(shows("Nachricht 36 von 36"))
        runBlocking { topics.delete("long") }; topics.changes.tryEmit(Unit); settle()
        assertFalse(shows("Nachricht 36 von 36"))
    }

    @Test fun withoutTopicsNothingLeadsToThem() {
        show(NoTopics)
        assertEquals(0, compose.onAllNodesWithContentDescription("Themen").fetchSemanticsNodes().size)
    }
}
