package app.iris.net

import android.app.Application
import com.sun.net.httpserver.HttpServer
import java.net.ConnectException
import java.net.InetSocketAddress
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The rule holds for a test that did nothing for it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class NoNetworkTest {
    private fun ask(url: String) = OkHttpClient().newCall(Request.Builder().url(url).build()).execute().use { it.code }

    @Test fun nothingReachesTheInternet() {
        for (url in listOf("https://example.org/", "http://192.0.2.1/")) {
            assertThrows(ConnectException::class.java) { ask(url) }
        }
    }

    @Test fun aServerOfTheTestAnswers() {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { it.sendResponseHeaders(204, -1); it.close() }
        server.start()
        try { assertEquals(204, ask("http://127.0.0.1:${server.address.port}/")) } finally { server.stop(0) }
    }
}
