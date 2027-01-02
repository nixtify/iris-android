package app.iris.capabilities

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.iris.agent.FakeModel
import app.iris.assistant.Assistant
import app.iris.assistant.ChatCard
import app.iris.assistant.StatusKind
import app.iris.assistant.VoiceOutput
import app.iris.local.EntryKind
import app.iris.local.LocalStore
import app.iris.local.Phone.alarms
import app.iris.local.Phone.allowNotifications
import app.iris.local.Phone.exactAlarms
import app.iris.voice.SpeechInput
import com.anisync.android.data.AppSettings
import com.anisync.android.presentation.home.HomeViewModel
import com.anisync.android.presentation.home.Line
import com.anisync.android.presentation.home.Speaker
import java.util.Collections
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.time.Duration.Companion.seconds
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.robolectric.shadows.ShadowLooper

/** A chat with the whole app behind it, a played model, and actions that take as long as the test wants. */
internal class WorkStage {
    val context: Application = ApplicationProvider.getApplicationContext()
    val store = LocalStore(context)
    val shelf = app.iris.notes.NoteFixtures(context)
    val model = FakeModel(context)
    /** What hangs goes on once this opens. */
    var hold = CountDownLatch(1)
    /** The actions that began. */
    val begun: MutableList<String> = Collections.synchronizedList(mutableListOf())
    lateinit var chat: HomeViewModel

    /** The chat with an app to open and a battery to look at. [slow]: the actions that hang. */
    fun open(vararg slow: String) {
        Locale.setDefault(Locale.GERMAN)
        app.iris.work.AppSight.reset() // an app that an earlier test opened does not count
        EntryKind.entries.forEach { kind -> store.all(kind).forEach { store.delete(it.id) } }
        allowNotifications(context); exactAlarms(true)
        Capabilities.forTests = Capabilities(setOf(action("app.open", false, slow), action("battery.show", true, slow)))
        model.connect()
        chat = HomeViewModel(SpeechInput(context), Assistant(context), VoiceOutput(context), context, AppSettings(context))
    }
    fun close() { hold.countDown(); chat.pauseInteraction(); Capabilities.forTests = null; model.disconnect(); store.all().forEach { store.delete(it.id) }; shelf.clear() }

    private fun action(id: String, lookup: Boolean, slow: Array<out String>) = ExampleCapability(id, 60.seconds, endsWithTurn = lookup, opensApp = !lookup) {
        begun += id
        if (id in slow) hold.await()
        HostResult.Ok(if (lookup) JSONObject().put("percent", 80).put("charging", false) else JSONObject(), listOf(ChatCard.Status(StatusKind.CALCULATION, if (lookup) "Akku: 80 %" else "Galerie")), leaves = !lookup)
    }

    /** The test's thread is the main thread, which has to go on working meanwhile. */
    fun until(what: String, done: () -> Boolean) {
        val end = System.nanoTime() + 20_000_000_000
        while (!done() && System.nanoTime() < end) { ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS); Thread.sleep(2) }
        assertTrue("$what: ${said()} begun=$begun asked=${model.asked.size}", done())
    }
    fun goOn(times: Int = 10) = repeat(times) { ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS); Thread.sleep(2) }
    fun quiet() = until("nothing works any more") { chat.lines.none { it.working } }
    /** Sends [text] and waits until [action] has begun. */
    fun starts(text: String, action: String) { chat.send(text); until("$action begins") { action in begun } }

    /** The conversation, a bubble each; the ring is "…" and a card its name. */
    fun said(): List<String> = chat.lines.flatMap { line -> line.said.map { "Iris: $it" } + listOfNotNull(line.text.takeIf { it.isNotBlank() }?.let { who(line) + it }, "…".takeIf { line.working && line.text.isBlank() }) }
    private fun who(line: Line) = if (line.speaker == Speaker.USER) "" else "Iris: "
    fun cards(): List<ChatCard> = chat.lines.flatMap { listOfNotNull(it.card) + it.moreCards }
    fun stopped(): ChatCard.Stopped? = cards().filterIsInstance<ChatCard.Stopped>().singleOrNull()

    /** The timers Iris keeps and the alarms the phone was given. */
    fun timers() = store.all(EntryKind.TIMER).size to alarms(context).size

    companion object {
        const val NOTE = "Zahlencode Fahrradschloss"
        val OPEN = "app_open" to JSONObject().put("app", "Galerie")
        val BATTERY = "battery_show" to JSONObject()
        val TIMER = "timer_set" to JSONObject().put("seconds", 300)
    }
}
