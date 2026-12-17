package app.iris.ui

import android.app.Application
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.test.core.app.ApplicationProvider
import app.iris.agent.AgentSettings
import app.iris.assistant.Assistant
import app.iris.assistant.Reply
import app.iris.core.CoreBridge
import app.iris.local.EntryKind
import app.iris.local.LocalStore
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowNetworkCapabilities
import org.stypox.dicio.iris.lumo.LumoPreferences
import org.stypox.dicio.iris.provider.CloudProviderId
import org.stypox.dicio.iris.provider.IrisCloudPreferences
import uniffi.iris_ffi.Http
import uniffi.iris_ffi.HttpRequest
import uniffi.iris_ffi.HttpResponse

/**
 * A whole turn with the language model: the assistant, the real Rust core (router, tools, confirmation) and the phone's
 * actions. Only the model is played by [FakeModel], which answers with the tool calls a model would send. What a real model
 * picks for a sentence cannot be checked here; that it is offered the right tools, and that its calls reach the right place,
 * can.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AgentTurnTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val store = LocalStore(context)
    private lateinit var model: FakeModel
    private lateinit var assistant: Assistant

    /** Plays the model: each request is answered by the next script step, which also sees what the core sent. */
    class FakeModel(vararg steps: (JSONObject) -> JSONObject) : Http {
        private val script = ArrayDeque(steps.toList())
        val requests = mutableListOf<JSONObject>()
        var status: Int = 200
        override fun execute(request: HttpRequest): HttpResponse {
            val body = JSONObject(String(request.body))
            synchronized(requests) { requests += body.put("_url", request.url).put("_auth", request.headers.any { it.name.equals("Authorization", true) }) }
            if (status != 200) return HttpResponse(status.toUShort(), emptyList(), ByteArray(0))
            val step = synchronized(script) { script.removeFirstOrNull() } ?: return HttpResponse(500u, emptyList(), ByteArray(0))
            return HttpResponse(200u, emptyList(), step(body).toString().toByteArray())
        }
        fun tools(i: Int = 0): List<String> = requests[i].optJSONArray("tools")?.let { a -> (0 until a.length()).map { a.getJSONObject(it).getJSONObject("function").getString("name") } }.orEmpty()
    }

    private fun call(name: String, args: JSONObject, id: String = "call_1"): (JSONObject) -> JSONObject = {
        JSONObject().put("choices", JSONArray().put(JSONObject().put("finish_reason", "tool_calls").put("message", JSONObject()
            .put("role", "assistant").put("content", JSONObject.NULL)
            .put("tool_calls", JSONArray().put(JSONObject().put("id", id).put("type", "function")
                .put("function", JSONObject().put("name", name).put("arguments", args.toString())))))))
    }
    private fun text(t: String): (JSONObject) -> JSONObject = {
        JSONObject().put("choices", JSONArray().put(JSONObject().put("finish_reason", "stop").put("message", JSONObject().put("role", "assistant").put("content", t))))
    }

    @Before fun setUp() {
        java.util.Locale.setDefault(java.util.Locale.GERMAN)
        CoreBridge.reset()
        EntryKind.entries.forEach { k -> store.all(k).forEach { store.delete(it.id) } }
        val cm = context.getSystemService(ConnectivityManager::class.java)
        shadowOf(cm).setNetworkCapabilities(cm.activeNetwork, ShadowNetworkCapabilities.newInstance().also { shadowOf(it).addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) })
        // the user allowed the online AI and set up their own server (no key: nothing touches the key store)
        LumoPreferences.setEnabled(context, true)
        IrisCloudPreferences.setOpenRouterConsent(context, true)
        IrisCloudPreferences.setProvider(context, CloudProviderId.CUSTOM)
        val server = AgentSettings.Model(CloudProviderId.CUSTOM, "example-model", private = true, baseUrl = "https://llm.example.org/v1")
        AgentSettings.Tier.entries.forEach { AgentSettings.setModel(context, it, server) }
        AgentSettings.setMode(context, AgentSettings.Mode.ONLY_AI)
    }

    @After fun tearDown() { CoreBridge.httpForTests = null; CoreBridge.reset() }

    private fun with(fake: FakeModel) { model = fake; CoreBridge.httpForTests = fake; CoreBridge.reset(); assistant = Assistant(context) }

    /** The assistant runs on its own thread, as in the app, while this thread keeps the main looper turning. */
    private fun say(text: String): Reply {
        val out = java.util.concurrent.atomic.AtomicReference<Reply>()
        val t = Thread { out.set(try { runBlocking { assistant.respond(text) } } catch (e: Throwable) { Reply("<<CRASH ${e.javaClass.simpleName}: ${e.message?.take(120)}>>") }) }
        t.start()
        val end = System.currentTimeMillis() + 30_000
        while (t.isAlive && System.currentTimeMillis() < end) { org.robolectric.shadows.ShadowLooper.idleMainLooper(50, java.util.concurrent.TimeUnit.MILLISECONDS); t.join(10) }
        val r = out.get() ?: Reply("<<TIMEOUT>>")
        return r
    }
    private fun titles(kind: EntryKind) = store.all(kind).map { it.title }

    @Test fun aShoppingSentenceLandsOnTheListAndNotInAReminder() {
        // the old bug: "put milk and eggs on the shopping list" became a reminder
        with(FakeModel(call("list_add", JSONObject().put("list", "Einkaufsliste").put("items", JSONArray().put("Milch").put("Eier"))), text("Milch und Eier stehen auf der Einkaufsliste.")))
        val r = say("Setz Milch und Eier auf die Einkaufsliste")
        assertEquals("Milch und Eier stehen auf der Einkaufsliste.", r.text)
        assertEquals(setOf("Milch", "Eier"), titles(EntryKind.LIST_ITEM).toSet())
        assertTrue(store.all(EntryKind.LIST_ITEM).all { it.collection.equals("Einkaufsliste", true) })
        assertTrue(titles(EntryKind.REMINDER).isEmpty())
        // the core offered the list tools, sent the user's sentence, never a key, and gave the model the tool's result
        val first = model.requests[0]
        assertTrue(model.tools().containsAll(listOf("list_add", "reminder_set", "note_add", "calendar_event")))
        assertTrue(first.toString().contains("Setz Milch und Eier auf die Einkaufsliste"))
        assertEquals("https://llm.example.org/v1/chat/completions", first.getString("_url"))
        assertFalse(first.getBoolean("_auth"))
        assertTrue(model.requests[1].getJSONArray("messages").toString().contains("\"role\":\"tool\""))
    }

    @Test fun aNoteAndAReminderAreWrittenWhereTheLocalAssistantKeepsThem() {
        with(FakeModel(
            call("note_add", JSONObject().put("text", "Idee für das Referat: Vulkane")), text("Notiert."),
            call("reminder_set", JSONObject().put("title", "Hund rausbringen").put("date", java.time.LocalDate.now().plusDays(1).toString()).put("time", "09:00")), text("Ich erinnere dich morgen um 9."),
        ))
        assertEquals("Notiert.", say("Notier mir: Idee für das Referat: Vulkane").text)
        assertEquals(listOf("Idee für das Referat: Vulkane"), titles(EntryKind.NOTE))
        say("Erinnere mich morgen um 9 an den Hund")
        assertEquals(listOf("Hund rausbringen"), titles(EntryKind.REMINDER))
    }

    @Test fun deletingAsksFirstAndOnlyAYesDeletes() {
        with(FakeModel(
            call("note_add", JSONObject().put("text", "Zahlencode Fahrradschloss")), text("Notiert."),
            call("note_remove", JSONObject().put("text", "Zahlencode Fahrradschloss"), id = "c2"), text("Gelöscht."),
            call("note_remove", JSONObject().put("text", "Zahlencode Fahrradschloss"), id = "c3"), text("Gut, ich lasse sie."),
        ))
        say("Notier Zahlencode Fahrradschloss")
        val ask = say("Lösch die Notiz mit dem Fahrradschloss")
        assertTrue(ask.text, ask.text.contains("Zahlencode Fahrradschloss") && ask.text.endsWith("?"))
        assertEquals(listOf("Zahlencode Fahrradschloss"), titles(EntryKind.NOTE))
        assertEquals("Gelöscht.", say("Ja").text)
        assertTrue(titles(EntryKind.NOTE).isEmpty())

        // and a no keeps it
        with(FakeModel(call("note_add", JSONObject().put("text", "Zahlencode Fahrradschloss")), text("Notiert."),
            call("note_remove", JSONObject().put("text", "Zahlencode Fahrradschloss"), id = "c4"), text("Gut, ich lasse sie.")))
        say("Notier Zahlencode Fahrradschloss")
        say("Lösch die Notiz mit dem Fahrradschloss")
        say("Nein")
        assertEquals(listOf("Zahlencode Fahrradschloss"), titles(EntryKind.NOTE))
    }

    @Test fun theMemoryProfileIsWrittenAndGoesAlongWithTheNextTurn() {
        org.stypox.dicio.iris.memory.MemoryStore.setUseMemory(context, true)
        with(FakeModel(call("memory_remember", JSONObject().put("fact", "Lieblingsfarbe ist Petrol")), text("Gemerkt."), text("Petrol.")))
        assertEquals("Gemerkt.", say("Merk dir, meine Lieblingsfarbe ist Petrol").text)
        assertTrue(org.stypox.dicio.iris.memory.MemoryStore.read(context).contains("Petrol"))
        say("Was ist meine Lieblingsfarbe?")
        assertTrue(model.requests.last().getJSONArray("messages").getJSONObject(0).getString("content").contains("Petrol"))
        // the turn before is part of the conversation the model sees
        assertTrue(model.requests.last().getJSONArray("messages").toString().contains("Gemerkt."))
    }

    @Test fun featuresThatAreNotSetUpAreNotOfferedToTheModel() {
        with(FakeModel(text("Hallo!")))
        say("Hallo, wie geht es dir?")
        val tools = model.tools()
        // no Untis account, no tracker, no research AI in this test: their tools are not offered; lists and notes always are
        assertFalse(tools.any { it.startsWith("school_") })
        assertFalse(tools.any { it.startsWith("anime_") })
        assertFalse(tools.contains("research_ask"))
        assertTrue(tools.contains("list_show") && tools.contains("note_show"))
    }

    @Test fun inTheLocalModeNothingGoesOnline() {
        AgentSettings.setMode(context, AgentSettings.Mode.LOCAL)
        with(FakeModel(text("darf nicht kommen")))
        say("Setz Brot auf die Einkaufsliste")
        assertTrue(model.requests.isEmpty())
        assertTrue(titles(EntryKind.LIST_ITEM).contains("Brot"))
    }

    @Test fun withoutConsentNothingGoesOnlineWhateverTheMode() {
        IrisCloudPreferences.setOpenRouterConsent(context, false)
        with(FakeModel(text("darf nicht kommen")))
        say("Setz Brot auf die Einkaufsliste")
        assertTrue(model.requests.isEmpty())
    }

    @Test fun anUnreachableModelFallsBackToTheLocalAssistantWithANotice() {
        with(FakeModel().also { it.status = 0 })
        val r = say("Setz Brot auf die Einkaufsliste")
        assertTrue(model.requests.isNotEmpty())
        assertTrue(titles(EntryKind.LIST_ITEM).contains("Brot"))
        assertTrue(r.text, r.text.contains("nicht erreichbar"))
    }

    @Test fun anUnreachableModelInTheBalancedModeFallsBackSilently() {
        AgentSettings.setMode(context, AgentSettings.Mode.AI_FIRST)
        with(FakeModel().also { it.status = 0 })
        val r = say("Setz Brot auf die Einkaufsliste")
        assertTrue(titles(EntryKind.LIST_ITEM).contains("Brot"))
        assertFalse(r.text, r.text.contains("nicht erreichbar"))
    }
}
