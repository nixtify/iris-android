package app.iris.integrations

import app.iris.agent.forCore
import app.iris.agent.forOkHttp
import app.iris.agent.handTo
import app.iris.agent.readAtMost
import java.io.IOException
import java.net.Proxy
import java.net.ProxySelector
import java.net.SocketAddress
import java.net.URI
import java.util.concurrent.TimeUnit
import okhttp3.ConnectionPool
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okio.BufferedSource
import uniffi.iris_ffi.Http
import uniffi.iris_ffi.HttpRequest
import uniffi.iris_ffi.HttpResponse
import uniffi.iris_ffi.HttpSink

/**
 * Carries the core's requests to the MCP servers the user set up, and to nothing else. It is not the way to the language model
 * ([app.iris.agent.AgentHttp]), so that a model's key and a server's token never meet. The token is added here, for the exact address it was
 * entered for, and never crosses into the core. No redirects, TLS as Android validates it, at most [LIMIT] bytes read.
 *
 * A request can have taken effect although its answer never came, and "next song" sent twice skips two. So nothing is sent a second time.
 *
 * A server that is switched off is reached as well, because the user may still check it. That the model does not get to use it is up to [McpLink.offer].
 *
 * Status 0 means the request did not get through.
 */
class IntegrationHttp(private val integrations: Integrations, client: OkHttpClient = OkHttpClient()) : Http {
    private val client = client.newBuilder()
        .followRedirects(false).followSslRedirects(false)
        // OkHttp sends again when a connection it kept turns out to be dead: it may neither keep one nor send again
        .retryOnConnectionFailure(false).connectionPool(ConnectionPool(0, 1, TimeUnit.SECONDS))
        // and it obeys a server that says "try again at once" without asking anybody
        .addNetworkInterceptor { chain -> chain.proceed(chain.request()).newBuilder().removeHeader("Retry-After").build() }
        .proxySelector(NotForThisPhone)
        .connectTimeout(5, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS).callTimeout(90, TimeUnit.SECONDS)
        .build()

    override fun execute(request: HttpRequest): HttpResponse = send(request) { it.readAtMost(LIMIT) }

    override fun stream(request: HttpRequest, sink: HttpSink): HttpResponse = stream(request, sink::chunk)

    internal fun stream(request: HttpRequest, chunk: (ByteArray) -> Boolean): HttpResponse = send(request) { it.handTo(LIMIT, chunk) }

    /** Whatever goes wrong is a failed response, never an exception: one that reaches the core would end the turn in the middle. */
    private inline fun send(request: HttpRequest, read: (BufferedSource) -> ByteArray?): HttpResponse = try {
        val url = request.url.toHttpUrlOrNull()
        val known = url?.let { integrations.at(it.toString()) }
        if (url == null || known == null) failed()
        else client.newCall(request.forOkHttp(url, known.second)).execute().use { answer ->
            read(answer.body.source())?.let { HttpResponse(answer.code.toUShort(), answer.headers.forCore(), it) } ?: failed()
        }
    } catch (_: Exception) { failed() }

    private fun failed() = HttpResponse(0u, emptyList(), ByteArray(0))

    /** A request to this phone goes to this phone. Through a proxy its token would leave the phone unencrypted. */
    private object NotForThisPhone : ProxySelector() {
        override fun select(uri: URI): List<Proxy> =
            if (uri.host == ServerAddress.LOOPBACK) listOf(Proxy.NO_PROXY) else getDefault()?.select(uri) ?: listOf(Proxy.NO_PROXY)
        override fun connectFailed(uri: URI?, address: SocketAddress?, e: IOException?) { getDefault()?.connectFailed(uri, address, e) }
    }

    private companion object { const val LIMIT = 8L * 1024 * 1024 }
}
