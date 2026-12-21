package app.iris.skills

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.iris.assistant.Assistant
import app.iris.assistant.Reply
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A yes to one online lookup service covers that service only (CLAUDE.md: every online feature names its service). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class OnlineConsentTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val prefs = context.getSharedPreferences("iris-online", Context.MODE_PRIVATE)

    @Before fun clean() { prefs.edit().clear().commit() }

    @Test fun aYesForLyricsDoesNotAllowTranslation() {
        OnlineConsent.set(context, OnlineService.LYRICS, true)
        assertTrue(OnlineConsent.allowed(context, OnlineService.LYRICS))
        assertFalse(OnlineConsent.allowed(context, OnlineService.TRANSLATION))
    }

    @Test fun theFormerSharedSwitchGrantsNothingAndGoesWithTheNextAnswer() {
        prefs.edit().putBoolean("lookups", true).commit()
        OnlineService.entries.forEach { assertFalse(it.name, OnlineConsent.allowed(context, it)) }
        OnlineConsent.set(context, OnlineService.TRANSLATION, false)
        assertFalse(prefs.contains("lookups"))
    }

    @Test fun aTranslationAsksForItsOwnServiceAfterAYesForLyrics() {
        java.util.Locale.setDefault(java.util.Locale.GERMAN)
        app.iris.core.CoreBridge.reset()
        OnlineConsent.set(context, OnlineService.LYRICS, true)
        val assistant = Assistant(context)
        val asked = say(assistant, "Übersetze guten Morgen ins Englische")
        assertTrue(asked.text + " | " + assistant.lastLogNote(), asked.text.contains("lingva.ml"))
        say(assistant, "Nein")
        assertFalse(OnlineConsent.allowed(context, OnlineService.TRANSLATION))
    }

    private fun say(assistant: Assistant, text: String): Reply {
        val out = java.util.concurrent.atomic.AtomicReference<Reply>()
        val t = Thread { out.set(runBlocking { assistant.respond(text) }) }
        t.start()
        val end = System.currentTimeMillis() + 30_000
        while (t.isAlive && System.currentTimeMillis() < end) { org.robolectric.shadows.ShadowLooper.idleMainLooper(50, java.util.concurrent.TimeUnit.MILLISECONDS); t.join(10) }
        return out.get() ?: Reply("<<TIMEOUT>>")
    }
}
