package org.stypox.dicio.iris.music

import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

/** On-demand fingerprint request. No audio file, GPS, account token or persistent device ID is sent. */
internal object ShazamClient {
    private val client by lazy { OkHttpClient.Builder().callTimeout(20,TimeUnit.SECONDS).build() }
    suspend fun recognize(json: String): MusicResult = suspendCancellableCoroutine { continuation ->
        val request=Request.Builder().url("https://amp.shazam.com/discovery/v5/en/US/android/-/tag/${UUID.randomUUID()}/${UUID.randomUUID()}?sync=true&webv3=true&sampling=true")
            .header("User-Agent","Iris/SongRec-compatible Android").post(json.toRequestBody("application/json".toMediaType())).build()
        val call=client.newCall(request)
        continuation.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call,e: IOException) { app.iris.log.IrisLog.w("Song", "shazam: request failed ${e.javaClass.simpleName}"); if(continuation.isActive)continuation.resume(MusicResult.Failed(MusicFailure.NETWORK)) }
            override fun onResponse(call: Call,response: Response) {
                val result=response.use { r ->
                    app.iris.log.IrisLog.d("Song", "shazam: http ${r.code}")
                    if(r.code==429) MusicResult.Failed(MusicFailure.RATE_LIMIT)
                    else if(!r.isSuccessful) MusicResult.Failed(MusicFailure.NETWORK)
                    else try {
                        val stream=r.body?.byteStream() ?: return@use MusicResult.Failed(MusicFailure.RESPONSE)
                        val out=java.io.ByteArrayOutputStream();val buffer=ByteArray(8192)
                        while(true) { val n=stream.read(buffer);if(n<0)break;if(out.size()+n>524_288)return@use MusicResult.Failed(MusicFailure.RESPONSE);out.write(buffer,0,n) }
                        ShazamProtocol.parse(out.toString("UTF-8"))
                    } catch (_: Exception) { MusicResult.Failed(MusicFailure.RESPONSE) }
                }
                if(continuation.isActive)continuation.resume(result)
            }
        })
    }
}
