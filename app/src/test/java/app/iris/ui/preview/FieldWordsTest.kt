package app.iris.ui.preview

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.iris.draft.DraftDiff
import java.time.LocalDate
import java.util.Locale
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What a yes changes besides titles and texts is told, in the shape in which the core reports it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "de-rDE")
class FieldWordsTest {
    @Before fun setUp() = Locale.setDefault(Locale.GERMANY)

    private fun told(was: String, now: String): List<String> {
        val diff = DraftDiff.parse(JSONObject("""{"ok":true,"revision":1,"counts":{},"rows":[{"kinds":["changed"],"object":"list_item","id":"a","title":"Milch","was":$was,"now":$now}]}"""))!!
        return FieldWords(ApplicationProvider.getApplicationContext(), LocalDate.of(2026, 11, 20)).of(diff.rows.single().fields)
    }

    @Test fun whenItIsDue() {
        assertEquals(listOf("Fällig: Morgen statt Heute"), told("""{"due_date":"2026-11-20"}""", """{"due_date":"2026-11-21"}"""))
        assertEquals(listOf("Fällig: Morgen, 18:00"), told("""{"due_date":null,"due_time":null,"due_zone":null}""", """{"due_date":"2026-11-21","due_time":"18:00","due_zone":"Europe/Berlin"}"""))
        assertEquals(listOf("Fällig entfernt"), told("""{"due_date":"2026-11-20"}""", """{"due_date":null}"""))
        assertEquals(listOf("Uhrzeit: 19:00 statt 18:00"), told("""{"due_time":"18:00"}""", """{"due_time":"19:00"}"""))
    }

    @Test fun theRestOfAnItem() {
        assertEquals(listOf("Priorität: Hoch"), told("""{"priority":0}""", """{"priority":3}"""))
        assertEquals(listOf("Priorität: Niedrig statt Mittel", "Menge: 1,5 statt 2", "Ort: Markt"), told("""{"quantity":2.0,"priority":2,"place_id":null}""", """{"quantity":1.5,"priority":1,"place_id":"Markt"}"""))
        assertEquals(listOf("erledigt"), told("""{"completed_at":null}""", """{"completed_at":1790000000000}"""))
        assertEquals(listOf("angeheftet"), told("""{"pinned":0}""", """{"pinned":1}"""))
        assertEquals(listOf("Farbe: Rot"), told("""{"color":""}""", """{"color":"red"}"""))
    }

    /** A column that the core gets later is not passed over in silence. */
    @Test fun whatIsNotKnownIsNotHidden() {
        assertEquals(listOf("weitere Angaben geändert"), told("""{"mood":1}""", """{"mood":2}"""))
        assertEquals("the title is told elsewhere", emptyList<String>(), told("""{"title":"Milch 1"}""", """{"title":"Milch"}"""))
    }
}
