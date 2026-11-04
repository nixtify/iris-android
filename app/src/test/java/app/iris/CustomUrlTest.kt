package app.iris

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import org.stypox.dicio.iris.provider.IrisCloudPreferences

class CustomUrlTest : StringSpec({
    "https and local http addresses are accepted, others are not" {
        IrisCloudPreferences.validCustomUrl("https://api.groq.com/openai/v1") shouldBe true
        IrisCloudPreferences.validCustomUrl("http://192.168.1.5:11434/v1") shouldBe true
        IrisCloudPreferences.validCustomUrl("http://localhost:8080/v1") shouldBe true
        IrisCloudPreferences.validCustomUrl("http://example.com/v1") shouldBe false
        IrisCloudPreferences.validCustomUrl("not a url") shouldBe false
    }
})
