package app.iris.ui

import android.Manifest
import android.app.Application
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import app.iris.assistant.Assistant
import app.iris.assistant.VoiceOutput
import app.iris.local.Phone
import app.iris.local.ReminderScheduler
import app.iris.ui.motion.LocalMotionLevel
import app.iris.ui.motion.MotionLevel
import app.iris.voice.SpeechChoice
import app.iris.voice.SpeechInput
import app.iris.voice.SpeechService
import com.anisync.android.R
import com.anisync.android.data.AppSettings
import com.anisync.android.presentation.components.alert.LocalToastManager
import com.anisync.android.presentation.components.alert.ToastManager
import com.anisync.android.presentation.home.HomeScreen
import com.anisync.android.presentation.home.HomeViewModel
import com.anisync.android.presentation.onboarding.OnboardingUiState
import com.anisync.android.presentation.onboarding.RecognizerSetup
import com.anisync.android.presentation.onboarding.SetupCheck
import com.anisync.android.presentation.onboarding.SpeakerSetup
import com.anisync.android.presentation.onboarding.StepScaffold
import com.anisync.android.presentation.onboarding.WelcomeStep
import com.anisync.android.presentation.util.LocalAppSettings
import com.anisync.android.ui.theme.AppTheme
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The parts of setup by themselves: what a choice stores, what a button starts, and what is only asked for when it is missing. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "de-rDE-w393dp-h850dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V2UiRenderTestSetupParts {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private lateinit var stage: SetupStage
    private val app get() = stage.app

    @Before fun setUp() { stage = SetupStage(compose).also { it.setUp() } }
    @After fun tearDown() = stage.tearDown()

    private fun show(motion: MotionLevel = MotionLevel.CALM, content: @Composable () -> Unit) = compose.setContent {
        CompositionLocalProvider(LocalAppSettings provides AppSettings(app), LocalMotionLevel provides motion) { AppTheme(darkTheme = false, dynamicColor = false, content = content) }
    }
    private fun page(content: @Composable () -> Unit) = show { StepScaffold(2, stage.text(R.string.setup_speech_title), stage.text(R.string.setup_speech_body), {}, stage.text(R.string.onboarding_continue), {}) { content() } }

    @Test fun aChosenRecogniserIsStoredAndTheTestStartsOnlyWithATap() {
        val service = SpeechService("example.recognizer/.Service", "Externer Sprachdienst", "example.recognizer")
        var state by mutableStateOf(OnboardingUiState(recognizers = listOf(service)))
        var microphone by mutableStateOf(false)
        var tests = 0
        page { RecognizerSetup(state, microphone, { SpeechChoice.setRecognizer(app, it); state = state.copy(recognizerId = SpeechChoice.recognizer(app)) }, { tests++ }) }
        stage.tap(R.string.onb_done_listen); stage.tap(service.label)
        assertEquals(service.id, SpeechChoice.recognizer(app)); assertEquals(0, tests)
        val test = compose.onNodeWithText(stage.text(R.string.setup_try_listen))
        test.assertIsNotEnabled()
        compose.runOnIdle { microphone = true; state = state.copy(listenAvailable = true) }
        test.performScrollTo().assertIsEnabled().performClick()
        compose.runOnIdle { assertEquals(1, tests) }
        stage.tap(R.string.onb_done_listen); stage.tap(R.string.speech_services_default)
        assertNull(SpeechChoice.recognizer(app))
    }

    @Test fun aChosenVoiceIsStoredAndTheTestStartsOnlyWithATap() {
        val service = SpeechService("example.tts", "Beispielstimme", "example.tts")
        var state by mutableStateOf(OnboardingUiState(engines = listOf(service), speakAvailable = true))
        var tests = 0
        var settings = 0
        page { SpeakerSetup(state, { SpeechChoice.setEngine(app, it); state = state.copy(engineId = SpeechChoice.engine(app)) }, { settings++ }, { tests++ }) }
        stage.tap(R.string.onb_done_speak); stage.tap(service.label)
        assertEquals(service.id, SpeechChoice.engine(app)); assertEquals(0, tests)
        stage.tap(R.string.setup_try_speak); assertEquals(1, tests)
        stage.tap(R.string.voice_open_system); assertEquals(1, settings)
        compose.runOnIdle { state = state.copy(speakCheck = SetupCheck.RUNNING) }
        compose.onNodeWithText(stage.text(R.string.setup_try_speak)).assertIsNotEnabled()
        compose.runOnIdle { state = state.copy(engines = emptyList(), speakAvailable = false, speakCheck = SetupCheck.IDLE) }
        compose.onNodeWithText(stage.text(R.string.speech_services_none)).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(stage.text(R.string.setup_try_speak)).assertIsNotEnabled()
    }

    /** Exact alarms, the battery and a closed channel are only spoken of on a phone that keeps Iris from ringing. */
    @Test fun whatIsMissingForRingingIsAskedForAndNothingElse() {
        stage.open(); stage.tap(R.string.onb_welcome_cta); stage.tap(R.string.setup_ai_without); stage.tap(R.string.onboarding_continue)
        val extra = listOf(R.string.setup_exact, R.string.setup_ring_battery, R.string.setup_ring_channel)
        assertEquals(emptyList<Int>(), extra.filter { stage.shows(it) })
        Phone.exactAlarms(false); Phone.restrictBattery(app); Phone.allowNotifications(app); Phone.closeChannel(app, ReminderScheduler.TIMER_RING)
        stage.switchAppAndReturn()
        assertEquals(extra, extra.filter { stage.shows(it) })
        while (shadowOf(app).nextStartedActivity != null) Unit
        stage.tap(R.string.setup_exact); assertEquals(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, shadowOf(app).nextStartedActivity.action)
        stage.tap(R.string.setup_ring_channel); assertEquals(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS, shadowOf(app).nextStartedActivity.action)
        Phone.exactAlarms(true); Phone.restrictBattery(app, false); stage.switchAppAndReturn()
        assertEquals(listOf(R.string.setup_ring_channel), extra.filter { stage.shows(it) })
        assertEquals("nothing was asked by itself", emptyList<String>(), stage.asked)
    }

    /** Muted is not closed: it is shown without a sound, and setup says so and leads to that one channel. */
    @Test fun aMutedChannelIsNamedOnThePageAndAtTheEnd() {
        Phone.allowNotifications(app); Phone.muteChannel(app, ReminderScheduler.TIMER_RING)
        stage.open(); stage.tap(R.string.onb_welcome_cta); stage.tap(R.string.setup_ai_without); stage.tap(R.string.onboarding_continue)
        assertTrue(stage.shows(R.string.ring_soundless_title)); assertFalse(stage.shows(R.string.setup_ring_channel))
        while (shadowOf(app).nextStartedActivity != null) Unit
        stage.tap(R.string.ring_soundless_title)
        assertEquals(ReminderScheduler.TIMER_RING, shadowOf(app).nextStartedActivity.getStringExtra(Settings.EXTRA_CHANNEL_ID))
        stage.tap(R.string.onboarding_continue)
        assertTrue(stage.shows(R.string.ring_reason_soundless)); assertFalse(stage.shows(R.string.setup_ring_ok))
        Phone.openChannel(app, ReminderScheduler.TIMER_RING); stage.switchAppAndReturn()
        assertFalse(stage.shows(R.string.ring_reason_soundless))
    }

    @Test fun anUntestedServiceIsNotCalledTested() {
        stage.addSpeech(); stage.allow(Manifest.permission.RECORD_AUDIO); stage.open()
        stage.tap(R.string.onb_welcome_cta); stage.tap(R.string.setup_ai_without); repeat(2) { stage.tap(R.string.onboarding_continue) }
        assertTrue(stage.shows(R.string.setup_selected_unchecked)); assertFalse(stage.shows(R.string.setup_test_ok))
    }

    @Config(qualifiers = "de-rDE-w320dp-h740dp-xhdpi")
    @Test fun theStepCounterFitsBesideTheBackButton() {
        page {}
        val count = compose.onNodeWithTag("onboarding-step-count")
        val layouts = mutableListOf<TextLayoutResult>()
        count.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        assertEquals(1, layouts.single().lineCount); assertFalse(layouts.single().hasVisualOverflow)
        assertFalse(count.fetchSemanticsNode().boundsInRoot.overlaps(compose.onNodeWithContentDescription(stage.text(R.string.navigate_back)).fetchSemanticsNode().boundsInRoot))
    }

    /** After setup: today, the composer and an empty conversation; Iris has no fixed greeting. */
    @Test fun theConversationStartsEmpty() {
        val chat = HomeViewModel(SpeechInput(app), Assistant(app), VoiceOutput(app), app, AppSettings(app))
        show { CompositionLocalProvider(LocalToastManager provides ToastManager(app)) { HomeScreen({}, {}, {}, {}, viewModel = chat, today = TodayStage.day()) } }
        stage.settle()
        assertEquals(emptyList<String>(), chat.lines.map { it.text })
        compose.onNode(hasSetTextAction()).assertIsDisplayed()
        stage.picture("setup-then-chat")
    }

    /** The turning shape of the first page belongs to the full level only. */
    private fun welcomeMoves(level: MotionLevel): Boolean {
        compose.mainClock.autoAdvance = false
        show(level) { WelcomeStep {} }
        compose.mainClock.advanceTimeBy(2000)
        fun pixels() = stage.shot().let { bitmap -> IntArray(bitmap.width * bitmap.height).also { bitmap.getPixels(it, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height) } }
        val before = pixels()
        compose.mainClock.advanceTimeBy(400)
        return runCatching { assertArrayEquals(before, pixels()) }.isFailure
    }
    @Test fun theFirstPageMovesWithFullMotion() = assertTrue(welcomeMoves(MotionLevel.FULL))
    @Test fun theFirstPageStandsStillWhenCalm() = assertFalse(welcomeMoves(MotionLevel.CALM))
    @Test fun theFirstPageStandsStillWhenReduced() = assertFalse(welcomeMoves(MotionLevel.REDUCED))
}
