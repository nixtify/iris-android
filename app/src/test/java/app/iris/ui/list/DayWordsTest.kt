package app.iris.ui.list

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.iris.ui.list.DayWords.Weekdays.Ahead
import app.iris.ui.list.DayWords.Weekdays.Past
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Today is Wednesday, 23 December 2026. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "de-rDE")
class DayWordsTest {
    private val words by lazy { DayWords(ApplicationProvider.getApplicationContext(), LocalDate.parse("2026-12-23"), DateTimeFormatter.ofPattern("HH:mm")) }
    private fun past(vararg days: String) = days.map { words.say(LocalDate.parse(it), Past) }
    private fun ahead(vararg days: String) = days.map { words.say(LocalDate.parse(it), Ahead) }

    @Test fun `days behind are weekdays for six days, then dates`() =
        assertEquals(listOf("Heute", "Gestern", "Montag", "Donnerstag", "16. Dezember", "3. März", "31. Dezember 2025"), past("2026-12-23", "2026-12-22", "2026-12-21", "2026-12-17", "2026-12-16", "2026-03-03", "2025-12-31"))

    @Test fun `days ahead are weekdays for six days, then dates`() =
        assertEquals(listOf("Morgen", "Freitag", "Dienstag", "30. Dezember", "9. Januar 2027", "Gestern", "21. Dezember"), ahead("2026-12-24", "2026-12-25", "2026-12-29", "2026-12-30", "2027-01-09", "2026-12-22", "2026-12-21"))

    @Test fun `only today has a time when it is about something past`() {
        assertEquals("Heute, 14:20", words.sayPast(LocalDate.parse("2026-12-23"), LocalTime.of(14, 20)))
        assertEquals("Gestern", words.sayPast(LocalDate.parse("2026-12-22"), LocalTime.of(14, 20)))
    }

    @Test fun `within a sentence a word is small and a name is not`() {
        assertEquals("gestern", words.say(LocalDate.parse("2026-12-22"), Ahead, inside = true))
        assertEquals("morgen, 08:00", words.say(LocalDate.parse("2026-12-24"), Ahead, LocalTime.of(8, 0), inside = true))
        assertEquals("Freitag", words.say(LocalDate.parse("2026-12-25"), Ahead, inside = true))
    }

    @Test @Config(qualifiers = "en-rGB") fun `in English`() =
        assertEquals(listOf("Yesterday", "Monday", "16 December", "31 December 2025"), past("2026-12-22", "2026-12-21", "2026-12-16", "2025-12-31"))
}
