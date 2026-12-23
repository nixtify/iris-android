package app.iris.ui.today

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import app.iris.assistant.ChatCard
import app.iris.skills.Glance
import app.iris.skills.WeatherService
import kotlinx.coroutines.delay
import org.stypox.dicio.iris.overview.OverviewEvent

/** What the header says about the day at one moment. What could not be read is missing, never made up. */
@Immutable
data class Today(
    val date: String,
    val weather: ChatCard.Weather?,
    /** Why there is no weather although it is switched on. */
    val notice: WeatherService.Notice?,
    /** What is still to come today or going on now, at most [MOST_EVENTS]. */
    val events: List<OverviewEvent>,
    /** The calendar was read and has nothing at all today. */
    val nothingPlanned: Boolean,
    val alarm: String?,
    /** The one event for the collapsed bar: the next to begin, else one that is going on, else one for the whole day. */
    val next: OverviewEvent?,
) {
    /** Whether the bar has anything to say; a free day or a missing forecast is only told in the open header. */
    val hasLine: Boolean get() = weather != null || next != null

    companion object {
        const val MOST_EVENTS = 3

        /** Null when there is nothing to say about the day. */
        fun of(glance: Glance, now: Long): Today? {
            val all = glance.events
            if (glance.weather == null && glance.weatherNotice == null && all == null && glance.nextAlarm == null) return null
            val left = all.orEmpty().filter { it.allDay || it.end == null || it.end > now }
            val timed = left.filter { !it.allDay }
            return Today(
                date = glance.date,
                weather = glance.weather,
                notice = glance.weatherNotice.takeIf { glance.weather == null },
                // What has a time comes before what fills the whole day: it is what one can miss.
                events = (timed + left.filter { it.allDay }).take(MOST_EVENTS),
                nothingPlanned = all != null && all.isEmpty(),
                alarm = glance.nextAlarm,
                next = timed.firstOrNull { it.begin == null || it.begin > now } ?: left.firstOrNull { !it.allDay } ?: left.firstOrNull(),
            )
        }

        /** When what [glance] says about now is next out of date: an event begins or ends. */
        fun changesAt(glance: Glance, now: Long): Long? =
            glance.events.orEmpty().filter { !it.allDay }.flatMap { listOfNotNull(it.begin, it.end) }.filter { it > now }.minOrNull()
    }
}

/**
 * [glance] at this moment, renewed whenever one of its events begins or ends, and on every return to the app: while the phone
 * sleeps no waiting ends, and a day that was read again without a change is not new.
 */
@Composable
fun rememberToday(glance: Glance?, clock: () -> Long = System::currentTimeMillis): Today? {
    var now by remember(glance) { mutableLongStateOf(clock()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { now = clock() }
    LaunchedEffect(glance, now) {
        val next = glance?.let { Today.changesAt(it, now) } ?: return@LaunchedEffect
        delay(next - now)
        now = maxOf(next, clock())
    }
    return remember(glance, now) { glance?.let { Today.of(it, now) } }
}
