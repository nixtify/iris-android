package app.iris.capabilities

import android.app.Application
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import app.iris.agent.AgentHttp
import app.iris.agent.AgentParts
import app.iris.agent.AgentSettings
import app.iris.agent.AgentTurns
import app.iris.agent.FakeModel
import app.iris.agent.host.HostActions
import app.iris.agent.host.HostTurn
import app.iris.agent.host.TurnView
import app.iris.assistant.Assistant
import app.iris.assistant.ChatCard
import app.iris.assistant.StatusKind
import app.iris.assistant.VoiceOutput
import app.iris.capabilities.lyrics.LyricsShow
import app.iris.core.AndroidPhone
import app.iris.core.CoreBridge
import app.iris.core.WatchedPhone
import app.iris.skills.OnlineConsent
import app.iris.skills.OnlineLookup
import app.iris.skills.OnlineService
import app.iris.voice.SpeechInput
import com.anisync.android.data.AppSettings
import com.anisync.android.presentation.home.HomeViewModel
import com.anisync.android.presentation.home.Speaker
import java.util.Collections
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import uniffi.iris_ffi.IrisCore

/**
 * The user ends a line while the phone still works on it and sends the next one, in the chat as the app runs it: with the model and without.
 * The capabilities are invented and hang in a call that cannot be cancelled, for longer than any test here waits.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AgentStopTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val model = FakeModel(context)
    private var hang = CountDownLatch(1)
    /** What began, by the action's id and its arguments' values. */
    private val begun: MutableList<String> = Collections.synchronizedList(mutableListOf())
    private lateinit var chat: HomeViewModel
    private lateinit var assistant: Assistant

    @Before fun begin() = Locale.setDefault(Locale.GERMAN)
    @After fun end() { hang.countDown(); Capabilities.forTests = null; OnlineLookup.clientForTests = null; model.disconnect() }

    private fun lookup(action: String, vararg data: Pair<String, Any>, hangs: (Int) -> Boolean = { true }) = example(action, true, 60.seconds, data.toMap(), hangs = hangs)
    private fun effect(action: String, limit: Duration = 60.seconds, leaves: Boolean = false) = example(action, false, limit, emptyMap(), leaves) { true }
    private fun example(action: String, ends: Boolean, limit: Duration, data: Map<String, Any>, leaves: Boolean = false, hangs: (Int) -> Boolean) =
        ExampleCapability(action, limit, endsWithTurn = ends) { args ->
            val times = synchronized(begun) { begun += action + args.text("app")?.let { " $it" }.orEmpty(); begun.count { it.startsWith(action) } }
            if (hangs(times)) hang.await()
            HostResult.Ok(JSONObject(data), listOf(ChatCard.Status(StatusKind.CALCULATION, action)), leaves)
        }

    /** The chat with these capabilities; [ai]: the model answers, otherwise the phone alone. */
    private fun open(ai: Boolean, vararg capabilities: Capability) {
        Capabilities.forTests = Capabilities(capabilities.toSet())
        if (ai) model.connect() else CoreBridge.reset()
        assistant = Assistant(context)
        chat = HomeViewModel(SpeechInput(context), assistant, VoiceOutput(context), context, AppSettings(context))
    }

    /** The lyrics service was agreed to and does not answer; counted down once it was asked. */
    private fun slowInternet(): CountDownLatch {
        OnlineConsent.set(context, OnlineService.LYRICS, true)
        val asked = CountDownLatch(1)
        OnlineLookup.clientForTests = OkHttpClient.Builder().addInterceptor { chain -> asked.countDown(); hang.await(); chain.proceed(chain.request()) }.build()
        return asked
    }

    /** Lets the main thread work until [done]; false when that takes longer than twenty seconds, a third of what a lookup here may take. */
    private fun until(done: () -> Boolean): Boolean {
        val end = System.currentTimeMillis() + 20_000
        while (!done() && System.currentTimeMillis() < end) { ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS); Thread.sleep(5) }
        return done()
    }
    /** Time enough for the next line to begin, if it does not wait. */
    private fun work(seconds: Int) { val end = System.currentTimeMillis() + seconds * 1000; until { System.currentTimeMillis() >= end } }
    private fun ask(text: String, vararg starts: String) {
        chat.send(text)
        val began = until { begun.containsAll(starts.toList()) }
        assertTrue("$begun", began)
    }
    /** The user ends the work, and with a model that takes more than the next line: that would belong to it ([AgentInterjectTest]). */
    private fun endAndSend(text: String) { chat.pauseInteraction(); chat.send(text) }
    /** What the last line says, or shows where the card says it all. */
    private fun answer(): String {
        until { chat.lines.last().let { it.speaker == Speaker.IRIS && !it.working } }
        return chat.lines.last().let { line -> line.text.ifBlank { (line.card as? ChatCard.Status)?.title ?: "nothing: " + chat.lines.map { it.text } } }
    }

    // with the model

    @Test fun aHangingLookupEndsAndTheNextLineIsAnsweredAtOnce() {
        open(ai = true, lookup("battery.show"))
        model.calls("battery_show" to JSONObject()); model.says("Paris.")
        ask("Wie voll ist der Akku?", "battery.show")
        endAndSend("Was ist die Hauptstadt von Frankreich?")
        assertEquals("Paris.", answer())
        assertEquals("the ended turn asks the model nothing more", 2, model.asked.size)
        assertTrue("no card of the ended turn", chat.lines.last().card == null)
    }

    @Test fun twoLookupsAtTheSameTimeBothEndAndTheNextTurnIsNotTouched() {
        open(ai = true, lookup("battery.show", "percent" to 80, "charging" to false) { it == 1 }, lookup("calculator.compute"))
        model.calls("battery_show" to JSONObject(), "calculator_compute" to JSONObject().put("expression", "5*7"))
        ask("Wie voll ist der Akku und was ist 5 mal 7?", "battery.show", "calculator.compute")
        model.calls("battery_show" to JSONObject()); model.says("80 Prozent.")
        endAndSend("Nur der Akku bitte")
        assertEquals("80 Prozent.", answer())
        assertEquals(80, model.results().single().getInt("percent"))
    }

    @Test fun whatChangesSomethingIsFinishedOnceAndTheNextTurnWaits() {
        open(ai = true, effect("app.open"))
        model.calls("app_open" to JSONObject().put("app", "Galerie")); model.says("Paris.")
        ask("Öffne die Galerie", "app.open Galerie")
        endAndSend("Was ist die Hauptstadt von Frankreich?")
        work(seconds = 1)
        assertTrue("the next turn waits", model.asked.size == 1 && chat.lines.last().working)
        hang.countDown()
        assertEquals("Paris.", answer())
        assertEquals(listOf("app.open Galerie"), begun.toList())
    }

    @Test fun whatChangesSomethingAndHangsEndsAtItsLimit() {
        open(ai = true, effect("app.open", 500.milliseconds))
        model.calls("app_open" to JSONObject().put("app", "Galerie")); model.says("Paris.")
        ask("Öffne die Galerie", "app.open Galerie")
        endAndSend("Was ist die Hauptstadt von Frankreich?")
        assertEquals("Paris.", answer())
    }

    @Test fun afterTheEndOfTheTurnNoFurtherActionBegins() {
        open(ai = true, effect("app.open"))
        model.calls("app_open" to JSONObject().put("app", "Galerie"), "app_open" to JSONObject().put("app", "Kamera")); model.says("Paris.")
        ask("Öffne die Galerie und die Kamera", "app.open Galerie")
        endAndSend("Was ist die Hauptstadt von Frankreich?")
        ShadowLooper.idleMainLooper(300, TimeUnit.MILLISECONDS)
        hang.countDown()
        assertEquals("Paris.", answer())
        assertEquals(listOf("app.open Galerie"), begun.toList())
    }

    /** The gallery covers the chat, and that ends the turn. The torch was asked for in the same breath and still comes on; a lookup nobody reads does not begin. */
    @Test fun whatWasAskedForWithAnAppIsDoneAlthoughTheAppCoversTheChat() {
        openTheGalleryAndMore()
        chat.pauseInteraction(covered = true)
        ShadowLooper.idleMainLooper(300, TimeUnit.MILLISECONDS)
        hang.countDown()
        assertTrue("$begun", until { "flashlight.set" in begun })
        chat.send("Was ist die Hauptstadt von Frankreich?")
        assertEquals("Paris.", answer())
        assertEquals(listOf("app.open Galerie", "flashlight.set"), begun.toList())
    }

    /** The user ends it, at once or after the app came: then nothing further begins, opened app or not. */
    @Test fun whatWasAskedForWithAnAppIsNotDoneOnceTheUserEndsTheTurn() {
        for (covered in listOf(false, true)) {
            openTheGalleryAndMore()
            if (covered) chat.pauseInteraction(covered = true)
            endAndSend("Was ist die Hauptstadt von Frankreich?")
            ShadowLooper.idleMainLooper(300, TimeUnit.MILLISECONDS)
            hang.countDown()
            assertEquals("Paris.", answer())
            assertEquals("covered: $covered", listOf("app.open Galerie"), begun.toList())
            hang = CountDownLatch(1); begun.clear()
        }
    }

    private fun openTheGalleryAndMore() {
        shadowOf(context.packageManager).setSystemFeature(PackageManager.FEATURE_CAMERA_FLASH, true)
        open(ai = true, effect("app.open", leaves = true), effect("flashlight.set"), lookup("battery.show"))
        model.calls("app_open" to JSONObject().put("app", "Galerie"), "flashlight_set" to JSONObject().put("on", true), "battery_show" to JSONObject()); model.says("Paris.")
        ask("Öffne die Galerie, mach die Taschenlampe an und sag mir den Akkustand", "app.open Galerie")
    }

    @Test fun aHangingSearchForLyricsEndsToo() {
        open(ai = true, LyricsShow(context)); val asked = slowInternet()
        model.calls("lyrics_show" to JSONObject().put("song", "Beispiellied")); model.says("Paris.")
        chat.send("Zeig mir den Text von Beispiellied")
        assertTrue(until { asked.count == 0L })
        endAndSend("Was ist die Hauptstadt von Frankreich?")
        assertEquals("Paris.", answer())
    }

    /** What takes the screen no longer shows its card in the line that follows. */
    @Test fun aTurnThatIsOverBeginsAndShowsNothing() {
        val seen = mutableListOf<ChatCard>()
        val actions = HostActions(context, capabilities = lazyOf(Capabilities(setOf(effect("app.open"), lookup("battery.show") { false }))))
        val turn = HostTurn(context, "de", object : TurnView {
            override fun status(text: String?) = Unit
            override fun leaving(card: ChatCard) { seen += card }
        })
        actions.turn = turn
        assertTrue(JSONObject(actions.call("battery.show", "{}")).getBoolean("ok"))
        turn.stop()
        for (action in listOf("battery.show", "app.open")) assertEquals(action, """{"ok":false,"error":"failed"}""", actions.call(action, "{}"))
        turn.leave(listOf(ChatCard.OpenedApp("Galerie", "example.gallery", null)))
        assertEquals(listOf("battery.show") to emptyList<ChatCard>(), begun.toList() to seen)
    }

    /** What was done stands in the core's account of the turn, although the turn is over; an ended lookup says that it was stopped. */
    @Test fun theCoreHearsWhatWasStillDone() = runBlocking {
        model.connect()
        val actions = HostActions(context, capabilities = lazyOf(Capabilities(setOf(effect("app.open"), lookup("battery.show")))))
        val told = Collections.synchronizedList(mutableListOf<JSONObject>())
        val core = object : IrisCore(WatchedPhone(AndroidPhone(context, actions)) { actions.turn }) {
            override fun agentTurn(request: String): String = super.agentTurn(request).also { told += JSONObject(it) }
        }
        val http = AgentHttp(context, CoreBridge.modelClientForTests!!)
        core.setHttp(http)
        val turns = AgentTurns { AgentParts(core, http, actions) }
        val request = JSONObject().put("text", "Los").put("lang", "de").put("online", true).put("memory", "").put("history", JSONArray())
            .put("settings", AgentSettings.settings(context, AgentSettings.Mode.AI_FIRST)).put("options", AgentSettings.options(context))
        suspend fun stopped(tool: String, args: JSONObject, action: String): String {
            model.calls(tool to args)
            val turn = launch(Dispatchers.IO) { turns.turn(request, HostTurn(context, "de")) }
            while (begun.none { it.startsWith(action) }) delay(5)
            if (action == "app.open") launch(Dispatchers.IO) { delay(300); hang.countDown() }
            turn.cancelAndJoin()
            return told.last().getJSONArray("done").getJSONObject(0).getJSONObject("result").toString()
        }
        assertEquals("""{"ok":false,"error":"stopped"}""", stopped("battery_show", JSONObject(), "battery.show"))
        assertEquals("""{"ok":true}""", stopped("app_open", JSONObject().put("app", "Galerie"), "app.open"))
    }

    // the phone alone

    @Test fun offlineAHangingLookupEndsToo() {
        open(ai = false, lookup("battery.show"), lookup("calculator.compute", "expression" to "5*7", "result" to "35") { false })
        ask("Akkustand", "battery.show")
        chat.send("Was ist 5 mal 7?")
        assertEquals("calculator.compute", answer())
    }

    @Test fun offlineWhatChangesSomethingIsFinishedOnceAndTheNextLineWaits() {
        open(ai = false, effect("flashlight.set"), lookup("calculator.compute", "expression" to "5*7", "result" to "35") { false })
        ask("Taschenlampe an", "flashlight.set")
        chat.send("Was ist 5 mal 7?")
        work(seconds = 3)
        assertEquals("the next line waits", listOf("flashlight.set"), begun.toList())
        hang.countDown()
        assertEquals("calculator.compute", answer())
        assertEquals(listOf("flashlight.set", "calculator.compute"), begun.toList())
    }

    @Test fun offlineWhatHangsEndsAtItsLimit() {
        open(ai = false, effect("flashlight.set", 500.milliseconds), lookup("calculator.compute", "expression" to "5*7", "result" to "35") { false })
        ask("Taschenlampe an", "flashlight.set")
        chat.send("Was ist 5 mal 7?")
        assertEquals("calculator.compute", answer())
    }

    @Test fun offlineAHangingSearchForLyricsEndsToo() {
        open(ai = false, LyricsShow(context), lookup("calculator.compute", "expression" to "5*7", "result" to "35") { false })
        val asked = slowInternet()
        chat.send("Songtext von Beispiellied")
        assertTrue(until { asked.count == 0L })
        chat.send("Was ist 5 mal 7?")
        assertEquals("calculator.compute", answer())
    }

    /** "And tomorrow?" after it means the line before, not the one the user ended. */
    @Test fun offlineAnEndedLineIsNotWhatTheNextOnesReferTo() {
        open(ai = false, lookup("battery.show", "percent" to 80, "charging" to false) { false }, effect("flashlight.set"), lookup("calculator.compute", "expression" to "5*7", "result" to "35") { false })
        chat.send("Akkustand")
        assertEquals("battery.show", answer())
        ask("Taschenlampe an", "flashlight.set")
        chat.send("Was ist 5 mal 7?")
        hang.countDown()
        assertEquals("calculator.compute", answer())
        val context = assistant.lastLogNote().substringAfter("ctx: ")
        assertTrue(context, "battery" in context.substringBefore("\n") && "flashlight" !in context)
    }
}
