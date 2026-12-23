package app.iris.local

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.AlarmClock

/**
 * The clock app that takes Iris' requests: to set, show and switch off alarms. The phone's next alarm is compared with the one that
 * switches off, otherwise Iris would ask about an alarm of one app and another app would switch off its own.
 */
internal class ClockApp(private val context: Context) {
    /** The app that switches alarms off. Null when there is none, or several and the user chose none. */
    val packageName: String? get() = takes(AlarmClock.ACTION_DISMISS_ALARM)

    /** Sends [request] to the app that takes it. Without one Android decides or asks the user. */
    fun aim(request: Intent): Intent = takes(request.action)?.let { Intent(request).setPackage(it) } ?: request

    /**
     * Google's clock if there is one, else the only app for this [action], else the one the user chose for it. Android knows the choice
     * for each action by itself, so a new alarm stays in the user's clock even when only another app can switch alarms off.
     */
    private fun takes(action: String?): String? {
        val request = Intent(action)
        val packages = context.packageManager
        val able = packages.queryIntentActivities(request, PackageManager.MATCH_DEFAULT_ONLY).map { it.activityInfo.packageName }.toSet()
        return when {
            GOOGLE_CLOCK in able -> GOOGLE_CLOCK
            able.size == 1 -> able.single()
            // without a choice Android answers with its own list of apps, which is no clock
            else -> packages.resolveActivity(request, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName?.takeIf { it in able }
        }
    }

    private companion object { const val GOOGLE_CLOCK = "com.google.android.deskclock" }
}

/** The app that set this alarm. Null when the alarm does not say, or Android hides the app from Iris. */
internal val AlarmManager.AlarmClockInfo.setBy: String? get() = showIntent?.creatorPackage
