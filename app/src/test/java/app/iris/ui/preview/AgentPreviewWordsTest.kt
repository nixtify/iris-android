package app.iris.ui.preview

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.iris.agent.AgentResult
import app.iris.skills.ClockFormat
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What the panel says about each action: every value the core will use, and nothing else. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "de-rDE")
class AgentPreviewWordsTest {
    private val context get() = ApplicationProvider.getApplicationContext<Application>()
    private val tomorrow = LocalDate.now().plusDays(1)

    @Before fun clock() = ClockFormat.setMode(context, ClockFormat.H24)
    @After fun clockBack() = ClockFormat.setMode(context, ClockFormat.AUTO)

    private fun preview(action: String, args: JSONObject = JSONObject(), risk: String = "act", consent: String? = null) =
        ActionPreviews(context).of(AgentResult.Question("q1", action, args, risk = risk, consent = consent))

    /** Title, line under it, then the lines: a subject as it is, a field as "name: value", a note in brackets. */
    private fun told(action: String, vararg args: Pair<String, Any>, risk: String = "act", consent: String? = null): List<String> =
        preview(action, JSONObject(mapOf(*args)), risk, consent).let { shown ->
            listOf(shown.title, shown.pending) + shown.lines.map {
                when (it) { is ActionPreview.Subject -> it.text; is ActionPreview.Field -> "${it.name}: ${it.value}"; is ActionPreview.Note -> "(${it.text})" }
            }
        }

    private fun check(vararg expected: String, told: List<String>) = assertEquals(expected.toList(), told)

    @Test fun messagesAndCalls() {
        check("Nachricht an Sam", "Noch nicht gesendet", "Ich komme später.", "An: Sam", "App: Messenger",
            told = told("notification.reply", "message" to "Ich komme später.", "from" to "Sam", "app" to "Messenger", "id" to "n7", risk = "send"))
        check("Antwort senden", "Noch nicht gesendet", "Kennung: n7", "Ja, gern.", told = told("notification.reply", "message" to "Ja, gern.", "id" to "n7", risk = "send"))
        // a call sends nothing
        check("Sam (Mobil) anrufen", "Noch nicht ausgeführt", "Kontakt: Sam (Mobil)", told = told("call.start", "contact" to "Sam (Mobil)", risk = "send"))
    }

    @Test fun whatGetsDeleted() {
        val delete = "Noch nicht gelöscht"
        check("Erinnerung löschen", delete, "Müll", "Wann: morgen um 16:00", "Wiederholt sich: täglich",
            told = told("reminder.delete", "title" to "Müll", "id" to "r1", "at" to "${tomorrow}T16:00", "repeat" to "daily", risk = "delete"))
        check("Erinnerung löschen", delete, "Sport", "Wiederholt sich: Montag, Freitag", told = told("reminder.delete", "title" to "Sport", "days" to JSONArray(listOf("monday", "friday")), risk = "delete"))
        check("Alle offenen Erinnerungen löschen", delete, "Anzahl: 3", told = told("reminder.clear", "count" to 3, risk = "delete"))
        check("Aus dem Gedächtnis löschen", delete, "Mag keinen Koriander", told = told("memory.forget", "fact" to "Mag keinen Koriander", risk = "delete"))
    }

    @Test fun whatGetsDeletedOnTheLists() {
        val delete = "Noch nicht gelöscht"
        check("Liste löschen", delete, "Umzug", "Einträge: 13", "Abschnitte: 2", told = told("list.delete", "list" to "Umzug", "count" to 13, "sections" to 2, risk = "delete"))
        check("Abschnitt löschen", delete, "Rewe", "Liste: Einkauf", "(Die Einträge bleiben auf der Liste.)", told = told("list.delete_section", "list" to "Einkauf", "section" to "Rewe", "items_stay" to 2, risk = "delete"))
        check("Von der Liste löschen", delete, "Milch", "Brot", told = told("list.delete_items", "ids" to JSONArray(listOf("a1b2c3d4", "b1b2c3d4")), "count" to 2, "items" to JSONArray(listOf("Milch", "Brot")), risk = "delete"))
        // what lies below it goes too, and the number says so
        check("Von der Liste löschen", delete, "Zelten", "Anzahl: 4", told = told("list.delete_items", "ids" to JSONArray(listOf("a1b2c3d4")), "count" to 4, "items" to JSONArray(listOf("Zelten")), risk = "delete"))
        check("Von der Liste löschen", delete, "Milch", "Weitere: 12", "Liste: Einkauf", "Abschnitt: Rewe", "Nur erledigte: ja", "Anzahl: 13",
            told = told("list.delete_items", "list" to "Einkauf", "section" to "Rewe", "only_done" to true, "count" to 13, "items" to JSONArray(listOf("Milch")), "more" to 12, risk = "delete"))
    }

    @Test fun whatGetsDeletedAmongTheNotes() {
        val delete = "Noch nicht gelöscht"
        check("Notiz löschen", delete, "Formeln", "Ordner: Schule/Mathe", "Text: Kreis und Kugel",
            told = told("note.delete", "id" to "a1b2c3d4", "title" to "Formeln", "folder" to "Schule/Mathe", "text" to "Kreis und Kugel", risk = "delete"))
        check("Notiz löschen", delete, "Milch", told = told("note.delete", "id" to "a1b2c3d4", "title" to "Milch", "text" to "Milch", risk = "delete"))
        check("Ordner löschen", delete, "Schule", "Notizen: 12", "Unterordner: 2", told = told("note.delete_folder", "folder" to "Schule", "notes" to 12, "folders" to 2, risk = "delete"))
        check("Ordner leeren", delete, "Eingang", "Notizen: 3", "(Der Ordner selbst bleibt.)", told = told("note.delete_folder", "folder" to "Eingang", "notes" to 3, "stays" to true, risk = "delete"))
        check("Schlagworte entfernen", delete, "„alt“ (1 Notiz)", "„Eikauf“ (3 Notizen, 1 Listeneintrag)", "(Notizen und Listeneinträge bleiben.)", told = told("tag.delete", "tags" to JSONArray(listOf("ALT", "eikauf")),
            "used" to JSONArray(listOf(JSONObject().put("tag", "alt").put("notes", 1), JSONObject().put("tag", "Eikauf").put("notes", 3).put("items", 1))), risk = "delete"))
    }

    @Test fun whatGetsDone() {
        val open = "Noch nicht ausgeführt"
        check("Termin eintragen", open, "Zahnarzt", "Tag: morgen", "Uhrzeit: 09:30", "Dauer: 1 Stunde 30 Minuten",
            told = told("calendar.event", "title" to "Zahnarzt", "date" to "$tomorrow", "time" to "09:30", "minutes" to 90))
        check("Ins Gedächtnis aufnehmen", open, "Mag Tee", told = told("memory.remember", "fact" to "Mag Tee"))
        check("Favorit ausführen", open, "Licht aus", told = told("favorite.run", "name" to "Licht aus"))
        check("Folge eintragen", open, "Beispielserie", "Folge: 7", told = told("anime.progress", "title" to "Beispielserie", "episode" to 7))
        check("Anime-Status ändern", open, "Beispielserie", "Status: Pausiert", told = told("anime.status", "title" to "Beispielserie", "status" to "paused"))
        check("Tracker-App aktualisieren", open, told = told("anime.refresh"))
    }

    @Test fun alarms() {
        val open = "Noch nicht ausgeführt"
        check("Wecker ausschalten", open, "Wann: morgen um 07:00", told = told("alarm.dismiss", "time" to "07:00", "at" to "${tomorrow}T07:00", risk = "delete"))
        check("Wecker ausschalten", open, "Uhrzeit: 07:00", told = told("alarm.dismiss", "time" to "07:00", risk = "delete"))
        check("Nächsten Wecker ausschalten", open, "Wann: morgen um 07:00", told = told("alarm.dismiss", "at" to "${tomorrow}T07:00", risk = "delete"))
        check("Wecker ausschalten", open, "Wann: klingelt gerade", "(Falls gerade etwas anderes klingelt, trifft es den nächsten: morgen um 07:00.)",
            told = told("alarm.dismiss", "ringing" to true, "next" to "${tomorrow}T07:00", risk = "delete"))
        check("Wecker ausschalten", open, "Wann: klingelt gerade", "(Falls gerade etwas anderes klingelt, trifft es den nächsten in deiner Uhr-App. Wann der klingelt, weiß ich nicht.)",
            told = told("alarm.dismiss", "ringing" to true, "other_app" to true, risk = "delete"))
    }

    @Test fun aServiceIsNamedWithWhatItGets() = check("Liedtext suchen", "Noch nicht gesendet", "Beispiellied", "(Der Titel geht an genius.com.)",
        "(Dein Ja wird für diesen Dienst gemerkt. Ändern kannst du es in den Einstellungen unter „Fähigkeiten“.)", told = told("lyrics.show", "song" to "Beispiellied", risk = "read", consent = "genius.com"))

    @Test fun whatTheAppDoesNotKnowIsShownWithItsName() {
        check("Aktion ausführen", "Noch nicht gelöscht", "Aktion: files.shred", "path: /tmp/a", "all files: ja", "times: 3, 4",
            told = told("files.shred", "path" to "/tmp/a", "all_files" to true, "times" to JSONArray(listOf(3, 4)), risk = "delete"))
        check("Liste löschen", "Noch nicht gelöscht", "Einkauf", "archive: ja", told = told("list.delete", "list" to "Einkauf", "archive" to true, risk = "delete"))
    }

    /** What cannot be read is shown as it came, rather than not at all. */
    @Test fun valuesOutOfOrderStay() = check("Termin eintragen", "Noch nicht ausgeführt", "Zahnarzt", "Tag: demnächst", "Uhrzeit: früh", "Dauer: lang",
        told = told("calendar.event", "title" to "Zahnarzt", "date" to "demnächst", "time" to "früh", "minutes" to "lang"))

    private data class Action(val id: String, val args: List<String>)

    /** Those the core asks about by itself. A favorite and an online service the phone asks about (`Prepared.Ready`). */
    private val asking: List<Action> = File("../core/modules").walk().filter { it.name == "module.toml" }.flatMap { file ->
        file.readText().split(Regex("(?m)^\\[\\[action]]")).drop(1).filter { action ->
            Regex("(?m)^risk\\s*=\\s*\"(send|delete|pay)\"").containsMatchIn(action) || Regex("(?m)^confirm(_after_results)?\\s*=\\s*true").containsMatchIn(action)
        }.map { action ->
            Action(Regex("(?m)^id\\s*=\\s*\"([a-z_.]+)\"").find(action)!!.groupValues[1], Regex("\\{\\s*name\\s*=\\s*\"([a-z_]+)\"").findAll(action).map { it.groupValues[1] }.toList())
        }
    }.toList()

    @Test fun everyActionTheCoreAsksAboutHasWordsOfItsOwn() {
        assertTrue("read ${asking.size} actions from the core", asking.size >= 15)
        val previews = ActionPreviews(context)
        assertEquals("without words in ActionPreviews", emptyList<String>(), (asking.map { it.id } + "favorite.run" + "lyrics.show").filterNot(previews::knows))
    }

    /** Each argument alone, so that none can hide behind another. [ActionPreview.Field] with the core's own name means the app has no word for it. */
    @Test fun noArgumentGetsLost() {
        asking.forEach { action ->
            action.args.forEach { arg ->
                val lines = preview(action.id, JSONObject().put(arg, "Wert-$arg")).lines
                assertTrue("${action.id}: $arg is not shown", lines.any { it is ActionPreview.Subject && it.text == "Wert-$arg" || it is ActionPreview.Field && it.value.equals("Wert-$arg", ignoreCase = true) })
                assertTrue("${action.id}: $arg has no word", lines.none { it is ActionPreview.Field && it.name == arg })
            }
        }
    }

    @Test fun sinceWhenItWaits() {
        val zone = ZoneId.of("Europe/Berlin")
        val now = LocalDate.of(2026, 12, 24).atTime(15, 0).atZone(zone)
        fun since(at: String) = waitsSince(context, Instant.parse(at), Locale.GERMAN, now)
        assertEquals("14:10", since("2026-12-24T13:10:00Z"))
        assertEquals("gestern, 22:10", since("2026-12-23T21:10:00Z"))
        assertEquals("3. Dez., 08:05", since("2026-12-03T07:05:00Z"))
    }
}
