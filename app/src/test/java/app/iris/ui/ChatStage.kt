package app.iris.ui

import android.app.Application
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import app.iris.agent.AgentResult.Question
import app.iris.agent.FakeModel
import app.iris.assistant.Assistant
import app.iris.assistant.VoiceOutput
import app.iris.core.CoreBridge
import app.iris.history.ChatHistory
import app.iris.history.NoHistory
import app.iris.history.NoTopics
import app.iris.history.Topics
import app.iris.local.EntryKind
import app.iris.local.LocalEntry
import app.iris.local.LocalStore
import app.iris.ui.preview.PanelPhase
import app.iris.ui.preview.PanelQuestion
import app.iris.voice.SpeechInput
import com.anisync.android.data.AppSettings
import com.anisync.android.presentation.home.HomeViewModel
import java.util.Locale
import java.util.concurrent.TimeUnit
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.robolectric.shadows.ShadowLooper

/** One chat with the whole app behind it, a played model, and one reminder that can be deleted. */
internal class ChatStage(private val history: ChatHistory = NoHistory, private val topics: Topics = NoTopics) {
    val context: Application = ApplicationProvider.getApplicationContext()
    val store = LocalStore(context)
    val shelf = app.iris.notes.NoteFixtures(context)
    val due = app.iris.agent.Due(context)
    val model = FakeModel(context)
    lateinit var assistant: Assistant
    lateinit var chat: HomeViewModel
    private val screens = ViewModelStore()

    fun open() {
        Locale.setDefault(Locale.GERMAN)
        EntryKind.entries.forEach { kind -> store.all(kind).forEach { store.delete(it.id) } }; shelf.clear()
        due.add(NOTE)
        model.connect()
        assistant = Assistant(context)
        chat = window("chat")
    }
    fun close() { screens.clear(); model.disconnect(); CoreBridge.clockForTests = null; store.all().forEach { store.delete(it.id) }; shelf.clear() }

    /** For the core, which lets a question lapse after ten. */
    fun elevenMinutesPass() { val now = (CoreBridge.clockForTests?.invoke() ?: System.currentTimeMillis()) + 11 * 60_000; CoreBridge.clockForTests = { now } }

    fun window(name: String) = HomeViewModel(SpeechInput(context), assistant, VoiceOutput(context), context, AppSettings(context), history, topics).also { screens.put(name, it) }

    /** What the panel of the chat shows. */
    val panel: PanelQuestion? get() = chat.preview.value
    val question: Question? get() = panel?.question
    val phase: PanelPhase? get() = panel?.phase
    /** What stands in the chat after the user's last line. */
    val texts: List<String> get() = chat.lines.map { it.text }
    fun reminders() = due.texts().toList()
    /** What the core has open. */
    fun openInCore() = JSONArray(CoreBridge.openConfirmations() ?: "[]").length()

    /** The test's thread is the main thread, which has to go on working meanwhile. */
    fun until(what: String, done: () -> Boolean) {
        val end = System.nanoTime() + 20_000_000_000
        while (!done() && System.nanoTime() < end) { ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS); Thread.sleep(2) }
        assertTrue("$what: $phase ${question?.action} lines=${chat.lines.map { "${it.speaker} ${it.text} working=${it.working}" }}", done())
    }
    fun goOn() = repeat(10) { ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS); Thread.sleep(2) }
    fun quiet() = until("nothing works any more") { chat.lines.none { it.working } }

    /** Sends [text] and waits for the answer. */
    fun say(text: String) { chat.send(text); quiet() }

    /** The user wants the reminder gone, and the panel asks. */
    fun asksToDelete() {
        model.calls("reminder_delete" to due.named(NOTE))
        say("Lösch die Erinnerung mit dem Fahrradschloss")
        assertEquals("reminder.delete" to PanelPhase.ASKED, question?.action to phase)
    }

    companion object { const val NOTE = "Zahlencode Fahrradschloss" }
}
