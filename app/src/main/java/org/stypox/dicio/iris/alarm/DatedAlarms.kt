package org.stypox.dicio.iris.alarm

import android.Manifest
import android.app.*
import android.content.*
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.anisync.android.MainActivity
import org.stypox.dicio.iris.classic.ActionResult
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale

object DatedAlarms {
    private const val CHANNEL = "iris-dated-alarms"
    fun prefs(context: Context) = context.getSharedPreferences("iris-alarms", Context.MODE_PRIVATE)
    fun scheduled(context: Context): Map<Int, Long> = prefs(context).all.mapNotNull { (key, value) ->
        if (key.startsWith("alarm-") && value is Long) key.removePrefix("alarm-").toIntOrNull()?.let { it to value } else null
    }.toMap()
    fun ready(context: Context): Boolean {
        val am = context.getSystemService(AlarmManager::class.java)
        val nm = context.getSystemService(NotificationManager::class.java)
        return (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) &&
            NotificationManagerCompat.from(context).areNotificationsEnabled() &&
            (Build.VERSION.SDK_INT < 34 || nm.canUseFullScreenIntent())
    }
    private fun alarmIntent(context: Context, id: Int) = Intent(context, AlarmReceiver::class.java).setAction("app.iris.ALARM").putExtra("id", id)
    private fun pending(context: Context, id: Int) = PendingIntent.getBroadcast(context, id, alarmIntent(context, id), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    private fun show(context: Context, id: Int) = PendingIntent.getActivity(context, id,
        Intent(context, MainActivity::class.java).putExtra("iris.alarm.id", id).putExtra("iris.route", "alarms").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    suspend fun set(context: Context, date: LocalDate, time: LocalTime, locale: Locale): ActionResult = withContext(Dispatchers.Main) {
        val en = locale.language == "en"
        if (!ready(context)) return@withContext ActionResult(false, if (en) "Allow exact alarms, notifications and full-screen alarms in Settings → Alarms first. No alarm was set." else "Bitte zuerst in Einstellungen → Wecker genaue Alarme, Benachrichtigungen und Vollbildalarme freigeben. Es wurde kein Wecker gestellt.")
        val instant = AlarmPlan.resolve(date, time, ZonedDateTime.now())
            ?: return@withContext ActionResult(false, if (en) "That date/time is past or ambiguous. No alarm was set." else "Datum oder Uhrzeit sind vorbei oder durch die Zeitumstellung nicht eindeutig. Es wurde kein Wecker gestellt.")
        val p = prefs(context)
        val id = (p.getInt("next-id", 1000).toLong() + 1).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        try {
            context.getSystemService(AlarmManager::class.java).setAlarmClock(AlarmManager.AlarmClockInfo(instant.toEpochMilli(), show(context, id)), pending(context, id))
            // Persist before acknowledging: the receiver must also find the alarm after process death.
            if (!p.edit().putInt("next-id", id).putLong("alarm-$id", instant.toEpochMilli()).commit()) {
                context.getSystemService(AlarmManager::class.java).cancel(pending(context, id))
                return@withContext ActionResult(false, if (en) "The alarm could not be saved. No alarm was kept." else "Der Wecker konnte nicht gespeichert werden und wurde zurückgenommen.")
            }
            val confirmed = context.getSystemService(AlarmManager::class.java).nextAlarmClock?.triggerTime == instant.toEpochMilli()
            val status = if (confirmed) { if (en) "confirmed by Android" else "von Android bestätigt" } else { if (en) "submitted to Android; next-alarm confirmation unavailable" else "an Android übergeben; als nächster Wecker nicht bestätigt" }
            ActionResult(true, "${date.format(DateTimeFormatter.ISO_LOCAL_DATE)} ${time.format(DateTimeFormatter.ofPattern("HH:mm"))}: $status", time.format(DateTimeFormatter.ofPattern("HH:mm")), status)
        } catch (_: SecurityException) {
            ActionResult(false, if (en) "Android denied the alarm permission. No alarm was set." else "Android hat die Alarmfreigabe verweigert. Es wurde kein Wecker gestellt.")
        }
    }
    fun dismiss(context: Context, id: Int) {
        context.getSystemService(AlarmManager::class.java).cancel(pending(context, id))
        context.getSystemService(NotificationManager::class.java).cancel(id)
        prefs(context).edit().remove("alarm-$id").remove("fired-$id").apply()
    }
    fun fired(context: Context, id: Int) = prefs(context).getBoolean("fired-$id", false)
    fun fire(context: Context, id: Int) {
        if (id !in scheduled(context)) return
        prefs(context).edit().putBoolean("fired-$id", true).apply()
        val manager = context.getSystemService(NotificationManager::class.java)
        val attributes = android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_ALARM).build()
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Iris · Wecker", NotificationManager.IMPORTANCE_HIGH).apply {
            setSound(Settings.System.DEFAULT_ALARM_ALERT_URI, attributes); enableVibration(true); lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        })
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(com.anisync.android.R.drawable.ic_notification)
            .setContentTitle("Iris · Wecker").setContentText("Tippen zum Beenden / Tap to stop")
            .setCategory(NotificationCompat.CATEGORY_ALARM).setPriority(NotificationCompat.PRIORITY_MAX)
            .setContentIntent(show(context, id)).setFullScreenIntent(show(context, id), true)
            .addAction(0, "Stopp / Stop", PendingIntent.getBroadcast(context, id,
                alarmIntent(context, id).setAction("app.iris.ALARM_DISMISS"), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            .setAutoCancel(false).setOngoing(true).build()
        try { manager.notify(id, notification) } catch (_: SecurityException) { /* Permission may have been revoked since scheduling. */ }
    }
    fun restore(context: Context) {
        if (!ready(context)) return
        val am = context.getSystemService(AlarmManager::class.java)
        scheduled(context).forEach { (id, time) ->
            if (time > System.currentTimeMillis()) am.setAlarmClock(AlarmManager.AlarmClockInfo(time, show(context, id)), pending(context, id))
            else prefs(context).edit().remove("alarm-$id").remove("fired-$id").apply()
        }
    }
}
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra("id", -1)
        if (intent.action == "app.iris.ALARM_DISMISS") DatedAlarms.dismiss(context, id) else if (intent.action == "app.iris.ALARM") DatedAlarms.fire(context, id)
    }
}
class AlarmRestoreReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action in listOf(Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED)) runCatching { DatedAlarms.restore(context) }
    }
}
