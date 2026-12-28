package app.iris.ui

import android.Manifest
import android.app.Application
import android.content.Intent
import android.provider.ContactsContract
import androidx.test.core.app.ApplicationProvider
import app.iris.agent.AgentSettings
import app.iris.agent.FakeModel
import app.iris.agent.host.FakeContacts
import app.iris.assistant.Assistant
import app.iris.capabilities.HiltTestApp
import app.iris.lists.ListFixtures
import app.iris.local.EntryKind
import app.iris.local.LocalStore
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver
import org.stypox.dicio.iris.provider.IrisCloudPreferences
import org.stypox.dicio.iris.weather.WeatherStore

/** "Replace names and places", off and on, from the sentence to what the model is sent and what comes back. Invented people and places. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = HiltTestApp::class)
class AgentHiddenNamesTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val store = LocalStore(context)
    private val lists = ListFixtures(context)
    private val model = FakeModel(context)
    private lateinit var assistant: Assistant

    @Before fun setUp() {
        Locale.setDefault(Locale.GERMAN)
        EntryKind.entries.forEach { kind -> store.all(kind).forEach { store.delete(it.id) } }; shelf.clear()
        ShadowContentResolver.registerProviderInternal(ContactsContract.AUTHORITY, FakeContacts(Triple("Erika Beispiel", "0151 5550001", ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE)))
        shadowOf(context).grantPermissions(Manifest.permission.READ_CONTACTS)
        WeatherStore.prefs(context).edit().putString("default-city", "Beispielheim")
            .putString("payload", JSONArray().put(JSONObject().put("location", "Musterstadt").put("timestamp", System.currentTimeMillis() / 1000)).toString()).commit()
        model.connect()
        assistant = Assistant(context)
    }
    @After fun tearDown() {
        model.disconnect()
        WeatherStore.prefs(context).edit().clear().commit()
        shadowOf(context).denyPermissions(Manifest.permission.READ_CONTACTS)
    }

    private fun sent() = model.asked.joinToString { it.toString() }
    private val shelf = app.iris.notes.NoteFixtures(context)
    private fun list() = lists.titles()

    @Test fun offTheModelReadsTheNamesAsTheyAre() {
        assertFalse("off is what a new installation has", IrisCloudPreferences.hideNames(context))
        model.says("Gern.")
        assistant.say("Erika Beispiel aus Musterstadt hat die Nummer 0151 5550001, merk dir das kurz")
        for (word in listOf("Erika Beispiel", "Musterstadt", "0151 5550001")) assertTrue(sent(), word in sent())
        assertFalse(sent(), "[Kontakt" in sent() || "[Ort" in sent())
    }

    @Test fun onTheModelReadsPlaceholdersAndTheUserTheNames() {
        IrisCloudPreferences.setHideNames(context, true)
        model.calls("note_create" to JSONObject().put("title", "Geschenk für [Kontakt 1]").put("text", "Geschenk für [Kontakt 1] in [Ort 1]"))
        model.says("Notiert: ein Geschenk für [Kontakt 1].")
        assertEquals("Notiert: ein Geschenk für Erika Beispiel.", assistant.say("Notiere ein Geschenk für Erika Beispiel in Musterstadt, Nummer 0151 5550001").text)
        assertEquals("what is kept has the real names", "Geschenk für Erika Beispiel" to "Geschenk für Erika Beispiel in Musterstadt", shelf.book.all().notes.single().let { it.title to it.text })
        // the conversation goes along with the next request, and the place the user set by hand is one too
        model.says("Schön dort.")
        assistant.say("Wie ist es in Beispielheim?")
        assertEquals(3, model.asked.size)
        assertTrue(model.messages(), "[Kontakt 1]" in model.messages() && "[Ort 2]" in model.messages())
        for (word in listOf("Erika", "Beispiel", "Musterstadt", "5550001")) assertFalse("$word: ${sent()}", word in sent())
    }

    @Test fun theRightContactIsCalled() {
        IrisCloudPreferences.setHideNames(context, true)
        model.calls("call_start" to JSONObject().put("contact", "[Kontakt 1]"))
        val question = assistant.say("Ruf Erika Beispiel an")
        assertTrue(question.told, "Erika Beispiel" in question.told)
        model.decides("yes", "call.start"); model.says("Ich rufe [Kontakt 1] an.")
        assertEquals("Ich rufe Erika Beispiel an.", assistant.say("Ja, ruf Erika Beispiel an").text)
        val started = generateSequence { shadowOf(context).nextStartedActivity }.first { it.action == Intent.ACTION_DIAL || it.action == Intent.ACTION_CALL }
        assertEquals("0151 5550001", started.data?.schemeSpecificPart)
        assertFalse(sent(), "Erika" in sent())
    }

    /** The turn after a tick has no request of the app's own, so what the model reads there is what the core still knows to hide. */
    @Test fun aTickSendsNoNamesEither() {
        IrisCloudPreferences.setHideNames(context, true)
        model.calls("note_create" to JSONObject().put("title", "Geschenk für [Kontakt 1] in [Ort 1]").put("text", "Geschenk für [Kontakt 1] in [Ort 1]")); model.says("Notiert.")
        assistant.say("Notiere ein Geschenk für Erika Beispiel in Musterstadt")
        val due = app.iris.agent.Due(context).apply { add("Geschenk für Erika Beispiel in Musterstadt") }
        model.calls("reminder_delete" to JSONObject().put("title", "Geschenk für [Kontakt 1] in [Ort 1]"))
        val question = assistant.say("Lösch die Erinnerung zu Erika Beispiel")
        assertTrue(question.told, "Geschenk für Erika Beispiel in Musterstadt" in question.told)
        model.says("Die Erinnerung für [Kontakt 1] ist weg.")
        val tick = assistant.confirm(assistant.openQuestions.value.single().question.id)!!
        assertEquals("Die Erinnerung für Erika Beispiel ist weg.", assistant.answering { respond(tick)!! }.text)
        assertEquals(emptyList<String>(), due.texts().toList())
        assertTrue(model.messages(), "[Kontakt 1]" in model.messages())
        for (word in listOf("Erika", "Musterstadt")) assertFalse("$word: ${sent()}", word in sent())
    }

    /** Tidying up asks the model without the core. While names are replaced it rests, and the core's agent takes "Ordne meine Listen". */
    @Test fun tidyingUpSendsNoNames() {
        IrisCloudPreferences.setHideNames(context, true)
        model.calls("list_add" to ListFixtures.added("Einkauf", "Geschenk für [Kontakt 1]")); model.says("Steht drauf.")
        assistant.say("Setz ein Geschenk für Erika Beispiel auf die Einkaufsliste")
        assertEquals(listOf("Geschenk für Erika Beispiel"), list())
        model.asked.clear()
        model.says("Da ist nur eine.")
        assertEquals("Da ist nur eine.", assistant.say("Ordne meine Listen").text)
        assertEquals(1, model.asked.size)
        assertFalse(sent(), "Erika" in sent())
    }

    /** Where the phone writes the entry itself, the model is not asked about it at all. */
    @Test fun aNewEntryOfThePhoneIsNotTidiedUp() {
        model.connect(AgentSettings.Mode.BALANCED); assistant = Assistant(context)
        IrisCloudPreferences.setHideNames(context, true)
        assistant.say("Setz Geschenk für Erika Beispiel auf die Einkaufsliste")
        assertEquals(listOf("Geschenk für Erika Beispiel"), list())
        assertTrue(sent(), model.asked.isEmpty())
        // off, it is, as before
        IrisCloudPreferences.setHideNames(context, false)
        model.saysAtOnce("[]")
        assistant.say("Erinnere mich morgen um 9 Uhr an Kuchen für Erika Beispiel")
        assertTrue(sent(), "Erika Beispiel" in sent())
    }

    /** The settings say so: without the permission Iris knows no names. The rest is still replaced. */
    @Test fun withoutTheContactsOnlyPlacesAndNumbersAreReplaced() {
        shadowOf(context).denyPermissions(Manifest.permission.READ_CONTACTS)
        IrisCloudPreferences.setHideNames(context, true)
        model.says("Gern.")
        assistant.say("Erika Beispiel aus Musterstadt hat die Nummer 0151 5550001, merk dir das kurz")
        assertTrue(sent(), "Erika Beispiel" in sent())
        assertFalse(sent(), "Musterstadt" in sent() || "5550001" in sent())
    }
}
