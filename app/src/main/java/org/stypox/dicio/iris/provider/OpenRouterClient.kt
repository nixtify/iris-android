package org.stypox.dicio.iris.provider

import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Direct HTTPS calls from the phone to OpenRouter. No Iris server, no proxy, no logging of keys or content. */
class OpenRouterClient(private val http: OkHttpClient = OkHttpClient.Builder().callTimeout(60, TimeUnit.SECONDS).build()) {
    fun cancelAll() = http.dispatcher.cancelAll()
    suspend fun models(apiKey: String?): List<OpenRouterModel> {
        val request = Request.Builder().url(OpenRouterProtocol.MODELS_ENDPOINT).apply { if (apiKey != null) header("Authorization", "Bearer $apiKey") }.build()
        val (code, body) = execute(request)
        if (code !in 200..299) throw CloudException(OpenRouterProtocol.failureFor(code))
        return OpenRouterCatalog.parse(body)
    }

    suspend fun complete(apiKey: String?, body: String, endpoint: String = OpenRouterProtocol.ENDPOINT): OpenRouterResult {
        val request = Request.Builder().url(endpoint)
            .apply { if (apiKey != null) header("Authorization", "Bearer $apiKey") }
            .header("X-Title", "Iris") // optional attribution header documented by OpenRouter; contains no user data
            .post(body.toRequestBody("application/json".toMediaType())).build()
        val (code, text, retryAfter) = execute(request)
        return OpenRouterProtocol.parseResponse(code, text, retryAfter)
    }

    private data class Reply(val code: Int, val body: String, val retryAfter: String?)

    private suspend fun execute(request: Request): Reply = suspendCancellableCoroutine { c ->
        val call = http.newCall(request)
        c.invokeOnCancellation { call.cancel() } // cancelling the coroutine really stops the HTTP call
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (c.isActive) c.resumeWithException(CloudException(if (e is java.io.InterruptedIOException) CloudFailure.TIMEOUT else CloudFailure.FAILED)) // OkHttp reports its call timeout as InterruptedIOException
            }
            override fun onResponse(call: Call, response: Response) {
                response.use { r ->
                    val text = try { r.body?.string().orEmpty() } catch (e: IOException) { if (c.isActive) c.resumeWithException(CloudException(CloudFailure.FAILED)); return }
                    if (c.isActive) c.resume(Reply(r.code, text.take(2_000_000), r.header("Retry-After")))
                }
            }
        })
    }
}
