package app.iris.capabilities

import android.app.Application
import app.iris.assistant.Assistant
import app.iris.capabilities.WorkStage.Companion.BATTERY
import app.iris.core.CoreBridge
import app.iris.history.KeptHistory
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.stypox.dicio.iris.memory.ConversationLog
import org.stypox.dicio.iris.memory.SharedTurns
import org.stypox.dicio.iris.memory.Turn

/** What the user says into a running turn is kept too: between the question and its answer, for the chat and for the model. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AgentKeptInterjectionTest {
    private val stage = WorkStage()

    @After fun tearDown() {
        ConversationLog.clear(stage.context); ConversationLog.setEnabled(stage.context, false)
        stage.close()
    }

    private fun kept() = runBlocking {
        val history = KeptHistory.of(stage.context)
        val talk = history.talkBefore(null) ?: return@runBlocking emptyList()
        history.page(talk.id, null, 50).messages.map { it.byUser to it.text }
    }

    @Test fun itIsKeptWithItsQuestion() = with(stage) {
        open("battery.show")
        model.calls(BATTERY)
        starts("Wie voll ist der Akku?", "battery.show")
        chat.send("Und sag es kurz")
        goOn()
        model.says("80 Prozent.")
        hold.countDown(); quiet()
        val all = listOf(true to "Wie voll ist der Akku?", true to "Und sag es kurz", false to "80 Prozent.")
        until("all of it is written: ${kept()}") { kept() == all }

        // after a restart the model reads it from there
        CoreBridge.reset()
        model.says("Gern.")
        runBlocking { Assistant(context).respond("Danke") }
        val next = model.messages()
        assertTrue(next, listOf("Akku?", "Und sag es kurz", "80 Prozent.", "Danke").map(next::indexOf).let { it == it.sorted() && it.first() >= 0 })
        assertEquals(all, kept().take(3))
    }

    @Test fun whatWasDeletedDuringATurnDoesNotComeBack() = with(stage) {
        open("battery.show")
        ConversationLog.setEnabled(context, true); ConversationLog.clear(context); SharedTurns.clear()
        model.calls(BATTERY)
        starts("Wie voll ist der Akku?", "battery.show")
        chat.send("Und sag es kurz")
        goOn()
        assertTrue(runBlocking { KeptHistory.of(context).deleteAll() })
        model.says("80 Prozent.")
        hold.countDown(); quiet()
        goOn()
        assertEquals(emptyList<Pair<Boolean, String>>(), kept())
        assertEquals(0, ConversationLog.read(context).size)
        assertEquals(emptyList<Turn>(), SharedTurns.recent())
    }
}
