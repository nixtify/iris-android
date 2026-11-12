package app.iris

import app.iris.skills.TrackerCoverPolicy
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

class TrackerCoverPolicyTest : StringSpec({
    "remote images are blocked until separately approved" {
        TrackerCoverPolicy.model("https://example.invalid/cover.jpg",false) shouldBe null
    }
    "an approved HTTPS cover can be loaded" {
        TrackerCoverPolicy.model("https://example.invalid/cover.jpg",true) shouldBe "https://example.invalid/cover.jpg"
    }
    "local provider and resource covers need no network consent" {
        TrackerCoverPolicy.model("content://example.invalid/covers/1",false) shouldBe "content://example.invalid/covers/1"
        TrackerCoverPolicy.model("android.resource://example.invalid/drawable/cover",false) shouldBe "android.resource://example.invalid/drawable/cover"
    }
    "untrusted file paths insecure protocols and embedded credentials are not images" {
        listOf("file:///private/example.jpg","http://example.invalid/a","javascript:alert(1)","https://user:pass@example.invalid/a").forEach {
            TrackerCoverPolicy.model(it,true) shouldBe null
        }
    }
    "malformed or missing models cannot trigger requests" {
        listOf(null,"","not a URI","https:///missing-host","content:/missing-authority").forEach {
            TrackerCoverPolicy.model(it,true) shouldBe null
        }
    }
    "revoking consent blocks the same remote URL again" {
        val url="https://example.invalid/cover.jpg"
        TrackerCoverPolicy.model(url,true) shouldBe url
        TrackerCoverPolicy.model(url,false) shouldBe null
    }
})
