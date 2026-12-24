package app.iris.ui

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.test.core.app.ApplicationProvider
import app.iris.skills.FavoritesService
import com.anisync.android.data.AppSettings
import com.anisync.android.presentation.settings.favorites.FavoritesScreen
import com.anisync.android.presentation.settings.favorites.FavoritesViewModel
import com.anisync.android.presentation.util.LocalAppSettings
import com.anisync.android.ui.theme.AppTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.stypox.dicio.iris.shortcuts.UserAction
import org.stypox.dicio.iris.shortcuts.UserActionType

/** The favorites page: what a swipe takes away. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "de-rDE-w393dp-h1200dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V2UiRenderTestFavorites {
    @get:Rule val compose = createComposeRule()
    private val context get() = ApplicationProvider.getApplicationContext<Application>()
    private val favorites get() = FavoritesService(context)

    @After fun tearDown() = favorites.all().forEach { favorites.remove(it.id) }

    private fun settle() { compose.waitForIdle(); compose.mainClock.advanceTimeBy(4000); compose.waitForIdle() }

    private fun openSix() {
        (1..6).forEach { favorites.save(UserAction("id$it", "Seite $it", listOf("seite $it"), UserActionType.OPEN_URL, "https://example.org/$it", confirm = false)) }
        val model = FavoritesViewModel(context)
        compose.setContent {
            val settings = remember { AppSettings(context) }
            CompositionLocalProvider(LocalAppSettings provides settings) { AppTheme(darkTheme = false, dynamicColor = false) { FavoritesScreen(onBackClick = {}, viewModel = model) } }
        }
        settle()
    }

    @Test fun nothingIsDeletedBeforeTheFingerIsOff() {
        openSix()
        val row = compose.onNodeWithText("Seite 3")
        val y = row.fetchSemanticsNode().boundsInRoot.center.y
        fun drag(x: Float) { compose.onRoot().performTouchInput { advanceEventTime(120); moveTo(Offset(x, y)) }; compose.waitForIdle() }
        compose.onRoot().performTouchInput { down(Offset(640f, y)) }
        listOf(500f, 300f, 100f).forEach(::drag)
        assertEquals("held out", 6, favorites.all().size)
        listOf(300f, 500f, 640f).forEach(::drag)
        compose.onRoot().performTouchInput { advanceEventTime(300); up() }; settle()
        assertEquals("pulled back", 6, favorites.all().size)
        compose.onRoot().performTouchInput { down(Offset(640f, y)) }
        listOf(500f, 300f, 100f).forEach(::drag)
        compose.onRoot().performTouchInput { advanceEventTime(300); up() }; settle()
        assertEquals("let go", listOf("Seite 1", "Seite 2", "Seite 4", "Seite 5", "Seite 6"), favorites.all().map { it.name })
    }

    @Test fun oneSwipeDeletesOneFavorite() {
        openSix()
        compose.onNodeWithText("Seite 3").performTouchInput { swipeLeft() }; settle()
        assertEquals(listOf("Seite 1", "Seite 2", "Seite 4", "Seite 5", "Seite 6"), favorites.all().map { it.name })
        compose.onNodeWithText("Seite 5").performTouchInput { swipeLeft() }; settle()
        assertEquals(listOf("Seite 1", "Seite 2", "Seite 4", "Seite 6"), favorites.all().map { it.name })
    }

    @Test fun whatWasDeletedComesBackToItsPlace() {
        openSix()
        val all = favorites.all()
        fun soon() { compose.waitForIdle(); compose.mainClock.advanceTimeBy(1200); compose.waitForIdle() }
        fun undo() { compose.onNodeWithText("Rückgängig").assertIsDisplayed().performClick(); settle() }
        for (name in listOf("Seite 1", "Seite 3", "Seite 6")) {
            compose.onNodeWithText(name).performTouchInput { swipeLeft() }; soon()
            assertEquals(all.filter { it.name != name }, favorites.all())
            undo()
            assertEquals("swiped", all, favorites.all())
            compose.onNodeWithText(name).assertIsDisplayed()
            compose.onNodeWithContentDescription("„$name“ löschen").performClick(); soon()
            assertEquals(all.filter { it.name != name }, favorites.all())
            undo()
            assertEquals("with the button", all, favorites.all())
        }
    }
}
