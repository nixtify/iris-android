package app.iris.history

import android.app.Application
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import app.iris.history.EarlierChat.State
import com.anisync.android.presentation.home.Line
import com.anisync.android.presentation.home.Speaker
import java.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What the chat brings back, in which order, and when it starts empty. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class EarlierChatTest {
    private val scope: CoroutineScope = TestScope(UnconfinedTestDispatcher())
    private fun chat(history: ChatHistory, size: Int = EarlierChat.PAGE) = EarlierChat(history, scope, size).also { it.look() }
    private val EarlierChat.texts get() = lines.map { it.text }

    @Test fun nothingIsOfferedWithoutAHistory() {
        val chat = chat(NoHistory)
        assertEquals(State.NOTHING, chat.state)
        assertNull(chat.load())
        // and an app that never talked has nothing either
        assertEquals(State.NOTHING, chat(InventedHistory()).state)
    }

    @Test fun oneTalkComesAtATimeUntilAllAreThere() {
        val chat = chat(InventedHistory.ofThree())
        assertEquals(State.WAITING, chat.state)
        assertTrue(chat.lines.isEmpty())
        chat.load()
        assertEquals(4, chat.lines.size)
        assertEquals("Schule", chat.lines.first().opens?.title)
        assertEquals(InventedHistory.yesterday(18, 20), chat.lines.first().opens?.at)
        assertTrue(chat.lines.drop(1).all { it.opens == null } && chat.lines.all { it.past && !it.fresh })
        chat.load()
        // a talk without a title has the words it began with
        assertEquals("Wie wird das Wetter\nam Wochenende?", chat.lines.first().opens?.title)
        assertEquals(State.WAITING, chat.state)
        chat.load()
        assertEquals(State.ALL, chat.state)
        assertEquals(3, chat.brought)
        assertEquals(listOf("Setz Milch auf die Liste.", "Milch steht drauf.", "Wie wird das Wetter\nam Wochenende?"), chat.texts.take(3))
        assertEquals(chat.lines.size, chat.lines.map { it.id }.toSet().size)
        assertNull(chat.load())
    }

    @Test fun aLongTalkComesInPagesWithoutAGapOrARepeat() {
        val chat = chat(InventedHistory().apply { talk("a", "Davor", InventedHistory.yesterday(8, 0), "Hallo", "Hallo"); long("b", 5_000) })
        chat.load()
        assertEquals(40, chat.lines.size)
        assertEquals(State.GOES_ON, chat.state)
        assertNull("the beginning of the talk is not there yet", chat.lines.first().opens)
        while (chat.state == State.GOES_ON) chat.load()
        assertEquals((1..5_000).map { "Nachricht $it von 5000" }, chat.texts)
        assertEquals("Lange Runde", chat.lines.first().opens?.title)
        assertEquals("the pages of one talk are one ask", 1, chat.brought)
        assertEquals("the talk before it has to be asked for", State.WAITING, chat.state)
    }

    @Test fun whatIsDeletedLeavesTheChatAndATitleIsRenewed() {
        val history = InventedHistory.ofThree()
        val chat = chat(history)
        chat.load(); chat.load()
        history.file("b", "trip", "Ausflug"); history.forget { it.id == "c" }
        chat.refresh()
        assertEquals(listOf("Ausflug"), chat.lines.map { it.opens?.title }.filterNotNull())
        assertEquals("one can go on with it now", "trip", chat.lines.first().opens?.topic)
        assertEquals(2, chat.lines.size)
        chat.load()
        assertEquals("the talk before it is still to be had", listOf("Einkauf", "Ausflug"), chat.lines.mapNotNull { it.opens?.title })
        history.forget { true }; chat.refresh()
        assertTrue(chat.lines.isEmpty()); assertEquals("not \"That is everything\" above nothing", State.NOTHING, chat.state)
    }

    @Test fun aTalkThatIsDeletedWhileItIsReadGoesTooAndTheOneBeforeComes() {
        val history = InventedHistory().apply { talk("a", "Davor", InventedHistory.yesterday(8, 0), "Hallo", "Hallo"); long("b", 90) }
        val chat = chat(history)
        chat.load()
        val gate = CompletableDeferred<Unit>().also { history.gate = it }
        chat.load(); chat.refresh()
        history.gate = null; gate.complete(Unit)
        assertEquals(80, chat.lines.size)
        history.forget { it.id == "b" }; chat.refresh()
        assertTrue(chat.lines.isEmpty())
        chat.load()
        assertEquals(listOf("Hallo", "Hallo"), chat.texts); assertEquals(State.ALL, chat.state)
    }

    @Test fun whatIsDeletedWhileItsFirstPageIsReadDoesNotStay() {
        val history = InventedHistory.ofThree()
        val chat = chat(history)
        val slow = CompletableDeferred<Unit>()
        history.late = slow
        chat.load(); history.forget { it.id == "c" }; chat.refresh()
        history.late = null; slow.complete(Unit)
        assertTrue(chat.lines.isEmpty())
        assertEquals(State.WAITING, chat.state)
    }

    @Test fun whenALongTalkIsDeletedHalfReadTheNextOneWaitsForTheUser() {
        val history = InventedHistory().apply { talk("a", "Davor", InventedHistory.yesterday(8, 0), "Hallo", "Hallo"); long("b", 90) }
        val chat = chat(history)
        chat.load(); assertEquals(State.GOES_ON, chat.state)
        history.forget { it.id == "b" }; chat.refresh()
        assertEquals(State.WAITING, chat.state)
        chat.load(); assertEquals(listOf("Hallo", "Hallo"), chat.texts)
    }

    @Test fun whatIsOnScreenDoesNotComeAgain() {
        // The app was ended and opened again ten minutes later: the talk goes on, but the chat began empty.
        val history = InventedHistory().apply { talk("a", "Schule", Instant.now().minusSeconds(700), "Vorhin eins", "Vorhin zwei") }
        val chat = chat(history)
        val line = Line(0, Speaker.USER, "Und jetzt?")
        chat.said(line, PastTalk("a", Instant.now().minusSeconds(700), "Schule"), history.next(), emptyList())
        assertNull("the same talk goes on, nothing stands between", line.opens)
        chat.load()
        assertEquals(listOf("Vorhin eins", "Vorhin zwei"), chat.texts)
        assertEquals(State.ALL, chat.state)
    }

    @Test fun aNewTalkIsOpenedByItsFirstMessageAndRestsTheCardsAbove() {
        val history = InventedHistory.ofThree()
        val chat = chat(history)
        val now = Instant.now()
        val first = Line(0, Speaker.USER, "Guten Morgen")
        val answer = Line(1, Speaker.IRIS, "Guten Morgen!")
        chat.said(first, PastTalk("d", now), history.next(), emptyList())
        assertEquals("Guten Morgen", first.opens?.title)
        // the app stayed in sight for an hour, and only the next message begins another talk
        val later = Line(2, Speaker.USER, "Bin wieder da")
        chat.said(later, PastTalk("e", now.plusSeconds(3600), "Rückkehr"), history.next(), listOf(first, answer))
        assertEquals("Rückkehr", later.opens?.title)
        assertTrue(first.past && answer.past)
        assertFalse(later.past)
        val next = Line(3, Speaker.USER, "Noch was")
        chat.said(next, PastTalk("e", now.plusSeconds(3600), "Rückkehr"), history.next(), listOf(first, answer, later))
        assertNull(next.opens)
        assertFalse(later.past)
        chat.load()
        assertEquals("Schule", chat.lines.first().opens?.title)
    }

    /** Opening the history may take longer than the user takes to write. */
    @Test fun whatIsSaidBeforeTheHistoryIsOpenIsNotEarlier() {
        val history = InventedHistory.ofThree()
        val gate = CompletableDeferred<Unit>().also { history.gate = it }
        val chat = chat(history)
        val line = Line(0, Speaker.USER, "Guten Morgen")
        val now = history.talk("now", "Jetzt", Instant.now(), "Guten Morgen")
        chat.said(line, now, history.places, emptyList())
        history.gate = null; gate.complete(Unit)
        assertEquals("another talk begins with it", "Jetzt", line.opens?.title)
        assertEquals(State.WAITING, chat.state)
        chat.load()
        assertEquals("Schule", chat.lines.first().opens?.title)
    }

    @Test fun aTalkThatGoesOnBeforeTheHistoryIsOpenIsNotCutInTwo() {
        val history = InventedHistory.ofThree()
        val gate = CompletableDeferred<Unit>().also { history.gate = it }
        val chat = chat(history)
        val line = Line(0, Speaker.USER, "Und danach?")
        chat.said(line, history.talks.last(), history.next(), emptyList())
        history.gate = null; gate.complete(Unit)
        assertNull(line.opens)
        chat.load()
        assertEquals("the rest of it is a pull away", "Schule", chat.lines.first().opens?.title)
    }

    @Test fun aTalkThatWasDeletedMeanwhileIsNotTheEnd() {
        val history = InventedHistory.ofThree()
        val chat = chat(history)
        history.forget { it.id == "c" }
        chat.load()
        assertEquals("the one before it comes", 2, chat.lines.size)
        assertEquals(State.WAITING, chat.state)
        history.forget { it.id == "a" }
        chat.load()
        assertEquals("nothing is left", State.ALL, chat.state)
    }

    @Test fun aReadThatFailsLeavesWhatIsThereAndCanBeTriedAgain() {
        val history = InventedHistory.ofThree()
        val chat = chat(history)
        history.fails = 1
        chat.load()
        assertEquals(State.FAILED, chat.state)
        assertTrue(chat.lines.isEmpty() && chat.brought == 0)
        chat.load()
        assertEquals(4, chat.lines.size)
        // the talk came, and only the look for the one before it fails
        history.fails = 0
        history.gate = CompletableDeferred()
        chat.load()
        assertEquals(State.LOADING, chat.state)
        assertNull("one at a time", chat.load())
        history.gate!!.complete(Unit)
        assertEquals(6, chat.lines.size)
        assertEquals(State.WAITING, chat.state)
    }

    @Test fun clearingDropsAReadThatIsStillOnItsWay() {
        val history = InventedHistory.ofThree()
        val chat = chat(history)
        val gate = CompletableDeferred<Unit>().also { history.gate = it }
        chat.load()
        history.gate = null
        chat.clear()
        gate.complete(Unit)
        assertTrue(chat.lines.isEmpty())
        assertEquals(State.WAITING, chat.state)
        chat.load()
        assertEquals("Schule", chat.lines.first().opens?.title)
    }

    // The start, with a clock that stands still until it is moved.
    private var now = 0L
    private val app = object : LifecycleOwner { override val lifecycle = LifecycleRegistry.createUnsafe(this) }
    private var emptied = 0
    private var stays = false
    private fun start(chat: EarlierChat) = ChatStart(chat, ChatPause { now }, stays = { stays }) { emptied++; "q1" }.also { it.watch(app.lifecycle) }
    private fun away(ms: Long) { app.lifecycle.currentState = Lifecycle.State.CREATED; now += ms; app.lifecycle.currentState = Lifecycle.State.RESUMED }
    private val pause = 30 * 60_000L

    @Test fun whatIrisIsStillAtOrNobodyHasSeenYetIsNotPutAway() {
        val chat = chat(InventedHistory.ofThree())
        app.lifecycle.currentState = Lifecycle.State.RESUMED
        start(chat)
        stays = true; away(2 * pause)
        assertEquals(0, emptied)
        stays = false; away(2 * pause)
        assertEquals("the next time it is", 1, emptied)
    }

    @Test fun theChatIsEmptyAgainOnlyAfterThePauseOutOfSight() {
        val chat = chat(InventedHistory.ofThree())
        app.lifecycle.currentState = Lifecycle.State.RESUMED
        val start = start(chat)
        chat.load()
        val first = start.mark
        now += 10 * pause // in sight all the time
        away(pause) // exactly the pause is still within it, as in the core
        assertEquals(0, emptied)
        assertEquals(first, start.mark)
        assertEquals(4, chat.lines.size)
        away(pause + 1)
        assertEquals(1, emptied)
        assertTrue(chat.lines.isEmpty())
        assertEquals("what was put away can be asked for", State.WAITING, chat.state)
        assertTrue(start.mark != first)
        assertEquals("q1", start.asStrip)
        start.openQuestion()
        assertNull(start.asStrip)
        assertEquals("the question's talk comes with it", 4, chat.lines.size)
        away(1)
        assertEquals("a pause counts once", 1, emptied)
        start.unwatch()
        away(2 * pause)
        assertEquals(1, emptied)
    }

    @Test fun withoutAHistoryNothingIsPutAway() {
        app.lifecycle.currentState = Lifecycle.State.RESUMED
        val start = start(chat(NoHistory))
        away(100 * pause)
        assertEquals(0, emptied)
        assertNull(start.asStrip)
    }
}
