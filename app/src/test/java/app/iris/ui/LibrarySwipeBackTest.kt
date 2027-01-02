package app.iris.ui

import android.app.Application
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.test.core.app.ApplicationProvider
import app.iris.local.EntryKind
import org.junit.After
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** A row that was swiped away is on the screen again when its entry is still there. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "de-rDE-w393dp-h850dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LibrarySwipeBackTest {
    @get:Rule val compose = createComposeRule()
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val stage by lazy { MenuStage(compose, context) }
    /** Through the store's own handle: it keeps the file of the first test that opened it. */
    private fun sql(what: String) = (app.iris.local.LocalStore::class.java.getDeclaredField("db").apply { isAccessible = true }.get(stage.store) as android.database.sqlite.SQLiteOpenHelper).writableDatabase.execSQL(what)

    @After fun tearDown() = stage.clear()

    private fun swipe() {
        stage.fill(EntryKind.REMINDER, each = 3); stage.show(EntryKind.REMINDER)
        assertTrue(stage.has("entry-REMINDER-1"))
    }

    @Test fun whenTheStoreRefuses() {
        swipe()
        sql("CREATE TRIGGER keep BEFORE DELETE ON entries BEGIN SELECT RAISE(ABORT, 'no'); END")
        compose.onNodeWithTag("entry-REMINDER-1").performTouchInput { swipeLeft() }
        compose.waitUntil(20_000) { compose.onAllNodesWithText("nicht", substring = true).fetchSemanticsNodes().isNotEmpty() }
        stage.settle()
        sql("DROP TRIGGER keep")
        assertNotNull(stage.store.get("REMINDER-1"))
        assertTrue("still in the list, so on the screen", stage.has("entry-REMINDER-1"))
    }

    @Test fun whenItIsTakenBack() {
        swipe()
        compose.onNodeWithTag("entry-REMINDER-1").performTouchInput { swipeLeft() }
        compose.waitUntil(20_000) { compose.onAllNodesWithText("Rückgängig").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Rückgängig").performClick()
        compose.waitUntil(20_000) { stage.store.get("REMINDER-1") != null }
        stage.settle()
        assertTrue(stage.has("entry-REMINDER-1"))
    }
}
