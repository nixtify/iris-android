package app.iris.assistant

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.iris.agent.AgentResult
import app.iris.agent.host.HostTurn
import java.io.File
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What the app says after a stop when Iris does not: only what is certain is named as done, and lookups are not named at all. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class DoneWordsTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private fun action(id: String, risk: String?, ok: Boolean?, error: String? = null) = JSONObject().put("id", id).put("args", JSONObject()).putOpt("risk", risk)
        .put("result", JSONObject().putOpt("ok", ok).putOpt("error", error))
    private fun stopped(vararg done: JSONObject, lang: String = "de"): ChatCard.Stopped {
        val answer = JSONObject().put("kind", "stopped").put("done", org.json.JSONArray(done.toList()))
        return DoneWords.stopped((AgentResult.parse(answer) as AgentResult.Stopped).done, HostTurn(context, lang))
    }

    @Test fun whatWorkedIsNamed() {
        val card = stopped(action("timer.set", "act", true), action("list.add", "act", true))
        assertEquals(ChatCard.Stopped("Gestoppt. Schon erledigt:", listOf("Timer gestellt", "Zur Liste hinzugefügt")), card)
        assertEquals("(Gestoppt. Schon erledigt: Timer gestellt, Zur Liste hinzugefügt)", card.told)
        assertEquals(ChatCard.Stopped("Stopped. Already done:", listOf("Timer set")), stopped(action("timer.set", "act", true), lang = "en"))
    }

    @Test fun lookupsAndWhatFailedAreNothing() {
        val nothing = ChatCard.Stopped("Gestoppt, nichts geändert")
        assertEquals(nothing, stopped())
        assertEquals(nothing, stopped(action("calendar.show", "read", true), action("timer.set", "act", false, "denied")))
    }

    /** Nobody said whether it worked, so neither does the app, and "nothing was changed" would be a guess. */
    @Test fun whatNobodyKnowsIsOnlyPossible() {
        assertEquals(ChatCard.Stopped("Gestoppt. Vielleicht noch erledigt:", maybe = listOf("vielleicht: Antwort gesendet")), stopped(action("notification.reply", "send", null)))
        assertEquals(
            ChatCard.Stopped("Gestoppt. Schon erledigt:", listOf("Timer gestellt"), listOf("vielleicht: Antwort gesendet")),
            stopped(action("notification.reply", "send", null), action("timer.set", "act", true)),
        )
    }

    @Test fun atMostFiveAreNamed() {
        assertEquals(null, stopped(*Array(5) { action("list.add", "act", true) }).more)
        val card = stopped(action("call.start", "send", null), *Array(7) { action("list.add", "act", true) })
        assertEquals(Triple(5, 0, "und 3 weitere"), Triple(card.done.size, card.maybe.size, card.more))
    }

    /** A new action of the core fails here until it has a word. */
    @Test fun everyActionThatChangesSomethingHasAWord() {
        val all = File("../core/modules").walk().filter { it.name == "module.toml" }.flatMap { file ->
            fun String.value(key: String) = Regex("(?m)^$key = \"(.*)\"").find(this)?.groupValues?.get(1)
            file.readText().split("[[action]]").drop(1).map { it.value("id")!! to it.value("risk")!! }
        }.toList()
        assertTrue("${all.size}", all.size > 80)
        assertEquals(emptyList<String>(), all.filter { (id, risk) -> risk != "read" && !DoneWords.knows(id) }.map { it.first })
    }
}
