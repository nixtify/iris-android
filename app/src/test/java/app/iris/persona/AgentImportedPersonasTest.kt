package app.iris.persona

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.iris.persona.ImportedExamples.juno
import app.iris.persona.ImportedExamples.keep
import app.iris.persona.PersonaSetting.Position
import com.anisync.android.R
import java.io.File
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** What the app keeps of an imported character, and that the real core has it after a restart. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AgentImportedPersonasTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val files get() = File(context.filesDir, "characters").list().orEmpty().toList()

    @Before fun setUp() = ImportedExamples.clear(context)
    @After fun tearDown() = ImportedExamples.clear(context)

    private fun personas() = Personas.load(context, "de")
    private fun ids() = personas().all.filter { it.imported }.map { it.id }
    private fun turn(id: String, step: Int) = personas().get(id)!!.let { PersonaChoice.set(context, it, PersonaSetting(dials = mapOf("tempo" to Position(step, "Tempo")))) }
    private fun assertSent(expected: String) = assertEquals(JSONObject(expected).toString(), PersonaChoice.request(context).toString())

    @Test fun lookingAtACharacterKeepsNothing() {
        val seen = ImportedPersonas.check(juno()) as PersonaCheck.Fine
        assertEquals(setOf("de", "en"), seen.languages.keys)
        assertEquals("You are Juno, a lively assistant.", seen.languages.getValue("en").text)
        assertEquals(emptyList<String>(), files); assertEquals(emptyList<String>(), ids())
    }

    @Test fun aKeptOneIsThereAfterARestartAndDoesNotSpeakByItself() {
        keep(context, juno()); keep(context, juno("nova", "Nova"))
        assertEquals(listOf("juno", "nova"), ids())
        assertSent("{}")
        PersonaChoice.choose(context, personas().get("nova")!!)
        // the first thing after the start is a request, before any page was opened
        ImportedPersonas.restart()
        assertSent("""{"id":"nova","dials":{}}""")
        assertEquals("nova", PersonaChoice.speaker(context, personas()).id)
    }

    /** A slider keeps its place when it has as many steps as before, whatever they say now. */
    @Test fun replacingKeepsAPositionThatStillMeansTheSame() {
        keep(context, juno()); turn("juno", 2)
        keep(context, juno(german = "Du bist Juno und sprichst leiser."))
        assertSent("""{"id":"juno","dials":{"tempo":2}}""")
        keep(context, juno(steps = listOf("Ruhig", "Munter", "Flott", "Hastig")))
        assertSent("""{"id":"juno","dials":{}}""")
        assertEquals(listOf("juno.json"), files)
        assertEquals("nothing an update took away", emptyList<PersonaLoss>(), PersonaChoice.lost(context))
    }

    @Test fun deletingTheOneThatSpeaksHandsOverToTheStandard() {
        keep(context, juno()); turn("juno", 2)
        ImportedPersonas.delete(context, "juno")
        PersonaChoice.settle(context, personas())
        assertSent("{}")
        assertEquals(emptyList<String>(), files); assertEquals(emptyList<String>(), ids())
        assertEquals("the user did it, so there is no notice", emptyList<PersonaLoss>(), PersonaChoice.lost(context))
        // the same one again begins on its defaults
        keep(context, juno())
        assertEquals(PersonaSetting(), PersonaChoice.setting(context, "juno"))
    }

    /** What the page shows of the standard character after that has to be in the request. */
    @Test fun theStandardTakesOverWithWhatItWasSetTo() {
        val standard = personas().standard
        PersonaChoice.set(context, standard, PersonaSetting(Address.FORMAL))
        keep(context, juno()); turn("juno", 2)
        ImportedPersonas.delete(context, "juno")
        assertSent("""{"id":"${standard.id}","address":"formal","dials":{}}""")
    }

    /** An update can ship a character with the id of an imported one. */
    @Test fun aShippedCharacterGoesBeforeAnImportedOneWithItsId() {
        val shipped = personas().all.first { it != personas().standard }
        PersonaChoice.choose(context, shipped)
        File(context.filesDir, "characters").mkdirs()
        File(context.filesDir, "characters/${shipped.id}.json").writeText(JSONObject().put("id", shipped.id).put("name", "Juno").put("source", juno(shipped.id)).toString())
        ImportedPersonas.restart()
        val now = personas()
        assertEquals("Juno", now.broken.single().stored.name)
        assertEquals(shipped, PersonaChoice.speaker(context, now))
        assertNull(PersonaChoice.broken(context, now))
        assertSent("""{"id":"${shipped.id}","dials":{}}""")
    }

    @Test fun oneTheCoreNoLongerTakesStaysChosenWhileTheStandardSpeaks() {
        val standard = personas().standard
        PersonaChoice.set(context, standard, PersonaSetting(Address.FORMAL))
        keep(context, juno()); keep(context, juno("nova", "Nova")); turn("juno", 2)
        ImportedExamples.spoil(context, "juno")
        // what the page shows for the standard character is what the model gets
        assertSent("""{"id":"${standard.id}","address":"formal","dials":{}}""")
        val now = personas()
        PersonaChoice.settle(context, now)
        assertEquals(listOf("nova"), ids())
        val broken = PersonaChoice.broken(context, now)!!
        assertEquals("Juno" to PersonaFault("address", "address"), broken.stored.name to broken.faults.single())
        assertEquals(standard, PersonaChoice.speaker(context, now))
        assertEquals(emptyList<PersonaLoss>(), PersonaChoice.lost(context))
        // a new version of its text brings it back; nobody knows any more how many steps it had
        keep(context, juno())
        assertSent("""{"id":"juno","dials":{}}""")
        assertNull(PersonaChoice.broken(context, personas()))
    }

    @Test fun aFileThatIsNoLongerWholeCanStillBeDeleted() {
        keep(context, juno())
        File(context.filesDir, "characters/juno.json").writeText("{\"id\":")
        ImportedPersonas.restart()
        assertEquals("juno", personas().broken.single().stored.name)
        ImportedPersonas.delete(context, "juno")
        assertEquals(emptyList<BrokenPersona>(), personas().broken)
    }

    /** The number is the core's, the app only stops before it. */
    @Test fun theCoreTakesAsManyAsTheAppLetsIn() {
        repeat(ImportedPersonas.MAX) { keep(context, juno("juno-$it")) }
        assertEquals(ImportedPersonas.MAX, ids().size)
        keep(context, juno("last"))
        assertEquals(listOf("too_many"), personas().broken.single().faults.map { it.reason })
    }

    /** Whoever fills in the template starts from something that works, in both languages of the app. */
    @Test fun theTemplateCanBeImported() {
        for (language in listOf("de", "en")) {
            RuntimeEnvironment.setQualifiers(language)
            val template = context.resources.openRawResource(R.raw.persona_template).bufferedReader().use { it.readText() }
            val seen = ImportedPersonas.check(template)
            assertTrue("$language: $seen", seen is PersonaCheck.Fine && language in seen.languages && seen.languages.getValue(language).dials.size == 1)
        }
    }

    @Test fun whatChangesIsFoundPieceByPiece() {
        fun german(source: String) = (ImportedPersonas.check(source) as PersonaCheck.Fine).languages.getValue("de")
        val before = german(juno())
        fun kinds(now: Persona?) = partChanges(before, now).map { it.kind }
        val (same, changed, new, removed) = listOf(PartChange.Kind.SAME, PartChange.Kind.CHANGED, PartChange.Kind.NEW, PartChange.Kind.REMOVED)
        assertEquals(listOf(same, same, same, same), kinds(before))
        assertEquals(listOf(changed, same, same, same), kinds(german(juno(german = "Du bist Juno."))))
        // a default that moves changes two steps; the example hangs on the last one
        assertEquals(listOf(same, changed, changed, same), kinds(german(juno(default = 0))))
        assertEquals(listOf(same, same, same, changed, new), kinds(german(juno(steps = listOf("Ruhig", "Munter", "Flott", "Hastig")))))
        assertEquals(listOf(same, same, changed, removed), kinds(german(juno(steps = listOf("Ruhig", "Munter")))))
        assertEquals(List(4) { removed }, kinds(null))
    }
}
