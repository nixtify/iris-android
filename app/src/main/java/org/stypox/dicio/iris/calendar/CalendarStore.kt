package org.stypox.dicio.iris.calendar

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.provider.CalendarContract as C
import java.time.*

data class DeviceCalendar(val id: Long,val name: String,val writable: Boolean)
data class DeviceEvent(val title: String,val begin: Long,val end: Long,val allDay: Boolean)

/** Real Android provider access. Null cursors/permission failures are errors, never an empty free day. */
class CalendarStore(private val context: Context) {
    companion object { const val MOST=26 }
    fun calendars(): List<DeviceCalendar> {
        val out=mutableListOf<DeviceCalendar>()
        val cursor=context.contentResolver.query(C.Calendars.CONTENT_URI,arrayOf(C.Calendars._ID,C.Calendars.CALENDAR_DISPLAY_NAME,C.Calendars.CALENDAR_ACCESS_LEVEL),
            "${C.Calendars.VISIBLE}=1 AND ${C.Calendars.CALENDAR_ACCESS_LEVEL}>=?",arrayOf(C.Calendars.CAL_ACCESS_READ.toString()),"${C.Calendars.CALENDAR_DISPLAY_NAME} ASC")
            ?: error("Calendar provider returned no cursor")
        cursor.use { c -> while(c.moveToNext() && out.size<100) out.add(DeviceCalendar(c.getLong(0),c.getString(1).orEmpty(),c.getInt(2)>=C.Calendars.CAL_ACCESS_CONTRIBUTOR)) }
        return out
    }
    /** At most one more than [MOST], so that the caller can tell that there are more. */
    fun events(day: LocalDate, days: Int, calendars: List<DeviceCalendar>): List<DeviceEvent> {
        require(days in 1..62 && calendars.isNotEmpty())
        val zone=ZoneId.systemDefault();val start=day.atStartOfDay(zone).toInstant().toEpochMilli();val end=day.plusDays(days.toLong()).atStartOfDay(zone).toInstant().toEpochMilli()
        val uri=C.Instances.CONTENT_URI.buildUpon().also { ContentUris.appendId(it,start);ContentUris.appendId(it,end) }.build()
        val out=mutableListOf<DeviceEvent>();val ids=calendars.map { it.id }.toSet()
        val cursor=context.contentResolver.query(uri,arrayOf(C.Instances.TITLE,C.Instances.BEGIN,C.Instances.END,C.Instances.ALL_DAY,C.Instances.CALENDAR_ID),null,null,"${C.Instances.BEGIN} ASC") ?: error("Calendar provider returned no cursor")
        cursor.use { c -> while(c.moveToNext() && out.size<=MOST) {
            if(c.getLong(4) !in ids)continue
            val event=DeviceEvent(c.getString(0).orEmpty(),c.getLong(1),c.getLong(2),c.getInt(3)==1)
            if(event.allDay) {
                val from=Instant.ofEpochMilli(event.begin).atZone(ZoneOffset.UTC).toLocalDate()
                val until=Instant.ofEpochMilli(event.end).atZone(ZoneOffset.UTC).toLocalDate()
                if(from>=day.plusDays(days.toLong()) || until<=day)continue
            }
            out.add(event)
        } }
        return out
    }
    fun insert(draft: CalendarDraft, calendar: DeviceCalendar, start: Instant): Boolean {
        check(calendars().any { it.id==calendar.id && it.writable })
        val end=start.plusSeconds(draft.minutes*60)
        val values=ContentValues().apply {
            put(C.Events.CALENDAR_ID,calendar.id);put(C.Events.TITLE,requireNotNull(draft.title));put(C.Events.DTSTART,start.toEpochMilli());put(C.Events.DTEND,end.toEpochMilli());put(C.Events.EVENT_TIMEZONE,ZoneId.systemDefault().id)
        }
        val uri=context.contentResolver.insert(C.Events.CONTENT_URI,values) ?: return false
        return context.contentResolver.query(uri,arrayOf(C.Events.TITLE,C.Events.DTSTART,C.Events.DTEND,C.Events.CALENDAR_ID),null,null,null)?.use { c ->
            c.moveToFirst() && c.getString(0)==draft.title && c.getLong(1)==start.toEpochMilli() && c.getLong(2)==end.toEpochMilli() && c.getLong(3)==calendar.id
        } == true
    }
}
