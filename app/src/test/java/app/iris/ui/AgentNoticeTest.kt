package app.iris.ui

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.iris.agent.AgentSettings
import app.iris.agent.AgentSettings.Mode
import app.iris.agent.AiConsent
import app.iris.agent.AiMode
import app.iris.agent.FakeModel
import app.iris.assistant.Assistant
import app.iris.assistant.Remedy
import app.iris.assistant.Reply
import app.iris.local.EntryKind
import app.iris.local.LocalStore
import java.util.Locale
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
import org.stypox.dicio.iris.provider.IrisCloudPreferences

/** "Only AI" when the online AI does not answer: what the user is told, who answers instead, and what helps. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AgentNoticeTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val store = LocalStore(context)
    private val model = FakeModel(context)
    private lateinit var assistant: Assistant

    @Before fun setUp() {
        Locale.setDefault(Locale.GERMAN)
        EntryKind.entries.forEach { kind -> store.all(kind).forEach { store.delete(it.id) } }
        // as on a new install: nobody chose a mode
        model.connect()
        IrisCloudPreferences.forget(context, "ai-mode")
        assistant = Assistant(context)
    }
    @After fun tearDown() = model.disconnect()

    private fun list() = store.all(EntryKind.LIST_ITEM).map { it.title }
    private val offline = "Kein Internet. Diese Antwort kommt vom Handy."
    private val unreachable = "Dein KI-Server ist gerade nicht erreichbar. Diese Antwort kommt vom Handy."

    private fun assertHeard(notice: String?, reply: Reply) {
        assertEquals(notice, reply.notice)
        assertFalse("the notice is its own line", notice != null && reply.text.contains(notice))
    }

    @Test fun aNewInstallAsksTheModelEverythingOnceItMay() {
        assertEquals(Mode.ONLY_AI, AgentSettings.mode(context))
        model.says("Ist an.")
        val reply = assistant.say("Taschenlampe an")
        assertEquals("Ist an.", reply.text)
        assertNull(reply.notice)
    }

    @Test fun offlineThePhoneAnswersAndSaysSoOnceAloud() {
        model.online(false)
        val first = assistant.say("Setz Brot auf die Einkaufsliste")
        assertHeard(offline, first)
        assertTrue(first.spoken, first.spoken!!.startsWith(offline))
        val second = assistant.say("Setz Milch auf die Einkaufsliste")
        assertHeard(offline, second)
        assertFalse(second.spoken.orEmpty(), second.spoken.orEmpty().contains(offline))
        assertEquals(setOf("Brot", "Milch"), list().toSet())
        assertTrue(model.asked.isEmpty())
        // the model answered in between, so the next time is news again
        model.online(true); model.says("Gern.")
        assertNull(assistant.say("Danke dir, das war gut so.").notice)
        model.online(false)
        assertTrue(assistant.say("Setz Eier auf die Einkaufsliste").spoken!!.startsWith(offline))
    }

    @Test fun aWifiWithoutInternetIsNoInternet() {
        model.online(true, checked = false)
        assertHeard(offline, assistant.say("Setz Brot auf die Einkaufsliste"))
        assertTrue(model.asked.isEmpty())
    }

    @Test fun withInternetItIsTheServerThatCannotBeReached() {
        model.isUnreachable()
        val reply = assistant.say("Setz Brot auf die Einkaufsliste")
        assertHeard(unreachable, reply)
        assertEquals(listOf("Brot"), list())
    }

    /** Nothing was done and the phone does not step in: the reason, the way to the setting, and the same words can be sent again. */
    @Test fun aRejectedKeyLeadsToTheSetting() {
        model.fails(401)
        val reply = assistant.say("Setz Brot auf die Einkaufsliste")
        assertEquals("Dein KI-Server hat den Schlüssel abgelehnt. Prüfe ihn unter Einstellungen, KI-Assistent.", reply.text)
        assertEquals(Remedy.AI_SETTINGS, reply.remedy)
        assertTrue(reply.retry && !reply.ok)
        assertTrue(list().isEmpty())
    }

    @Test fun everyFailureSaysWhatHelps() {
        fun failing(status: Int): Reply { model.fails(status); return assistant.say("Setz Brot auf die Einkaufsliste") }
        failing(402).let { assertTrue(it.text, it.text.contains("Lade es dort auf")); assertEquals(Remedy.AI_SETTINGS, it.remedy) }
        failing(429).let { assertTrue(it.text, it.text.contains("gleich noch einmal")); assertNull(it.remedy) }
        // a server that cannot do tools says so in its own way
        for (status in listOf(400, 404)) failing(status).let { assertTrue(it.text, it.text.contains("„Modell kann Werkzeuge benutzen“")); assertEquals(Remedy.AI_SETTINGS, it.remedy) }
        assertTrue(list().isEmpty())
    }

    @Test fun withoutAYesNothingGoesOnlineInAnyMode() {
        AiConsent.withdraw(context)
        for (mode in AiMode.choices) {
            AiMode.choose(context, mode)
            for (sentence in listOf("Timer für 5 Minuten", "Wer hat die Glühbirne erfunden?", "Setz Brot auf die Einkaufsliste und erzähl mir etwas über Vulkane")) {
                assertNull("$mode: the phone is all there is, so there is nothing to explain", assistant.say(sentence).notice)
            }
        }
        assertTrue(model.asked.isEmpty())
    }
}
