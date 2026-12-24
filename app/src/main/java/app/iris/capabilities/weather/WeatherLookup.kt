package app.iris.capabilities.weather

import android.content.Context
import app.iris.capabilities.Capability
import app.iris.capabilities.HostArgs
import app.iris.capabilities.HostResult
import app.iris.capabilities.json
import app.iris.capabilities.known
import app.iris.skills.WeatherService
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Clock
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit
import java.util.Locale
import javax.inject.Inject
import org.json.JSONObject
import org.stypox.dicio.iris.nlu.DateSlot
import org.stypox.dicio.iris.nlu.IntentKind
import org.stypox.dicio.iris.nlu.RoutedIntent

/** A question to what the weather app shared with Iris. Nothing is asked online. */
internal abstract class WeatherLookup(context: Context) : Capability {
    protected val weather = WeatherService(context)
    final override val endsWithTurn = true

    protected fun question(day: LocalDate?, place: String?) = RoutedIntent(IntentKind.WEATHER, day?.let { DateSlot(it) }, place)

    /** With the reason (not connected, no place, data too old): only the user can do something about it, in the weather app or the settings. */
    protected fun none(day: LocalDate?, place: String?, locale: Locale): HostResult =
        HostResult.Failed(if (weather.unknownPlace(place)) HostResult.Code.NOT_FOUND else HostResult.Code.UNAVAILABLE, message = weather.answer(question(day, place), locale))
}

/** The weather of one day, or of this moment when no day is named. */
internal class WeatherShow @Inject constructor(@ApplicationContext context: Context, private val clock: Clock) : WeatherLookup(context) {
    override val action = "weather.show"

    override suspend fun run(args: HostArgs): HostResult {
        val day = args.date("date"); val place = args.text("place")
        val card = weather.card(question(day, place), args.locale) ?: return none(day, place, args.locale)
        return HostResult.Ok(card.data(day ?: LocalDate.now(clock)), listOf(card))
    }
}

/** The coming days. */
internal class WeatherForecast @Inject constructor(@ApplicationContext context: Context) : WeatherLookup(context) {
    override val action = "weather.forecast"

    override suspend fun run(args: HostArgs): HostResult {
        val place = args.text("place")
        val forecast = weather.forecast(place, args.int("days", 7), args.locale) ?: return none(null, place, args.locale)
        val data = JSONObject().put("place", forecast.place).put("unit", forecast.unit).put("days", forecast.days.json {
            JSONObject().put("date", it.date.toString()).put("condition", it.condition).known("low", it.low).known("high", it.high).known("rain_chance", it.rain)
        })
        return HostResult.Ok(data, listOfNotNull(weather.week(question(null, place), "week", args.locale).card))
    }
}

/** The coming hours at the user's place, beginning with the one that is running. */
internal class WeatherHourly @Inject constructor(@ApplicationContext context: Context, private val clock: Clock) : WeatherLookup(context) {
    override val action = "weather.hourly"

    override suspend fun run(args: HostArgs): HostResult {
        val hours = args.int("hours", 12)
        // the chart needs two points; the model gets as many hours as it asked for
        val card = weather.hourly(args.locale, hours.coerceIn(2, 24), ZonedDateTime.now(clock)) ?: return none(null, null, args.locale)
        val data = JSONObject().put("place", card.city).put("unit", card.unit).put("hours", card.points.take(hours).json {
            JSONObject().put("time", it.at.truncatedTo(ChronoUnit.MINUTES).toString()).put("temperature", it.temperature)
                .put("condition", it.kind.name.lowercase(Locale.ROOT)).known("rain_chance", it.rain)
        })
        return HostResult.Ok(data, listOf(card))
    }
}
