package app.iris.persona

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.iris.persona.ExamplePersonas.juno
import app.iris.persona.ExamplePersonas.mara
import app.iris.persona.ExamplePersonas.persona
import app.iris.persona.ExamplePersonas.speed
import app.iris.persona.ExamplePersonas.step
import app.iris.persona.ExamplePersonas.warmth
import app.iris.persona.PersonaLoss.What
import app.iris.persona.PersonaSetting.Position
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What the app keeps of the user's choice, and what becomes of it when an update takes something away. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AgentPersonaChoiceTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val both = ExamplePersonas.of(juno, mara)

    @After fun tearDown() { context.getSharedPreferences("iris-persona", Context.MODE_PRIVATE).edit().clear().commit() }

    private fun Personas.named(id: String) = get(id)!!
    private fun set(personas: Personas, id: String, address: Address? = null, vararg dials: Pair<String, Int>) =
        PersonaChoice.set(context, personas.named(id), PersonaSetting(address, dials.associate { (dial, step) -> dial to Position(step, personas.named(id).dials.first { it.id == dial }.label) }))
    private fun assertSent(expected: String) = assertEquals(JSONObject(expected).toString(), PersonaChoice.request(context).toString())

    @Test fun beforeAnybodyChoseTheCoreDecides() {
        assertSent("{}")
        assertEquals("juno", PersonaChoice.speaker(context, both).id)
    }

    @Test fun onlyWhatDiffersFromTheCharacterIsKept() {
        set(both, "mara", Address.INFORMAL, "speed" to 0, "warmth" to 0)
        assertSent("""{"id":"mara","address":"informal","dials":{"speed":0}}""")
        // back on its own defaults nothing is left, and a later version may change them
        set(both, "mara", Address.FORMAL, "speed" to 1)
        assertSent("""{"id":"mara","dials":{}}""")
        assertEquals(PersonaSetting(), PersonaChoice.setting(context, "mara"))
    }

    @Test fun eachCharacterKeepsItsOwnSettings() {
        set(both, "juno", null, "speed" to 2)
        set(both, "mara", null, "speed" to 0)
        PersonaChoice.choose(context, both.named("juno"))
        assertSent("""{"id":"juno","dials":{"speed":2}}""")
        PersonaChoice.choose(context, both.named("mara"))
        assertSent("""{"id":"mara","dials":{"speed":0}}""")
    }

    @Test fun aStepThatIsGoneStandsOnTheDefaultAndIsNamedOnce() {
        set(both, "juno", Address.FORMAL, "speed" to 2)
        val shorter = ExamplePersonas.of(persona("juno", "Juno", ExamplePersonas.dial("speed", "Tempo", 0, step("Ruhig"), step("Munter"))))
        repeat(2) { PersonaChoice.settle(context, shorter) }
        assertEquals(listOf(PersonaLoss(What.STEP, "Tempo")), PersonaChoice.lost(context))
        assertSent("""{"id":"juno","address":"formal","dials":{}}""")
        PersonaChoice.lossSeen(context); PersonaChoice.settle(context, shorter)
        assertEquals(emptyList<PersonaLoss>(), PersonaChoice.lost(context))
    }

    /** The character no longer has a word for the slider; what it was called when the user moved it is kept with it. */
    @Test fun aSliderThatIsGoneIsStillNamed() {
        set(both, "mara", null, "speed" to 2, "warmth" to 1)
        PersonaChoice.settle(context, ExamplePersonas.of(juno, persona("mara", "Mara", speed, address = "formal")))
        assertEquals(listOf(PersonaLoss(What.DIAL, "Wärme")), PersonaChoice.lost(context))
        assertSent("""{"id":"mara","dials":{"speed":2}}""")
    }

    /** The standard one speaks then, as the user had set it, and both the lost character and a lost step of the other are named. */
    @Test fun aCharacterThatIsGoneHandsOverToTheStandard() {
        val withWarmth = ExamplePersonas.of(persona("juno", "Juno", speed, warmth), mara)
        set(withWarmth, "juno", null, "speed" to 0, "warmth" to 1)
        set(withWarmth, "mara", null, "speed" to 0)
        PersonaChoice.settle(context, ExamplePersonas.of(juno))
        assertEquals(listOf(PersonaLoss(What.CHARACTER, "Mara"), PersonaLoss(What.DIAL, "Wärme")), PersonaChoice.lost(context))
        assertEquals(mapOf("speed" to Position(0, "Tempo")), PersonaChoice.setting(context, "juno").dials)
        assertEquals("juno", PersonaChoice.speaker(context, ExamplePersonas.of(juno)).id)
        assertSent("""{"id":"juno","dials":{"speed":0}}""")
    }

    /** What the page shows for the standard character is what the model gets, also when nothing of its own is lost. */
    @Test fun theStandardThatTakesOverIsSentAsThePageShowsIt() {
        for ((address, dials) in listOf(Address.FORMAL to mapOf("speed" to 2), Address.FORMAL to emptyMap(), null to mapOf("speed" to 2))) {
            set(both, "juno", address, *dials.toList().toTypedArray())
            PersonaChoice.choose(context, both.named("mara"))
            PersonaChoice.settle(context, ExamplePersonas.of(juno))
            val page = PersonaChoice.setting(context, PersonaChoice.speaker(context, ExamplePersonas.of(juno)).id)
            assertEquals(address, page.address)
            assertEquals(dials, page.dials.mapValues { it.value.step })
            val sent = PersonaChoice.request(context)
            assertEquals(address?.id.orEmpty(), sent.optString("address"))
            assertEquals(JSONObject(dials).toString(), sent.getJSONObject("dials").toString())
        }
    }

    /** Nobody is chosen then, so the next request asks for nothing the core lacks, and the notice does not come back. */
    @Test fun aCharacterThatIsGoneIsNamedOnce() {
        set(both, "mara", null, "speed" to 0)
        PersonaChoice.settle(context, ExamplePersonas.of(juno))
        assertSent("{}")
        PersonaChoice.lossSeen(context); PersonaChoice.settle(context, ExamplePersonas.of(juno))
        assertEquals(emptyList<PersonaLoss>(), PersonaChoice.lost(context))
    }
}
