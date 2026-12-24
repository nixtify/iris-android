package app.iris.ui

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import com.anisync.android.data.AppSettings
import com.anisync.android.presentation.settings.memory.MemoryScreen
import com.anisync.android.presentation.settings.memory.MemoryViewModel
import com.anisync.android.presentation.util.LocalAppSettings
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.stypox.dicio.iris.memory.MemoryDoc
import org.stypox.dicio.iris.memory.MemoryStore

/** The memory page as a person sees it, rendered for review. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "de-rDE-w393dp-h1200dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V2UiRenderTestMemory {
    @get:Rule val compose = createComposeRule()
    private val context get() = ApplicationProvider.getApplicationContext<Application>()

    @Before fun begin() { MemoryStore.clear(context); MemoryStore.setUseMemory(context, true) }
    @After fun tearDown() = MemoryStore.clear(context)

    private fun open(fontScale: Float = 1f, dark: Boolean = false) {
        val model = MemoryViewModel(context)
        compose.setContent {
            val settings = remember { AppSettings(context) }
            val density = LocalDensity.current
            CompositionLocalProvider(LocalAppSettings provides settings, LocalDensity provides Density(density.density, fontScale)) {
                com.anisync.android.ui.theme.AppTheme(darkTheme = dark, dynamicColor = false) { MemoryScreen(onBackClick = {}, viewModel = model) }
            }
        }
        settle()
    }

    private fun settle() { compose.waitForIdle(); compose.mainClock.advanceTimeBy(4000); compose.waitForIdle() }

    /** The dialog is a window of its own, so it is the picture when it is open. */
    private fun picture(name: String, tag: String? = null) {
        val dir = File(System.getProperty("iris.screenshotDir")); dir.mkdirs()
        val node = if (tag == null) compose.onRoot() else compose.onNodeWithTag(tag)
        File(dir, "$name.png").outputStream().use { node.captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun fill() = MemoryStore.write(context, (1..MemoryDoc.MAX_BULLETS).joinToString("\n") { "fact_$it: Fakt $it" })
    private fun entries() = MemoryDoc.bullets(MemoryStore.read(context))
    private fun openDialog() { compose.onNodeWithText("Hinzufügen").performScrollTo().performClick(); settle() }
    private fun confirm() { compose.onNode(hasText("Hinzufügen") and hasClickAction() and hasAnyAncestor(hasTestTag("iris-dialog"))).performClick(); settle() }
    private val full = "Mehr als 40 Einträge passen nicht ins Gedächtnis."

    @Test fun aFullMemorySaysSoAndTheTextWaitsUntilThereIsRoom() {
        fill(); open(); openDialog()
        compose.onNode(hasSetTextAction()).performTextInput("Trinkt gerne Tee"); confirm()
        compose.onNodeWithText(full, substring = true).assertExists()
        compose.onNode(hasSetTextAction()).assertTextContains("Trinkt gerne Tee")
        assertEquals("nothing is pushed out", List(40) { "fact_${it + 1}: Fakt ${it + 1}" }, entries())
        picture("memory-full", "iris-dialog")
        compose.onNodeWithText("Abbrechen").performClick(); settle()
        compose.onNodeWithText("fact_3: Fakt 3").performScrollTo().performTouchInput { swipeLeft() }; settle()
        assertEquals("one swipe deletes one entry", List(40) { it + 1 }.minus(3).map { "fact_$it: Fakt $it" }, entries())
        openDialog()
        compose.onNodeWithText(full, substring = true).assertDoesNotExist()
        compose.onNode(hasSetTextAction()).assertTextContains("Trinkt gerne Tee")
        confirm()
        assertEquals("fact_3: Trinkt gerne Tee", entries().last())
        compose.onNodeWithTag("iris-dialog").assertDoesNotExist()
    }

    @Test fun aButtonDeletesWithoutSwiping() {
        fill(); open()
        compose.onNodeWithContentDescription("„fact_3: Fakt 3“ löschen").performScrollTo().performClick(); settle()
        assertEquals(List(40) { it + 1 }.minus(3).map { "fact_$it: Fakt $it" }, entries())
    }

    @Test @Config(qualifiers = "de-rDE-w320dp-h640dp-xhdpi") fun theReasonFitsOnASmallScreenWithLargeText() {
        fill(); open(fontScale = 1.6f, dark = true); openDialog()
        compose.onNode(hasSetTextAction()).performTextInput("Trinkt gerne Tee"); confirm()
        compose.onNodeWithText(full, substring = true).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Abbrechen").assertIsDisplayed()
        picture("memory-full-small", "iris-dialog")
    }

    @Test fun whatIrisRemembers() {
        MemoryStore.add(context, "Lieblingsfarbe ist Petrol")
        open()
        compose.onNodeWithText("Etwas Neues merkt sie sich nur mit einem Modell, das Werkzeuge benutzen kann. Hat sie im Gespräch schon etwas nachgesehen oder hat das Handy geantwortet, fragt sie dich vorher.", substring = true).assertExists()
        picture("memory")
    }
}
