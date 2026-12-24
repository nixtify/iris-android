package app.iris.tasks

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** How items are written. Today is Wednesday, 23 December 2026. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "de-rDE")
class TaskWordsTest {
    private val words by lazy { TaskWords(ApplicationProvider.getApplicationContext(), TaskSamples.today, DateTimeFormatter.ofPattern("HH:mm")) }
    private fun due(day: String, time: String? = null, overdue: Boolean = false) =
        words.due(TaskItem("x", "x", due = TaskDue(LocalDate.parse(day), time?.let(LocalTime::parse)), overdue = overdue))

    @Test fun `a quantity stands before the title as on paper`() {
        fun title(quantity: Double?, unit: String = "") = words.title(TaskItem("x", "Mehl", quantity = quantity, unit = unit))
        assertEquals(listOf("Mehl", "2 kg Mehl", "0,5 kg Mehl", "1500 g Mehl", "15 Mehl"), listOf(title(null), title(2.0, "kg"), title(.5, "kg"), title(1500.0, "g"), title(15.0)))
    }

    @Test fun `a day is said in words while they are short`() {
        assertEquals("Heute", due("2026-12-23"))
        assertEquals("Morgen, 08:00", due("2026-12-24", "08:00"))
        assertEquals("Freitag", due("2026-12-25"))
        assertEquals("Dienstag", due("2026-12-29"))
        assertEquals("30. Dezember", due("2026-12-30"))
        assertEquals("9. Januar 2027", due("2027-01-09"))
        assertNull(words.due(TaskItem("x", "x")))
    }

    @Test fun `what is overdue says so`() {
        assertEquals("Überfällig, 18. Dezember", due("2026-12-18", overdue = true))
        assertEquals("Überfällig, gestern", due("2026-12-22", overdue = true))
        assertEquals("Überfällig, heute, 07:00", due("2026-12-23", "07:00", overdue = true))
    }

    @Test fun `a list says what is open`() =
        assertEquals(listOf("7 offen", "7 offen, 1 überfällig", "Alles erledigt", "Leer"), listOf(words.counts(7), words.counts(7, 1), words.counts(0), words.counts(0, empty = true)))

    @Test fun `everything set is one sentence`() = assertEquals(
        "2,5 l Farbe, matt, für das kleine Zimmer, fällig 9. Januar 2027, 14:30, Priorität hoch, Schlagworte Baumarkt, Renovieren, 0 von 1 Unteraufgaben erledigt, nicht erledigt",
        words.sentence(TaskSamples.full.lines(TaskFolds()).first() as TaskLine.Item),
    )

    @Test @Config(qualifiers = "en-rUS") fun `in English`() {
        assertEquals("Overdue, yesterday", due("2026-12-22", overdue = true))
        assertEquals("30 December", due("2026-12-30"))
        assertEquals("0.5 l Farbe", words.title(TaskItem("x", "Farbe", quantity = .5, unit = "l")))
    }
}
