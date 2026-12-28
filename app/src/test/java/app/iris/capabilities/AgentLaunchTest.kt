package app.iris.capabilities

import android.content.ContextWrapper
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import app.iris.assistant.Assistant
import app.iris.assistant.ChatCard
import app.iris.capabilities.favorite.FavoriteList
import app.iris.capabilities.favorite.FavoriteRun
import app.iris.capabilities.lyrics.LyricsShow
import app.iris.capabilities.song.SongRecognize
import app.iris.core.CoreBridge
import app.iris.skills.FavoritesService
import app.iris.skills.OnlineConsent
import app.iris.skills.OnlineLookup
import app.iris.skills.OnlineService
import app.iris.ui.say
import java.util.Locale
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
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
import org.stypox.dicio.iris.shortcuts.UserAction
import org.stypox.dicio.iris.shortcuts.UserActionType

/** Favorites, song recognition and lyrics. Who is called is in `AgentConfirmedTargetsTest`. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = HiltTestApp::class)
class AgentLaunchTest {
    private val context = ApplicationProvider.getApplicationContext<HiltTestApp>()
    private val favorites = FavoritesService(context)

    @Before fun begin() { Locale.setDefault(Locale.GERMAN); CoreBridge.reset(); favorites.all().forEach { favorites.remove(it.id) } }
    @After fun end() { OnlineLookup.networkForTests = null; CoreBridge.reset() }

    private fun Capability.question(vararg args: Pair<String, Any>) = runBlocking { prepare(HostArgs(JSONObject(mapOf(*args)), Locale.GERMAN)) }.json().toString()
    private fun started() = shadowOf(context).nextStartedActivity

    // favorites

    private fun favorite(id: String, name: String, confirm: Boolean) =
        assertTrue(favorites.save(UserAction(id, name, listOf(name.lowercase()), UserActionType.OPEN_URL, "https://example.org/$id", confirm = confirm)))

    @Test fun noFavoritesIsAnAnswer() {
        val result = FavoriteList(context).ask()
        assertEquals("""{"ok":true,"favorites":[]}""", result.json().toString())
        assertTrue(result.cards.isEmpty())
    }

    @Test fun theFavoritesAreListedAndOpened() {
        favorite("a", "Kantine", confirm = false)
        assertEquals("""{"ok":true,"favorites":[{"name":"Kantine","kind":"link"}]}""", FavoriteList(context).said())
        val opened = FavoriteRun(context).ask("name" to "Kantine") as HostResult.Ok
        assertEquals("""{"ok":true,"name":"Kantine"}""", opened.json().toString())
        assertTrue("it covers the chat", opened.leaves)
        assertEquals(ChatCard.OpenedApp("Kantine", null, "https://example.org/a"), opened.cards.single())
        assertEquals("https://example.org/a", started().dataString)
        assertFails(HostResult.Code.NOT_FOUND, FavoriteRun(context).ask("name" to "Xylophon"))
        shadowOf(context).checkActivities(true)
        assertFails(HostResult.Code.UNAVAILABLE, FavoriteRun(context).ask("name" to "Kantine"))
    }

    @Test fun onlyTheFavoriteThatAsksFirstAsks() {
        favorite("a", "Kantine", confirm = false); favorite("b", "Vereinsseite", confirm = true)
        val expected = mapOf(
            "Kantine" to """{"ask":false}""",
            "Vereinsseite" to """{"ask":true,"args":{"name":"Vereinsseite"}}""",
            "Vereinseite" to """{"ask":true,"args":{"name":"Vereinsseite"}}""",   // the question has the real name
            "Xylophon" to """{"ok":false,"error":"not_found"}""",
        )
        assertEquals(expected, expected.mapValues { (name, _) -> FavoriteRun(context).question("name" to name) })
    }

    // the song that is playing

    @Test fun theAppThatListensIsOpened() {
        assertFails(HostResult.Code.UNAVAILABLE, SongRecognize(context).ask())
        context.install("Audile", "example.audile")
        val result = SongRecognize(context).ask() as HostResult.Ok
        assertEquals("""{"ok":true}""", result.json().toString())
        assertTrue(result.leaves)
        assertEquals(listOf(ChatCard.OpenedApp("Audile", "example.audile", null)), result.cards)
        assertEquals("example.audile", started().component?.packageName)
    }

    @Test fun anAppAndroidDoesNotStartDidNotListen() {
        context.install("Audile", "example.audile")
        val refusing = object : ContextWrapper(context) { override fun startActivity(intent: Intent): Unit = throw SecurityException("not now") }
        assertFails(HostResult.Code.UNAVAILABLE, SongRecognize(refusing).ask())
    }

    @Test fun withoutTheModelTheSameAppListens() {
        val assistant = Assistant(context)
        assertEquals("Iris erkennt Lieder nicht selbst. Dafür nutze ich die App Audile, die ist aber auf diesem Handy nicht installiert.", assistant.say("Erkenne das Lied").text)
        context.install("Audile", "example.audile")
        val reply = assistant.say("Erkenne das Lied")
        assertEquals("example.audile", started().component?.packageName)
        assertEquals(ChatCard.OpenedApp("Audile", "example.audile", null), reply.card)
    }

    // lyrics

    private val hit = """{"response":{"sections":[{"hits":[{"result":{"id":7,"title":"Beispiellied","primary_artist":{"name":"Die Muster"}}}]}]}}"""
    private val none = """{"response":{"sections":[{"hits":[]}]}}"""
    private val text = """document.write(JSON.parse('<div class="rg_embed_body">Erste Zeile<br>Zweite Zeile</div>'))"""
    /** genius.com answers the search and the request for the text; null is no answer. */
    private fun genius(search: String?, embed: String?, sent: MutableList<String> = mutableListOf()) {
        OnlineLookup.networkForTests = { url -> sent += url.host; if (url.encodedPath.endsWith("embed.js")) embed else search }
    }

    @Test fun withoutAYesNothingIsSent() {
        val sent = mutableListOf<String>(); genius(hit, text, sent)
        val lyrics = LyricsShow(context)
        OnlineConsent.set(context, OnlineService.TRANSLATION, true)
        assertEquals("""{"ask":true,"consent":"genius.com"}""", lyrics.question("song" to "Beispiellied"))
        assertFails(HostResult.Code.DENIED, lyrics.ask("song" to "Beispiellied"))
        assertTrue("$sent", sent.isEmpty())
        OnlineConsent.set(context, OnlineService.LYRICS, true)
        assertEquals("""{"ask":false}""", lyrics.question("song" to "Beispiellied"))
        val found = lyrics.ask("song" to "Beispiellied")
        assertEquals("the text stays on the phone", """{"ok":true,"found":true,"title":"Beispiellied","artist":"Die Muster"}""", found.json().toString())
        assertEquals("Erste Zeile\nZweite Zeile", (found.cards.single() as ChatCard.Lyrics).text)
        assertEquals(setOf("genius.com"), sent.toSet())
    }

    /** "There are none" may only be said when somebody looked. */
    @Test fun noLyricsAndNoAnswerAreTwoThings() {
        OnlineConsent.set(context, OnlineService.LYRICS, true)
        genius(none, null)
        assertEquals("""{"ok":true,"found":false}""", LyricsShow(context).said("song" to "Beispiellied"))
        for ((search, embed) in listOf(null to null, hit to null, "<html>" to null)) { genius(search, embed); assertFails(HostResult.Code.FAILED, LyricsShow(context).ask("song" to "Beispiellied")) }
    }

    @Test fun withoutTheModelTheAnswerSaysTheSame() {
        OnlineConsent.set(context, OnlineService.LYRICS, true)
        val assistant = Assistant(context); val ask = "Zeig mir den Songtext von Beispiellied"
        genius(hit, text)
        assistant.say(ask).let { assertEquals("Hier ist der Text von Beispiellied von Die Muster.", it.text); assertTrue(it.card is ChatCard.Lyrics) }
        genius(none, null)
        assistant.say(ask).let { assertTrue(it.text, it.text in listOf("Zu \"Beispiellied\" habe ich keinen Liedtext gefunden.", "Den Text von \"Beispiellied\" finde ich nicht.")); assertNull(it.card) }
        genius(null, null)
        assertEquals("An den Text von \"Beispiellied\" komme ich gerade nicht heran.", assistant.say(ask).text)
    }
}
