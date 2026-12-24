package app.iris.local

import android.Manifest
import android.app.ActivityManager
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.annotation.StringRes
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.anisync.android.R

/** What became of a timer or reminder the user asked for, from the least to the most serious. */
enum class RingOutcome { LATE, SOUNDLESS, SILENT, NOT_SET }

/**
 * A timer or reminder that will not ring as asked. [refused]: not for want of a permission, Android did not take the alarm. [steps]: a
 * sequence of timers, which also has to be heard between its steps.
 */
data class RingFinding(val kind: EntryKind, val outcome: RingOutcome, val refused: Boolean = false, val steps: Boolean = false)

/** What the user has to change so that Iris is heard, and heard on time. */
enum class RingObstacle {
    NOTIFICATIONS, CHANNEL, SOUND, BATTERY, EXACT_ALARMS;

    /** With this alone in the way it rings, only perhaps not on time. */
    val onlyLate: Boolean get() = this == BATTERY || this == EXACT_ALARMS
}

/** Whether Android lets Iris be heard on time. Asked anew every time: the user can change each of these at any moment. */
class RingAccess(private val context: Context) {
    private val manager get() = context.getSystemService(NotificationManager::class.java)

    internal fun channelOpen(id: String) = manager.getNotificationChannel(id)?.importance != NotificationManager.IMPORTANCE_NONE

    /** Iris may show notifications at all. */
    private fun appAllowed(): Boolean = NotificationManagerCompat.from(context).areNotificationsEnabled() && !canAsk()

    /** Android 13 and newer: the permission is missing, and the system may still show its own question for it. */
    fun canAsk(): Boolean = Build.VERSION.SDK_INT >= 33 &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED

    /** Whether the user would notice an entry of [kind]; null: of either kind. [steps]: also the steps of a sequence of timers. */
    fun notificationsAllowed(kind: EntryKind? = null, steps: Boolean = false): Boolean = appAllowed() && channels(kind, steps).all(::channelOpen)

    /** The user muted what an entry of [kind] rings with: it is shown, without a sound. Nothing is said of a volume at zero or of Do Not Disturb. */
    fun soundless(kind: EntryKind, steps: Boolean = false): Boolean = mutedChannels(kind, steps).isNotEmpty()

    internal fun mutedChannels(kind: EntryKind, steps: Boolean): List<String> = channels(kind, steps).filter(::muted)

    internal fun muted(id: String) = manager.getNotificationChannel(id)?.let(ReminderScheduler::ringProblemOf) == ReminderScheduler.RingProblem.SILENT

    fun exactAllowed(): Boolean = Build.VERSION.SDK_INT < 31 || context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    /** The user restricted Iris' battery use; Android then holds ordinary alarms back until Iris is opened. */
    fun batteryRestricted(): Boolean = context.getSystemService(ActivityManager::class.java).isBackgroundRestricted

    /** Nothing keeps an alarm from coming at its minute. */
    fun onTime(): Boolean = exactAllowed() && !batteryRestricted()

    /** Everything that keeps timers and reminders from being heard, or from being on time. */
    fun obstacles(): List<RingObstacle> = buildList {
        if (!appAllowed()) add(RingObstacle.NOTIFICATIONS) else if (!notificationsAllowed()) add(RingObstacle.CHANNEL)
        // a sound is only missing where a notification comes at all
        if (appAllowed() && (soundless(EntryKind.TIMER) || soundless(EntryKind.REMINDER))) add(RingObstacle.SOUND)
        if (batteryRestricted()) add(RingObstacle.BATTERY)
        if (!exactAllowed()) add(RingObstacle.EXACT_ALARMS)
    }

    /** Why a restricted battery use matters. Only from Android 13 on is it certain that nothing rings after a restart. */
    @StringRes fun batteryReason(): Int = if (Build.VERSION.SDK_INT >= 33) R.string.ring_reason_battery else R.string.ring_reason_battery_older

    /** What still stands in the way of [findings] now; null when nothing does any more. */
    fun obstacle(findings: Collection<RingFinding>): RingObstacle? {
        val soundless = findings.any { soundless(it.kind, it.steps) }
        return when {
            findings.isEmpty() -> null
            !appAllowed() -> RingObstacle.NOTIFICATIONS
            findings.any { !notificationsAllowed(it.kind, it.steps) } -> RingObstacle.CHANNEL
            // Android did not take the alarm: no setting changes that
            findings.all { it.refused } -> null
            // whoever is only told that it may be late knows that it is muted
            soundless && findings.any { it.outcome != RingOutcome.LATE } -> RingObstacle.SOUND
            // heard, but not yet on time
            batteryRestricted() -> RingObstacle.BATTERY
            !exactAllowed() -> RingObstacle.EXACT_ALARMS
            soundless -> RingObstacle.SOUND
            else -> null
        }
    }

    /** The system page where [obstacle] is removed for entries of [kinds]; [steps] as in [RingFinding]. */
    fun settings(obstacle: RingObstacle, kinds: Set<EntryKind>, steps: Boolean = false): Intent = when (obstacle) {
        // one closed channel: straight to it; with both closed the page of the app lists them
        RingObstacle.CHANNEL -> kinds.flatMap { channels(it, steps) }.filterNot(::channelOpen).singleOrNull()?.let(::channelSettings) ?: appNotifications()
        RingObstacle.SOUND -> kinds.flatMap { mutedChannels(it, steps) }.singleOrNull()?.let(::channelSettings) ?: appNotifications()
        RingObstacle.NOTIFICATIONS -> appNotifications()
        // Android has no public page for one app's battery use; it is one tap away from the app's page
        RingObstacle.BATTERY -> Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, iris())
        RingObstacle.EXACT_ALARMS -> Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, iris())
    }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun channelSettings(id: String): Intent = Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName).putExtra(Settings.EXTRA_CHANNEL_ID, id)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    private fun appNotifications() = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
    private fun iris(): Uri = Uri.parse("package:${context.packageName}")

    private fun channels(kind: EntryKind?, steps: Boolean = false): List<String> = when (kind) {
        EntryKind.REMINDER -> listOf(ReminderScheduler.REMINDERS)
        EntryKind.TIMER -> listOfNotNull(ReminderScheduler.TIMER_RING, ReminderScheduler.TIMER_STEP.takeIf { steps })
        else -> listOf(ReminderScheduler.REMINDERS, ReminderScheduler.TIMER_RING)
    }
}
