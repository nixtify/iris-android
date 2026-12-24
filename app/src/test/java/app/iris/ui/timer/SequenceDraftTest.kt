package app.iris.ui.timer

import android.app.Application
import app.iris.local.EntryKind
import app.iris.local.LocalEntry
import app.iris.local.SequenceStep
import app.iris.local.TimerSequence
import app.iris.local.endsAt
import com.anisync.android.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What the editor lets through is what the core takes too. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class SequenceDraftTest {
    @Test fun allStepsOfAllRoundsTakeADayAtMost() {
        val draft = SequenceDraft()
        draft.steps.forEach { it.minutes = "360" }
        draft.moreRounds()
        assertNull("exactly 24 hours", draft.error)
        draft.steps[0].seconds = "1"
        assertEquals(R.string.sequence_too_long, draft.error)
        draft.fewerRounds()
        assertNull(draft.error)
    }

    @Test fun aHundredStepsArePlayedAtMost() {
        val draft = SequenceDraft()
        repeat(8) { draft.add() }
        repeat(30) { draft.moreRounds() }
        assertEquals(10 to 10, draft.steps.size to draft.rounds)
        assertFalse(draft.canRepeat || draft.canAdd)
        draft.fewerRounds()
        assertTrue("11 steps in 9 rounds are 99", draft.canAdd)
    }

    @Test fun whatIsWrittenComesBackAsItWas() {
        val draft = SequenceDraft()
        draft.add(); draft.moreRounds()
        draft.steps[1].apply { name = "ziehen, lassen\n"; minutes = ""; seconds = "45"; wait = true }
        val again = SequenceDraft.read(draft.written())
        assertEquals(draft.written(), again.written())
        again.add()
        assertEquals("a new step has an id of its own", 4, again.steps.map { it.id }.toSet().size)
    }

    @Test fun aSequenceIsOverAfterAllItsSteps() {
        val sequence = TimerSequence(listOf(SequenceStep("", 60_000), SequenceStep("", 30_000)), rounds = 2, at = 1)
        val timer = LocalEntry(kind = EntryKind.TIMER, title = "", dueAt = 20_000, sequence = sequence)
        assertEquals("20 s of this step, then a round of 90 s", 110_000L, timer.endsAt(now = 0))
        assertEquals("a paused one from now on", 115_000L, timer.copy(remainingMs = 20_000).endsAt(now = 5_000))
        assertEquals(20_000L, timer.copy(sequence = null).endsAt(now = 0))
    }
}
