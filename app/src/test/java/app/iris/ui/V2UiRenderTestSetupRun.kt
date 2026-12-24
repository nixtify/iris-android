package app.iris.ui

import android.Manifest
import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.os.Bundle
import android.provider.Settings
import android.speech.SpeechRecognizer
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.iris.agent.AgentSettings
import app.iris.agent.AiConsent
import app.iris.agent.DefaultModel
import app.iris.local.RingAccess
import app.iris.ui.SetupStage.Companion.KEY
import app.iris.voice.SpeechChoice
import com.anisync.android.R
import com.anisync.android.data.AppSettings
import com.anisync.android.presentation.navigation.Home
import com.anisync.android.presentation.navigation.Onboarding
import com.anisync.android.presentation.navigation.firstScreen
import com.anisync.android.presentation.onboarding.OnboardingStep
import com.anisync.android.presentation.onboarding.OnboardingTarget
import kotlinx.coroutines.runBlocking
import org.junit.After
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
import org.robolectric.shadows.ShadowDialog
import org.robolectric.shadows.ShadowLog
import org.robolectric.shadows.ShadowSpeechRecognizer
import org.stypox.dicio.iris.lumo.LumoPreferences
import org.stypox.dicio.iris.provider.CloudProviderId
import org.stypox.dicio.iris.provider.IrisCloudPreferences
import org.stypox.dicio.iris.provider.VeniceModel
import org.stypox.dicio.iris.provider.VenicePrivacy

/** Setup from the first page to the last, as different people go through it, and what is stored afterwards. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "de-rDE-w393dp-h850dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V2UiRenderTestSetupRun {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private lateinit var stage: SetupStage
    private val app get() = stage.app

    @Before fun setUp() { stage = SetupStage(compose).also { it.setUp() } }
    @After fun tearDown() = stage.tearDown()

    private fun next() = stage.tap(R.string.onboarding_continue)
    private fun onPage(title: Int) = assertEquals(stage.text(title), stage.page())

    /** From the first page through the online AI, with a key and a yes. */
    private fun connectVenice() {
        stage.tap(R.string.onb_welcome_cta); onPage(R.string.setup_ai_title)
        // "continue" leads from what is missing to what is missing: the key, then the question
        next(); stage.type(R.string.ai_key_label, KEY); stage.tap(R.string.ai_key_save)
        assertTrue(stage.shows(R.string.ai_consent_title, stage.text(R.string.ai_provider_venice)))
        assertTrue(stage.shows(R.string.setup_ai_billed, stage.text(R.string.ai_provider_venice)))
        assertEquals("nothing goes online before the yes", emptyList<String>(), stage.online)
        stage.tap(R.string.ai_consent_allow)
    }

    @Test fun whoAcceptsEverythingHasEverything() {
        stage.addSpeech(); stage.open()
        connectVenice(); stage.waitFor(R.string.setup_key_valid)
        assertEquals(setOf("GET https://api.venice.ai/api/v1/api_keys/rate_limits", "catalog"), stage.online.toSet())
        next(); onPage(R.string.setup_speech_title)

        compose.onNodeWithText(stage.text(R.string.setup_try_listen)).assertIsNotEnabled()
        stage.tap(R.string.onb_perm_mic); stage.tap(R.string.setup_try_listen)
        shadowOf(app.mainLooper).idle()
        compose.runOnUiThread {
            shadowOf(ShadowSpeechRecognizer.getLatestSpeechRecognizer()).triggerOnResults(Bundle().apply { putStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION, arrayListOf("Guten Morgen")) })
        }
        compose.waitUntil(10_000) { stage.settle(); stage.shows(R.string.setup_heard, "Guten Morgen") }
        next(); onPage(R.string.setup_ring_title)

        stage.tap(R.string.onb_perm_notifications)
        stage.makeAssistant(); stage.switchAppAndReturn()
        next(); onPage(R.string.setup_done_title)
        listOf(R.string.onb_perm_calendar, R.string.services_contacts, R.string.onb_done_call).forEach { stage.tap(it) }
        assertFalse("nothing is off or open", stage.shows(R.string.setup_done_open))
        stage.tap(R.string.onb_done_cta)

        assertEquals(1, stage.finished)
        assertTrue(AppSettings(app).onboardingDone.value); assertNull(AppSettings(app).setupPage)
        assertEquals(CloudProviderId.VENICE, IrisCloudPreferences.provider(app))
        // what the core gets after a setup that only said yes: Venice, and no thinking (the core has no defaults of its own)
        AgentSettings.settings(app).let { assertEquals("venice" to "off", it.getJSONObject("model").getJSONObject("provider").getString("kind") to it.getString("thinking")) }
        assertTrue(LumoPreferences.isEnabled(app)); assertTrue(AiConsent.given(app)); assertTrue(IrisCloudPreferences.veniceConsent(app))
        assertEquals(KEY, IrisCloudPreferences.veniceKey(app))
        assertNull("the research AI is a question of its own", IrisCloudPreferences.researchProvider(app))
        assertEquals(listOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS, Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR,
            Manifest.permission.READ_CONTACTS, Manifest.permission.CALL_PHONE), stage.asked)
        assertTrue(RingAccess(app).obstacles().isEmpty())
    }

    @Test fun whoRefusesEverythingGetsToTheEndAndNothingGoesOnline() {
        stage.grants = false; stage.open()
        stage.tap(R.string.onb_welcome_cta); stage.tap(R.string.setup_ai_without); onPage(R.string.setup_speech_title)
        stage.tap(R.string.onb_perm_mic); next()
        stage.tap(R.string.onb_perm_notifications); next(); onPage(R.string.setup_done_title)
        listOf(R.string.onb_perm_calendar, R.string.services_contacts, R.string.onb_done_call).forEach { stage.tap(it) }
        // what works without all this is said, not only what is missing
        assertTrue(stage.shows(R.string.setup_ai_off)); assertTrue(stage.shows(R.string.ring_reason_notifications))
        stage.tap(R.string.onb_done_cta)

        assertEquals(1, stage.finished)
        assertTrue(AppSettings(app).onboardingDone.value)
        assertFalse(LumoPreferences.isEnabled(app)); assertFalse(AiConsent.given(app, CloudProviderId.VENICE)); assertFalse(IrisCloudPreferences.veniceConsent(app))
        assertEquals(emptyList<String>(), stage.online)
    }

    @Test fun aNoToTheQuestionStaysOnThePageAndSendsNothing() {
        stage.open(); stage.tap(R.string.onb_welcome_cta)
        next(); stage.type(R.string.ai_key_label, KEY); stage.tap(R.string.ai_key_save); stage.tap(R.string.ai_consent_refuse)
        onPage(R.string.setup_ai_title); assertTrue(stage.shows(R.string.setup_ai_ask))
        stage.switchAppAndReturn(); stage.leaveAndReturn()
        assertEquals(emptyList<String>(), stage.online)
        next(); assertTrue(stage.shows(R.string.ai_consent_title, stage.text(R.string.ai_provider_venice)))
        stage.tap(R.string.ai_consent_refuse); stage.tap(R.string.setup_ai_without)
        assertFalse(AiConsent.given(app, CloudProviderId.VENICE)); assertEquals(emptyList<String>(), stage.online)
    }

    @Test fun withoutInternetTheKeyIsCheckedLater() {
        stage.answer = null; stage.open(); connectVenice()
        stage.waitFor(R.string.setup_key_offline)
        repeat(3) { next() }; onPage(R.string.setup_done_title)
        stage.waitFor(R.string.setup_key_offline)
        stage.answer = 200 to """{"data":{"accessPermitted":true}}"""
        stage.switchAppAndReturn()
        compose.waitUntil(10_000) { stage.settle(); !stage.shows(R.string.setup_key_offline) }
        stage.tap(R.string.onb_done_cta)
        assertEquals(1, stage.finished); assertTrue(AiConsent.given(app)); assertEquals(KEY, IrisCloudPreferences.veniceKey(app))
    }

    @Test fun aWrongKeyAndAnEmptyAccountAreNamedAndHoldNobodyUp() {
        stage.answer = 401 to ""; stage.open(); connectVenice()
        stage.waitFor(R.string.setup_key_refused)
        stage.answer = 200 to """{"data":{"accessPermitted":false}}"""
        stage.tap(R.string.venice_key); stage.type(R.string.ai_key_label, "$KEY-2"); stage.tap(R.string.ai_key_save)
        stage.waitFor(R.string.setup_key_no_credit)
        repeat(3) { next() }; onPage(R.string.setup_done_title)
        assertTrue(stage.shows(R.string.setup_key_no_credit))
        stage.tap(R.string.onb_done_ai); assertEquals(listOf(OnboardingTarget.AI), stage.opened)
        stage.leaveAndReturn(); onPage(R.string.setup_done_title)
    }

    @Test fun whenVeniceDoesNotListTheUsualModelThePersonPicksOne() {
        stage.catalog = listOf(VeniceModel("example-model", "Anderes Modell", VenicePrivacy.PRIVATE))
        stage.open(); connectVenice(); stage.waitFor(R.string.setup_ai_no_default)
        assertEquals("", IrisCloudPreferences.veniceModel(app))
        next(); stage.waitFor(R.string.venice_section_private); stage.tap("Anderes Modell")
        assertEquals("example-model", IrisCloudPreferences.veniceModel(app))
        next(); onPage(R.string.setup_speech_title)
    }

    @Test fun aPermissionRefusedForGoodLeadsToTheSettings() {
        stage.grants = false; stage.forGood = true; stage.open()
        stage.tap(R.string.onb_welcome_cta); stage.tap(R.string.setup_ai_without)
        stage.tap(R.string.onb_perm_mic); assertTrue(stage.shows(R.string.setup_refused))
        while (shadowOf(app).nextStartedActivity != null) Unit
        stage.tap(R.string.onb_perm_mic)
        assertEquals("Android is not asked in vain", listOf(Manifest.permission.RECORD_AUDIO), stage.asked)
        assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, shadowOf(app).nextStartedActivity.action)
        // allowed there, and back
        stage.allow(Manifest.permission.RECORD_AUDIO); stage.switchAppAndReturn()
        compose.onNodeWithContentDescription(stage.text(R.string.onb_perm_granted)).assertIsDisplayed()
        next()
        stage.tap(R.string.onb_perm_notifications); stage.tap(R.string.onb_perm_notifications)
        assertEquals(Settings.ACTION_APP_NOTIFICATION_SETTINGS, shadowOf(app).nextStartedActivity.action)
        assertEquals(1, stage.asked.count { it == Manifest.permission.POST_NOTIFICATIONS })
    }

    @Test fun everyPageSurvivesARotationAJumpAndTheEndOfTheApp() {
        stage.addSpeech(); stage.open()
        SetupStage.TITLES.forEachIndexed { index, title ->
            when (OnboardingStep.entries[index]) {
                OnboardingStep.WELCOME -> Unit
                OnboardingStep.AI -> { stage.tap(R.string.onb_welcome_cta); IrisCloudPreferences.setVeniceKey(app, KEY); stage.leaveAndReturn() }
                else -> { if (index == 2) { next(); stage.tap(R.string.ai_consent_allow); stage.waitFor(R.string.setup_key_valid) }; next() }
            }
            if (index == 2) { stage.tap(R.string.onb_done_listen); stage.tap(SpeechChoice.recognizers(app).single().label.substringBefore(" (")) }
            fun unchanged(what: String) {
                assertEquals("$what on page $index", stage.text(title), stage.page())
                if (index == 1) assertEquals(KEY, IrisCloudPreferences.veniceKey(app))
                if (index >= 1) assertTrue(what, stage.ai.state.value.veniceHasKey)
                if (index >= 2) { assertTrue(what, stage.ai.state.value.online); assertEquals(what, "org.example.speech/org.example.speech.Recognizer", stage.model.state.value.recognizerId) }
            }
            stage.rotate(); unchanged("rotated")
            stage.leaveAndReturn(); unchanged("another page")
            stage.switchAppAndReturn(); unchanged("another app")
            stage.restart(bySystem = true); unchanged("ended by Android")
            stage.restart(bySystem = false); unchanged("closed by the user")
            assertEquals(Onboarding, firstScreen(AppSettings(app)))
        }
        stage.tap(R.string.onb_done_cta); assertEquals(Home, firstScreen(AppSettings(app)))
    }

    @Test fun theKeyIsNeitherInTheSavedStateNorInTheLogNorInAPictureOfTheScreen() {
        ShadowLog.clear(); stage.open(); stage.tap(R.string.onb_welcome_cta)
        // the check works: what may be kept is found
        stage.tap(R.string.ai_provider); stage.tap(R.string.ai_provider_custom)
        stage.type(R.string.ai_custom_url, "https://llm.example.org/v1"); stage.type(R.string.ai_key_label, KEY)
        stage.savedState().let { assertTrue("llm.example.org" in it); assertFalse(KEY in it) }
        fun secret() = ShadowDialog.getLatestDialog().window!!.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0
        assertTrue(secret()); stage.tap(android.R.string.cancel)

        stage.tap(R.string.ai_provider); stage.tap(R.string.ai_provider_venice); stage.tap(R.string.ai_consent_refuse)
        next(); assertTrue(secret())
        stage.type(R.string.ai_key_label, KEY)
        assertFalse(KEY in stage.savedState())
        val shown = compose.onNode(hasSetTextAction()).fetchSemanticsNode().config[SemanticsProperties.EditableText].text
        assertEquals("masked", setOf('\u2022'), shown.toSet())
        stage.tap(R.string.ai_key_save); stage.tap(R.string.ai_consent_allow); stage.waitFor(R.string.setup_key_valid)
        assertFalse(KEY in stage.savedState())
        repeat(3) { next() }; stage.tap(R.string.onb_done_cta)
        assertFalse(KEY in stage.savedState())
        assertFalse(ShadowLog.getLogs().any { KEY in it.msg.orEmpty() || KEY in it.throwable?.toString().orEmpty() })
        assertFalse("stored in the clear", stage.stored().values.any { KEY in it.toString() })
    }

    @Test fun aKeyIsPastedWithOneTap() {
        app.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("", " $KEY\n"))
        stage.open(); stage.tap(R.string.onb_welcome_cta); next()
        compose.onNodeWithContentDescription(stage.text(R.string.setup_paste)).performClick(); stage.settle()
        stage.tap(R.string.ai_key_save)
        assertEquals(KEY, IrisCloudPreferences.veniceKey(app))
    }

    @Test fun anExistingInstallStartsInTheConversationAndGoingThroughSetupAgainChangesNothing() {
        AppSettings(app).apply { setOnboardingDone(true); setBouncyAnimations(false) }
        LumoPreferences.setEnabled(app, true); IrisCloudPreferences.setProvider(app, CloudProviderId.VENICE); AiConsent.give(app, CloudProviderId.VENICE)
        IrisCloudPreferences.setVeniceKey(app, KEY); IrisCloudPreferences.setVeniceConsent(app, true); IrisCloudPreferences.setResearch(app, CloudProviderId.LUMO, "lumo-max:thinking")
        DefaultModel.learn(app, runBlocking { DefaultModel.catalog(app) }.orEmpty())
        val before = stage.stored()
        assertEquals(Home, firstScreen(AppSettings(app)))

        stage.open(); onPage(R.string.onb_welcome_title)
        stage.tap(R.string.onb_welcome_cta); stage.waitFor(R.string.setup_key_valid)
        assertTrue(stage.shows(R.string.ai_provider_venice)); assertTrue(stage.shows(R.string.ai_key_saved))
        repeat(3) { next() }; onPage(R.string.setup_done_title)
        stage.restart(bySystem = false); onPage(R.string.onb_welcome_title)
        stage.tap(R.string.onb_welcome_cta); repeat(3) { next() }; stage.tap(R.string.onb_done_cta)
        assertEquals(before, stage.stored()); assertEquals(Home, firstScreen(AppSettings(app)))
    }

    /** By ear and the page's one button: every page names itself, and its fields and buttons have words. */
    @Test fun everyPageNamesItselfAndEveryControlHasWords() {
        stage.addSpeech(); stage.open()
        repeat(5) { index ->
            onPage(SetupStage.TITLES[index])
            compose.onAllNodes(hasClickAction() and !hasSetTextAction()).fetchSemanticsNodes().forEach { node ->
                val words = node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } + node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
                assertTrue("page $index: a control without words at ${node.boundsInRoot}", words.any(String::isNotBlank))
                assertTrue("page $index: $words is smaller than a finger", maxOf(node.touchBoundsInRoot.height, node.size.height.toFloat()) >= 48 * app.resources.displayMetrics.density - 1)
            }
            when (index) { 0 -> stage.tap(R.string.onb_welcome_cta); 1 -> stage.tap(R.string.setup_ai_without); 4 -> stage.tap(R.string.onb_done_cta); else -> next() }
        }
        assertEquals(1, stage.finished)
    }
}
