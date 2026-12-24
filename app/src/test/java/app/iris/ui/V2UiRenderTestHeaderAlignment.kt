package app.iris.ui

import android.app.Application
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import app.iris.ui.TodayStage.Companion.day
import com.anisync.android.data.AppSettings
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** What the header of the chat says stands on the same line as its buttons, open and as the bar, also with large text. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "de-rDE-w393dp-h850dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V2UiRenderTestHeaderAlignment {
    @get:Rule val compose = createComposeRule()
    private val stage by lazy { TodayStage(compose, AppSettings(ApplicationProvider.getApplicationContext<Application>())) }

    private fun centre(tag: String) = compose.onNodeWithTag(tag, useUnmergedTree = true).getUnclippedBoundsInRoot().run { (top + bottom).value / 2 }

    private fun check() {
        stage.talk(1); stage.glance = day()
        stage.show()
        assertEquals("the name", centre("settings"), centre("today-name"), .5f)
        compose.onNodeWithTag("today-toggle").performClick(); stage.settle()
        assertEquals("the line", centre("settings"), centre("today-line"), .5f)
    }

    @Test fun nameAndLineStandOnTheRowOfTheButtons() = check()
    @Test fun withLargeText() { stage.fontScale = 1.6f; check() }
}
