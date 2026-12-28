package app.iris.lists

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.iris.agent.AgentTexts
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What Iris asks before the model deletes something among the lists, from the facts the core found. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class ListQuestionsTest {
    private fun asks(lang: String, id: String, facts: String) = AgentTexts(ApplicationProvider.getApplicationContext<Context>(), lang).question(id, JSONObject(facts))
    private fun de(id: String, facts: String) = asks("de", id, facts)

    @Test fun aListIsNamedWithHowMuchGoesWithIt() {
        assertEquals("Soll ich die leere Liste „Alt“ löschen?", de("list.delete", """{"list":"Alt","count":0}"""))
        assertEquals("Soll ich die Liste „Einkauf“ mit 1 Eintrag löschen?", de("list.delete", """{"list":"Einkauf","count":1}"""))
        assertEquals("Soll ich die Liste „Einkauf“ mit 12 Einträgen löschen?", de("list.delete", """{"list":"Einkauf","count":12,"sections":2}"""))
        assertEquals("Shall I delete the list “Shopping” with 2 entries?", asks("en", "list.delete", """{"list":"Shopping","count":2}"""))
    }

    @Test fun aSectionGoesAndItsEntriesStay() {
        assertEquals("Soll ich den Abschnitt „Rewe“ der Liste „Einkauf“ löschen? Die Einträge bleiben auf der Liste.", de("list.delete_section", """{"list":"Einkauf","section":"Rewe","items_stay":2}"""))
        assertEquals("Soll ich den Abschnitt „Rewe“ der Liste „Einkauf“ löschen?", de("list.delete_section", """{"list":"Einkauf","section":"Rewe","items_stay":0}"""))
    }

    @Test fun entriesAreNamedAndTheRestIsCounted() {
        assertEquals("Soll ich „Milch“ löschen?", de("list.delete_items", """{"items":["Milch"],"count":1}"""))
        assertEquals("Soll ich „2 l Milch (Rewe)“, „Brot“ löschen?", de("list.delete_items", """{"items":["2 l Milch (Rewe)","Brot"],"count":2}"""))
        assertEquals("Soll ich „Kuchen“ löschen? Die 3 Einträge darunter werden mitgelöscht.", de("list.delete_items", """{"items":["Kuchen"],"count":4}"""))
        assertEquals("Soll ich „Kuchen“ löschen? Der Eintrag darunter wird mitgelöscht.", de("list.delete_items", """{"items":["Kuchen"],"count":2}"""))
        assertEquals("Soll ich „a“, „b“, „c“, „d“, „e“ und einen weiteren Eintrag löschen?", de("list.delete_items", """{"items":["a","b","c","d","e","f"],"count":6}"""))
        assertEquals("Soll ich „a“, „b“, „c“, „d“, „e“ und 7 weitere Einträge löschen?", de("list.delete_items", """{"items":["a","b","c","d","e","f","g","h","i","j"],"more":2,"count":12}"""))
    }

    @Test fun aWholeListIsNamedByItsPlaceAndItsNumber() {
        assertEquals("Soll ich alle 3 Einträge der Liste „Einkauf“ löschen?", de("list.delete_items", """{"list":"Einkauf","items":["a","b","c"],"count":3}"""))
        assertEquals("Soll ich alle 2 erledigten Einträge aus dem Abschnitt „Rewe“ der Liste „Einkauf“ löschen?", de("list.delete_items", """{"list":"Einkauf","section":"Rewe","only_done":true,"items":["a","b"],"count":2}"""))
        assertEquals("one is named", "Soll ich „a“ löschen?", de("list.delete_items", """{"list":"Einkauf","items":["a"],"count":1}"""))
    }
}
