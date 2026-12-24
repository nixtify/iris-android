package app.iris.history

import android.app.Application
import com.anisync.android.presentation.home.Line
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class TopicTakingTest {
    private val scope = TestScope(UnconfinedTestDispatcher())
    private val topics = InventedTopics.some()
    private val lines = mutableListOf<Line>()
    private var ids = 0L
    private val taking = TopicTaking(topics, scope, lines) { ids++ }
    private var problems = 0
    init { scope.launch { taking.failed.collect { problems++ } } }
    private val titles get() = lines.map { it.taken?.title }

    @Test fun theChatSaysWhichTopicGoesOnAndTakesItBack() {
        assertTrue(lines.isEmpty())
        taking.goOn("math")
        assertEquals(listOf("Matheklausur"), titles)
        assertTrue(lines.single().notice)
        val back = lines.single().takeBack!!
        back(); back()
        assertTrue("nothing went on, so nothing says so", lines.isEmpty())
        assertEquals(listOf("go on math", "take back"), topics.done)
    }

    @Test fun onlyTheLastOneCanBeTakenBack() {
        taking.goOn("math"); taking.goOn("trip")
        assertEquals(listOf("Matheklausur", "Ausflug zum Müggelsee"), titles)
        assertNull(lines.first().takeBack)
        assertNotNull(lines.last().takeBack)
    }

    @Test fun theModelTakesATopicUpByItself() {
        topics.goesOn.value = GoesOn("x", "shop", "Einkauf")
        assertEquals(listOf("Einkauf"), titles)
    }

    @Test fun onceTheTalkIsOverTheNoticeStaysWithoutAWayBack() {
        taking.goOn("math")
        topics.goesOn.value = null
        assertEquals(listOf("Matheklausur"), titles)
        assertNull(lines.single().takeBack)
    }

    @Test fun aNewTitleIsNotAnotherNotice() {
        taking.goOn("math")
        scope.launch { topics.rename("math", "Mathe 10b") }
        assertEquals(listOf("Mathe 10b"), titles)
        assertNotNull(lines.single().takeBack)
    }

    @Test fun whatDoesNotWorkIsSaidAndCanBeTriedAgain() {
        topics.fails = 1
        taking.goOn("math")
        assertEquals(1, problems); assertTrue(lines.isEmpty())
        taking.goOn("math")
        topics.fails = 1
        lines.single().takeBack!!()
        assertEquals(2, problems)
        assertEquals("Iris still knows about it", 1, lines.size)
        assertNotNull(lines.single().takeBack)
    }

    @Test fun aTopicTakenUpWhileTheOtherIsGivenBackKeepsItsWayBack() {
        taking.goOn("math")
        val gate = CompletableDeferred<Unit>().also { topics.gate = it }
        lines.single().takeBack!!()
        topics.goesOn.value = GoesOn("x", "shop", "Einkauf")
        topics.fails = 1; topics.gate = null; gate.complete(Unit)
        assertNull("it is not the one that goes on any more", lines.first().takeBack)
        assertNotNull(lines.last().takeBack)
    }
}
