package app.iris.agent

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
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

    /** The settings outlive a test class: without this, a test sees the address that an earlier one left behind. */
    @Before fun noServerYet() = IrisCloudPreferences.forget(context, "custom-url")

    @After fun tearDown() {
        LumoPreferences.setEnabled(context, false); AiConsent.withdraw(context)
        IrisCloudPreferences.setProvider(context, CloudProviderId.OPENROUTER)
    }

    private fun address(url: String) = IrisCloudPreferences.setCustom(context, url, "example-model", null)

    @Test fun aYesCountsForTheProviderItNamed() {
        address("https://llm.example.org/v1")
        AiConsent.give(context, CloudProviderId.OPENROUTER)
        assertTrue(AiConsent.given(context))
        IrisCloudPreferences.setProvider(context, CloudProviderId.CUSTOM)
        assertFalse(AiConsent.given(context))
        AiConsent.give(context, CloudProviderId.CUSTOM)
        assertTrue(AiConsent.given(context) && AiConsent.given(context, CloudProviderId.OPENROUTER))
        AiConsent.withdraw(context)
        assertFalse(CloudProviderId.entries.any { AiConsent.given(context, it) })
    }

    /** The question names the address, so the yes is for that address. */
    @Test fun aYesToAServerOfTheUsersOwnCountsForItsAddress() {
        IrisCloudPreferences.setProvider(context, CloudProviderId.CUSTOM)
        address("https://llm.example.org/v1")
        AiConsent.give(context, CloudProviderId.CUSTOM)
        address("https://llm.example.org/api/v2")
        assertTrue("another path on the same server", AiConsent.given(context))
        for (other in listOf("https://other.example.org/v1", "https://llm.example.org:8443/v1", "http://192.168.0.2/v1")) {
            address(other)
            assertFalse(other, AiConsent.given(context))
        }
        address("https://llm.example.org/v1")
        assertTrue("back at the address the user agreed to", AiConsent.given(context))
    }

    /** The question could not name a receiver, so the yes is not one for the address entered later. */
    @Test fun aYesToAServerWithoutAnAddressCountsForNothing() {
        IrisCloudPreferences.setProvider(context, CloudProviderId.CUSTOM)
        AiConsent.give(context, CloudProviderId.CUSTOM)
        assertFalse(AiConsent.given(context))
        address("https://llm.example.org/v1")
        assertFalse(AiConsent.given(context))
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
