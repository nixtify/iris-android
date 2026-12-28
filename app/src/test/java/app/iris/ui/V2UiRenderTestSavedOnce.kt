package app.iris.ui

import android.app.Application
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import app.iris.local.EntryKind
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** A double tap on "Speichern" stores a reminder or a timer once. List entries have a page and a guard of their own. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "de-rDE-w360dp-h800dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V2UiRenderTestSavedOnce {
    @get:Rule val compose = createComposeRule()
    private val stage by lazy { MenuStage(compose, ApplicationProvider.getApplicationContext()) }
    @After fun clear() = stage.clear()

    @Test fun aReminder() = tappedTwice(EntryKind.REMINDER, "Blumen gießen")
    @Test fun aTimer() = tappedTwice(EntryKind.TIMER, "Nudeln")

    private fun tappedTwice(kind: EntryKind, title: String) {
        stage.clear(); stage.show(kind)
        compose.onNodeWithTag("library-add").performClick()
        compose.waitUntil(10_000) { compose.mainClock.advanceTimeBy(50); stage.has("entry-save") }
        stage.settle()
        compose.onNodeWithTag("entry-title").performTextInput(title)
        // both taps land before the store has answered
        compose.onNodeWithTag("entry-save").performTouchInput { down(center); up(); advanceEventTime(90); down(center); up() }
        // not for the page to close: the second tap can come late enough to land on the "+" of the list, which opens a new one
        compose.waitUntil(10_000) { compose.mainClock.advanceTimeBy(50); stage.store.all(kind).isNotEmpty() }
        // a second entry would be written just as fast
        repeat(5) { Thread.sleep(40); compose.mainClock.advanceTimeBy(300); compose.waitForIdle() }
        assertEquals(listOf(title), stage.store.all(kind).map { it.title })
    }
}
