package app.iris.ui.earlier

import android.app.Application
import android.graphics.Bitmap
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.lifecycle.Lifecycle
import app.iris.history.ChatHistory
import app.iris.history.InventedHistory
import app.iris.history.NoHistory
import app.iris.ui.ChatStage
import app.iris.ui.TodayStage
import app.iris.ui.preview.PanelPhase
import com.anisync.android.data.AppSettings
import com.anisync.android.presentation.components.alert.ProvideToastManager
import com.anisync.android.presentation.components.alert.ToastManager
import com.anisync.android.presentation.home.HomeScreen
import com.anisync.android.presentation.util.LocalAppSettings
import com.anisync.android.ui.theme.AppTheme
import java.io.File
import java.time.Duration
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
import org.robolectric.shadows.ShadowSystemClock

/** The start screen of the app out of sight and back, with an invented history behind it and with none, as it is delivered now. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "de-rDE-w393dp-h780dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AgentEmptyStartTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private lateinit var stage: ChatStage

    @After fun tearDown() = stage.close()

    private fun show(history: ChatHistory) {
        stage = ChatStage(history).also { it.open() }
        // androidx starts the lifecycle of the process with the app's own provider, which a test does not have
        compose.runOnUiThread { stage.chat.start.watch(compose.activity.lifecycle) }
        val settings = AppSettings(stage.context)
        val toasts = ToastManager(stage.context)
        compose.setContent {
            CompositionLocalProvider(LocalAppSettings provides settings) {
                AppTheme(darkTheme = false, dynamicColor = false) {
                    ProvideToastManager(toasts) { Surface { Box(Modifier.fillMaxSize()) { HomeScreen({}, {}, {}, {}, viewModel = stage.chat, today = TodayStage.day()) } } }
                }
            }
        }
        settle()
    }
    private fun settle() { compose.waitForIdle(); compose.mainClock.advanceTimeBy(2_000); compose.waitForIdle() }
    private fun away(time: Duration) {
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        ShadowSystemClock.advanceBy(time)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        settle()
    }
    private fun shows(text: String) = compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
    private fun count(tag: String) = compose.onAllNodesWithTag(tag).fetchSemanticsNodes().size
    private fun capture(name: String) {
        val file = File(System.getProperty("iris.screenshotDir")!!, "earlier-screen-$name.png").apply { parentFile!!.mkdirs() }
        file.outputStream().use { compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun afterThePauseTheChatIsEmptyAndTheOpenQuestionWaitsInOneRow() {
        show(InventedHistory.ofThree())
        assertEquals("the way back is there from the start", 1, count("earlier"))
        stage.model.says("Es ist kurz nach zwei."); stage.say("Wie spät ist es?")
        stage.asksToDelete(); settle()
        val open = compose.onNodeWithTag("preview-panel").getUnclippedBoundsInRoot().run { bottom - top }
        compose.runOnUiThread { stage.chat.draft = "Noch nicht abgeschickt" }

        away(Duration.ofMinutes(29))
        assertTrue("within the pause everything is still there", shows("Es ist kurz nach zwei."))

        away(Duration.ofMinutes(31))
        assertFalse(shows("Es ist kurz nach zwei."))
        assertTrue(stage.chat.lines.isEmpty())
        assertEquals("Noch nicht abgeschickt", stage.chat.draft)
        assertEquals("the question is not forgotten", PanelPhase.ASKED, stage.phase)
        val strip = compose.onNodeWithTag("preview-panel").getUnclippedBoundsInRoot().run { bottom - top }
        assertTrue("one row: $strip of $open", strip < open / 2)
        capture("question")

        // a tap opens it, with the talk it came from
        compose.onNodeWithTag("preview-panel").performClick(); settle()
        assertEquals(open.value, compose.onNodeWithTag("preview-panel").getUnclippedBoundsInRoot().run { bottom - top }.value, 1f)
        assertEquals(4, stage.chat.earlier.lines.size)
        assertEquals("the tap confirmed nothing", PanelPhase.ASKED, stage.phase)
        assertTrue(ChatStage.NOTE in stage.reminders())
        capture("question-open")
    }

    @Test fun withoutAHistoryEverythingIsAsBefore() {
        show(NoHistory)
        assertEquals(0, count("earlier"))
        stage.model.says("Es ist kurz nach zwei."); stage.say("Wie spät ist es?"); settle()
        away(Duration.ofHours(5))
        compose.onNodeWithText("Es ist kurz nach zwei.").assertExists()
        assertEquals(0, count("earlier"))
        assertTrue(SystemClock.elapsedRealtime() > Duration.ofHours(5).toMillis())
    }
}
