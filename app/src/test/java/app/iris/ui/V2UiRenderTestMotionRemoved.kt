package app.iris.ui

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import app.iris.assistant.Clarifier
import app.iris.local.EntryKind
import app.iris.ui.motion.LocalMotionLevel
import app.iris.ui.motion.MotionLevel
import com.anisync.android.R
import com.anisync.android.data.AppSettings
import com.anisync.android.presentation.components.orion.OrionMessageEntrance
import com.anisync.android.presentation.components.orion.OrionSwipeAction
import com.anisync.android.presentation.components.orion.OrionSwipeRow
import com.anisync.android.presentation.components.orion.orionReveal
import com.anisync.android.presentation.home.ChatBubble
import com.anisync.android.presentation.home.ClarifyCloud
import com.anisync.android.presentation.home.LocalLibraryScreen
import com.anisync.android.presentation.home.MicShortcut
import com.anisync.android.presentation.home.ShortcutMic
import com.anisync.android.presentation.home.Speaker
import com.anisync.android.presentation.util.LocalAppSettings
import com.anisync.android.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Android's "Remove animations" ends every Compose animation on its next frame. Whatever level is in force at that moment (the
 * app reads the setting only when it comes back), everything that changes on the way of an animation has to work all the same.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "de-rDE-w393dp-h850dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V2UiRenderTestMotionRemoved(private val level: MotionLevel) {
    companion object {
        @JvmStatic @ParameterizedRobolectricTestRunner.Parameters(name = "{0}") fun levels() = MotionLevel.entries.toList()
    }

    @get:Rule val compose = createComposeRule(object : MotionDurationScale { override val scaleFactor = 0f })
    private val context get() = ApplicationProvider.getApplicationContext<Application>()

    private fun show(content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit) = compose.setContent {
        val settings = remember { AppSettings(context) }
        CompositionLocalProvider(LocalAppSettings provides settings, LocalMotionLevel provides level) {
            AppTheme(darkTheme = false, dynamicColor = false) { Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) { content() } }
        }
    }

    @Test fun aMessageAndItsTextAreThere() {
        show { OrionMessageEntrance(user = false, animate = true) { ChatBubble(Speaker.IRIS, "Erinnerung gespeichert.", reveal = true) } }
        compose.onNodeWithText("Erinnerung gespeichert.").assertIsDisplayed()
    }

    @Test fun aRowInAListIsThere() {
        show { Text("Milch", Modifier.orionReveal(8)) }
        compose.onNodeWithText("Milch").assertIsDisplayed()
    }

    @Test fun swipingARowAwayRunsItsAction() {
        var runs = 0
        show {
            OrionSwipeRow(RectangleShape, left = OrionSwipeAction(Icons.Outlined.Delete, "Löschen", Color.Red, Color.White, removes = true) { runs++ }) {
                Box(Modifier.fillMaxWidth().height(80.dp).background(Color.Blue).testTag("entry"))
            }
        }
        compose.onNodeWithTag("entry").performTouchInput { down(center); repeat(10) { moveBy(Offset(-15 * density, 0f)) }; up() }
        compose.waitForIdle()
        assertEquals(1, runs)
    }

    @Test fun suggestionsComeAndGo() {
        var offers by mutableStateOf(emptyList<Clarifier.Offer>())
        show { ClarifyCloud(offers, {}, {}, Modifier.align(Alignment.BottomStart)) }
        compose.runOnIdle { offers = listOf(Clarifier.Offer("Timer", "timer_set", "timer")) }
        compose.onNodeWithTag("clarification-cloud").assertIsDisplayed()
        compose.runOnIdle { offers = emptyList() }
        compose.onNodeWithTag("clarification-cloud").assertDoesNotExist()
    }

    @Test fun theShortcutsOpenAndCloseAndCanBeChosen() {
        var choice: MicShortcut? = null
        show { ShortcutMic(false, {}, { choice = it }, Modifier.align(Alignment.BottomEnd).padding(16.dp)) }
        val mic = context.getString(R.string.home_mic)
        compose.onNodeWithContentDescription(mic).performSemanticsAction(SemanticsActions.OnLongClick)
        compose.waitForIdle()
        // The targets still leave and return one after the other: a delay is not an animation and does not end with it.
        compose.mainClock.advanceTimeBy(300)
        compose.onNodeWithTag("shortcut-target-1").assertIsDisplayed().performClick()
        compose.waitForIdle()
        assertEquals(AppSettings(context).micShortcuts.value[1], choice)
        compose.mainClock.advanceTimeBy(300)
        compose.onNodeWithTag("mic-shortcuts-menu").assertDoesNotExist()
    }

    @Test fun theEditorOpensInThePageAndTheTabsSwitch() {
        show { LocalLibraryScreen(EntryKind.REMINDER, {}) }
        compose.onNodeWithTag("library-tab-TIMER").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("library-tab-REMINDER").performClick()
        compose.onNodeWithTag("library-add").performClick()
        compose.onNodeWithTag("entry-title").assertIsDisplayed()
    }
}
