package app.iris.ui

import android.app.Application
import android.app.Notification
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import app.iris.agent.FakeModel
import app.iris.assistant.Assistant
import app.iris.capabilities.HiltTestApp
import app.iris.core.CoreBridge
import app.iris.history.KeptHistory
import app.iris.skills.IrisNotificationListener
import com.anisync.android.R
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import java.util.Locale
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** What is kept of the conversation: what the chat reads again, and what of it the model is told. All texts are invented. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = HiltTestApp::class)
class AgentKeptHistoryTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val model = FakeModel(context)
    private lateinit var assistant: Assistant

    @Before fun setUp() {
        Locale.setDefault(Locale.GERMAN)
        model.connect()
        assistant = Assistant(context)
    }
    @After fun tearDown() = model.disconnect()

    private fun history() = KeptHistory.of(context)

    private fun shown() = runBlocking {
        val talk = history().talkBefore(null) ?: return@runBlocking emptyList()
        history().page(talk.id, null, 50).messages.map { it.byUser to it.text }
    }

    @Test fun whatWasSaidIsStillThereAfterARestart() {
        model.says("Petrol ist schön.")
        assistant.say("Meine Lieblingsfarbe ist Petrol")
        CoreBridge.reset()
        assistant = Assistant(context)
        model.says("Petrol.")
        assistant.say("Welche Farbe war das?")
        assertTrue(model.messages(), "Petrol ist schön." in model.messages() && "Meine Lieblingsfarbe ist Petrol" in model.messages())
        assertEquals(
            listOf(true to "Meine Lieblingsfarbe ist Petrol", false to "Petrol ist schön.", true to "Welche Farbe war das?", false to "Petrol."),
            shown(),
        )
    }

    /** What names something personal and was answered by the phone is shown again and never sent. */
    @Test fun aPrivateLineOfThePhoneStaysOnIt() {
        model.isUnreachable()
        assertTrue(assistant.say("Erinnere mich um fünf an den Aktenschrank").ok)
        model.says("Gern.")
        assistant.say("Danke dir")
        assertFalse(model.messages(), "Aktenschrank" in model.messages())
        assertTrue(shown().toString(), shown().any { (byUser, text) -> byUser && "Aktenschrank" in text })
    }

    @Test fun afterDeletingThereIsNothingToTellOrShow() {
        model.says("Acht.")
        assistant.say("Eine Zahl mit Zebra")
        assertTrue(runBlocking { history().deleteAll() })
        assertNull(runBlocking { history().talkBefore(null) })
        model.says("Weiß ich nicht.")
        assistant.say("Was war das?")
        assertFalse(model.messages(), "Zebra" in model.messages())
    }

    /** What others wrote is read out and not written down, also when it is asked for once more. */
    @Test fun wordsOfOthersThatWereReadOutAreNotKept() {
        val listener = Robolectric.setupService(IrisNotificationListener::class.java).apply { onListenerConnected() }
        try {
            val answer = PendingIntent.getBroadcast(context, 1, Intent("org.example.REPLY"), PendingIntent.FLAG_MUTABLE)
            @Suppress("DEPRECATION")
            val message = Notification.Builder(context, "chat").setContentTitle("Samira Muster").setContentText("Der Code ist Zwetschgenkuchen.")
                .addAction(Notification.Action.Builder(0, "Antworten", answer).addRemoteInput(RemoteInput.Builder("text").build()).build()).build()
            shadowOf(listener).addActiveNotification("org.example.chat", 1, message)

            model.isUnreachable()
            assertTrue("Zwetschgenkuchen" in assistant.say("Lies mir meine Nachrichten vor").told)
            assertFalse(shown().toString(), written("Zwetschgenkuchen"))
            model.isUnreachable()
            assertTrue("Zwetschgenkuchen" in assistant.say("Sag das nochmal").told)
            assertFalse(shown().toString(), written("Zwetschgenkuchen"))
            val note = context.getString(R.string.history_not_kept)
            assertEquals(shown().toString(), listOf(false to note, false to note), shown().filterNot { it.first })

            // two requests in one sentence: the core names only the last part
            for (both in listOf(
                "Lies mir meine Nachrichten vor und stell einen Timer auf 5 Minuten",
                "Lies meine Nachrichten vor und setz Milch auf die Einkaufsliste",
                "Lies mir meine Nachrichten vor und wie spät ist es",
                "Wie spät ist es und lies mir meine Nachrichten vor",
            )) {
                model.isUnreachable()
                assertTrue(both, "Zwetschgenkuchen" in assistant.say(both).told)
                assertFalse("$both: ${shown()}", written("Zwetschgenkuchen"))
                model.isUnreachable()
                assistant.say("Sag das nochmal")
                assertFalse("$both, repeated: ${shown()}", written("Zwetschgenkuchen"))
            }
        } finally {
            listener.onListenerDisconnected()
        }
    }

    /** Whether [word] stands anywhere in the files of the history. */
    private fun written(word: String): Boolean {
        shown() // what is still to be written goes first
        val bytes = String(word.toByteArray(), Charsets.ISO_8859_1)
        return File(context.filesDir, "history").walk().filter { it.isFile }.any { bytes in String(it.readBytes(), Charsets.ISO_8859_1) }
    }

    /** A tapped offer is kept with the sentence it stands for, and that sentence decides who may read it. */
    @Test fun aTappedOfferIsAsPrivateAsItsSentence() {
        model.isUnreachable()
        val offered = assistant.say("Jacke in Musterhausen").suggestions
        assertTrue("$offered", offered.isNotEmpty())
        assistant.answering { chooseSuggestion(offered.first().token) }
        model.says("Gern.")
        assistant.say("Danke")
        assertTrue(shown().toString(), shown().any { (byUser, text) -> byUser && "Musterhausen" in text })
        assertFalse(model.messages(), "Musterhausen" in model.messages())
    }

    /** The screen asks this while it draws, also while the file is being opened. */
    @Test fun whetherAnythingIsKeptIsKnownWithoutWaiting() {
        val history = history()
        val held = CountDownLatch(1)
        val release = CountDownLatch(1)
        val holder = thread { synchronized(history) { held.countDown(); release.await() } }
        try {
            assertTrue(held.await(5, TimeUnit.SECONDS))
            val keeps = FutureTask { history.keeps }.also { thread(block = it::run) }
            assertTrue(keeps.get(5, TimeUnit.SECONDS))
        } finally {
            release.countDown()
            holder.join()
        }
    }

    /** A damaged file: the talk goes on in memory, and deleting throws the file away. */
    @Test fun aFileThatCannotBeOpenedKeepsTheTalkInMemoryAndCanBeDeleted() {
        val file = File(context.filesDir, "history/history.db").apply { parentFile!!.mkdirs(); writeText("Zebra, keine Datenbank. ".repeat(200)) }
        model.says("Acht.")
        assistant.say("Merk dir die Zahl acht")
        model.says("Acht.")
        assistant.say("Welche Zahl war es?")
        assertTrue(model.messages(), "Merk dir die Zahl acht" in model.messages())
        assertFalse(history().keeps)

        assertTrue(runBlocking { history().deleteAll() })
        assertFalse(file.exists() && "Zebra" in file.readText())
        assertTrue(history().keeps)
        model.says("Gern.")
        assistant.say("Neuer Anfang")
        assertEquals(listOf(true to "Neuer Anfang", false to "Gern."), shown())
        assertFalse(model.messages(), "Zahl acht" in model.messages())
    }

    private val folder = File(context.filesDir, "history")

    /** The talk goes on as always, and nothing of it is ever in a file. */
    @Test fun withTheHistoryOffNoFileIsWritten() {
        history().save(false)
        model.says("Petrol ist schön.")
        assistant.say("Meine Lieblingsfarbe ist Petrol")
        model.says("Petrol.")
        assistant.say("Welche Farbe war das?")
        assertTrue(model.messages(), "Meine Lieblingsfarbe ist Petrol" in model.messages())
        assertFalse("${folder.list()?.toList()}", folder.exists())
        assertFalse(history().keeps)
        assertFalse("it stays off", context.getSharedPreferences("iris-history", 0).getBoolean("saves", true))
    }

    @Test fun whatWasKeptBeforeStaysUntilItIsDeleted() {
        model.says("Sieben.")
        assistant.say("Merk dir die Zahl sieben")
        history().save(false)
        model.says("Gern.")
        assistant.say("Etwas Neues")
        assertFalse("it is in the other place", "Zahl sieben" in model.messages())
        history().save(true)
        assertEquals(listOf(true to "Merk dir die Zahl sieben", false to "Sieben."), shown())
        history().save(false)
        assertTrue(runBlocking { history().deleteAll() })
        history().save(true)
        assertEquals(emptyList<Any>(), shown())
    }

    /** Its question was written into the other place. */
    @Test fun aLineThatRunsWhileItIsSwitchedOffIsNotKept() {
        model.says("Acht.") { history().save(false) }
        assistant.say("Merk dir die Zahl acht")
        assertFalse(history().keeps)
        model.says("Gern.")
        assistant.say("Etwas Neues")
        assertFalse(model.messages(), "Acht." in model.messages())
    }
}
