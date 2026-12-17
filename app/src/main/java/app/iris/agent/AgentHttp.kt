package app.iris.agent

import android.content.Context
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import okhttp3.Call
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.stypox.dicio.iris.provider.IrisCloudPreferences
import uniffi.iris_ffi.Http
import uniffi.iris_ffi.HttpHeader
import uniffi.iris_ffi.HttpRequest
import uniffi.iris_ffi.HttpResponse

/**
 * Carries the core's requests to the language model. The API key is added here and only for the provider's own host
 * (OpenRouter, Venice, or the address of the user's own server); it never crosses into the core. No redirects (a key must
 * not follow one), TLS as Android validates it, at most [LIMIT] bytes read. Status 0 means the request did not get through,
 * 499 that it was cancelled ([cancelAll]).
 */
class AgentHttp(private val context: Context, client: OkHttpClient = OkHttpClient()) : Http {
    private val client = client.newBuilder()
        .followRedirects(false).followSslRedirects(false)
        .connectTimeout(15, TimeUnit.SECONDS).readTimeout(90, TimeUnit.SECONDS).callTimeout(150, TimeUnit.SECONDS)
        .build()
    private val running: MutableSet<Call> = ConcurrentHashMap.newKeySet()

    override fun execute(request: HttpRequest): HttpResponse {
        val url = request.url.toHttpUrlOrNull() ?: return failed()
        val builder = Request.Builder().url(url)
        // the core never sends a key; anything that looks like one is dropped, the right one is added below
        request.headers.filterNot { it.name.equals("Authorization", true) }.forEach { builder.addHeader(it.name, it.value) }
        keyFor(context, url)?.let { builder.header("Authorization", "Bearer $it") }
        val type = request.headers.firstOrNull { it.name.equals("Content-Type", true) }?.value?.toMediaTypeOrNull()
        val body = if (request.method == "GET" || request.method == "HEAD") null else request.body.toRequestBody(type)
        val call = client.newCall(builder.method(request.method, body).build())
        running += call
        return try {
            call.execute().use { r ->
                val source = r.body?.source() ?: return@use HttpResponse(r.code.toUShort(), headers(r.headers), ByteArray(0))
                // one byte more than allowed tells that the answer is too long; it is not read further
                source.request(LIMIT + 1)
                if (source.buffer.size > LIMIT) return@use failed()
                HttpResponse(r.code.toUShort(), headers(r.headers), source.buffer.readByteArray())
            }
        } catch (_: IOException) {
            if (call.isCanceled()) HttpResponse(499u, emptyList(), ByteArray(0)) else failed()
        } finally {
            running -= call
        }
    }

    /** Stops every running request (the user cancelled the turn); the core sees status 499. */
    fun cancelAll() { running.forEach { it.cancel() } }

    private fun failed() = HttpResponse(0u, emptyList(), ByteArray(0))
    private fun headers(h: okhttp3.Headers) = h.map { (n, v) -> HttpHeader(n, v) }

    companion object {
        const val LIMIT = 8L * 1024 * 1024

        /** The key of the provider whose host [url] names, over https only; for any other address none. */
        internal fun keyFor(context: Context, url: HttpUrl): String? {
            val custom = IrisCloudPreferences.customUrl(context).trim().toHttpUrlOrNull()
            return when {
                url.isHttps && url.host == "openrouter.ai" -> IrisCloudPreferences.apiKey(context)
                url.isHttps && url.host == "api.venice.ai" -> IrisCloudPreferences.veniceKey(context)
                // the user's own server: the same scheme, host and port as the address they entered (plain http only where the settings allow it)
                custom != null && url.scheme == custom.scheme && url.host == custom.host && url.port == custom.port && IrisCloudPreferences.validCustomUrl(custom.toString()) ->
                    IrisCloudPreferences.customKey(context)
                else -> null
            }
        }
    }
}
