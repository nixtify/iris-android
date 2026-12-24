package app.iris.ui.earlier

import android.app.Application
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.test.core.app.ApplicationProvider
import app.iris.history.EarlierChat
import app.iris.history.EarlierChat.State
import app.iris.history.InventedHistory
import app.iris.history.InventedHistory.Companion.yesterday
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

/** The pull at the upper end of the chat: what it takes to bring the talk before, and that nothing jumps when it comes. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "de-rDE-w393dp-h850dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EarlierPullTest {
    @get:Rule val compose = createComposeRule()
    private val stage by lazy { TodayStage(compose, AppSettings(ApplicationProvider.getApplicationContext<Application>())) }
    private lateinit var history: InventedHistory
    private lateinit var earlier: EarlierChat

    private fun show(with: InventedHistory = InventedHistory.ofThree(), day: Boolean = true) {
        history = with
        earlier = EarlierChat(with, MainScope()).also { it.look() }
        stage.earlier = earlier
        if (day) stage.glance = TodayStage.day()
        stage.show()
    }
    /** The finger's way in dp at which the circle is full. */
    private val full = PullResistance(120f, 72f).threshold
    private fun pull(dp: Float) { stage.grab(up = false); stage.move(dp); stage.release() }
    private fun top(text: String) = compose.onNodeWithText(text).getUnclippedBoundsInRoot().top.value
    private fun shows(text: String) = compose.onAllNodesWithText(text).fetchSemanticsNodes().any { it.layoutInfo.isPlaced }
    private val shift get() = stage.pull!!.shift
    private fun row() = compose.onNodeWithTag("earlier").fetchSemanticsNode().config

    @Test fun anEmptyChatOffersTheWayBackUnderTheOpenDay() {
        show()
        assertTrue(stage.has("today-day"))
        assertTrue(shows("Frühere Nachrichten: nach unten ziehen") || stage.has("earlier"))
        assertEquals(State.WAITING, earlier.state)
        assertTrue(earlier.lines.isEmpty())
    }

    @Test fun withoutAnythingBeforeThereIsNoSignOfItAndNoPull() {
        stage.talk(1)
        show(InventedHistory())
        assertFalse(stage.has("earlier"))
        pull(300f)
        assertEquals(0f, shift)
        assertTrue(earlier.lines.isEmpty())
    }

    @Test fun lettingGoJustBeforeTheCircleIsFullGoesBack() {
        show()
        stage.grab(up = false); stage.move(full - 1)
        assertEquals(stage.pull!!.share, 1f, .02f)
        assertFalse(stage.pull!!.armed)
        assertTrue("the chat follows: $shift", shift > 130f)
        stage.release()
        assertEquals(0f, shift)
        assertTrue(earlier.lines.isEmpty())
        assertEquals(State.WAITING, earlier.state)
        assertTrue("the day stays open", stage.height > BAR + 80)
    }

    @Test fun lettingGoOnceItIsFullBringsTheTalkBeforeAndClosesTheHeader() {
        show()
        stage.grab(up = false); stage.move(full + .5f)
        assertTrue(stage.pull!!.armed)
        assertTrue("nothing comes while the finger is down", earlier.lines.isEmpty())
        stage.release()
        assertEquals(4, earlier.lines.size)
        assertEquals(0f, shift)
        assertEquals(BAR, stage.height, 1f)
        assertTrue(shows("Gestern, 18:20 · Schule"))
        assertTrue(shows("Mathematik fällt aus, du hast bis 10:45 Uhr frei."))
        assertEquals("the next talk has to be asked for", State.WAITING, earlier.state)
    }

    @Test fun goingBackBeforeLettingGoBringsNothing() {
        show()
        stage.grab(up = false); stage.move(200f); assertTrue(stage.pull!!.armed)
        stage.move(-120f); assertFalse(stage.pull!!.armed)
        stage.release()
        assertTrue(earlier.lines.isEmpty())
        assertEquals(0f, shift)
    }

    @Test fun aFingerTheSystemTakesAwayBringsNothing() {
        show()
        stage.grab(up = false); stage.move(250f); assertTrue(stage.pull!!.armed)
        stage.cancel()
        assertTrue(earlier.lines.isEmpty())
        assertEquals(0f, shift)
        pull(full + 1)
        assertEquals("the next pull counts again", 4, earlier.lines.size)
    }

    @Test fun aFlingToTheUpperEndBringsNothing() {
        stage.talk(12)
        show()
        stage.fling(250f, 40)
        repeat(4) { if (stage.list.canScrollForward) stage.fling(250f, 40) }
        assertFalse("it arrived at the upper end", stage.list.canScrollForward)
        assertTrue(earlier.lines.isEmpty())
        assertEquals(0f, shift)
    }

    @Test fun theHeaderOpensFirstAndThePullTakesOnlyWhatIsLeft() {
        stage.talk(12)
        show()
        compose.onNodeWithTag("list").performScrollToIndex(24); stage.settle()
        assertEquals(BAR, stage.height, 1f)
        stage.grab(up = false); stage.move(60f)
        assertTrue("the header is on its way: ${stage.height}", stage.height > BAR + 20)
        assertEquals("both never move at once", 0f, shift)
        stage.move(500f)
        assertTrue(shift > 0f)
        stage.release()
    }

    @Test fun whatIsReadStaysWhereTheFingerLeftIt() {
        stage.talk(12)
        show(InventedHistory().apply { long("a", 30) })
        compose.onNodeWithTag("list").performScrollToIndex(24); stage.settle()
        stage.grab(up = false); stage.move(300f); stage.release()
        assertTrue("open", stage.height > BAR + 80)
        // the finger is down again, and the lines are where it moves them
        assertTrue(earlier.lines.isEmpty())
        val rest = top("Frage Nummer 2?")
        stage.grab(up = false); stage.move(150f)
        val held = top("Frage Nummer 2?")
        assertTrue("it follows: $rest $held", held > rest + 60)
        compose.mainClock.autoAdvance = false
        stage.releaseOnly()
        repeat(40) { compose.mainClock.advanceTimeByFrame(); assertEquals("frame $it", held, top("Frage Nummer 2?"), 1f) }
        compose.mainClock.autoAdvance = true
        stage.settle()
        assertTrue(earlier.lines.isNotEmpty())
        assertEquals("not a pixel", held, top("Frage Nummer 2?"), 1f)
        assertEquals(0f, shift)
        assertFalse("the reader is up there, not at the newest line", stage.follow.following)
    }

    @Test fun aShortChatGlidesToItsNewPlaceInsteadOfJumping() {
        stage.talk(1)
        history = InventedHistory().apply { long("a", 30) }
        show(history)
        stage.grab(up = false); stage.move(130f)
        compose.mainClock.autoAdvance = false
        stage.releaseOnly()
        val places = (1..60).map { compose.mainClock.advanceTimeByFrame(); top("Frage Nummer 1?") }
        compose.mainClock.autoAdvance = true
        stage.settle()
        assertTrue(earlier.lines.size == 30)
        val end = top("Frage Nummer 1?")
        assertTrue("a long way: $places to $end", end > places.first() + 20)
        val steps = (places + end).zipWithNext { a, b -> kotlin.math.abs(b - a) }
        assertTrue("one frame at a time: $places", steps.max() < (end - places.first()) / 3)
        assertEquals(0f, shift)
        assertFalse("the newest line is at the bottom", stage.list.canScrollBackward)
    }

    @Test fun theRestOfALongTalkComesWhileReadingAndMovesNothing() {
        stage.talk(1)
        show(InventedHistory().apply { talk("a", "Davor", yesterday(8, 0), "Ganz alt", "Uralt"); long("b", 200) })
        pull(full + 5)
        assertEquals(40, earlier.lines.size)
        assertFalse(shows("Gestern, 18:20 · Lange Runde"))
        var turns = 0
        while (earlier.state == State.GOES_ON && turns++ < 60) {
            val seen = stage.list.layoutInfo.visibleItemsInfo.first().key
            val before = earlier.lines.size
            stage.drag(300f)
            if (earlier.lines.size > before) assertTrue("it did not jump away from $seen", stage.list.firstVisibleItemIndex < before + 2)
        }
        assertEquals(200, earlier.lines.size)
        assertEquals("only the first page was asked for by hand", 1, earlier.brought)
        assertEquals((1..200).map { "Nachricht $it von 200" }, earlier.lines.map { it.text })
        assertEquals(State.WAITING, earlier.state)
    }

    // The same without the gesture

    @Test fun theRowIsAButtonAndTheListHasTheAction() {
        stage.talk(1)
        show()
        assertEquals("Frühere Nachrichten", row()[SemanticsProperties.ContentDescription].single())
        assertEquals("Frühere Nachrichten zeigen", row().getOrNull(SemanticsActions.OnClick)?.label)
        compose.onNodeWithTag("earlier").performClick(); stage.settle()
        assertEquals(4, earlier.lines.size)
        assertEquals(BAR, stage.height, 1f)
        val action = compose.onNodeWithTag("list").fetchSemanticsNode().config[SemanticsActions.CustomActions].single { it.label == "Frühere Nachrichten zeigen" }
        compose.runOnUiThread { assertTrue(action.action()) }; stage.settle()
        assertEquals(6, earlier.lines.size)
    }

    @Test fun loadingFailingAndTheEndAreSaid() {
        show()
        val gate = CompletableDeferred<Unit>().also { history.gate = it }
        history.fails = 1
        pull(full + 5)
        assertEquals("Frühere Nachrichten werden geladen", row()[SemanticsProperties.ContentDescription].single())
        assertTrue("it is held meanwhile", shift > 0f)
        pull(full + 5) // nothing to ask for now
        history.gate = null; gate.complete(Unit); stage.settle()
        assertEquals(State.FAILED, earlier.state)
        assertEquals("nothing came, so it goes back", 0f, shift)
        assertEquals("Nochmal versuchen", row().getOrNull(SemanticsActions.OnClick)?.label)
        repeat(3) { stage.change { earlier!!.load() } }
        assertEquals(State.ALL, earlier.state)
        compose.onNodeWithTag("list").performScrollToIndex(earlier.lines.size); stage.settle()
        assertEquals("Das ist alles", row()[SemanticsProperties.ContentDescription].single())
        assertEquals(null, row().getOrNull(SemanticsActions.OnClick))
        val lines = earlier.lines.size
        pull(300f)
        assertEquals(lines, earlier.lines.size)
        assertEquals(0f, shift)
    }

    @Test fun withoutMovementTheChatStandsStillAndThePullWorks() {
        stage.level = MotionLevel.REDUCED
        stage.talk(1)
        show()
        val rest = top("Frage Nummer 1?")
        stage.grab(up = false); stage.move(full - 1)
        assertEquals(rest, top("Frage Nummer 1?"), .5f)
        assertTrue("the circle alone shows it", stage.pull!!.share > .9f)
        stage.move(5f); stage.release()
        assertEquals(4, earlier.lines.size)
        assertEquals(0f, shift)
    }

    // The empty start

    @Test fun afterAPauseTheChatIsEmptyWithTheDayOpen() {
        show()
        stage.change { start = 1L; talk(12) }
        assertEquals(BAR, stage.height, 1f)
        stage.change { lines.clear(); earlier!!.clear(); start = 2L }
        assertTrue("open again: ${stage.height}", stage.height > BAR + 80)
        assertTrue(stage.has("earlier"))
        assertEquals(1, compose.onAllNodesWithTag("earlier").fetchSemanticsNodes().size)
        stage.change { ask("Guten Morgen"); answer("Guten Morgen!") }
        assertTrue("two lines fit under it", stage.height > BAR + 80)
    }
}
