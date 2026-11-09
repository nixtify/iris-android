package app.iris.voice

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

class VoiceTurnCaptureTest : StringSpec({
    "manual send waits for the final decode rather than posting the partial immediately" {
        val turn=VoiceTurnCapture();turn.recordPartial("set an alarm")
        turn.requestForceSend() shouldBe true
        turn.recordFinal("set an alarm for tomorrow at one")
        turn.finish() shouldBe "set an alarm for tomorrow at one"
    }
    "a forced turn without a final uses only the transcript visible when tapped" {
        val turn=VoiceTurnCapture();turn.recordPartial("Timer zehn Minuten")
        turn.requestForceSend() shouldBe true
        turn.recordPartial("late background noise")
        turn.finish() shouldBe "Timer zehn Minuten"
    }
    "double tap and a late second completion never submit twice" {
        val turn=VoiceTurnCapture();turn.recordPartial("What time is it?")
        turn.requestForceSend() shouldBe true
        turn.requestForceSend() shouldBe false
        turn.recordFinal("What time is it?")
        turn.finish() shouldBe "What time is it?"
        turn.recordFinal("late final")
        turn.finish() shouldBe null
    }
    "no words or the loading placeholder never become a command" {
        for(text in listOf(""," ","…","...")) {
            val turn=VoiceTurnCapture();turn.recordPartial(text);turn.requestForceSend()
            turn.finish() shouldBe null
        }
    }
    "stop can still flush words before the first partial exists" {
        val turn=VoiceTurnCapture();turn.requestForceSend() shouldBe true
        turn.recordFinal("Wie spät ist es?")
        turn.finish() shouldBe "Wie spät ist es?"
    }
    "leaving voice mode or the foreground cancels a forced submission" {
        val turn=VoiceTurnCapture();turn.recordPartial("sensitive words");turn.requestForceSend();turn.cancel()
        turn.recordFinal("late decode")
        turn.finish() shouldBe null
        turn.requestForceSend() shouldBe false
    }
    "normal silence-based sending stays final-only" {
        val turn=VoiceTurnCapture();turn.recordPartial("unstable partial")
        turn.finish() shouldBe null
        val normal=VoiceTurnCapture();normal.recordFinal("final words")
        normal.requestForceSend() shouldBe false
        normal.finish() shouldBe "final words"
    }
})
