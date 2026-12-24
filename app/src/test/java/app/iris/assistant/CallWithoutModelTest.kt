package app.iris.assistant

import android.Manifest
import android.content.Intent
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Phone
import androidx.test.core.app.ApplicationProvider
import app.iris.agent.host.FakeContacts
import app.iris.capabilities.HiltTestApp
import app.iris.core.CoreBridge
import app.iris.ui.say
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver

/** "Ruf ... an" without the model, with the right to call: nobody is called whom the user did not name. Invented people. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = HiltTestApp::class)
class CallWithoutModelTest {
    private val context = ApplicationProvider.getApplicationContext<HiltTestApp>()
    private lateinit var iris: Assistant

    @Before fun begin() {
        Locale.setDefault(Locale.GERMAN)
        shadowOf(context).grantPermissions(Manifest.permission.READ_CONTACTS, Manifest.permission.CALL_PHONE)
    }
    @After fun end() = CoreBridge.reset()

    /** A new conversation on a phone with these contacts, each with a mobile number unless it says otherwise. */
    private fun phoneOf(vararg people: Pair<String, String>, home: Set<String> = emptySet()) {
        CoreBridge.reset()
        ShadowContentResolver.registerProviderInternal(ContactsContract.AUTHORITY,
            FakeContacts(*people.map { (name, number) -> Triple(name, number, if (number in home) Phone.TYPE_HOME else Phone.TYPE_MOBILE) }.toTypedArray()))
        iris = Assistant(context)
    }
    private fun omas() { phoneOf("Oma Erika" to ERIKA, "Oma Erika" to ERIKA_HOME, "Oma Else" to ELSE, home = setOf(ERIKA_HOME)); calls("Ruf Oma an", null) }

    /** Says [text]; exactly [number] is called, or nobody. The answer. */
    private fun calls(text: String, number: String?): String {
        val answer = iris.say(text).text
        val started = shadowOf(context).nextStartedActivity
        assertEquals("$text: $answer", number, started?.data?.schemeSpecificPart)
        if (number != null) assertEquals(Intent.ACTION_CALL, started.action)
        assertNull(shadowOf(context).nextStartedActivity)
        return answer
    }

    @Test fun `a name that only sounds alike is asked about`() {
        for ((name, said) in listOf("Hanna Muster" to "Anna", "Martin Beispiel" to "Martina", "Dr. Bauer" to "Dr. Brauer", "Taxi 2" to "Taxi 1")) {
            phoneOf(name to ELSE)
            assertEquals("Soll ich $name (Mobil) anrufen?", calls("Ruf $said an", null))
            calls("ja", ELSE)
        }
    }

    @Test fun `the question about one contact stands in the chat, not only its card`() {
        phoneOf("Hanna Muster" to ELSE)
        iris.say("Ruf Anna an").run { assertEquals(listOf("Hanna Muster"), (card as ChatCard.Contacts).entries.map { it.name }); assertEquals(false, quiet) }
    }

    @Test fun `a word that begins like the label is not the name`() {
        for ((name, said) in listOf("Mobilfunk Muster" to "Mobilfunkladen", "Privatpraxis Beispiel" to "Privatschule")) {
            phoneOf(name to ERIKA_HOME, home = if (name.startsWith("Privat")) setOf(ERIKA_HOME) else emptySet())
            val answer = calls("Ruf $said an", null)
            assertEquals(said, true, answer.startsWith("Soll ich $name (") || said in answer)
        }
    }

    @Test fun `a number that is a place and another name is asked about`() {
        for (said in listOf("die 1", "eins", "Nummer 1")) {
            phoneOf("Taxi 2" to ERIKA, "Taxi 1" to ELSE); calls("Ruf Taxi an", null)
            assertEquals(said, "Welche Nummer soll ich wählen? 1: Taxi 2 (Mobil), 2: Taxi 1 (Mobil).", calls(said, null))
            calls("Taxi 1", ELSE)
        }
    }

    @Test fun `the name itself is called at once`() {
        for ((name, said) in listOf("Oma Erika" to "Oma", "Oma Erika" to "meine Oma", "Dr. Bauer" to "Dr. Bauer", "Hans-Peter Muster" to "Hans Peter")) { phoneOf(name to ELSE); calls("Ruf $said an", ELSE) }
    }

    @Test fun `another name is no yes to the question`() {
        for (said in listOf("Anna", "Else", "ja, Anna", "Hanna Beispiel")) {
            phoneOf("Hanna Muster" to ELSE); calls("Ruf Anna an", null)
            assertEquals(said, "Soll ich Hanna Muster (Mobil) anrufen?", calls(said, null))
        }
        for (said in listOf("nein", "nein, Anna", "nicht Hanna")) { phoneOf("Hanna Muster" to ELSE); calls("Ruf Anna an", null); calls(said, null); calls("ja", null) }
        for (said in listOf("Hanna", "ja, Hanna", "genau")) { phoneOf("Hanna Muster" to ELSE); calls("Ruf Anna an", null); calls(said, ELSE) }
    }

    @Test fun `of several numbers the one that name and label say is called`() {
        for ((said, number) in listOf("Else mobil" to ELSE, "die mobile von Else" to ELSE, "Else" to ELSE, "die private" to ERIKA_HOME, "die zweite" to ERIKA_HOME, "die letzte" to ELSE)) { omas(); calls(said, number) }
        phoneOf("Hanna Muster" to ERIKA, "Anna Beispiel" to ELSE); calls("Ruf Anna an", null); calls("Anna", ELSE)
    }

    @Test fun `an answer that fits two numbers leaves these two`() {
        omas(); assertEquals("Welche Nummer soll ich wählen? 1: Oma Erika (Mobil), 2: Oma Else (Mobil).", calls("mobil", null)); calls("die zweite", ELSE)
        omas(); assertEquals("Welche Nummer soll ich wählen? 1: Oma Erika (Mobil), 2: Oma Erika (Privat).", calls("Oma Erika", null)); calls("privat", ERIKA_HOME)
    }

    @Test fun `a no ends the question which number`() {
        for (said in listOf("nein", "nee", "keine davon", "nein danke")) { omas(); assertEquals(said, "Abgebrochen.", calls(said, null)); calls("ja", null) }
        for (said in listOf("Sam", "die vierte", "Else privat", "nicht Else", "ja, aber nicht Else")) { omas(); assertEquals(said, "Welche meinst du? Sag zum Beispiel „die zweite“.", calls(said, null)) }
    }

    @Test fun `later the list can still be picked from, by the same rules`() {
        omas(); calls("Wie spät ist es?", null); calls("Else mobil", ELSE)
        omas(); calls("Wie spät ist es?", null); calls("mobil", null); calls("die zweite", ELSE)
    }

    private companion object { const val ERIKA = "0151 1111111"; const val ERIKA_HOME = "030 1111112"; const val ELSE = "0151 2222222" }
}
