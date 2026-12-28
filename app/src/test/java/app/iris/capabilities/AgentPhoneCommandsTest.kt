package app.iris.capabilities

import android.Manifest
import android.app.SearchManager
import android.content.Intent
import android.media.AudioManager
import android.net.wifi.WifiManager
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.Settings
import android.view.KeyEvent
import androidx.test.core.app.ApplicationProvider
import app.iris.agent.host.FakeContacts
import app.iris.agent.host.HostActions
import app.iris.agent.host.HostTurn
import app.iris.agent.host.LineEnd
import java.util.Locale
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
import org.robolectric.shadows.ShadowContentResolver
import org.stypox.dicio.iris.agent.PersonaDefaults
import org.stypox.dicio.iris.agent.Situation
import org.stypox.dicio.iris.device.SystemPanel

/** Music, maps, system settings, calls and jokes, as the core calls them. What Iris hands to another app is never reported as done there. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = HiltTestApp::class)
class AgentPhoneCommandsTest {
    private val context = ApplicationProvider.getApplicationContext<HiltTestApp>()
    private val actions = HostActions(context)
    private val unavailable = """{"ok":false,"error":"unavailable"}"""

    @Before fun begin() = turn("de")

    private fun turn(lang: String) { actions.turn = HostTurn(context, lang) }
    private fun call(action: String, vararg args: Pair<String, Any>): String = actions.call(action, JSONObject(mapOf(*args)).toString())
    private fun started(): Intent? = shadowOf(context).nextStartedActivity
    /** From now on Android knows no app for anything. */
    private fun withoutApps() = shadowOf(context).checkActivities(true)

    @Test fun noneOfThemAsksFirst() {
        for (action in listOf("music.control", "navigation.start", "settings.open", "settings.state", "joke.tell")) assertEquals(action, """{"ask":false}""", actions.prepare(action, "{}"))
    }

    // music

    @Test fun aCommandGoesToThePlayerWhichConfirmsNothing() {
        val audio = shadowOf(context.getSystemService(AudioManager::class.java))
        val keys = mapOf("play" to KeyEvent.KEYCODE_MEDIA_PLAY, "pause" to KeyEvent.KEYCODE_MEDIA_PAUSE, "next" to KeyEvent.KEYCODE_MEDIA_NEXT, "previous" to KeyEvent.KEYCODE_MEDIA_PREVIOUS)
        for ((command, key) in keys) {
            audio.clearDispatchedMediaKeyEvents()
            assertEquals("""{"ok":true,"confirmed":false}""", call("music.control", "action" to command))
            assertEquals(command, listOf(key, key), audio.dispatchedMediaKeyEvents.map { it.keyCode })
        }
        assertEquals(unavailable, call("music.control", "action" to "shuffle"))
    }

    @Test fun musicIsSearchedInTheMusicApp() {
        assertEquals("""{"ok":true,"confirmed":false}""", call("music.control", "action" to "play", "query" to "Beispielband"))
        started()!!.let { assertEquals(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH, it.action); assertEquals("Beispielband", it.getStringExtra(SearchManager.QUERY)) }
        withoutApps()
        assertEquals(unavailable, call("music.control", "action" to "play", "query" to "Beispielband"))
    }

    // maps

    @Test fun aPlaceIsShownInTheMapsApp() {
        assertEquals("""{"ok":true}""", call("navigation.start", "place" to "Musterstraße 5 & Hof"))
        assertEquals("geo:0,0?q=Musterstra%C3%9Fe%205%20%26%20Hof", started()!!.dataString)
        withoutApps()
        assertEquals(unavailable, call("navigation.start", "place" to "Musterstraße 5"))
    }

    // system settings

    @Test fun everyPanelOfTheContractOpensAndNothingIsSaidAboutItsState() {
        val panels = java.io.File("../core/modules/settings/module.toml").readText().split("[[action]]").single { "settings.open" in it }
            .substringAfter("values = [").substringBefore("]").split(",").map { it.trim(' ', '"') }
        assertEquals(SystemPanel.entries.map { it.name.lowercase(Locale.ROOT) }.toSet(), panels.toSet())
        for (panel in panels) {
            assertEquals(panel, """{"ok":true}""", call("settings.open", "panel" to panel))
            assertTrue(panel, started()!!.action!!.startsWith("android.settings."))
        }
        assertEquals(unavailable, call("settings.open", "panel" to "toaster")); assertNull(started())
        withoutApps()
        assertEquals(unavailable, call("settings.open", "panel" to "wifi"))
    }

    @Test fun aStateIsReadWhereAndroidLetsIt() {
        @Suppress("DEPRECATION") context.getSystemService(WifiManager::class.java).isWifiEnabled = true
        assertEquals("""{"ok":true,"on":true}""", call("settings.state", "panel" to "wifi"))
        @Suppress("DEPRECATION") context.getSystemService(WifiManager::class.java).isWifiEnabled = false
        assertEquals("""{"ok":true,"on":false}""", call("settings.state", "panel" to "wifi"))
        Settings.Global.putInt(context.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 1)
        assertEquals("""{"ok":true,"on":true}""", call("settings.state", "panel" to "airplane"))
        assertEquals("not known is not off", unavailable, call("settings.state", "panel" to "nfc"))
        assertNull("looking opens nothing", started())
    }

    // jokes

    @Test fun aJokeIsInTheLanguageOfTheTurn() {
        for (lang in listOf("de", "en")) {
            turn(lang)
            assertTrue(JSONObject(call("joke.tell")).getString("text") in PersonaDefaults.pack(lang).responses.getValue(Situation.SMALLTALK_JOKE))
        }
    }

    /** "Navigate home and turn the torch on": the map covers the chat, which ends the turn, and the torch is still asked for. */
    @Test fun whatWasAskedForTogetherGoesOnBehindTheMap() {
        context.flashlight()
        for (leaving in listOf("navigation.start" to ("place" to "Musterstraße 5"), "settings.open" to ("panel" to "wifi"))) {
            turn("de")
            call(leaving.first, leaving.second)
            actions.turn.end = LineEnd().apply { covered() }; actions.turn.stop()
            assertEquals(leaving.first, """{"ok":true}""", call("flashlight.set", "on" to true))
        }
    }

    // a call

    /** Neither the call nor the dialer opened: nothing is under way that "undo" could mean. */
    @Test fun aCallNoAppTakesWasNotMade() {
        shadowOf(context).grantPermissions(Manifest.permission.READ_CONTACTS)
        ShadowContentResolver.registerProviderInternal(ContactsContract.AUTHORITY, FakeContacts(Triple("Anna Muster", "0151 5551234", ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE)))
        withoutApps()
        assertEquals(unavailable, call("call.start", "contact" to "Anna Muster"))
    }
}
