package app.iris.ui

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import com.anisync.android.presentation.onboarding.recognizerAvailable
import com.anisync.android.presentation.onboarding.OnboardingStep

class SpeechSelectionTest : StringSpec({
    "internal recognition requires its model and is independent of external services" {
        recognizerAvailable(true, true, null, emptySet()) shouldBe true
        recognizerAvailable(true, false, null, setOf("external")) shouldBe false
    }
    "an unrelated service cannot replace a removed chosen recognizer in the readiness indicator" {
        recognizerAvailable(false, true, "removed", setOf("other")) shouldBe false
        recognizerAvailable(false, false, "chosen", setOf("chosen")) shouldBe true
    }
    "system default requires an external service and ignores internal model presence" {
        recognizerAvailable(false, true, null, emptySet()) shouldBe false
        recognizerAvailable(false, false, null, setOf("external")) shouldBe true
    }
    "back from the first configuration step returns to welcome" {
        OnboardingStep.LISTEN.previous shouldBe OnboardingStep.WELCOME
        OnboardingStep.WELCOME.previous shouldBe null
        OnboardingStep.DONE.next shouldBe null
    }
})
