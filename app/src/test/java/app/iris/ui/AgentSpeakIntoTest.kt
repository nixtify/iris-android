package app.iris.ui

import android.content.ComponentName
import android.content.IntentFilter
import android.os.Bundle
import android.speech.RecognitionService
import android.speech.SpeechRecognizer
import app.iris.capabilities.HiltTestApp
import app.iris.capabilities.WorkStage
import app.iris.capabilities.WorkStage.Companion.BATTERY
import app.iris.capabilities.WorkStage.Companion.NOTE
import app.iris.capabilities.WorkStage.Companion.OPEN
import app.iris.core.CoreBridge
import org.json.JSONArray
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSpeechRecognizer

/** The microphone while Iris works: she falls silent and listens, the work goes on, and what is said belongs to it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = HiltTestApp::class, shadows = [FakeVoice::class])
class AgentSpeakIntoTest {
    private val stage = WorkStage()
    private val model get() = stage.model
    private val chat get() = stage.chat
    private val voice: FakeVoice get() = FakeVoice.last!!

    @Before fun setUp() {
        val service = ComponentName("org.example.stt", "org.example.stt.Service")
        shadowOf(stage.context.packageManager).run { addServiceIfNotPresent(service); addIntentFilterForService(service, IntentFilter(RecognitionService.SERVICE_INTERFACE)) }
    }
    @After fun tearDown() = stage.close()

    private fun begin(vararg slow: String) {
        stage.open(*slow)
        stage.until("the engine is asked for") { FakeVoice.last != null }
        voice.loads(); stage.goOn()
    }
    private fun says(text: String) = stage.until("says \"$text\", heard ${voice.heard}") { voice.now == text }
    private fun listenToTheEnd() { stage.goOn(); while (voice.now != null) { voice.finishes(); stage.goOn() } }

    /** A tap on the microphone; she listens. */
    private fun tap(): SpeechRecognizer {
        val before = ShadowSpeechRecognizer.getLatestSpeechRecognizer()
        chat.toggleListening { }
        stage.until("listens") { ShadowSpeechRecognizer.getLatestSpeechRecognizer().let { it != null && it !== before } }
        return ShadowSpeechRecognizer.getLatestSpeechRecognizer().also { shadowOf(it).triggerOnReadyForSpeech(Bundle()); stage.goOn() }
    }
    private fun SpeechRecognizer.understands(text: String) =
        shadowOf(this).triggerOnResults(Bundle().apply { putStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION, arrayListOf(text)) })

    @Test fun whatIsSaidBelongsToTheWorkAndItsAnswerIsRead() = with(stage) {
        begin("battery.show")
        val first = model.writes()
        chat.send("Wie voll ist der Akku?")
        first.write("Ich sehe nach. Moment noch."); says("Ich sehe nach.")
        first.calls("battery_show", BATTERY.second)
        until("looks") { "battery.show" in begun }
        val microphone = tap()
        assertNull("silent at once", voice.now)
        assertTrue(chat.voiceSession.value && chat.listening.value)
        assertTrue("the work goes on", chat.lines.last().working)
        microphone.understands("Und sag es kurz")
        until("it stands there") { "Und sag es kurz" in said() }
        assertEquals(listOf("Wie voll ist der Akku?", "Iris: Ich sehe nach. Moment noch.", "Und sag es kurz", "…"), said())
        model.says("Fast voll.")
        hold.countDown(); says("Fast voll."); listenToTheEnd()
        assertEquals("nothing of before is read once more", listOf("Ich sehe nach.", "Fast voll."), voice.heard)
        assertEquals(2, model.asked.size)
        assertFalse(chat.voiceSession.value)
    }

    /** Nothing is read into the microphone. The answer that comes meanwhile only stands there, and what is said then is a new request. */
    @Test fun anAnswerThatComesWhileSheListensIsNotRead() = with(stage) {
        begin("battery.show")
        model.calls(BATTERY)
        starts("Wie voll ist der Akku?", "battery.show")
        val microphone = tap()
        model.says("Fast voll.")
        hold.countDown(); until("the answer") { said().last() == "Iris: Fast voll." }; goOn()
        assertEquals(emptyList<String>(), voice.heard)
        assertTrue("she still listens", chat.voiceSession.value)
        model.says("Paris.")
        microphone.understands("Was ist die Hauptstadt von Frankreich?")
        says("Paris.")
        assertEquals(listOf("Wie voll ist der Akku?", "Iris: Fast voll.", "Was ist die Hauptstadt von Frankreich?", "Iris: Paris."), said())
    }

    /** The second tap ends the listening, and not the work: what comes of that is read again. */
    @Test fun tappingWhileSheListensDoesNotEndTheWork() = with(stage) {
        begin("battery.show")
        model.calls(BATTERY)
        starts("Wie voll ist der Akku?", "battery.show")
        tap()
        chat.toggleListening { }; goOn()
        assertFalse(chat.voiceSession.value || chat.listening.value)
        assertTrue(chat.lines.last().working)
        model.says("Fast voll.")
        hold.countDown(); says("Fast voll.")
        assertEquals(listOf("Wie voll ist der Akku?", "Iris: Fast voll."), said())
    }

    @Test fun aSpokenStopIsAStop() = with(stage) {
        begin("battery.show")
        model.calls(BATTERY)
        starts("Wie voll ist der Akku?", "battery.show")
        tap().understands("Stopp"); quiet()
        assertEquals("Gestoppt, nichts geändert", stopped()?.title)
        listenToTheEnd()
        assertEquals("a notice is not read", emptyList<String>(), voice.heard)
        assertEquals(1, model.asked.size)
    }

    /** What is typed into the reading ends it as well, and only what comes after is read. */
    @Test fun typingEndsTheReadingToo() = with(stage) {
        begin()
        val pen = model.writes()
        chat.send("Erzähl mir eine lange Geschichte über Vulkane")
        pen.write("Es war einmal. Ein Vulkan. Er"); says("Es war einmal.")
        chat.send("Lieber kurz")
        assertNull(voice.now)
        pen.write(" spuckte. Ende."); goOn()
        model.says("Der Vulkan brach aus.")
        pen.done(); says("Der Vulkan brach aus."); listenToTheEnd()
        assertEquals(listOf("Es war einmal.", "Der Vulkan brach aus."), voice.heard)
        assertEquals(listOf("Erzähl mir eine lange Geschichte über Vulkane", "Iris: Es war einmal. Ein Vulkan. Er spuckte. Ende.", "Lieber kurz", "Iris: Der Vulkan brach aus."), said())
    }

    /** A question that came while the microphone was already open was neither read out nor waited for: ending that leaves it open. */
    @Test fun aQuestionThatCameWhileSheListenedStays() = with(stage) {
        shelf.clear(); due.add(NOTE); begin("battery.show")
        model.calls(BATTERY)
        starts("Wie voll ist der Akku?", "battery.show")
        model.calls("reminder_delete" to due.named(NOTE))
        tap()
        hold.countDown(); until("the question") { chat.preview.value != null }; quiet()
        assertTrue(chat.voiceSession.value)
        chat.toggleListening { }; goOn()
        assertNotNull(chat.preview.value)
        assertEquals(1, JSONArray(CoreBridge.openConfirmations()).length())
    }

    /** Said while a stopped work is still coming to its end: it was spoken, so what it leads to is read out. */
    @Test fun whatIsSaidWhileAStopRunsOutIsAnsweredAloud() = with(stage) {
        shelf.clear(); due.add(NOTE); begin("app.open")
        model.calls(OPEN)
        starts("Öffne die Galerie", "app.open")
        chat.stop(); goOn()
        model.says("Die Galerie ist offen.")
        model.calls("reminder_delete" to due.named(NOTE))
        tap().understands("Lösch die Erinnerung mit dem Fahrradschloss"); goOn()
        hold.countDown()
        until("she asks aloud, heard ${voice.heard}") {
            voice.now?.let { if ("löschen" !in it) voice.finishes() }
            voice.now?.contains("löschen") == true
        }
    }

    /** The cross on an older question ends the listening, and what Iris is at is read again. */
    @Test fun theCrossWhileSheListensGivesHerVoiceBack() = with(stage) {
        shelf.clear(); due.add(NOTE); begin()
        model.calls("reminder_delete" to due.named(NOTE))
        chat.send("Lösch die Erinnerung mit dem Fahrradschloss")
        until("the question") { chat.preview.value != null }; quiet(); listenToTheEnd()
        val pen = model.writes()
        chat.send("Erzähl mir eine lange Geschichte über Vulkane")
        pen.write("Es war einmal. Ein Vulkan. Er"); says("Es war einmal.")
        tap()
        assertNull(voice.now)
        chat.cancelQuestion(chat.preview.value!!.question.id); goOn()
        model.says("Fast voll.")
        pen.calls("battery_show", BATTERY.second)
        // what she was writing when the user spoke up stays unread, what comes after it is read
        says("Fast voll.")
    }
}

