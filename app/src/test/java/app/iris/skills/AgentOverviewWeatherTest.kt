package app.iris.skills

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.stypox.dicio.iris.nlu.DateSlot
import org.stypox.dicio.iris.nlu.IntentKind
import org.stypox.dicio.iris.nlu.Period
import org.stypox.dicio.iris.nlu.RoutedIntent
import org.stypox.dicio.iris.weather.BreezyHour
import org.stypox.dicio.iris.weather.BreezyPlace
import org.stypox.dicio.iris.weather.WeatherStore

/** The temperature in the overview is the one there is now, and what stands in for it says so. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AgentOverviewWeatherTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val service = WeatherService(context)
    private val today = LocalDate.now()

    /** 1° to 24° today and 2° to 12° tomorrow, with [current] kelvin measured [hoursAgo]. */
    private fun send(current: Double?, hoursAgo: Int = 0, range: Boolean = true) {
        WeatherStore.setEnabled(context, true)
        val sunrise = { day: LocalDate -> day.atTime(7, 0).atZone(ZoneId.systemDefault()).toEpochSecond() }
        val place = JSONObject().put("location", "Musterstadt").put("timestamp", System.currentTimeMillis() / 1000 - hoursAgo * 3600).put("currentConditionCode", 800)
            .put("sunRise", sunrise(today)).apply { if (range) put("todayMinTemp", 274.15).put("todayMaxTemp", 297.15) }
            .put("forecasts", JSONArray().put(JSONObject().put("sunRise", sunrise(today.plusDays(1))).put("minTemp", 275.15).put("maxTemp", 285.15).put("conditionCode", 501)))
        current?.let { place.put("currentTemp", it) }
        WeatherStore.prefs(context).edit().putString("payload", JSONArray().put(place).toString()).commit()
    }

    private fun weather() = service.today(Locale.GERMAN)!!

    @Test fun todayIsWhatItIsNowAndTheRangeStaysBesideIt() {
        send(current = 282.15)
        assertEquals("9° 1° / 24°", weather().run { "$temperature $range" })
        assertEquals("tomorrow has no now", "12°", service.card(RoutedIntent(IntentKind.WEATHER, DateSlot(today.plusDays(1), Period.DAY)), Locale.GERMAN)!!.temperature)
    }

    @Test fun withoutATemperatureForNowItIsTheRangeAndNotTheHighest() {
        send(current = null)
        assertEquals("1° / 24° null true", weather().run { "$temperature $range $temperatureIsRange" })
    }

    @Test fun anOldMeasurementIsTheRangeTooAndStandsOnlyWhereThereIsNone() {
        send(current = 297.15, hoursAgo = 4)
        assertEquals("1° / 24°", weather().temperature)
        send(current = 297.15, hoursAgo = 4, range = false)
        assertEquals("24° false", weather().run { "$temperature $temperatureIsRange" })
    }

    @Test fun anOldMeasurementGivesWayToTheForecastForThisHour() {
        val sent = 1_700_000_000L
        val hours = (0L..5L).map { BreezyHour(sent + it * 3600, 290.0 - it, null, null) }
        fun at(minutes: Long, hourly: List<BreezyHour> = hours, measured: Double? = 297.15) =
            service.temperatureNow(BreezyPlace("Musterstadt", sent, measured, null, null, emptyList(), hourly), Instant.ofEpochSecond(sent + minutes * 60))
        assertEquals("just measured", 297.15, at(59)!!, 0.0)
        assertEquals("the hour it is", 286.0, at(4 * 60 + 30)!!, 0.0)
        assertEquals("what was measured hours ago is not now", null, at(4 * 60, emptyList()))
        assertEquals(null, at(4 * 60, emptyList(), null))
    }
}
