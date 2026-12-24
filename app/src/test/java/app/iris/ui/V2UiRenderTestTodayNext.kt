package app.iris.ui

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import app.iris.today.DayEntry
import app.iris.today.Mark
import app.iris.today.Part
import app.iris.today.Reading
import app.iris.today.Reading.Why
import app.iris.today.Time
import app.iris.today.UpNext.Row
import app.iris.ui.TodayStage.Companion.Date
import app.iris.ui.TodayStage.Companion.at
import app.iris.ui.TodayStage.Companion.day
import app.iris.ui.TodayStage.Companion.row
import com.anisync.android.data.AppSettings
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** How the header words what comes next, and pictures of it. Everything in it is invented. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "de-rDE-w393dp-h850dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V2UiRenderTestTodayNext {
    @get:Rule val compose = createComposeRule()
    private val stage by lazy { TodayStage(compose, AppSettings(ApplicationProvider.getApplicationContext<Application>())) }
    private val tomorrow = Date.plusDays(1)

    private fun lesson(title: String, from: String, to: String, mark: Mark? = null) = Row(DayEntry(Part.LESSONS, title, Time.At(at(from), at(to)), mark, "B12"))
    private fun on(part: Part, title: String, day: java.time.LocalDate) = Row(DayEntry(part, title, Time.On(day)), tomorrow = day > Date)
    private val school = listOf(lesson("Mathematik", "08:00", "09:30", Mark.CANCELLED), lesson("Biologie", "09:45", "11:15", Mark.EXAM), lesson("Sport", "11:30", "13:00", Mark.CHANGED))
    private val evening = listOf(
        Row(DayEntry(Part.ALARM, "", Time.At(at("06:30", tomorrow))), tomorrow = true),
        Row(DayEntry(Part.LESSONS, "Biologie", Time.At(at("08:00", tomorrow), at("09:30", tomorrow)), place = "B12"), tomorrow = true),
    )
    private val unreachable = mapOf(Part.LESSONS to Reading.Unreadable(Why.NOT_REACHED, Reading.Known(emptyList(), at("07:40"))))

    private fun words(tag: String) = compose.onNodeWithTag(tag).fetchSemanticsNode().config.getOrNull(SemanticsProperties.Text).orEmpty().joinToString(" | ") { it.text }
    private fun rows() = (0..2).filter { stage.has("today-next-$it") }.map { words("today-next-$it") }
    private fun toggle() { compose.onNodeWithTag("today-toggle").performClick(); stage.settle() }
    private fun spoken() = compose.onNodeWithTag("today-toggle").fetchSemanticsNode().config[SemanticsProperties.ContentDescription].single()
    private fun capture(name: String) {
        val dir = File(System.getProperty("iris.screenshotDir")!!); dir.mkdirs()
        File(dir, "next-$name.png").outputStream().use { compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    private fun both(name: String) { capture("$name-open"); toggle(); capture("$name-bar"); toggle() }

    @Test fun everyKindSaysWhatItIs() {
        stage.today = day(rows = school); stage.show()
        assertEquals(listOf("08:00 | Mathematik · Fällt aus", "09:45 | Biologie · Klausur · B12", "11:30 | Sport · Geändert · B12"), rows())
        both("school")
        stage.change { today = day(rows = listOf(row(Part.TIMERS, "", "15:10"), row(Part.REMINDERS, "", "16:00"), on(Part.EVENTS, "Projekttag", Date))) }
        assertEquals(listOf("15:10 | Timer", "16:00 | Erinnerung", "Ganztägig | Projekttag"), rows())
        stage.change { today = day(rows = listOf(on(Part.TASKS, "Rechnung bezahlen", Date.minusDays(1)), on(Part.TASKS, "Buch abgeben", Date))) }
        assertEquals(listOf("Überfällig | Rechnung bezahlen", "Fällig | Buch abgeben"), rows())
        both("tasks")
        stage.change { today = day(rows = evening) }
        assertEquals(listOf("Morgen 06:30 | Wecker", "Morgen 08:00 | Biologie · B12"), rows())
        both("evening")
        stage.change { today = day(rows = listOf(on(Part.EVENTS, "Ferien", tomorrow))) }
        assertEquals(listOf("Morgen | Ferien"), rows())
    }

    @Test fun theBarSaysTheFirstOneAndAScreenReaderHearsThatItIsCancelled() {
        stage.talk(12); stage.today = day(rows = school); stage.show()
        assertEquals("Bewölkt, ab 14 Uhr Regen, 4°. 08:00 Mathematik · Fällt aus", spoken())
    }

    @Test fun whatCouldNotBeReadIsNotSilent() {
        stage.today = day(rows = emptyList(), free = false, unreadable = unreachable); stage.show()
        assertEquals("Stundenplan nicht erreichbar, Stand 07:40", words("today-trouble"))
        both("unreachable")
        for ((parts, said) in listOf(
            mapOf(Part.LESSONS to Reading.Unreadable(Why.NOT_REACHED)) to "Stundenplan nicht erreichbar",
            mapOf(Part.LESSONS to Reading.Unreadable(Why.NOT_REACHED, Reading.Known(emptyList(), at("21:00", Date.minusDays(1))))) to "Stundenplan nicht erreichbar",
            mapOf(Part.LESSONS to Reading.Unreadable(Why.NO_ACCESS)) to "Stundenplan: Zugang prüfen",
            mapOf(Part.EVENTS to Reading.Unreadable(Why.NOT_REACHED), Part.TASKS to Reading.Unreadable(Why.NO_ACCESS)) to "Nicht lesbar: Kalender, Aufgaben",
            mapOf(Part.REMINDERS to Reading.Unreadable(Why.NOT_REACHED)) to "Nicht lesbar: Erinnerungen",
        )) {
            stage.change { today = day(unreadable = parts) }
            assertEquals(said, words("today-trouble"))
        }
    }

    /** On a small phone with large letters it is cut short before it goes; the bar has its sign and says it. */
    @Test @Config(qualifiers = "de-rDE-w320dp-h640dp-xhdpi") fun whatCouldNotBeReadStaysWithLittleRoom() {
        stage.fontScale = 1.6f; stage.today = day(rows = emptyList(), free = false, unreadable = unreachable); stage.show()
        both("large-unreachable")
        assertTrue(stage.has("today-trouble"))
        toggle()
        assertEquals("Bewölkt, ab 14 Uhr Regen, 4°. Stundenplan nicht erreichbar, Stand 07:40", spoken())
        stage.change { today = day(weather = null, rows = emptyList(), free = false, unreadable = unreachable) }
        assertEquals("Stundenplan nicht erreichbar, Stand 07:40", spoken())
        capture("large-unreachable-only-bar")
        stage.change { today = day(rows = school, unreadable = unreachable) }
        capture("large-unreachable-school-bar")
    }

    @Test fun darkFullDay() { stage.dark = true; stage.talk(1); stage.today = day(rows = school, unreadable = unreachable); stage.show(); both("dark") }
    @Test fun emptyDay() { stage.talk(1); stage.today = day(rows = emptyList()); stage.show(); both("empty") }

    /** The title goes below the time instead of being cut to a few letters. */
    @Test @Config(qualifiers = "de-rDE-w320dp-h800dp-xhdpi") fun narrowWithLargeText() {
        stage.fontScale = 1.6f; stage.today = day(rows = evening, unreadable = unreachable); stage.show()
        both("large-evening")
        stage.change { today = day(rows = school) }; both("large-school")
    }
}
