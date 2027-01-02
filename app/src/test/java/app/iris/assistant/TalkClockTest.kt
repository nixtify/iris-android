package app.iris.assistant

import org.junit.Assert.assertEquals
import org.junit.Test

class TalkClockTest {
    private var now = 0L
    private val clock = TalkClock { now }

    /** "Undo" goes back as far as the conversation, whoever answered in it. */
    @Test fun theConversationBeginsWithTheFirstLineAfterHalfAnHourOfQuiet() {
        now = 10_000_000; clock.line(); assertEquals(10_000_000, clock.beganAt)
        now += TalkClock.QUIET_MS; clock.line(); assertEquals("still the same", 10_000_000, clock.beganAt)
        now += TalkClock.QUIET_MS; clock.answered()
        now += TalkClock.QUIET_MS; clock.line(); assertEquals("an answer that took long is no quiet", 10_000_000, clock.beganAt)
        now += TalkClock.QUIET_MS + 1; clock.line(); assertEquals(now, clock.beganAt)
    }
}
