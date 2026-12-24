package app.iris.voice

import android.app.Application
import android.content.ComponentName
import android.content.IntentFilter
import android.speech.RecognitionService
import androidx.test.core.app.ApplicationProvider
import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** What the removed built-in speech recogniser left on phones that had it: its models, and the choice made before it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class FormerSpeechTest {
    @get:Rule val folder = TemporaryFolder()
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val prefs = context.getSharedPreferences("iris-speech", 0)
    private val service = ComponentName("org.example.stt", "org.example.stt.Service")

    @Before fun setUp() { prefs.edit().clear().commit() }

    private fun write(vararg paths: String) = paths.forEach { File(folder.root, it).apply { parentFile!!.mkdirs(); writeText("x") } }
    private fun left() = folder.root.walk().filter { it.isFile }.map { it.relativeTo(folder.root).path }.toSortedSet()

    @Test fun everyModelGoesAndItsFolderToo() {
        write(
            "models/parakeet-ultra/encoder.int8.onnx", "models/parakeet-ultra/decoder.int8.onnx", "models/parakeet-ultra/joiner.int8.onnx", "models/parakeet-ultra/tokens.txt",
            "models/parakeet-tdt-110m-en/encoder.int8.ort", "models/parakeet-tdt-110m-en/decoder.int8.onnx", "models/parakeet-tdt-110m-en/joiner.int8.ort", "models/parakeet-tdt-110m-en/tokens.txt",
            "models/parakeet-ja/model.int8.onnx", "models/parakeet-ja/tokens.txt",
            "models/canary-180m-flash/encoder.int8.onnx", "models/canary-180m-flash/decoder.int8.onnx", "models/canary-180m-flash/tokens.txt",
            "models/nemotron-3-5-streaming-1120ms/encoder.int8.onnx", "models/nemotron-3-5-streaming-1120ms/decoder.int8.ort", "models/nemotron-3-5-streaming-1120ms/joiner.int8.onnx", "models/nemotron-3-5-streaming-1120ms/tokens.txt",
            "models/whisper-turbo/turbo-encoder.int8.onnx", "models/whisper-turbo/turbo-decoder.int8.onnx", "models/whisper-turbo/turbo-tokens.txt", "models/whisper-turbo/.install.json",
            "models/granite-speech-5-470m/model_int8.onnx", "models/granite-speech-5-470m/tokenizer.json",
            "models/qwen3-asr-0-6b/conv_frontend.ort", "models/qwen3-asr-0-6b/encoder.int8.onnx", "models/qwen3-asr-0-6b/decoder.int8.ort",
            "models/qwen3-asr-0-6b/vocab.json", "models/qwen3-asr-0-6b/merges.txt", "models/qwen3-asr-0-6b/tokenizer_config.json",
        )
        FormerSpeechModels.remove(folder.root)
        assertEquals(emptySet<String>(), left())
        assertFalse(File(folder.root, "models").exists())
    }

    @Test fun whatIsNotFromTheRecogniserStays() {
        val others = listOf(
            "iris-memory.md", "brain/brain.onnx", "encoder.int8.onnx", "other/whisper-turbo/turbo-tokens.txt",
            "models/tokens.txt", "models/my-model/encoder.int8.onnx", "models/whisper-turbo-2/turbo-tokens.txt",
            "models/whisper-turbo/notes.txt", "models/whisper-turbo/encoder.int8.onnx", "models/whisper-turbo/sub/turbo-tokens.txt", "models/parakeet-ja.partial/mine.part",
        )
        write(*others.toTypedArray(), "models/whisper-turbo/turbo-encoder.int8.onnx", "models/parakeet-ja.partial/tokens.txt", "models/canary-180m-flash/tokens.txt")
        repeat(2) { FormerSpeechModels.remove(folder.root); assertEquals(others.toSortedSet(), left()) }
        assertFalse(File(folder.root, "models/canary-180m-flash").exists())
    }

    @Test fun nothingBehindALinkIsTouched() {
        val others = listOf("elsewhere/tokens.txt", "elsewhere/model.int8.onnx", "elsewhere/parakeet-ja/tokens.txt")
        write(*others.toTypedArray(), "models/canary-180m-flash/tokens.txt")
        fun link(at: String) = Files.createSymbolicLink(File(folder.root, at).toPath(), File(folder.root, "elsewhere").toPath())
        link("models/parakeet-ja")
        FormerSpeechModels.remove(folder.root)
        assertFalse(File(folder.root, "models/canary-180m-flash").exists())
        assertTrue(others.all { File(folder.root, it).exists() })
        // the link itself is still there; deleteRecursively would go through it
        assertTrue(File(folder.root, "models/parakeet-ja").delete() && File(folder.root, "models").delete())
        link("models")
        FormerSpeechModels.remove(folder.root)
        assertTrue(others.all { File(folder.root, it).exists() })
    }

    /** The app ended while it deleted: some files are gone already. The same start also finds a download that never finished. */
    @Test fun theNextStartGoesOnWhereTheLastOneEnded() {
        write("models/whisper-turbo/turbo-tokens.txt", "models/whisper-turbo/.install.json", "models/qwen3-asr-0-6b.partial/vocab.json", "models/qwen3-asr-0-6b.partial/decoder.int8.ort.part")
        File(folder.root, "models/parakeet-ultra").mkdirs()
        FormerSpeechModels.remove(folder.root)
        assertFalse(File(folder.root, "models").exists())
        FormerSpeechModels.remove(folder.root)
        assertFalse("nothing is made on a phone that never had one", File(folder.root, "models").exists())
    }

    private fun installed() {
        val packages = shadowOf(context.packageManager)
        packages.addServiceIfNotPresent(service); packages.addIntentFilterForService(service, IntentFilter(RecognitionService.SERVICE_INTERFACE))
    }
    private fun stored(recognizer: String?, before: String?) = prefs.edit().putString("recognizer", recognizer).putString("recognizer_external", before).commit()

    @Test fun theServiceChosenBeforeComesBack() {
        installed(); stored("iris:internal", service.flattenToString())
        SpeechChoice.leaveBuiltIn(context)
        assertEquals(service.flattenToString(), SpeechChoice.recognizer(context))
        assertEquals("the rest is gone", setOf("recognizer"), prefs.all.keys)
        SpeechChoice.setRecognizer(context, null); SpeechChoice.leaveBuiltIn(context)
        assertNull("a later choice stays", SpeechChoice.recognizer(context))
    }

    @Test fun withoutThatServiceItIsThePhonesDefault() {
        for (before in listOf(service.flattenToString(), "", null)) {
            stored("iris:internal", before); SpeechChoice.leaveBuiltIn(context)
            assertNull(SpeechChoice.recognizer(context)); assertEquals("", prefs.getString("recognizer", null))
        }
    }

    @Test fun whoHadLeftItAlreadyKeepsTheirChoice() {
        installed(); stored("org.example.other/.Service", service.flattenToString())
        SpeechChoice.leaveBuiltIn(context)
        assertEquals("org.example.other/.Service", SpeechChoice.recognizer(context))
        prefs.edit().clear().commit(); SpeechChoice.leaveBuiltIn(context)
        assertEquals("a new phone gets no entry", emptySet<String>(), prefs.all.keys)
    }
}
