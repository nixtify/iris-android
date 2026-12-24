package app.iris.agent.host

import android.Manifest
import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.provider.CalendarContract
import java.time.LocalDate
import java.time.ZoneId
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowContentResolver

/** A calendar provider with one visible calendar and the given appointments; [beforeEvents] runs whenever they are read. */
internal class FakeCalendar(private val beforeEvents: () -> Unit = {}, private vararg val events: Event) : ContentProvider() {
    data class Event(val title: String, val begin: Long, val end: Long, val allDay: Boolean = false)

    /** The phone's calendar from now on, with the permission to read it. */
    fun install(app: Application) {
        shadowOf(app).grantPermissions(Manifest.permission.READ_CALENDAR)
        ShadowContentResolver.registerProviderInternal(CalendarContract.AUTHORITY, this)
    }

    /** Whether the user sees any calendar on this phone. */
    var visible = true

    override fun onCreate() = true
    override fun query(uri: Uri, columns: Array<String>?, selection: String?, args: Array<String>?, sort: String?): Cursor {
        val rows = MatrixCursor(columns!!)
        if (uri.pathSegments.first() == "calendars") { if (visible) rows.addRow(arrayOf<Any>(1L, "Privat", 700)) }
        else {
            beforeEvents()
            events.forEach { rows.addRow(arrayOf<Any>(it.title, it.begin, it.end, if (it.allDay) 1 else 0, 1L)) }
        }
        return rows
    }
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun update(uri: Uri, values: ContentValues?, where: String?, args: Array<String>?) = 0
    override fun delete(uri: Uri, where: String?, args: Array<String>?) = 0

    companion object {
        /** An appointment from the full hour [from] to the full hour [to]. */
        fun event(title: String, day: LocalDate, from: Int, to: Int): Event {
            val start = day.atStartOfDay(ZoneId.systemDefault())
            return Event(title, start.plusHours(from.toLong()).toInstant().toEpochMilli(), start.plusHours(to.toLong()).toInstant().toEpochMilli())
        }
    }
}
