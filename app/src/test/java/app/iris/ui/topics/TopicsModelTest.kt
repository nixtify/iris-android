package app.iris.ui.topics

import android.app.Application
import app.iris.history.EarlierChat.State
import app.iris.history.InventedTopics
import app.iris.history.Reading
import app.iris.history.Topics
import app.iris.ui.topics.TopicsModel.Ask
import app.iris.ui.topics.TopicsModel.Phase
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class TopicsModelTest {
    private val topics = InventedTopics.some()
    private val model by lazy { TopicsModel(topics, TestScope(UnconfinedTestDispatcher())) }
    private val ids get() = model.all.map { it.id }

    @Test fun pinnedTopicsComeFirstThenTheLastOnes() {
        assertEquals(listOf("shop", "math", "trip", "read"), ids)
        assertEquals(listOf("loose2", "loose1"), model.loose.map { it.id })
        model.pin(model.topic("trip")!!)
        assertEquals(listOf("shop", "trip", "math", "read"), ids)
        model.pin(model.topic("shop")!!)
        assertEquals(listOf("trip", "math", "shop", "read"), ids)
    }

    @Test fun aNewTitleIsOneLineAndNeverEmpty() {
        model.askTitle(model.topic("math")!!)
        model.name("   ")
        assertNotNull("it still asks", model.ask)
        model.name("  Mathe \n 10b ")
        assertNull(model.ask)
        assertEquals("Mathe 10b", model.topic("math")!!.title)
        assertNull(TopicsModel.cleaned("x".repeat(81)))
        assertEquals(80, TopicsModel.cleaned("x".repeat(80))!!.length)
    }

    @Test fun deletingNamesWhatGoesAndWaitsForTheYes() {
        model.askDelete(model.topic("math")!!)
        assertEquals(listOf("exam1", "exam2", "exam3"), (model.ask as Ask.DeleteTopic).talks.map { it.id })
        model.dismiss()
        assertEquals(emptyList<String>(), topics.done)
        assertTrue("math" in ids)

        model.askDelete(model.topic("math")!!)
        val gate = CompletableDeferred<Unit>().also { topics.gate = it }
        model.delete()
        assertEquals("it can take seconds", setOf("math"), model.going.toSet())
        model.delete()
        topics.gate = null; gate.complete(Unit)
        assertEquals(listOf("delete math"), topics.done)
        assertFalse("math" in ids)
        assertEquals(emptySet<String>(), model.going.toSet())
        assertEquals("talks without a topic stay", 2, model.loose.size)
    }

    @Test fun aTalkIsMovedToATopicOrToANewOne() {
        model.askPlace(model.loose.first())
        model.file(model.loose.first(), model.topic("trip")!!)
        assertEquals(listOf("loose1"), model.loose.map { it.id })
        model.askNewTopic(model.loose.first())
        model.name("Tokio")
        assertTrue(model.loose.isEmpty())
        assertEquals(listOf("file loose2 trip", "file loose1 in new Tokio"), topics.done)
        assertNull(model.ask)
    }

    @Test fun whenMovingToANewTopicFailsEverythingIsAsItWas() {
        model.askNewTopic(model.loose.first())
        topics.fails = 1
        model.name("Tokio")
        assertTrue(model.failed)
        model.load()
        assertEquals(listOf("shop", "math", "trip", "read"), ids)
        assertEquals(2, model.loose.size)
    }

    @Test fun aDeletedRowIsNeverThereAgain() {
        var list = CompletableDeferred(Unit)
        val slow = object : Topics by topics { override suspend fun all() = topics.all().also { list.await() } }
        val model = TopicsModel(slow, TestScope(UnconfinedTestDispatcher()))
        model.askDelete(model.topic("trip")!!)
        list = CompletableDeferred()
        // read before it is deleted, and there only after that
        model.load(); model.delete()
        assertEquals(listOf("delete trip"), topics.done)
        assertNull("not while the list is read again", model.topic("trip"))
        list.complete(Unit)
        assertNull(model.topic("trip"))
    }

    @Test fun aTalkWithoutATopicCanBeDeleted() {
        model.askDelete(model.loose.first()); model.delete()
        assertEquals(listOf("loose1"), model.loose.map { it.id })
    }

    @Test fun readingATopicBringsAllItsTalksAndTellsTheModelNothing() {
        model.open(Reading.OfTopic("math"))
        val chat = model.opened!!.chat
        while (chat.state == State.GOES_ON) chat.load()
        assertEquals(State.ALL, chat.state)
        assertEquals(10, chat.lines.size)
        assertEquals("the title stands above", listOf("", "", ""), chat.lines.mapNotNull { it.opens?.title })
        assertTrue(chat.lines.all { it.past })
        assertEquals(emptyList<String>(), topics.done)
        assertNull(topics.goesOn.value)
    }

    @Test fun aTopicWithoutTalksSaysSo() { model.open(Reading.OfTopic("read")); assertEquals(State.NOTHING, model.opened!!.chat.state) }

    @Test fun goingOnTakesTheTopicUpAndLeavesThePage() {
        var left = 0
        topics.fails = 0; model.goOn("math") { left++ }
        assertEquals("math", topics.goesOn.value?.topic); assertEquals(1, left)
        topics.fails = 1
        model.goOn("trip") { left++ }
        assertEquals("the page stays when it did not work", 1, left)
        assertTrue(model.failed)
        assertEquals("math", topics.goesOn.value?.topic)
    }

    @Test fun twoTapsTakeTheTopicUpOnce() {
        var left = 0
        model.phase; val gate = CompletableDeferred<Unit>().also { topics.gate = it }
        model.goOn("math") { left++ }; model.goOn("math") { left++ }
        topics.gate = null; gate.complete(Unit)
        // the page is on its way out and can still be tapped
        model.goOn("math") { left++ }
        assertEquals(listOf("go on math"), topics.done)
        assertEquals("a topic that goes on already leads to the chat too", 2, left)
    }

    @Test fun aTitleEndsWithAWholeCharacter() {
        assertEquals("x".repeat(80), TopicsModel.shortened("x".repeat(90)))
        assertEquals("x".repeat(79), TopicsModel.shortened("x".repeat(79) + "🎈"))
        assertEquals("x".repeat(78) + "🎈", TopicsModel.shortened("x".repeat(78) + "🎈"))
    }

    @Test fun whatIsReadClosesWhenItIsGoneOrMoved() {
        model.open(Reading.OfTalk("loose1"))
        model.file(model.loose.first { it.id == "loose1" }, model.topic("trip")!!)
        assertNull(model.opened)
        model.open(Reading.OfTopic("trip"))
        model.pin(model.topic("trip")!!)
        assertNotNull(model.opened)
        model.askDelete(model.topic("trip")!!); model.delete()
        assertNull(model.opened)
    }

    @Test fun aFailureIsSaidAndCanBeTriedAgain() {
        topics.fails = 1
        assertEquals(Phase.FAILED, model.phase)
        model.again()
        assertEquals(Phase.READY, model.phase)
        topics.fails = 1
        model.pin(model.topic("trip")!!)
        assertTrue(model.failed)
        assertFalse(model.topic("trip")!!.pinned)
        assertEquals("what is there stays", Phase.READY, model.phase)
    }

    @Test fun aChangeFromElsewhereIsSeen() {
        assertEquals(4, ids.size)
        topics.topic("new", "Vom Modell")
        topics.changes.tryEmit(Unit)
        assertTrue("new" in ids)
    }
}
