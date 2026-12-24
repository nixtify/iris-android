package app.iris.agent.host

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.iris.assistant.ChatCard
import app.iris.capabilities.HiltTestApp
import app.iris.skills.FavoritesService
import app.iris.skills.OnlineConsent
import app.iris.skills.OnlineLookup
import app.iris.skills.OnlineService
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import org.json.JSONArray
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
import org.stypox.dicio.iris.memory.MemoryStore
import org.stypox.dicio.iris.shortcuts.UserAction
import org.stypox.dicio.iris.shortcuts.UserActionType
import org.stypox.dicio.iris.weather.WeatherStore

/** What the phone answers the model: the actions of the core's modules, in the contract's shapes, from several threads. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = HiltTestApp::class)
class AgentHostActionsTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val actions = HostActions(context)
    private val seen = Collections.synchronizedList(mutableListOf<String?>())
    private val left = mutableListOf<ChatCard>()
    private val zone = ZoneId.systemDefault()
    private val today = LocalDate.now()

    @Before fun begin() {
        context.getSharedPreferences("iris-online", Context.MODE_PRIVATE).edit().clear().commit()
        MemoryStore.clear(context); MemoryStore.setUseMemory(context, true)
        actions.turn = HostTurn(context, "de", object : TurnView {
            override fun status(text: String?) { seen += text }
            override fun leaving(card: ChatCard) { left += card }
        })
    }

    @After fun end() { OnlineLookup.networkForTests = null }

    private fun call(action: String, vararg args: Pair<String, Any>) = JSONObject(actions.call(action, JSONObject(mapOf(*args)).toString()))
    private fun JSONObject.strings(name: String) = getJSONArray(name).let { a -> List(a.length()) { a.getString(it) } }

    @Test fun anUnknownActionAndUnusableArgumentsAreAnErrorNotACrash() {
        assertEquals("""{"ok":false,"error":"unavailable"}""", actions.call("teapot.brew", "{}"))
        assertEquals("failed", call("app.open").getString("error"))
        for (action in listOf("app.open", "favorite.run")) assertEquals("failed", JSONObject(actions.call(action, "not json")).getString("error"))
        assertEquals("""{"ok":false,"error":"unavailable"}""", actions.prepare("teapot.brew", "{}"))
        assertEquals("in doubt nothing happens", """{"ok":false,"error":"failed"}""", actions.prepare("favorite.run", "not json"))
    }

    @Test fun twoLookupsAtTheSameTimeBothAnswer() {
        val both = CountDownLatch(2)
        var together = true
        val day = today.plusDays(1)
        FakeCalendar({ both.countDown(); if (!both.await(5, TimeUnit.SECONDS)) together = false }, FakeCalendar.event("Zahnarzt", day, 9, 10)).install(context)
        val answers = Collections.synchronizedMap(mutableMapOf<String, JSONObject>())
        listOf("calendar.show", "calendar.next").map { name -> thread { answers[name] = if (name == "calendar.show") call(name, "date" to day.toString()) else call(name) } }.forEach { it.join(20_000) }
        assertTrue("the calls ran one after the other", together)
        assertEquals("Zahnarzt", answers.getValue("calendar.show").getJSONArray("events").getJSONObject(0).getString("title"))
        assertEquals("Zahnarzt", answers.getValue("calendar.next").getJSONObject("event").getString("title"))
        assertEquals(listOf<String?>("Kalender", "Kalender"), seen)
    }

    @Test fun appointmentsFollowTheContract() {
        assertEquals("""{"ok":false,"error":"denied"}""", actions.call("calendar.show", "{}"))
        val utc = today.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        FakeCalendar({}, FakeCalendar.Event("Ausflug", utc, utc + 86_400_000, allDay = true), FakeCalendar.event("", today, 23, 24)).install(context)
        val events = call("calendar.show").getJSONArray("events")
        assertEquals("""{"date":"$today","all_day":true,"start":null,"end":null,"title":"Ausflug"}""", events.getJSONObject(0).toString())
        assertEquals("""{"date":"$today","all_day":false,"start":"23:00","end":"00:00","title":"Ohne Titel","end_date":"${today.plusDays(1)}"}""", events.getJSONObject(1).toString())
        assertTrue(actions.turn.cards().single() is ChatCard.Agenda)
    }

    @Test fun theWeatherComesAsNumbersWithDates() {
        assertEquals("unavailable", call("weather.forecast").getString("error"))
        WeatherStore.setEnabled(context, true)
        val noon = { d: LocalDate -> d.atTime(7, 0).atZone(zone).toEpochSecond() }
        val forecast = JSONArray((1L..3L).map { JSONObject().put("sunRise", noon(today.plusDays(it))).put("minTemp", 274.15).put("maxTemp", 280.65).put("conditionCode", 501).put("precipProbability", 70) })
        WeatherStore.prefs(context).edit().putString("payload", JSONArray().put(JSONObject().put("location", "Musterstadt").put("timestamp", System.currentTimeMillis() / 1000)
            .put("currentTemp", 278.15).put("currentConditionCode", 800).put("sunRise", noon(today)).put("todayMinTemp", 273.15).put("todayMaxTemp", 279.15).put("forecasts", forecast)).toString()).commit()
        val week = call("weather.forecast", "days" to 3)
        assertEquals("Musterstadt °C", week.getString("place") + " " + week.getString("unit"))
        assertEquals(3, week.getJSONArray("days").length())
        assertEquals("""{"date":"${today.plusDays(1)}","condition":"Regen","low":1,"high":8,"rain_chance":70}""", week.getJSONArray("days").getJSONObject(1).toString())
        val tomorrow = call("weather.show", "date" to today.plusDays(1).toString())
        assertEquals("1° 8° 70", "${tomorrow["low"]} ${tomorrow["high"]} ${tomorrow["rain_chance"]}")
        assertEquals("not_found", call("weather.show", "place" to "Anderswo").getString("error"))
        assertEquals(listOf(ChatCard.WeatherWeek::class, ChatCard.Weather::class), actions.turn.cards().map { it::class })
    }

    @Test fun aFavoriteMarkedAskFirstWaitsForAYes() {
        val favorites = FavoritesService(context)
        favorites.save(UserAction("a", "Vereinsseite", listOf("vereinsseite"), UserActionType.OPEN_URL, "https://example.org/", confirm = true))
        favorites.save(UserAction("b", "Kantine", listOf("kantine"), UserActionType.OPEN_URL, "https://example.com/", confirm = false))
        assertEquals("""{"ask":true,"args":{"name":"Vereinsseite"}}""", actions.prepare("favorite.run", """{"name":"Vereinsseite"}"""))
        assertEquals("""{"ask":false}""", actions.prepare("favorite.run", """{"name":"Kantine"}"""))
        assertEquals("""{"name":"Kantine","kind":"link"}""", call("favorite.list").getJSONArray("favorites").let { a -> List(a.length()) { a[it].toString() } }.single { "Kantine" in it })
        assertEquals("Kantine", call("favorite.run", "name" to "Kantine").getString("name"))
        assertEquals("https://example.com/", shadowOf(context).nextStartedActivity.dataString)
    }

    @Test fun lyricsNeedAYesForTheirOwnServiceAndTheTextStaysOnThePhone() {
        val hosts = mutableListOf<String>()
        OnlineLookup.networkForTests = { url ->
            hosts += url.host
            if (url.encodedPath.endsWith("embed.js")) """document.write(JSON.parse('<div class="rg_embed_body">Erste Zeile<br>Zweite Zeile</div>'))"""
            else """{"response":{"sections":[{"hits":[{"result":{"id":7,"title":"Beispiellied","primary_artist":{"name":"Die Muster"}}}]}]}}"""
        }
        OnlineConsent.set(context, OnlineService.TRANSLATION, true)
        assertEquals("""{"ask":true,"consent":"genius.com"}""", actions.prepare("lyrics.show", """{"song":"Beispiellied"}"""))
        assertEquals("without the yes", "denied", call("lyrics.show", "song" to "Beispiellied").getString("error"))
        assertEquals("a yes to another service", "denied", JSONObject(actions.call("lyrics.show", """{"song":"Beispiellied"}""", "lingva.ml")).getString("error"))
        assertTrue("$hosts", hosts.isEmpty() && !OnlineConsent.allowed(context, OnlineService.LYRICS))
        OnlineConsent.set(context, OnlineService.LYRICS, true)
        assertEquals("""{"ask":false}""", actions.prepare("lyrics.show", """{"song":"Beispiellied"}"""))
        assertEquals("""{"ok":true,"found":true,"title":"Beispiellied","artist":"Die Muster"}""", call("lyrics.show", "song" to "Beispiellied").toString())
        assertEquals(setOf("genius.com"), hosts.toSet())
        assertEquals("Erste Zeile\nZweite Zeile", (actions.turn.cards().single() as ChatCard.Lyrics).text)
    }

    @Test fun theMemoryIsReadAndChangedOnlyWhileItIsUsed() {
        call("memory.remember", "fact" to "Lieblingsfarbe ist Grün"); call("memory.remember", "fact" to "Lieblingsessen ist Pizza")
        assertEquals(2, call("memory.recall").strings("facts").size)
        val several = call("memory.forget", "fact" to "Lieblings")
        assertEquals("ambiguous", several.getString("error"))
        assertEquals("""{"ok":true,"fact":"Lieblingsessen ist Pizza"}""", call("memory.forget", "fact" to several.strings("choices").first { "Pizza" in it }).toString())
        assertTrue(call("memory.recall").strings("facts").single().contains("Grün"))
        MemoryStore.setUseMemory(context, false)
        listOf("memory.recall", "memory.remember", "memory.forget").forEach { assertEquals(it, "unavailable", call(it, "fact" to "x").getString("error")) }
    }

    @Test fun aFactWithAColonReplacesNothingAndCanBeForgottenAgain() {
        MemoryStore.add(context, "name: Ada")
        call("memory.remember", "fact" to "name: Kater der Nachbarin"); call("memory.remember", "fact" to "Zahnarzt ist Dr. Muster")
        assertEquals(listOf("Ada", "name: Kater der Nachbarin", "Zahnarzt ist Dr. Muster"), call("memory.recall").strings("facts"))
        assertTrue(call("memory.forget", "fact" to "name: Kater der Nachbarin").getBoolean("ok"))
        assertEquals(listOf("Ada", "Zahnarzt ist Dr. Muster"), call("memory.recall").strings("facts"))
    }

    @Test fun aFactThatCannotBeKeptIsAnErrorAndCostsNoOtherOne() {
        assertEquals("""{"ok":false,"error":"too_long","max":140}""", call("memory.remember", "fact" to "x".repeat(141)).toString())
        repeat(40) { assertTrue(call("memory.remember", "fact" to "Fakt $it").getBoolean("ok")) }
        assertEquals("""{"ok":false,"error":"full"}""", call("memory.remember", "fact" to "Einer zu viel").toString())
        assertEquals(List(40) { "Fakt $it" }, call("memory.recall").strings("facts"))
    }

    @Test fun whatIsNotSetUpSaysSo() {
        assertEquals("unavailable", call("school.timetable").getString("error"))
        assertTrue(call("school.timetable").getString("message").contains("Untis"))
        assertEquals("unavailable", call("anime.airing").getString("error"))
        assertEquals("no_app", call("anime.refresh").getString("error"))
        assertEquals("unavailable", call("task.show").getString("error"))
        assertEquals("unavailable", call("research.ask", "question" to "Wie hoch ist der höchste Berg?").getString("error"))
        assertEquals("denied", call("call.start", "contact" to "Oma").getString("error"))
        // each step in a word, and none for what the app has no word for
        assertEquals(listOf("Stundenplan", "Stundenplan", "Anime", "Anime", "Aufgaben", "Recherche", null), seen)
    }
}
