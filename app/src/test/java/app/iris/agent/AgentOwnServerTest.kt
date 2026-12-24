package app.iris.agent

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.util.Collections
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.stypox.dicio.iris.lumo.LumoPreferences
import org.stypox.dicio.iris.provider.CloudBrain
import org.stypox.dicio.iris.provider.CloudException
import org.stypox.dicio.iris.provider.CloudProviderId
import org.stypox.dicio.iris.provider.IrisCloudPreferences
import uniffi.iris_ffi.HttpRequest

/** The key of a server of the user's own belongs to the one server it was entered for. The servers here run on this computer. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AgentOwnServerTest {
    private val context get() = ApplicationProvider.getApplicationContext<Application>()
    private val key = "example-0key0-4711-not-real"
    private val servers = mutableListOf<HttpServer>()

    /** A server that keeps what it was asked, as path and key. */
    private inner class Server(status: Int = 200, body: String = """{"data":[{"id":"example-model"}]}""", to: () -> String? = { null }) {
        val asked: MutableList<Pair<String, String?>> = Collections.synchronizedList(mutableListOf())
        private val http = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/") { exchange ->
                asked += exchange.requestURI.path to exchange.requestHeaders.getFirst("Authorization")
                to()?.let { exchange.responseHeaders.add("Location", it + exchange.requestURI.path) }
                exchange.sendResponseHeaders(status, body.length.toLong()); exchange.responseBody.use { it.write(body.toByteArray()) }
            }
            start(); servers += this
        }
        val address = "http://127.0.0.1:${http.address.port}"
    }

    @Before fun setUp() { TestKeystore.install(); LumoPreferences.setEnabled(context, true); IrisCloudPreferences.setProvider(context, CloudProviderId.CUSTOM) }

    @After fun tearDown() {
        servers.forEach { it.stop(0) }
        LumoPreferences.setEnabled(context, false); AiConsent.withdraw(context); IrisCloudPreferences.setProvider(context, CloudProviderId.OPENROUTER)
        IrisCloudPreferences.forget(context, "provider", "custom-url", "custom-model", "custom-key")
    }

    private fun use(url: String, key: String? = null) { IrisCloudPreferences.setCustom(context, url, "example-model", key); AiConsent.give(context, CloudProviderId.CUSTOM) }
    private fun saved() = IrisCloudPreferences.customKey(context, IrisCloudPreferences.customUrl(context))
    private fun post(url: String) = AgentHttp(context).execute(HttpRequest("POST", url, emptyList(), "{}".toByteArray())).status.toInt()

    @Test fun anotherServerStartsWithoutTheKeyOfTheOldOne() {
        for (other in listOf("https://other.example.org/v1", "https://llm.example.org:8443/v1", "https://llm.example.org.example.com/v1", "http://192.168.0.2/v1")) {
            use("https://llm.example.org/v1", key); assertEquals(key, saved())
            use(other); assertNull(other, saved())
            use("https://llm.example.org/v1"); assertNull("the old key is gone, not put aside", saved())
        }
        use("http://192.168.0.2/v1", key); use("https://192.168.0.2/v1"); assertNull("encrypted or not is a difference", saved())
    }

    @Test fun theSameServerKeepsItsKeyAndANewKeyComesWithANewServer() {
        use("https://llm.example.org/v1", key)
        use(" https://LLM.example.org:443/v2/ "); assertEquals(key, saved())
        use("https://other.example.org/v1", "$key-2"); assertEquals("$key-2", saved())
        assertNull(IrisCloudPreferences.customKey(context, "https://llm.example.org/v1"))
        assertNull(IrisCloudPreferences.customKey(context, "not an address"))
    }

    /** Every way to the server: the check of the key, the test of the connection, a question, and what the core sends. */
    private fun askEveryWay() {
        val url = IrisCloudPreferences.customUrl(context)
        KeyCheck.question(context, CloudProviderId.CUSTOM)?.let { runBlocking { KeyCheck.run(it) } }
        runCatching { runBlocking { CloudBrain.ownServerModels(context) } }
        runCatching { runBlocking { CloudBrain.completeText(context, "system", "Frage") } }
        post("$url/chat/completions")
    }

    @Test fun nothingSentToTheNewServerCarriesTheOldKey() {
        val old = Server(); val new = Server()
        use(old.address, key); askEveryWay()
        assertEquals(listOf("/models", "/models", "/chat/completions", "/chat/completions").map { it to "Bearer $key" }, old.asked)
        old.asked.clear(); use(new.address); askEveryWay()
        assertEquals("without a key there is none to check", listOf("/models", "/chat/completions", "/chat/completions").map { it to null }, new.asked)
        assertEquals("the old server is not asked any more", 0, post("${old.address}/chat/completions"))
        assertEquals(emptyList<Any>(), old.asked)
    }

    @Test fun aRedirectLeadsNeitherTheKeyNorAQuestionToAnotherServer() {
        val target = Server()
        for (status in listOf(301, 302, 307, 308)) {
            val first = Server(status) { target.address }
            use(first.address, key); askEveryWay()
            assertEquals("$status", 4, first.asked.size)
        }
        assertEquals(emptyList<Any>(), target.asked)
    }

    @Test fun theTestOfTheConnectionAsksTheServerItselfAndOnlyAfterAYes() {
        val server = Server(body = """{"data":[{"id":"a"},{"id":"b"}]}""")
        use(server.address, key); assertEquals(2, runBlocking { CloudBrain.ownServerModels(context) })
        AiConsent.withdraw(context)
        assertThrows(CloudException::class.java) { runBlocking { CloudBrain.ownServerModels(context) } }
        assertEquals(1, server.asked.size)
        val odd = Server(body = "<html>"); use(odd.address)
        assertEquals(0, runBlocking { CloudBrain.ownServerModels(context) })
        val closed = Server(401); use(closed.address)
        assertThrows(CloudException::class.java) { runBlocking { CloudBrain.ownServerModels(context) } }
    }
}
