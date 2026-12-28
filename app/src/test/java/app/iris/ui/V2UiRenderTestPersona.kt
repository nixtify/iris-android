package app.iris.ui

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.test.core.app.ApplicationProvider
import app.iris.agent.FakeModel
import app.iris.persona.ExamplePersonas
import app.iris.persona.PersonaChoice
import app.iris.persona.PersonaSetting
import app.iris.persona.PersonaSetting.Position
import app.iris.persona.Personas
import app.iris.ui.persona.PersonaAction
import app.iris.ui.persona.PersonaImportViewModel
import app.iris.ui.persona.PersonaScreen
import app.iris.ui.persona.PersonaTextScreen
import app.iris.ui.persona.PersonaViewModel
import com.anisync.android.R
import com.anisync.android.data.AppSettings
import com.anisync.android.presentation.util.LocalAppSettings
import java.io.File
import java.util.Locale
import java.util.concurrent.TimeUnit
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog
import org.robolectric.shadows.ShadowLooper
import org.stypox.dicio.iris.provider.IrisCloudPreferences

/** The personality page as a person sees and uses it: the core's own characters in the pictures, invented ones for what those do not have. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "de-rDE-w393dp-h1510dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V2UiRenderTestPersona {
    @get:Rule val compose = createComposeRule()
    private val context get() = ApplicationProvider.getApplicationContext<Application>()
    private val model by lazy { FakeModel(context) }
    private var text by mutableStateOf(false)
    private var opened = ""

    @Before fun setUp() { Locale.setDefault(Locale.GERMAN); model.connect() }
    @After fun tearDown() { model.disconnect(); Locale.setDefault(Locale.GERMAN); context.getSharedPreferences("iris-persona", Context.MODE_PRIVATE).edit().clear().commit() }

    private fun shipped() = Personas.load(context, Locale.getDefault().language)

    private fun open(personas: Personas = shipped(), dark: Boolean = false) {
        val page = PersonaViewModel(context) { personas }
        compose.setContent {
            val settings = remember { AppSettings(context).apply { setBouncyAnimations(false) } }
            CompositionLocalProvider(LocalAppSettings provides settings) {
                app.iris.ui.motion.ProvideMotionLevel {
                    com.anisync.android.ui.theme.AppTheme(darkTheme = dark, dynamicColor = false) {
                        Surface(color = MaterialTheme.colorScheme.background) {
                            if (text) PersonaTextScreen({}, viewModel = page) else PersonaScreen({}, { opened = "ai" }, { opened = "text" }, viewModel = page, importer = PersonaImportViewModel(context))
                        }
                    }
                }
            }
        }
        compose.waitUntil(20_000) { ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS); page.state.value is app.iris.ui.persona.PersonaUiState }
        settle()
    }

    private fun settle() { compose.waitForIdle(); compose.mainClock.advanceTimeBy(1500); compose.waitForIdle() }
    private fun picture(name: String) { settle(); shoot(name) }

    /** The page and, if one is open, the sheet above it. A sheet is a window of its own, which a capture of the page does not hold. */
    private fun shoot(name: String) {
        val page = compose.onAllNodes(isRoot()).onFirst().captureToImage().asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, true)
        ShadowDialog.getLatestDialog()?.takeIf { it.isShowing }?.window?.decorView?.draw(Canvas(page))
        val file = File(System.getProperty("iris.screenshotDir")!!, "$name.png").apply { parentFile!!.mkdirs() }
        file.outputStream().use { page.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun words(id: Int, vararg args: Any) = context.getString(id, *args)
    private fun dial(name: String) = compose.onNode(hasContentDescription(name) and SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress))
    private fun assertAt(name: String, state: String) { settle(); dial(name).assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, state)) }
    private fun kept(id: String) = PersonaChoice.setting(context, id).dials.mapValues { it.value.step }

    // region pictures

    private fun turnSome() = shipped().standard.let { iris -> PersonaChoice.set(context, iris, PersonaSetting(dials = iris.dials.drop(1).associate { it.id to Position(if (it.default == 0) 1 else it.steps.lastIndex, it.label) })) }

    @Test fun page() { turnSome(); open(); picture("persona-light") }
    @Test fun pageInTheDark() { turnSome(); open(dark = true); picture("persona-dark") }
    @Test @Config(qualifiers = "en-rUS-w393dp-h1510dp-xhdpi")
    fun pageInEnglish() { Locale.setDefault(Locale.ENGLISH); turnSome(); open(); picture("persona-en") }
    @Test @Config(qualifiers = "de-rDE-w320dp-h2640dp-xhdpi", fontScale = 1.6f)
    fun pageOnASmallScreen() { turnSome(); open(); picture("persona-small-light") }
    @Test @Config(qualifiers = "de-rDE-w320dp-h2640dp-xhdpi", fontScale = 1.6f)
    fun pageOnASmallScreenInTheDark() { turnSome(); open(dark = true); picture("persona-small-dark") }
    @Test @Config(qualifiers = "de-rDE-w320dp-h2040dp-xhdpi", fontScale = 1.6f)
    fun everyTextAsLongAsItMayBeOnASmallScreen() { open(ExamplePersonas.of(ExamplePersonas.limits)); picture("persona-limits-small") }
    @Test @Config(qualifiers = "de-rDE-w393dp-h1000dp-xhdpi")
    fun choosing() { open(); compose.onNodeWithText(shipped().standard.name).performClick(); picture("persona-choose") }
    @Test @Config(qualifiers = "de-rDE-w393dp-h1700dp-xhdpi")
    fun theText() { text = true; turnSome(); open(); picture("persona-text-light") }
    @Test @Config(qualifiers = "de-rDE-w320dp-h3600dp-xhdpi", fontScale = 1.6f)
    fun theTextOnASmallScreenInTheDark() { text = true; turnSome(); open(dark = true); picture("persona-text-small-dark") }
    @Test @Config(qualifiers = "de-rDE-w320dp-h2800dp-xhdpi", fontScale = 1.6f)
    fun whileTheOnlineAiIsOffOnASmallScreen() { model.disconnect(); open(); picture("persona-off-small") }

    @Test @Config(qualifiers = "de-rDE-w393dp-h1700dp-xhdpi")
    fun theTileInTheSettings() {
        var dark by mutableStateOf(false)
        compose.setContent { com.anisync.android.ui.theme.AppTheme(darkTheme = dark, dynamicColor = false) { Surface(color = MaterialTheme.colorScheme.background) {
            com.anisync.android.presentation.settings.SettingsHub({ opened = it.name }, {}, "0 B")
        } } }
        picture("persona-tile-light"); dark = true; picture("persona-tile-dark")
        compose.onNodeWithText(words(R.string.persona_title)).performClick()
        assertEquals("Persona", opened)
    }

    // endregion

    /** One slider or six: the page is made from the character alone. */
    @Test fun aCharacterWithOneSlider() {
        open(ExamplePersonas.of(ExamplePersonas.juno, ExamplePersonas.plain)); picture("persona-one")
        assertAt("Tempo", "Munter, Stufe 2 von 3")
        compose.onNodeWithText(words(R.string.persona_text)).performClick()
        assertEquals("text", opened)
        // and one without any has no empty section
        compose.onNodeWithText("Juno").performClick(); settle(); compose.onNodeWithText("Odo").performClick(); settle()
        compose.onNodeWithText(words(R.string.persona_section_dials)).assertDoesNotExist()
        compose.onNodeWithText(words(R.string.persona_formal)).performClick()
        assertEquals("""{"id":"plain","address":"formal","dials":{}}""", PersonaChoice.request(context).toString())
    }

    @Test @Config(qualifiers = "de-rDE-w393dp-h1900dp-xhdpi")
    fun aCharacterWithSixSliders() {
        open(ExamplePersonas.of(ExamplePersonas.mara), dark = true); picture("persona-six-dark")
        assertAt("Wärme", "Kühl, Stufe 1 von 2"); assertAt("Fachsprache", "Alltagssprache, Stufe 1 von 5")
        compose.onNodeWithText(words(R.string.persona_formal)).assertIsOn()
    }

    /** The finger shows every step on its way and keeps the one it leaves; nothing below moves meanwhile. */
    @Test fun aSliderIsKeptOnceTheFingerLetsGo() {
        open(ExamplePersonas.of(ExamplePersonas.juno))
        val below = compose.onNodeWithText(words(R.string.persona_text))
        val place = below.fetchSemanticsNode().positionInRoot
        dial("Tempo").performTouchInput { down(center); moveBy(Offset(width / 2f, 0f)) }
        assertAt("Tempo", "Flott, Stufe 3 von 3")
        assertEquals("nothing is kept while it moves", emptyMap<String, Int>(), kept("juno"))
        assertEquals(place, below.fetchSemanticsNode().positionInRoot)
        dial("Tempo").performTouchInput { moveBy(Offset(-width.toFloat(), 0f)) }
        assertAt("Tempo", "Ruhig, Stufe 1 von 3")
        dial("Tempo").performTouchInput { up() }; settle()
        assertEquals(mapOf("speed" to 0), kept("juno"))
        assertEquals(place, below.fetchSemanticsNode().positionInRoot)
    }

    /** TalkBack and the arrow keys go by whole steps, also where there are only two. After it, what the step does is read out. */
    @Test @Config(qualifiers = "de-rDE-w393dp-h1900dp-xhdpi")
    fun aSliderWithoutTheFinger() {
        open(ExamplePersonas.of(ExamplePersonas.mara))
        dial("Wärme").performSemanticsAction(SemanticsActions.SetProgress) { it(.05f) }
        assertAt("Wärme", "Herzlich, Stufe 2 von 2")
        compose.onNodeWithContentDescription("Fragt nach, wenn du von dir erzählst. Beispiel: Schön, dass es geklappt hat. Wie war die Stimmung?")
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion))
        dial("Wärme").performSemanticsAction(SemanticsActions.SetProgress) { it(.95f) }
        assertAt("Wärme", "Kühl, Stufe 1 von 2")
        // the finger has to pass the middle
        dial("Wärme").performTouchInput { down(Offset(width * .1f, centerY)); moveBy(Offset(width * .1f, 0f)); moveBy(Offset(width * .2f, 0f)); up() }
        assertAt("Wärme", "Kühl, Stufe 1 von 2")
        dial("Wärme").performTouchInput { down(Offset(width * .1f, centerY)); moveBy(Offset(width * .1f, 0f)); moveBy(Offset(width * .5f, 0f)); up() }
        assertAt("Wärme", "Herzlich, Stufe 2 von 2")
        dial("Wärme").requestFocus().performKeyInput { pressKey(Key.DirectionLeft) }
        assertAt("Wärme", "Kühl, Stufe 1 von 2")
        dial("Wärme").requestFocus().performKeyInput { pressKey(Key.DirectionRight) }
        assertAt("Wärme", "Herzlich, Stufe 2 von 2")
        dial("Wärme").performKeyInput { pressKey(Key.DirectionRight) }
        assertAt("Wärme", "Herzlich, Stufe 2 von 2")
        assertEquals(mapOf("warmth" to 1), kept("mara"))
    }

    @Test @Config(qualifiers = "de-rDE-w393dp-h1900dp-xhdpi")
    fun resettingNamesWhatChangesAndCanBeUndone() {
        val personas = ExamplePersonas.of(ExamplePersonas.mara)
        open(personas)
        compose.onNodeWithText(words(R.string.persona_reset)).assertIsNotEnabled()
        dial("Tempo").performSemanticsAction(SemanticsActions.SetProgress) { it(2f) }; settle()
        compose.onNodeWithText("Tempo wieder auf Standard").assertExists()
        compose.onNodeWithText(words(R.string.persona_informal)).performClick(); settle()
        compose.onNodeWithText("Tempo und Anrede wieder auf Standard").assertExists()
        dial("Wärme").performSemanticsAction(SemanticsActions.SetProgress) { it(1f) }; settle()
        compose.onNodeWithText("3 Einstellungen wieder auf Standard").assertExists()
        val before = PersonaChoice.request(context).toString()
        compose.onNodeWithText(words(R.string.persona_reset)).assertIsEnabled().performClick(); settle()
        assertEquals("""{"id":"mara","dials":{}}""", PersonaChoice.request(context).toString())
        assertAt("Tempo", "Munter, Stufe 2 von 3")
        picture("persona-reset")
        compose.onNodeWithText(words(R.string.local_undo)).performClick(); settle()
        assertEquals(before, PersonaChoice.request(context).toString())
        assertAt("Tempo", "Flott, Stufe 3 von 3")
        // whoever goes on after a reset is not offered to lose that again
        compose.onNodeWithText(words(R.string.persona_reset)).performClick(); settle()
        dial("Wärme").performSemanticsAction(SemanticsActions.SetProgress) { it(1f) }; settle()
        compose.onNodeWithText(words(R.string.local_undo)).assertDoesNotExist()
    }

    /** Another character shows its own sliders; coming back shows the first one as it was left, also after a restart. */
    @Test fun everyCharacterIsFoundAsItWasLeft() {
        open(ExamplePersonas.of(ExamplePersonas.juno, ExamplePersonas.mara))
        dial("Tempo").performSemanticsAction(SemanticsActions.SetProgress) { it(2f) }; settle()
        compose.onNodeWithText("Juno").performClick(); settle()
        compose.onNodeWithText("6 Regler · mitgeliefert").assertExists()
        compose.onNodeWithText("Mara").performClick(); settle()
        assertAt("Tempo", "Munter, Stufe 2 von 3"); assertAt("Wärme", "Kühl, Stufe 1 von 2")
        compose.onNodeWithText("Mara").performClick(); settle(); compose.onNodeWithText("Juno").performClick(); settle()
        assertAt("Tempo", "Flott, Stufe 3 von 3")
        dial("Wärme").assertDoesNotExist()
    }

    @Test fun aRestartFindsTheCharacterAsItWasLeft() {
        val personas = ExamplePersonas.of(ExamplePersonas.juno, ExamplePersonas.mara)
        PersonaChoice.set(context, personas.get("mara")!!, PersonaSetting(dials = mapOf("jargon" to Position(4, "Fachsprache"))))
        open(personas)
        assertAt("Fachsprache", "Fachlich, Stufe 5 von 5")
    }

    @Test fun whatAnUpdateTookAwayIsSaidUntilItWasSeen() {
        val before = ExamplePersonas.of(ExamplePersonas.persona("juno", "Juno", ExamplePersonas.speed, ExamplePersonas.warmth)).standard
        PersonaChoice.set(context, before, PersonaSetting(dials = mapOf("speed" to Position(7, "Tempo"), "warmth" to Position(1, "Wärme"))))
        open(ExamplePersonas.of(ExamplePersonas.juno))
        val said = "Tempo steht wieder auf Standard, weil es die gewählte Stufe nicht mehr gibt.\nDen Regler „Wärme“ gibt es nicht mehr."
        compose.onNodeWithText(said).assertExists()
        assertAt("Tempo", "Munter, Stufe 2 von 3")
        picture("persona-lost")
        compose.onNodeWithText(context.getString(android.R.string.ok)).performClick(); settle()
        compose.onNodeWithText(said).assertDoesNotExist()
        assertEquals(emptyList<Any>(), PersonaChoice.lost(context))
    }

    /** The words come from the core, so the page has to ask it again when it comes back in another language. */
    @Test fun theSlidersFollowTheSystemLanguage() {
        val page = PersonaViewModel(context) { Personas.load(context, it) }
        fun shown() = (page.state.value as? app.iris.ui.persona.PersonaUiState)?.persona?.dials?.map { it.label }
        for (language in listOf(Locale.GERMAN, Locale.ENGLISH)) {
            Locale.setDefault(language); page.onAction(PersonaAction.Refresh)
            val expected = shipped().standard.dials.map { it.label }
            compose.waitUntil(20_000) { ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS); shown() == expected }
        }
    }

    /** With the online AI off nobody reads the character; the page says so and leads to the switch, and the sliders still work. */
    @Test fun whileTheOnlineAiIsOff() {
        model.disconnect(); open(ExamplePersonas.of(ExamplePersonas.juno)); picture("persona-off")
        compose.onNodeWithText(words(R.string.persona_ai_off)).assertExists()
        compose.onNodeWithText(words(R.string.persona_ai_open)).performClick()
        assertEquals("ai", opened)
        dial("Tempo").performSemanticsAction(SemanticsActions.SetProgress) { it(2f) }; settle()
        assertEquals(mapOf("speed" to 2), kept("juno"))
    }

    /** A model that cannot use tools never gets the character; the page says so and leads to where another one is chosen. */
    @Test fun aModelThatOnlyTalks() {
        IrisCloudPreferences.setCustomTools(context, false)
        open()
        compose.onNodeWithText(words(R.string.persona_ai_talks_only)).assertExists()
        compose.onNodeWithText(words(R.string.persona_ai_open)).performClick()
        assertEquals("ai", opened)
    }

    /** What the page shows is what the model reads: every part that is sent and nothing that is for the menu only. */
    @Test fun theTextPageShowsWhatIsSent() {
        text = true
        val personas = ExamplePersonas.of(ExamplePersonas.mara)
        PersonaChoice.set(context, personas.standard, PersonaSetting(dials = mapOf("speed" to Position(2, "Tempo"))))
        open(personas)
        for (sent in listOf("Du bist Mara.", "Tempo: Flott", "Sprich Flott.", "Wärme: Kühl", "Sag Sie.")) compose.onNodeWithText(sent).assertExists()
        for (not in listOf("Höchstens zwei Sätze.", "Sprich Munter.", "Neugier: Zurückhaltend", "Sag Du.")) compose.onNodeWithText(not).assertDoesNotExist()
        compose.onNodeWithText("höchstens 321 Token", substring = true).assertExists()
        compose.onNodeWithText("Geht mit deinen Fragen an deinen Server", substring = true).assertExists()
    }

    /** The page in use, frame by frame, for a film of it: iris.only=film writes the frames. */
    @Test @Config(qualifiers = "de-rDE-w393dp-h852dp-xhdpi")
    fun inUseAsAFilm() {
        if (System.getProperty("iris.only") != "film") return
        open(dark = true)
        compose.mainClock.autoAdvance = false
        var frame = 0
        fun roll(frames: Int, each: () -> Unit = {}) = repeat(frames) {
            each(); ShadowLooper.idleMainLooper(33, TimeUnit.MILLISECONDS); compose.mainClock.advanceTimeBy(33)
            shoot("film/persona-%04d".format(frame++))
        }
        fun drag(name: String, by: Float) {
            dial(name).performTouchInput { down(center) }; roll(4)
            roll(24) { dial(name).performTouchInput { moveBy(Offset(width * by / 24, 0f)) } }
            dial(name).performTouchInput { up() }; roll(24)
        }
        val (first, second) = shipped().standard.dials
        roll(20)
        compose.onRoot().performTouchInput { down(Offset(20f, height * .8f)) }
        roll(18) { compose.onRoot().performTouchInput { moveBy(Offset(0f, -24f)) } }
        compose.onRoot().performTouchInput { advanceEventTime(200); up() }; roll(10)
        drag(first.label, .5f); drag(second.label, .5f); drag(second.label, -1f)
        compose.onNodeWithText(shipped().standard.name).performClick(); roll(40)
        compose.onNodeWithText(shipped().all.last().name).performClick(); roll(40)
        drag(shipped().all.last().dials.first().label, .5f)
        compose.onNodeWithText(words(R.string.persona_reset)).performClick(); roll(45)
        compose.onNodeWithText(words(R.string.local_undo)).performClick(); roll(40)
    }
}
