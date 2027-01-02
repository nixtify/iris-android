package app.iris.ui

import android.app.Application
import android.content.ComponentName
import android.content.IntentFilter
import android.os.Bundle
import android.speech.RecognitionService
import android.speech.SpeechRecognizer
import androidx.test.core.app.ApplicationProvider
import app.iris.agent.AgentSettings
import app.iris.agent.AgentText
import app.iris.agent.FakeModel
import app.iris.agent.host.FakeCalendar
import app.iris.agent.withoutTime
import app.iris.assistant.Assistant
import app.iris.assistant.VoiceOutput
import app.iris.capabilities.HiltTestApp
import app.iris.lists.ListFixtures
import app.iris.local.EntryKind
import app.iris.local.LocalEntry
import app.iris.local.LocalStore
import app.iris.voice.SpeechInput
import com.anisync.android.data.AppSettings
import com.anisync.android.presentation.home.HomeViewModel
import com.anisync.android.presentation.home.Line
import java.time.LocalDate
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowSpeechRecognizer

/** The answer is read aloud while the model writes it: only sentences that stand, one after the other, and what was heard stays in the chat. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = HiltTestApp::class, shadows = [FakeVoice::class])
class AgentSpeechTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val store = LocalStore(context)
    private val lists = ListFixtures(context)
    private val shelf = app.iris.notes.NoteFixtures(context)
    private val due = app.iris.agent.Due(context)
    private val model = FakeModel(context)
    private val output = VoiceOutput(context)
    private lateinit var chat: HomeViewModel
    private val voice: FakeVoice get() = FakeVoice.last!!
    private val line: Line get() = chat.lines.last()

    @Before fun setUp() {
        Locale.setDefault(Locale.GERMAN)
        EntryKind.entries.forEach { kind -> store.all(kind).forEach { store.delete(it.id) } }; shelf.clear()
        model.connect()
        chat = HomeViewModel(SpeechInput(context), Assistant(context), output, context, AppSettings(context))
        until("the engine is asked for") { FakeVoice.last != null }
        voice.loads()
    }
    @After fun tearDown() { chat.pauseInteraction(); model.disconnect() }

    private fun until(what: String, done: () -> Boolean) {
        val end = System.currentTimeMillis() + 20_000
        while (!done() && System.currentTimeMillis() < end) { ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS); Thread.sleep(2) }
        assertTrue("$what: heard=${voice.heard} next=${voice.next} lines=${chat.lines.map { "${it.said} ${it.text} working=${it.working}" }}", done())
    }
    private fun goOn() = repeat(10) { ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS); Thread.sleep(2) }
    private fun says(text: String) = until("says \"$text\"") { voice.now == text }
    private fun shows(text: String) = until("shows \"$text\"") { line.text == text }
    private fun answered(text: String) = until("answers \"$text\"") { line.text == text && !line.working }
    /** Everything that is still to be said is said. */
    private fun listenToTheEnd() { goOn(); while (voice.now != null) { voice.finishes(); goOn() } }

    /** The user taps the microphone and says [text]. */
    private fun hears(text: String): SpeechRecognizer {
        val service = ComponentName("org.example.stt", "org.example.stt.Service")
        shadowOf(context.packageManager).run { addServiceIfNotPresent(service); addIntentFilterForService(service, IntentFilter(RecognitionService.SERVICE_INTERFACE)) }
        chat.toggleListening { }
        until("listens") { ShadowSpeechRecognizer.getLatestSpeechRecognizer() != null }
        return ShadowSpeechRecognizer.getLatestSpeechRecognizer().also { it.understands(text) }
    }
    private fun SpeechRecognizer.understands(text: String) {
        shadowOf(this).triggerOnReadyForSpeech(Bundle()); goOn()
        shadowOf(this).triggerOnResults(Bundle().apply { putStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION, arrayListOf(text)) })
    }

    @Test fun theFirstSentenceIsHeardWhileTheAnswerIsWritten() {
        val pen = model.writes()
        chat.send("Was steht morgen an?")
        pen.write("Um 14:05 ist der Zahnarzt."); shows("Um 14:05 ist der Zahnarzt.")
        assertNull("it could still go on", voice.now)
        pen.write(" Am 22. "); goOn()
        says("Um vierzehn Uhr fünf ist der Zahnarzt.")
        assertTrue("the answer is not finished", line.working)
        pen.write("Dezember ist frei. Sonst nichts. Gar nichts. Wirklich"); until("the next one waits") { voice.next.isNotEmpty() }
        goOn()
        assertEquals("one ahead, the others can still be taken back", listOf("Am zweiundzwanzigsten Dezember ist frei."), voice.next)
        pen.write("."); pen.done()
        answered("Um 14:05 ist der Zahnarzt. Am 22. Dezember ist frei. Sonst nichts. Gar nichts. Wirklich.")
        listenToTheEnd()
        assertEquals(listOf("Um vierzehn Uhr fünf ist der Zahnarzt.", "Am zweiundzwanzigsten Dezember ist frei.", "Sonst nichts.", "Gar nichts.", "Wirklich."), voice.heard)
        assertTrue("nothing was replaced", line.said.isEmpty())
    }

    @Test fun anAnswerInOnePieceIsSaidInOnePiece() {
        chat.send("Setz Brot auf die Einkaufsliste")
        model.says("Steht drauf. Noch etwas?")
        listenToTheEndOf("Steht drauf. Noch etwas?")
        // the phone's own answers do not come in pieces at all
        model.disconnect()
        voice.heard.clear()
        chat.send("Setz Milch auf die Einkaufsliste")
        until("the phone answers") { !line.working && voice.heard.isNotEmpty() }
        listenToTheEnd()
        assertEquals(1, voice.heard.size)
    }
    private fun listenToTheEndOf(text: String) { answered(text); listenToTheEnd(); assertEquals(text, voice.heard.joinToString(" ")) }

    /** A sentence right before an action stands although nothing follows it, so there is no silence while the action runs. */
    @Test fun aSentenceBeforeASlowActionIsSaid() {
        val reading = CountDownLatch(1); val goOnReading = CountDownLatch(1)
        FakeCalendar({ reading.countDown(); goOnReading.await(20, TimeUnit.SECONDS) }, FakeCalendar.event("Zahnarzt", LocalDate.now().plusDays(1), 15, 16)).install(context)
        val first = model.writes(); val second = model.writes()
        chat.send("Was habe ich morgen vor?")
        first.write("Ich sehe **nach**."); shows("Ich sehe nach."); goOn()
        assertNull("it could still go on", voice.now)
        first.calls("calendar_show", JSONObject().put("date", "${LocalDate.now().plusDays(1)}"))
        until("reads the calendar") { reading.count == 0L }
        says("Ich sehe nach.")
        assertEquals(listOf("Ich sehe nach."), line.said)
        goOnReading.countDown()
        second.write("Um 15 Uhr"); shows("Um 15 Uhr")
        second.write(" der Zahnarzt. Mehr nicht."); second.done()
        answered("Um 15 Uhr der Zahnarzt. Mehr nicht.")
        assertEquals("it goes on being said", "Ich sehe nach.", voice.now)
        listenToTheEnd()
        assertEquals(listOf("Ich sehe nach.", "Um fünfzehn Uhr der Zahnarzt.", "Mehr nicht."), voice.heard)
        assertEquals(listOf("Ich sehe nach."), line.said)
        assertTrue(line.card != null)
        // the model gets its answer, not what was said on the way
        model.says("Paris."); chat.send("Was ist die Hauptstadt von Frankreich?"); answered("Paris.")
        assertTrue(model.messages().contains("der Zahnarzt. Mehr nicht."))
    }

    /** All of it stands in the chat, but the voice does not hold the answer up: of what waits, only the next sentence is still said. */
    @Test fun theAnswerTakesThePlaceOfWhatStillWaits() {
        FakeCalendar({}, FakeCalendar.event("Zahnarzt", LocalDate.now().plusDays(1), 15, 16)).install(context)
        val first = model.writes(); val second = model.writes()
        chat.send("Was habe ich morgen vor?")
        first.write("Eins ist wahr. Zwei ist wahr. Drei ist wahr. Vier"); until("two are with the voice") { voice.next.size == 1 }
        first.calls("calendar_show", JSONObject().put("date", "${LocalDate.now().plusDays(1)}"))
        second.write("Der Zahnarzt."); second.done()
        answered("Der Zahnarzt.")
        assertEquals(listOf("Eins ist wahr. Zwei ist wahr. Drei ist wahr. Vier"), line.said)
        listenToTheEnd()
        assertEquals(listOf("Eins ist wahr.", "Zwei ist wahr.", "Der Zahnarzt."), voice.heard)
    }

    /** After an action the model may begin again with what it said: nobody has to hear that twice. */
    @Test fun aRepeatedBeginningIsSaidOnce() {
        FakeCalendar({}, FakeCalendar.event("Zahnarzt", LocalDate.now().plusDays(1), 15, 16)).install(context)
        val first = model.writes(); val second = model.writes()
        chat.send("Was habe ich morgen vor?")
        first.write("Ich sehe nach."); shows("Ich sehe nach.")
        first.calls("calendar_show", JSONObject().put("date", "${LocalDate.now().plusDays(1)}"))
        says("Ich sehe nach.")
        for (piece in listOf("Ich", " sehe", " nach", ".", " Um 15 Uhr der Zahnarzt.")) { second.write(piece); goOn() }
        second.done()
        answered("Ich sehe nach. Um 15 Uhr der Zahnarzt.")
        listenToTheEnd()
        assertEquals(listOf("Ich sehe nach.", "Um fünfzehn Uhr der Zahnarzt."), voice.heard)
    }

    /** "D" is no beginning of "Dein KI-Server ...". */
    @Test fun aFailureIsSaidInOnePieceWhateverCameBefore() {
        for (begun in listOf("D", "Dein")) {
            voice.heard.clear()
            val pen = model.writes()
            chat.send("Wer hat die Glühbirne erfunden und warum?")
            pen.write(begun); shows(begun)
            pen.breaks()
            answered("Dein KI-Server ist gerade nicht erreichbar.")
            listenToTheEnd()
            assertEquals(listOf("Dein KI-Server ist gerade nicht erreichbar."), voice.heard)
        }
    }

    @Test fun stoppingFallsSilentAndLeavesWhatWasHeard() {
        val pen = model.writes()
        chat.send("Erzähl mir eine lange Geschichte über Vulkane")
        pen.write("Es war einmal. Ein Vulkan. Er spuckte. Und"); says("Es war einmal.")
        chat.pauseInteraction()
        assertNull(voice.now)
        goOn()
        assertEquals(listOf("Es war einmal."), voice.heard)
        assertEquals("the second was waiting at the engine and never heard", listOf("Es war einmal."), line.said)
        assertEquals("", line.text); assertFalse(line.working)
        model.says("Paris."); chat.send("Was ist die Hauptstadt von Frankreich?"); answered("Paris.")
        assertFalse("the model does not hear of it", model.messages().contains("Es war einmal"))
    }

    @Test fun aNewQuestionEndsTheOldReading() {
        val old = model.writes(); val new = model.writes()
        chat.send("Erzähl mir eine lange Geschichte über Vulkane")
        old.write("Es war einmal. Ein"); says("Es war einmal.")
        chat.pauseInteraction(); chat.send("Was ist die Hauptstadt von Frankreich?")
        assertNull(voice.now)
        old.write(" Vulkan. Er spuckte. Und")
        new.write("Paris. Das"); says("Paris.")
        new.write(" ist alles."); new.done(); answered("Paris. Das ist alles.")
        listenToTheEnd()
        assertEquals(listOf("Es war einmal.", "Paris.", "Das ist alles."), voice.heard)
        assertEquals(listOf("Es war einmal."), chat.lines[1].said)
    }

    @Test fun aFailureFollowsTheSentenceBeingSaid() {
        val pen = model.writes()
        chat.send("Wer hat die Glühbirne erfunden und warum?")
        pen.write("Das war Edison. Oder"); says("Das war Edison.")
        pen.breaks()
        answered("Dein KI-Server ist gerade nicht erreichbar.")
        assertEquals(listOf("Das war Edison."), line.said)
        assertEquals("Das war Edison.", voice.now)
        listenToTheEnd()
        assertEquals(listOf("Das war Edison.", "Dein KI-Server ist gerade nicht erreichbar."), voice.heard)
        // the same words again: what was heard still stands
        model.says("Edison."); chat.sendAgain(line); answered("Edison.")
        assertEquals(listOf("Das war Edison."), chat.lines[1].said)
        assertEquals(3, chat.lines.size)
    }

    @Test fun thePhonesAnswerFollowsBelowWhatWasHeard() {
        model.connect(AgentSettings.Mode.ONLY_AI)
        val pen = model.writes()
        chat.send("Setz Brot auf die Einkaufsliste")
        pen.write("Ich setze es drauf. Dann"); says("Ich setze es drauf.")
        pen.breaks()
        until("the phone answers") { !line.working }
        assertEquals(listOf("Brot"), lists.titles())
        assertEquals("heard, why the phone answers, its answer", listOf(listOf("Ich setze es drauf."), emptyList(), emptyList()), chat.lines.drop(1).map { it.said })
        assertTrue(chat.lines[2].notice)
        listenToTheEnd()
        assertEquals("Ich setze es drauf.", voice.heard.first())
        assertTrue(voice.heard.toString(), voice.heard.last().endsWith(line.text))
    }

    /** Who types looks at the screen, where the panel asks. */
    @Test fun whoTypesHearsNoQuestion() {
        due.add("Zahlencode Fahrradschloss")
        val pen = model.writes()
        chat.send("Lösch die Erinnerung mit dem Fahrradschloss")
        pen.write("Die alte Notiz also. Ich frage"); says("Die alte Notiz also.")
        pen.calls("reminder_delete", due.named("Zahlencode Fahrradschloss"))
        until("asks") { !line.working }
        assertEquals(listOf("Die alte Notiz also. Ich frage") to "", line.said to line.text)
        assertEquals("Die alte Notiz also.", voice.now)
        listenToTheEnd()
        assertEquals(listOf("Die alte Notiz also.", "Ich frage"), voice.heard)
        assertEquals("reminder.delete", chat.preview.value?.question?.action)
    }

    /** Cut off in the middle, the question still stands in the panel, so it can be answered. */
    @Test fun aQuestionThatWasCutOffStandsInThePanel() {
        due.add("Zahlencode Fahrradschloss")
        model.calls("reminder_delete" to due.named("Zahlencode Fahrradschloss"))
        hears("Lösch die Erinnerung mit dem Fahrradschloss")
        until("asks") { voice.now?.startsWith("Soll ich") == true }
        chat.pauseInteraction(); goOn()
        assertNull(voice.now)
        assertEquals("reminder.delete", chat.preview.value?.question?.action)
        model.decides("yes", "reminder.delete"); model.says("Ist gelöscht.")
        chat.send("Ja, Erinnerung löschen"); answered("Ist gelöscht.")
        assertTrue(due.texts().isEmpty())
    }

    /** Iris asks something back: the microphone opens by itself, but not while she still speaks. */
    @Test fun theMicrophoneWaitsForTheLastSentence() {
        due.add("Zahlencode Fahrradschloss")
        val pen = model.writes()
        val first = hears("Lösch die Erinnerung mit dem Fahrradschloss")
        pen.write("Die alte Notiz also. Ich frage"); says("Die alte Notiz also.")
        pen.calls("reminder_delete", due.named("Zahlencode Fahrradschloss"))
        until("asks") { chat.lines.none { it.working } }
        goOn(); assertTrue("she still speaks", first === ShadowSpeechRecognizer.getLatestSpeechRecognizer())
        voice.finishes(); goOn(); assertEquals("Ich frage", voice.now)
        voice.finishes(); goOn(); assertEquals("Soll ich die Erinnerung Zahlencode Fahrradschloss löschen?", voice.now?.withoutTime())
        assertTrue(first === ShadowSpeechRecognizer.getLatestSpeechRecognizer())
        voice.finishes()
        until("listens again") { first !== ShadowSpeechRecognizer.getLatestSpeechRecognizer() }
        // a tap while she speaks cuts her off at once
        val second = ShadowSpeechRecognizer.getLatestSpeechRecognizer()
        val more = model.writes()
        second.understands("Erzähl mir lieber eine lange Geschichte über Vulkane")
        more.write("Es war einmal. Ein"); says("Es war einmal.")
        chat.toggleListening { }
        assertNull(voice.now)
        until("listens at once") { second !== ShadowSpeechRecognizer.getLatestSpeechRecognizer() }
        assertEquals("she goes on writing, only the voice is quiet", "Es war einmal. Ein" to true, line.text to line.working)
    }

    @Test fun withoutAnEngineTheTextGoesOnAlone() {
        val silent = HomeViewModel(SpeechInput(context), Assistant(context), VoiceOutput(context), context, AppSettings(context))
        goOn(); voice.loads(works = false)
        chat = silent
        val pen = model.writes()
        chat.send("Was steht morgen an?")
        goOn(); voice.loads(works = false)
        pen.write("Der Zahnarzt. Sonst"); shows("Der Zahnarzt. Sonst")
        pen.write(" nichts."); pen.done(); answered("Der Zahnarzt. Sonst nichts.")
        assertTrue(voice.heard.isEmpty() && line.said.isEmpty())
    }

    @Test fun theOtherWindowTakesTheVoiceAndTheTextGoesOn() {
        val pen = model.writes()
        chat.send("Erzähl mir eine lange Geschichte über Vulkane")
        pen.write("Es war einmal. Ein"); says("Es war einmal.")
        output.stop(); goOn()
        pen.write(" Vulkan. Ende."); pen.done(); answered("Es war einmal. Ein Vulkan. Ende.")
        assertNull(voice.now)
        assertEquals(listOf("Es war einmal."), voice.heard)
    }

    /** Straight from the text to the voice, without the core and without waiting for the screen. */
    @Test fun aSentenceIsGivenToTheVoiceAtOnceAndNeverTwice() {
        val written = AgentText(); val scope = MainScope()
        val reading = output.follow(written)
        scope.launch { reading.run() }
        written.write(1, "Morgen ist Mathe. Da")
        ShadowLooper.idleMainLooper()
        assertEquals("no time has passed", "Morgen ist Mathe.", voice.now)
        written.write(1, "Morgen ist Mathe. Danach Bio. Und"); written.write(1, "Morgen ist Mathe. Danach Bio. Und Kunst.")
        listenToTheEnd()
        assertEquals(listOf("Morgen ist Mathe.", "Danach Bio."), voice.heard)
        // that breaks off: what was heard of it stays, and the next text says it again without being heard twice
        written.drop(); ShadowLooper.idleMainLooper()
        assertEquals(listOf("Morgen ist Mathe. Danach Bio."), reading.shown.value.said.map { it.text })
        written.write(2, "Morgen ist Mathe. Danach Bio. Dann Sport. Und"); listenToTheEnd()
        assertEquals(listOf("Morgen ist Mathe.", "Danach Bio.", "Dann Sport."), voice.heard)
        // the same words at another place are another sentence
        voice.heard.clear()
        written.write(3, "Achtung: Morgen ist Mathe. Danach Sport. Und")
        ShadowLooper.idleMainLooper()
        listenToTheEnd()
        assertEquals(listOf("Achtung:", "Morgen ist Mathe.", "Danach Sport."), voice.heard)
        scope.cancel()
    }

    /** Where the answer is there before the sentence got to the voice, the answer is what counts. Two that got there are both said. */
    @Test fun aSentenceBeforeAnActionThatIsDoneAtOnceIsNotSaid() {
        for (instantly in listOf(true, false)) {
            voice.heard.clear()
            val written = AgentText(); val scope = MainScope(); val reading = output.follow(written)
            scope.launch { reading.run() }
            ShadowLooper.idleMainLooper()
            written.stands(1, "Ich sehe nach."); written.stands(3, "Der Kalender ist da.")
            if (!instantly) ShadowLooper.idleMainLooper()
            assertEquals("in quick succession they share a bubble", listOf("Ich sehe nach. Der Kalender ist da."), reading.end("Um drei. Mehr nicht.", "Um drei. Mehr nicht.", null).map { it.text })
            listenToTheEnd()
            assertEquals((if (instantly) emptyList() else listOf("Ich sehe nach.", "Der Kalender ist da.")) + listOf("Um drei.", "Mehr nicht."), voice.heard)
            scope.cancel()
        }
    }

    /** Iris asks something in passing: whoever talks with her can answer at once. Whoever types is not listened to. */
    @Test fun aQuestionAtTheEndOpensTheMicrophone() {
        model.says("Paris. Willst du mehr wissen?")
        val ear = hears("Was ist die Hauptstadt von Frankreich?")
        until("answers") { chat.lines.size == 2 && !line.working }
        assertTrue("not while she speaks", ear === ShadowSpeechRecognizer.getLatestSpeechRecognizer())
        listenToTheEnd()
        until("listens") { ear !== ShadowSpeechRecognizer.getLatestSpeechRecognizer() }
        val second = ShadowSpeechRecognizer.getLatestSpeechRecognizer()
        model.says("Gern."); second.understands("Nein, danke"); until("answers") { chat.lines.size == 4 && !line.working }; listenToTheEnd()
        assertTrue("she asked nothing", second === ShadowSpeechRecognizer.getLatestSpeechRecognizer())
        model.says("Paris. Noch etwas?"); chat.send("Und noch einmal?"); answered("Paris. Noch etwas?"); listenToTheEnd()
        assertTrue(second === ShadowSpeechRecognizer.getLatestSpeechRecognizer())
    }

    /** The microphone and the next line wait for the end of the turn. */
    @Test fun aTurnWithNothingToSayEnds() {
        val scope = MainScope()
        for (begun in listOf(false, true)) {
            val written = AgentText(); val reading = output.follow(written)
            val turn = scope.launch { reading.run() }
            ShadowLooper.idleMainLooper()
            if (begun) { written.write(1, "Gut."); written.drop(); ShadowLooper.idleMainLooper() }
            assertEquals(emptyList<String>(), reading.end("", "", null).map { it.text })
            ShadowLooper.idleMainLooper()
            assertTrue("begun=$begun", turn.isCompleted)
            assertNull(voice.now)
        }
        scope.cancel()
    }
}
