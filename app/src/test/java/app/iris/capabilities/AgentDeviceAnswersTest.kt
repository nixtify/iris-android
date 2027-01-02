package app.iris.capabilities

import android.app.SearchManager
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import app.iris.assistant.Assistant
import app.iris.assistant.ChatCard
import app.iris.assistant.Conversation
import app.iris.assistant.DeviceAnswers
import app.iris.assistant.Reply
import app.iris.assistant.TurnLog
import app.iris.core.CoreBridge
import app.iris.ui.say
import com.anisync.android.data.AppSettings
import java.util.Locale
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.stypox.dicio.iris.agent.PersonaDefaults
import org.stypox.dicio.iris.agent.Situation

/** The same things without the model: a spoken sentence, the real network, and the answer the phone gives itself. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = HiltTestApp::class)
class AgentDeviceAnswersTest {
    private val context = ApplicationProvider.getApplicationContext<HiltTestApp>()
    private lateinit var assistant: Assistant

    @Before fun begin() { CoreBridge.reset(); phone(Locale.GERMAN) }
    @After fun end() = CoreBridge.reset()

    private fun phone(locale: Locale) { Locale.setDefault(locale); assistant = Assistant(context) }
    private fun opened(): String? = shadowOf(context).nextStartedActivity?.component?.packageName

    /** What is said, whether it is also written below the card, and the card. */
    private fun check(expected: String, quiet: Boolean, title: String?, reply: Reply) {
        assertEquals(assistant.lastLogNote(), expected, reply.text)
        assertEquals(quiet, reply.quiet)
        assertEquals(title, (reply.card as ChatCard.Status?)?.title)
    }

    /** How long it lasts is only a guess, so it is told to whoever asks for it and to nobody else. */
    @Test fun theBattery() {
        context.battery(80, BatteryManager.BATTERY_STATUS_DISCHARGING)
        check("Der Akku steht bei 80 Prozent und lädt nicht. Wie lange der Akku noch hält, sagt Android mir gerade nicht.", false, "80 %", assistant.say("Wie lange hält der Akku noch?"))
        context.drain(hours = 3.5)
        check("Der Akku steht bei 80 Prozent und lädt nicht.", true, "80 %", assistant.say("Akkustand"))
        for (how in listOf("Wie lange hält der Akku noch?", "Reicht der Akku noch bis heute Abend?"))
            check("Der Akku steht bei 80 Prozent und lädt nicht. Beim jetzigen Verbrauch sind das etwa 3 Std. 30 Min. Das ist nur eine grobe Schätzung und ändert sich, je nachdem was du machst.",
                false, "80 %", assistant.say(how))
        context.battery(45, BatteryManager.BATTERY_STATUS_CHARGING); context.charge(minutes = 80)
        check("Der Akku steht bei 45 Prozent und lädt.", true, "45 %", assistant.say("Akkustand"))
        phone(Locale.ENGLISH)
        check("The battery is at 45 percent and charging.", true, "45 %", assistant.say("What is my battery level?"))
        check("The battery is at 45 percent and charging. Fully charged in about 1 h 20 min.", false, "45 %", assistant.say("How long until my phone is charged?"))
    }

    @Test fun theFlashlight() {
        check("Dieses Handy hat keine Taschenlampe, die ich erreichen kann.", false, null, assistant.say("Taschenlampe an"))
        context.flashlight()
        val on = assistant.say("Taschenlampe an")
        assertTrue(on.text, on.text in PersonaDefaults.pack("de").responses.getValue(Situation.FLASHLIGHT_ON))
        check(on.spoken!!, true, on.text, on)
    }

    @Test @Config(shadows = [LockedCamera::class]) fun aFlashlightThatAndroidRefusesIsSaidToBeRefused() {
        context.flashlight()
        check("Android hat das Schalten der Taschenlampe nicht erlaubt.", false, null, assistant.say("Taschenlampe an"))
    }

    @Test fun theCalculator() {
        check("5*7 = 35", true, "35", assistant.say("Was ist 5 mal 7?"))
        check("1/3 = 0,33333333 (gerundet)", true, "0,33333333", assistant.say("Was ist 1 geteilt durch 3?"))
    }

    @Test fun openingAnAppAsksWhichOneAndTakesTheAnswer() {
        context.install("Galerie Eins", "example.gallery.one"); context.install("Galerie Zwei", "example.gallery.two")
        val which = assistant.say("Öffne Galerie")
        assertEquals("Welche App meinst du? 1. Galerie Zwei, 2. Galerie Eins", which.text)
        assertEquals(2, (which.card as ChatCard.Apps).items.size)
        assertNull(opened())
        val open = assistant.say("Die zweite")
        assertEquals("example.gallery.one", opened())
        assertTrue(open.text, open.text in listOf("Ich öffne Galerie Eins.", "Okay, Galerie Eins.", "Klar, Galerie Eins kommt."))
        assertEquals("", open.spoken)
        assertEquals("Eine App wie \"Xylophon\" finde ich nicht.", assistant.say("Öffne Xylophon").text)
    }

    /** Two apps with the same name are told apart by a number, and a third one shifts the numbers. */
    @Test fun theChosenAppOpensAlthoughAnotherOneCameInBetween() {
        context.install("Galerie", "example.gallery.b"); context.install("Galerie", "example.gallery.c")
        val offered = (assistant.say("Öffne Galerie").card as ChatCard.Apps).items.map { it.packageName }
        context.install("Galerie", "example.gallery.a")
        val open = assistant.say("Die zweite")
        assertEquals(offered[1], opened())
        assertEquals(offered[1], (open.card as ChatCard.OpenedApp).packageName)
    }

    @Test fun noOtherAppOpensWhenTheChosenOneIsGone() {
        context.install("Galerie Eins", "example.gallery.one"); context.install("Galerie Zwei", "example.gallery.two")
        val gone = (assistant.say("Öffne Galerie").card as ChatCard.Apps).items.first()
        shadowOf(context.packageManager).deletePackage(gone.packageName)
        val open = assistant.say("Die erste")
        assertNull(opened())
        assertEquals(false, open.ok)
        assertEquals("${gone.name} ließ sich nicht öffnen.", open.text)
    }

    /** Asked only for the level, the card says it all. */
    @Test fun theBatteryLevelAlone() {
        context.battery(80, BatteryManager.BATTERY_STATUS_DISCHARGING); context.drain(hours = 3.5)
        val answers = DeviceAnswers(context, Conversation(AppSettings(context)), TurnLog(context), MutableSharedFlow())
        val reply = runBlocking { answers.battery(howLong = false, Locale.GERMAN) }
        check("Der Akku steht bei 80 Prozent und lädt nicht.", true, "80 %", reply)
        assertEquals(reply.text, reply.spoken)
    }

    @Test fun musicIsSentAndNotCalledPlaying() {
        val sent = "Medienbefehl gesendet. Der Player bestätigt die Ausführung nicht."
        for (command in listOf("Musik pausieren", "Nächstes Lied")) assertEquals(assistant.lastLogNote(), sent, assistant.say(command).text)
        assertNull(shadowOf(context).nextStartedActivity)
        assertEquals("Deine Musik-App wurde gebeten, \"Beispielband\" abzuspielen. Sie entscheidet, was sie findet.", assistant.say("Spiele Beispielband").text)
        assertEquals("Beispielband", shadowOf(context).nextStartedActivity.getStringExtra(SearchManager.QUERY))
    }

    @Test fun aPlaceIsShownOnTheMapOrThereIsNoMap() {
        val open = assistant.say("Navigiere mich zum Hauptbahnhof")
        assertTrue(open.text, open.text in listOf("Ich suche Hauptbahnhof in deiner Karten-App.", "Okay, Hauptbahnhof wird auf der Karte geöffnet."))
        assertEquals("geo:0,0?q=Hauptbahnhof", shadowOf(context).nextStartedActivity.dataString)
        shadowOf(context).checkActivities(true)
        val none = assistant.say("Navigiere mich zum Hauptbahnhof")
        assertEquals("Ich habe keine Karten-App gefunden.", none.text)
        assertEquals(false, none.ok)
    }

    /** Where Android tells the state it is told, otherwise the page opens; that something was switched is never said. */
    @Test fun aSystemSettingIsToldOrItsPageOpens() {
        @Suppress("DEPRECATION") context.getSystemService(WifiManager::class.java).isWifiEnabled = true
        assertEquals("WLAN ist an.", assistant.say("Ist WLAN an?").text)
        assertNull(shadowOf(context).nextStartedActivity)
        val bluetooth = assistant.say("Öffne die Bluetooth-Einstellungen")
        assertTrue(bluetooth.text, bluetooth.text in PersonaDefaults.pack("de").responses.getValue(Situation.SYSTEM_PANEL).map { it.replace("{setting}", "Bluetooth") })
        assertEquals(Settings.ACTION_BLUETOOTH_SETTINGS, shadowOf(context).nextStartedActivity.action)
    }

    @Test fun aJokeCanBeAskedForInTheOtherLanguage() {
        for ((sentence, lang) in listOf("Erzähl mir einen Witz" to "de", "Erzähl mir einen Witz auf Englisch" to "en")) {
            val joke = assistant.say(sentence).text
            assertTrue(joke, joke in PersonaDefaults.pack(lang).responses.getValue(Situation.SMALLTALK_JOKE))
        }
    }
}
