package app.iris.ui

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.iris.agent.FakeModel
import app.iris.assistant.Assistant
import app.iris.capabilities.HiltTestApp
import app.iris.core.CoreBridge
import app.iris.history.KeptHistory
import java.util.Locale
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What is kept of the conversation: what the chat reads again, and what of it the model is told. All texts are invented. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = HiltTestApp::class)
class AgentKeptHistoryTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val model = FakeModel(context)
    private lateinit var assistant: Assistant

    @Before fun setUp() {
        Locale.setDefault(Locale.GERMAN)
        model.connect()
        assistant = Assistant(context)
    }
    @After fun tearDown() = model.disconnect()

    private fun history() = KeptHistory.of(context)

    private fun shown() = runBlocking {
        val talk = history().talkBefore(null) ?: return@runBlocking emptyList()
        history().page(talk.id, null, 50).messages.map { it.byUser to it.text }
    }

    @Test fun whatWasSaidIsStillThereAfterARestart() {
        model.says("Petrol ist schön.")
        assistant.say("Meine Lieblingsfarbe ist Petrol")
        CoreBridge.reset()
        assistant = Assistant(context)
        model.says("Petrol.")
        assistant.say("Welche Farbe war das?")
        assertTrue(model.messages(), "Petrol ist schön." in model.messages() && "Meine Lieblingsfarbe ist Petrol" in model.messages())
        assertEquals(
            listOf(true to "Meine Lieblingsfarbe ist Petrol", false to "Petrol ist schön.", true to "Welche Farbe war das?", false to "Petrol."),
            shown(),
        )
    }

    /** What names something personal and was answered by the phone is shown again and never sent. */
    @Test fun aPrivateLineOfThePhoneStaysOnIt() {
        model.isUnreachable()
        assertTrue(assistant.say("Erinnere mich um fünf an den Aktenschrank").ok)
        model.says("Gern.")
        assistant.say("Danke dir")
        assertFalse(model.messages(), "Aktenschrank" in model.messages())
        assertTrue(shown().toString(), shown().any { (byUser, text) -> byUser && "Aktenschrank" in text })
    }

    @Test fun afterDeletingThereIsNothingToTellOrShow() {
        model.says("Acht.")
        assistant.say("Eine Zahl mit Zebra")
        assertTrue(runBlocking { history().deleteAll() })
        assertNull(runBlocking { history().talkBefore(null) })
        model.says("Weiß ich nicht.")
        assistant.say("Was war das?")
        assertFalse(model.messages(), "Zebra" in model.messages())
    }
}
