package app.iris.agent.host

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri

/** A calendar provider with one visible calendar and the given appointments; [beforeEvents] runs whenever they are read. */
internal class FakeCalendar(private val beforeEvents: () -> Unit = {}, private vararg val events: Event) : ContentProvider() {
    data class Event(val title: String, val begin: Long, val end: Long, val allDay: Boolean = false)

    override fun onCreate() = true
    override fun query(uri: Uri, columns: Array<String>?, selection: String?, args: Array<String>?, sort: String?): Cursor {
        val rows = MatrixCursor(columns!!)
        if (uri.pathSegments.first() == "calendars") rows.addRow(arrayOf<Any>(1L, "Privat", 700))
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
}
