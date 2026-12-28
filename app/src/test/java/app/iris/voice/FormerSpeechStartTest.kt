package app.iris.voice

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.anisync.android.IrisApplication
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.stypox.dicio.iris.memory.MemoryContext

/** Iris' own start on a phone that comes from a version with the built-in speech recogniser. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = IrisApplication::class)
class FormerSpeechStartTest {
    private val context = ApplicationProvider.getApplicationContext<IrisApplication>()

    @After fun tearDown() { MemoryContext.provider = { "" }; Thread.setDefaultUncaughtExceptionHandler(handler) }

    @Test fun theStartCleansUpAfterIt() {
        val model = File(context.filesDir, "models/whisper-turbo/turbo-encoder.int8.onnx").apply { parentFile!!.mkdirs(); writeText("x") }
        val other = File(context.filesDir, "models/other.bin").apply { writeText("x") }
        val prefs = context.getSharedPreferences("iris-speech", Context.MODE_PRIVATE)
        prefs.edit().putString("recognizer", "iris:internal").putString("recognizer_external", "").commit()

        context.onCreate()

        assertEquals(setOf("recognizer"), prefs.all.keys)
        val end = System.currentTimeMillis() + 10_000
        while (model.parentFile!!.exists() && System.currentTimeMillis() < end) Thread.sleep(20)
        assertFalse(model.parentFile!!.exists()); assertTrue(other.exists())
    }

    companion object {
        private var handler: Thread.UncaughtExceptionHandler? = null
        @BeforeClass @JvmStatic fun keepHandler() { handler = Thread.getDefaultUncaughtExceptionHandler() }
    }
}
