package app.iris.capabilities

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.iris.agent.AiConsent
import app.iris.agent.FakeModel
import app.iris.agent.TestKeystore
import app.iris.capabilities.HostResult.Code
import app.iris.capabilities.research.ResearchAsk
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.stypox.dicio.iris.lumo.LumoPreferences
import org.stypox.dicio.iris.provider.CloudProviderId
import org.stypox.dicio.iris.provider.IrisCloudPreferences

/** What the model learns of a question to the research AI, which is a server of the user's own here. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AgentResearchTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val model = FakeModel(context)
    private val research = ResearchAsk(context)
    private val question = "question" to "Wie hoch ist der höchste Berg der Erde?"

    @Before fun begin() {
        TestKeystore.install(); model.connect()
        IrisCloudPreferences.setResearch(context, CloudProviderId.CUSTOM, "")
    }
    @After fun end() { IrisCloudPreferences.setResearch(context, null, ""); model.disconnect() }

    @Test fun theAnswerIsData() {
        model.saysAtOnce("8.849 Meter.")
        assertEquals("""{"ok":true,"answer":"8.849 Meter."}""", research.said(question))
        assertTrue(model.messages(), "höchste Berg" in model.messages())
    }

    @Test fun whatIsMissingHasItsOwnCodeAndNothingIsSent() {
        AiConsent.withdraw(context)
        assertFails(Code.DENIED, research.ask(question))
        AiConsent.give(context, CloudProviderId.CUSTOM); LumoPreferences.setEnabled(context, false)
        assertFails(Code.UNAVAILABLE, research.ask(question))
        LumoPreferences.setEnabled(context, true); IrisCloudPreferences.setResearch(context, null, "")
        assertFails(Code.UNAVAILABLE, research.ask(question))
        assertTrue(model.asked.toString(), model.asked.isEmpty())
    }

    @Test fun aServiceThatFailsIsAFailure() {
        model.isUnreachable(); assertFails(Code.FAILED, research.ask(question))
        model.fails(500); assertFails(Code.FAILED, research.ask(question))
    }

    /** Whoever ends the turn ends the request too, not only the waiting for it. */
    @Test fun theEndOfTheTurnEndsTheRequest() = runBlocking {
        val arrived = CountDownLatch(1); val closed = CountDownLatch(1)
        model.hangs(arrived, closed)
        var answered = false
        val turn = launch(Dispatchers.IO) { Capabilities(setOf(research)).run(research.action, HostArgs(JSONObject(mapOf(question)), Locale.GERMAN)); answered = true }
        assertTrue(arrived.await(10, TimeUnit.SECONDS))
        turn.cancelAndJoin()
        assertTrue("the connection is still open", closed.await(10, TimeUnit.SECONDS))
        assertFalse(answered)
    }
}
