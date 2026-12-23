package app.iris.local

import android.Manifest
import android.app.ActivityManager
import android.app.AlarmManager
import android.app.Application
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.media.AudioAttributes
import android.os.Build
import android.os.SystemClock
import android.os.UserManager
import android.provider.Settings
import java.io.File
import java.util.concurrent.CountDownLatch
import org.junit.Assert.assertTrue
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.annotation.RealObject
import org.robolectric.shadows.ShadowAlarmManager
import org.robolectric.shadows.ShadowContextImpl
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

    /** What Android stores for "Silent": the channel keeps its sound and is not important enough to play it. */
    fun muteChannel(context: Application, id: String) = channel(context, id, NotificationManager.IMPORTANCE_LOW, sound = true)
    /** What Android stores when "none" is chosen as the sound. */
    fun takeSound(context: Application, id: String) = channel(context, id, NotificationManager.IMPORTANCE_HIGH, sound = false)
    fun openChannel(context: Application, id: String) = channel(context, id, NotificationManager.IMPORTANCE_HIGH, sound = true)

    /** As the user changes it in the settings: an app cannot raise the importance of a channel that exists, nor change its sound. */
    private fun channel(context: Application, id: String, importance: Int, sound: Boolean) {
        val manager = manager(context)
        if (manager.getNotificationChannel(id) == null) manager.createNotificationChannel(NotificationChannel(id, "Beispiel", importance))
        manager.getNotificationChannel(id).apply {
            setImportance(importance)
            setSound(if (sound) Settings.System.DEFAULT_ALARM_ALERT_URI else null, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
        }
        check(manager.getNotificationChannel(id).importance == importance)
    }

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

    /** Robolectric stamps notifications with a clock of its own that starts at zero: set it to the time the app sees. */
    fun setClock() { SystemClock.setCurrentTimeMillis(System.currentTimeMillis()) }

    /** Off and on again: no alarms, no notifications, and the storage stays closed until the phone is unlocked. */
    fun restart(context: Application) {
        loseAlarms(context)
        manager(context).cancelAll()
        lock(context)
        sends(context, Intent.ACTION_LOCKED_BOOT_COMPLETED)
    }

    fun lock(context: Application, locked: Boolean = true) =
        shadowOf(context.getSystemService(UserManager::class.java)).setUserUnlocked(!locked)

    /** The first unlocking after a restart, and what Android tells Iris then. */
    fun unlock(context: Application) {
        lock(context, false)
        sends(context, Intent.ACTION_BOOT_COMPLETED)
    }

    /** The system sends [action] to Iris, and she is done with it when this returns. */
    fun sends(context: Application, action: String) { context.sendBroadcast(Intent(action)); idle(context) }

    /** The alarm of [id] goes off. */
    fun rings(context: Application, id: String) {
        val alarm = alarms(context).single { idOf(it) == id }
        context.getSystemService(AlarmManager::class.java).cancel(alarm.operation!!)
        alarm.operation!!.send()
        idle(context)
    }

    fun idOf(alarm: ShadowAlarmManager.ScheduledAlarm): String? = shadowOf(alarm.operation).savedIntent.getStringExtra("id")

    /** The user presses the button [label] on the notification of [id]. */
    fun presses(context: Application, id: String, label: String) {
        notification(context, id)!!.actions.single { it.title == label }.actionIntent.send()
        idle(context)
    }

    /** The user swipes the notification of [id] away. */
    fun swipes(context: Application, id: String) {
        val away = notification(context, id)!!.deleteIntent
        manager(context).cancel(id, RingNotice.NOTIFICATION)
        away.send()
        idle(context)
    }

    fun notification(context: Application, id: String): Notification? = manager(context).activeNotifications.singleOrNull { it.tag == id }?.notification

    /** Everything a notification says, as somebody reads it who holds the phone. */
    fun words(notification: Notification): String = notification.extras.run { keySet().joinToString("\n") { "$it: ${get(it)}" } }

    /**
     * A database of this test's own. The open one outlives a test, with its entries and with the storage of the test that opened it,
     * which is another one than [ClosedStorage]. To be called before the first [LocalStore] of a test is made.
     */
    fun freshDatabase() = ReflectionHelpers.setStaticField(LocalStore::class.java, "database", null)

    /** The file Iris can read before the unlocking. */
    fun plan(context: Application) = File(context.createDeviceProtectedStorageContext().filesDir, RingPlan.FILE)

    /** Until everything Iris was told before is done. */
    private fun idle(context: Application) {
        ShadowLooper.idleMainLooper()
        val done = CountDownLatch(1)
        ReminderScheduler.inBackground(context, done = done::countDown) {}
        assertTrue(done.await(20, java.util.concurrent.TimeUnit.SECONDS))
        ShadowLooper.idleMainLooper()
    }

    fun wait(until: () -> Boolean): Boolean {
        val end = System.nanoTime() + 5_000_000_000
        while (System.nanoTime() < end) { ShadowLooper.idleMainLooper(); if (until()) return true; Thread.sleep(10) }
        return until()
    }
}

/**
 * The app's ordinary storage as Android has it: until the first unlocking settings throw, and so do databases here (on a phone their
 * files are unreadable). Robolectric alone lets everything through.
 */
@Implements(className = "android.app.ContextImpl")
internal class ClosedStorage : ShadowContextImpl() {
    @RealObject private lateinit var real: Context

    private fun closed() = !real.getSystemService(UserManager::class.java).isUserUnlocked

    @Implementation override fun getSharedPreferences(name: String?, mode: Int): SharedPreferences {
        check(!closed()) { "SharedPreferences in credential encrypted storage are not available until after user is unlocked: $name" }
        return super.getSharedPreferences(name, mode)
    }

    @Implementation override fun getDatabasePath(name: String?): File {
        check(!closed()) { "the database is not readable until after user is unlocked: $name" }
        return super.getDatabasePath(name)
    }
}
