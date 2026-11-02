package org.stypox.dicio.iris

import android.content.Intent
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.Rule
import org.junit.Before
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest

/** Device-only smoke test; uses text mode so no model download or microphone permission is needed. */
@HiltAndroidTest
class IrisNavigationTest {
    @get:Rule val hiltRule = HiltAndroidRule(this)
    @Before fun inject() { hiltRule.inject() }
    @Test
    fun essentialSpeechSettingsReturnToTheSharedMenu() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val device = UiDevice.getInstance(instrumentation)
        val launch = requireNotNull(context.packageManager.getLaunchIntentForPackage(context.packageName))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            .putExtra("iris.route", "home")
        context.startActivity(launch)
        val settings = By.text(java.util.regex.Pattern.compile("Einstellungen|Settings"))
        assertTrue("Home settings tab", device.wait(Until.hasObject(settings), 15_000))
        device.findObject(settings).click()
        val menu = By.text(java.util.regex.Pattern.compile("8 Bereiche.*|8 sections.*"))
        assertTrue("Shared menu", device.wait(Until.hasObject(menu), 5_000))
        for (title in listOf("Spracherkennung|Speech recognition", "Stimme und Sprachausgabe|Voice and speech output")) {
            device.findObject(By.text(java.util.regex.Pattern.compile(title))).click()
            val back = By.desc(java.util.regex.Pattern.compile("Zurück|Back"))
            assertTrue("Iris settings has host back navigation", device.wait(Until.hasObject(back), 5_000))
            assertEquals(context.packageName, device.currentPackageName)
            assertFalse("No system-engine setup", device.hasObject(By.text(java.util.regex.Pattern.compile(".*[Ss]ystem.*[Ee]ngine.*"))))
            device.findObject(back).click()
            assertTrue("Returns to shared menu", device.wait(Until.hasObject(menu), 5_000))
        }
        device.pressBack()
        assertTrue("Settings Back returns to Home", device.wait(Until.hasObject(By.text(java.util.regex.Pattern.compile("Womit kann ich helfen\\?|How can I help\\?"))), 5_000))
    }
    @Test
    fun ttsSetupOpensInjectedViewModelWithoutSystemRolePrompts() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val device = UiDevice.getInstance(instrumentation)
        context.startActivity(requireNotNull(context.packageManager.getLaunchIntentForPackage(context.packageName))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK).putExtra("iris.route", "tts/setup"))
        val title = context.getString(app.marmalade.tts.R.string.onboarding_engines_title)
        assertTrue("TTS model picker replaces system-role setup", device.wait(Until.hasObject(By.text(title)), 15_000))
        assertEquals(context.packageName, device.currentPackageName)
    }

    @Test
    fun anExampleFillsTheDraftWithoutExecutingATimer() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val device = UiDevice.getInstance(instrumentation)
        context.startActivity(requireNotNull(context.packageManager.getLaunchIntentForPackage(context.packageName))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK).putExtra("iris.route", "home"))
        val example = By.text(java.util.regex.Pattern.compile("Timer für zehn Minuten|Set a timer for ten minutes"))
        assertTrue("Home examples",device.wait(Until.hasObject(example),15_000))
        val title = device.findObject(example).text
        device.findObject(example).click()
        assertEquals(title,device.findObject(By.clazz("android.widget.EditText")).text)
        assertFalse("Example selection must not execute an action",device.hasObject(By.text(java.util.regex.Pattern.compile("Du|You"))))
    }
}
