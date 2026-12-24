package app.iris.ui

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.core.content.getSystemService
import androidx.test.core.app.ApplicationProvider
import app.iris.agent.FakeModel
import app.iris.persona.ImportedExamples
import app.iris.persona.ImportedExamples.juno
import app.iris.persona.ImportedExamples.keep
import app.iris.persona.ImportedPersonas
import app.iris.persona.PersonaChoice
import app.iris.persona.PersonaSetting
import app.iris.persona.PersonaSetting.Position
import app.iris.persona.Personas
import app.iris.ui.persona.PersonaImport
import app.iris.ui.persona.PersonaImportAction
import app.iris.ui.persona.PersonaImportViewModel
import app.iris.ui.persona.PersonaScreen
import app.iris.ui.persona.PersonaUiState
import app.iris.ui.persona.PersonaViewModel
import com.anisync.android.R
import com.anisync.android.data.AppSettings
import com.anisync.android.presentation.util.LocalAppSettings
import java.io.File
import java.util.Locale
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
import org.robolectric.shadows.ShadowDialog
import org.robolectric.shadows.ShadowLooper

/** Bringing a character along, from its text to its first word, with the real core. The characters are invented. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "de-rDE-w393dp-h1000dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V2UiRenderTestPersonaImport {
    @get:Rule val compose = createComposeRule()
    private val context get() = ApplicationProvider.getApplicationContext<Application>()
    private val model by lazy { FakeModel(context) }
    private val page by lazy { PersonaViewModel(context) { Personas.load(context, it) } }
    private val importer by lazy { PersonaImportViewModel(context) }

    @Before fun setUp() { Locale.setDefault(Locale.GERMAN); model.connect(); ImportedExamples.clear(context) }
    @After fun tearDown() { model.disconnect(); ImportedExamples.clear(context) }

    private fun open(dark: Boolean = false) {
        compose.setContent {
            val settings = remember { AppSettings(context).apply { setBouncyAnimations(false) } }
            CompositionLocalProvider(LocalAppSettings provides settings) {
                app.iris.ui.motion.ProvideMotionLevel {
                    com.anisync.android.ui.theme.AppTheme(darkTheme = dark, dynamicColor = false) {
                        Surface(color = MaterialTheme.colorScheme.background) { PersonaScreen({}, {}, {}, viewModel = page, importer = importer) }
                    }
                }
            }
        }
        until { page.state.value is PersonaUiState }
    }

    private fun until(there: () -> Boolean) { compose.waitUntil(20_000) { ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS); there() }; settle() }
    private fun settle() { compose.waitForIdle(); compose.mainClock.advanceTimeBy(1500); compose.waitForIdle() }
    private fun words(id: Int, vararg args: Any) = context.getString(id, *args)
    private fun tap(text: String) { compose.onNodeWithText(text).performClick(); settle() }
    private fun shown() = page.state.value as PersonaUiState
    private fun imported() = shown().personas.all.filter { it.imported }.map { it.name }

    private fun picture(name: String) {
        settle()
        val picture = compose.onAllNodes(isRoot()).onFirst().captureToImage().asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, true)
        ShadowDialog.getLatestDialog()?.takeIf { it.isShowing }?.window?.decorView?.draw(Canvas(picture))
        val file = File(System.getProperty("iris.screenshotDir")!!, "$name.png").apply { parentFile!!.mkdirs() }
        file.outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** From the page through the sheets to the preview of [source], as with a finger. */
    private fun paste(source: String) {
        context.getSystemService<ClipboardManager>()!!.setPrimaryClip(ClipData.newPlainText("", source))
        choose(); tap(words(R.string.persona_import)); tap(words(R.string.persona_import_paste))
        until { importer.state.value != PersonaImport.None || compose.onAllNodes(hasText(words(R.string.persona_import_empty))).fetchSemanticsNodes().isNotEmpty() }
    }
    private fun choose() = compose.onNode(hasContentDescription(words(R.string.persona_switch))).run { performClick(); settle() }
    private fun preview(source: String) { importer.onAction(PersonaImportAction.Paste(source)); until { importer.state.value != PersonaImport.None } }
    private fun take(button: Int = R.string.persona_import_take) { tap(words(button)); until { importer.state.value == PersonaImport.None } }

    // region pictures

    private val changed get() = juno(german = "Du bist Juno und sprichst leiser.", steps = listOf("Ruhig", "Munter", "Hastig", "Atemlos")).replace("\"informal\"", "\"formal\"")
    private fun old() { keep(context, juno()); Personas.load(context, "de").get("juno")!!.let { PersonaChoice.set(context, it, PersonaSetting(dials = mapOf("tempo" to Position(2, "Tempo")))) } }

    @Test @Config(qualifiers = "de-rDE-w393dp-h2400dp-xhdpi") fun previewWhole() { open(); preview(juno()); picture("persona-import-light") }
    @Test @Config(qualifiers = "de-rDE-w393dp-h2400dp-xhdpi") fun previewInTheDark() { open(dark = true); preview(juno()); picture("persona-import-dark") }
    @Test @Config(qualifiers = "de-rDE-w320dp-h1400dp-xhdpi", fontScale = 1.6f) fun previewOnASmallScreen() { open(); preview(juno()); picture("persona-import-small") }
    @Test @Config(qualifiers = "de-rDE-w393dp-h2400dp-xhdpi") fun replacing() { old(); open(); preview(changed); picture("persona-replace-light") }
    @Test @Config(qualifiers = "de-rDE-w393dp-h2400dp-xhdpi") fun replacingInTheDark() { old(); open(dark = true); preview(changed); picture("persona-replace-dark") }
    @Test @Config(qualifiers = "de-rDE-w393dp-h1500dp-xhdpi") fun mistakes() { open(); preview(wrong); picture("persona-faults-light") }
    @Test @Config(qualifiers = "de-rDE-w320dp-h2400dp-xhdpi", fontScale = 1.6f) fun mistakesOnASmallScreenInTheDark() { open(dark = true); preview(wrong); picture("persona-faults-small-dark") }

    // endregion

    /** Several mistakes at once, and characters nobody sees. */
    private val wrong get() = juno(default = 7).replace("name = \"Juno\"", "nme = \"Juno\"").replace("\"Du sprichst Ruhig.\"", "\"Du sprichst\u200b Ruhig.\"")
        .replace("Munter, von Anfang bis Ende.", "Munter ".repeat(20)).replace("address = \"informal\"", "address = \"du\"")
        .replace("You are Juno,", "You are Juno,\\n\\n\\n\\n")

    @Test fun fromTheClipboardToTheFirstWord() {
        open(); paste(juno())
        compose.onNodeWithText("Dieser Text geht bei jeder Frage an deinen Server llm.example.org.", substring = true).assertExists()
        assertEquals("nothing is kept by looking", emptyList<Any>(), ImportedPersonas.all(context))
        tap(words(R.string.persona_import_cancel))
        assertEquals(emptyList<Any>(), ImportedPersonas.all(context))
        paste(juno()); take()
        until { imported() == listOf("Juno") }
        assertEquals("it does not speak by itself", shown().personas.standard, shown().persona)
        picture("persona-taken")
        tap(words(R.string.persona_import_use))
        assertEquals("Juno", shown().persona.name)
        compose.onNodeWithText(words(R.string.persona_is_imported)).assertExists()
        compose.onNode(hasContentDescription("Tempo")).performSemantics(2f)
        model.says("Gern.")
        assertEquals("Gern.", app.iris.assistant.Assistant(context).say("Wie geht es dir?").text)
        val read = model.asked.last().getJSONArray("messages").getJSONObject(0).getString("content")
        assertTrue(read, read.startsWith("Du bist Juno, eine muntere Assistentin.\nDu sprichst Flott."))
        choose(); picture("persona-choose-imported")
    }

    private fun androidx.compose.ui.test.SemanticsNodeInteraction.performSemantics(to: Float) { performSemanticsAction(SemanticsActions.SetProgress) { it(to) }; settle() }

    @Test fun aFileIsReadAndOneThatIsNoTextIsNot() {
        open()
        fun file(bytes: ByteArray) { val uri = Uri.parse("content://files/juno"); shadowOf(context.contentResolver).registerInputStream(uri, bytes.inputStream()); importer.onAction(PersonaImportAction.Open(uri)) }
        file(juno().encodeToByteArray()); until { importer.state.value is PersonaImport.Preview }
        tap(words(R.string.persona_import_cancel))
        file(byteArrayOf(0x50, 0x4b, 0xff.toByte(), 0xfe.toByte())); until { compose.onAllNodesWithText(words(R.string.persona_import_no_text)).fetchSemanticsNodes().isNotEmpty() }
        file(ByteArray(3 shl 20) { 'a'.code.toByte() }); until { importer.state.value is PersonaImport.Faulty }
        compose.onNodeWithText(words(R.string.persona_fault_too_big, 64)).assertExists()
    }

    @Test fun mistakesAreReadAsSentencesAndCopied() {
        open(); preview(wrong)
        val lines = listOf(
            "Die Datei: „name“ fehlt.", "Die Datei: „nme“ gehört hier nicht hin. Vielleicht ist es ein Tippfehler.",
            "Die Datei: „address“ muss \"informal\" (Du) oder \"formal\" (Sie) sein.",
            "Die Datei: „text.en“ hat zu viele leere Zeilen oder Leerzeichen hintereinander.",
            "Regler „tempo“: „default“ ist 7, erlaubt sind 0 bis 2.",
            "Regler „tempo“, Stufe 1: „text.de“ enthält ein Zeichen, das man nicht sieht (U+200B).",
            "Regler „tempo“, Stufe 2: „about.de“ hat 139 Zeichen, erlaubt sind höchstens 100.",
        )
        compose.onNodeWithText(words(R.string.persona_import_take)).assertDoesNotExist()
        tap(words(R.string.persona_faults_copy))
        until { context.getSystemService<ClipboardManager>()!!.primaryClip != null }
        assertEquals(lines.sorted().joinToString("\n"), context.getSystemService<ClipboardManager>()!!.primaryClip!!.getItemAt(0).text.lines().sorted().joinToString("\n"))
        assertEquals(emptyList<Any>(), ImportedPersonas.all(context))
    }

    @Test fun replacingSaysWhatGoesBackToItsDefault() {
        old(); open(); preview(changed)
        compose.onNodeWithText("Tempo geht auf Standard zurück, weil sich die Stufen geändert haben.").assertExists()
        take(R.string.persona_import_replace)
        until { shown().persona.dials.single().steps.size == 4 }
        assertEquals(1, shown().step(shown().persona.dials.single()))
        compose.onNodeWithText(words(R.string.persona_import_replaced, "Juno")).assertExists()
        compose.onNodeWithText(words(R.string.persona_import_use)).assertDoesNotExist()
    }

    @Test fun aSwipeAsksBeforeItDeletes() {
        old(); open(); choose()
        fun swipe() { compose.onAllNodesWithText("Juno").let { it[it.fetchSemanticsNodes().lastIndex] }.performTouchInput { swipeLeft(right, left - 600f) }; settle() }
        swipe()
        compose.onNodeWithText("Danach spricht wieder ${shown().personas.standard.name}.").assertExists()
        picture("persona-delete")
        tap(words(R.string.persona_import_cancel))
        assertEquals(listOf("Juno"), imported())
        swipe(); tap(words(R.string.persona_delete))
        until { imported().isEmpty() }
        assertEquals(shown().personas.standard, shown().persona)
        assertEquals(emptyList<Any>(), ImportedPersonas.all(context))
    }

    @Test fun oneThatNoLongerLoadsIsNamedWithItsReason() {
        old(); ImportedExamples.spoil(context, "juno"); open()
        compose.onNodeWithText(words(R.string.persona_broken_speaks, "Juno", shown().persona.name)).assertExists()
        picture("persona-broken")
        choose()
        compose.onNodeWithText(words(R.string.persona_broken)).assertIsNotEnabled()
        picture("persona-broken-choose")
        importer.onAction(PersonaImportAction.Explain(shown().broken!!)); settle()
        compose.onNodeWithText("„address“ muss \"informal\" (Du) oder \"formal\" (Sie) sein.").assertExists()
    }

    @Test fun withoutRoomOnlyReplacingGoesOn() {
        repeat(ImportedPersonas.MAX) { keep(context, juno("juno-$it")) }
        open(); preview(juno("last"))
        compose.onNodeWithText(words(R.string.persona_import_take)).assertDoesNotExist()
        compose.onNodeWithText(words(R.string.persona_import_full)).assertExists()
        picture("persona-import-full")
        importer.onAction(PersonaImportAction.Take); settle()
        assertEquals(ImportedPersonas.MAX, ImportedPersonas.all(context).size)
        importer.onAction(PersonaImportAction.Close); settle()
        preview(juno("juno-3", "Nova"))
        compose.onNodeWithText(words(R.string.persona_import_replace)).assertExists()
    }

    @Test fun anEmptyClipboardIsSaid() {
        open(); paste(" ")
        compose.onNodeWithText(words(R.string.persona_import_empty)).assertExists()
    }
}
