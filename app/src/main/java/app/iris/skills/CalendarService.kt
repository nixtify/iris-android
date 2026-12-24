package app.iris.skills

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.stypox.dicio.iris.calendar.CalendarDraft
import org.stypox.dicio.iris.calendar.CalendarStore
import org.stypox.dicio.iris.calendar.DeviceCalendar
import org.stypox.dicio.iris.calendar.DeviceEvent

/**
 * Reads and creates calendar entries through Android's calendar provider. A free day is only reported when the
 * provider really answered; an error is never turned into "nothing planned". Creating an entry always asks first
 * and is only called done after the provider returned exactly what was written.
 */
class CalendarService(private val context: Context) {
    private val store = CalendarStore(context)

    val canRead: Boolean get() = has(Manifest.permission.READ_CALENDAR)
    val canWrite: Boolean get() = has(Manifest.permission.WRITE_CALENDAR)
    private fun has(p: String) = ContextCompat.checkSelfPermission(context, p) == PackageManager.PERMISSION_GRANTED

    sealed interface Read {
        /** Sorted by their start; empty when the calendars really have nothing. [more]: there are others that were not read. */
        data class Events(val events: List<DeviceEvent>, val more: Boolean) : Read
        /** The permission to read is missing. */
        data object Denied : Read
        /** No calendar that can be read is visible on this phone. */
        data object NoCalendar : Read
    }

    /** The appointments from [day] on for [days] days. @throws Exception when Android's calendar does not answer. */
    suspend fun read(day: LocalDate, days: Int): Read {
        if (!canRead) return Read.Denied
        return withContext(Dispatchers.IO) {
            val calendars = store.calendars()
            if (calendars.isEmpty()) return@withContext Read.NoCalendar
            val found = store.events(day, days, calendars)
            Read.Events(found.take(CalendarStore.MOST).sortedBy { it.begin }, more = found.size > CalendarStore.MOST)
        }
    }

    suspend fun writableCalendars(): List<DeviceCalendar> = withContext(Dispatchers.IO) { store.calendars().filter { it.writable } }

    /** Writes [draft] and says so only if the provider returned exactly what was written. */
    suspend fun create(draft: CalendarDraft, calendar: DeviceCalendar, start: Instant): Boolean =
        try { withContext(Dispatchers.IO) { store.insert(draft, calendar, start) } } catch (_: Exception) { false }
}
