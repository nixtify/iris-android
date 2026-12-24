package app.iris.ui

import android.Manifest
import android.app.Application
import android.graphics.Bitmap
import android.provider.Settings
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityOptionsCompat
import androidx.test.core.app.ApplicationProvider
import app.iris.agent.AiConsent
import com.anisync.android.R
import com.anisync.android.data.AppSettings
import com.anisync.android.presentation.settings.ai.AiProviderViewModel
import com.anisync.android.presentation.util.LocalAppSettings
import com.anisync.android.ui.theme.AppTheme
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.stypox.dicio.iris.provider.CloudProviderId
import org.stypox.dicio.iris.provider.IrisCloudPreferences

/** "Replace names and places" in the AI settings, and what the question before anything goes online says about it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "de-rDE-w393dp-h700dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V2UiRenderTestHideNames {
    @get:Rule val compose = createComposeRule()
    private val context get() = ApplicationProvider.getApplicationContext<Application>()

    @After fun tearDown() {
        IrisCloudPreferences.forget(context, "hide-names"); IrisCloudPreferences.setResearch(context, null, ""); IrisCloudPreferences.setProvider(context, CloudProviderId.OPENROUTER)
        shadowOf(context).denyPermissions(Manifest.permission.READ_CONTACTS)
    }

    private fun text(id: Int) = compose.onNodeWithText(context.getString(id))
    private fun picture(name: String) {
        compose.waitForIdle()
        val dir = File(System.getProperty("iris.screenshotDir")).apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** What Android was asked to allow. It says no at once, without a question, as it does for an app it no longer asks for. */
    private val asked = mutableListOf<Any?>()
    private val android = object : ActivityResultRegistryOwner {
        override val activityResultRegistry = object : ActivityResultRegistry() {
            override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) {
                asked += input
                dispatchResult(requestCode, false)
            }
        }
    }

    private fun section(dark: Boolean = false) {
        val model = AiProviderViewModel(context)
        compose.setContent {
            val settings = remember { AppSettings(context) }
            CompositionLocalProvider(LocalAppSettings provides settings, LocalActivityResultRegistryOwner provides android) {
                AppTheme(darkTheme = dark, dynamicColor = false) {
                    Surface(Modifier.fillMaxWidth()) { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { val state by model.state.collectAsState(); HideNames(state, model) } }
                }
            }
        }
        compose.waitForIdle()
    }

    @Test fun theSwitchIsOffUntilItIsTapped() {
        shadowOf(context).grantPermissions(Manifest.permission.READ_CONTACTS)
        section()
        picture("hide-names-off")
        assertFalse(IrisCloudPreferences.hideNames(context))
        text(R.string.ai_hide_names).performClick()
        picture("hide-names-on")
        assertTrue(IrisCloudPreferences.hideNames(context))
        text(R.string.ai_hide_names_no_contacts).assertDoesNotExist()
        assertTrue("nothing to ask for", asked.isEmpty())
        text(R.string.ai_hide_names).performClick(); compose.waitForIdle()
        assertFalse(IrisCloudPreferences.hideNames(context))
    }

    @Config(qualifiers = "de-rDE-w320dp-h1400dp-xhdpi", fontScale = 1.6f)
    @Test fun withoutTheContactsARowSaysSo() {
        section(dark = true)
        text(R.string.ai_hide_names_no_contacts).assertDoesNotExist()
        text(R.string.ai_hide_names).performClick(); compose.waitForIdle()
        text(R.string.ai_hide_names_no_contacts).assertExists()
        picture("hide-names-no-contacts-small-dark")
        assertEquals(listOf<Any?>(Manifest.permission.READ_CONTACTS), asked)
        assertNull("the switch alone never leaves the page", shadowOf(context).nextStartedActivity)
        text(R.string.ai_hide_names_no_contacts).performClick(); compose.waitForIdle()
        assertEquals(2, asked.size)
        assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, shadowOf(context).nextStartedActivity?.action)
    }

    @Config(qualifiers = "en-rUS-w393dp-h700dp-xhdpi")
    @Test fun inEnglish() {
        IrisCloudPreferences.setHideNames(context, true)
        section()
        picture("hide-names-en")
    }

    private fun question(provider: CloudProviderId, use: AiConsent.Use = AiConsent.Use.ASSISTANT) {
        IrisCloudPreferences.setHideNames(context, true)
        compose.setContent {
            val settings = remember { AppSettings(context) }
            CompositionLocalProvider(LocalAppSettings provides settings) { AppTheme(darkTheme = false, dynamicColor = false) { OnlineConsentDialog(provider, onAllow = {}, onRefuse = {}, use = use) } }
        }
        compose.waitForIdle()
    }

    /** Only where the core puts them in are there placeholders; everywhere else the question must not promise any. */
    @Test fun theQuestionSaysThatNamesAreReplaced() {
        shadowOf(context).grantPermissions(Manifest.permission.READ_CONTACTS)
        question(CloudProviderId.CUSTOM)
        text(R.string.ai_consent_research_names).assertDoesNotExist()
        text(R.string.ai_consent_names_hidden).assertExists(); text(R.string.ai_consent_clear_text).assertDoesNotExist()
    }
    @Test fun withoutTheContactsItPromisesNoNames() {
        question(CloudProviderId.CUSTOM)
        text(R.string.ai_consent_places_hidden).assertExists(); text(R.string.ai_consent_names_hidden).assertDoesNotExist()
    }
    /** Also when the research is the same service, which the question then does not name a second time. */
    @Test fun itSaysThatTheResearchReadsNames() {
        IrisCloudPreferences.setResearch(context, CloudProviderId.CUSTOM, "")
        question(CloudProviderId.CUSTOM)
        File(System.getProperty("iris.screenshotDir"), "hide-names-question.png").outputStream().use { compose.onNodeWithTag("iris-dialog").captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
        text(R.string.ai_consent_research_names).assertExists()
    }
    @Test fun butNotForAModelThatOnlyTalks() {
        question(CloudProviderId.LUMO)
        text(R.string.ai_consent_clear_text).assertExists(); text(R.string.ai_consent_names_hidden).assertDoesNotExist()
    }
    @Test fun norForTheResearch() {
        question(CloudProviderId.CUSTOM, AiConsent.Use.RESEARCH)
        text(R.string.ai_consent_clear_text).assertExists(); text(R.string.ai_consent_names_hidden).assertDoesNotExist()
    }
}
