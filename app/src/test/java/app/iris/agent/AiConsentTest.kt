package app.iris.agent

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.stypox.dicio.iris.lumo.LumoPreferences
import org.stypox.dicio.iris.provider.CloudProviderId
import org.stypox.dicio.iris.provider.IrisCloudPreferences

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AiConsentTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()

    /** What an earlier version of the app left behind: the online AI on, with its one yes for every provider. */
    private fun agreedInAnEarlierVersion() {
        context.getSharedPreferences("iris-cloud", Context.MODE_PRIVATE).edit().putBoolean("or-consent", true).commit()
        LumoPreferences.setEnabled(context, true)
    }

    @After fun tearDown() {
        LumoPreferences.setEnabled(context, false); AiConsent.withdraw(context)
        IrisCloudPreferences.setProvider(context, CloudProviderId.OPENROUTER)
    }

    @Test fun aYesCountsForTheProviderItNamed() {
        AiConsent.give(context, CloudProviderId.OPENROUTER)
        assertTrue(AiConsent.given(context))
        IrisCloudPreferences.setProvider(context, CloudProviderId.CUSTOM)
        assertFalse(AiConsent.given(context))
        AiConsent.give(context, CloudProviderId.CUSTOM)
        assertTrue(AiConsent.given(context) && AiConsent.given(context, CloudProviderId.OPENROUTER))
        AiConsent.withdraw(context)
        assertFalse(CloudProviderId.entries.any { AiConsent.given(context, it) })
    }

    @Test fun theYesOfAnEarlierVersionAllowsNothingAndIsAskedAboutOnce() {
        agreedInAnEarlierVersion()
        IrisCloudPreferences.setProvider(context, CloudProviderId.VENICE)
        assertFalse(AiConsent.given(context))
        assertEquals(CloudProviderId.VENICE, AiConsent.renewal(context))
        AiConsent.give(context, CloudProviderId.VENICE)
        assertNull(AiConsent.renewal(context))
        // another provider later is a new question in the settings, not a renewal
        IrisCloudPreferences.setProvider(context, CloudProviderId.CUSTOM)
        assertNull(AiConsent.renewal(context))
    }

    @Test fun nobodyIsAskedAnewWhoSaidNoOrDoesNotUseTheOnlineAi() {
        assertNull(AiConsent.renewal(context))
        agreedInAnEarlierVersion()
        LumoPreferences.setEnabled(context, false)
        assertNull(AiConsent.renewal(context))
        LumoPreferences.setEnabled(context, true)
        AiConsent.withdraw(context)
        assertNull(AiConsent.renewal(context))
    }
}
