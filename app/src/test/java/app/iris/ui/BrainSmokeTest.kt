package app.iris.ui

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.iris.assistant.Assistant
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class BrainSmokeTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    @Test fun brainAnswers() {
        val a = Assistant(context)
        val r = runBlocking { a.respond("Wie spät ist es") }
        println("SMOKE " + r.text + " | " + a.lastLogNote())
    }
}
