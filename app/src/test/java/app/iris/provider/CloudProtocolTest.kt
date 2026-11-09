package app.iris.provider

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.assertions.throwables.shouldThrow
import org.json.JSONArray
import org.json.JSONObject
import org.stypox.dicio.iris.provider.*

class CloudProtocolTest : StringSpec({
    fun service(id:CloudProviderId)=CloudCatalog.find(id)!!
    "all remote Kai endpoints match the pinned upstream metadata; no local inference" {
        val raw=CloudProtocolTest::class.java.getResourceAsStream("/cloud/kai_providers.json")!!.bufferedReader().use { it.readText() }
        val data=JSONArray(raw)
        CloudCatalog.services.size shouldBe data.length()
        (CloudCatalog.services.map { it.id }.toSet().size) shouldBe CloudCatalog.services.size
        (CloudProviderId.entries.toSet()-setOf(CloudProviderId.LUMO,CloudProviderId.OPENROUTER,CloudProviderId.CUSTOM)) shouldBe CloudCatalog.services.map { it.id }.toSet()
        for(i in 0 until data.length()) {
            val o=data.getJSONObject(i);val s=service(CloudProviderId.valueOf(o.getString("id")))
            s.chat shouldBe o.getString("chat")
            s.models shouldBe if(o.isNull("models")) null else o.getString("models")
            java.net.URI(s.chat).scheme shouldBe "https"
        }
    }
    "Anthropic has its own authentication and messages format" {
        val s=service(CloudProviderId.ANTHROPIC)
        RemoteProtocol.headers(s,"fixture-key")["anthropic-version"] shouldBe "2023-06-01"
        RemoteProtocol.headers(s,"fixture-key").containsKey("Authorization") shouldBe false
        val body=JSONObject(RemoteProtocol.body(s,"example-model","rules",emptyList(),"question"))
        body.getString("system") shouldBe "rules"
        body.has("temperature") shouldBe false
        body.getJSONArray("messages").getJSONObject(0).getString("role") shouldBe "user"
        val r=RemoteProtocol.parse(s,200,"""{"content":[{"type":"thinking","thinking":"private"},{"type":"text","text":"answer"}]}""")
        r shouldBe OpenRouterResult.Content("answer")
    }
    "Gemini uses an API key header, escaped model path and separate system instruction" {
        val s=service(CloudProviderId.GEMINI)
        RemoteProtocol.headers(s,"fixture-key").keys shouldBe setOf("x-goog-api-key")
        RemoteProtocol.endpoint(s,"models/example-model") shouldBe s.chat+"example-model:generateContent"
        shouldThrow<IllegalArgumentException> { RemoteProtocol.endpoint(s,"../../other-host?key=bad") }
        val body=JSONObject(RemoteProtocol.body(s,"example-model","rules",listOf(OpenRouterProtocol.Message("user","prior question"),OpenRouterProtocol.Message("assistant","prior")),"question"))
        body.getJSONArray("contents").getJSONObject(1).getString("role") shouldBe "model"
        body.getJSONObject("systemInstruction").getJSONArray("parts").getJSONObject(0).getString("text") shouldBe "rules"
        RemoteProtocol.parse(s,200,"""{"candidates":[{"content":{"parts":[{"thought":true,"text":"private"},{"text":"answer"}]}}]}""") shouldBe OpenRouterResult.Content("answer")
    }
    "new direct OpenAI families use Responses, gateways stay on chat completions" {
        val s=service(CloudProviderId.OPEN_AI)
        for(model in listOf("gpt-5.6-sol","gpt-5.10-example","gpt-6-example")) {
            RemoteProtocol.endpoint(s,model) shouldBe "https://api.openai.com/v1/responses"
            val body=JSONObject(RemoteProtocol.body(s,model,"rules",emptyList(),"hello"))
            body.has("input") shouldBe true;body.has("max_output_tokens") shouldBe true
        }
        val gateway=service(CloudProviderId.REQUESTY)
        RemoteProtocol.endpoint(gateway,"openai/gpt-5.6-sol") shouldBe gateway.chat
        val body=JSONObject(RemoteProtocol.body(s,"gpt-5-example","rules",emptyList(),"hello"))
        body.has("max_completion_tokens") shouldBe true
        body.has("max_tokens") shouldBe false
    }
    "Responses success can contain error null; thought summaries are not exposed" {
        RemoteProtocol.parse(service(CloudProviderId.OPEN_AI),200,"""{"status":"completed","error":null,"output":[{"type":"reasoning","summary":[{"text":"private"}]},{"type":"message","content":[{"type":"output_text","text":"answer"}]}]}""") shouldBe OpenRouterResult.Content("answer")
    }
    "all OpenAI-compatible vendors serialize text requests without OpenRouter-specific routing flags" {
        CloudCatalog.services.filter { it.wire==Wire.OPENAI }.forEach { s ->
            val body=JSONObject(RemoteProtocol.body(s,"example-model","rules",emptyList(),"question"))
            body.has("provider") shouldBe false
            body.has("tools") shouldBe false
            body.getJSONArray("messages").getJSONObject(0).getString("role") shouldBe "system"
            RemoteProtocol.parse(s,200,"""{"choices":[{"message":{"content":"answer"}}]}""") shouldBe OpenRouterResult.Content("answer")
        }
    }
    "vendor model formats include arrays Anthropic names and Gemini generation methods" {
        RemoteProtocol.models(service(CloudProviderId.TOGETHER),"""[{"id":"chat-model","type":"chat"},{"id":"embedding","type":"embedding"}]""").map { it.id } shouldBe listOf("chat-model")
        RemoteProtocol.models(service(CloudProviderId.GEMINI),"""{"models":[{"name":"models/example","supportedGenerationMethods":["generateContent"]},{"name":"models/embedding","supportedGenerationMethods":["embedContent"]}]}""").map { it.id } shouldBe listOf("example")
        RemoteProtocol.models(service(CloudProviderId.ANTHROPIC),"""{"data":[{"id":"example-model","display_name":"Example Model"}]}""").single().name shouldBe "Example Model"
        RemoteProtocol.models(service(CloudProviderId.GROQ),"""{"data":[{"id":"off","active":false},{"id":"on","active":true}]}""").map { it.id } shouldBe listOf("on")
        RemoteProtocol.models(service(CloudProviderId.OPEN_AI),"""{"data":[{"id":"text-embedding-example"},{"id":"gpt-example"}]}""").map { it.id } shouldBe listOf("gpt-example")
    }
    "disabling paid OpenRouter models also sets a server-side zero-price ceiling" {
        val body=JSONObject(OpenRouterProtocol.requestBody("example","rules",emptyList(),"hello",emptyList(),false,true,freeOnly=true))
        val routing=body.getJSONObject("provider")
        routing.getString("data_collection") shouldBe "deny"
        for(field in listOf("prompt","completion","request")) routing.getJSONObject("max_price").getString(field) shouldBe "0"
        JSONObject(OpenRouterProtocol.requestBody("example","rules",emptyList(),"hello",emptyList(),false,false)).has("provider") shouldBe false
    }
    "trimmed history is user-first even when the size cap discarded the leading user turn" {
        for(service in CloudCatalog.services) {
            val body=JSONObject(RemoteProtocol.body(service,"example-model","rules",listOf(OpenRouterProtocol.Message("assistant","orphan"),OpenRouterProtocol.Message("user","previous question"),OpenRouterProtocol.Message("assistant","previous answer")),"next question"))
            val turns=body.getJSONArray(if(service.wire==Wire.GEMINI) "contents" else "messages")
            turns.getJSONObject(if(service.wire==Wire.OPENAI) 1 else 0).getString("role") shouldBe "user"
        }
    }
    "provider errors and empty or malformed results never become success" {
        for(s in CloudCatalog.services) {
            shouldThrow<CloudException> { RemoteProtocol.parse(s,429,"{}","25") }.failure shouldBe CloudFailure.RATE
            shouldThrow<CloudException> { RemoteProtocol.parse(s,200,"{}") }
            shouldThrow<CloudException> { RemoteProtocol.parse(s,200,"not json") }
        }
    }
})
