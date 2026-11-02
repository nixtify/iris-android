package org.stypox.dicio.iris.ui

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.assertions.throwables.shouldThrow

class SetupProgressTest : StringSpec({
    "Iris setup contains only microphone model voice and two shared pages" {
        val flow = SetupProgress(2, 3)
        flow.total shouldBe 7
        flow.position(0) shouldBe 1
        flow.position(1, 2) shouldBe 3
        flow.position(2, 1) shouldBe 4
        flow.position(2, 3) shouldBe 6
        flow.position(3) shouldBe 7
    }
    "remaining pages clamp and legacy final stages resolve to review" {
        val flow = SetupProgress(2, 3)
        flow.remaining(1, 2) shouldBe 4
        flow.remaining(2, 100) shouldBe 1
        flow.remaining(3) shouldBe 0
        flow.position(5) shouldBe 7
    }
    "invalid empty flows cannot create a fake completion" {
        shouldThrow<IllegalArgumentException> { SetupProgress(0,7) }
        shouldThrow<IllegalArgumentException> { SetupProgress(7,0) }
    }
    "original settings are registered without colliding routes in the same graph" {
        val stt = app.marmalade.stt.ui.IrisSttPages
        val tts = app.marmalade.tts.ui.IrisTtsPages
        (stt + tts).distinct().size shouldBe stt.size + tts.size
        stt.all { it.startsWith("stt/") } shouldBe true
        tts.all { it.startsWith("tts/") } shouldBe true
        stt.contains(app.marmalade.stt.ui.Routes.CleanupDictionary) shouldBe true
        tts.contains(app.marmalade.tts.ui.Routes.EffectEditor) shouldBe true
        tts.contains(app.marmalade.tts.ui.Routes.ReaderPattern) shouldBe true
    }
})
