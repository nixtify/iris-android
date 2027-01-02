package app.iris.integrations

import android.app.Application
import android.util.AtomicFile
import androidx.test.core.app.ApplicationProvider
import app.iris.agent.AgentHttp
import com.sun.net.httpserver.HttpServer
import java.io.File
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.util.Collections
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.stypox.dicio.iris.provider.SecretStore
import uniffi.iris_ffi.HttpHeader
import uniffi.iris_ffi.HttpRequest

/** Who gets a request and who gets a token. The servers run on this computer. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class IntegrationHttpTest {
    private val context get() = ApplicationProvider.getApplicationContext<Application>()
    private val file by lazy { File(context.filesDir, "integration-http-test.json") }
    private val key = javax.crypto.spec.SecretKeySpec(ByteArray(32) { it.toByte() }, "AES")
    private val book by lazy { Integrations(AtomicFile(file), SecretStore { key }) { 0 } }
    private val carrier by lazy { IntegrationHttp(book) }
    private val servers = mutableListOf<HttpServer>()

    /** A server that keeps path and headers of what it was asked. */
    private inner class Server(status: Int = 200, body: ByteArray = "{}".toByteArray(), to: String? = null, retryAfter: String? = null) {
        val asked: MutableList<Pair<String, Map<String, List<String>>>> = Collections.synchronizedList(mutableListOf())
        private val http = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/") { exchange ->
                asked += exchange.requestURI.path to exchange.requestHeaders.toMap()
                to?.let { exchange.responseHeaders.add("Location", it) }
                retryAfter?.let { exchange.responseHeaders.add("Retry-After", it) }
                exchange.sendResponseHeaders(status, body.size.toLong()); exchange.responseBody.use { it.write(body) }
            }
            start(); servers += this
        }
        val address = "http://127.0.0.1:${http.address.port}"
        fun tokens() = asked.map { it.second["Authorization"]?.single() }
    }

    @Before fun setUp() { file.delete() }
    @After fun tearDown() { servers.forEach { it.stop(0) }; file.delete() }

    private fun post(url: String, vararg headers: Pair<String, String>) =
        carrier.execute(HttpRequest("POST", url, headers.map { HttpHeader(it.first, it.second) }, "{}".toByteArray()))

    @Test fun eachServerOnThisPhoneGetsItsOwnTokenAndAnotherPathGetsNothing() {
        val one = Server(); val other = Server()
        book.add("One", "${one.address}/mcp", "token-one"); book.add("Other", "${other.address}/mcp", "token-other"); book.add("Open", "${one.address}/open", "")
        assertEquals(200, post("${one.address}/mcp", "Authorization" to "Bearer from-the-core").status.toInt())
        post("${other.address}/mcp"); post("${one.address}/open")
        assertEquals(0, post("${one.address}/secret").status.toInt())
        assertEquals(listOf("Bearer token-one", null), one.tokens())
        assertEquals(listOf("Bearer token-other"), other.tokens())
        assertNull("Metrolist refuses a request with an origin", one.asked.first().second["Origin"])
    }

    @Test fun aServerThatIsNotSetUpIsNotReached() {
        val server = Server()
        assertEquals(0, post("${server.address}/mcp").status.toInt())
        book.add("One", "${server.address}/mcp", "token-one"); book.remove("one")
        assertEquals(0, post("${server.address}/mcp").status.toInt())
        assertEquals(0, server.asked.size)
    }

    @Test fun aRedirectIsNotFollowed() {
        val other = Server(); val server = Server(307, to = "${other.address}/mcp")
        book.add("One", "${server.address}/mcp", "token-one"); book.add("Other", "${other.address}/mcp", "token-other")
        assertEquals(307, post("${server.address}/mcp").status.toInt())
        assertEquals(0, other.asked.size)
    }

    /** The server takes the request and hangs up without a word: it may have acted. */
    @Test fun whatMayHaveTakenEffectIsNotSentAgain() {
        val taken = AtomicInteger()
        ServerSocket(0, 10, java.net.InetAddress.getByName("127.0.0.1")).use { socket ->
            thread(isDaemon = true) { runCatching { while (true) socket.accept().use { it.getInputStream().read(ByteArray(4096)); taken.incrementAndGet() } } }
            book.add("One", "http://127.0.0.1:${socket.localPort}/mcp", "")
            assertEquals(0, post("http://127.0.0.1:${socket.localPort}/mcp").status.toInt())
            assertEquals(1, taken.get())
        }
    }

    @Test fun aServerThatAsksToTryAgainAtOnceIsNotObeyed() {
        for (status in listOf(503, 408, 421)) {
            val server = Server(status, retryAfter = "0")
            book.add("Busy", "${server.address}/mcp", "")
            assertEquals(status, post("${server.address}/mcp").status.toInt())
            assertEquals("$status", 1, server.asked.size)
        }
    }

    @Test fun nobodyThereAndTooMuchAreFailuresAndNoCrash() {
        val free = ServerSocket(0).use { it.localPort }
        book.add("Closed", "http://127.0.0.1:$free/mcp", "token")
        assertEquals(0, post("http://127.0.0.1:$free/mcp").status.toInt())
        val big = Server(body = ByteArray(8 * 1024 * 1024 + 1))
        book.add("Big", "${big.address}/mcp", "")
        assertEquals(0, post("${big.address}/mcp").status.toInt())
        assertEquals(0, post("not an address").status.toInt())
    }

    @Test fun aStreamArrivesPieceByPieceUntilTheCoreHasEnough() {
        val server = Server(body = ByteArray(100_000) { 'a'.code.toByte() })
        book.add("One", "${server.address}/mcp", "token-one")
        fun read(until: Int): Int { var got = 0; val answer = carrier.stream(HttpRequest("POST", "${server.address}/mcp", emptyList(), ByteArray(0))) { got += it.size; got < until }; assertEquals(200, answer.status.toInt()); assertEquals(0, answer.body.size); return got }
        assertEquals(100_000, read(Int.MAX_VALUE))
        assert(read(1) < 100_000)
    }

    @Test fun theWayToTheModelDoesNotReachAServer() {
        val server = Server()
        book.add("One", "${server.address}/mcp", "token-one")
        AgentHttp(context).execute(HttpRequest("POST", "${server.address}/mcp", emptyList(), ByteArray(0)))
        assertEquals(0, server.asked.size)
    }
}
