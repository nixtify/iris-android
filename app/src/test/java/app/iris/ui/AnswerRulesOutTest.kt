package app.iris.ui

import android.Manifest
import android.content.Intent
import android.provider.ContactsContract
import androidx.test.core.app.ApplicationProvider
import app.iris.agent.FakeModel
import app.iris.agent.host.FakeContacts
import app.iris.assistant.Assistant
import app.iris.capabilities.HiltTestApp
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver

/**
 * "Nicht die erste" must never call the first one. The app asks these questions itself, and without the model only the network hears the
 * answer, which takes it for "die erste"; the core says that something is ruled out. Nobody and nothing here is real.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = HiltTestApp::class)
class AnswerRulesOutTest {
    private val context = ApplicationProvider.getApplicationContext<HiltTestApp>()
    private val model = FakeModel(context)

    @Before fun setUp() {
        Locale.setDefault(Locale.GERMAN)
        shadowOf(context).grantPermissions(Manifest.permission.READ_CONTACTS, Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)
        val mobile = ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE; val work = ContactsContract.CommonDataKinds.Phone.TYPE_WORK
        ShadowContentResolver.registerProviderInternal(ContactsContract.AUTHORITY,
            FakeContacts(Triple("Anna Beispiel", "0151 1", mobile), Triple("Anna Beispiel", "030 2", work), Triple("Ben Muster", "030 3", mobile)))
        model.connect(); model.online(false)
    }
    @After fun tearDown() = model.disconnect()

    /** What was opened since the last look: the phone app with a number, or the map with a place. */
    private fun opened(): List<String> = generateSequence<Intent> { shadowOf(context).nextStartedActivity }.map { it.data?.schemeSpecificPart.orEmpty() }.toList()

    /** Says [request], which makes Iris ask, then [answer]; the question, the reply to the answer, and what was opened. */
    private fun answered(request: String, answer: String): Triple<String, String, List<String>> {
        val assistant = Assistant(context)
        val question = assistant.say(request).text
        assertEquals("$request is only asked about", emptyList<String>(), opened())
        return Triple(question, assistant.say(answer).text, opened())
    }

    @Test fun theNumberRuledOutIsNotCalled() {
        for (no in listOf("Nicht die erste", "Die erste nicht", "Nein, nicht die erste", "Nicht die Nummer 1", "Nicht Mobil", "nicht die zweite", "Alle außer der ersten", "Ohne die erste", "Nicht Mobil, sondern Arbeit", "Ruf Anna nicht an")) {
            val (question, reply, opened) = answered("Ruf Anna an", no)
            assertTrue(question, question.startsWith("Welche Nummer"))
            // two numbers, one ruled out: the other one is not called by itself either
            assertEquals(no, emptyList<String>() to true, opened to reply.startsWith("Welche meinst du?"))
        }
        for ((yes, number) in listOf("die erste" to "0151 1", "Arbeit" to "030 2")) assertEquals(yes, listOf(number), answered("Ruf Anna an", yes).third)
    }

    /** With a "no" in it, the one it leaves is asked about first. */
    @Test fun aNoWithAChoiceIsAskedAbout() {
        val assistant = Assistant(context)
        assistant.say("Ruf Anna an")
        assertEquals("Soll ich Anna Beispiel (Arbeit) anrufen?", assistant.say("Nein, die zweite").text)
        assertEquals(emptyList<String>(), opened())
        assistant.say("Ja")
        assertEquals(listOf("030 2"), opened())
    }

    @Test fun theQuestionStaysOpen() {
        val assistant = Assistant(context)
        assistant.say("Ruf Anna an"); assistant.say("Nicht die erste")
        assistant.say("Die zweite")
        assertEquals(listOf("030 2"), opened())
    }

    @Test fun aPersonAPlaceAnAppOrADayRuledOutIsAskedForAgain() {
        for ((request, answers) in mapOf(
            "Rufe an" to listOf("Nicht Ben", "Nein, nicht Ben", "Ben nicht"), "Navigiere mich" to listOf("Nicht nach Köln", "Nein, nicht nach Köln"),
            "Öffne eine App" to listOf("Nicht den Kalender"), "Trag einen Termin ein" to listOf("Nicht morgen", "Morgen nicht"),
        )) for (no in answers) {
            val (question, reply, opened) = answered(request, no)
            assertEquals("$request, $no", emptyList<String>() to question, opened to reply)
        }
        assertEquals(listOf("030 3"), answered("Rufe an", "Ben").third)
        assertEquals("Zu welcher Uhrzeit?", answered("Trag einen Termin ein", "Morgen").second)
    }

    /** "Nicht" in the user's own words is a part of them. */
    @Test fun aFactKeepsItsNot() {
        val reply = answered("Merke dir", "Anna mag keine Nüsse").second
        assertTrue(reply, "Anna mag keine Nüsse" in reply)
    }

    @Test fun nothingIsDoneAgainThatShallNot() {
        for ((then, again) in listOf("Nochmal" to 1, "Nicht nochmal" to 0, "Mach das nicht nochmal" to 0, "Nein, nicht Ben" to 0, "Und nicht Anna" to 0)) {
            val assistant = Assistant(context)
            assistant.say("Ruf Ben an")
            assertEquals(listOf("030 3"), opened())
            assistant.say(then)
            assertEquals(then, again, opened().size)
        }
    }

    /** Without an open question it is a request, which the network hears with the last one in mind: "nicht nach Bonn" is a way to Bonn. */
    @Test fun aRequestRuledOutIsNotCarriedOut() {
        for ((before, first) in listOf("Navigiere nach Köln" to "Köln", "Ruf Ben an" to "030 3")) {
            for (no in listOf("Nicht nach Bonn", "Bitte nicht nach Bonn", "Und bitte nicht nach Bonn", "Ruf Anna nicht an", "Öffne nicht die Kamera")) {
                val assistant = Assistant(context)
                val done = assistant.say(before)
                assertTrue("$first: ${done.text} (${assistant.lastLogNote()})", opened().single().endsWith(first))
                val reply = assistant.say(no).text
                assertEquals("$before, $no: $reply", emptyList<String>(), opened())
            }
        }
        val assistant = Assistant(context)
        assistant.say("Navigiere nach Köln"); opened()
        assistant.say("Und nach Bonn")
        assertTrue(opened().single().endsWith("Bonn"))
    }

    /** The core leaves these unmarked, because the "yes" could be all that is meant. */
    @Test fun aYesWithANotIsNoChoice() {
        for (no in listOf("Ja, aber nicht Arbeit", "Ja, aber nicht Mobil", "Ja, aber nicht die erste", "Ja, nur nicht Arbeit", "Ja, aber nicht Garage")) {
            val (_, reply, opened) = answered("Ruf Anna an", no)
            assertEquals(no, emptyList<String>() to true, opened to reply.startsWith("Welche meinst du?"))
        }
    }

    /** When the network is not sure either, what is ruled out is not offered: a "yes" or a tap would do it. */
    @Test fun anUnsureRequestRuledOutIsNotOffered() {
        for (no in listOf("Fahr nicht hin", "Bitte nicht den Kalender", "Bonn nicht", "Nicht Anna und Bonn")) {
            val assistant = Assistant(context)
            val reply = assistant.say(no)
            assertEquals("$no: ${reply.text}, ${assistant.lastLogNote()}", emptyList<Any>() to true, reply.suggestions to reply.text.isNotBlank())
            assistant.say("Ja")
            assertEquals(no, emptyList<String>(), opened())
        }
        assertEquals("Navigation starten", Assistant(context).say("Fahr jetzt hin").suggestions.firstOrNull()?.display)
    }

    /** The "not" of a fact is a part of it, also in a whole request. */
    @Test fun aRequestKeepsTheNotOfItsWords() {
        val reply = Assistant(context).say("Merk dir, Anna mag das nicht").text
        assertTrue(reply, "Anna mag das nicht" in reply)
    }
}
