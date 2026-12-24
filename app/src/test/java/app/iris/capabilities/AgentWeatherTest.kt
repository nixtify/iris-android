package app.iris.capabilities

import androidx.test.core.app.ApplicationProvider
import app.iris.assistant.ChatCard
import app.iris.capabilities.weather.WeatherForecast
import app.iris.capabilities.weather.WeatherHourly
import app.iris.capabilities.weather.WeatherShow
import app.iris.skills.WeatherService
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.stypox.dicio.iris.weather.WeatherStore

/** The weather as the model gets it: numbers with their dates, and why there are none. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = HiltTestApp::class)
class AgentWeatherTest {
    private val context = ApplicationProvider.getApplicationContext<HiltTestApp>()
    private val zone = ZoneId.systemDefault()
    private val today = LocalDate.now()
    private val evening = LocalDateTime.of(2026, 11, 18, 22, 40)
    private val show = WeatherShow(context, PhoneClock)
    private val forecast = WeatherForecast(context)

    @Before fun begin() { WeatherStore.setEnabled(context, true) }

    private fun LocalDateTime.seconds() = atZone(zone).toEpochSecond()

    /** What the weather app shared at [at]: [days] rainy days after that one, and [hours] hours that get one degree colder each. */
    private fun shared(at: LocalDateTime, days: Int = 0, hours: Int = 0, vararg names: String = arrayOf("Musterstadt")) {
        val coming = JSONArray((1L..days).map { JSONObject().put("sunRise", at.toLocalDate().plusDays(it).atTime(7, 0).seconds()).put("minTemp", 274.15).put("maxTemp", 280.65).put("conditionCode", 501).put("precipProbability", 70) })
        val hourly = JSONArray((0L until hours).map { JSONObject().put("timestamp", at.withMinute(0).plusHours(it).seconds()).put("temp", 283.15 - it).put("conditionCode", 800).put("precipProbability", 10) })
        WeatherStore.prefs(context).edit().putString("payload", JSONArray(names.map { name ->
            JSONObject().put("location", name).put("timestamp", at.seconds()).put("currentTemp", 278.15).put("currentConditionCode", 800)
                .put("sunRise", at.toLocalDate().atTime(7, 0).seconds()).put("todayMinTemp", 273.15).put("todayMaxTemp", 279.15).put("forecasts", coming).put("hourly", hourly)
        }).toString()).commit()
    }

    private fun HostResult.data() = (this as HostResult.Ok).data
    private fun message(result: HostResult): String = (result as HostResult.Failed).message.orEmpty()

    @Test fun oneDayIsToldInNumbers() {
        shared(LocalDateTime.now(), days = 2)
        assertEquals("""{"ok":true,"place":"Musterstadt","date":"$today","condition":"Klar","temperature":"5°","low":"0°","high":"6°","rain_chance":null}""", show.said())
        assertEquals("""{"ok":true,"place":"Musterstadt","date":"${today.plusDays(1)}","condition":"Regen","temperature":"8°","low":"1°","high":"8°","rain_chance":70}""",
            show.said("date" to "${today.plusDays(1)}", "place" to "Musterstadt"))
        assertTrue(show.ask().cards.single() is ChatCard.Weather)
    }

    @Test fun severalDaysComeWithTheirDates() {
        shared(LocalDateTime.now(), days = 3)
        val result = forecast.ask("days" to 3)
        assertEquals("Musterstadt °C", result.data().getString("place") + " " + result.data().getString("unit"))
        assertEquals("""[{"date":"$today","condition":"Klar","low":0,"high":6,"rain_chance":null},{"date":"${today.plusDays(1)}","condition":"Regen","low":1,"high":8,"rain_chance":70},{"date":"${today.plusDays(2)}","condition":"Regen","low":1,"high":8,"rain_chance":70}]""",
            result.data().getJSONArray("days").toString())
        assertTrue(result.cards.single() is ChatCard.WeatherWeek)
    }

    /** From 22:40 on, six hours: those after midnight belong to the next day, on the card only the time stands. */
    @Test fun theHoursPastMidnightHaveTheNextDay() {
        shared(evening, hours = 9)
        val result = WeatherHourly(context, clockAt(evening)).ask("hours" to 6)
        assertEquals(listOf("2026-11-18T22:00", "2026-11-18T23:00", "2026-11-19T00:00", "2026-11-19T01:00", "2026-11-19T02:00", "2026-11-19T03:00"),
            result.data().getJSONArray("hours").objects().map { it.getString("time") })
        assertEquals("""{"time":"2026-11-19T00:00","temperature":8,"condition":"sun","rain_chance":10}""", result.data().getJSONArray("hours").getJSONObject(2).toString())
        assertEquals(listOf("22:00", "23:00", "00:00", "01:00", "02:00", "03:00"), (result.cards.single() as ChatCard.WeatherHourly).points.map { it.hour })
    }

    @Test fun oneHourIsOneHourAlthoughTheChartNeedsTwo() {
        shared(evening, hours = 9)
        val result = WeatherHourly(context, clockAt(evening)).ask("hours" to 1)
        assertEquals(1, result.data().getJSONArray("hours").length())
        assertEquals(2, (result.cards.single() as ChatCard.WeatherHourly).points.size)
    }

    @Test fun aPlaceTheWeatherAppDoesNotHaveIsNotFound() {
        shared(LocalDateTime.now(), days = 2)
        assertFails(HostResult.Code.NOT_FOUND, show.ask("place" to "Anderswo"))
        assertFails(HostResult.Code.NOT_FOUND, forecast.ask("place" to "Anderswo"))
    }

    /** Only the user can do something about these, so the reason goes with the error. */
    @Test fun withoutWeatherTheReasonIsTold() {
        val hourly = WeatherHourly(context, PhoneClock)
        val nothing = listOf(show.ask(), forecast.ask(), hourly.ask())
        shared(LocalDateTime.now().minusDays(20), days = 3, hours = 9)
        val old = listOf(show.ask(), forecast.ask(), hourly.ask())
        shared(LocalDateTime.now(), days = 3, hours = 9, "Musterstadt", "Beispielhausen")
        val twoPlaces = listOf(show.ask(), forecast.ask(), hourly.ask())
        for (results in listOf(nothing, old, twoPlaces)) results.forEach { assertFails(HostResult.Code.UNAVAILABLE, it); assertTrue(message(it).isNotBlank()); assertTrue(it.cards.isEmpty()) }
        assertEquals("three different reasons", 3, setOf(nothing, old, twoPlaces).map { message(it.first()) }.toSet().size)
        WeatherService(context).setDefaultCity("Beispielhausen")
        assertEquals("Beispielhausen", show.ask().data().getString("place"))
    }
}
