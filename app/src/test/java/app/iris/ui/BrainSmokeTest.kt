package app.iris.ui

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.iris.assistant.Assistant
import app.iris.capabilities.HiltTestApp
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = HiltTestApp::class)
class BrainSmokeTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    @Test fun brainAnswers() {
        val a = Assistant(context)
        val r = runBlocking { a.respond("Wie spät ist es") }
        println("SMOKE " + r.text + " | " + a.lastLogNote())
    }

    /** The network runs in the Rust core: a sentence only it can place shows its act in the log note. */
    @Test fun theCoresNetworkUnderstands() {
        val a = Assistant(context)
        runBlocking { a.respond("Taschenlampe an") }
        val note = a.lastLogNote()
        println("NET $note")
        org.junit.Assert.assertTrue(note, note.contains("top3: flashlight_on@"))
        org.junit.Assert.assertTrue(note, app.iris.brain.BrainRuntime.loaded)
    }
}
