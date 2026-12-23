package app.iris.assistant

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.iris.skills.OnlineService
import com.anisync.android.data.AppSettings
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSystemClock

/** What the app keeps of open questions: of the model's only where each was asked, of the phone's own how long it waits. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AgentQuestionsTest {
    /** What the core has open, as `agent_open` lists it. */
    private var open: String? = "[]"
    private val closed = mutableListOf<String>()
    private val questions = AgentQuestions({ open }, { closed += it })
    private val chat = Any()
    private val overlay = Any()

    @Test fun theCoreSaysWhatIsOpen() {
        open = """[{"id":"a","asked":true}]"""
        questions.ask("a", chat, "de")
        assertEquals("a" to "de", questions.last()?.let { it.id to it.lang })
        open = """[{"id":"a","asked":false}]"""
        assertNull("something else was said", questions.last())
        assertTrue(questions.waiting && questions.isOpen("a"))
        // carried out, closed or too old
        open = "[]"
        assertFalse(questions.waiting || questions.isOpen("a"))
        // the core is gone
        open = null
        assertFalse(questions.waiting)
    }

    @Test fun aWindowTakesOnlyItsOwnQuestionsAlong() {
        open = """[{"id":"a","asked":false},{"id":"b","asked":true}]"""
        questions.ask("a", chat, "de"); questions.ask("b", overlay, "en")
        questions.cancelIn(Any())
        assertEquals(emptyList<String>(), closed)
        questions.cancelIn(overlay)
        assertEquals(listOf("b"), closed)
        assertNull("gone at once, whatever the core still lists", questions.last())
        assertTrue(questions.isOpen("a"))
    }

    /** Asked again somewhere else, it belongs there. */
    @Test fun aQuestionBelongsToTheWindowThatShowedItLast() {
        open = """[{"id":"a","asked":true}]"""
        questions.ask("a", chat, "de"); questions.ask("a", overlay, "de")
        questions.cancelIn(chat)
        assertTrue(questions.isOpen("a"))
    }

    @Test fun aQuestionOfThePhoneWaitsTenMinutes() {
        val conversation = Conversation(AppSettings(ApplicationProvider.getApplicationContext()))
        conversation.pending = Pending.Online("Zeig mir den Text von Beispiellied", OnlineService.LYRICS)
        ShadowSystemClock.advanceBy(Duration.ofMinutes(9))
        assertTrue(conversation.pending is Pending.Online)
        ShadowSystemClock.advanceBy(Duration.ofMinutes(2))
        assertNull(conversation.pending)
    }
}
