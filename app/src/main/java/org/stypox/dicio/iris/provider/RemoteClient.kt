package org.stypox.dicio.iris.provider

import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** User-initiated HTTPS only; no redirects carrying vendor-specific API-key headers and no HTTP logging. */
class RemoteClient(private val http: OkHttpClient = OkHttpClient.Builder().followRedirects(false).followSslRedirects(false).callTimeout(60,TimeUnit.SECONDS).build()) {
    fun cancelAll() = http.dispatcher.cancelAll()
    private data class ResponseData(val code:Int,val text:String,val retry:String?)
    private suspend fun execute(request:Request):ResponseData = suspendCancellableCoroutine { continuation ->
        val call=http.newCall(request);continuation.invokeOnCancellation { call.cancel() }
        call.enqueue(object:Callback {
            override fun onFailure(call:Call,e:IOException) { if(continuation.isActive) continuation.resumeWithException(CloudException(if(e is java.io.InterruptedIOException) CloudFailure.TIMEOUT else CloudFailure.FAILED)) }
            override fun onResponse(call:Call,response:Response) {
                response.use { r ->
                    try {
                        if(r.body?.contentLength()?.let { it>2_000_000 }==true) throw IOException("response size")
                        val output=java.io.ByteArrayOutputStream()
                        r.body?.byteStream()?.let { input ->
                            val buffer=ByteArray(8192)
                            while(output.size()<=2_000_000) {
                                val count=input.read(buffer,0,minOf(buffer.size,2_000_001-output.size()))
                                if(count<0) break
                                output.write(buffer,0,count)
                            }
                        }
                        val bytes=output.toByteArray()
                        if(bytes.size>2_000_000) throw IOException("response size")
                        if(continuation.isActive) continuation.resume(ResponseData(r.code,bytes.toString(Charsets.UTF_8),r.header("Retry-After")))
                    } catch(_:Exception) { if(continuation.isActive) continuation.resumeWithException(CloudException(CloudFailure.FAILED)) }
                }
            }
        })
    }
    private fun request(service:CloudService,key:String?,url:String):Request.Builder {
        require(url.startsWith("https://"))
        return Request.Builder().url(url).apply { RemoteProtocol.headers(service,key).forEach { (k,v)->header(k,v) } }
    }
    suspend fun models(service:CloudService,key:String?):List<RemoteProtocol.Model> {
        val url=service.models ?: return service.defaults.map { RemoteProtocol.Model(it,it) }
        val result=execute(request(service,key,url).build())
        if(result.code !in 200..299) throw CloudException(OpenRouterProtocol.failureFor(result.code))
        return RemoteProtocol.models(service,result.text)
    }
    suspend fun complete(service:CloudService,key:String?,model:String,system:String,history:List<OpenRouterProtocol.Message>,user:String):OpenRouterResult {
        val body=RemoteProtocol.body(service,model,system,history,user)
        val reply=execute(request(service,key,RemoteProtocol.endpoint(service,model)).post(body.toRequestBody("application/json".toMediaType())).build())
        return RemoteProtocol.parse(service,reply.code,reply.text,reply.retry)
    }
}
