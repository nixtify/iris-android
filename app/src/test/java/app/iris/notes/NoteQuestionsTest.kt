package app.iris.notes

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.iris.agent.AgentTexts
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What Iris asks before the model deletes something among the notes, from the facts the core found. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class NoteQuestionsTest {
    private fun asks(lang: String, id: String, facts: String) = AgentTexts(ApplicationProvider.getApplicationContext<Context>(), lang).question(id, JSONObject(facts))
    private fun de(id: String, facts: String) = asks("de", id, facts)

    @Test fun aNoteIsNamedByWhatTellsItFromOthers() {
        assertEquals("Soll ich die Notiz „Milch“ löschen?", de("note.delete", """{"title":"Milch"}"""))
        assertEquals("Soll ich die Notiz „Formeln“ im Ordner „Schule/Mathe“ löschen? Darin steht „Kreis: U = 2πr“.", de("note.delete", """{"title":"Formeln","folder":"Schule/Mathe","text":"Kreis: U = 2πr"}"""))
        assertEquals("what the title says is not said twice", "Soll ich die Notiz „Milch“ löschen?", de("note.delete", """{"title":"Milch","text":"Milch"}"""))
        assertEquals("Soll ich die Notiz „Packliste“ löschen? Darin steht „Zelt und Lampe“.", de("note.delete", """{"title":"Packliste","text":"Packliste Zelt und Lampe"}"""))
        assertEquals("Soll ich die Notiz „Lang“ löschen? Darin steht „${"x".repeat(60)}…“.", de("note.delete", """{"title":"Lang","text":"${"x".repeat(90)}"}"""))
        assertEquals("Shall I delete the note “Milk” in the folder “Home”?", asks("en", "note.delete", """{"title":"Milk","folder":"Home"}"""))
    }

    @Test fun aFolderIsNamedWithAllThatGoesWithIt() {
        assertEquals("Soll ich den leeren Ordner „Alt“ löschen?", de("note.delete_folder", """{"folder":"Alt","notes":0}"""))
        assertEquals("Soll ich den Ordner „Alt“ mit 1 Notiz löschen?", de("note.delete_folder", """{"folder":"Alt","notes":1}"""))
        assertEquals("Soll ich den Ordner „Schule“ mit 3 Notizen und 2 Unterordnern löschen?", de("note.delete_folder", """{"folder":"Schule","notes":3,"folders":2}"""))
        assertEquals("Soll ich den Ordner „Schule“ mit 1 Unterordner löschen?", de("note.delete_folder", """{"folder":"Schule","notes":0,"folders":1}"""))
        assertEquals("Soll ich den Ordner „Eingang“ mit 3 Notizen leeren? Er selbst bleibt.", de("note.delete_folder", """{"folder":"Eingang","notes":3,"stays":true}"""))
        assertEquals("Soll ich den Ordner „Eingang“ mit 3 Notizen und 1 Unterordner leeren? Er selbst bleibt.", de("note.delete_folder", """{"folder":"Eingang","notes":3,"folders":1,"stays":true}"""))
    }

    @Test fun tagsAreNamedWithWhatCarriesThem() {
        assertEquals("Soll ich das Schlagwort „alt“ (3 Listeneinträge) überall entfernen? Notizen und Listeneinträge bleiben.", de("tag.delete", """{"tags":["alt"],"used":[{"tag":"alt","items":3}]}"""))
        assertEquals("Soll ich das Schlagwort „alt“ (1 Notiz) überall entfernen? Notizen und Listeneinträge bleiben.", de("tag.delete", """{"tags":["alt"],"used":[{"tag":"alt","notes":1}]}"""))
        assertEquals("Soll ich diese Schlagworte überall entfernen: „alt“ (0 Notizen), „Eikauf“ (2 Notizen, 1 Listeneintrag)? Notizen und Listeneinträge bleiben.",
            de("tag.delete", """{"used":[{"tag":"alt","notes":0},{"tag":"Eikauf","notes":2,"items":1}]}"""))
    }
}
