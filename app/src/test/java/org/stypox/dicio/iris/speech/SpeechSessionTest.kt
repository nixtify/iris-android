package org.stypox.dicio.iris.speech

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

class SpeechSessionTest : StringSpec({
    "a reply arriving before engine initialization is delivered once the engine is ready" {
        val sent=mutableListOf<Pair<String,String>>()
        val session=SpeechSession({text,id -> sent.add(id to text); true},{ error("Unexpected failure") })
        session.speak("Es ist dreizehn Uhr.")
        sent.size shouldBe 0; session.phase shouldBe SpeechPhase.PREPARING
        session.onReady(); session.onReady()
        sent.map { it.second } shouldBe listOf("Es ist dreizehn Uhr.")
    }
    "queued replies retain their order and actual start is distinct from preparation" {
        val sent=mutableListOf<Pair<String,String>>()
        val session=SpeechSession({text,id -> sent.add(id to text); true},{})
        session.speak("A"); session.speak("B"); session.onReady()
        sent.map { it.second } shouldBe listOf("A","B")
        session.phase shouldBe SpeechPhase.PREPARING
        session.onStart(sent.first().first); session.phase shouldBe SpeechPhase.SPEAKING
        session.onDone(sent.first().first); session.phase shouldBe SpeechPhase.PREPARING
        session.onStart(sent.last().first); session.onDone(sent.last().first)
        session.phase shouldBe SpeechPhase.IDLE
    }
    "a completion waits for cold initialization and every accepted reply" {
        val ids=mutableListOf<String>(); var done=0
        val session=SpeechSession({_,id -> ids.add(id); true},{})
        session.speak("A"); session.speak("B"); session.whenFinished { done++ }
        done shouldBe 0; session.onReady()
        session.onDone(ids.first()); done shouldBe 0
        session.onDone(ids.last()); done shouldBe 1
    }
    "barge-in cancels pending speech and microphone reopening" {
        var sent=0; var done=0
        val session=SpeechSession({_,_ -> sent++; true},{})
        session.speak("Alte Antwort"); session.whenFinished { done++ }; session.stop(); session.onReady()
        sent shouldBe 0; done shouldBe 0; session.phase shouldBe SpeechPhase.IDLE
    }
    "a late completion from cancelled speech cannot finish a newer answer" {
        val ids=mutableListOf<String>(); var done=0
        val session=SpeechSession({_,id -> ids.add(id); true},{})
        session.onReady(); session.speak("A"); val old=ids.last(); session.stop()
        session.speak("B"); session.whenFinished { done++ }
        session.onDone(old); done shouldBe 0
        session.onDone(ids.last()); done shouldBe 1
    }
    "leaving the activity suppresses late initialization and start callbacks" {
        var sent=0
        val session=SpeechSession({_,_ -> sent++; true},{})
        session.speak("A"); session.close(); session.onReady(); session.onStart("iris_1"); session.speak("B")
        sent shouldBe 0; session.phase shouldBe SpeechPhase.IDLE
    }
    "failed synthesis cancels automatic reopening without leaving a busy state" {
        val ids=mutableListOf<String>(); var done=0
        val session=SpeechSession({_,id -> ids.add(id); true},{})
        session.onReady(); session.speak("A"); session.whenFinished { done++ }; session.onError(ids.single())
        done shouldBe 0; session.busy shouldBe false
    }
    "native enqueue errors are visible and do not leave a stuck preparing state" {
        val failures=mutableListOf<String>()
        val session=SpeechSession({_,_ -> false},{ failures.add(it) })
        session.speak("A"); session.onReady()
        failures shouldBe listOf("A"); session.phase shouldBe SpeechPhase.IDLE
    }
    "a bounded cold queue reports overflow instead of retaining unbounded audio work" {
        var rejected=0; var sent=0
        val session=SpeechSession({_,_ -> sent++; true},{rejected++})
        repeat(9) { session.speak("Antwort $it") }; session.onReady()
        sent shouldBe 8; rejected shouldBe 1
    }
    "completion registered after a rejected submission does not reopen a microphone" {
        var done=0
        val session=SpeechSession({_,_ -> false},{})
        session.onReady(); session.speak("A"); session.whenFinished { done++ }
        done shouldBe 0
    }
    "a successful new reply can complete normally after an earlier enqueue failure" {
        var accept=false; var id=""; var done=0
        val session=SpeechSession({_,next -> id=next; accept},{})
        session.onReady(); session.speak("A"); accept=true; session.speak("B")
        session.whenFinished { done++ }; session.onDone(id)
        done shouldBe 1
    }

})
