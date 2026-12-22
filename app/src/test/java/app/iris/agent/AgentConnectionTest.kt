package app.iris.agent

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.stypox.dicio.iris.provider.CloudProviderId
import org.stypox.dicio.iris.provider.IrisCloudPreferences

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AgentConnectionTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val model = FakeModel(context)

    @Before fun setUp() = model.connect()
    @After fun tearDown() { IrisCloudPreferences.setCustom(context, "https://llm.example.org/v1", "example-model", null); model.disconnect() }

    private fun server(address: String) = IrisCloudPreferences.setCustom(context, address, "example-model", null)

    @Test fun connectedWithoutInternetIsNotOnline() {
        assertTrue(Connection.online(context))
        model.online(true, checked = false)
        assertFalse(Connection.online(context))
        model.online(false)
        assertFalse(Connection.online(context))
        IrisCloudPreferences.setProvider(context, CloudProviderId.VENICE)
        assertFalse(Connection.online(context))
    }

    @Test fun aServerNearbyNeedsNoInternet() {
        model.online(true, checked = false)
        server("http://192.168.0.2:8080/v1"); assertTrue(Connection.online(context))
        server("http://127.0.0.1:8080/v1"); assertTrue(Connection.online(context))
        // another provider is chosen: the address does not matter any more
        IrisCloudPreferences.setProvider(context, CloudProviderId.VENICE); assertFalse(Connection.online(context))
    }
}
