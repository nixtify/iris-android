package app.iris.agent

import android.content.Context
import androidx.annotation.VisibleForTesting
import app.iris.log.IrisLog
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONObject
import org.stypox.dicio.iris.lumo.LumoPreferences
import org.stypox.dicio.iris.provider.CloudProviderId
import org.stypox.dicio.iris.provider.IrisCloudPreferences

/** What is known about a saved API key. */
enum class KeyState {
    CHECKING, VALID,
    /** The provider does not take it: mistyped, expired, revoked, or not allowed from here. */
    REFUSED,
    /** The provider knows it, but it cannot spend anything. */
    NO_CREDIT,
    OFFLINE,
    /** The provider has no free request that proves a key, or gave no clear answer. */
    UNCHECKED;

    /** Asking again may give another answer without a new key. */
    val again: Boolean get() = this == NO_CREDIT || this == OFFLINE || this == UNCHECKED
}

/**
 * Asks a provider whether it takes the saved key, with a request that costs nothing and carries nothing but the key:
 *
 * - Venice: `GET /api_keys/rate_limits`, open to every kind of key; `accessPermitted` says whether it can spend. The model list is no
 *   proof, it answers without a key (docs.venice.ai, "Managing API keys").
 * - OpenRouter: `GET /key`. It knows the limit of the key, not the account's credit, so an empty account shows only with the first
 *   request (openrouter.ai/docs, "Limits").
 * - A server of the user's own: `GET /models`. Some answer it for any key, so only a refusal counts.
 * - Lumo has no key.
 *
 * Nothing is asked before the user agreed to the provider. The key goes to the provider's own address only, never into the log, and does
 * not follow a redirect.
 */
object KeyCheck {
    @VisibleForTesting internal var clientForTests: OkHttpClient? = null
    private val online by lazy {
        OkHttpClient.Builder().followRedirects(false).followSslRedirects(false).callTimeout(15, TimeUnit.SECONDS).build()
    }

    private class Question(val url: HttpUrl, val key: String)

    /** Whether there is a key for [provider] and leave to ask about it. */
    fun possible(context: Context, provider: CloudProviderId): Boolean = question(context, provider) != null

    /** Null when there is nothing to ask, or nobody may be asked. */
    suspend fun run(context: Context, provider: CloudProviderId): KeyState? {
        val question = question(context, provider) ?: return null
        val request = try { Request.Builder().url(question.url).header("Authorization", "Bearer ${question.key}").build() }
            // a character no header can carry: such a key cannot be right
            catch (_: IllegalArgumentException) { return KeyState.REFUSED }
        val state = send(request)?.let { (code, body) -> read(provider, code, body) } ?: KeyState.OFFLINE
        IrisLog.d("KeyCheck", "$provider: $state")
        return state
    }

    private fun question(context: Context, provider: CloudProviderId): Question? {
        if (!LumoPreferences.isEnabled(context) || !AiConsent.given(context, provider)) return null
        val (url, key) = when (provider) {
            CloudProviderId.VENICE -> "https://api.venice.ai/api/v1/api_keys/rate_limits" to IrisCloudPreferences.veniceKey(context)
            CloudProviderId.OPENROUTER -> "https://openrouter.ai/api/v1/key" to IrisCloudPreferences.apiKey(context)
            CloudProviderId.CUSTOM -> "${IrisCloudPreferences.customUrl(context).takeIf(IrisCloudPreferences::validCustomUrl)}/models" to IrisCloudPreferences.customKey(context)
            CloudProviderId.LUMO -> return null
        }
        return Question(url.toHttpUrlOrNull() ?: return null, key ?: return null)
    }

    private fun read(provider: CloudProviderId, code: Int, body: String): KeyState = when (code) {
        401, 403 -> KeyState.REFUSED
        402 -> KeyState.NO_CREDIT
        200 -> {
            val data = runCatching { JSONObject(body).getJSONObject("data") }.getOrNull()
            when {
                provider == CloudProviderId.VENICE && data?.has("accessPermitted") == true -> if (data.optBoolean("accessPermitted")) KeyState.VALID else KeyState.NO_CREDIT
                // without a limit of its own the field is null
                provider == CloudProviderId.OPENROUTER && data != null -> if (data.optDouble("limit_remaining", 1.0) <= 0) KeyState.NO_CREDIT else KeyState.VALID
                else -> KeyState.UNCHECKED
            }
        }
        else -> KeyState.UNCHECKED
    }

    /** Status and body, or null when the request did not get through. */
    private suspend fun send(request: Request): Pair<Int, String>? = suspendCancellableCoroutine { waiting ->
        val call = (clientForTests ?: online).newCall(request)
        waiting.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) { if (waiting.isActive) waiting.resume(null) }
            override fun onResponse(call: Call, response: Response) {
                val answer = try { response.use { it.code to it.peekBody(LIMIT).string() } } catch (_: IOException) { null }
                if (waiting.isActive) waiting.resume(answer)
            }
        })
    }

    private const val LIMIT = 1024L * 1024
}
