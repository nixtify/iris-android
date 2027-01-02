package app.iris.ui

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import app.iris.assistant.ChatCard
import app.iris.assistant.ChatCard.Agenda.Entry
import app.iris.assistant.WeatherKind
import app.iris.skills.WeatherService
import app.iris.ui.TodayStage.Companion.Cloudy
import app.iris.ui.TodayStage.Companion.day
import com.anisync.android.data.AppSettings
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Pictures of the day at the top of the chat, drawn on Android's host runtime, not on a phone. Everything in them is invented. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "de-rDE-w393dp-h850dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V2UiRenderTestTodayPictures {
    @get:Rule val compose = createComposeRule()
    private val stage by lazy { TodayStage(compose, AppSettings(ApplicationProvider.getApplicationContext<Application>())) }

    private fun capture(name: String) {
        val dir = File(System.getProperty("iris.screenshotDir")!!); dir.mkdirs()
        File(dir, "today-$name.png").outputStream().use { compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    private fun toggle() { compose.onNodeWithTag("today-toggle").performClick(); stage.settle() }

    /** Open, at three heights under a finger, and closed. */
    private fun allTheWay(name: String) {
        capture("$name-1-open")
        val open = stage.height
        stage.grab(up = true)
        listOf(.25f, .25f, .25f).forEachIndexed { i, part -> stage.move(-(open - 64) * part); compose.waitForIdle(); capture("$name-${i + 2}-between") }
        stage.move(-open); stage.release()
        capture("$name-5-bar")
    }

    @Test fun light() { stage.talk(2); stage.today = day(); stage.show(); allTheWay("light") }
    @Test fun dark() { stage.dark = true; stage.talk(2); stage.today = day(weather = Cloudy.copy(kind = WeatherKind.RAIN)); stage.show(); allTheWay("dark") }
    @Test fun amoled() { stage.dark = true; stage.amoled = true; stage.talk(2); stage.today = day(); stage.show(); allTheWay("amoled") }

    @Test @Config(qualifiers = "de-rDE-w320dp-h640dp-xhdpi") fun narrowWithLargeText() {
        stage.fontScale = 1.6f
        stage.talk(1); stage.today = day()
        stage.show()
        if (!stage.has("today-day")) toggle()
        allTheWay("large")
        stage.change { today = day(rows = emptyList()) }
        capture("large-6-bar-no-event")
        stage.change { keyboard = true }
        capture("large-7-keyboard")
    }

    /** The day's range where the temperature is not known, as wide as it gets. */
    @Test @Config(qualifiers = "de-rDE-w360dp-h740dp-xhdpi") fun theRangeInsteadOfATemperature() {
        stage.talk(1); stage.today = day(weather = Cloudy.copy(temperature = "-12° / 24°", range = null, temperatureIsRange = true))
        stage.show(); capture("range-open")
        toggle(); capture("range-bar")
        stage.change { fontScale = 1.6f }
        toggle(); capture("range-large-open")
    }

    @Test fun withPartsMissing() {
        stage.talk(1); stage.today = day(weather = null)
        stage.show(); capture("no-weather-open"); toggle(); capture("no-weather-bar")
        stage.change { today = day(weather = null, rows = emptyList(), notice = WeatherService.Notice.NO_PLACE) }
        capture("notice-bar"); toggle(); capture("notice-open")
        stage.change { today = day(rows = emptyList(), free = false) }
        capture("no-events-open"); toggle(); capture("no-events-bar")
        stage.change { today = null }
        capture("empty")
        assertTrue(!stage.has("today-line"))
    }

    @Test fun theLongChatUnderBoth() { stage.talk(12); stage.today = day(); stage.show(); capture("long-bar"); toggle(); capture("long-open") }

    /** The pictures of the chat in docs/DESIGN.md, section 1. */
    @Test fun home() {
        stage.today = day().let { it.copy(whole = app.iris.today.WholeDay(it.next.rows)) }
        stage.ask("Was steht heute an?")
        stage.answer("Um 10:45 hast du Biologie, um 15:30 den Zahnarzt.")
        stage.lines.last().card = ChatCard.Agenda("Heute", listOf(Entry("Biologie, Raum B12", "10:45–11:30", false), Entry("Zahnarzt", "15:30–16:00", false), Entry("Training", "18:00–19:30", false)))
        stage.show(); capture("home-light")
        stage.change { dark = true }; capture("home-dark")
    }
}
