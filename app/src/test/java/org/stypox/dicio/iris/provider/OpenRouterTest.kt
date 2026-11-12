package org.stypox.dicio.iris.provider

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import org.json.JSONObject
import javax.crypto.KeyGenerator

class OpenRouterTest : StringSpec({
    val json = OpenRouterTest::class.java.getResource("/openrouter/models-sample.json")!!.readText()

    "catalog marks only models with price exactly zero as free, free first" {
        val models = OpenRouterCatalog.parse(json)
        models.filter { it.free }.all { it.promptPrice.toBigDecimal().signum() == 0 && it.completionPrice.toBigDecimal().signum() == 0 } shouldBe true
        models.first().free shouldBe true
        models.any { !it.free } shouldBe true
    }

    "tool support comes from supported_parameters, not from the name" {
        val models = OpenRouterCatalog.parse(json)
        models.first { it.id.contains("content-safety") }.tools shouldBe false
        models.first { it.id.contains("flint") }.tools shouldBe true
    }

    "paid models are hidden until the user allows them" {
        val models = OpenRouterCatalog.parse(json)
        OpenRouterCatalog.selectable(models, false).all { it.free } shouldBe true
        OpenRouterCatalog.selectable(models, true).size shouldBe models.filter { (it.contextLength ?: Int.MAX_VALUE) >= OpenRouterCatalog.MIN_CONTEXT }.size
    }

    "malformed or negative prices are skipped" {
        val bad = """{"data":[{"id":"a/b","name":"x","pricing":{"prompt":"-1","completion":"0"},"context_length":9000},
            {"id":"c/d","name":"y","pricing":{"prompt":"abc","completion":"0"},"context_length":9000}]}"""
        OpenRouterCatalog.parse(bad).isEmpty() shouldBe true
        OpenRouterCatalog.parse("""{"nothing":1}""").isEmpty() shouldBe true
    }

    "request body offers one controlled function only for tool models and denies data collection on request" {
        val body = JSONObject(OpenRouterProtocol.requestBody("m/x", "sys", emptyList(), "hi", listOf("alarm", "weather"), true, true))
        body.getJSONArray("tools").length() shouldBe 1
        body.getJSONObject("provider").getString("data_collection") shouldBe "deny"
        val plain = JSONObject(OpenRouterProtocol.requestBody("m/x", "sys", emptyList(), "hi", listOf("alarm"), false, false))
        plain.has("tools") shouldBe false
        plain.has("provider") shouldBe false
    }

    "tool call becomes the strict protocol with our own request id" {
        val call = OpenRouterResult.ToolCall("iris_skill", """{"request":"EVIL","skill":"alarm","command":"wecker 7 uhr"}""")
        val p = JSONObject(OpenRouterProtocol.toProtocol(call, "req-1"))
        p.getString("request") shouldBe "req-1"
        p.getString("type") shouldBe "tool"
        shouldThrow<CloudException> { OpenRouterProtocol.toProtocol(OpenRouterResult.ToolCall("shell", "{}"), "r") }
        shouldThrow<CloudException> { OpenRouterProtocol.toProtocol(OpenRouterResult.ToolCall("iris_skill", "not json"), "r") }
    }

    "plain text becomes a reply, error codes map to actionable failures" {
        JSONObject(OpenRouterProtocol.toProtocol(OpenRouterResult.Content("Hallo"), "r")).getString("type") shouldBe "reply"
        for ((code, f) in listOf(401 to CloudFailure.KEY, 402 to CloudFailure.CREDITS, 429 to CloudFailure.RATE, 502 to CloudFailure.MODEL_DOWN, 500 to CloudFailure.FAILED)) {
            shouldThrow<CloudException> { OpenRouterProtocol.parseResponse(code, """{"error":{"code":$code,"message":"x"}}""") }.failure shouldBe f
        }
        val ok = OpenRouterProtocol.parseResponse(200, """{"choices":[{"message":{"content":"Hi"}}]}""")
        (ok as OpenRouterResult.Content).text shouldBe "Hi"
    }

    "secret store round trip, tamper and wrong key give no clear text" {
        val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        val store = SecretStore { key }
        val enc = store.encrypt("sk-or-secret-123456")
        enc shouldNotContain "secret"
        store.decrypt(enc) shouldBe "sk-or-secret-123456"
        val bytes = java.util.Base64.getDecoder().decode(enc); bytes[bytes.size - 1] = (bytes[bytes.size - 1].toInt() xor 1).toByte()
        store.decrypt(java.util.Base64.getEncoder().encodeToString(bytes)) shouldBe null
        val other = SecretStore { KeyGenerator.getInstance("AES").apply { init(256) }.generateKey() }
        other.decrypt(enc) shouldBe null
        store.decrypt("garbage") shouldBe null
    }
})
