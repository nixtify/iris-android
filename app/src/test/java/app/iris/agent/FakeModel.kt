package app.iris.agent

import android.content.Context
import android.content.SharedPreferences
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import app.iris.core.CoreBridge
import java.io.IOException
import java.util.Collections
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CountDownLatch
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.asResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import okio.buffer
import org.json.JSONArray
import org.json.JSONObject
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowNetworkCapabilities
import org.stypox.dicio.iris.lumo.LumoPreferences
import org.stypox.dicio.iris.provider.CloudBrain
import org.stypox.dicio.iris.provider.CloudProviderId
import org.stypox.dicio.iris.provider.IrisCloudPreferences
import org.stypox.dicio.iris.provider.OpenRouterClient

/**
 * A language model on a server of the user's own, played by an interceptor: nothing leaves the test. It answers one request after the
 * other from its script and keeps what it was asked. What a real model would pick is not tested here; that the core offers it the right
 * tools, and that its calls and answers arrive where they belong, is.
 */
internal class FakeModel(private val context: Context) {
    /** What the model was sent, oldest first. */
    val asked: MutableList<JSONObject> = Collections.synchronizedList(mutableListOf())
    /** Something that happens on the phone while the model works, once [asked] holds the new request. */
    @Volatile var onRequest: () -> Unit = {}
    /** What each answer says it took, as `usage` and `cost` of the provider; null: it says nothing. */
    @Volatile var took: JSONObject? = null
    private val script = ConcurrentLinkedQueue<(Interceptor.Chain) -> Response>()

    /** The user set up their server, agreed to it, and is online; by default every request goes to the model and the phone steps in. */
    fun connect(mode: AgentSettings.Mode = AgentSettings.Mode.AI_FIRST) {
        LumoPreferences.setEnabled(context, true)
        IrisCloudPreferences.setCustom(context, "https://llm.example.org/v1", "example-model", null)
        IrisCloudPreferences.setProvider(context, CloudProviderId.CUSTOM)
        AiMode.choose(context, mode)
        AiConsent.give(context, CloudProviderId.CUSTOM)
        online(true)
        val client = OkHttpClient.Builder().addInterceptor(Interceptor(::serve)).build()
        CoreBridge.modelClientForTests = client
        CloudBrain.clientForTests = OpenRouterClient(client)
        // last: something that still loads in the background may make the next core at any moment, and it takes the client that is set then
        CoreBridge.reset()
    }

    fun disconnect() {
        CoreBridge.modelClientForTests = null
        CloudBrain.clientForTests = null; CloudBrain.forgetConversation()
        CoreBridge.reset()
        AiConsent.withdraw(context)
        LumoPreferences.setEnabled(context, false)
        AiMode.choose(context, AgentSettings.Mode.ONLY_AI); IrisCloudPreferences.setCustomTools(context, true); IrisCloudPreferences.forget(context, "hide-names")
        IrisCloudPreferences.setProvider(context, CloudProviderId.OPENROUTER)
        // the object keeps its settings over the end of a test, and the next one may want to see that no server is set up
        (IrisCloudPreferences::class.java.getDeclaredField("store").apply { isAccessible = true }.get(IrisCloudPreferences) as SharedPreferences).edit().remove("custom-url").remove("custom-model").remove("custom-key").commit()
        context.getSharedPreferences("iris-hints", Context.MODE_PRIVATE).edit().clear().commit()
    }

    /** [checked]: Android has seen the internet behind the network, not only a network that promises it. */
    fun online(on: Boolean, checked: Boolean = on) {
        val connectivity = context.getSystemService(ConnectivityManager::class.java)
        val network = ShadowNetworkCapabilities.newInstance().also {
            if (on) shadowOf(it).addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            if (checked) shadowOf(it).addCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        }
        shadowOf(connectivity).setNetworkCapabilities(connectivity.activeNetwork, network)
    }

    /** The model says [text]. */
    fun says(text: String) = then { stream(it, JSONObject().put("content", text), "stop") }

    /** The model writes its answer piece by piece, as the test tells the returned [Pen]. */
    fun writes(): Pen = Pen().also { pen ->
        then { respond(it, 200, pen.source(it.call()).buffer().asResponseBody("text/event-stream".toMediaType())) }
    }

    /** The model calls one tool or several in the same round. */
    fun calls(vararg tools: Pair<String, JSONObject>) = then { chain ->
        stream(chain, call(*tools), "tool_calls")
    }

    private fun call(vararg tools: Pair<String, JSONObject>) = JSONObject().put("tool_calls", JSONArray(tools.mapIndexed { i, (name, args) ->
        JSONObject().put("index", i).put("id", "call_${asked.size}_$i").put("type", "function").put("function", JSONObject().put("name", name).put("arguments", args.toString()))
    }))

    /**
     * The model takes the user's words for an answer to the question it asked last: "yes", "no" or "change". [named]: the action (the
     * core's id) it says they name. The question's id it can only have from what it was sent.
     */
    fun decides(decision: String, named: String? = null) = then { chain ->
        val open = JSONArray(CoreBridge.openConfirmations()).let { all -> all.getJSONObject(all.length() - 1) }.getString("id")
        check(open in messages()) { "the model was not told of the question" }
        stream(chain, call("confirm_decide" to JSONObject().put("id", open).put("decision", decision).putOpt("named", named)), "tool_calls")
    }

    /** The model says [text] in one piece, as [CloudBrain] asks for it. */
    fun saysAtOnce(text: String) = then { respond(it, 200, JSONObject().put("choices", JSONArray().put(JSONObject().put("message", JSONObject().put("content", text)))).said().toString()) }

    fun fails(status: Int) = then { respond(it, status, """{"error":{"message":"no"}}""") }
    fun isUnreachable() = then { throw IOException("no route") }

    /** The model does not answer until the request is cancelled; [arrived] opens when the request is there, [cancelled] when it is gone. */
    fun hangs(arrived: CountDownLatch, cancelled: CountDownLatch? = null) = then { chain ->
        arrived.countDown()
        while (!chain.call().isCanceled()) Thread.sleep(5)
        cancelled?.countDown()
        throw IOException("Canceled")
    }

    /** The names of the tools offered with request [index]. */
    fun tools(index: Int = 0): List<String> = asked[index].getJSONArray("tools").let { all -> List(all.length()) { all.getJSONObject(it).getJSONObject("function").getString("name") } }

    /** Every message of request [index] as one text. */
    fun messages(index: Int = asked.lastIndex): String = asked[index].getJSONArray("messages").toString()

    /** What the tools answered, as the model read it in its last request. */
    fun results(): List<JSONObject> = asked.last().getJSONArray("messages").let { all ->
        (0 until all.length()).map(all::getJSONObject).filter { it.getString("role") == "tool" }.map { JSONObject(it.getString("content")) }
    }

    private fun then(answer: (Interceptor.Chain) -> Response) { script += answer }

    private fun serve(chain: Interceptor.Chain): Response {
        asked += JSONObject(Buffer().also { chain.request().body!!.writeTo(it) }.readUtf8())
        onRequest()
        return (script.poll() ?: error("the model was asked more often than the test expects"))(chain)
    }

    private fun JSONObject.said() = apply { took?.let { all -> all.keys().forEach { put(it, all.get(it)) } } }

    private fun stream(chain: Interceptor.Chain, delta: JSONObject, finish: String): Response {
        val event = JSONObject().put("choices", JSONArray().put(JSONObject().put("index", 0).put("delta", delta).put("finish_reason", finish))).said()
        return respond(chain, 200, "data: $event\n\ndata: [DONE]\n\n", "text/event-stream")
    }

    private fun respond(chain: Interceptor.Chain, status: Int, body: String, type: String = "application/json") = respond(chain, status, body.toResponseBody(type.toMediaType()))

    private fun respond(chain: Interceptor.Chain, status: Int, body: ResponseBody) = Response.Builder()
        .request(chain.request()).protocol(Protocol.HTTP_1_1).code(status).message("").body(body).build()
}
