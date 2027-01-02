package app.iris.today

import app.iris.capabilities.Capabilities
import app.iris.log.IrisLog
import java.time.Clock
import java.time.Duration
import java.time.LocalDate
import java.util.Locale
import kotlin.time.Duration.Companion.ZERO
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
    /** What lies on the phone and is wanted again; the servers are asked for what is in [asking]. */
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
                else withContext(Dispatchers.IO) { guarded(part.name) { own(part) } }.let { read -> put(part) { read ?: it.missed() } }
                asking.update { it - part }
            }
        }
        for ((pace, parts) in far.groupBy { phone.pace(it)!! }) launch { atPace(Lookup.entries.filter { it.part in parts }, pace) }
    }

    /** Reads [part] again now, because the user does not want to wait for it. While it is being read already, that is the answer. */
    suspend fun retry(part: Part) { asking.update { it + part }; again.emit(part) }

    /**
     * What one server knows, one after the other: every question is a login, and when the first is refused, the others would only be more
     * failed attempts. The first also decides when to ask again by itself. What the user wants ([asking]) is asked in between, with what
     * else gave no answer, and stays wanted until it has been.
     */
    private suspend fun atPace(lookups: List<Lookup>, pace: Pace) {
        fun Set<Part>.ours() = lookups.filter { it.part in this }
        fun notReached(lookup: Lookup) = (_today.value[lookup.part] as? Reading.Unreadable)?.why == Reading.Why.NOT_REACHED
        fun answered(lookup: Lookup) = asking.update { it - lookup.part }
        fun refused(lookup: Lookup) { put(lookup.part) { Reading.Unreadable(Reading.Why.NO_ACCESS, it.known()) }; answered(lookup) }
        while (true) {
            val wait = pace.wait() ?: return lookups.forEach(::refused)
            withTimeoutOrNull(wait) { asking.first { it.ours().isNotEmpty() } }
            val wanted = asking.value.ours()
            val between = wanted.isNotEmpty() && pace.wait().let { it != null && it > ZERO }
            val round = if (between) lookups.filter { it in wanted || notReached(it) } else lookups
            pace.asks(between)
            work.launch {
                for (lookup in round) if (pace.wait() == null) refused(lookup) else { ask(lookup) { pace.wait() != null }; answered(lookup) }
                pace.heard(lookups.first() in round && !notReached(lookups.first()))
            }.join()
        }
    }

    /** @param mayAskAgain whether the one who was asked would still take another question. */
    private suspend fun ask(lookup: Lookup, mayAskAgain: () -> Boolean = { true }) {
        val day = LocalDate.now(clock)
        val until = _today.value[lookup.part]
        val reading = guarded(lookup.action) {
            val result = capabilities().run(lookup.action, lookup.args(day, locale()))
            val smaller = lookup.smaller(result, day, locale())?.takeIf { mayAskAgain() }
            lookup.reading(if (smaller == null) result else capabilities().run(lookup.action, smaller), until, day, clock.instant(), clock.zone)
        }
        put(lookup.part) { reading ?: it.missed() }
    }

    private fun own(part: Part): Reading =
        if (phone.behindTimer(part)) Reading.Unreadable(Reading.Why.BEHIND_TIMER) else Reading.Known(phone.own(part).orEmpty(), clock.instant())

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
