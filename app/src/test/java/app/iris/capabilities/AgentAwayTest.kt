package app.iris.capabilities

import android.app.Notification
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import app.iris.work.AppSight
import app.iris.work.AwayWork
import app.iris.work.WorkNotices
import app.iris.work.WorkService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The user leaves the app while Iris is at something: the work goes on, and a notification says what came of it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "de", application = HiltTestApp::class)
class AgentAwayTest {
    private val stage = WorkStage()
    private val window = Any()
    private val notifications get() = shadowOf(stage.context.getSystemService(NotificationManager::class.java))
    private val over: Notification? get() = notifications.getNotification(WorkNotices.OVER_ID)
    private fun Notification.title() = extras.getString(Notification.EXTRA_TITLE)
    private fun Notification.text() = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
    private val works get() = WorkService.current.value != null
    /** By now Iris was out of sight for so many seconds more. */
    private var later = 0L

    private val job = Job()

    @After fun tearDown() { job.cancel(); stage.close(); AppSight.reset() }

    private fun inTheChat(vararg slow: String) {
        stage.open(*slow)
        val now = AppSight.now
        AppSight.now = { now() + later }
        AppSight.started(window); AppSight.resumed(window)
    }
    /** As Android tells it when the user goes home. */
    private fun leave() { AppSight.paused(window); stage.chat.goOutOfSight(); AppSight.stopped(window); stage.goOn() }
    private fun comeBack() { AppSight.started(window); AppSight.resumed(window); stage.chat.lookAgain(); stage.goOn() }
    private fun started(): Intent? = shadowOf(stage.context).nextStartedService

    @Test fun whatIsBegunIsFinishedAndTheAnswerIsTold() = with(stage) {
        inTheChat("battery.show")
        model.calls(WorkStage.BATTERY); model.says("Der Akku ist bei 80 Prozent.")
        starts("Wie voll ist der Akku?", "battery.show")
        assertNull("no service while the user looks", started())
        leave()
        assertEquals(WorkService::class.java.name, started()?.component?.className)
        assertTrue(works); assertNull("nothing came of it yet", over)
        hold.countDown()
        until("the answer is told") { over != null }
        assertEquals("Iris ist fertig" to "Der Akku ist bei 80 Prozent.", over!!.title() to over!!.text())
        assertEquals("a locked phone shows the title alone", "Iris ist fertig" to null, over!!.publicVersion.title() to over!!.publicVersion.text())
        assertFalse(works)
        comeBack()
        assertNull("it is read in the chat now", over)
        assertEquals("Der Akku ist bei 80 Prozent.", chat.lines.last().text)
    }

    @Test fun whoIsBackBeforeTheEndReadsItInTheChat() = with(stage) {
        inTheChat("battery.show")
        model.calls(WorkStage.BATTERY); model.says("80 Prozent.")
        starts("Wie voll ist der Akku?", "battery.show")
        leave(); comeBack()
        assertFalse("the service is not needed any more", works)
        hold.countDown(); quiet()
        assertEquals("80 Prozent.", chat.lines.last().text)
        assertNull(over)
    }

    @Test fun anotherPageOfIrisNeedsNoService() = with(stage) {
        inTheChat("battery.show")
        model.calls(WorkStage.BATTERY); model.says("80 Prozent.")
        starts("Wie voll ist der Akku?", "battery.show")
        chat.goOutOfSight(); goOn()
        assertNull(started())
        hold.countDown(); quiet()
        assertEquals("80 Prozent.", chat.lines.last().text)
        assertNull("the user is in the app", over)
    }

    @Test fun aQuestionWaitsForTheUser() = with(stage) {
        inTheChat("battery.show")
        shelf.add(WorkStage.NOTE)
        model.calls(WorkStage.BATTERY); model.calls("note_delete" to shelf.named(WorkStage.NOTE))
        starts("Schau nach dem Akku und lösch die Notiz mit dem Fahrradschloss", "battery.show")
        leave(); hold.countDown()
        until("the question is told") { over != null }
        assertEquals("Iris braucht deine Antwort", over!!.title())
        assertTrue(over!!.text().orEmpty(), WorkStage.NOTE in over!!.text().orEmpty())
        comeBack()
        assertEquals("it can be answered", "note.delete", chat.preview.value?.question?.action)
        assertEquals(listOf(WorkStage.NOTE), shelf.texts().toList())
    }

    @Test fun aFailureIsNotCalledDone() = with(stage) {
        inTheChat("battery.show")
        model.calls(WorkStage.BATTERY); model.fails(500)
        // nothing the phone could answer by itself
        starts("Schreib mir ein Gedicht darüber, wie voll der Akku ist", "battery.show")
        leave(); hold.countDown()
        until("the failure is told") { over != null }
        assertEquals("Das hat nicht geklappt", over!!.title())
    }

    @Test fun theButtonOfTheNotificationStopsTheWork(): Unit = with(stage) {
        inTheChat("battery.show")
        model.calls(WorkStage.BATTERY)
        starts("Wie voll ist der Akku?", "battery.show")
        leave()
        val service = Robolectric.buildService(WorkService::class.java, started()).create().startCommand(0, 1)
        val shown = shadowOf(service.get()).lastForegroundNotification
        assertEquals("Iris arbeitet", shown.title())
        assertEquals("Stopp", shown.actions.single().title)
        service.get().onStartCommand(shadowOf(shown.actions.single().actionIntent).savedIntent, 0, 2)
        quiet(); goOn()
        assertFalse(works)
        assertTrue("the service goes with the work", shadowOf(service.get()).isStoppedBySelf)
        assertNull("the user knows", over)
        service.destroy()
    }

    /** Android 15 and newer give such a service six hours a day. */
    @Test fun whenTheTimeIsUpTheWorkEnds(): Unit = with(stage) {
        inTheChat("battery.show")
        model.calls(WorkStage.BATTERY)
        starts("Wie voll ist der Akku?", "battery.show")
        leave()
        val service = Robolectric.buildService(WorkService::class.java, started()).create().startCommand(0, 1)
        service.get().onTimeout(1, 0)
        assertTrue(shadowOf(service.get()).isStoppedBySelf)
        quiet()
        assertFalse(works)
        service.destroy()
    }

    /** Without the service Android would cut the work off at any moment, in the middle of a change too. */
    @Test fun withoutTheServiceTheWorkEndsAtOnce() {
        val refusing = object : ContextWrapper(stage.context) {
            override fun getApplicationContext(): Context = this
            override fun startService(service: Intent): ComponentName = throw IllegalStateException("not allowed")
        }
        var ended = 0
        stage.open()
        val away = AwayWork(refusing, CoroutineScope(Dispatchers.Main.immediate + job), MutableStateFlow(null), stop = {}, end = { ended++ })
        AppSight.started(window); AppSight.resumed(window)
        away.busy(true)
        assertEquals(0, ended)
        AppSight.paused(window); stage.goOn()
        assertEquals(1, ended)
        assertFalse(works)
    }

    @Test fun anotherAppIsOpenedOnlyInSightOrRightAfterOneThatIrisOpened() {
        stage.open()
        var now = 100_000L
        AppSight.now = { now }
        AppSight.started(window); AppSight.resumed(window)
        assertTrue(AppSight.mayOpen())
        AppSight.opened(); AppSight.paused(window); AppSight.stopped(window)
        now += 4_000; assertTrue("the second one of the same request", AppSight.mayOpen())
        now += 2_000; assertFalse(AppSight.mayOpen())
        AppSight.started(window); now += 60_000; AppSight.stopped(window)
        assertFalse("the user left by themselves", AppSight.mayOpen())
    }

    /** Android ignores an app that wants to open another one unseen and does not say so. Iris must not say that she did it. */
    @Test fun noAppIsOpenedWhileTheUserIsElsewhere() = with(stage) {
        inTheChat("battery.show")
        model.calls(WorkStage.BATTERY); model.calls(WorkStage.OPEN); model.says("Die Galerie konnte ich nicht öffnen.")
        starts("Schau nach dem Akku und öffne die Galerie", "battery.show")
        leave(); hold.countDown()
        until("the answer is told") { over != null }
        assertEquals(listOf("battery.show"), begun.toList())
        assertEquals("not_visible", model.results().last().getString("error"))
    }

    /** "Open the gallery and look at the battery": the gallery is what the user sees then, and nobody has to be told. */
    @Test fun behindAnAppIrisOpenedAShortAnswerComesWithoutANotification() { assertNull(behindTheGallery(seconds = 3)) }
    @Test fun aLongerOneIsToldThereToo() { assertEquals("80 Prozent.", behindTheGallery(seconds = 20)?.text()) }

    private fun behindTheGallery(seconds: Long): Notification? = with(stage) {
        inTheChat("battery.show")
        model.calls(WorkStage.OPEN); model.calls(WorkStage.BATTERY); model.says("80 Prozent.")
        starts("Öffne die Galerie und sag mir, wie voll der Akku ist", "battery.show")
        leave(); later = seconds * 1000
        assertTrue("whoever comes back sees that she is still at it", chat.lines.last().run { working && card != null })
        hold.countDown(); quiet(); goOn()
        assertEquals("80 Prozent.", chat.lines.last().text)
        over
    }

    @Test fun whatIsSaidIntoTheWorkBeforeLeavingIsAnsweredToo() = with(stage) {
        inTheChat("battery.show")
        model.calls(WorkStage.BATTERY); model.says("80 Prozent, und es ist Samstag.")
        starts("Wie voll ist der Akku?", "battery.show")
        chat.send("Und welcher Tag ist heute?"); goOn()
        leave(); hold.countDown()
        until("the answer is told") { over != null }
        assertTrue("Und welcher Tag ist heute?" in model.messages())
        assertNotNull(over)
    }
}
