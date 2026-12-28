package app.iris.ui

import android.app.Application
import android.content.ComponentName
import android.content.IntentFilter
import android.graphics.Bitmap
import android.os.Bundle
import android.speech.RecognitionService
import android.speech.SpeechRecognizer
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.test.core.app.ApplicationProvider
import app.iris.agent.FakeModel
import app.iris.assistant.Assistant
import app.iris.assistant.VoiceOutput
import app.iris.capabilities.HiltTestApp
import app.iris.local.EntryKind
import app.iris.local.LocalStore
import app.iris.ui.motion.LocalMotionLevel
import app.iris.ui.motion.MotionLevel
import app.iris.voice.SpeechInput
import com.anisync.android.data.AppSettings
import com.anisync.android.data.NavBarStyle
import com.anisync.android.presentation.home.FloatingComposer
import com.anisync.android.presentation.home.FloatingControls
import com.anisync.android.presentation.home.FloatingMicButton
import com.anisync.android.presentation.home.HomeViewModel
import com.anisync.android.presentation.util.LocalAppSettings
import com.anisync.android.ui.theme.AppTheme
import java.io.File
import java.util.Locale
import java.util.concurrent.TimeUnit
import org.junit.After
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
import org.robolectric.shadows.ShadowSpeechRecognizer

/**
 * A conversation without hands as it looks, step by step, drawn on Android's host runtime with a stand-in recogniser and model. Not a test
 * on a phone. The pictures are numbered, so that they can be joined into a film.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = HiltTestApp::class, qualifiers = "de-rDE-w393dp-h700dp-xhdpi", shadows = [FakeVoice::class])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V2UiRenderTestConversation {
    @get:Rule val compose = createComposeRule()
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val store = LocalStore(context)
    private val model = FakeModel(context)
    private lateinit var chat: HomeViewModel
    private var dark by mutableStateOf(false)
    private var fontScale by mutableFloatStateOf(1f)
    private val voice: FakeVoice get() = FakeVoice.last!!
    private val ear: SpeechRecognizer get() = ShadowSpeechRecognizer.getLatestSpeechRecognizer()
    private var picture = 0

    @Before fun setUp() {
        Locale.setDefault(Locale.GERMAN)
        EntryKind.entries.forEach { kind -> store.all(kind).forEach { store.delete(it.id) } }
        model.connect()
        val service = ComponentName("org.example.stt", "org.example.stt.Service")
        shadowOf(context.packageManager).run { addServiceIfNotPresent(service); addIntentFilterForService(service, IntentFilter(RecognitionService.SERVICE_INTERFACE)) }
        chat = HomeViewModel(SpeechInput(context), Assistant(context), VoiceOutput(context), context, AppSettings(context))
        until("the engine is asked for") { FakeVoice.last != null }
        voice.loads()
        val settings = AppSettings(context)
        compose.setContent {
            CompositionLocalProvider(LocalAppSettings provides settings, LocalMotionLevel provides MotionLevel.REDUCED, LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                AppTheme(darkTheme = dark, dynamicColor = false) {
                    val on by chat.conversation.on.collectAsStateWithLifecycle()
                    val muted by chat.conversation.muted.collectAsStateWithLifecycle()
                    val listening by chat.listening.collectAsStateWithLifecycle()
                    val session by chat.voiceSession.collectAsStateWithLifecycle()
                    val heard by chat.heard.collectAsStateWithLifecycle()
                    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).testTag("screen")) {
                        ConversationList(chat.lines, PaddingValues(16.dp, 16.dp, 16.dp, 112.dp), {}, {}, Modifier.fillMaxSize())
                        FloatingControls(
                            style = NavBarStyle.FLOATING, cornerRadius = 28f, modifier = Modifier.align(Alignment.BottomCenter),
                            composer = { m ->
                                FloatingComposer(
                                    text = if (session) heard else "", onTextChange = {}, onSend = {}, style = NavBarStyle.FLOATING, cornerRadius = 28f, modifier = m,
                                    voiceActive = session, voiceReady = listening, onSendNow = chat::sendNow,
                                    inConversation = on, muted = muted, onStartConversation = { chat.startConversation {} }, onEndConversation = chat::endConversation,
                                )
                            },
                            mic = { m -> FloatingMicButton(listening, { chat.toggleListening {} }, m, muted = muted) },
                        )
                    }
                }
            }
        }
    }
    @After fun tearDown() { chat.pauseInteraction(); model.disconnect() }

    private fun goOn() = repeat(10) { ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS); compose.mainClock.advanceTimeBy(100); Thread.sleep(2) }
    private fun until(what: String, done: () -> Boolean) {
        val end = System.currentTimeMillis() + 20_000
        while (!done() && System.currentTimeMillis() < end) { ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS); Thread.sleep(2) }
        assertTrue(what, done())
    }
    private fun words(text: String) = Bundle().apply { putStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION, arrayListOf(text)) }
    private fun begins(text: String) { shadowOf(ear).triggerOnReadyForSpeech(Bundle()); goOn(); shadowOf(ear).triggerOnPartialResults(words(text)); goOn() }
    private fun ready() { shadowOf(ear).triggerOnReadyForSpeech(Bundle()); goOn() }
    private fun says(text: String) { begins(text); shadowOf(ear).triggerOnResults(words(text)) }
    private fun speaks(answer: String) { until("answers") { chat.lines.lastOrNull()?.let { it.text == answer && !it.working } == true }; goOn() }
    private fun readsToTheEnd() { while (voice.now != null) { voice.finishes(); goOn() } }
    private fun nextListening(after: SpeechRecognizer) { until("listens again") { ear !== after }; ready() }

    private fun capture(name: String) {
        goOn(); compose.waitForIdle()
        val file = File(System.getProperty("iris.screenshotDir")!!, "conversation-%02d-%s.png".format(++picture, name)).apply { parentFile!!.mkdirs() }
        file.outputStream().use { compose.onNodeWithTag("screen").captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun film() {
        capture("start")
        compose.onNodeWithContentDescription("Gespräch starten").performClick()
        until("listens") { ShadowSpeechRecognizer.getLatestSpeechRecognizer() != null }
        ready(); capture("listens")
        model.says("Morgen ist ab 14 Uhr alles frei.")
        var last = ear
        begins("Habe ich morgen"); capture("words")
        begins("Habe ich morgen Zeit?"); capture("words-all")
        shadowOf(last).triggerOnResults(words("Habe ich morgen Zeit?"))
        speaks("Morgen ist ab 14 Uhr alles frei.")
        compose.onNodeWithText("Tippen zum Unterbrechen").assertExists(); capture("speaks")
        readsToTheEnd(); nextListening(last); capture("listens-again")
        last = ear
        compose.onNodeWithContentDescription("Mikrofon").performClick(); goOn()
        compose.onNodeWithText("Mikrofon aus").assertExists(); capture("muted")
        compose.onNodeWithContentDescription("Mikrofon aus, zum Sprechen antippen").performClick()
        nextListening(last); capture("unmuted")
        last = ear
        model.says("Um 16:30 Uhr geht es.")
        begins("Und wann geht Zahnarzt?"); capture("noise")
        compose.onNodeWithContentDescription(context.getString(com.anisync.android.R.string.home_send_now)).performClick()
        ShadowLooper.idleMainLooper(3_500, TimeUnit.MILLISECONDS)
        speaks("Um 16:30 Uhr geht es."); capture("sent-now")
        readsToTheEnd(); nextListening(last)
        last = ear
        model.says("Bis dann.")
        says("Tschüss"); speaks("Bis dann."); readsToTheEnd()
        until("ends") { !chat.conversation.isOn }; capture("ended")
    }

    /** German on the narrowest phone with large text: the states of the bar, light and dark. */
    @Test @Config(qualifiers = "de-rDE-w320dp-h640dp-xhdpi", shadows = [FakeVoice::class]) fun narrowAndLarge() {
        fontScale = 1.6f; picture = 50
        var last: SpeechRecognizer? = null
        for (night in listOf(false, true)) {
            dark = night
            val tone = if (night) "dark" else "light"
            chat.startConversation {}
            until("listens") { ShadowSpeechRecognizer.getLatestSpeechRecognizer().let { it != null && it !== last } }
            last = ear
            ready(); capture("large-listens-$tone")
            begins("Trag im nächsten freien Termin Zahnarzt ein und erinnere mich"); capture("large-words-$tone")
            chat.toggleListening {}; capture("large-muted-$tone")
            chat.endConversation(); goOn()
        }
    }
}
