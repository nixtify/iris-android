package app.iris.local

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.AlarmClock

/**
 * The clock app that sets, shows and switches off alarms for Iris. Every request goes to the same one, and the phone's next alarm is
 * compared with it: otherwise Iris would ask about an alarm of one app and another app would switch off its own.
 */
internal class ClockApp(private val context: Context) {
    /** Google's clock if there is one, else the only one, else the one the user chose. Null when there is none or no choice was made. */
    val packageName: String? get() {
        val request = Intent(AlarmClock.ACTION_DISMISS_ALARM)
        val packages = context.packageManager
        val able = packages.queryIntentActivities(request, PackageManager.MATCH_DEFAULT_ONLY).map { it.activityInfo.packageName }.toSet()
        return when {
            GOOGLE_CLOCK in able -> GOOGLE_CLOCK
            able.size == 1 -> able.single()
            // without a choice Android answers with its own list of apps, which is no clock
            else -> packages.resolveActivity(request, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName?.takeIf { it in able }
        }
    }

    /** Sends [request] to the clock app. Without one, or when it does not take this request, Android decides or asks the user. */
    fun aim(request: Intent): Intent {
        val aimed = Intent(request).setPackage(packageName ?: return request)
        return if (aimed.resolveActivity(context.packageManager) != null) aimed else request
    }

    private companion object { const val GOOGLE_CLOCK = "com.google.android.deskclock" }
}

/** The app that set this alarm. Null when the alarm does not say, or Android hides the app from Iris. */
internal val AlarmManager.AlarmClockInfo.setBy: String? get() = showIntent?.creatorPackage
