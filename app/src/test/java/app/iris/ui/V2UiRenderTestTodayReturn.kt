package app.iris.ui

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.iris.skills.Glance
import app.iris.ui.today.Today
import app.iris.ui.today.rememberToday
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.stypox.dicio.iris.overview.OverviewEvent

/** The day after a while in the background: a phone that sleeps ends no waiting, and the day read again is the same as before. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class V2UiRenderTestTodayReturn {
    @get:Rule val compose = createComposeRule()

    private class Screen : LifecycleOwner { override val lifecycle = LifecycleRegistry(this) }

    @Test fun whatEndedWhileThePhoneSleptIsGone() {
        val minute = 60_000L
        var time = 600 * minute
        val events = listOf(
            OverviewEvent("Biologie", "10:45", false, 645 * minute, 690 * minute),
            OverviewEvent("Training", "18:00", false, 1080 * minute, 1140 * minute),
        )
        val screen = Screen()
        var today: Today? = null
        compose.runOnUiThread { screen.lifecycle.currentState = Lifecycle.State.RESUMED }
        compose.setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides screen) { today = rememberToday(Glance("Mittwoch", null, events, null)) { time } }
        }
        compose.runOnIdle { assertEquals("Biologie", today?.next?.title) }
        compose.runOnUiThread { screen.lifecycle.currentState = Lifecycle.State.CREATED }
        time = 720 * minute
        compose.runOnUiThread { screen.lifecycle.currentState = Lifecycle.State.RESUMED }
        compose.runOnIdle {
            assertEquals("Training", today?.next?.title)
            assertEquals(listOf("Training"), today?.events?.map { it.title })
        }
    }
}
