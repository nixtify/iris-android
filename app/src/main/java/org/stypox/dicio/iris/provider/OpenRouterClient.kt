package org.stypox.dicio.iris.provider

import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Direct HTTPS calls from the phone to OpenRouter or a server of the user's own. No Iris server, no proxy, no logging of keys or content. */
class OpenRouterClient(client: OkHttpClient = OkHttpClient.Builder().callTimeout(60, TimeUnit.SECONDS).build()) {
    // the user agreed to one address: neither the key nor a question goes on to where it points
    private val http = client.newBuilder().followRedirects(false).followSslRedirects(false).build()

    suspend fun models(apiKey: String?): List<OpenRouterModel> = OpenRouterCatalog.parse(list(apiKey, OpenRouterProtocol.MODELS_ENDPOINT))

    /** How many models any compatible server lists at [endpoint]; 0 when it answers with something else. */
    suspend fun modelCount(apiKey: String?, endpoint: String): Int {
        val body = list(apiKey, endpoint)
        return try { JSONObject(body).optJSONArray("data")?.length() ?: 0 } catch (_: JSONException) { 0 }
    }

    private suspend fun list(apiKey: String?, endpoint: String): String {
        val request = Request.Builder().url(endpoint).apply { if (apiKey != null) header("Authorization", "Bearer $apiKey") }.build()
        val (code, body) = execute(request)
        if (code !in 200..299) throw CloudException(OpenRouterProtocol.failureFor(code))
        return body
    }

    /** [answered] gets the whole answer, also one that is no text for the user. */
    suspend fun complete(apiKey: String?, body: String, endpoint: String = OpenRouterProtocol.ENDPOINT, answered: (String) -> Unit = {}): String {
        val request = Request.Builder().url(endpoint)
            .apply { if (apiKey != null) header("Authorization", "Bearer $apiKey") }
            .header("X-Title", "Iris") // optional attribution header documented by OpenRouter; contains no user data
            .post(body.toRequestBody("application/json".toMediaType())).build()
        val (code, text, retryAfter) = execute(request)
        answered(text)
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
