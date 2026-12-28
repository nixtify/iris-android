package app.iris.ui

import android.app.Application
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import app.iris.today.DayNow
import app.iris.today.Part
import app.iris.today.Reading
import app.iris.ui.TodayStage.Companion.day
import app.iris.ui.today.LeastTitle
import app.iris.ui.today.TodayLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** What the bar leaves out when it gets narrow: first the icon, then the temperature, never the time and the beginning of the title. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "de-rDE-w393dp-h850dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V2UiRenderTestTodayLine {
    @get:Rule val compose = createComposeRule()
    private var width by mutableIntStateOf(320)

    private fun placed(what: SemanticsMatcher) = compose.onAllNodes(what).fetchSemanticsNodes().any { it.layoutInfo.isPlaced }

    /** What is shown at each width on the way from wide to narrow, without repetitions. */
    private fun narrowing(day: DayNow, fontScale: Float, narrowest: Int, title: String, time: String?): List<String> {
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                com.anisync.android.ui.theme.AppTheme(darkTheme = false, dynamicColor = false) { TodayLine(day, Modifier.size(width.dp, 48.dp)) }
            }
        }
        val shown = mutableListOf<String>()
        for (w in 320 downTo narrowest step 4) {
            compose.runOnIdle { width = w }
            compose.waitForIdle()
            val parts = listOfNotNull(
                "icon".takeIf { placed(hasTestTag("today-line-icon")) }, "temperature".takeIf { placed(hasText("4°")) },
                "time".takeIf { time != null && placed(hasText(time)) }, "title".takeIf { placed(hasText(title)) },
                "sign".takeIf { placed(hasTestTag("today-line-trouble")) },
            )
            if (time != null && "temperature" in parts) {
                assertTrue("$w dp: room for the title", compose.onNode(hasText(title)).getUnclippedBoundsInRoot().width >= LeastTitle - 1.dp)
            }
            if (shown.lastOrNull() != parts.joinToString(" ")) shown += parts.joinToString(" ")
        }
        return shown
    }

    private val inOrder = listOf("icon temperature time title", "temperature time title", "time title")

    @Test fun firstTheIconGoesThenTheTemperature() = assertEquals(inOrder, narrowing(day(), 1f, 100, "Biologie · Raum B12", "10:45"))

    @Test fun inTheSameOrderWithLargeText() = assertEquals(inOrder, narrowing(day(), 1.6f, 130, "Biologie · Raum B12", "10:45"))

    @Test fun withoutAnEventItIsAboutTheWeatherAndTheDescriptionGoesFirst() =
        assertEquals(listOf("icon temperature title", "icon temperature"), narrowing(day(rows = emptyList()), 1f, 80, TodayStage.Cloudy.condition, null))

    @Test fun theSignForWhatCouldNotBeReadStaysToTheEnd() = assertEquals(
        inOrder.map { "$it sign" },
        narrowing(day(unreadable = mapOf(Part.LESSONS to Reading.Unreadable(Reading.Why.NOT_REACHED))), 1f, 130, "Biologie · Raum B12", "10:45"),
    )
}
