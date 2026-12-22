package org.stypox.dicio.iris.classic

import android.app.AlarmManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.AlarmClock
import kotlinx.coroutines.delay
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

    suspend fun set(hour: Int, minute: Int, date: java.time.LocalDate? = null, locale: Locale = Locale.GERMAN): ActionResult {
        require(hour in 0..23 && minute in 0..59)
        val en=locale.language=="en"
        val time=java.time.LocalTime.of(hour,minute)
        val expected=org.stypox.dicio.iris.alarm.ClockPlan.nextOccurrence(time,clock())
        if(!org.stypox.dicio.iris.alarm.ClockPlan.supported(date,time,clock())) return ActionResult(false,
            if(en) "Google Clock cannot receive that one-shot date through Android. Please set the date in Google Clock. No alarm was requested."
            else "Dieses einmalige Datum kann ich nicht korrekt an Google Uhr übergeben. Bitte stelle es dort ein. Es wurde kein Wecker angefordert.")
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).also { clockPackage()?.let { pkg -> it.setPackage(pkg) } }
            .putExtra(AlarmClock.EXTRA_HOUR, hour).putExtra(AlarmClock.EXTRA_MINUTES, minute)
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true).putExtra(AlarmClock.EXTRA_MESSAGE, "Iris")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        // No hop to the main thread here: the core calls this from inside a blocking callback that runs on the
        // main thread, so waiting for the main thread would deadlock. startActivity works from any thread.
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            return ActionResult(false, if(en) "Google Clock is not installed or does not accept alarm requests." else "Google Uhr ist nicht installiert oder nimmt keine Weckeranfragen an.")
        } catch (_: SecurityException) {
            return ActionResult(false, if(en) "Android refused the Google Clock request." else "Android hat den Zugriff auf Google Uhr verweigert.")
        }
        // The clock app gives no receipt. Without special permissions the only evidence is the next
        // alarm: if it is exactly the requested time, it is confirmed.
        delay(1200)
        val next = nextAlarm()
        val confirmed = next != null && next.toEpochSecond() == expected?.toEpochSecond() &&
            context.getSystemService(AlarmManager::class.java)?.nextAlarmClock?.showIntent?.creatorPackage == (clockPackage() ?: GOOGLE_CLOCK)
        val hhmm = "%02d:%02d".format(hour, minute)
        return if (confirmed) ActionResult(true, if(en) "Android reports the requested next alarm at $hhmm." else "Android meldet den angefragten nächsten Wecker um $hhmm Uhr.", hhmm, if(en) "next alarm confirmed by Android" else "nächster Wecker von Android bestätigt")
        else ActionResult(true, if(en) "Alarm request sent to Google Clock for $hhmm. Android has not confirmed it."
            else "Wecker für $hhmm Uhr an Google Uhr übergeben. Android hat ihn noch nicht bestätigt.",hhmm,if(en) "sent to Google Clock, unconfirmed" else "an Google Uhr übergeben, unbestätigt")
    }

    suspend fun showAll(locale: Locale): ActionResult = try {
        // Same as in set(): called from the core's blocking callback, so it must not wait for the main thread.
        context.startActivity(Intent(AlarmClock.ACTION_SHOW_ALARMS).also { clockPackage()?.let { pkg -> it.setPackage(pkg) } }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        ActionResult(true,if(locale.language=="en") "The alarm list was requested in Google Clock. Android only exposes the next system alarm to Iris."
            else "Die Weckerliste wurde in Google Uhr angefordert. Android gibt Iris nur den nächsten Systemwecker frei.")
    } catch (_: ActivityNotFoundException) { ActionResult(false,if(locale.language=="en")"Google Clock is not available." else "Google Uhr ist nicht verfügbar.") }
      catch (_: SecurityException) { ActionResult(false,if(locale.language=="en")"Android refused the clock request." else "Android hat die Übergabe an Google Uhr verweigert.") }

    /** Iris: Google Clock if installed, else whichever clock app answers the alarm intent (GrapheneOS has no Google Clock). */
    private fun clockPackage(): String? = try {
        context.packageManager.getPackageInfo(GOOGLE_CLOCK, 0); GOOGLE_CLOCK
    } catch (_: Exception) { null }

    companion object { const val GOOGLE_CLOCK="com.google.android.deskclock" }

    private fun next(): AlarmManager.AlarmClockInfo? = context.getSystemService(AlarmManager::class.java)?.nextAlarmClock

    /** The alarm that rings next, or null when Android reports none, or only a timer of Iris' own ([nextHidden]). */
    fun nextAlarm(): ZonedDateTime? = next()?.takeUnless(::own)?.let { Instant.ofEpochMilli(it.triggerTime).atZone(ZoneId.systemDefault()) }

    /**
     * One of Iris' own timers or reminders comes first (`ReminderScheduler.asClock`). Android names only the first of all, so whether the
     * user has set an alarm after it is not known.
     */
    val nextHidden: Boolean get() = next()?.let(::own) == true

    private fun own(info: AlarmManager.AlarmClockInfo) = info.showIntent?.creatorPackage == context.packageName

    fun describeNext(): ActionResult {
        if (nextHidden) return ActionResult(false, "Gerade kommt zuerst ein Timer oder eine Erinnerung von mir. Welcher Wecker danach klingelt, sagt mir Android nicht.")
        val n = nextAlarm() ?: return ActionResult(true, "Es ist kein Wecker gestellt.")
        return ActionResult(true, "Der nächste Wecker klingelt ${n.format(dayFmt)} um ${n.format(timeFmt)} Uhr.", n.format(timeFmt))
    }
}
