package app.iris.provider

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.assertions.throwables.shouldThrow
import kotlinx.coroutines.*
import okhttp3.*
import okhttp3.ResponseBody.Companion.toResponseBody
import org.stypox.dicio.iris.provider.*
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Synthetic in-process transports; no request, key or content goes to an external service. */
class CloudClientTest : StringSpec({
    fun service(id:CloudProviderId)=CloudCatalog.find(id)!!
    fun response(request:Request,code:Int,body:String)=Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(code).message("fixture").body(body.toResponseBody()).build()
    "short normal bodies do not require the maximum byte count" {
        val http=OkHttpClient.Builder().addInterceptor { chain ->
            chain.request().url.host shouldBe "api.anthropic.com"
            chain.request().header("x-api-key") shouldBe "fixture-key"
            chain.request().header("Authorization") shouldBe null
            response(chain.request(),200,"""{"content":[{"type":"text","text":"answer"}]}""")
        }.build()
        RemoteClient(http).complete(service(CloudProviderId.ANTHROPIC),"fixture-key","example-model","rules",emptyList(),"question") shouldBe OpenRouterResult.Content("answer")
    }
    "free and fixed catalogues do not make a network request" {
        val http=OkHttpClient.Builder().addInterceptor { error("unexpected network request") }.build()
        RemoteClient(http).models(service(CloudProviderId.FREE),null).map { it.id } shouldBe listOf("fast","expert")
        RemoteClient(http).models(service(CloudProviderId.PERPLEXITY),"fixture-key").size shouldBe 4
    }
    "model queries authenticate at the selected provider only" {
        val http=OkHttpClient.Builder().addInterceptor { chain ->
            chain.request().url.host shouldBe "generativelanguage.googleapis.com"
            chain.request().header("x-goog-api-key") shouldBe "fixture-key"
            chain.request().header("Authorization") shouldBe null
            response(chain.request(),200,"""{"models":[{"name":"models/example","supportedGenerationMethods":["generateContent"]}]}""")
        }.build()
        RemoteClient(http).models(service(CloudProviderId.GEMINI),"fixture-key").single().id shouldBe "example"
    }
    "oversized and redirect responses cannot become a successful answer" {
        for((code,body) in listOf(302 to "{}",200 to "x".repeat(2_000_001))) {
            val http=OkHttpClient.Builder().addInterceptor { response(it.request(),code,body) }.build()
            shouldThrow<CloudException> { RemoteClient(http).complete(service(CloudProviderId.GROQ),"fixture-key","example","rules",emptyList(),"question") }
        }
    }
    "cancellation really cancels the outstanding HTTP call" { coroutineScope {
        val started=CountDownLatch(1);val finished=CountDownLatch(1)
        val http=OkHttpClient.Builder().addInterceptor { chain ->
            started.countDown()
            try { while(!chain.call().isCanceled()) Thread.sleep(10) }
            finally { finished.countDown() }
            throw java.io.IOException("cancelled fixture")
        }.build()
        val job=launch(Dispatchers.Default) { RemoteClient(http).complete(service(CloudProviderId.GROQ),"fixture-key","example","rules",emptyList(),"question") }
        withContext(Dispatchers.IO) { started.await(5,TimeUnit.SECONDS) } shouldBe true
        job.cancelAndJoin()
        withContext(Dispatchers.IO) { finished.await(5,TimeUnit.SECONDS) } shouldBe true
    } }
})
