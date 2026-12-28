package app.iris.ui

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Notes
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import app.iris.local.EntryKind
import app.iris.ui.header.PageHeader
import app.iris.ui.header.PageTitle
import com.anisync.android.presentation.components.orion.OrionAccent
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

/** How much of a menu page its header and tabs take before the first entry. There is no status bar here and no notice above the entries. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "de-rDE-w393dp-h850dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V2UiRenderTestMenuHeights {
    @get:Rule val compose = createComposeRule()
    private val stage by lazy { MenuStage(compose, ApplicationProvider.getApplicationContext<Application>()) }
    @After fun clear() = stage.clear()

    private fun EntryKind.first() = when (this) {
        EntryKind.REMINDER -> "reminder-next"
        EntryKind.TIMER -> "timer-TIMER-0"
        EntryKind.LIST_ITEM -> "list-${stage.listId("Einkauf")}"
        EntryKind.NOTE -> "entry-${stage.notes.shelf.folder(null)!!.notes.first().id}"
    }

    private fun check() {
        stage.fill()
        stage.show()
        EntryKind.entries.forEach { page ->
            stage.change { kind = page }
            val open = stage.top(page.first())
            // The quick timers stand above the first timer.
            assertTrue("$page starts at $open dp", open <= if (page == EntryKind.TIMER) 248f else 192f)
            compose.onNodeWithTag("library-tabs").assertHeightIsEqualTo(48.dp)
            val name = mutableListOf<TextLayoutResult>()
            compose.onNodeWithTag("page-title").performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(name) }
            assertFalse("The name of $page is cut off", name.single().hasVisualOverflow)
            stage.drag(-400f)
            // Entries disappear under the tabs; everything below them belongs to the list.
            assertEquals("$page closed", 112f, stage.bottom("library-tabs"), .5f)
        }
    }

    @Test fun onAnOrdinaryPhone() = check()
    @Test @Config(qualifiers = "de-rDE-w320dp-h640dp-xhdpi") fun onASmallPhoneWithLargeText() { stage.fontScale = 1.6f; check() }

    /** The status bar comes on top, and what can be tapped starts below it, open and closed. */
    @Test fun theStatusBarStaysFree() {
        var collapsed by mutableFloatStateOf(0f)
        compose.setContent {
            Box(Modifier.width(393.dp).height(if (collapsed == 0f) 168.dp else 104.dp)) {
                PageHeader(PageTitle("Notizen", "3 Einträge", Icons.AutoMirrored.Outlined.Notes, OrionAccent.Purple, MaterialShapes.Flower), collapsed, 40.dp, {})
            }
        }
        assertEquals("40 dp drawn in a 48 dp touch area", 48f, stage.top("page-back"), .5f)
        assertTrue(stage.top("page-title") > 92f && stage.bottom("page-summary") < 168f)
        compose.runOnIdle { collapsed = 1f }
        assertEquals("40 dp drawn in a 48 dp touch area", 48f, stage.top("page-back"), .5f)
        assertTrue(stage.top("page-title") >= 40f && stage.bottom("page-title") < 104f)
    }
}
