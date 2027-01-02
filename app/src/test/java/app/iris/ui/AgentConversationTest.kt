package app.iris.ui

import android.app.Application
import android.content.ComponentName
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioManager
import android.os.Bundle
import android.speech.RecognitionService
import android.speech.SpeechRecognizer
import androidx.test.core.app.ApplicationProvider
import app.iris.agent.FakeModel
import app.iris.assistant.Assistant
import app.iris.assistant.VoiceOutput
import app.iris.capabilities.HiltTestApp
import app.iris.local.EntryKind
import app.iris.local.LocalStore
import app.iris.notes.NoteFixtures
import app.iris.voice.SpeechInput
import app.iris.voice.conversation.Conversation
import com.anisync.android.data.AppSettings
import com.anisync.android.presentation.home.HomeViewModel
import java.util.Locale
import java.util.concurrent.TimeUnit
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowSpeechRecognizer

/** A conversation without hands: one tap, then Iris listens again after every answer until it is ended. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = HiltTestApp::class, shadows = [FakeVoice::class])
class AgentConversationTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val store = LocalStore(context)
    private val shelf = NoteFixtures(context)
    private val model = FakeModel(context)
    private lateinit var chat: HomeViewModel
    private val voice: FakeVoice get() = FakeVoice.last!!
    private val problems = mutableListOf<HomeViewModel.ListenProblem>()
    private val ear: SpeechRecognizer get() = ShadowSpeechRecognizer.getLatestSpeechRecognizer()

    @Before fun setUp() {
        Locale.setDefault(Locale.GERMAN)
        EntryKind.entries.forEach { kind -> store.all(kind).forEach { store.delete(it.id) } }; shelf.clear()
        model.connect()
        val service = ComponentName("org.example.stt", "org.example.stt.Service")
        shadowOf(context.packageManager).run { addServiceIfNotPresent(service); addIntentFilterForService(service, IntentFilter(RecognitionService.SERVICE_INTERFACE)) }
        chat = HomeViewModel(SpeechInput(context), Assistant(context), VoiceOutput(context), context, AppSettings(context))
        until("the engine is asked for") { FakeVoice.last != null }
        voice.loads()
    }
    @After fun tearDown() { chat.pauseInteraction(); model.disconnect() }

    private fun until(what: String, done: () -> Boolean) {
        val end = System.currentTimeMillis() + 20_000
        while (!done() && System.currentTimeMillis() < end) { ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS); Thread.sleep(2) }
        assertTrue("$what: heard=${voice.heard} lines=${chat.lines.map { "${it.text} working=${it.working}" }} problems=$problems", done())
    }
    private fun goOn() = repeat(10) { ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS); Thread.sleep(2) }
    private fun pass(millis: Long) { ShadowLooper.idleMainLooper(millis, TimeUnit.MILLISECONDS); goOn() }
    private fun words(text: String) = Bundle().apply { putStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION, arrayListOf(text)) }

    private fun starts(): SpeechRecognizer {
        chat.startConversation { problems += it }
        until("listens") { ShadowSpeechRecognizer.getLatestSpeechRecognizer() != null }
        goOn()
        return ear
    }
    private fun SpeechRecognizer.says(text: String) {
        shadowOf(this).triggerOnReadyForSpeech(Bundle()); goOn()
        shadowOf(this).triggerOnResults(words(text))
    }
    private fun SpeechRecognizer.begins(text: String) {
        shadowOf(this).triggerOnReadyForSpeech(Bundle()); goOn()
        shadowOf(this).triggerOnPartialResults(words(text)); goOn()
    }
    /** The answer is there and read to its end. */
    private fun answered(text: String) {
        until("answers \"$text\"") { chat.lines.lastOrNull()?.let { it.text == text && !it.working } == true }
        goOn(); while (voice.now != null) { voice.finishes(); goOn() }
    }
    private fun listensAgain(after: SpeechRecognizer): SpeechRecognizer {
        until("listens again") { ear !== after }
        goOn()
        return ear
    }
    private fun staysClosed(last: SpeechRecognizer) { pass(2_000); assertTrue("no new listening", ear === last) }

    @Test fun oneTapThenSheListensAfterEveryAnswer() {
        val first = starts()
        model.says("Paris."); first.says("Was ist die Hauptstadt von Frankreich?")
        answered("Paris.")
        val second = listensAgain(first)
        model.says("Rom."); second.says("Und von Italien?")
        answered("Rom.")
        listensAgain(second)
        assertTrue(chat.conversation.isOn)
        assertEquals(4, chat.lines.size)
    }

    @Test fun silenceIsNoProblemAndSheGoesOnListening() {
        var last = starts()
        repeat(4) {
            shadowOf(last).triggerOnReadyForSpeech(Bundle()); pass(5_000)
            shadowOf(last).triggerOnError(SpeechRecognizer.ERROR_SPEECH_TIMEOUT)
            assertTrue("the bar and the button do not blink while she starts anew", chat.listening.value && chat.voiceSession.value)
            last = listensAgain(last)
        }
        assertTrue(chat.conversation.isOn)
        assertTrue(problems.isEmpty() && chat.lines.isEmpty())
    }

    @Test fun theStopButtonStopsTheWorkAndNotTheConversation() {
        val first = starts()
        val pen = model.writes()
        first.says("Erzähl mir eine lange Geschichte")
        pen.write("Es war einmal. Und dann")
        until("she reads") { voice.now != null }
        pass(1_000)
        assertTrue("there is something to stop", chat.stoppable)
        chat.stop(); goOn()
        pen.done()
        goOn(); while (voice.now != null) { voice.finishes(); goOn() }
        listensAgain(first)
        assertTrue(chat.conversation.isOn)
    }

    @Test fun endingWhileSheWorksSilencesHerAndTheWorkGoesOn() {
        val first = starts()
        val pen = model.writes()
        first.says("Erzähl mir eine lange Geschichte")
        pen.write("Es war einmal. Und dann")
        until("she reads") { voice.now != null }
        chat.endConversation(); goOn()
        assertFalse(chat.conversation.isOn)
        assertEquals(null, voice.now)
        val heard = voice.heard.size
        assertTrue("the work goes on", chat.working)
        pen.write(" kam ein Ende."); pen.done()
        until("answered") { !chat.working }
        goOn()
        assertEquals("nothing more is read", heard, voice.heard.size)
        assertEquals("Es war einmal. Und dann kam ein Ende.", chat.lines.last().text)
        staysClosed(first)
    }

    @Test fun aBrokenRecogniserEndsItWithOneHint() {
        var last = starts()
        repeat(Conversation.MAX_FAILURES - 1) {
            shadowOf(last).triggerOnError(SpeechRecognizer.ERROR_CLIENT)
            last = listensAgain(last)
        }
        assertTrue(problems.isEmpty())
        shadowOf(last).triggerOnError(SpeechRecognizer.ERROR_CLIENT)
        until("ends") { !chat.conversation.isOn }
        assertEquals(1, problems.size)
        staysClosed(last)
    }

    @Test fun aGoodbyeIsAnsweredAndEndsIt() {
        val first = starts()
        model.says("Bis dann."); first.says("Tschüss!")
        answered("Bis dann.")
        until("ends") { !chat.conversation.isOn }
        staysClosed(first)
    }

    @Test fun theMicrophoneButtonMutesAndUnmutes() {
        val first = starts()
        first.begins("Setz Schokolade")
        assertEquals("Setz Schokolade", chat.heard.value)
        chat.toggleListening { problems += it }
        goOn()
        assertTrue(chat.conversation.isOn && chat.conversation.isMuted)
        assertFalse(chat.listening.value)
        assertEquals("what was half said is dropped", "", chat.heard.value)
        staysClosed(first)
        assertTrue(chat.lines.isEmpty())
        chat.toggleListening { problems += it }
        listensAgain(first)
        assertFalse(chat.conversation.isMuted)
        assertTrue(chat.conversation.isOn)
    }

    @Test fun whileSheSpeaksATapCutsHerOffAndListens() {
        val first = starts()
        model.says("Paris ist die Hauptstadt. Dort wohnen viele."); first.says("Was ist die Hauptstadt von Frankreich?")
        until("speaks") { voice.now != null && chat.lines.none { it.working } }
        chat.toggleListening { problems += it }
        goOn()
        assertEquals(null, voice.now)
        listensAgain(first)
        assertTrue(chat.conversation.isOn)
        assertFalse(chat.conversation.isMuted)
    }

    @Test fun sendNowTakesTheWordsWhenTheRecogniserSaysNothingBack() {
        val first = starts()
        first.begins("Habe ich morgen Zeit?")
        model.says("Ja, ab Mittag.")
        chat.sendNow()
        pass(2_000)
        assertTrue("it gets three seconds to finish", chat.lines.isEmpty())
        pass(1_500)
        answered("Ja, ab Mittag.")
        assertEquals("Habe ich morgen Zeit?", chat.lines.first().text)
        listensAgain(first)
    }

    @Test fun sendNowTakesTheFinalTextWhenItComesInTime() {
        val first = starts()
        first.begins("Habe ich morgen")
        chat.sendNow(); goOn()
        model.says("Ja.")
        shadowOf(first).triggerOnResults(words("Habe ich morgen Zeit?"))
        answered("Ja.")
        pass(5_000)
        assertEquals("sent once", 2, chat.lines.size)
        assertEquals("Habe ich morgen Zeit?", chat.lines.first().text)
    }

    private val note = "Zahlencode Fahrradschloss"
    private val audio get() = shadowOf(context.getSystemService(AudioManager::class.java))
    private fun focus(change: Int) { audio.lastAudioFocusRequest.listener.onAudioFocusChange(change); goOn() }

    /** She was asked to delete a note, has asked back and listens for the answer. The id of the question and the recogniser that listens. */
    private fun asksBack(): Pair<String, SpeechRecognizer> {
        shelf.add(note)
        val first = starts()
        model.calls("note_delete" to shelf.named(note))
        first.says("Lösch die Notiz mit dem Fahrradschloss")
        until("asks") { chat.preview.value != null && chat.lines.none { it.working } }
        goOn(); while (voice.now != null) { voice.finishes(); goOn() }
        val second = listensAgain(first)
        shadowOf(second).triggerOnReadyForSpeech(Bundle()); goOn()
        return chat.preview.value!!.question.id to second
    }

    @Test fun endedAfterATickTheMicrophoneStaysClosed() {
        val (id, ear2) = asksBack()
        val pen = model.writes()
        chat.confirmQuestion(id)
        until("Iris works on the tick") { model.asked.size == 2 }
        chat.endConversation(); goOn()
        pen.write("Ist gelöscht. Noch etwas?"); pen.done()
        answered("Ist gelöscht. Noch etwas?")
        staysClosed(ear2)
        assertFalse(chat.listening.value || chat.voiceSession.value)
    }

    @Test fun musicStartedWhileATickIsAnsweredEndsIt() {
        val (id, ear2) = asksBack()
        val pen = model.writes()
        chat.confirmQuestion(id)
        until("Iris works on the tick") { model.asked.size == 2 }
        focus(AudioManager.AUDIOFOCUS_LOSS)
        pen.write("Ist gelöscht."); pen.done()
        answered("Ist gelöscht.")
        until("ends") { !chat.conversation.isOn }
        staysClosed(ear2)
    }

    @Test fun anotherQuestionDismissedDoesNotOpenTheMicrophoneUnderATick() {
        val (id, ear2) = asksBack()
        val pen = model.writes()
        chat.confirmQuestion(id)
        until("Iris works on the tick") { model.asked.size == 2 }
        chat.cancelQuestion("another")
        staysClosed(ear2)
        pen.write("Ist gelöscht."); pen.done()
        answered("Ist gelöscht.")
        listensAgain(ear2)
    }

    @Test fun theQuestionDismissedWhileSheListensLeavesTheBarListening() {
        val (id, ear2) = asksBack()
        chat.cancelQuestion(id)
        val third = listensAgain(ear2)
        third.begins("Was steht morgen an")
        assertTrue(chat.voiceSession.value && chat.listening.value)
        assertEquals("Was steht morgen an", chat.heard.value)
    }

    @Test fun endedRightAfterASilenceTheButtonWorksAgain() {
        val first = starts()
        shadowOf(first).triggerOnReadyForSpeech(Bundle()); pass(5_000)
        shadowOf(first).triggerOnError(SpeechRecognizer.ERROR_SPEECH_TIMEOUT)
        ShadowLooper.idleMainLooper()
        chat.endConversation()
        goOn()
        assertFalse(chat.listening.value || chat.voiceSession.value)
        chat.toggleListening { problems += it }
        val second = listensAgain(first)
        shadowOf(second).triggerOnReadyForSpeech(Bundle()); goOn()
        assertTrue(chat.listening.value)
    }

    @Test fun whatSpeaksForAWhileDoesNotArriveAsARequest() {
        val first = starts()
        shadowOf(first).triggerOnReadyForSpeech(Bundle()); goOn()
        audio.setActivePlaybackConfigurationsFor(listOf(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE).build()), false)
        focus(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT)
        assertTrue(chat.conversation.isOn && chat.conversation.isHeld)
        assertFalse(chat.listening.value)
        shadowOf(first).triggerOnResults(words("In zweihundert Metern rechts abbiegen"))
        staysClosed(first)
        assertTrue(chat.lines.isEmpty())
        audio.setActivePlaybackConfigurationsFor(emptyList(), false)
        focus(AudioManager.AUDIOFOCUS_GAIN)
        listensAgain(first)
        assertFalse(chat.conversation.isHeld)
    }

    /** Some recognisers ask for the focus themselves to open the microphone. */
    @Test fun aFocusTakenWithNothingToHearDoesNotStopHerListening() {
        val first = starts()
        shadowOf(first).triggerOnReadyForSpeech(Bundle()); goOn()
        focus(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT)
        assertFalse(chat.conversation.isHeld)
        assertTrue(chat.listening.value)
    }

    /** Android tells a lowered app nothing unless it asked to be told: navigation asks only to be louder. */
    @Test fun sheAsksToBeToldWhenAnotherAppOnlyWantsToBeLouder() {
        starts()
        assertTrue(audio.lastAudioFocusRequest.audioFocusRequest.willPauseWhenDucked())
    }

    @Test fun aTickOfAnEndedConversationDoesNotKeepTheNewOneDeaf() {
        val (id, ear2) = asksBack()
        val pen = model.writes()
        chat.confirmQuestion(id)
        until("Iris works on the tick") { model.asked.size == 2 }
        chat.endConversation(); goOn()
        chat.startConversation { problems += it }
        val third = listensAgain(ear2)
        shadowOf(third).triggerOnReadyForSpeech(Bundle()); goOn()
        audio.setActivePlaybackConfigurationsFor(listOf(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build()), false)
        focus(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT)
        assertTrue(chat.conversation.isHeld)
        audio.setActivePlaybackConfigurationsFor(emptyList(), false)
        focus(AudioManager.AUDIOFOCUS_GAIN)
        listensAgain(third)
        pen.write("Ist gelöscht."); pen.done()
    }

    @Test fun sendNowWaitsWhileTheRecogniserStillWritesButNotForEver() {
        val first = starts()
        first.begins("Habe ich")
        model.says("Ja.")
        chat.sendNow(); goOn()
        for (more in listOf("Habe ich morgen", "Habe ich morgen Zeit")) {
            pass(2_000); shadowOf(first).triggerOnPartialResults(words(more)); goOn()
            assertTrue("still writing: $more", chat.lines.isEmpty())
        }
        repeat(4) { pass(1_000); shadowOf(first).triggerOnPartialResults(words("Habe ich morgen Zeit und so weiter")) }
        answered("Ja.")
        assertEquals("Habe ich morgen Zeit und so weiter", chat.lines.first().text)
    }

    @Test fun itsOwnButtonEndsIt() {
        val first = starts()
        chat.endConversation()
        goOn()
        assertFalse(chat.conversation.isOn)
        staysClosed(first)
    }

    @Test fun leavingTheChatEndsIt() {
        val first = starts()
        chat.pauseInteraction(covered = true)
        assertFalse(chat.conversation.isOn)
        staysClosed(first)
    }
}
