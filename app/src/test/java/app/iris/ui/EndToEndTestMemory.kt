package app.iris.ui

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.iris.assistant.Assistant
import app.iris.capabilities.HiltTestApp
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.stypox.dicio.iris.memory.MemoryDoc
import org.stypox.dicio.iris.memory.MemoryStore

/** "Merk dir …" without a model: the sentence, the real Brain, the memory on the phone. A fact is kept beside the others or Iris says that it is not. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = HiltTestApp::class)
class EndToEndTestMemory {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val before = Locale.getDefault()
    private lateinit var assistant: Assistant

    @Before fun begin() {
        Locale.setDefault(Locale.GERMAN)
        app.iris.core.CoreBridge.reset()
        MemoryStore.clear(context); MemoryStore.setUseMemory(context, true)
        assistant = Assistant(context)
    }

    @After fun end() { MemoryStore.clear(context); Locale.setDefault(before) }

    private fun kept() = MemoryDoc.bullets(MemoryStore.read(context))

    @Test fun aFactIsKeptBesideTheOthers() {
        MemoryStore.add(context, "hund: Bello")
        val answer = assistant.say("Merk dir, dass ich gerne Tee trinke")
        assertTrue(answer.text, answer.ok)
        assertEquals("hund: Bello", kept().first())
        assertTrue("${kept()}", kept().size == 2 && kept().last().startsWith("fact_1: ") && "Tee" in kept().last())
    }

    @Test fun aNameInFrontReplacesNothing() {
        MemoryStore.add(context, "hund: Bello")
        val answer = assistant.say("Merk dir hund: Rex")
        assertTrue(answer.text, answer.ok)
        assertEquals(listOf("hund: Bello", "fact_1: hund: Rex"), kept())
    }

    @Test fun aFullMemoryDropsNothingAndSaysSo() {
        val full = List(MemoryDoc.MAX_BULLETS) { "fact_${it + 1}: Fakt $it" }
        MemoryStore.write(context, MemoryDoc.render(full))
        val answer = assistant.say("Merk dir, dass ich gerne Tee trinke")
        assertFalse(answer.text, answer.ok)
        assertTrue(answer.text, "Gedächtnis ist voll" in answer.text)
        assertEquals(full, kept())
    }

    @Test fun aFactThatIsTooLongIsNotCut() {
        val answer = assistant.say("Merk dir, dass ich gerne Tee trinke und " + "sehr ".repeat(30) + "oft Kuchen esse")
        assertFalse(answer.text, answer.ok)
        assertTrue(answer.text, "140 Zeichen" in answer.text)
        assertEquals(emptyList<String>(), kept())
    }
}
