package app.iris.today

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.os.SystemClock
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import app.iris.assistant.ChatCard
import app.iris.capabilities.task.TaskShow
import app.iris.local.EntryKind
import app.iris.local.LocalStore
import app.iris.skills.CalDavTasks
import app.iris.skills.WeatherService
import java.time.Instant
import java.util.Locale
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import org.stypox.dicio.iris.classic.AlarmActions
import org.stypox.dicio.iris.untis.UntisPrefs
import org.stypox.dicio.iris.weather.WeatherStore

/** The weather of today, or why there is none although it is switched on. */
data class DayWeather(val card: ChatCard.Weather?, val notice: WeatherService.Notice?, val hourly: ChatCard.WeatherHourly? = null)

/** What Today needs from the phone besides the model's lookups. */
internal interface DayPhone {
    /** The parts no server and no other app is asked for. Null for a part that has a [Lookup]. */
    fun own(part: Part): List<DayEntry>?
    /** Whether a timer of Iris keeps Android from saying what [part] is. */
    fun behindTimer(part: Part): Boolean = false
    fun weather(locale: Locale): DayWeather
    /** Tells whenever [part] may have changed, but nothing at the beginning. */
    fun changes(part: Part): Flow<Unit>
    val weatherChanges: Flow<Unit>
    /** The clock was set, the zone is another one, or a new day has begun. */
    val clockChanges: Flow<Unit>
    /** How often [part] may be asked for; null when it stays on the phone. Parts from one server share one. */
    fun pace(part: Part): Pace?
}

internal class AndroidDayPhone(private val context: Context) : DayPhone {
    // One for as long as the app runs: they remember when the servers were last asked.
    private val school = Pace(30.minutes, { UntisPrefs.login(context) }, SystemClock::elapsedRealtime)
    private val taskServer = Pace(10.minutes, { CalDavTasks(context).login }, SystemClock::elapsedRealtime)

    override fun own(part: Part): List<DayEntry>? = when (part) {
        Part.TIMERS -> local(part, EntryKind.TIMER)
        Part.REMINDERS -> local(part, EntryKind.REMINDER)
        Part.ALARM -> listOfNotNull(AlarmActions(context).nextAlarm()?.let { DayEntry(part, "", Time.At(it.toInstant())) })
        Part.LESSONS, Part.EVENTS, Part.TASKS, Part.HOMEWORK -> null
    }

    override fun behindTimer(part: Part) = part == Part.ALARM && AlarmActions(context).nextHidden

    private fun local(part: Part, kind: EntryKind) =
        LocalStore(context).all(kind).filter { it.rings }.map { DayEntry(part, it.title, Time.At(Instant.ofEpochMilli(it.dueAt!!))) }

    override fun weather(locale: Locale): DayWeather = WeatherService(context).run { today(locale).let { DayWeather(it, if (it == null) notice() else null, if (it == null) null else hourly(locale)) } }

    override fun changes(part: Part): Flow<Unit> = when (part) {
        Part.TIMERS, Part.REMINDERS -> LocalStore.changes.drop(1).map { }
        Part.ALARM -> merge(broadcasts(AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED), clockChanges)
        Part.EVENTS -> merge(calendar(), clockChanges)
        Part.TASKS -> clockChanges
        Part.LESSONS, Part.HOMEWORK -> emptyFlow()
    }

    override val weatherChanges: Flow<Unit> get() = merge(WeatherStore.changes(context), clockChanges)
    override val clockChanges: Flow<Unit> get() = broadcasts(Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_DATE_CHANGED)

    override fun pace(part: Part): Pace? = when (part) {
        Part.LESSONS, Part.HOMEWORK -> school
        Part.TASKS -> taskServer.takeUnless { TaskShow.fromApp(context) }
        else -> null
    }

    private fun broadcasts(vararg actions: String): Flow<Unit> = callbackFlow {
        val receiver = object : BroadcastReceiver() { override fun onReceive(context: Context, intent: Intent) { trySend(Unit) } }
        ContextCompat.registerReceiver(context, receiver, IntentFilter().apply { actions.forEach(::addAction) }, ContextCompat.RECEIVER_NOT_EXPORTED)
        awaitClose { context.unregisterReceiver(receiver) }
    }

    /** Needs no permission to listen; what changed is read with it. */
    private fun calendar(): Flow<Unit> = callbackFlow {
        val observer = object : ContentObserver(null) { override fun onChange(selfChange: Boolean) { trySend(Unit) } }
        val watching = runCatching { context.contentResolver.registerContentObserver(CalendarContract.CONTENT_URI, true, observer) }.isSuccess
        awaitClose { if (watching) context.contentResolver.unregisterContentObserver(observer) }
    }
}
