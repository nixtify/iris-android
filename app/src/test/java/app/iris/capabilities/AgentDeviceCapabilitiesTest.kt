package app.iris.capabilities

import android.content.ContextWrapper
import android.content.Intent
import android.hardware.camera2.CameraManager
import android.os.BatteryManager
import androidx.test.core.app.ApplicationProvider
import app.iris.agent.host.HostActions
import app.iris.agent.host.HostTurn
import app.iris.agent.host.TurnView
import app.iris.assistant.ChatCard
import app.iris.assistant.StatusKind
import app.iris.capabilities.app.AppOpen
import app.iris.capabilities.app.InstalledApps
import java.util.Locale
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowCameraManager

/** Battery, flashlight, calculator and opening an app, as the core calls them: the contract's shapes, the errors, and the user's cards. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = HiltTestApp::class)
class AgentDeviceCapabilitiesTest {
    private val context = ApplicationProvider.getApplicationContext<HiltTestApp>()
    private val actions = HostActions(context)
    private val left = mutableListOf<ChatCard>()

    @Before fun begin() = turn("de")

    private fun turn(lang: String) {
        actions.turn = HostTurn(context, lang, object : TurnView {
            override fun status(text: String?) = Unit
            override fun leaving(card: ChatCard) { left += card }
        })
    }

    private fun call(action: String, vararg args: Pair<String, Any>): String = actions.call(action, JSONObject(mapOf(*args)).toString())
    private fun cards() = actions.turn.cards()

    @Test fun noneOfThemAsksFirst() {
        for (action in listOf("battery.show", "flashlight.set", "calculator.compute", "app.open")) assertEquals(action, """{"ask":false}""", actions.prepare(action, "{}"))
    }

    // battery

    private fun battery(level: Int, status: Int) = context.battery(level, status)

    @Test fun theBatteryIsToldInNumbers() {
        battery(80, BatteryManager.BATTERY_STATUS_DISCHARGING)
        assertEquals("""{"ok":true,"percent":80,"charging":false}""", call("battery.show"))
        assertEquals(ChatCard.Status(StatusKind.BATTERY, "80 %", null, .8f), cards().single())
    }

    @Test fun theTimeLeftIsADurationNotASentence() {
        battery(80, BatteryManager.BATTERY_STATUS_DISCHARGING)
        context.drain(hours = 3.5)
        assertEquals("""{"ok":true,"percent":80,"charging":false,"time_until_empty_estimate":"PT3H30M"}""", call("battery.show"))
    }

    /** At the charger the time is another one: the model must not take it for how long the battery lasts. */
    @Test fun theTimeUntilFullHasItsOwnName() {
        battery(45, BatteryManager.BATTERY_STATUS_CHARGING)
        context.drain(hours = 3.5)
        context.charge(minutes = 80)
        assertEquals("""{"ok":true,"percent":45,"charging":true,"time_until_full":"PT1H20M"}""", call("battery.show"))
    }

    @Test fun aChargingBatterySaysSoInTheLanguageOfTheTurn() {
        battery(45, BatteryManager.BATTERY_STATUS_CHARGING)
        assertEquals(true, JSONObject(call("battery.show")).getBoolean("charging"))
        turn("en"); call("battery.show")
        assertEquals("charging", (cards().single() as ChatCard.Status).detail)
    }

    @Test fun aBatteryThatAndroidDoesNotReportIsUnavailable() {
        context.removeStickyBroadcast(Intent(Intent.ACTION_BATTERY_CHANGED))
        assertEquals("""{"ok":false,"error":"unavailable"}""", call("battery.show"))
        assertTrue(cards().isEmpty())
    }

    // flashlight

    @Test fun theFlashlightIsSwitchedOnAndOff() {
        context.flashlight()
        val camera = context.getSystemService(CameraManager::class.java)
        assertEquals("""{"ok":true}""", call("flashlight.set", "on" to true))
        assertTrue(shadowOf(camera).getTorchMode("0"))
        assertEquals("""{"ok":true}""", call("flashlight.set", "on" to false))
        assertEquals(false, shadowOf(camera).getTorchMode("0"))
        assertEquals(listOf(StatusKind.FLASHLIGHT_ON, StatusKind.FLASHLIGHT_OFF), cards().map { (it as ChatCard.Status).kind })
    }

    @Test fun aPhoneWithoutAFlashlightSaysSo() {
        assertEquals("""{"ok":false,"error":"unavailable"}""", call("flashlight.set", "on" to true))
        assertTrue(cards().isEmpty())
    }

    @Test @Config(shadows = [LockedCamera::class]) fun aFlashlightThatAndroidRefusesIsNotReportedAsOn() {
        context.flashlight()
        assertEquals("""{"ok":false,"error":"unavailable"}""", call("flashlight.set", "on" to true))
        assertTrue(cards().isEmpty())
    }

    // calculator

    @Test fun aCalculationComesWithWhatWasRead() {
        assertEquals("""{"ok":true,"expression":"3*(4+5)","result":"27"}""", call("calculator.compute", "expression" to "3 * (4 + 5)"))
        assertEquals(ChatCard.Status(StatusKind.CALCULATION, "27", "3*(4+5)"), cards().single())
        assertEquals("0,5", JSONObject(call("calculator.compute", "expression" to "1/2")).getString("result"))
        turn("en")
        assertEquals("0.5", JSONObject(call("calculator.compute", "expression" to "1/2")).getString("result"))
    }

    @Test fun whatHasNoResultFails() {
        for (nonsense in listOf("5/0", "5 + * 3", "(2+3", "7")) assertEquals(nonsense, """{"ok":false,"error":"failed"}""", call("calculator.compute", "expression" to nonsense))
        assertTrue(cards().isEmpty())
    }

    // opening an app

    private fun opened(): String? = shadowOf(context).nextStartedActivity?.component?.packageName

    @Test fun anAppIsOpenedAndItsCardIsThereAtOnce() {
        context.install("Kamera", "example.camera")
        assertEquals("""{"ok":true,"app":"Kamera"}""", call("app.open", "app" to "kamera"))
        assertEquals("example.camera", opened())
        assertEquals(listOf(ChatCard.OpenedApp("Kamera", "example.camera", null)), left)
        assertEquals(left, cards())
    }

    @Test fun aNameThatFitsSeveralIsGivenBackAndEachChoiceOpensItsApp() {
        context.install("Notizen Eins", "example.notes.one"); context.install("Notizen Zwei", "example.notes.two"); context.install("Kamera", "example.camera")
        assertEquals("""{"ok":false,"error":"ambiguous","choices":["Notizen Eins","Notizen Zwei"]}""", call("app.open", "app" to "Notizen"))
        assertNull(opened()); assertTrue(left.isEmpty())
        assertEquals(listOf("example.notes.one", "example.notes.two"), (cards().single() as ChatCard.Apps).items.map { it.packageName })
        // nothing remembers the question: another phone object, as after a restart, opens the choice as well
        for ((choice, pkg) in listOf("notizen zwei" to "example.notes.two", "Notizen Eins" to "example.notes.one")) {
            assertEquals(true, JSONObject(HostActions(context).call("app.open", JSONObject().put("app", choice).toString())).getBoolean("ok"))
            assertEquals(pkg, opened())
        }
    }

    @Test fun twoAppsWithTheSameNameCanStillBeToldApart() {
        context.install("Kalender", "example.calendar.a"); context.install("Kalender", "example.calendar.b")
        val names = InstalledApps(context).find("Kalender")
        assertEquals(listOf("example.calendar.a", "example.calendar.b"), names.map { it.packageName })
        assertEquals("""{"ok":false,"error":"ambiguous","choices":["Kalender 1","Kalender 2"]}""", call("app.open", "app" to "Kalender"))
        for (app in names) {
            assertEquals("""{"ok":true,"app":"Kalender"}""", call("app.open", "app" to app.choice))
            assertEquals(app.packageName, opened())
        }
    }

    /** The core takes at most 60 characters, so the names are cut and only the number at the end tells them apart. */
    @Test fun appsWithVeryLongNamesCanBeToldApartToo() {
        val long = "Beispiel ".repeat(8)
        context.install(long + "Eins", "example.long.one"); context.install(long + "Zwei", "example.long.two")
        val choices = JSONObject(call("app.open", "app" to long.trim())).getJSONArray("choices").let { c -> List(c.length()) { c.getString(it) } }
        assertTrue("$choices", choices.size == 2 && choices.all { it.length <= 60 })
        assertEquals(setOf("example.long.one", "example.long.two"), choices.map { call("app.open", "app" to it); opened() }.toSet())
    }

    @Test fun anAppNobodyKnowsIsNotFound() {
        context.install("Kamera", "example.camera")
        assertEquals("""{"ok":false,"error":"not_found"}""", call("app.open", "app" to "Xylophon"))
        assertTrue(cards().isEmpty())
    }

    @Test fun anAppThatAndroidDoesNotOpenIsNotReportedAsOpen() {
        context.install("Kamera", "example.camera")
        val refusing = object : ContextWrapper(context) { override fun startActivity(intent: Intent): Unit = throw SecurityException("not now") }
        val result = runBlocking { AppOpen(refusing, InstalledApps(context)).run(HostArgs(JSONObject().put("app", "Kamera"), Locale.GERMAN)) }
        assertEquals("""{"ok":false,"error":"unavailable"}""", result.json().toString())
        assertTrue(result.cards.isEmpty())
    }
}

/** Another app holds the camera: Android does not switch the light. */
@Implements(CameraManager::class)
class LockedCamera : ShadowCameraManager() {
    @Implementation override fun setTorchMode(cameraId: String, enabled: Boolean): Unit = throw IllegalArgumentException("camera in use")
}
