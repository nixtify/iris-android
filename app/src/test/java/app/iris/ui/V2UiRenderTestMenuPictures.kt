package app.iris.ui

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import app.iris.local.EntryKind
import app.iris.local.Phone
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Pictures of the four menu pages, drawn on Android's host runtime, not on a phone. Everything in them is invented. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "de-rDE-w393dp-h850dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V2UiRenderTestMenuPictures {
    @get:Rule val compose = createComposeRule()
    private val stage by lazy { MenuStage(compose, ApplicationProvider.getApplicationContext<Application>()) }
    @After fun clear() = stage.clear()

    private fun capture(name: String) {
        val dir = File(System.getProperty("iris.screenshotDir")!!); dir.mkdirs()
        File(dir, "menu-$name.png").outputStream().use { compose.onNodeWithTag("library-window").captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** What the header looks like on its way, under a finger. */
    private fun between(name: String) {
        val page = compose.onNodeWithTag("library-window")
        page.performTouchInput { down(center); moveBy(Offset(0f, -viewConfiguration.touchSlop)) }
        repeat(3) { page.performTouchInput { moveBy(Offset(0f, -16.dp.toPx())) }; compose.waitForIdle(); capture("$name-between-${it + 1}") }
        page.performTouchInput { up() }
        stage.settle()
    }

    /** Every page open and closed. */
    private fun allPages(name: String) = EntryKind.entries.forEach { page ->
        stage.change { kind = page }
        val of = "$name-${page.name.lowercase()}"
        capture("$of-1-open")
        stage.drag(-300f)
        capture("$of-2-bar")
    }

    @Test fun light() { stage.fill(); stage.show(); between("light"); stage.drag(200f); allPages("light") }
    @Test fun dark() { stage.dark = true; stage.fill(); stage.show(); allPages("dark") }
    @Test fun emptyLight() { stage.show(); allPages("empty") }
    @Test fun emptyDark() { stage.dark = true; stage.show(); allPages("empty-dark") }
    @Test @Config(qualifiers = "de-rDE-w320dp-h640dp-xhdpi") fun narrowWithLargeText() { stage.fontScale = 1.6f; stage.fill(); stage.show(); between("large"); stage.drag(200f); allPages("large") }

    /** A quick timer that has just started, one that could not, and the message over the editor. */
    private fun quickTimer(name: String) {
        stage.show(EntryKind.TIMER)
        compose.onNodeWithTag("quick-timer-5").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Rückgängig").fetchSemanticsNodes().isNotEmpty() }
        stage.settle(); capture("$name-started")
        Phone.allowNotifications(ApplicationProvider.getApplicationContext(), false)
        compose.onNodeWithTag("quick-timer-10").performScrollTo().performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("nicht gestellt", substring = true).fetchSemanticsNodes().isNotEmpty() }
        stage.settle(); capture("$name-not-set")
        compose.onNodeWithTag("library-add").performClick(); stage.settle(); capture("$name-editor")
    }
    @Test fun quickTimerLight() = quickTimer("quick-light")
    @Test fun quickTimerDark() { stage.dark = true; quickTimer("quick-dark") }
    @Test @Config(qualifiers = "de-rDE-w320dp-h640dp-xhdpi") fun quickTimerLarge() { stage.fontScale = 1.6f; quickTimer("quick-large") }
}
