package app.iris.agent

import android.content.Context
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import okhttp3.Call
import okhttp3.Headers
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okio.BufferedSource
import org.stypox.dicio.iris.lumo.LumoPreferences
import org.stypox.dicio.iris.provider.CloudProviderId
import org.stypox.dicio.iris.provider.IrisCloudPreferences
import uniffi.iris_ffi.Http
import uniffi.iris_ffi.HttpHeader
import uniffi.iris_ffi.HttpRequest
import uniffi.iris_ffi.HttpResponse
import uniffi.iris_ffi.HttpSink

/**
 * Carries the core's requests to the language model. Only the address of the provider the user chose is reached, and only while
 * the online AI is switched on and allowed. The API key is added here, for that address alone, and never crosses into the core.
 * No redirects (a key must not follow one), TLS as Android validates it, at most [LIMIT] bytes read.
 *
 * Status 0 means the request did not get through, 499 that it was stopped ([stop]).
 */
class AgentHttp(context: Context, client: OkHttpClient = OkHttpClient()) : Http {
    private val context = context.applicationContext
    private val client = client.newBuilder()
        .followRedirects(false).followSslRedirects(false)
        .connectTimeout(15, TimeUnit.SECONDS).readTimeout(90, TimeUnit.SECONDS).callTimeout(180, TimeUnit.SECONDS)
        .build()
    private val running: MutableSet<Call> = ConcurrentHashMap.newKeySet()
    @Volatile private var stopped = false
    @Volatile private var sending: () -> Unit = {}

    /** A new turn begins: requests may go out again. [sending] is called whenever one does. */
    fun begin(sending: () -> Unit = {}) { this.sending = sending; stopped = false }

    /** The user ended the turn: running requests stop, and the turn sends no further one. The core sees status [CANCELLED]. */
    fun stop() {
        stopped = true
        running.forEach { it.cancel() }
    }

    override fun execute(request: HttpRequest): HttpResponse = send(request) { source ->
        // one byte more than allowed tells that the answer is too long; it is not read further
        source.request(LIMIT + 1)
        if (source.buffer.size > LIMIT) null else source.buffer.readByteArray()
    }

    override fun stream(request: HttpRequest, sink: HttpSink): HttpResponse = stream(request, sink::chunk)

    /** Hands the body to [chunk] as it arrives, until it answers false; the returned response has an empty body. */
    internal fun stream(request: HttpRequest, chunk: (ByteArray) -> Boolean): HttpResponse = send(request) { source ->
        val buffer = ByteArray(8192)
        var total = 0L
        while (true) {
            val n = source.read(buffer)
            if (n < 0) break
            total += n
            if (total > LIMIT) return@send null
            if (!chunk(buffer.copyOf(n))) break
        }
        ByteArray(0)
    }

    /**
     * Sends [request] and hands its body to [read], which returns what the response carries, or null when it was too long.
     *
     * Whatever goes wrong is a failed response, never an exception: one that reaches the core ends the turn in the middle and leaves
     * the core's lock on it unusable until the app starts again. Not only the connection throws, a key with a character that no
     * header can carry does too.
     */
    private inline fun send(request: HttpRequest, read: (BufferedSource) -> ByteArray?): HttpResponse {
        var call: Call? = null
        return try {
            val url = request.url.toHttpUrlOrNull() ?: return failed()
            if (!allowed(context)) return cancelled()
            val access = access(context, url) ?: return failed()
            call = client.newCall(build(request, url, access.key))
            running += call
            // checked after the call is listed: a stop in between either sees the call or is seen here
            if (stopped) return cancelled()
            sending()
            call.execute().use { r ->
                val content = read(r.body.source()) ?: return failed()
                HttpResponse(r.code.toUShort(), headers(r.headers), content)
            }
        } catch (_: Exception) {
            if (stopped) cancelled() else failed()
        } finally {
            call?.let { running -= it }
        }
    }

    private fun build(request: HttpRequest, url: HttpUrl, key: String?): Request {
        val builder = Request.Builder().url(url)
        // the core never sends a key; anything that looks like one is dropped, the right one is added below
        request.headers.filterNot { it.name.equals("Authorization", true) }.forEach { builder.addHeader(it.name, it.value) }
        key?.let { builder.header("Authorization", "Bearer $it") }
        val type = request.headers.firstOrNull { it.name.equals("Content-Type", true) }?.value?.toMediaTypeOrNull()
        val body = if (request.method == "GET" || request.method == "HEAD") null else request.body.toRequestBody(type)
        return builder.method(request.method, body).build()
    }

    private fun failed() = HttpResponse(0u, emptyList(), ByteArray(0))
    private fun cancelled() = HttpResponse(CANCELLED, emptyList(), ByteArray(0))
    private fun headers(h: Headers) = h.map { (name, value) -> HttpHeader(name, value) }

    /** Leave to reach an address, with the key it takes (a server of the user's own may need none). */
    internal class Access(val key: String?)

    companion object {
        const val LIMIT = 8L * 1024 * 1024
        private const val CANCELLED: UShort = 499u

        /** The online AI is on and the user agreed to it; asked again for every request, so switching it off takes effect at once. */
        private fun allowed(context: Context) = LumoPreferences.isEnabled(context) && AiConsent.given(context)

        /** Whether [url] is the chosen provider's own address, and the key for it. Null for every other address. */
        internal fun access(context: Context, url: HttpUrl): Access? = when (IrisCloudPreferences.provider(context)) {
            CloudProviderId.OPENROUTER -> if (url.isAt("openrouter.ai")) Access(IrisCloudPreferences.apiKey(context)) else null
            CloudProviderId.VENICE ->
                if (url.isAt("api.venice.ai") && IrisCloudPreferences.veniceConsent(context)) Access(IrisCloudPreferences.veniceKey(context)) else null
            CloudProviderId.CUSTOM -> {
                val own = IrisCloudPreferences.customUrl(context).trim().toHttpUrlOrNull()
                // the same scheme, host and port as the address the user entered; plain http only where the settings allow it
                if (own != null && url.scheme == own.scheme && url.host == own.host && url.port == own.port && IrisCloudPreferences.validCustomUrl(own.toString()))
                    Access(IrisCloudPreferences.customKey(context)) else null
            }
            CloudProviderId.LUMO -> null
        }

        private fun HttpUrl.isAt(host: String) = isHttps && this.host == host && port == 443 && username.isEmpty() && password.isEmpty()
    }
}
