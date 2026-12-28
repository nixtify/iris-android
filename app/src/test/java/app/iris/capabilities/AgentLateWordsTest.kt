package app.iris.capabilities

import android.Manifest
import android.app.Application
import android.os.Handler
import android.os.Looper
import app.iris.capabilities.WorkStage.Companion.BATTERY
import app.iris.capabilities.WorkStage.Companion.NOTE
import app.iris.core.CoreBridge
import app.iris.local.EntryKind
import app.iris.local.LocalEntry
import java.time.LocalDate
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Words that the work they were said into did not answer: none is lost, none changes its place, and none is carried out after all. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AgentLateWordsTest {
    private val stage = WorkStage()
    private val model get() = stage.model
    private val chat get() = stage.chat

    @After fun tearDown() {
        CoreBridge.eventWriterForTests = null
        stage.close()
    }

    /** The user says [words] while the caller, which is not the main thread, waits. */
    private fun sends(words: String) {
        val done = CountDownLatch(1)
        Handler(Looper.getMainLooper()).post { chat.send(words); done.countDown() }
        done.await(10, TimeUnit.SECONDS)
    }

    @Test fun afterATickThatFailedTheyAreSentInTheirOrder() = with(stage) {
        shelf.clear(); due.add(NOTE); open()
        model.calls("reminder_delete" to due.named(NOTE))
        chat.send("Lösch die Erinnerung mit dem Fahrradschloss")
        until("the question") { chat.preview.value != null }; quiet()
        val pen = model.writes()
        chat.confirmQuestion(chat.preview.value!!.question.id)
        until("the model was asked") { model.asked.size == 2 }
        chat.send("Fünf Minuten"); chat.send("Nein, zehn"); goOn()
        model.says("Erste."); model.says("Zweite.")
        pen.breaks()
        until("both answers") { "Iris: Zweite." in said() }; quiet()
        val last = model.messages()
        assertTrue(last, last.lastIndexOf("Fünf Minuten") < last.lastIndexOf("Nein, zehn"))
    }

    /** The core hands a sentence back with an answer too, when no round is left for it. */
    @Test fun aSentenceHandedBackWithAnAnswerIsSentAgain() = with(stage) {
        open()
        var round = 0
        model.onRequest = { if (round < 18) sends("Weiter ${++round}") }
        repeat(17) { model.calls(BATTERY) }
        model.says("Das war alles."); model.says("Noch was.")
        chat.send("Wie voll ist der Akku?")
        until("the sentence is answered too") { "Iris: Noch was." in said() }; quiet()
        assertTrue(model.messages(), "Weiter 18" in model.messages())
    }

    /** "Stop" must not wait for a proposal of the phone's own, which the model's turn never gets. */
    @Test fun aLineThatDoesNotGoToTheModelIsNotWaitedFor() = with(stage) {
        open()
        store.put(LocalEntry(kind = EntryKind.REMINDER, title = "Brot", dueAt = System.currentTimeMillis() + 3_600_000))
        val arrived = CountDownLatch(1); val go = CountDownLatch(1)
        model.onRequest = { model.onRequest = {}; arrived.countDown(); go.await(20, TimeUnit.SECONDS) }
        // "Stopp" goes first: the proposal is still being made
        model.says("Gut."); model.saysAtOnce("[]")
        chat.send("Ordne meine Erinnerungen")
        until("the proposal is being made") { arrived.count == 0L }
        chat.send("Stopp")
        until("the answer, while the proposal is still being made") { "Iris: Gut." in said() }
        go.countDown(); goOn(times = 60); quiet()
        assertEquals(listOf("Ordne meine Erinnerungen", "Stopp", "Iris: Gut."), said())
    }

    @Test fun whatWasSaidIntoATickIsSentAgainWhenTheCoreBreaks() = with(stage) {
        open()
        shadowOf(context).grantPermissions(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)
        CoreBridge.eventWriterForTests = { sends("Danke"); error("the calendar is broken") }
        model.calls("calendar_event" to JSONObject().put("title", "Friseur").put("date", "${LocalDate.now().plusDays(1)}").put("time", "15:00"))
        chat.send("Trag morgen um drei den Friseur ein")
        until("the question") { chat.preview.value != null }; quiet()
        model.says("Gern.")
        chat.confirmQuestion(chat.preview.value!!.question.id)
        until("the sentence is answered") { "Iris: Gern." in said() }; quiet()
        assertTrue(model.messages(), "Danke" in model.messages())
    }
}
