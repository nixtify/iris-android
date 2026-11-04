package org.stypox.dicio.iris.music

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONObject

/**
 * AudD (https://audd.io), an optional second provider. Unlike the Shazam path it receives the recorded 8 seconds of
 * audio itself, so it is only used when the user picked it in Settings and added their own AudD token. The token is
 * sent only to api.audd.io and never logged.
 */
internal object AuddClient {
    private val client by lazy { OkHttpClient.Builder().callTimeout(25, TimeUnit.SECONDS).build() }

    /** 16 kHz mono 16-bit PCM wrapped in a WAV header. */
    fun wav(samples: ShortArray): ByteArray {
        val data = ByteBuffer.allocate(samples.size * 2).order(ByteOrder.LITTLE_ENDIAN).also { b -> samples.forEach { b.putShort(it) } }.array()
        val out = ByteArrayOutputStream()
        val h = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        h.put("RIFF".toByteArray()).putInt(36 + data.size).put("WAVE".toByteArray()).put("fmt ".toByteArray())
            .putInt(16).putShort(1).putShort(1).putInt(16_000).putInt(32_000).putShort(2).putShort(16)
            .put("data".toByteArray()).putInt(data.size)
        out.write(h.array()); out.write(data)
        return out.toByteArray()
    }

    fun parse(raw: String): MusicResult = try {
        if (raw.length > 262_144) MusicResult.Failed(MusicFailure.RESPONSE)
        else {
            val json = JSONObject(raw)
            when (json.optString("status")) {
                "success" -> {
                    val r = json.optJSONObject("result")
                    val title = (r?.opt("title") as? String)?.trim()?.takeIf { it.isNotBlank() && it.length <= 300 }
                    if (r == null || json.isNull("result")) MusicResult.NoMatch
                    else if (title == null) MusicResult.Failed(MusicFailure.RESPONSE)
                    else MusicResult.Found(RecognizedTrack(title, (r.opt("artist") as? String)?.trim()?.takeIf { it.isNotBlank() }?.take(300), null, https(r.optString("song_link"))))
                }
                else -> MusicResult.Failed(MusicFailure.NETWORK)
            }
        }
    } catch (_: Exception) { MusicResult.Failed(MusicFailure.RESPONSE) }

    private fun https(v: String?): String? = v?.takeIf { it.length < 2048 && it.startsWith("https://") }

    suspend fun recognize(token: String, wav: ByteArray): MusicResult = suspendCancellableCoroutine { c ->
        val body = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart("api_token", token)
            .addFormDataPart("file", "sample.wav", wav.toRequestBody("audio/wav".toMediaType()))
            .build()
        val call = client.newCall(Request.Builder().url("https://api.audd.io/").post(body).build())
        c.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) { if (c.isActive) c.resume(MusicResult.Failed(MusicFailure.NETWORK)) }
            override fun onResponse(call: Call, response: Response) {
                val result = response.use { r ->
                    if (r.code == 429) MusicResult.Failed(MusicFailure.RATE_LIMIT)
                    else if (!r.isSuccessful) MusicResult.Failed(MusicFailure.NETWORK)
                    else parse(r.body?.string().orEmpty().take(262_144))
                }
                if (c.isActive) c.resume(result)
            }
        })
    }
}

/** Test access to the AudD pure parts (the client itself is internal). */
object AuddClientForTest {
    fun parse(raw: String): MusicResult = AuddClient.parse(raw)
    fun wav(samples: ShortArray): ByteArray = AuddClient.wav(samples)
}
