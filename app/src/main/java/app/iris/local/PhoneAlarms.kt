package app.iris.local

import android.app.AlarmManager
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import org.json.JSONObject

/**
 * What the phone tells about its alarms, all of one moment: the next one, whose it is, and whether something rings. Android names only
 * the next alarm of all apps, and of a sound only that it is played as an alarm, not by whom.
 */
internal class PhoneAlarms(private val context: Context) {
    private val clock = ClockApp(context)

    /** `{"next", "next_app", "hidden", "ringing"}` as the core reads it (`Phone.alarm_state` in iris-ffi). */
    fun state(): JSONObject {
        val first = context.getSystemService(AlarmManager::class.java)?.nextAlarmClock
        // A timer or reminder of Iris' own that is planned like an alarm is none the user has set. What comes after it, Android does not say.
        val hidden = first?.setBy == context.packageName
        val next = first.takeUnless { hidden }
        return JSONObject().put("next", next?.triggerTime ?: JSONObject.NULL).put("next_app", owner(next?.setBy)).put("hidden", hidden).put("ringing", ringing())
    }

    private fun owner(app: String?): String {
        val ours = clock.packageName
        return when {
            app == null || ours == null -> "unknown"
            app == ours -> "clock"
            else -> "other"
        }
    }

    /**
     * Whether something sounds as an alarm that is not a finished timer of Iris' own. False when it cannot be told: then the core asks
     * about the next alarm by its time. An alarm that only vibrates is not noticed.
     */
    private fun ringing(): Boolean = try {
        val sounds = context.getSystemService(AudioManager::class.java).activePlaybackConfigurations.count { it.audioAttributes.usage == AudioAttributes.USAGE_ALARM }
        val own = if (ReminderScheduler(context).soundsAsAlarm()) 1 else 0
        sounds > own
    } catch (_: RuntimeException) { false }
}
