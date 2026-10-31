package org.stypox.dicio.iris.classic

import android.app.AlarmManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.AlarmClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Result of an action: [ok] false means it did NOT happen; [text] is the factual German statement. */
data class ActionResult(val ok: Boolean, val text: String, val time: String? = null, val status: String? = null)

/** Alarm clock actions through the installed clock app. */
class AlarmActions(private val context: Context, private val clock: () -> ZonedDateTime = { ZonedDateTime.now() }) {
    private val dayFmt = DateTimeFormatter.ofPattern("EEEE", Locale.GERMAN)
    private val timeFmt = DateTimeFormatter.ofPattern("HH:mm")

    suspend fun set(hour: Int, minute: Int): ActionResult {
        require(hour in 0..23 && minute in 0..59)
        val intent = Intent(AlarmClock.ACTION_SET_ALARM)
            .putExtra(AlarmClock.EXTRA_HOUR, hour).putExtra(AlarmClock.EXTRA_MINUTES, minute)
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true).putExtra(AlarmClock.EXTRA_MESSAGE, "Iris")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            withContext(Dispatchers.Main) { context.startActivity(intent) }
        } catch (_: ActivityNotFoundException) {
            return ActionResult(false, "Es ist keine Uhr-App installiert. Es wurde kein Wecker gestellt.")
        } catch (_: SecurityException) {
            return ActionResult(false, "Android hat den Zugriff auf die Uhr-App verweigert. Es wurde kein Wecker gestellt.")
        }
        // The clock app gives no receipt. Without special permissions the only evidence is the next
        // alarm: if it is exactly the requested time, it is confirmed.
        delay(1200)
        val next = nextAlarm()
        val expected = clock().withHour(hour).withMinute(minute).withSecond(0).withNano(0)
            .let { if (it.isBefore(clock())) it.plusDays(1) else it }
        val confirmed = next != null && next.toEpochSecond() == expected.toEpochSecond()
        val hhmm = "%02d:%02d".format(hour, minute)
        return if (confirmed) ActionResult(true, "Wecker für $hhmm Uhr ist gestellt und bestätigt.", hhmm, "bestätigt")
        else ActionResult(true, "Wecker für $hhmm Uhr wurde an die Uhr-App übergeben, eine Bestätigung ist nicht möglich. " +
            "Der nächste Wecker ist " + (next?.let { "um ${it.format(timeFmt)} Uhr" } ?: "nicht vorhanden") + ".", hhmm, "an die Uhr-App übergeben")
    }

    fun nextAlarm(): ZonedDateTime? {
        val info = context.getSystemService(AlarmManager::class.java)?.nextAlarmClock ?: return null
        return Instant.ofEpochMilli(info.triggerTime).atZone(ZoneId.systemDefault())
    }

    fun describeNext(): ActionResult {
        val n = nextAlarm() ?: return ActionResult(true, "Es ist kein Wecker gestellt.")
        return ActionResult(true, "Der nächste Wecker klingelt ${n.format(dayFmt)} um ${n.format(timeFmt)} Uhr.", n.format(timeFmt))
    }
}
