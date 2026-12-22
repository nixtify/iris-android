package app.iris.agent.host

import android.Manifest
import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.provider.CalendarContract
import androidx.test.core.app.ApplicationProvider
import app.iris.assistant.ChatCard
import app.iris.skills.FavoritesService
import app.iris.skills.OnlineConsent
import app.iris.skills.OnlineLookup
import app.iris.skills.OnlineService
import java.io.File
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver
import org.stypox.dicio.iris.memory.MemoryStore
import org.stypox.dicio.iris.shortcuts.UserAction
import org.stypox.dicio.iris.shortcuts.UserActionType
import org.stypox.dicio.iris.weather.WeatherStore

/** What the phone answers the model: the actions of the core's modules, in the contract's shapes, from several threads. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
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

    @Test fun everyPhoneActionOfTheCoreIsThereAndNoOther() {
        val block = Regex("^id = \"([a-z_.]+)\"$|^exec = \"([a-z]+)\"", RegexOption.MULTILINE)
        val core = File("../core/modules").walk().filter { it.name == "module.toml" }.flatMap { file ->
            block.findAll(file.readText()).toList().zipWithNext().filter { (id, exec) -> id.groupValues[1].contains('.') && exec.groupValues[2] == "host" }.map { it.first.groupValues[1] }
        }.toSortedSet()
        assertTrue("$core", core.size > 30)
        assertEquals(core, actions.ids.toSortedSet())
    }

    @Test fun anUnknownActionAndUnusableArgumentsAreAnErrorNotACrash() {
        assertEquals("""{"ok":false,"error":"unknown_action"}""", actions.call("teapot.brew", "{}"))
        assertEquals("failed", call("app.open").getString("error"))
        assertEquals("failed", JSONObject(actions.call("app.open", "not json")).getString("error"))
        assertFalse(actions.asksFirst("teapot.brew", "{}"))
        assertTrue("in doubt the user is asked", actions.asksFirst("favorite.run", "not json"))
    }

    @Test fun twoLookupsAtTheSameTimeBothAnswer() {
        val both = CountDownLatch(2)
        var together = true
        val day = today.plusDays(1)
        calendar(FakeCalendar({ both.countDown(); if (!both.await(5, TimeUnit.SECONDS)) together = false }, event("Zahnarzt", day, 9, 10)))
        val answers = Collections.synchronizedMap(mutableMapOf<String, JSONObject>())
        listOf("calendar.show", "calendar.next").map { name -> thread { answers[name] = if (name == "calendar.show") call(name, "date" to day.toString()) else call(name) } }.forEach { it.join(20_000) }
        assertTrue("the calls ran one after the other", together)
        assertEquals("Zahnarzt", answers.getValue("calendar.show").getJSONArray("events").getJSONObject(0).getString("title"))
        assertEquals("Zahnarzt", answers.getValue("calendar.next").getJSONObject("event").getString("title"))
        // the status line stays until the last of them is done
        assertNull(seen.last()); assertEquals(1, seen.count { it == null })
    }

    @Test fun appointmentsFollowTheContract() {
        assertEquals("""{"ok":false,"error":"denied"}""", actions.call("calendar.show", "{}"))
        val utc = today.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        calendar(FakeCalendar({}, FakeCalendar.Event("Ausflug", utc, utc + 86_400_000, allDay = true), event("", today, 23, 24)))
        val events = call("calendar.show").getJSONArray("events")
        assertEquals("""{"date":"$today","all_day":true,"start":null,"end":null,"title":"Ausflug"}""", events.getJSONObject(0).toString())
        assertEquals("""{"date":"$today","all_day":false,"start":"23:00","end":"00:00","title":"Ohne Titel"}""", events.getJSONObject(1).toString())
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

    @Test fun aNameThatFitsSeveralAppsIsAskedBackAndTheChoiceOpens() {
        app("Notizen Eins", "example.notes.one"); app("Notizen Zwei", "example.notes.two"); app("Kamera", "example.camera")
        val first = call("app.open", "app" to "Notizen")
        assertEquals("ambiguous", first.getString("error"))
        assertEquals(setOf("Notizen Eins", "Notizen Zwei"), first.strings("choices").toSet())
        assertNull(shadowOf(context).nextStartedActivity)
        assertEquals("""{"ok":true,"app":"Notizen Zwei"}""", actions.call("app.open", """{"app":"notizen zwei"}"""))
        assertEquals("example.notes.two", shadowOf(context).nextStartedActivity.component?.packageName)
        assertEquals("example.notes.two", (left.single() as ChatCard.OpenedApp).packageName)
        assertEquals("not_found", call("app.open", "app" to "Xylophon").getString("error"))
    }

    @Test fun aFavoriteMarkedAskFirstWaitsForAYes() {
        val favorites = FavoritesService(context)
        favorites.save(UserAction("a", "Vereinsseite", listOf("vereinsseite"), UserActionType.OPEN_URL, "https://example.org/", confirm = true))
        favorites.save(UserAction("b", "Kantine", listOf("kantine"), UserActionType.OPEN_URL, "https://example.com/", confirm = false))
        assertTrue(actions.asksFirst("favorite.run", """{"name":"Vereinsseite"}"""))
        assertFalse(actions.asksFirst("favorite.run", """{"name":"Kantine"}"""))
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
        assertTrue(actions.asksFirst("lyrics.show", """{"song":"Beispiellied"}"""))
        assertEquals("denied", call("lyrics.show", "song" to "Beispiellied").getString("error"))
        assertTrue("$hosts", hosts.isEmpty())
        OnlineConsent.set(context, OnlineService.LYRICS, true)
        assertFalse(actions.asksFirst("lyrics.show", """{"song":"Beispiellied"}"""))
        assertEquals("""{"ok":true,"found":true,"title":"Beispiellied","artist":"Die Muster"}""", call("lyrics.show", "song" to "Beispiellied").toString())
        assertEquals(setOf("genius.com"), hosts.toSet())
        assertEquals("Erste Zeile\nZweite Zeile", (actions.turn.cards().single() as ChatCard.Lyrics).text)
    }

    @Test fun theMemoryIsReadAndChangedOnlyWhileItIsUsed() {
        call("memory.remember", "fact" to "Lieblingsfarbe ist Grün"); call("memory.remember", "fact" to "Lieblingsessen ist Pizza")
        assertEquals(2, call("memory.recall").strings("facts").size)
        val several = call("memory.forget", "fact" to "Lieblings")
        assertEquals("ambiguous", several.getString("error"))
        assertEquals("""{"ok":true}""", call("memory.forget", "fact" to several.strings("choices").first { "Pizza" in it }).toString())
        assertTrue(call("memory.recall").strings("facts").single().contains("Grün"))
        MemoryStore.setUseMemory(context, false)
        listOf("memory.recall", "memory.remember", "memory.forget").forEach { assertEquals(it, "unavailable", call(it, "fact" to "x").getString("error")) }
    }

    @Test fun whatIsNotSetUpSaysSo() {
        assertEquals("unavailable", call("school.timetable").getString("error"))
        assertTrue(call("school.timetable").getString("message").contains("Untis"))
        assertEquals("unavailable", call("anime.airing").getString("error"))
        assertEquals("no_app", call("anime.refresh").getString("error"))
        assertEquals("unavailable", call("task.show").getString("error"))
        assertEquals("unavailable", call("research.ask", "question" to "Wie hoch ist der höchste Berg?").getString("error"))
        assertEquals("denied", call("call.start", "contact" to "Oma").getString("error"))
        assertNull(seen.last())
    }

    private fun event(title: String, day: LocalDate, from: Int, to: Int): FakeCalendar.Event {
        val start = day.atStartOfDay(zone)
        return FakeCalendar.Event(title, start.plusHours(from.toLong()).toInstant().toEpochMilli(), start.plusHours(to.toLong()).toInstant().toEpochMilli())
    }

    private fun calendar(provider: FakeCalendar) {
        shadowOf(context).grantPermissions(Manifest.permission.READ_CALENDAR)
        ShadowContentResolver.registerProviderInternal(CalendarContract.AUTHORITY, provider)
    }

    private fun app(label: String, pkg: String) {
        val packages = shadowOf(context.packageManager)
        val main = ComponentName(pkg, "$pkg.Main")
        val info = ApplicationInfo().apply { packageName = pkg; nonLocalizedLabel = label }
        packages.installPackage(PackageInfo().apply { packageName = pkg; applicationInfo = info })
        packages.addOrUpdateActivity(ActivityInfo().apply { packageName = pkg; name = main.className; nonLocalizedLabel = label; applicationInfo = info })
        packages.addIntentFilterForActivity(main, IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) })
    }
}
