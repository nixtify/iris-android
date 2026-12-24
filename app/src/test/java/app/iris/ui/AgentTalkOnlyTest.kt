package app.iris.ui

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.iris.agent.AgentSettings
import app.iris.agent.AiConsent
import app.iris.agent.FakeModel
import app.iris.agent.TestKeystore
import app.iris.assistant.Assistant
import app.iris.skills.localized
import com.anisync.android.R
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.stypox.dicio.iris.memory.MemoryStore
import org.stypox.dicio.iris.provider.CloudBrain
import org.stypox.dicio.iris.provider.CloudProviderId
import org.stypox.dicio.iris.provider.IrisCloudPreferences
import org.stypox.dicio.iris.provider.VeniceModel

/** Lumo and other models without tools take no turn: the phone answers as before, and the user is told why, once. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AgentTalkOnlyTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val model = FakeModel(context)
    private lateinit var assistant: Assistant

    @Before fun setUp() { Locale.setDefault(Locale.GERMAN); model.connect(AgentSettings.Mode.MOSTLY_AI); assistant = Assistant(context) }
    @After fun tearDown() { CloudBrain.lumoForTests = null; model.disconnect() }

    private fun use(provider: CloudProviderId) { IrisCloudPreferences.setProvider(context, provider); AiConsent.give(context, provider) }

    private fun saysOnce(hint: Int) {
        assertEquals(AgentSettings.Mode.LOCAL, AgentSettings.mode(context))
        val text = context.localized(Locale.GERMAN).getString(hint)
        val first = assistant.say("Stell einen Timer auf 5 Minuten")
        assertTrue(first.text, first.text.endsWith(text))
        assertFalse("the hint is for reading", first.spoken.orEmpty().contains(text))
        assertTrue(assistant.lastLogNote(), assistant.lastLogNote().contains("rust core"))
        assertFalse(assistant.say("Stell einen Timer auf 6 Minuten").text.contains(text))
        assertTrue(model.asked.isEmpty())
    }

    @Test fun lumo() { use(CloudProviderId.LUMO); saysOnce(R.string.agent_hint_lumo) }

    @Test fun anEncryptedVeniceModel() {
        use(CloudProviderId.VENICE); IrisCloudPreferences.setVeniceModel(context, VeniceModel("e2ee-example-model", "Beispiel"))
        saysOnce(R.string.agent_hint_e2ee)
    }

    @Test fun aModelWithoutTools() {
        use(CloudProviderId.OPENROUTER); IrisCloudPreferences.setModel(context, "example/model", tools = false)
        saysOnce(R.string.agent_hint_no_tools)
    }

    @Test fun whoAgreedInAnEarlierVersionLearnsWhyTheAiIsQuiet() {
        AiConsent.withdraw(context)
        context.getSharedPreferences("iris-cloud", Context.MODE_PRIVATE).edit().remove("consent-providers").putBoolean("or-consent", true).commit()
        saysOnce(R.string.agent_hint_renewal)
    }

    private fun talksOnly() {
        TestKeystore.install()
        use(CloudProviderId.OPENROUTER); IrisCloudPreferences.setApiKey(context, "openrouter-example-key"); IrisCloudPreferences.setModel(context, "example/model", tools = false)
    }

    private fun sent(index: Int = model.asked.lastIndex) = model.asked[index].getJSONArray("messages").let { all -> List(all.length()) { all.getJSONObject(it).let { m -> m.getString("role") to m.getString("content") } } }

    /** What the phone cannot answer goes to it as a plain question: no tools, no app rules, the conversation so far. */
    @Test fun itStillAnswersQuestions() {
        talksOnly()
        try {
            model.saysAtOnce("**Thomas Edison** gilt als Erfinder der Glühbirne."); model.saysAtOnce("1847.")
            val answer = assistant.say("Wer hat die Glühbirne erfunden?")
            assertTrue(answer.text, answer.text.startsWith("Thomas Edison gilt als Erfinder der Glühbirne."))
            assertFalse(model.asked.single().has("tools"))
            assertEquals(listOf("system", "user"), sent().map { it.first })
            assertEquals("Frage: Wer hat die Glühbirne erfunden?", sent().last().second)
            assertEquals("1847.", assistant.say("Und wann wurde er geboren?").text)
            assertEquals("Wer hat die Glühbirne erfunden?", sent()[1].second)
        } finally { IrisCloudPreferences.clearApiKey(context) }
    }

    /** It has no clock to look at: "wie viele Tage sind es bis Weihnachten" needs today's date. */
    @Test fun itIsToldTheDateTheTimeAndTheZone() {
        talksOnly()
        try {
            model.saysAtOnce("Thomas Edison.")
            assistant.say("Wer hat die Glühbirne erfunden?")
            val today = java.time.LocalDate.now()
            val system = sent().first().second
            assertTrue(system, system.startsWith("Jetzt ist ") && system.contains(today.year.toString()) && system.contains(java.time.ZoneId.systemDefault().id))
            assertTrue(system, Regex("\\d\\d:\\d\\d Uhr").containsMatchIn(system))
        } finally { IrisCloudPreferences.clearApiKey(context) }
    }

    @Test fun aModelOnTheUsersServerWithoutToolsIsAskedLikeThis() {
        IrisCloudPreferences.setCustomTools(context, false)
        model.saysAtOnce("Thomas Edison.")
        assertTrue(assistant.say("Wer hat die Glühbirne erfunden?").text.startsWith("Thomas Edison."))
        assertFalse(model.asked.single().has("tools"))
    }

    @Test fun theMemoryIsBackgroundOfAConversationNotOfAKnowledgeQuestion() {
        talksOnly(); MemoryStore.clear(context); MemoryStore.add(context, "Lieblingsfarbe ist Petrol"); MemoryStore.install(context)
        try {
            model.saysAtOnce("Thomas Edison."); model.saysAtOnce("Das tut mir leid. Was ist denn los?")
            assistant.say("Wer hat die Glühbirne erfunden?")
            assertFalse(sent().toString(), sent().any { it.second.contains("Petrol") })
            assistant.say("Ich fühle mich heute richtig mies")
            assertTrue(sent().toString(), sent().first().second.contains("Petrol"))
            assertFalse("the user's words stay their own message", sent().last().second.contains("Petrol"))
        } finally { MemoryStore.clear(context); IrisCloudPreferences.clearApiKey(context) }
    }

    /** Lumo writes Markdown and names its sources as links; none of it is shown or read out. */
    @Test fun lumosAnswerComesAsPlainText() {
        use(CloudProviderId.LUMO)
        assistant.say("Stell einen Timer auf 5 Minuten") // takes the hint that is shown once
        CloudBrain.lumoForTests = { "## Glühbirne\n\n- **Thomas Edison** gilt als Erfinder.\n- Das Patent stammt von 1880.\n\n[Beispielseite](https://example.org/edison)" }
        val answer = assistant.say("Wer hat die Glühbirne erfunden?")
        for (said in listOf(answer.text, answer.spoken ?: answer.text)) {
            assertTrue(said, said.contains("Thomas Edison gilt als Erfinder."))
            for (mark in listOf("**", "##", "- ", "](", "https://")) assertFalse("$mark in: $said", said.contains(mark))
        }
        // nothing readable is left: said plainly instead of an empty bubble
        CloudBrain.lumoForTests = { " \n" }
        assertEquals("Lumo hat geantwortet, aber ich konnte die Antwort nicht lesen. Frag bitte noch einmal.", assistant.say("Wer hat das Telefon erfunden?").text)
    }

    /** It has no hands: when it claims to have done something, the user is told that nothing happened. */
    @Test fun aClaimToHaveActedIsPutRight() {
        talksOnly()
        try {
            model.saysAtOnce("Erledigt. Ich habe den Wecker gestellt.")
            val answer = assistant.say("Ich fühle mich heute richtig mies")
            assertTrue(answer.text, answer.text.contains("(OpenRouter kann nur antworten. Auf dem Handy ist nichts passiert.)"))
        } finally { IrisCloudPreferences.clearApiKey(context) }
    }

    @Test fun aModelThatCanActNeedsNoHint() {
        model.says("Läuft.")
        assertEquals("Läuft.", assistant.say("Stell einen Timer auf 5 Minuten und setz Milch auf die Liste").text)
    }
}
