package app.iris.ui

import android.app.Application
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import app.iris.capabilities.WorkStage
import app.iris.capabilities.WorkStage.Companion.OPEN
import app.iris.capabilities.WorkStage.Companion.TIMER
import app.iris.local.EntryKind
import com.anisync.android.data.AppSettings
import com.anisync.android.overlay.OverlayScreen
import com.anisync.android.presentation.components.alert.ProvideToastManager
import com.anisync.android.presentation.components.alert.ToastManager
import com.anisync.android.presentation.home.HomeScreen
import com.anisync.android.presentation.util.LocalAppSettings
import com.anisync.android.ui.theme.AppTheme
import java.io.File
import java.util.concurrent.TimeUnit
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

/** Speaking into the work and stopping it, on the real start screen and in the assistant window, with the whole app behind it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "de-rDE-w393dp-h780dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V2UiRenderTestStop {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val stage = WorkStage()
    private var dark by mutableStateOf(false)
    private val request = "Öffne die Galerie und stell einen Timer auf fünf Minuten"

    @After fun tearDown() { if (shown) stage.close() }
    private var shown = false

    private fun show(overlay: Boolean = false) {
        stage.open("app.open"); shown = true
        val settings = AppSettings(stage.context); val toasts = ToastManager(stage.context)
        compose.setContent {
            CompositionLocalProvider(LocalAppSettings provides settings) {
                AppTheme(darkTheme = dark, dynamicColor = false) {
                    ProvideToastManager(toasts) { Surface { Box(Modifier.fillMaxSize()) { if (overlay) OverlayScreen(false, 1L, {}, stage.chat) else HomeScreen({}, {}, {}, {}, viewModel = stage.chat, today = TodayStage.day()) } } }
                }
            }
        }
        settle()
    }
    private fun settle() { compose.waitForIdle(); compose.mainClock.advanceTimeBy(2_000); compose.waitForIdle() }
    private fun picture(name: String) {
        val file = File(System.getProperty("iris.screenshotDir")!!, "$name.png").apply { parentFile!!.mkdirs() }
        file.outputStream().use { compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    private fun button(name: String) = compose.onNodeWithContentDescription(name)
    private fun none(name: String) = assertEquals("$name: ${stage.said()} stoppable=${stage.chat.stoppable} asked=${stage.model.asked.size}", 0, compose.onAllNodesWithContentDescription(name).fetchSemanticsNodes().size)
    private fun type(text: String) { compose.onNode(hasSetTextAction()).performTextInput(text); settle() }
    private fun places(): Rect = button("Iris stoppen").fetchSemanticsNode().boundsInRoot
    /** Iris opens the gallery, which takes its time, and wants to set a timer after that. */
    private fun works() {
        stage.model.calls(OPEN, TIMER)
        stage.starts(request, "app.open"); stage.until("it can be stopped") { stage.chat.stoppable }; settle()
    }

    @Test fun theSendButtonIsTheStopButtonWhileNothingIsTyped() {
        show(); none("Iris stoppen"); none("Senden")
        works()
        button("Iris stoppen").assertIsDisplayed().assertHasClickAction()
        val stop = places()
        for (mode in listOf(false, true)) { compose.runOnUiThread { dark = mode }; settle(); picture("stop-button-${if (mode) "dark" else "light"}") }
        type("Nein,")
        none("Iris stoppen")
        val send = button("Senden").fetchSemanticsNode().boundsInRoot
        assertEquals("the same place and size", stop.center to stop.size, send.center to send.size)
        type(" lieber zehn Minuten")
        picture("stop-typed")
        button("Senden").performClick(); settle()
        button("Iris stoppen").assertIsDisplayed()
        assertEquals(listOf(request, "Nein, lieber zehn Minuten", "…"), stage.said())
        picture("stop-interjection")
        stage.model.calls("timer_set" to JSONObject().put("seconds", 600)); stage.model.says("Die Galerie ist offen, der Timer läuft zehn Minuten.")
        stage.hold.countDown(); stage.quiet(); settle()
        none("Iris stoppen")
        assertEquals("one timer, and the right one", listOf(600_000L), stage.store.all(EntryKind.TIMER).map { it.durationMs })
        picture("stop-interjection-done")
    }

    @Test fun theNoticeNamesWhatIsDone() {
        show(); works()
        button("Iris stoppen").performClick(); settle()
        assertTrue("the ring stays until the action is done", stage.chat.lines.last().working)
        stage.model.isUnreachable()
        stage.hold.countDown(); stage.quiet(); settle()
        compose.onNodeWithText("App geöffnet").assertIsDisplayed()
        none("Iris stoppen")
        for (mode in listOf(false, true)) { compose.runOnUiThread { dark = mode }; settle(); picture("stopped-${if (mode) "dark" else "light"}") }
        assertEquals(0 to 0, stage.timers())
    }

    @Test @Config(qualifiers = "de-rDE-w320dp-h700dp-xhdpi", fontScale = 1.6f)
    fun onASmallScreenWithLargeType() {
        show(); works()
        button("Iris stoppen").assertIsDisplayed()
        button("Iris stoppen").performClick(); stage.model.isUnreachable()
        stage.hold.countDown(); stage.quiet(); settle()
        compose.onNodeWithText("App geöffnet").assertIsDisplayed()
        picture("stopped-small")
    }

    @Test fun inTheAssistantWindow() {
        show(overlay = true); works()
        button("Iris stoppen").assertIsDisplayed(); picture("stop-overlay")
        button("Iris stoppen").performClick(); stage.model.says("Die Galerie ist offen, der Timer läuft noch nicht.")
        stage.hold.countDown(); stage.quiet(); settle()
        none("Iris stoppen"); picture("stopped-overlay")
    }

    /** Both cases frame by frame, for a film of them: iris.only=film writes the frames. */
    @Test fun asAFilm() {
        if (System.getProperty("iris.only") != "film") return
        show(); compose.mainClock.autoAdvance = false
        var frame = 0
        fun roll(frames: Int) = repeat(frames) {
            ShadowLooper.idleMainLooper(50, TimeUnit.MILLISECONDS); compose.mainClock.advanceTimeBy(50); Thread.sleep(4)
            picture("film/stop-%04d".format(frame++))
        }
        fun types(text: String) { for (i in 3..text.length step 3) { stage.chat.draft = text.take(i); roll(1) }; stage.chat.draft = text; roll(8) }
        fun tap(name: String) { compose.runOnUiThread { button(name).fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsActions.OnClick].action!!() } }
        stage.model.calls(OPEN, TIMER)
        types(request); tap("Senden"); roll(45)
        types("Nein, lieber zehn Minuten"); tap("Senden"); roll(30)
        stage.model.calls("timer_set" to JSONObject().put("seconds", 600)); stage.model.says("Die Galerie ist offen, der Timer läuft zehn Minuten.")
        stage.hold.countDown(); roll(70)
        stage.hold = java.util.concurrent.CountDownLatch(1)
        stage.model.calls(OPEN, TIMER)
        types(request); tap("Senden"); roll(45)
        tap("Iris stoppen"); roll(25)
        stage.model.isUnreachable(); stage.hold.countDown(); roll(60)
    }
}
