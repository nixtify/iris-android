package app.iris.today

import app.iris.capabilities.Capabilities
import app.iris.log.IrisLog
import java.time.Clock
import java.time.Duration
import java.time.LocalDate
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** The day as it is shown, seen at one moment. [asking]: the parts that are being read again because the user wanted it. */
data class DayNow(val date: LocalDate, val weather: DayWeather?, val next: UpNext, val whole: WholeDay = WholeDay(), val asking: Set<Part> = emptySet())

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
    private val asking = MutableStateFlow<Set<Part>>(emptySet())
    /** What the user wants read again. Nobody hears it while the part is being read anyway. */
    private val again = MutableSharedFlow<Part>()

    /** [today] at this moment, again whenever that is something else. Null until all is read that lies on the phone itself. */
    val now: Flow<DayNow?> = combine(_today, weather, asking, phone.clockChanges.onStart { emit(Unit) }) { today, weather, asking, _ -> Triple(today, weather, asking) }
        .transformLatest { (today, weather, asking) ->
            if (weather == null || !today.readFor(LocalDate.now(clock), OnThePhone)) { emit(null); return@transformLatest }
            while (true) {
                val at = clock.instant(); val zone = clock.zone
                emit(DayNow(at.atZone(zone).toLocalDate(), weather, UpNext.of(today, at, zone), WholeDay.of(today, at, zone), asking))
                // a clock may be a moment behind the time that was waited
                delay(Duration.between(at, UpNext.changesAt(today, at, zone)).toMillis() + 1)
            }
        }.distinctUntilChanged()

    /** Reads everything once and then what changes, until it is cancelled. For as long as the day is on the screen. */
    suspend fun follow(): Unit = coroutineScope {
        asking.value = emptySet()
        launch { phone.weatherChanges.onStart { emit(Unit) }.conflate().collect { weather.value = withContext(Dispatchers.IO) { guarded("weather") { phone.weather(locale()) } } ?: weather.value ?: DayWeather(null, null) } }
        val (near, far) = Part.entries.partition { phone.pace(it) == null }
        for (part in near) launch {
            val lookup = Lookup.entries.find { it.part == part }
            merge(phone.changes(part), again.filter { it == part }.map { }).onStart { emit(Unit) }.conflate().collect {
                if (lookup != null) ask(lookup)
                else withContext(Dispatchers.IO) { guarded(part.name) { phone.own(part).orEmpty() } }.let { read -> put(part) { if (read == null) it.missed() else Reading.Known(read, clock.instant()) } }
                asking.update { it - part }
            }
        }
        for ((pace, parts) in far.groupBy { phone.pace(it)!! }) launch { atPace(Lookup.entries.filter { it.part in parts }, pace) }
    }

    /** Reads [part] again now, because the user does not want to wait for it. While it is being read already, that is the answer. */
    suspend fun retry(part: Part) { asking.update { it + part }; again.emit(part) }

    /**
     * What one server knows, one after the other: every question is a login, and when the first is refused, the others would only be more
     * failed attempts.
     */
    private suspend fun atPace(lookups: List<Lookup>, pace: Pace) {
        fun refused(lookup: Lookup) = put(lookup.part) { Reading.Unreadable(Reading.Why.NO_ACCESS, it.known()) }
        while (true) {
            val wait = pace.wait() ?: return lookups.forEach(::refused)
            withTimeoutOrNull(wait) { again.first { part -> lookups.any { it.part == part } } }
            pace.asks()
            work.launch {
                for (lookup in lookups) if (pace.wait() == null) refused(lookup) else ask(lookup)
                pace.heard(lookups.none { (_today.value[it.part] as? Reading.Unreadable)?.why == Reading.Why.NOT_REACHED })
                asking.update { it - lookups.map(Lookup::part).toSet() }
            }.join()
        }
    }

    private suspend fun ask(lookup: Lookup) {
        val day = LocalDate.now(clock)
        val until = _today.value[lookup.part]
        val reading = guarded(lookup.action) { lookup.reading(capabilities().run(lookup.action, lookup.args(day, locale())), until, day, clock.instant(), clock.zone) }
        put(lookup.part) { reading ?: it.missed() }
    }

    private fun Reading.missed() = Reading.Unreadable(Reading.Why.NOT_REACHED, known())

    /**
     * What [read] gives, or null when it fails. The day is read whenever the app opens, so an error that got through would end the app
     * every time. Only its kind is noted: its message may quote an entry.
     */
    private inline fun <T : Any> guarded(what: String, read: () -> T): T? = try { read() } catch (e: CancellationException) { throw e } catch (e: Exception) {
        IrisLog.w("Today", "$what could not be read: ${e.javaClass.simpleName}")
        null
    }

    private fun put(part: Part, reading: (Reading) -> Reading) = _today.update { it.with(part, reading(it[part])) }

    private companion object {
        /** Read in no time. The day waits for them, so that it appears once and not in pieces; servers may come later. */
        val OnThePhone = listOf(Part.EVENTS, Part.REMINDERS, Part.TIMERS, Part.ALARM)
    }
}
