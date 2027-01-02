package app.iris.ui

import androidx.test.core.app.ApplicationProvider
import app.iris.agent.FakeModel
import app.iris.assistant.Assistant
import app.iris.capabilities.HiltTestApp
import app.iris.lists.ListFixtures
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Without the model the network knows what is asked for, and there is nothing to do it with. Iris says so in words, not with the name of a function. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = HiltTestApp::class)
class NothingFitsTest {
    private val context = ApplicationProvider.getApplicationContext<HiltTestApp>()
    private val lists = ListFixtures(context)
    private val model = FakeModel(context)

    @Before fun setUp() {
        model.connect(); model.online(false)
        lists.clear(); lists.fill("Milch")
    }
    @After fun tearDown() = model.disconnect()

    private fun check(locale: Locale, expected: String, vararg sentences: String) {
        Locale.setDefault(locale)
        for (said in sentences) {
            val reply = Assistant(context).say(said)
            assertEquals(said, expected, reply.text)
            assertEquals(said, false, reply.ok)
            assertEquals(said, listOf("Milch"), lists.titles())
        }
    }

    @Test fun aRequestWithNothingToDoItWith() {
        check(Locale.GERMAN, "Dazu habe ich nichts gefunden. Sag mir bitte genauer, was du meinst.", "Ja, löschen", "Lösch die Butter")
        check(Locale.ENGLISH, "I found nothing that fits. Please tell me more exactly what you mean.", "Delete the butter")
    }
}
