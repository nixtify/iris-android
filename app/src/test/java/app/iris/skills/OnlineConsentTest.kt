package app.iris.skills

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.iris.assistant.Assistant
import app.iris.assistant.Reply
import kotlinx.coroutines.runBlocking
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

/** A yes to one online lookup service covers that service only (CLAUDE.md: every online feature names its service). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class OnlineConsentTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val prefs = context.getSharedPreferences("iris-online", Context.MODE_PRIVATE)

    @Before fun clean() { prefs.edit().clear().commit() }
    @After fun network() { OnlineLookup.networkForTests = null }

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
        assertTrue(asked.text + " | " + assistant.lastLogNote(), asked.text.contains("den Text an lingva.ml, das ihn an Google Translate weiterreicht"))
        say(assistant, "Nein")
        assertFalse(OnlineConsent.allowed(context, OnlineService.TRANSLATION))
    }

    @Test fun theEnglishQuestionNamesWhoGetsTheTextToo() {
        app.iris.core.CoreBridge.reset()
        val assistant = Assistant(context)
        val asked = say(assistant, "Translate good morning into German")
        assertTrue(asked.text + " | " + assistant.lastLogNote(), asked.text.contains("the text to lingva.ml, which passes it on to Google Translate"))
    }

    @Test fun theSwitchForTranslationNamesBothReceivers() {
        val service = OnlineService.TRANSLATION
        listOf(java.util.Locale.ENGLISH, java.util.Locale.GERMAN).forEach { locale ->
            val config = android.content.res.Configuration(context.resources.configuration).apply { setLocale(locale) }
            val text = context.createConfigurationContext(config).getString(com.anisync.android.R.string.services_lookup_translation_desc, service.host, service.passesTo)
            assertTrue(text, text.contains("lingva.ml") && text.contains("Google Translate"))
        }
    }

    @Test fun aYesAllowsAndReachesOnlyTheServiceThatWasNamed() {
        java.util.Locale.setDefault(java.util.Locale.GERMAN)
        app.iris.core.CoreBridge.reset()
        val asked = mutableListOf<okhttp3.HttpUrl>()
        OnlineLookup.networkForTests = { url -> asked += url; """{"translation":"good morning"}""" }
        val assistant = Assistant(context)
        assertTrue(say(assistant, "Übersetze guten Morgen ins Englische").text.contains("lingva.ml"))
        assertTrue("nothing goes out before the answer", asked.isEmpty())
        val reply = say(assistant, "Ja")
        assertTrue(reply.text, reply.text.contains("good morning"))
        assertEquals(listOf("https://lingva.ml/api/v1/auto/en/guten%20morgen"), asked.map { it.toString().lowercase() })
        assertTrue(OnlineConsent.allowed(context, OnlineService.TRANSLATION))
        assertFalse(OnlineConsent.allowed(context, OnlineService.LYRICS))
    }

    @Test fun theLookupItselfSendsNothingWithoutConsent() {
        var sent = 0
        OnlineLookup.networkForTests = { sent++; "{}" }
        OnlineConsent.set(context, OnlineService.LYRICS, true)
        assertNull(runBlocking { OnlineLookup.translate(context, "guten Morgen", "auto", "en") })
        assertEquals(0, sent)
        OnlineConsent.set(context, OnlineService.LYRICS, false)
        assertEquals(OnlineLookup.LyricsSearch.Unreachable, runBlocking { OnlineLookup.lyrics(context, "Beispiellied") })
        assertEquals(0, sent)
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
