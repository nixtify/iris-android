package app.iris.ui

import android.app.Notification
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import android.speech.RecognitionService
import android.speech.SpeechRecognizer
import app.iris.agent.withoutTime
import app.iris.capabilities.HiltTestApp
import app.iris.skills.IrisNotificationListener
import app.iris.skills.OnlineConsent
import app.iris.skills.OnlineLookup
import app.iris.skills.OnlineService
import app.iris.ui.ChatStage.Companion.NOTE
import app.iris.ui.preview.PanelPhase
import org.json.JSONObject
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
import org.robolectric.shadows.ShadowSpeechRecognizer

/** From the request to the action without looking and without a tap on the panel: Iris reads out what she is about to do, and listens. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = HiltTestApp::class, shadows = [FakeVoice::class])
class AgentVoiceTest {
    private val stage = ChatStage()
    private val model get() = stage.model
    private val chat get() = stage.chat
    private val voice: FakeVoice get() = FakeVoice.last!!
    private val replies = mutableListOf<Intent>()

    @Before fun setUp() {
        stage.open()
        val service = ComponentName("org.example.stt", "org.example.stt.Service")
        shadowOf(stage.context.packageManager).run { addServiceIfNotPresent(service); addIntentFilterForService(service, IntentFilter(RecognitionService.SERVICE_INTERFACE)) }
        stage.until("the engine is asked for") { FakeVoice.last != null }
        voice.loads()
    }
    @After fun tearDown() = stage.close()

    private var ear: SpeechRecognizer? = null
    /** The microphone is open, by a tap or by itself, and the user says [text]. */
    private fun hears(text: String) {
        stage.until("listens") { ShadowSpeechRecognizer.getLatestSpeechRecognizer() !== ear }
        ear = ShadowSpeechRecognizer.getLatestSpeechRecognizer()
        shadowOf(ear).triggerOnReadyForSpeech(Bundle()); stage.goOn()
        shadowOf(ear).triggerOnResults(Bundle().apply { putStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION, arrayListOf(text)) })
    }
    private fun starts(text: String) { ear = ShadowSpeechRecognizer.getLatestSpeechRecognizer(); chat.toggleListening { }; hears(text) }
    /** Iris says everything she has to say; returns it. */
    private fun listen(): String {
        voice.heard.clear()
        stage.until("she speaks") { voice.now != null || voice.heard.isNotEmpty() }
        stage.quiet(); stage.goOn()
        while (voice.now != null) { voice.finishes(); stage.goOn() }
        return voice.heard.joinToString(" ")
    }
    private fun listensAgain() = ShadowSpeechRecognizer.getLatestSpeechRecognizer() !== ear

    @Test fun deletingFromTheRequestToTheAction() = with(stage) {
        model.calls("reminder_delete" to due.named(NOTE))
        starts("Lösch die Erinnerung mit dem Fahrradschloss")
        assertEquals("Soll ich die Erinnerung $NOTE löschen?", listen().withoutTime())
        // a plain yes is not enough, and she says what is
        model.decides("yes")
        hears("Ja")
        assertEquals("Ein einfaches Ja reicht hier nicht. Soll ich die Erinnerung $NOTE löschen? Sag dann Ja, löschen.", listen().withoutTime())
        model.decides("yes", "reminder.delete"); model.says("Ist gelöscht.")
        hears("Ja, Erinnerung löschen")
        assertEquals("Ist gelöscht.", listen())
        assertTrue(reminders().isEmpty())
        assertFalse("nothing is asked any more", listensAgain())
    }

    /** Notes are sorted, agreed to and put back without a look at the phone: all is as before. */
    @Test fun sortingNotesFromTheRequestToTheUndo() = with(stage) {
        val titles = listOf("Ahorn", "Birke", "Eiche", "Linde")
        shelf.add(*titles.toTypedArray())
        val shelves = app.iris.notes.CoreShelf(context)
        shelves.create(null, "Bäume")
        fun sorted() = shelves.folder(shelves.folder(null)!!.folders.single { it.name == "Bäume" }.id)!!.notes.map { it.name }.toSet()
        model.calls(*titles.map { "note_move" to shelf.named(it).put("folder", "Bäume") }.toTypedArray()); model.says("Ich habe einen Vorschlag.")
        starts("Räum meine Notizen auf")
        val asked = listen()
        assertTrue(asked, asked.startsWith("Ich habe einen Vorschlag.") && "vier Notizen verschoben" in asked)
        assertEquals("nothing happens before the yes", emptySet<String>(), sorted())
        model.decides("yes", "entry.draft"); model.says("Ist sortiert.")
        hears("Ja, mach so")
        assertEquals("Ist sortiert.", listen())
        assertEquals(titles.toSet(), sorted())
        model.calls("entry_undo" to JSONObject()); model.says("Alles wie vorher.")
        starts("Nimm das zurück")
        assertEquals("Alles wie vorher.", listen())
        assertEquals(emptySet<String>(), sorted())
        assertEquals(titles.toSet(), shelf.texts())
    }

    /** What is read out are the checked arguments, also when the model says something else before. */
    @Test fun sendingFromTheRequestToTheAction() = with(stage) {
        val listener = Robolectric.setupService(IrisNotificationListener::class.java)
        listener.onListenerConnected()
        try {
            val answer = PendingIntent.getBroadcast(context, 1, Intent("org.example.REPLY"), PendingIntent.FLAG_MUTABLE)
            @Suppress("DEPRECATION")
            val message = Notification.Builder(context, "chat").setContentTitle("Sam").setContentText("Wann kommst du?")
                .addAction(Notification.Action.Builder(0, "Antworten", answer).addRemoteInput(RemoteInput.Builder("text").build()).build()).build()
            shadowOf(listener).addActiveNotification("org.example.chat", 1, message)
            val pen = model.writes()
            starts("Schreib Sam, dass ich später komme")
            pen.write("Ich schreibe Max.")
            pen.calls("notification_reply", JSONObject().put("message", "Ich komme später").put("from", "Sam"))
            val asked = listen()
            assertTrue(asked, asked.startsWith("Ich schreibe Max. Soll ich Sam") && asked.endsWith("antworten: Ich komme später?"))
            assertTrue("nothing is sent yet", shadowOf(context).broadcastIntents.none { it.action == "org.example.REPLY" })
            val yes = question!!.yesText!!
            model.decides("yes", "notification.reply"); model.says("Ist gesendet.")
            hears(yes)
            assertEquals("Ist gesendet.", listen())
            replies += shadowOf(context).broadcastIntents.filter { it.action == "org.example.REPLY" }
            assertEquals("Ich komme später", RemoteInput.getResultsFromIntent(replies.single()).getCharSequence("text").toString())
        } finally { listener.onListenerDisconnected() }
    }

    /** The question names the service, a no sends and keeps nothing, a yes is kept for this one. */
    @Test fun aServiceIsNamedAndAskedFor() = with(stage) {
        context.getSharedPreferences("iris-online", 0).edit().clear().commit()
        val looked = mutableListOf<String>()
        OnlineLookup.networkForTests = { looked += it.host; null }
        try {
            fun wants() { model.calls("lyrics_show" to JSONObject().put("song", "Beispiellied")); starts("Zeig mir den Text von Beispiellied") }
            wants()
            assertTrue(listen().contains("genius", ignoreCase = true))
            model.decides("no"); model.says("Dann nicht.")
            hears("Nein"); assertEquals("Dann nicht.", listen())
            assertTrue(looked.isEmpty() && !OnlineConsent.allowed(context, OnlineService.LYRICS))
            wants(); listen()
            model.decides("yes"); model.says("Dazu habe ich nichts gefunden.")
            hears("Ja"); listen()
            assertEquals(listOf("genius.com"), looked)
            assertEquals(listOf(OnlineService.LYRICS), OnlineService.entries.filter { OnlineConsent.allowed(context, it) })
        } finally { OnlineLookup.networkForTests = null }
    }

    /** The tick ends her question at once, her answer to it is read, and she does not listen on. */
    @Test fun aTickWhileSheReadsTheQuestion() = with(stage) {
        model.calls("reminder_delete" to due.named(NOTE))
        starts("Lösch die Erinnerung mit dem Fahrradschloss")
        until("she asks") { voice.now?.startsWith("Soll ich") == true }
        model.says("Ist gelöscht.")
        chat.confirmQuestion(question!!.id)
        assertNull("she stops", voice.now)
        assertEquals("Ist gelöscht.", listen())
        assertTrue(reminders().isEmpty()); goOn()
        assertFalse(listensAgain())
    }

    /** ✓ or ✕ while the microphone waits for the answer: there is nothing left to listen for. */
    @Test fun aTapWhileSheListens() = with(stage) {
        for (tick in listOf(false, true)) {
            model.calls("reminder_delete" to due.named(NOTE))
            starts("Lösch die Erinnerung mit dem Fahrradschloss"); listen()
            until("listens") { listensAgain() }
            shadowOf(ShadowSpeechRecognizer.getLatestSpeechRecognizer()).triggerOnReadyForSpeech(Bundle()); goOn()
            assertTrue(chat.voiceSession.value)
            if (tick) { model.says("Ist gelöscht."); chat.confirmQuestion(question!!.id); assertEquals("Ist gelöscht.", listen()) } else chat.cancelQuestion(question!!.id)
            goOn()
            assertFalse(chat.voiceSession.value || chat.listening.value)
            assertNull(panel)
        }
        assertTrue(reminders().isEmpty())
    }

    /** What she is reading when the older question is ticked is read to its end, and the answer to the tick after it. */
    @Test fun aTickBesideAnotherAnswerWaitsForTheVoice() = with(stage) {
        asksToDelete()
        model.says("Es war einmal ein Vulkan.")
        chat.send("Erzähl mir eine Geschichte über Vulkane")
        until("she reads") { voice.now == "Es war einmal ein Vulkan." }
        assertEquals(PanelPhase.WAITING, phase)
        model.says("Ist gelöscht.")
        chat.confirmQuestion(question!!.id)
        until("it stands there") { texts.last() == "Ist gelöscht." }
        assertEquals("Es war einmal ein Vulkan.", voice.now)
        voice.finishes(); until("now that") { voice.now == "Ist gelöscht." }
    }
}
