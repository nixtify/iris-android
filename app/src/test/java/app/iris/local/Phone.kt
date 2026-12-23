package app.iris.local

import android.Manifest
import android.app.ActivityManager
import android.app.AlarmManager
import android.app.Application
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Intent
import android.os.Build
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowAlarmManager
import org.robolectric.shadows.ShadowLooper
import org.robolectric.util.ReflectionHelpers

/** The settings of a phone that decide whether Iris is heard, as a test sets them. */
internal object Phone {
    private fun manager(context: Application) = context.getSystemService(NotificationManager::class.java)

    fun allowNotifications(context: Application, allowed: Boolean = true) {
        val permission = Manifest.permission.POST_NOTIFICATIONS
        if (allowed) shadowOf(context).grantPermissions(permission) else shadowOf(context).denyPermissions(permission)
        shadowOf(manager(context)).setNotificationsEnabled(allowed)
    }

    fun closeChannel(context: Application, id: String) =
        manager(context).createNotificationChannel(NotificationChannel(id, "Beispiel", NotificationManager.IMPORTANCE_NONE))

    fun restrictBattery(context: Application, restricted: Boolean = true) =
        shadowOf(context.getSystemService(ActivityManager::class.java)).setBackgroundRestricted(restricted)

    /** Whether the user lets Iris set exact alarms; Android 12 is the version that asks them. */
    fun exactAlarms(allowed: Boolean) = ShadowAlarmManager.setCanScheduleExactAlarms(allowed)

    /** Only the version number changes: enough for code that asks for it, and no further Android runtime to download. */
    fun <T> onAndroid(api: Int, test: () -> T): T {
        val real = Build.VERSION.SDK_INT
        ReflectionHelpers.setStaticField(Build.VERSION::class.java, "SDK_INT", api)
        try { return test() } finally { ReflectionHelpers.setStaticField(Build.VERSION::class.java, "SDK_INT", real) }
    }

    fun alarms(context: Application): List<ShadowAlarmManager.ScheduledAlarm> =
        shadowOf(context.getSystemService(AlarmManager::class.java)).scheduledAlarms

    /** What a restart, an update or "force stop" does to an app's alarms. */
    fun loseAlarms(context: Application) {
        val manager = context.getSystemService(AlarmManager::class.java)
        alarms(context).toList().forEach { alarm -> alarm.operation?.let(manager::cancel) }
    }

    /** What is on screen: the ids of the notification's channel. */
    fun shown(context: Application): List<String> = shadowOf(manager(context)).allNotifications.map(Notification::getChannelId)

    /** The system sends [action] to Iris, as the manifest lets it, and she reacts in the background. */
    fun receives(context: Application, action: String, until: () -> Boolean): Boolean {
        context.sendBroadcast(Intent(action))
        return wait(until)
    }

    fun wait(until: () -> Boolean): Boolean {
        val end = System.nanoTime() + 5_000_000_000
        while (System.nanoTime() < end) { ShadowLooper.idleMainLooper(); if (until()) return true; Thread.sleep(10) }
        return until()
    }
}
