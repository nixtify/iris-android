package app.iris.voice

import app.iris.voice.conversation.Conversation
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The rules of a conversation without hands: when Iris listens again, and when it is over. */
class ConversationTest {
    private var now = 0L
    private val talk = Conversation({ listOf("Tschüss", "das war's", "bis später") }) { now }.apply { start() }

    @Test fun sheListensAfterEveryAnswer() {
        repeat(5) { talk.heard("Was steht morgen an?"); assertTrue(talk.answered()) }
        assertTrue(talk.isOn)
    }

    @Test fun aGoodbyeOnItsOwnIsAnsweredAndEndsIt() {
        for (bye in listOf("Tschüss.", "tschüss", "Das war’s!", "Bis  später")) {
            talk.start(); talk.heard(bye)
            assertTrue("still on while she answers: $bye", talk.isOn)
            assertFalse(bye, talk.answered())
            assertFalse(bye, talk.isOn)
        }
    }

    @Test fun aGoodbyeInASentenceDoesNotEndIt() {
        for (words in listOf("Schreib Anna tschüss", "War das's für heute?", "Stopp")) { talk.heard(words); assertTrue(words, talk.answered()) }
    }

    @Test fun silenceGoesOnForTenMinutes() {
        now += 5_000; assertTrue(talk.silence(5_000))
        now = Conversation.QUIET_MS - 1; assertTrue(talk.silence(5_000))
        now = Conversation.QUIET_MS; assertFalse(talk.silence(5_000))
        assertFalse(talk.isOn)
    }

    @Test fun anAnswerStartsTheQuietTimeAnew() {
        now = Conversation.QUIET_MS - 1_000; assertTrue(talk.answered())
        now = Conversation.QUIET_MS + 1_000; assertTrue(talk.silence(2_000))
    }

    @Test fun aRecogniserThatGivesUpAtOnceIsBroken() {
        assertTrue(talk.silence(10)); assertTrue(talk.silence(10))
        assertFalse(talk.silence(10))
    }

    @Test fun threeFailuresInARowEndItAndWordsStartTheCountAnew() {
        assertTrue(talk.failed()); assertTrue(talk.failed())
        talk.heard("Hallo")
        assertTrue(talk.failed()); assertTrue(talk.failed()); assertFalse(talk.failed())
    }

    @Test fun mutedSheDoesNotListenButItGoesOn() {
        talk.mute()
        assertFalse(talk.answered())
        assertTrue(talk.isOn); assertTrue(talk.isMuted)
        now = Conversation.QUIET_MS * 2
        talk.unmute()
        assertFalse(talk.isMuted)
        assertTrue("the time with the microphone off does not count", talk.silence(2_000))
    }

    @Test fun heldSheWaitsAndTheWaitIsNotQuiet() {
        talk.hold()
        assertFalse(talk.answered())
        assertTrue(talk.isOn)
        now = Conversation.QUIET_MS * 2
        talk.release()
        assertTrue(talk.silence(2_000))
        talk.mute(); talk.hold()
        assertFalse("muted, nothing has to be held", talk.isHeld)
    }

    @Test fun aTickOfAnEarlierConversationHoldsNothingUp() {
        val earlier = talk.tick()
        assertTrue(talk.isTicking)
        talk.end(); talk.start()
        assertFalse(talk.isTicking)
        val now = talk.tick()
        earlier()
        assertTrue("the old answer says nothing about the new tick", talk.isTicking)
        now()
        assertFalse(talk.isTicking)
    }

    @Test fun theEndTakesTheMuteWithIt() {
        talk.mute(); talk.end()
        assertFalse(talk.isMuted)
        talk.mute()
        assertFalse("nothing to mute", talk.isMuted)
        talk.start()
        assertFalse(talk.isMuted)
    }
}
