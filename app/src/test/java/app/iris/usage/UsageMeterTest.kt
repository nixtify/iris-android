package app.iris.usage

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.iris.agent.AiConsent
import app.iris.agent.FakeModel
import app.iris.ui.ChatStage
import java.io.File
import java.time.LocalDate
import java.util.TimeZone
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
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
import org.stypox.dicio.iris.provider.CloudBrain
import org.stypox.dicio.iris.provider.CloudProviderId
import org.stypox.dicio.iris.provider.IrisCloudPreferences

/** From the model's answer through the real core to what the settings show. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class UsageMeterTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val stage = ChatStage()
    private val model: FakeModel get() = stage.model
    private val zone = TimeZone.getDefault()

    @Before fun setUp() { stage.open(); runBlocking { UsageMeter.settled(); UsageMeter.clear(context) }; ModelPrices.resetForTests(context) }
    @After fun tearDown() { TimeZone.setDefault(zone); IrisCloudPreferences.setResearch(context, null, ""); stage.close() }

    private fun took(input: Int, output: Int, usd: Double? = null) = JSONObject().put("usage", JSONObject().put("prompt_tokens", input).put("completion_tokens", output))
        .apply { usd?.let { put("cost", JSONObject().put("usd", it).put("diem", 0)) } }
    private fun usage(): UsageOverview = runBlocking { UsageMeter.settled() }.let { UsageMeter.overview(context) }

    @Test fun aRequestWithItsRounds() = with(stage) {
        model.took = took(1_000, 20, 0.25)
        model.calls("note_list" to JSONObject()); model.says("Eine Notiz."); say("Welche Notizen habe ich?")
        val usage = usage()
        assertEquals(listOf(Source(Use.ASSISTANT, CloudProviderId.CUSTOM, "example-model") to Sums(1, 2_000, 40, 0.5)), usage.today.lines)
        assertEquals(usage.today, usage.month)
        val last = usage.last!!
        assertEquals(2, last.spent.rounds)
        assertTrue(last.spent.parts.toString(), last.spent.parts.keys.containsAll(listOf(Part.TOOLS, Part.RESULTS, Part.OTHER)))
        // sums only: nothing of what was said
        assertFalse("Notiz" in File(context.noBackupFilesDir, "iris-usage.json").readText())
    }

    @Test fun sumsOlderThanTheMonthCanStillBeDeleted() {
        val now = LocalDate.now()
        UsageLog(File(context.noBackupFilesDir, "iris-usage.json")).add(now.minusDays(40), Source(Use.ASSISTANT, CloudProviderId.CUSTOM, "example-model"), Sums(1, 100, 10))
        val usage = usage()
        assertEquals(Period(), usage.month); assertFalse(usage.empty)
        runBlocking { UsageMeter.clear(context) }
        assertTrue(usage().empty)
        assertFalse(File(context.noBackupFilesDir, "iris-usage.json").exists())
    }

    @Test fun aTickGoesOnWithTheRequestThatAsked() = with(stage) {
        model.took = took(1_000, 20, 0.25)
        asksToDelete()
        val asked = usage().today.total
        assertEquals(1, asked.requests)
        model.says("Ist gelöscht."); chat.confirmQuestion(question!!.id)
        until("she says so") { texts.last() == "Ist gelöscht." }; quiet()
        val usage = usage()
        assertEquals(asked.copy(input = asked.input + 1_000, output = asked.output + 20, named = asked.named + 0.25), usage.today.total)
        assertEquals("the last request is both", usage.today.total, usage.last!!.sums)
    }

    @Test fun whatNobodyNamedIsUnknown() = with(stage) {
        model.says("Paris."); say("Was ist die Hauptstadt von Frankreich?")
        assertEquals(Sums(1, noTokens = 1, noCost = 1), usage().today.total)
        // tokens without a price, then with one from the list
        model.took = took(1_000_000, 0)
        model.says("Rom."); say("Und von Italien?")
        assertEquals(Sums(2, 1_000_000, noTokens = 1, noCost = 2), usage().today.total)
        ModelPrices.learn(context, CloudProviderId.CUSTOM, "example-model", ModelPrice(2.0, 8.0))
        model.says("Wien."); say("Und von Österreich?")
        assertEquals(Sums(3, 2_000_000, listed = 2.0, noTokens = 1, noCost = 2), usage().today.total)
    }

    @Test fun whatThePhoneAnswersCostsNothing() = with(stage) {
        model.online(false); say("Wie spät ist es?")
        assertTrue(usage().empty)
    }

    @Test fun researchHasItsOwnLine() {
        model.took = took(300, 50, 0.1); model.saysAtOnce("8.849 Meter.")
        IrisCloudPreferences.setResearch(context, CloudProviderId.CUSTOM, "strong-model")
        AiConsent.give(context, CloudProviderId.CUSTOM, AiConsent.Use.RESEARCH)
        runBlocking { CloudBrain.research(context, "Wie hoch ist der höchste Berg der Erde?", "de") }
        model.fails(500); runCatching { runBlocking { CloudBrain.research(context, "Wie tief ist der tiefste See?", "de") } }
        assertEquals(listOf(Source(Use.RESEARCH, CloudProviderId.CUSTOM, "strong-model") to Sums(2, 300, 50, 0.1, noTokens = 1, noCost = 1)), usage().today.lines)
        assertNull("the last request is the assistant's", usage().last)
    }

    /** The same moment is another day elsewhere; what was counted stays on the day it had. */
    @Test fun anotherTimeZoneMayHaveAnotherDay() = with(stage) {
        model.took = took(100, 1, 0.1)
        TimeZone.setDefault(TimeZone.getTimeZone("Pacific/Kiritimati")); model.says("Ja."); say("Bist du da?"); usage()
        TimeZone.setDefault(TimeZone.getTimeZone("Pacific/Pago_Pago")); model.says("Ja."); say("Bist du noch da?")
        assertEquals("25 hours apart: never the same day", 1, usage().today.total.requests)
        assertTrue(usage().month.total.requests in 1..2)
    }

    @Test fun deletingLeavesNothing() = with(stage) {
        model.took = took(100, 1, 0.1); model.says("Ja."); say("Bist du da?")
        assertFalse(usage().empty)
        runBlocking { UsageMeter.clear(context) }
        assertTrue(usage().empty)
        assertFalse(File(context.noBackupFilesDir, "iris-usage.json").exists())
    }
}
