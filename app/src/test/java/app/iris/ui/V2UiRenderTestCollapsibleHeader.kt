package app.iris.ui

import android.app.Application
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.iris.ui.header.CollapsibleHeaderLayout
import app.iris.ui.header.CollapsibleHeaderState
import app.iris.ui.header.HeaderReopen
import app.iris.ui.header.rememberCollapsibleHeaderState
import app.iris.ui.motion.LocalMotionLevel
import app.iris.ui.motion.MotionLevel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config

private const val BAR = 64f
private const val OPEN = 264f
private const val LINES = 60

/**
 * The header that gives way to a list, in a list that starts at the top and in one that hangs at the bottom like the chat.
 * "Older" is towards the upper end of the screen in both: the finger goes down.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w360dp-h640dp-xhdpi")
class V2UiRenderTestCollapsibleHeader(private val reversed: Boolean) {
    companion object {
        @JvmStatic @ParameterizedRobolectricTestRunner.Parameters(name = "reversed={0}") fun directions() = listOf(false, true)
    }

    @get:Rule val compose = createComposeRule()

    private lateinit var header: CollapsibleHeaderState
    private lateinit var list: LazyListState
    private lateinit var scope: CoroutineScope
    private var maxHeight by mutableStateOf(OPEN.dp)
    /** What the header and the list left over, as a pull gesture around them would see it. */
    private var leftOver = 0f

    private val outer = object : NestedScrollConnection {
        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            leftOver += available.y
            return Offset.Zero
        }
    }

    private fun show(
        reopen: HeaderReopen = HeaderReopen.AtOldest,
        lines: Int = LINES,
        startAt: Int = oldest(lines),
        open: Boolean = true,
        level: MotionLevel = MotionLevel.FULL,
        restoration: StateRestorationTester? = null,
    ) {
        val content = @androidx.compose.runtime.Composable {
            CompositionLocalProvider(LocalMotionLevel provides level) {
                scope = rememberCoroutineScope()
                list = rememberLazyListState(startAt)
                header = rememberCollapsibleHeaderState(list, BAR.dp, maxHeight, reopen, reversed, open)
                CollapsibleHeaderLayout(header, { Box(Modifier.fillMaxSize().testTag("header").clickable { }) }, Modifier.fillMaxSize().nestedScroll(outer).testTag("screen")) { top ->
                    LazyColumn(Modifier.fillMaxSize(), list, PaddingValues(top = top), reverseLayout = reversed) {
                        items(lines) { Box(Modifier.fillMaxWidth().height(50.dp).testTag("line-$it")) }
                    }
                }
            }
        }
        if (restoration == null) compose.setContent(content) else restoration.setContent(content)
        compose.waitForIdle()
    }

    private fun oldest(lines: Int = LINES) = if (reversed) lines - 1 else 0
    private val middle = LINES / 2
    private val height: Float get() = compose.runOnIdle { header.heightPx } / compose.density.density
    private fun atOldest() = compose.runOnIdle { if (reversed) !list.canScrollForward else !list.canScrollBackward }
    private fun top(tag: String): Dp = compose.onNodeWithTag(tag).getUnclippedBoundsInRoot().top
    private fun position() = compose.runOnIdle { list.firstVisibleItemIndex to list.firstVisibleItemScrollOffset }
    private fun touch(block: TouchInjectionScope.() -> Unit) = compose.onNodeWithTag("screen").performTouchInput(block)

    /** Puts a finger down and moves it past the slop, after which every further move counts in full. */
    private fun grab(up: Boolean) = touch { down(center); moveBy(Offset(0f, if (up) -viewConfiguration.touchSlop else viewConfiguration.touchSlop)) }
    /** Moves the finger by [dp], down for positive values, in small steps. */
    private fun move(dp: Float) = touch { repeat(10) { moveBy(Offset(0f, dp.dp.toPx() / 10)) } }
    /** Lifts a finger that stood still, so that there is no fling. */
    private fun release() { touch { advanceEventTime(300); moveBy(Offset.Zero); up() }; compose.waitForIdle() }

    private fun assertHeight(expected: Float) {
        assertEquals("header height (dp)", expected, height, 1.5f)
        assertEquals("height it is drawn with (dp)", expected, compose.onNodeWithTag("header").getUnclippedBoundsInRoot().run { bottom - top }.value, 1.5f)
    }

    /** From the upper end the oldest line stays under the header's lower edge until the header is a bar; then it scrolls away. */
    @Test fun theHeaderCollapsesFirstAndOnlyThenTheListMoves() {
        show()
        val line = "line-${oldest()}"
        grab(up = true); move(-100f)
        assertHeight(OPEN - 100)
        assertEquals(OPEN - 100, top(line).value, 1.5f)
        move(-100f)
        assertHeight(BAR)
        assertEquals(BAR, top(line).value, 1.5f)
        move(-30f)
        assertHeight(BAR)
        assertEquals(BAR - 30, top(line).value, 1.5f)
        release()
        assertHeight(BAR)
        assertFalse(header.isOpen)
    }

    /** Away from the ends nothing on screen moves with the header in a list that hangs at the bottom. */
    @Test fun inTheMiddleTheFingerMovesTheHeaderBeforeTheList() {
        show(startAt = middle)
        val before = position()
        grab(up = true); move(-150f)
        assertHeight(OPEN - 150)
        assertEquals(before, position())
        move(-150f)
        assertHeight(BAR)
        assertFalse("the list has moved on", before == position())
        release()
    }

    @Test fun readingBackKeepsTheBarUntilTheUpperEnd() {
        show(startAt = middle, open = false)
        grab(up = false); move(100f)
        assertHeight(BAR)
        release()
        assertHeight(BAR)
        repeat(12) { grab(up = false); move(250f); release() }
        assertTrue(atOldest())
        assertHeight(OPEN)
        assertTrue(header.isOpen)
    }

    @Test fun atTheUpperEndTheHeaderStaysWithTheFingerBothWays() {
        show(open = false)
        // In a list that hangs at the bottom the collapsed bar has to be the one at the upper end.
        compose.runOnIdle { list.requestScrollToItem(oldest(), if (reversed) 10_000 else 0) }
        assertTrue(atOldest())
        val line = "line-${oldest()}"
        /** The oldest line hangs on the header's lower edge the whole way. */
        fun assertBoth(expected: Float) { assertHeight(expected); assertEquals("oldest line (dp)", expected, top(line).value, 1.5f) }
        assertBoth(BAR)
        grab(up = false); move(120f)
        assertBoth(BAR + 120)
        move(-60f)
        assertBoth(BAR + 60)
        move(100f)
        assertBoth(BAR + 160)
        release()
        assertBoth(OPEN)
        assertTrue(atOldest())
        grab(up = true); move(-70f)
        assertBoth(OPEN - 70)
        release()
        assertBoth(OPEN)
        grab(up = true); move(-130f); release()
        assertBoth(BAR)
    }

    @Test fun theOldestLineNeverSlipsUnderTheHeaderOnTheWay() {
        show(open = false)
        compose.runOnIdle { list.requestScrollToItem(oldest(), if (reversed) 10_000 else 0) }
        grab(up = false); move(120f)
        compose.mainClock.autoAdvance = false
        touch { advanceEventTime(300); moveBy(Offset.Zero); up() }
        repeat(30) {
            compose.mainClock.advanceTimeByFrame()
            val edge = compose.onNodeWithTag("header").getUnclippedBoundsInRoot().bottom
            assertEquals("frame $it", edge.value, top("line-${oldest()}").value, 1f)
        }
        compose.mainClock.autoAdvance = true
        assertHeight(OPEN)
    }

    /** On every frame, however the header opens and closes at the upper end. */
    private fun assertOldestAtTheEdge(what: String, start: () -> Unit) {
        compose.mainClock.autoAdvance = false
        start()
        repeat(60) {
            compose.mainClock.advanceTimeByFrame()
            val edge = compose.onNodeWithTag("header").getUnclippedBoundsInRoot().bottom
            assertEquals("$what, frame $it", edge.value, top("line-${oldest()}").value, 1f)
        }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
    }

    @Test fun aTapAtTheUpperEndMovesTheOldestLineWithTheHeader() {
        show(open = false)
        compose.runOnIdle { list.requestScrollToItem(oldest(), if (reversed) 10_000 else 0) }
        assertOldestAtTheEdge("expand") { compose.runOnUiThread { header.expand() } }
        assertHeight(OPEN)
        assertOldestAtTheEdge("collapse") { compose.runOnUiThread { header.collapse() } }
        assertHeight(BAR)
    }

    @Test fun lettingGoAtHalfHeightMovesTheOldestLineWithTheHeader() {
        show(open = false)
        compose.runOnIdle { list.requestScrollToItem(oldest(), if (reversed) 10_000 else 0) }
        val letGo: () -> Unit = { touch { advanceEventTime(300); moveBy(Offset.Zero); up() } }
        grab(up = false); move((OPEN - BAR) * .4f)
        assertOldestAtTheEdge("back to the bar", letGo)
        assertHeight(BAR)
        grab(up = false); move((OPEN - BAR) * .6f)
        assertOldestAtTheEdge("on to open", letGo)
        assertHeight(OPEN)
    }

    @Test fun aFingerOnTheHeaderMovesHeaderAndList() {
        show(startAt = middle, open = true)
        val on = { dp: Float ->
            compose.onNodeWithTag("header").performTouchInput {
                down(center); moveBy(Offset(0f, if (dp < 0) -viewConfiguration.touchSlop else viewConfiguration.touchSlop))
                repeat(10) { moveBy(Offset(0f, dp.dp.toPx() / 10)) }
                advanceEventTime(300); moveBy(Offset.Zero); up()
            }
            compose.waitForIdle()
        }
        on(-(OPEN - BAR))
        assertHeight(BAR)
        val line = "line-${middle + if (reversed) 2 else 4}"
        val before = top(line)
        on(-60f)
        assertEquals("the list goes with the finger", before.value - 60f, top(line).value, 1.5f)
        on(60f)
        assertEquals("both ways", before.value, top(line).value, 1.5f)
        assertHeight(BAR)
    }

    @Test fun aFlingAtTheUpperEndMovesTheOldestLineWithTheHeader() {
        show(open = false)
        compose.runOnIdle { list.requestScrollToItem(oldest(), if (reversed) 10_000 else 0) }
        assertOldestAtTheEdge("fling") { touch { swipe(center, center + Offset(0f, 120f), 60) } }
        assertHeight(OPEN)
    }

    /** A chat that fits under the bar but not under the open header: its newest line keeps its place. */
    @Test fun aListThatShowsItsNewestLineKeepsItThere() {
        show(lines = 10, startAt = 0, open = false)
        val before = top("line-0")
        grab(up = false); move(180f); release()
        assertHeight(OPEN)
        assertEquals(if (reversed) before.value else OPEN, top("line-0").value, 1.5f)
    }

    @Test fun inALongListAPullGetsTheRestInTheSameMovement() {
        show(open = false)
        compose.runOnIdle { list.requestScrollToItem(oldest(), if (reversed) 10_000 else 0) }
        grab(up = false); move(300f)
        assertHeight(OPEN)
        assertEquals("a pull gets the rest (dp)", 100f, leftOver / compose.density.density, 3f)
        release()
    }

    @Test fun scrollingBackOpensAtOnceWhenAskedTo() {
        show(HeaderReopen.OnScrollBack, startAt = middle, open = false)
        grab(up = false); move(80f)
        assertHeight(BAR + 80)
        release()
        assertHeight(BAR)
        grab(up = false); move(130f)
        release()
        assertHeight(OPEN)
        assertFalse("open in the middle of the list", atOldest())
        assertTrue(header.isOpen)
    }

    @Test fun letGoInBetweenItSettlesOnTheNearerEnd() {
        show()
        grab(up = true); move(-90f); release()
        assertHeight(OPEN)
        grab(up = true); move(-110f); release()
        assertHeight(BAR)
    }

    @Test fun aFlingCarriesTheHeaderToItsEnds() {
        show()
        touch { swipe(center, center - Offset(0f, 300f), 60) }
        compose.waitForIdle()
        assertHeight(BAR)
        assertFalse(atOldest())
        repeat(3) { touch { swipe(center - Offset(0f, 200f), center + Offset(0f, 500f), 60) }; compose.waitForIdle() }
        assertTrue(atOldest())
        assertHeight(OPEN)
    }

    @Test fun aListShorterThanTheScreenStillMovesTheHeader() {
        show(lines = 2, startAt = 0)
        grab(up = true); move(-150f); release()
        assertHeight(BAR)
        grab(up = false); move(150f); release()
        assertHeight(OPEN)
    }

    @Test fun openingByTapWorksAnywhereAndLeavesTheLineInPlace() {
        show(startAt = middle, open = false)
        val before = position()
        compose.runOnIdle { header.expand() }
        compose.waitForIdle()
        assertHeight(OPEN)
        assertEquals(before, position())
        compose.runOnIdle { header.collapse() }
        compose.waitForIdle()
        assertHeight(BAR)
        assertEquals(before, position())
    }

    /** A list that hangs at the bottom does not move at all; one that starts at the top is pushed and comes back. */
    @Test fun theLinesOnScreenComeBackToWhereTheyWere() {
        show(startAt = middle, open = false)
        val line = "line-${middle + 2}"
        val before = top(line)
        compose.runOnIdle { header.expand() }
        compose.waitForIdle()
        assertEquals(if (reversed) before.value else before.value + OPEN - BAR, top(line).value, 1f)
        compose.runOnIdle { header.collapse() }
        compose.waitForIdle()
        assertEquals(before.value, top(line).value, 1f)
    }

    @Test fun anOpenedHeaderStaysOpenWhileReadingBackAndGoesWhenReadingOn() {
        show(startAt = middle, open = false)
        compose.runOnIdle { header.expand() }
        compose.waitForIdle()
        grab(up = false); move(150f); release()
        assertHeight(OPEN)
        grab(up = true); move(-150f); release()
        assertHeight(BAR)
    }

    @Test fun aFingerTakesOverFromATap() {
        show(startAt = middle, open = false)
        compose.mainClock.autoAdvance = false
        compose.runOnUiThread { header.expand() }
        compose.mainClock.advanceTimeBy(80)
        val onTheWay = header.heightPx / compose.density.density
        assertTrue("on the way: $onTheWay", onTheWay > BAR + 5 && onTheWay < OPEN - 5)
        grab(up = true); move(-250f)
        compose.mainClock.autoAdvance = true
        assertHeight(BAR)
        release()
        assertHeight(BAR)
        assertFalse(header.isOpen)
    }

    @Test fun aFingerThatComesBeforeTheFirstFrameLeavesTheBarAndSaysSo() {
        show(startAt = middle, open = false)
        grab(up = true)
        compose.mainClock.autoAdvance = false
        compose.runOnUiThread { header.expand() }
        touch { moveBy(Offset(0f, -20.dp.toPx())) }
        compose.mainClock.autoAdvance = true
        release()
        assertHeight(BAR)
        assertFalse(header.isOpen)
    }

    @Test fun aFlingThatStillRunsDoesNotUndoATap() {
        show(startAt = middle, open = true)
        compose.mainClock.autoAdvance = false
        touch { swipe(center, center - Offset(0f, 500f), 60) }
        compose.mainClock.advanceTimeBy(100)
        assertTrue("the fling runs", list.isScrollInProgress)
        compose.runOnUiThread { header.expand() }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        assertHeight(OPEN)
    }

    /** The chat follows its newest line with a scroll of its own, at the same moment the answer pushes the header away. */
    @Test fun aScrollTheAppStartsDoesNotDisturbTheHeader() {
        show(startAt = middle, open = true)
        compose.runOnIdle {
            header.collapse()
            scope.launch { list.animateScrollToItem(middle + 8) }
        }
        compose.waitForIdle()
        assertHeight(BAR)
        assertEquals(middle + 8, position().first)
    }

    @Test fun whatTheHeaderDoesNotNeedGoesOnToWhateverSurroundsIt() {
        show(open = false, lines = 2, startAt = 0)
        grab(up = false); move(150f)
        assertEquals("the header takes it all", 0f, leftOver, 1f)
        move(150f)
        assertHeight(OPEN)
        assertEquals("a pull gets the rest (dp)", 100f, leftOver / compose.density.density, 2f)
        release()
        assertHeight(OPEN)
    }

    @Test fun otherHeightsKeepItOpenOrClosed() {
        show(startAt = middle)
        compose.runOnIdle { maxHeight = 400.dp }
        assertHeight(400f)
        compose.runOnIdle { header.collapse() }
        compose.waitForIdle()
        compose.runOnIdle { maxHeight = 300.dp }
        assertHeight(BAR)
        assertEquals(1f, header.collapseFraction, 0f)
    }

    @Test fun aHeaderWithNothingToCollapseLeavesTheScrollToTheList() {
        maxHeight = BAR.dp
        show()
        val before = position()
        grab(up = true); move(-50f)
        assertHeight(BAR)
        assertFalse(before == position())
        assertEquals(1f, header.collapseFraction, 0f)
        release()
    }

    /** Half of a split screen can be less than the bar needs. */
    @Test fun lessRoomThanTheBarNeedsLeavesTheBar() {
        maxHeight = (BAR - 20).dp
        show()
        assertHeight(BAR)
        grab(up = true); move(-50f)
        move(80f)
        release()
        assertHeight(BAR)
        assertEquals(1f, header.collapseFraction, 0f)
        compose.runOnIdle { header.expand() }
        compose.waitForIdle()
        assertHeight(BAR)
        compose.runOnIdle { maxHeight = OPEN.dp }
        assertHeight(OPEN)
    }

    @Test fun openOrClosedSurvivesTheScreenBeingBuiltAgain() {
        val restoration = StateRestorationTester(compose)
        show(startAt = middle, restoration = restoration)
        compose.runOnIdle { header.collapse() }
        compose.waitForIdle()
        restoration.emulateSavedInstanceStateRestore()
        assertHeight(BAR)
        assertFalse(header.isOpen)
        compose.runOnIdle { header.expand() }
        compose.waitForIdle()
        restoration.emulateSavedInstanceStateRestore()
        assertHeight(OPEN)
        assertTrue(header.isOpen)
    }

    @Test fun reducedItIsThereAtOnceAndStillFollowsTheFinger() {
        show(startAt = middle, open = false, level = MotionLevel.REDUCED)
        compose.mainClock.autoAdvance = false
        compose.runOnUiThread { header.expand() }
        assertEquals(OPEN, header.heightPx / compose.density.density, 1f)
        compose.mainClock.autoAdvance = true
        grab(up = true); move(-80f)
        assertHeight(OPEN - 80)
        move(-40f)
        release()
        assertHeight(BAR)
    }
}
