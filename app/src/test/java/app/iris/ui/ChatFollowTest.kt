package app.iris.ui

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.anisync.android.data.AppSettings
import com.anisync.android.presentation.home.ChatFollow
import com.anisync.android.presentation.home.followNewest
import com.anisync.android.presentation.home.rememberChatFollow
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The conversation list follows its newest line the way a chat does, and never fights the reader. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w393dp-h850dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ChatFollowTest {
    @get:Rule val compose = createComposeRule()

    private class Msg(val id: Int, height: Int, val mine: Boolean) { var height by mutableIntStateOf(height) }
    private val lines = mutableStateListOf<Msg>()
    private lateinit var state: LazyListState
    private var next = 0
    private var follow: ChatFollow? = null
    private lateinit var scope: kotlinx.coroutines.CoroutineScope
    private var pad by mutableIntStateOf(80)

    private fun start(count: Int) {
        repeat(count) { lines.add(Msg(next++, 60, it % 2 == 0)) }
        compose.setContent {
            state = rememberLazyListState()
            val chatFollow = rememberChatFollow()
            follow = chatFollow
            scope = androidx.compose.runtime.rememberCoroutineScope()
            LazyColumn(
                state = state, reverseLayout = true, contentPadding = PaddingValues(bottom = pad.dp),
                modifier = Modifier.size(300.dp, 500.dp).testTag("list").followNewest(state, lines.size, lines.count { it.mine }, chatFollow),
            ) { items(lines.asReversed(), key = { it.id }) { Box(Modifier.fillMaxWidth().height(it.height.dp)) } }
        }
        compose.waitForIdle()
    }
    private fun add(height: Int, mine: Boolean) = compose.runOnUiThread { lines.add(Msg(next++, height, mine)) }
    private fun atBottom() = !state.canScrollBackward
    private fun firstVisibleKey() = state.layoutInfo.visibleItemsInfo.first().key

    @Test fun staysAtTheBottomWhileLinesComeAndGrow() {
        start(30)
        assertTrue(atBottom())
        repeat(6) { round ->
            add(50, mine = true)
            add(40, mine = false)                       // the working bubble
            compose.runOnUiThread { lines.last().height = 40 + 60 * (round % 3) } // the reply replaces it, in place and of any size
            compose.waitForIdle()
            assertTrue("round $round: the newest line is at the bottom edge", atBottom())
        }
    }

    @Test fun aReplyThatGrowsAfterwardsStaysInView() {
        start(30)
        add(50, true); add(40, false)
        compose.waitForIdle()
        compose.runOnUiThread { lines.last().height = 300 }
        compose.waitForIdle()
        assertTrue(atBottom())
    }

    @Test fun readingOlderLinesIsNotInterrupted() {
        start(40)
        compose.onNodeWithTag("list").performTouchInput { swipeDown(); swipeDown() }
        compose.waitForIdle()
        assertTrue("the reader scrolled up", state.canScrollBackward)
        val key = firstVisibleKey()
        add(50, false); add(120, false)
        compose.runOnUiThread { lines.last().height = 200 }
        compose.waitForIdle()
        assertTrue("still reading where they were", state.canScrollBackward)
        assertTrue("the line they read is still on screen", state.layoutInfo.visibleItemsInfo.any { it.key == key })
    }

    @Test fun aSentLineBringsTheReaderBackToTheBottom() {
        start(40)
        compose.onNodeWithTag("list").performTouchInput { swipeDown(); swipeDown() }
        compose.waitForIdle()
        assertTrue(state.canScrollBackward)
        add(50, mine = true)
        compose.waitForIdle()
        assertTrue(atBottom())
        add(40, false); compose.runOnUiThread { lines.last().height = 150 }
        compose.waitForIdle()
        assertTrue("and keeps following", atBottom())
    }

    @Test fun comingBackToTheBottomByHandFollowsAgain() {
        start(40)
        compose.onNodeWithTag("list").performTouchInput { swipeDown(); swipeDown() }
        compose.waitForIdle()
        repeat(6) { compose.onNodeWithTag("list").performTouchInput { swipeUp() }; compose.waitForIdle() }
        assertTrue("back at the bottom by hand", atBottom())
        add(40, false); compose.runOnUiThread { lines.last().height = 160 }
        compose.waitForIdle()
        assertTrue(atBottom())
    }

    @Test fun aCardReplacedByAnotherOneOfTheSameCountStaysAtTheBottom() {
        start(30)
        add(50, true); add(40, false)
        compose.waitForIdle()
        val count = lines.size
        // Same count, different key, bigger: the working bubble is swapped for a card.
        compose.runOnUiThread { lines.removeAt(lines.lastIndex); lines.add(Msg(next++, 260, false)) }
        compose.waitForIdle()
        assertEquals(count, lines.size)
        assertTrue(atBottom())
    }

    @Test fun aTallerComposerKeepsTheFollowerAtTheNewestLine() {
        start(30)
        compose.runOnUiThread { pad = 200 }          // the controls above the list's end grew (multiline composer, popup)
        compose.waitForIdle()
        assertTrue(atBottom())
        compose.runOnUiThread { lines.last().height = 220 }
        compose.waitForIdle()
        compose.runOnUiThread { pad = 80 }
        compose.waitForIdle()
        assertTrue(atBottom())
    }

    @Test fun aReaderWhoScrolledUpIsNotPulledBackWhenSizesChangeWithoutANewLine() {
        start(40)
        compose.onNodeWithTag("list").performTouchInput { swipeDown(); swipeDown() }
        compose.waitForIdle()
        assertFalse(follow!!.following)
        compose.runOnUiThread { lines.last().height = 300; pad = 160 }
        compose.waitForIdle()
        compose.runOnUiThread { lines.removeAt(lines.lastIndex); lines.add(Msg(next++, 120, false)) }
        compose.waitForIdle()
        assertTrue(state.canScrollBackward)
        assertFalse(follow!!.following)
    }

    @Test fun jumpToLatestFollowsAgain() {
        start(40)
        compose.onNodeWithTag("list").performTouchInput { swipeDown(); swipeDown() }
        compose.waitForIdle()
        assertFalse(follow!!.following)
        val job = scope.launch { follow!!.jumpToLatest(state) }
        compose.waitForIdle()
        assertTrue(follow!!.following)
        assertTrue(atBottom())
        add(40, false); compose.runOnUiThread { lines.last().height = 200 }
        compose.waitForIdle()
        assertTrue(atBottom())
        job.cancel()
    }

    /** The header gives way (docs/DESIGN.md, section 5) and the answer goes on growing: the reader is at the newest line on every frame. */
    @Test fun theHeaderClosesWhileTheAnswerGrows() {
        val stage = TodayStage(compose, AppSettings(ApplicationProvider.getApplicationContext<Application>()))
        stage.talk(1); stage.glance = TodayStage.day()
        stage.show()
        val open = stage.height
        stage.change { ask("Erzähl mir etwas."); answer("Es war einmal") }
        assertEquals(open, stage.height, 1f)
        compose.mainClock.autoAdvance = false
        val heights = mutableListOf<Float>()
        repeat(120) { frame ->
            if (frame % 2 == 0) compose.runOnUiThread { stage.lines.last().text += " und dann kam noch ein Stück" }
            compose.mainClock.advanceTimeByFrame()
            heights += stage.height
            assertFalse("frame $frame: at the newest line", stage.list.canScrollBackward)
        }
        compose.mainClock.autoAdvance = true
        stage.settle()
        assertEquals("the bar", TodayStage.BAR, stage.height, 1f)
        assertTrue("it closes in steps, and only closes: $heights", heights.zipWithNext().all { (a, b) -> b <= a + .5f } && heights.toSet().size > 4)
        assertTrue("the chat fills the screen in the end", stage.list.canScrollForward)
        assertTrue(stage.follow.following)
    }
}
