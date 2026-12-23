package app.iris.local

import android.app.AlarmManager
import android.app.Application
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioManager
import android.provider.AlarmClock
import org.robolectric.Shadows.shadowOf

/** The clock apps of a phone, their alarms and what sounds, as a test sets them. */
internal object Clocks {
    const val GOOGLE = "com.google.android.deskclock"
    const val ONE = "com.example.clock"
    const val TWO = "org.example.wecker"

    private val requests = listOf(AlarmClock.ACTION_SET_ALARM, AlarmClock.ACTION_SHOW_ALARMS, AlarmClock.ACTION_DISMISS_ALARM)

    /** Installs [app], which takes these [actions]. */
    fun install(context: Application, app: String, actions: List<String> = requests) {
        val screen = ComponentName(app, "$app.Alarms")
        val packages = shadowOf(context.packageManager)
        packages.addActivityIfNotPresent(screen)
        packages.addIntentFilterForActivity(screen, IntentFilter().apply { actions.forEach(::addAction); addCategory(Intent.CATEGORY_DEFAULT) })
        // as on a phone: with several apps and no choice, Android answers with its list of them
        packages.setShouldShowActivityChooser(true)
    }

    /** The user always opens [app] for this [action]. */
    fun choose(context: Application, app: String, action: String = AlarmClock.ACTION_DISMISS_ALARM) {
        val screen = ComponentName(app, "$app.Alarms")
        @Suppress("DEPRECATION")
        context.packageManager.addPreferredActivity(IntentFilter(action).apply { addCategory(Intent.CATEGORY_DEFAULT) }, 0, arrayOf(screen), screen)
    }

    /** The phone's next alarm rings [at] and belongs to [app]; null when it does not say whose it is. */
    fun setNext(context: Application, at: Long, app: String?) {
        fun toApp(name: String) = PendingIntent.getActivity(context, 0, Intent(name), PendingIntent.FLAG_IMMUTABLE)
        val show = app?.let { toApp("show $it").also { intent -> shadowOf(intent).setCreatorPackage(app) } }
        clear(context)
        context.getSystemService(AlarmManager::class.java).setAlarmClock(AlarmManager.AlarmClockInfo(at, show), toApp(NEXT))
    }

    /** No alarm is set any more. */
    fun clear(context: Application) = Phone.loseAlarms(context)

    /** What sounds on the phone right now, each by what it is played as. */
    fun sound(context: Application, vararg usages: Int) =
        shadowOf(context.getSystemService(AudioManager::class.java)).setActivePlaybackConfigurationsFor(usages.map { AudioAttributes.Builder().setUsage(it).build() })

    private const val NEXT = "next"
}
