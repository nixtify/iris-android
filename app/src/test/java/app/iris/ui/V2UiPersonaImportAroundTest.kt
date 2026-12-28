package app.iris.ui

import android.app.Application
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.net.Uri
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.core.app.ActivityOptionsCompat
import androidx.core.content.getSystemService
import androidx.test.core.app.ApplicationProvider
import app.iris.persona.ImportedExamples
import app.iris.persona.ImportedExamples.juno
import app.iris.persona.ImportedExamples.keep
import app.iris.persona.PersonaChoice
import app.iris.persona.PersonaSetting
import app.iris.persona.PersonaSetting.Position
import app.iris.persona.Personas
import app.iris.ui.persona.PersonaAction
import app.iris.ui.persona.PersonaImport
import app.iris.ui.persona.PersonaImportAction
import app.iris.ui.persona.PersonaImportViewModel
import app.iris.ui.persona.PersonaScreen
import app.iris.ui.persona.PersonaUiState
import app.iris.ui.persona.PersonaViewModel
import com.anisync.android.R
import com.anisync.android.data.AppSettings
import com.anisync.android.presentation.util.LocalAppSettings
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

/** What can go wrong around an import: the phone, the app behind a file, and what was on the screen before. The characters are invented. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "de-rDE-w393dp-h1400dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V2UiPersonaImportAroundTest {
    @get:Rule val compose = createComposeRule()
    private val context get() = ApplicationProvider.getApplicationContext<Application>()
    private val page by lazy { PersonaViewModel(context) { Personas.load(context, it) } }
    private val importer by lazy { PersonaImportViewModel(context) }
    private val restoration by lazy { StateRestorationTester(compose) }

    /** Stands for the app that lets the user choose a file. */
    private val chooser = object : ActivityResultRegistry() {
        var asked: Int? = null
        var there = true
        override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) {
            if (!there) throw ActivityNotFoundException()
            asked = requestCode
        }
    }

    @Before fun setUp() { Locale.setDefault(Locale.GERMAN); ImportedExamples.clear(context) }
    @After fun tearDown() = ImportedExamples.clear(context)

    private fun open() {
        val owner = object : ActivityResultRegistryOwner { override val activityResultRegistry = chooser }
        restoration.setContent {
            val settings = remember { AppSettings(context).apply { setBouncyAnimations(false) } }
            CompositionLocalProvider(LocalAppSettings provides settings, LocalActivityResultRegistryOwner provides owner) {
                app.iris.ui.motion.ProvideMotionLevel {
                    com.anisync.android.ui.theme.AppTheme(darkTheme = false, dynamicColor = false) {
                        Surface(color = MaterialTheme.colorScheme.background) { PersonaScreen({}, {}, {}, viewModel = page, importer = importer) }
                    }
                }
            }
        }
        until { page.state.value is PersonaUiState }
    }

    private fun until(there: () -> Boolean) { compose.waitUntil(20_000) { ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS); there() }; settle() }
    private fun settle() { compose.waitForIdle(); compose.mainClock.advanceTimeBy(1500); compose.waitForIdle() }
    private fun words(id: Int) = context.getString(id)
    private fun tap(text: String) { compose.onNodeWithText(text).performClick(); settle() }
    private fun shown() = page.state.value as PersonaUiState
    private fun picker() = compose.onNode(hasContentDescription(words(R.string.persona_switch))).run { performClick(); settle() }
    private fun importSheet() { picker(); compose.onNodeWithText(words(R.string.persona_import)).performScrollTo(); tap(words(R.string.persona_import)) }
    private fun previewed() = (importer.state.value as? PersonaImport.Preview)?.now?.name

    private fun behind(stream: InputStream): Uri = Uri.parse("content://files/character").also { shadowOf(context.contentResolver).registerInputStream(it, stream) }

    @Test @Config(qualifiers = "de-rDE-w393dp-h800dp-xhdpi") fun withManyCharactersTheListScrollsToTheImport() {
        repeat(8) { keep(context, juno("juno-$it")) }
        open(); importSheet()
        compose.onNodeWithText(words(R.string.persona_import_paste)).assertExists()
    }

    @Test fun undoDoesNotOutliveTheCharacterItWasFor() {
        keep(context, juno())
        Personas.load(context, "de").get("juno")!!.let { PersonaChoice.set(context, it, PersonaSetting(dials = mapOf("tempo" to Position(2, "Tempo")))) }
        open(); tap(words(R.string.persona_reset))
        compose.onNodeWithText(words(R.string.local_undo)).assertExists()
        context.getSystemService<ClipboardManager>()!!.setPrimaryClip(ClipData.newPlainText("", juno(steps = listOf("Ruhig", "Munter"))))
        importSheet(); tap(words(R.string.persona_import_paste)); until { previewed() == "Juno" }
        tap(words(R.string.persona_import_replace)); until { shown().persona.dials.single().steps.size == 2 }
        compose.onNodeWithText(words(R.string.local_undo)).assertDoesNotExist()
        // and should it be asked for all the same, a step that is gone is not put back
        page.onAction(PersonaAction.Restore(PersonaSetting(dials = mapOf("tempo" to Position(2, "Tempo"))))); settle()
        assertEquals(1, shown().step(shown().persona.dials.single()))
    }

    @Test fun whateverTheAppBehindAFileThrowsIsSaid() {
        open()
        importer.onAction(PersonaImportAction.Open(behind(object : InputStream() { override fun read(): Int = throw IllegalArgumentException("no such document") })))
        until { compose.onAllNodesWithText(words(R.string.persona_import_unreadable)).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun aSlowFileDoesNotTakeThePlaceOfWhatCameAfterIt() {
        open()
        val asked = CountDownLatch(1)
        val answer = CountDownLatch(1)
        val done = CountDownLatch(1)
        val slow = object : InputStream() {
            val text = ByteArrayInputStream(juno("nova", "Nova").encodeToByteArray())
            override fun read(): Int { asked.countDown(); answer.await(10, TimeUnit.SECONDS); return text.read() }
            override fun close() = done.countDown()
        }
        importer.onAction(PersonaImportAction.Open(behind(slow)))
        assertTrue(asked.await(10, TimeUnit.SECONDS))
        importer.onAction(PersonaImportAction.Paste(juno())); until { previewed() == "Juno" }
        answer.countDown(); assertTrue(done.await(10, TimeUnit.SECONDS))
        repeat(50) { Thread.sleep(20); ShadowLooper.idleMainLooper() }
        assertEquals("Juno", previewed())
    }

    @Test fun aChosenFileArrivesAlsoAfterTheScreenWasBuiltAnew() {
        open(); importSheet(); tap(words(R.string.persona_import_file))
        restoration.emulateSavedInstanceStateRestore(); settle()
        val file = behind(juno().byteInputStream())
        compose.runOnUiThread { chooser.dispatchResult(chooser.asked!!, file) }
        until { previewed() == "Juno" }
    }

    @Test fun withoutAnAppToChooseAFileThatIsSaid() {
        chooser.there = false
        open(); importSheet(); tap(words(R.string.persona_import_file))
        until { compose.onAllNodesWithText(words(R.string.persona_import_no_chooser)).fetchSemanticsNodes().isNotEmpty() }
    }
}
