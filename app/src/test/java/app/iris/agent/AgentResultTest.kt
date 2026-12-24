package app.iris.agent

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.iris.agent.host.HostActions
import app.iris.agent.host.HostTurn
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLog
import uniffi.iris_ffi.IrisCore
import uniffi.iris_ffi.NoPointer

/** The modules whose guidance had no room: the app writes their ids to the log, and nobody else hears of it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AgentResultTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val kinds = listOf(
        JSONObject().put("kind", "local"), JSONObject().put("kind", "answer").put("text", "Beispielantwort"),
        JSONObject().put("kind", "confirm").put("id", "q1").put("action", "note.remove"), JSONObject().put("kind", "failed").put("error", "limit"),
    )

    private class Core(private val answer: String) : IrisCore(NoPointer) { override fun agentTurn(request: String) = answer }

    private fun logged(answer: JSONObject): List<String> = runBlocking {
        ShadowLog.clear()
        AgentTurns { AgentParts(Core(answer.toString()), AgentHttp(context), HostActions(context)) }.turn(JSONObject(), HostTurn(context, "de"))
        ShadowLog.getLogs().filter { it.msg.contains("guidance") }.map { it.msg }
    }

    @Test fun everyKindOfResultNamesWhatWasLeftOut() {
        for (kind in kinds) {
            fun with(ids: List<String>) = JSONObject(kind.toString()).put("guidance_left_out", JSONArray(ids))
            assertEquals(listOf("school", "timer"), AgentResult.parse(with(listOf("school", "timer"))).leftOut)
            assertTrue(AgentResult.parse(with(emptyList())).leftOut.isEmpty())
            assertTrue(AgentResult.parse(kind).leftOut.isEmpty())
            assertEquals(listOf("no room for the guidance of school, timer"), logged(with(listOf("school", "timer"))))
            assertTrue("nothing to say", logged(with(emptyList())).isEmpty() && logged(kind).isEmpty())
        }
    }
}
