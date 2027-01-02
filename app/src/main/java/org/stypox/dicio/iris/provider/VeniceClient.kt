package org.stypox.dicio.iris.provider

import androidx.annotation.VisibleForTesting
import app.iris.usage.ModelPrice
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.MediaType.Companion.toMediaType
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import uniffi.iris_ffi.VeniceConnection
import uniffi.iris_ffi.VeniceHeader
import uniffi.iris_ffi.VeniceHttp
import uniffi.iris_ffi.VeniceRequest
import uniffi.iris_ffi.VeniceResponse

/** How Venice handles a model's requests, from its live catalog (the Rust core decides, never the name alone). */
enum class VenicePrivacy { E2EE, PRIVATE, ANONYMIZED }
/** [effortOptions]: the reasoning levels the model takes (low, high, ...), empty when it has none; [defaultEffort] the one it uses unasked. [price]: what its tokens cost by the catalog. */
data class VeniceModel(val id: String, val name: String, val privacy: VenicePrivacy = VenicePrivacy.E2EE, val reasoning: Boolean = false,
    val effortOptions: List<String> = emptyList(), val defaultEffort: String = "", val price: ModelPrice? = null)
data class VeniceEnclave(val model: String, val fingerprint: String, val mrtd: String, val rtmrs: List<String>)

/** Fixed origins: Rust owns the protocol, while the existing Android HTTP stack owns TLS,
 * cancellation and the API key. Collateral requests NEVER receive that credential. */
internal object VeniceOrigins {
    fun authenticated(url: HttpUrl): Boolean = url.isHttps && url.host == "api.venice.ai" && url.port == 443 &&
        url.username.isEmpty() && url.password.isEmpty() && url.encodedPath.startsWith("/api/v1/")
    fun allowed(url: HttpUrl, method: String): Boolean {
        if (authenticated(url)) return when (url.encodedPath) {
            "/api/v1/models", "/api/v1/tee/attestation", "/api/v1/tee/signature" -> method == "GET"
            "/api/v1/chat/completions" -> method == "POST"
            else -> false
        }
        return url.isHttps && url.host == "pccs.phala.network" && url.port == 443 && method == "GET" &&
            url.username.isEmpty() && url.password.isEmpty() &&
            (url.encodedPath.startsWith("/sgx/certification/v4/") || url.encodedPath.startsWith("/tdx/certification/v4/"))
    }
}

/** What goes to Venice and comes back, for what the core does not hand on (prices and token counts): the path, and the answer or, when the request goes out, null. */
private typealias Exchange = (path: String, answer: ByteArray?) -> Unit

private class VeniceTransport(private val key: String, private val allowed: () -> Boolean, private val exchange: Exchange) : VeniceHttp {
    private val cancelled = AtomicBoolean(false)
    private val calls = ConcurrentHashMap.newKeySet<Call>()
    private val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(180)
    fun cancel() { cancelled.set(true); calls.forEach(Call::cancel) }

    override fun execute(request: VeniceRequest): VeniceResponse {
        fun failed() = VeniceResponse(if (cancelled.get()) 499u else 0u, emptyList(), byteArrayOf())
        if (cancelled.get() || System.nanoTime() >= deadline) return failed()
        return try {
            if (!allowed()) { cancel(); return failed() }
            val url = request.url.toHttpUrlOrNull() ?: return failed()
            if (!VeniceOrigins.allowed(url, request.method) || request.body.size > 512 * 1024) return failed()
            val builder = Request.Builder().url(url)
            // Never honor a caller-supplied Authorization header or arbitrary HTTP method.
            request.headers.forEach { h ->
                if (h.name in setOf("Content-Type", "Accept", "X-Venice-TEE-Client-Pub-Key", "X-Venice-TEE-Model-Pub-Key", "X-Venice-TEE-Signing-Algo")) builder.header(h.name, h.value)
            }
            if (VeniceOrigins.authenticated(url)) builder.header("Authorization", "Bearer $key")
            if (request.method == "POST") builder.post(request.body.toRequestBody("application/json".toMediaType())) else builder.get()
            val call = (VeniceClient.clientForTests ?: http).newCall(builder.build())
            val remaining = deadline - System.nanoTime()
            if (remaining <= 0) return failed()
            call.timeout().timeout(minOf(remaining, TimeUnit.SECONDS.toNanos(90)), TimeUnit.NANOSECONDS)
            calls.add(call)
            try {
                if (cancelled.get()) { call.cancel(); return failed() }
                exchange(url.encodedPath, null)
                call.execute().use { response ->
                    val source = response.body
                    if (source.contentLength() > MAX_BYTES) return failed()
                    val output = ByteArrayOutputStream()
                    source.byteStream().use { input ->
                        val buffer = ByteArray(8192)
                        while (true) {
                            val n = input.read(buffer)
                            if (n < 0) break
                            if (cancelled.get() || output.size() + n > MAX_BYTES) return failed()
                            output.write(buffer, 0, n)
                        }
                    }
                    val headers = response.headers.names().take(100).map { VeniceHeader(it, response.header(it).orEmpty().take(32_768)) }
                    val answer = output.toByteArray()
                    exchange(url.encodedPath, answer)
                    VeniceResponse(response.code.toUShort(), headers, answer)
                }
            } finally { calls.remove(call) }
        } catch (_: Exception) { failed() }
    }

    companion object {
        private const val MAX_BYTES = 8 * 1024 * 1024
        private val http = OkHttpClient.Builder().followRedirects(false).followSslRedirects(false)
            .connectTimeout(20, TimeUnit.SECONDS).callTimeout(90, TimeUnit.SECONDS).build()
    }
}

/** No network request runs on the UI thread. Cancelling the coroutine cancels the active
 * OkHttp calls and prevents subsequent Rust protocol steps from issuing requests. */
object VeniceClient {
    /** Used until the user picks a model, if the catalog lists it ([app.iris.agent.DefaultModel]). */
    const val DEFAULT_MODEL = "qwen-4-35b-a3b"
    private val workers = ThreadPoolExecutor(0, 2, 30, TimeUnit.SECONDS, SynchronousQueue()) { r ->
        Thread(r, "iris-venice").apply { isDaemon = true }
    }

    /** Tests answer here in place of Venice. */
    @VisibleForTesting internal var clientForTests: OkHttpClient? = null

    private val active = ConcurrentHashMap.newKeySet<VeniceTransport>()
    fun cancelActive() { active.forEach(VeniceTransport::cancel) }

    private suspend fun <T> withConnection(key: String, allowed: () -> Boolean = { true }, exchange: Exchange = { _, _ -> }, block: (VeniceConnection) -> T): T = suspendCancellableCoroutine { continuation ->
        val transport = VeniceTransport(key, allowed, exchange)
        active.add(transport)
        val task = try { workers.submit {
            try {
                VeniceConnection(transport).use { connection ->
                    val value = block(connection)
                    if (continuation.isActive) continuation.resume(value)
                }
            } catch (e: Exception) {
                if (continuation.isActive) continuation.resumeWithException(failure(e))
            } catch (_: LinkageError) {
                if (continuation.isActive) continuation.resumeWithException(CloudException(CloudFailure.FAILED))
            } finally { transport.cancel(); active.remove(transport) }
        } } catch (_: java.util.concurrent.RejectedExecutionException) {
            active.remove(transport); transport.cancel()
            continuation.resumeWithException(CloudException(CloudFailure.FAILED)); return@suspendCancellableCoroutine
        }
        continuation.invokeOnCancellation { transport.cancel(); active.remove(transport); task.cancel(true) }
    }

    /** E2EE models take only encrypted requests and need an approved runtime; the same rule as the core's. */
    fun isE2ee(model: String): Boolean = model.startsWith("e2ee-")

    /** Every online text model (E2EE, private, anonymized), sorted by the core: E2EE first, then private, then anonymized. */
    suspend fun models(key: String): List<VeniceModel> {
        var catalog: ByteArray? = null
        return withConnection(key, exchange = { _, answer -> catalog = answer }) { models(JSONArray(it.catalog()), prices(catalog)) }
    }

    private fun models(array: JSONArray, prices: Map<String, ModelPrice>): List<VeniceModel> =
        (0 until array.length()).mapNotNull { i ->
            val o = array.getJSONObject(i)
            val privacy = when (o.optString("privacy")) { "e2ee" -> VenicePrivacy.E2EE; "private" -> VenicePrivacy.PRIVATE; "anonymized" -> VenicePrivacy.ANONYMIZED; else -> null }
            val efforts = o.optJSONArray("effort_options")?.let { a -> (0 until a.length()).map(a::getString) }.orEmpty()
            privacy?.let { VeniceModel(o.getString("id"), o.optString("name").ifBlank { o.getString("id") }, it, o.optBoolean("reasoning"), efforts, o.optString("default_effort"), prices[o.getString("id")]) }
        }

    /** The dollars for a million tokens of each model in Venice's [catalog]; a model without them is missing. */
    @VisibleForTesting internal fun prices(catalog: ByteArray?): Map<String, ModelPrice> {
        val data = try { catalog?.let { JSONObject(String(it)).optJSONArray("data") } } catch (_: org.json.JSONException) { null } ?: return emptyMap()
        return (0 until data.length()).mapNotNull(data::optJSONObject).mapNotNull { model ->
            val pricing = model.optJSONObject("model_spec")?.optJSONObject("pricing")
            fun usd(name: String) = pricing?.optJSONObject(name)?.optDouble("usd")?.takeIf { it.isFinite() && it >= 0 }
            ModelPrice(usd("input") ?: return@mapNotNull null, usd("output") ?: return@mapNotNull null, usd("cache_input")).let { model.optString("id") to it }
        }.toMap()
    }

    /** Hands on what goes to the model and comes back, and not what only prepares it. */
    private fun chats(asked: (String?) -> Unit): Exchange = { path, answer -> if (path.endsWith("/chat/completions")) asked(answer?.let { String(it) }) }

    suspend fun inspect(key: String, model: String): VeniceEnclave = withConnection(key) { connection ->
        val value = JSONObject(connection.inspect(model))
        val rtmrs = value.getJSONArray("rtmrs")
        VeniceEnclave(value.getString("model"), value.getString("fingerprint"), value.getString("mrtd"), (0 until rtmrs.length()).map(rtmrs::getString))
    }
    /** [asked] gets null when the question goes out, and then the whole answer. */
    suspend fun complete(key: String, model: String, fingerprint: String, system: String, history: List<OpenRouterProtocol.Message>, user: String, asked: (String?) -> Unit = {}, allowed: () -> Boolean): String = withConnection(key, allowed, chats(asked)) { connection ->
        val context = JSONArray().apply { history.takeLast(8).forEach { put(JSONObject().put("role", it.role).put("content", it.content.take(1500))) } }
        JSONObject(connection.complete(model, fingerprint, system, context.toString(), user)).getString("text")
    }

    /** A private or anonymized model: one plaintext request over TLS, built and read by the core. Never used for an E2EE model. */
    /** [reasoning]: "" (the model's default), "off", or one of the model's levels; the core refuses anything else. */
    suspend fun completePlain(key: String, model: String, reasoning: String, system: String, history: List<OpenRouterProtocol.Message>, user: String, asked: (String?) -> Unit = {}, allowed: () -> Boolean): String = withConnection(key, allowed, chats(asked)) { connection ->
        if (isE2ee(model)) throw CloudException(CloudFailure.SECURITY)
        val context = JSONArray().apply { history.takeLast(9).forEach { put(JSONObject().put("role", it.role).put("content", it.content.take(1500))) } }
        JSONObject(connection.completePlain(model, system, context.toString(), user, reasoning)).getString("text")
    }

    private fun failure(e: Exception): CloudException {
        if (e is CloudException) return e
        // UniFFI transports a fixed Rust error code, never provider text. Fail closed for
        // unknown exceptions (including malformed bindings or response JSON).
        val code = (e as? uniffi.iris_ffi.VeniceException.Failed)?.code
        // the core's fixed code (attestation, signature, ...), never provider text: says which check failed
        app.iris.log.IrisLog.w("Venice", "failure code=${code ?: e.javaClass.simpleName}")
        return CloudException(when (code) {
            "authentication" -> CloudFailure.KEY
            "credits" -> CloudFailure.CREDITS
            "rate_limit" -> CloudFailure.RATE
            "model" -> CloudFailure.NO_MODEL
            "trust_required" -> CloudFailure.SETUP
            "attestation", "enclave_changed", "encryption", "decryption", "signature", "protocol" -> CloudFailure.SECURITY
            else -> CloudFailure.FAILED
        })
    }
}
