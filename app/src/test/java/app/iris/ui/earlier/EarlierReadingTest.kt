package app.iris.ui.earlier

import android.app.Application
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToIndex
import androidx.test.core.app.ApplicationProvider
import app.iris.history.EarlierChat
import app.iris.history.EarlierChat.State
import app.iris.history.InventedHistory
import app.iris.ui.TodayStage
import app.iris.ui.TodayStage.Companion.BAR
import app.iris.ui.motion.MotionLevel
import com.anisync.android.data.AppSettings
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.MainScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** What the reader has in front of them while an earlier talk comes, the phone is turned, or an answer is written. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "de-rDE-w393dp-h850dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EarlierReadingTest {
    @get:Rule val compose = createComposeRule()
    private val stage by lazy { TodayStage(compose, AppSettings(ApplicationProvider.getApplicationContext<Application>())) }
    private val phone by lazy { StateRestorationTester(compose) }
    private lateinit var history: InventedHistory
    private val earlier get() = stage.earlier!!
    private val full = PullResistance(120f, 72f).threshold

    private fun show(with: InventedHistory = InventedHistory.ofThree(), start: Long? = null) {
        history = with
        stage.earlier = EarlierChat(with, MainScope()).also { it.look() }
        stage.start = start; stage.glance = TodayStage.day()
        phone.setContent { stage.Content() }; stage.settle()
    }
    private fun long() = InventedHistory().apply { long("a", 30) }
    private fun turn() { phone.emulateSavedInstanceStateRestore(); stage.settle() }
    private fun placed(text: String) = compose.onAllNodesWithText(text).fetchSemanticsNodes().any { it.layoutInfo.isPlaced }
    private fun top(text: String) = compose.onNodeWithText(text).getUnclippedBoundsInRoot().top.value
    /** At the upper end of a long chat, with the header open. */
    private fun upThere() { compose.onNodeWithTag("list").performScrollToIndex(24); stage.settle(); stage.drag(300f) }
    /** The talk is asked for and does not come yet. */
    private fun asksAndWaits() = CompletableDeferred<Unit>().also { history.gate = it; stage.drag(full + 20); assertEquals(State.LOADING, earlier.state) }

    @Test fun turningThePhoneKeepsThePlaceInAnEarlierTalk() {
        stage.talk(2); show(InventedHistory().apply { long("a", 40) })
        stage.change { earlier!!.load() }
        compose.onNodeWithTag("list").performScrollToIndex(25); stage.settle()
        stage.drag(20f)
        val at = stage.list.firstVisibleItemIndex
        turn()
        assertEquals(at.toFloat(), stage.list.firstVisibleItemIndex.toFloat(), 2f)
    }

    @Test fun turningThePhoneKeepsThePlaceInTheChatOfNow() {
        stage.talk(20); show(InventedHistory())
        stage.drag(500f); stage.drag(500f)
        val at = stage.list.firstVisibleItemIndex
        assertTrue(at > 3)
        turn()
        assertEquals(at.toFloat(), stage.list.firstVisibleItemIndex.toFloat(), 2f)
    }

    @Test fun turningIsNoNewStart() {
        show(start = 1L); stage.drag(full + 5)
        turn()
        assertEquals("the header stays closed", BAR, stage.height, 1f)
        assertEquals(4, earlier.lines.size)
    }

    @Test fun turnedWhileTheTalkIsOnItsWayItStillComes() {
        stage.talk(12); show(); upThere()
        val gate = asksAndWaits()
        turn()
        assertEquals(0f, stage.pull!!.shift)
        history.gate = null; gate.complete(Unit); stage.settle()
        assertEquals(4, earlier.lines.size); assertEquals(0f, stage.pull!!.shift)
    }

    @Test fun whoeverScrollsOnMeanwhileKeepsTheirPlace() {
        stage.talk(12); show(long()); upThere()
        val gate = asksAndWaits()
        stage.grab(up = true); stage.move(-60f); compose.waitForIdle()
        val text = (1..12).map { "Frage Nummer $it?" }.first { placed(it) && top(it) > 200 }
        val before = top(text)
        compose.mainClock.autoAdvance = false
        history.gate = null; gate.complete(Unit)
        repeat(30) { compose.mainClock.advanceTimeByFrame(); assertEquals("frame $it", before, top(text), 2f) }
        compose.mainClock.autoAdvance = true
        stage.release()
        assertEquals(30, earlier.lines.size); assertEquals(0f, stage.pull!!.shift)
    }

    @Test fun withoutMovementAndWithTheButtonNothingMovesEither() {
        stage.level = MotionLevel.REDUCED
        stage.talk(12); show(InventedHistory().apply { long("a", 30); long("b", 30) }); upThere()
        val before = top("Frage Nummer 2?")
        stage.drag(full + 20)
        assertEquals(30, earlier.lines.size)
        assertEquals(before, top("Frage Nummer 2?"), 1f)
        stage.level = MotionLevel.FULL
        stage.change { earlier!!.load() }
        assertEquals(60, earlier.lines.size)
        assertEquals(before, top("Frage Nummer 2?"), 1f)
    }

    @Test fun anAnswerThatGrowsMeanwhileStaysInSight() {
        stage.talk(1); show(long())
        val gate = asksAndWaits()
        stage.change { ask("Und jetzt?"); answer("Kurz.") }
        history.gate = null; gate.complete(Unit)
        stage.change { lines.last().text = "Jetzt ist die Antwort viel länger. ".repeat(12) }
        assertEquals(0f, stage.pull!!.shift); assertEquals(30, earlier.lines.size)
        assertFalse("the newest line is seen", stage.list.canScrollBackward)
    }

    @Test fun afterReadingBackAnEmptyStartFollowsTheNextMessage() {
        stage.talk(12); show(start = 1L)
        stage.drag(400f); stage.drag(400f); assertFalse(stage.follow.following)
        stage.change { lines.clear(); earlier!!.clear(); start = 2L }
        stage.change { ask("Neu") }
        assertTrue(stage.follow.following); assertTrue(placed("Neu"))
        stage.change { answer("Antwort. ".repeat(200)) }
        assertFalse(stage.list.canScrollBackward)
    }
}
