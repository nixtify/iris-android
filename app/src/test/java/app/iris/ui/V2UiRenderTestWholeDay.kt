package app.iris.ui

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import app.iris.assistant.ChatCard.WeatherHourly
import app.iris.assistant.WeatherKind
import app.iris.today.DayEntry
import app.iris.today.DayNow
import app.iris.today.DayWeather
import app.iris.today.Mark
import app.iris.today.Part
import app.iris.today.Reading
import app.iris.today.Reading.Why
import app.iris.today.Time
import app.iris.today.Today
import app.iris.today.UpNext
import app.iris.today.WholeDay
import app.iris.ui.TodayStage.Companion.Cloudy
import app.iris.ui.TodayStage.Companion.Date
import app.iris.ui.TodayStage.Companion.at
import app.iris.ui.preview.PanelStage
import com.anisync.android.data.AppSettings
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The whole day in the panel: its sections, what could not be read, and the way in and out. Everything in it is invented. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "de-rDE-w393dp-h850dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V2UiRenderTestWholeDay {
    @get:Rule val compose = createComposeRule()
    private val stage by lazy { TodayStage(compose, AppSettings(ApplicationProvider.getApplicationContext<Application>())).also { it.clock = { now.toEpochMilli() } } }

    private fun capture(name: String) {
        val dir = File(System.getProperty("iris.screenshotDir")!!); dir.mkdirs()
        File(dir, "whole-$name.png").outputStream().use { compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    private fun words(tag: String) = compose.onAllNodesWithTag(tag).fetchSemanticsNodes().map { node -> node.config.getOrNull(SemanticsProperties.Text).orEmpty().joinToString(" | ") { it.text } }
    private fun headings() = compose.onAllNodes(androidx.compose.ui.test.SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)).fetchSemanticsNodes().mapNotNull { it.config.getOrNull(SemanticsProperties.Text)?.single()?.text }
    private fun openIt() { compose.onNodeWithTag("today-whole").performClick(); stage.settle() }
    private fun resize(name: String) { compose.runOnUiThread { compose.onNodeWithTag("preview-panel").fetchSemanticsNode().config[SemanticsActions.CustomActions].single { it.label == name }.action() }; stage.settle() }
    private fun inPanel(text: String) = compose.onAllNodes(hasText(text, substring = true) and hasAnyAncestor(hasTestTag("day-content")))
    private fun row(text: String) = inPanel(text).onLast()
    private fun panel() = compose.onAllNodesWithTag("preview-panel").fetchSemanticsNodes().size

    @Test fun aFullDay() {
        stage.talk(1); stage.today = of(Full); stage.show()
        capture("light-1-header"); openIt(); capture("light-2-large")
        assertEquals(listOf("Ganzer Tag", "Als Nächstes", "Stundenplan", "Termine", "Fällig", "Läuft"), headings())
        assertEquals(listOf(
            "09:45 | Biologie · B12", "15:30 | Zahnarzt", "18:00 | Sporttasche packen",
            "08:00 | Mathematik · Fällt aus", "09:45 | Biologie · B12", "11:30 | Sport · Geändert · Halle", "13:45 | Physik · Klausur · B2",
            "Ganztägig | Projekttag", "15:30 | Zahnarzt",
            "Überfällig, 21.12. | Buch zurückgeben", "Heute | Geschenk für Kim besorgen", "Morgen | Englisch: Vokabeln Unit 4, Seite 52 und 53, und den Text dazu lesen",
            "07:42 | Pizza", "Morgen 06:45 | Wecker", "18:00 | Sporttasche packen",
        ), words("day-row"))
        for ((i, text) in listOf("Physik", "Englisch", "Pizza").withIndex()) { row(text).performScrollTo(); stage.settle(); capture("light-${i + 3}") }
        stage.change { dark = true }; capture("dark-end")
        row("Mathematik").performScrollTo(); stage.settle(); capture("dark-school")
        resize("Kleiner"); capture("dark-part")
    }

    @Test @Config(qualifiers = "de-rDE-w320dp-h640dp-xhdpi") fun onASmallScreenWithLargeType() {
        stage.fontScale = 1.6f; stage.today = of(Full); stage.show()
        if (!stage.has("today-day")) { compose.onNodeWithTag("today-toggle").performClick(); stage.settle() }
        assertTrue(stage.has("today-whole"))
        capture("large-1-header"); openIt(); capture("large-2")
        compose.onNodeWithText("Schließen").assertIsDisplayed()
        for ((i, text) in listOf("Mathematik", "Englisch", "Pizza").withIndex()) { row(text).performScrollTo(); stage.settle(); capture("large-${i + 3}") }
    }

    @Test fun anEmptyDaySaysSoAndOneWithOnlySchoolHasNoOtherSection() {
        stage.today = of(known()); stage.show(); openIt(); capture("empty")
        row("Heute keine Termine").assertIsDisplayed()
        assertEquals(listOf("Ganzer Tag"), headings())
        stage.change { today = of(known(*Full.parts.getValue(Part.LESSONS).entries.toTypedArray())) }
        capture("school")
        assertEquals(listOf("Ganzer Tag", "Als Nächstes", "Stundenplan"), headings())
    }

    @Test fun whatCouldNotBeReadSaysWhyAndCanBeReadAgain() {
        val before = Reading.Unreadable(Why.NOT_REACHED, Reading.Known(Full[Part.LESSONS].entries, at("07:40")))
        val today = Full.with(Part.LESSONS, before).with(Part.HOMEWORK, Reading.Unreadable(Why.NOT_SHARED)).with(Part.TASKS, Reading.Unreadable(Why.NO_ACCESS)).with(Part.ALARM, Reading.Unreadable(Why.BEHIND_TIMER))
        stage.today = of(today); stage.show()
        assertEquals("the header names what the user can do something about", listOf("Nicht lesbar: Stundenplan, Aufgaben"), words("today-trouble"))
        openIt()
        assertEquals(listOf("Stundenplan nicht erreichbar, Stand 07:40"), words("day-missing-LESSONS").map { it.substringBefore(" |") })
        assertEquals(listOf("Aufgaben: Zugang prüfen"), words("day-missing-TASKS"))
        assertEquals(listOf("Hausaufgaben: von der Schule nicht freigegeben"), words("day-missing-HOMEWORK"))
        assertEquals(listOf("Wecker: erst wieder zu sehen, wenn der Timer geklingelt hat"), words("day-missing-ALARM"))
        compose.onNodeWithContentDescription("Nochmal lesen: Stundenplan").performScrollTo().performClick(); stage.settle(); capture("unreachable")
        assertEquals("only where asking again may help", listOf(Part.LESSONS), stage.retried)
        assertEquals(1, compose.onAllNodes(androidx.compose.ui.test.hasContentDescription("Nochmal lesen", substring = true)).fetchSemanticsNodes().size)
        stage.change { this.today = of(today).copy(asking = setOf(Part.LESSONS)) }
        assertEquals(listOf("Wird gelesen: Stundenplan"), words("day-missing-LESSONS"))
        capture("reading")
    }

    @Test fun aRowOpensWhatItIsAboutAndALessonIsNoButton() {
        stage.today = of(Full); stage.show(); openIt()
        for (title in listOf("Zahnarzt", "Geschenk für Kim besorgen", "Pizza")) { compose.onAllNodes(hasText(title) and hasClickAction())[0].performScrollTo().performClick(); stage.settle() }
        assertEquals(listOf(Part.EVENTS, Part.TASKS, Part.TIMERS), stage.opened.map { it.part })
        for (title in listOf("Biologie", "Englisch", "Wecker")) assertEquals(title, 0, compose.onAllNodes(hasText(title, substring = true) and hasClickAction()).fetchSemanticsNodes().size)
    }

    @Test fun theChatGoesOnBesideItAndTheKeyboardMakesItSmall() {
        stage.talk(1); stage.today = of(Full); stage.show(); openIt()
        assertEquals("the header is the bar", TodayStage.BAR, stage.height, 1f)
        stage.change { keyboard = true }; capture("keyboard")
        compose.onNodeWithContentDescription("Schließen").assertIsDisplayed()
        stage.change { keyboard = false }
        compose.onNodeWithText("Schließen").performClick(); stage.settle()
        assertFalse(stage.wholeDay); assertEquals(0, panel())
        assertEquals("and stays it", TodayStage.BAR, stage.height, 1f)
    }

    @Test fun anOpenQuestionComesFirst() {
        stage.question = PanelStage.states["waiting"]; stage.asStrip = true; stage.today = of(Full); stage.show()
        val button = compose.onNodeWithTag("today-whole").assertIsNotEnabled().fetchSemanticsNode().config
        assertEquals("Beantworte zuerst die offene Frage", button[SemanticsProperties.StateDescription])
        capture("locked")
    }

    @Test fun withoutAnythingMoreThereIsNoWayIn() {
        stage.today = of(known(), weather = DayWeather(Cloudy, null)); stage.show()
        assertTrue(stage.has("today-free")); assertFalse(stage.has("today-whole"))
    }

    companion object {
        /** In the second lesson of an invented Wednesday. */
        val now = at("10:00")
        private fun lesson(title: String, from: String, to: String, place: String, mark: Mark? = null) = DayEntry(Part.LESSONS, title, Time.At(at(from), at(to)), mark, place)
        private fun on(part: Part, title: String, day: LocalDate = Date) = DayEntry(part, title, Time.On(day))
        fun known(vararg entries: DayEntry) = Today(Part.entries.associateWith { part -> Reading.Known(entries.filter { it.part == part }, now) })
        val Full = known(
            lesson("Mathematik", "08:00", "09:30", "A3", Mark.CANCELLED), lesson("Biologie", "09:45", "11:15", "B12"), lesson("Sport", "11:30", "13:00", "Halle", Mark.CHANGED), lesson("Physik", "13:45", "15:15", "B2", Mark.EXAM),
            on(Part.EVENTS, "Projekttag"), DayEntry(Part.EVENTS, "Zahnarzt", Time.At(at("15:30"), at("16:00"))),
            on(Part.TASKS, "Geschenk für Kim besorgen"), on(Part.TASKS, "Buch zurückgeben", Date.minusDays(2)),
            on(Part.HOMEWORK, "Englisch: Vokabeln Unit 4, Seite 52 und 53, und den Text dazu lesen", Date.plusDays(1)),
            DayEntry(Part.TIMERS, "Pizza", Time.At(now.plusSeconds(462))), DayEntry(Part.ALARM, "", Time.At(at("06:45", Date.plusDays(1)))), DayEntry(Part.REMINDERS, "Sporttasche packen", Time.At(at("18:00"))),
        )
        val Hours = WeatherHourly("Musterstadt", listOf(2, 3, 4, 5, 6, 6, 5, 4, 3, 2).mapIndexed { i, t ->
            val hour = Date.atTime(10 + i, 0); WeatherHourly.Point(i, "%02d:00".format(10 + i), t, "$t°", if (i < 4) WeatherKind.CLOUD else WeatherKind.RAIN, 20, hour)
        }, 0)
        fun of(today: Today, weather: DayWeather = DayWeather(Cloudy, null, Hours)) =
            ZoneId.systemDefault().let { zone -> DayNow(Date, weather, UpNext.of(today, now, zone), WholeDay.of(today, now, zone)) }
    }
}
