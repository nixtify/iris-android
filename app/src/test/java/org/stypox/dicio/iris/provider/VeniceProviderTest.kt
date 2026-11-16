package org.stypox.dicio.iris.provider

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.json.JSONArray
import uniffi.iris_ffi.VeniceConnection
import uniffi.iris_ffi.VeniceException
import uniffi.iris_ffi.VeniceHttp
import uniffi.iris_ffi.VeniceRequest
import uniffi.iris_ffi.VeniceResponse

class VeniceProviderTest : StringSpec({
    "a stored Venice credential cannot be substituted into another provider context" {
        val key = javax.crypto.KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        val store = SecretStore { key }
        val encrypted = store.encrypt("public test credential", "iris-cloud/venice-key/v1")
        store.decrypt(encrypted, "iris-cloud/venice-key/v1") shouldBe "public test credential"
        store.decrypt(encrypted, "other-provider") shouldBe null
        store.decrypt(encrypted) shouldBe null
    }
    "the credential origin cannot be replaced by a lookalike, userinfo, HTTP or another port" {
        VeniceOrigins.authenticated("https://api.venice.ai/api/v1/models".toHttpUrl()) shouldBe true
        listOf("https://api.venice.ai.evil.example/api/v1/models", "https://api.venice.ai@evil.example/api/v1/models",
            "https://user@api.venice.ai/api/v1/models", "http://api.venice.ai/api/v1/models", "https://api.venice.ai:8443/api/v1/models",
            "https://pccs.phala.network/tdx/certification/v4/tcb").forEach {
            VeniceOrigins.authenticated(it.toHttpUrl()) shouldBe false
        }
    }
    "collateral is anonymous, GET only, and limited to the PCCS API" {
        val url = "https://pccs.phala.network/tdx/certification/v4/tcb".toHttpUrl()
        VeniceOrigins.allowed(url, "GET") shouldBe true
        VeniceOrigins.authenticated(url) shouldBe false
        VeniceOrigins.allowed(url, "POST") shouldBe false
        VeniceOrigins.allowed("https://pccs.phala.network/unrelated".toHttpUrl(), "GET") shouldBe false
        VeniceOrigins.allowed("https://api.venice.ai/api/v1/api_keys".toHttpUrl(), "GET") shouldBe false
        VeniceOrigins.allowed("https://api.venice.ai/api/v1/models".toHttpUrl(), "POST") shouldBe false
    }
    "the generated Rust boundary filters models and never receives an API key" {
        val requests = mutableListOf<VeniceRequest>()
        val http = object : VeniceHttp {
            override fun execute(request: VeniceRequest): VeniceResponse {
                requests += request
                val body = """{"data":[{"id":"${VeniceClient.DEFAULT_MODEL}","model_spec":{"capabilities":{"supportsE2EE":true,"supportsTeeAttestation":true}}},{"id":"e2ee-name-only"}]}"""
                return VeniceResponse(200u, emptyList(), body.toByteArray())
            }
        }
        VeniceConnection(http).use { connection ->
            val models = JSONArray(connection.models())
            models.length() shouldBe 1
            models.getJSONObject(0).getString("id") shouldBe VeniceClient.DEFAULT_MODEL
        }
        requests.single().url shouldBe "https://api.venice.ai/api/v1/models"
        requests.single().headers.any { it.name.equals("Authorization", ignoreCase = true) } shouldBe false
    }
    "missing runtime approval stops in Rust before any network or prompt" {
        var calls = 0
        val http = object : VeniceHttp {
            override fun execute(request: VeniceRequest): VeniceResponse { calls++; return VeniceResponse(0u, emptyList(), byteArrayOf()) }
        }
        VeniceConnection(http).use { connection ->
            val error = shouldThrow<VeniceException.Failed> {
                connection.complete(VeniceClient.DEFAULT_MODEL, "", "private system", "[]", "private question")
            }
            error.code shouldBe "trust_required"
        }
        calls shouldBe 0
    }
})
