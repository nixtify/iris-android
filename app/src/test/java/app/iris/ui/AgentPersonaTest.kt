package app.iris.ui

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.iris.agent.FakeModel
import app.iris.assistant.Assistant
import app.iris.persona.Address
import app.iris.persona.Persona
import app.iris.persona.PersonaChoice
import app.iris.persona.PersonaLoss
import app.iris.persona.PersonaSetting
import app.iris.persona.PersonaSetting.Position
import app.iris.persona.Personas
import java.io.File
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

/** The character set in the app is the one the model reads, with the real core and its own characters. None of them is named here. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AgentPersonaTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val model = FakeModel(context)
    private lateinit var assistant: Assistant
    private val personas by lazy { Personas.load(context, "de") }

    @Before fun setUp() { Locale.setDefault(Locale.GERMAN); model.connect(); assistant = Assistant(context) }
    @After fun tearDown() { model.disconnect(); context.getSharedPreferences("iris-persona", Context.MODE_PRIVATE).edit().clear().commit() }

    /** What the model reads before the conversation when the user says something. */
    private fun read(): String {
        model.says("Gern.")
        assertEquals("Gern.", assistant.say("Wie geht es dir heute?").text)
        return model.asked.last().getJSONArray("messages").getJSONObject(0).getString("content")
    }

    private fun assertSpeaks(prompt: String, persona: Persona, address: Address, step: (Int) -> Int) {
        assertTrue(prompt, prompt.contains(persona.text))
        assertTrue(prompt, prompt.contains(personas.addresses.getValue(address)))
        for (dial in persona.dials) dial.steps.forEachIndexed { i, one ->
            if (one.text.isNotEmpty()) assertEquals("${dial.label}: ${one.label}", i == step(dial.default), prompt.contains(one.text))
        }
    }

    @Test fun withoutAChoiceTheStandardCharacterSpeaks() = personas.standard.let { assertSpeaks(read(), it, it.address) { default -> default } }

    /** Every character with every slider away from its default, and the other form of address; from the next message on. */
    @Test fun theChosenCharacterReachesTheModelAsItIsSet() {
        for (persona in personas.all) {
            val address = Address.entries.first { it != persona.address }
            fun other(default: Int) = if (default == 0) 1 else 0
            PersonaChoice.set(context, persona, PersonaSetting(address, persona.dials.associate { it.id to Position(other(it.default), it.label) }))
            assertSpeaks(read(), persona, address, ::other)
        }
    }

    /** After an update a step may be gone: Iris still answers, the default counts, and the page has something to say about it. */
    @Test fun aStepThatIsGoneCostsNoAnswer() {
        val dial = personas.standard.dials.first()
        PersonaChoice.set(context, personas.standard, PersonaSetting(dials = mapOf(dial.id to Position(99, dial.label))))
        assertSpeaks(read(), personas.standard, personas.standard.address) { it }
        assertEquals(listOf(PersonaLoss(PersonaLoss.What.STEP, dial.label)), PersonaChoice.lost(context))
        assertEquals(0, PersonaChoice.request(context).getJSONObject("dials").length())
    }

    /** What the core says about its characters is shown and sent back; nothing in the app may depend on which ones there are. */
    @Test fun noCodeOfTheAppKnowsACharacterOrASliderByName() {
        // "iris" is also the name of the app and stands everywhere
        val ids = personas.all.flatMap { persona -> persona.dials.map { it.id } + persona.id }.filter { it != "iris" }
        assertTrue(ids.toString(), ids.size > 3)
        val code = File("src/main/java").walk().filter { it.extension == "kt" && "uniffi" !in it.path }.toList()
        assertTrue(code.any { it.name == "PersonaScreen.kt" })
        for (file in code) file.readText().let { text -> for (id in ids) assertFalse("${file.name} names $id", text.contains("\"$id\"")) }
    }
}
