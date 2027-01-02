package app.iris.ui

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.iris.assistant.ChatCard
import app.iris.assistant.WeatherKind
import app.iris.skills.Glance
import app.iris.ui.today.TodayDay
import app.iris.ui.weather.SkyTexts
import app.iris.ui.weather.SunPlace
import app.iris.ui.weather.weatherSky
import com.anisync.android.presentation.home.cards.GlanceCard
import com.anisync.android.presentation.home.cards.WeatherCard
import com.anisync.android.presentation.home.cards.WeatherHourlyCard
import com.anisync.android.presentation.home.cards.WeatherWeekCard
import com.anisync.android.ui.theme.AppTheme
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** How much the text on a sky stands out from it: at least 4.5 to 1 (WCAG AA) against every point behind it, whatever the weather does. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "de-rDE-w393dp-h850dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V2UiRenderTestWeatherContrast {
    @get:Rule val compose = createComposeRule()

    private var kind by mutableStateOf(WeatherKind.SUN)
    private var dark by mutableStateOf(false)
    private var fontScale by mutableStateOf(1f)
    private var direction by mutableStateOf(LayoutDirection.Ltr)
    private var card by mutableStateOf<Pair<SunPlace, @Composable () -> Unit>?>(null)

    private val weather get() = ChatCard.Weather("Musterstadt an der Langen Aue", "Heute", kind, "Leicht bewölkt, ab 14 Uhr Regen", "-12°", "-12° bis -4°", 100)
    private val days get() = List(7) { ChatCard.WeatherWeek.Day("Donnerstag", kind, "-12°", "-14°", 100, it == 0) }
    private val hours get() = List(8) { ChatCard.WeatherHourly.Point(it, "${10 + it}:00", it % 4, "${it % 4}°", kind, 10, LocalDateTime.of(2026, 11, 18, 10 + it, 0)) }
    /** Everything that puts text on a sky, with as much of it as there can be. */
    private val cards = mapOf<String, Pair<SunPlace, @Composable () -> Unit>>(
        "Today" to (SunPlace.CORNER to { TodayDay(TodayStage.day(weather, emptyList()), true, {}) }),
        "Whole day" to (SunPlace.CORNER to { TodayDay(V2UiRenderTestWholeDay.of(V2UiRenderTestWholeDay.Full, app.iris.today.DayWeather(weather, null, V2UiRenderTestWholeDay.Hours)), true, null, whole = true) }),
        "Today, a range" to (SunPlace.CORNER to { TodayDay(TodayStage.day(weather.copy(temperature = "-12° / -4°", range = null, temperatureIsRange = true), emptyList()), true, {}) }),
        "Weather" to (SunPlace.BESIDE_TITLE to { WeatherCard(weather) }),
        "Week" to (SunPlace.BESIDE_TITLE to { WeatherWeekCard(ChatCard.WeatherWeek("Musterstadt an der Langen Aue", "Die nächsten sieben Tage in deiner Nähe", days)) }),
        "Hours" to (SunPlace.BESIDE_TITLE to { WeatherHourlyCard(ChatCard.WeatherHourly("Musterstadt an der Langen Aue", hours, 2)) }),
        "Overview" to (SunPlace.BESIDE_TITLE to { GlanceCard(Glance("Donnerstag, 24. Dezember", weather, TodayStage.Events, "06:30 Uhr")) }),
    )

    @Test fun everyTextOnEverySky() = everything()
    @Test @Config(qualifiers = "de-rDE-w320dp-h640dp-mdpi") fun alsoLargeOnANarrowPhone() { fontScale = 1.6f; everything() }
    @Test fun alsoWhereTheScriptRunsFromRightToLeft() { direction = LayoutDirection.Rtl; everything() }

    private fun everything() {
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale), LocalLayoutDirection provides direction) {
                AppTheme(darkTheme = dark, dynamicColor = false) { Box(Modifier.padding(16.dp).testTag("card")) { card?.second?.invoke() } }
            }
        }
        val low = mutableListOf<String>()
        cards.forEach { (name, shown) ->
            card = shown
            // Where the texts are does not depend on the weather, and their colour not on the theme.
            val (size, texts) = listOf(false, true).map { dark = it; compose.waitForIdle(); texts() }.also { assertEquals(it[0], it[1]) }.first()
            assertTrue(name, texts.size >= 4)
            // What the sky itself knows of them: it has to keep quiet behind each one.
            val known = compose.onNode(SemanticsMatcher.keyIsDefined(SkyTexts.Key)).fetchSemanticsNode().config[SkyTexts.Key]
            assertEquals(name, texts.size, known.all.size)
            assertEquals(name, if (name == "Hours" || name == "Whole day") 2 else 0, known.dotted.size)
            WeatherKind.entries.forEach { kind ->
                // No flake among the dots of a chart, or between its hours, is as bright as they are.
                val dotted = if (kind == WeatherKind.SNOW) known.dotted.map { "the chart" to it } else emptyList()
                val (at, contrast) = lowest(kind, shown.first, size, texts + dotted, known)
                if (contrast < 4.5f) low += "$name, $kind: $contrast at $at"
            }
        }
        assertTrue(low.joinToString("\n"), low.isEmpty())
    }

    private fun texts(): Pair<Size, List<Pair<String, Rect>>> {
        val area = compose.onNodeWithTag("card").fetchSemanticsNode().boundsInRoot
        val nodes = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult) and hasAnyAncestor(hasTestTag("card")), useUnmergedTree = true).fetchSemanticsNodes()
        return area.size to nodes.map { node ->
            val layout = mutableListOf<TextLayoutResult>().also { node.config[SemanticsActions.GetTextLayoutResult].action!!(it) }.single()
            val text = node.config[SemanticsProperties.Text].single().text
            assertEquals(text, Color.White, layout.layoutInput.style.color)
            text to node.boundsInRoot.translate(-area.left, -area.top)
        }
    }

    /** The brightest point behind any of [texts] at any time: clouds need two and a half minutes for their way, a bolt a tenth of a second. */
    private fun lowest(kind: WeatherKind, sun: SunPlace, size: Size, texts: List<Pair<String, Rect>>, known: SkyTexts): Pair<String, Float> {
        val bitmap = Bitmap.createBitmap(size.width.toInt(), size.height.toInt(), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap.asImageBitmap())
        val scope = CanvasDrawScope()
        val pixels = IntArray(bitmap.width * bitmap.height)
        var brightest = 0f; var where = ""
        val times = if (kind == WeatherKind.STORM) List(330) { it * .05f } else List(150) { it * 1f }
        times.forEach { t ->
            scope.draw(Density(1f), direction, canvas, size) { weatherSky(kind, t, sun, known.all, known.dotted) }
            bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
            texts.forEach { (text, box) ->
                for (y in box.top.toInt() until box.bottom.toInt().coerceAtMost(bitmap.height)) for (x in box.left.toInt() until box.right.toInt()) {
                    val light = luminance(pixels[y * bitmap.width + x])
                    if (light > brightest) { brightest = light; where = "\"$text\" ($x, $y) after $t s" }
                }
            }
        }
        return where to 1.05f / (brightest + .05f)
    }

    private val linear = FloatArray(256) { Color(it, it, it).luminance() }
    private fun luminance(pixel: Int) = .2126f * linear[pixel shr 16 and 255] + .7152f * linear[pixel shr 8 and 255] + .0722f * linear[pixel and 255]
}
