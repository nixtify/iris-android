package app.iris.today

import app.iris.capabilities.Capabilities
import java.time.Clock
import java.time.Duration
import java.time.LocalDate
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The day as it is shown: [today] seen at one moment. */
data class DayNow(val date: LocalDate, val weather: DayWeather?, val next: UpNext)

/**
 * Keeps [Today] up to date while someone looks at it. Every part is read on its own, so a slow server holds up nobody else, and nothing
 * is written down or told to the online AI.
 *
 * @param work outlives the screen: a question to a server is finished even when the user leaves, or it would be asked again right after.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class TodayReader(
    private val capabilities: () -> Capabilities,
    private val phone: DayPhone,
    private val clock: Clock,
    private val work: CoroutineScope,
    private val locale: () -> Locale = { if (Locale.getDefault().language == "de") Locale.GERMAN else Locale.ENGLISH },
) {
    private val _today = MutableStateFlow(Today())
    val today: StateFlow<Today> = _today
    private val weather = MutableStateFlow<DayWeather?>(null)

    /** [today] at this moment, again whenever that is something else. Null until all is read that lies on the phone itself. */
    val now: Flow<DayNow?> = combine(_today, weather, phone.clockChanges.onStart { emit(Unit) }) { today, weather, _ -> today to weather }
        .transformLatest { (today, weather) ->
            if (weather == null || OnThePhone.any { today[it] == Reading.Loading }) { emit(null); return@transformLatest }
            while (true) {
                val at = clock.instant(); val zone = clock.zone
                emit(DayNow(at.atZone(zone).toLocalDate(), weather, UpNext.of(today, at, zone)))
                // a clock may be a moment behind the time that was waited
                delay(Duration.between(at, UpNext.changesAt(today, at, zone)).toMillis() + 1)
            }
        }.distinctUntilChanged()

    /** Reads everything once and then what changes, until it is cancelled. For as long as the day is on the screen. */
    suspend fun follow(): Unit = coroutineScope {
        launch { phone.weatherChanges.onStart { emit(Unit) }.conflate().collect { weather.value = withContext(Dispatchers.IO) { phone.weather(locale()) } } }
        for (part in Part.entries) launch {
            val lookup = Lookup.entries.find { it.part == part }
            val pace = phone.pace(part)
            if (lookup != null && pace != null) atPace(lookup, pace)
            else phone.changes(part).onStart { emit(Unit) }.conflate().collect {
                if (lookup != null) ask(lookup) else withContext(Dispatchers.IO) { phone.own(part) }?.let { put(part) { _ -> Reading.Known(it, clock.instant()) } }
            }
        }
    }

    private suspend fun atPace(lookup: Lookup, pace: Pace) {
        while (true) {
            val wait = pace.wait()
            if (wait == null) { put(lookup.part) { Reading.Unreadable(Reading.Why.NO_ACCESS, it.known()) }; return }
            delay(wait)
            pace.asks()
            work.launch { ask(lookup) }.join()
        }
    }

    private suspend fun ask(lookup: Lookup) {
        val result = capabilities().run(lookup.action, lookup.args(LocalDate.now(clock), locale()))
        put(lookup.part) { until -> lookup.reading(result, until, clock.instant(), clock.zone) }
    }

    private fun put(part: Part, reading: (Reading) -> Reading) = _today.update { it.with(part, reading(it[part])) }

    private companion object {
        /** Read in no time. The day waits for them, so that it appears once and not in pieces; servers may come later. */
        val OnThePhone = listOf(Part.EVENTS, Part.REMINDERS, Part.TIMERS, Part.ALARM)
    }
}
