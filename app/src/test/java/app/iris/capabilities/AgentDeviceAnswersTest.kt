package app.iris.capabilities

import android.os.BatteryManager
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

/** The same four things without the model: a spoken sentence, the real network, and the answer the phone gives itself. */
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

    /** The network of today reads every question about the battery as one about how long it lasts. */
    @Test fun theBattery() {
        val unknown = "Wie lange der Akku noch hält, sagt Android mir gerade nicht."
        context.battery(80, BatteryManager.BATTERY_STATUS_DISCHARGING)
        check("Der Akku steht bei 80 Prozent. $unknown", false, "80 %", assistant.say("Akkustand"))
        context.drain(hours = 3.5)
        check("Der Akku steht bei 80 Prozent. Beim jetzigen Verbrauch sind das etwa 3 Std. 30 Min. Das ist nur eine grobe Schätzung und ändert sich, je nachdem was du machst.",
            false, "80 %", assistant.say("Wie lange hält der Akku noch?"))
        context.battery(45, BatteryManager.BATTERY_STATUS_CHARGING)
        check("Der Akku steht bei 45 Prozent und lädt. $unknown", false, "45 %", assistant.say("Akkustand"))
        phone(Locale.ENGLISH)
        check("The battery is at 45 percent and charging. Android does not tell me right now how long the battery will last.", false, "45 %", assistant.say("What is my battery level?"))
    }

    @Test fun theFlashlight() {
        check("Dieses Handy hat keine Taschenlampe, die ich erreichen kann.", false, null, assistant.say("Taschenlampe an"))
        context.flashlight()
        val on = assistant.say("Taschenlampe an")
        assertTrue(on.text, on.text in PersonaDefaults.pack("de").responses.getValue(Situation.FLASHLIGHT_ON))
        check(on.spoken!!, true, on.text, on)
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
        check("Der Akku steht bei 80 Prozent.", true, "80 %", reply)
        assertEquals(reply.text, reply.spoken)
    }
}
