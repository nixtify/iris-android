package org.stypox.dicio.iris.ui

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.assertions.throwables.shouldThrow

class SetupProgressTest : StringSpec({
    "setup accounts for all original STT and TTS pages and four shared pages" {
        val flow = SetupProgress(7, 7)
        flow.total shouldBe 18
        flow.position(0) shouldBe 1
        flow.position(1, 7) shouldBe 8
        flow.position(2, 1) shouldBe 9
        flow.position(2, 7) shouldBe 15
        flow.position(3) shouldBe 16
        flow.position(4) shouldBe 17
        flow.position(5) shouldBe 18
    }
    "remaining pages never become negative and the last review is zero" {
        val flow = SetupProgress(6, 7)
        flow.remaining(1, 6) shouldBe 10
        flow.remaining(2, 100) shouldBe 3
        flow.remaining(5) shouldBe 0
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
