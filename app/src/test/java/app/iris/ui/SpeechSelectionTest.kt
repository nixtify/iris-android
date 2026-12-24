package app.iris.ui

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import com.anisync.android.presentation.onboarding.recognizerAvailable
import com.anisync.android.presentation.onboarding.OnboardingStep

class SpeechSelectionTest : StringSpec({
    "an unrelated service cannot replace a removed chosen recognizer in the readiness indicator" {
        recognizerAvailable("removed", setOf("other")) shouldBe false
        recognizerAvailable("chosen", setOf("chosen")) shouldBe true
    }
    "the system default needs some recognition service on the phone" {
        recognizerAvailable(null, emptySet()) shouldBe false
        recognizerAvailable(null, setOf("external")) shouldBe true
    }
    "the online AI comes right after welcome" {
        OnboardingStep.WELCOME.next shouldBe OnboardingStep.AI
        OnboardingStep.AI.previous shouldBe OnboardingStep.WELCOME
        OnboardingStep.WELCOME.previous shouldBe null
        OnboardingStep.DONE.next shouldBe null
    }
})
