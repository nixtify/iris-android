package app.iris

import app.iris.assistant.AssistantInvocation
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

class AssistantInvocationTest : StringSpec({
    "assistant and voice-command gestures request the microphone" {
        AssistantInvocation.listen("android.intent.action.ASSIST", null) shouldBe true
        AssistantInvocation.listen("android.intent.action.VOICE_COMMAND", null) shouldBe true
    }
    "opening the overlay from Settings does not silently record" {
        AssistantInvocation.listen(null, null) shouldBe false
        AssistantInvocation.listen("android.intent.action.VIEW", null) shouldBe false
    }
    "an explicit invocation takes precedence" {
        AssistantInvocation.listen("android.intent.action.ASSIST", false) shouldBe false
        AssistantInvocation.listen(null, true) shouldBe true
    }
})
