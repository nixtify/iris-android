package app.iris.work

import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.os.SystemClock
import kotlin.math.abs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Whether the user has a window of Iris in front of them. Android lets only an app that is seen open another one, and a start it refuses
 * is not reported: so it is asked here first ([mayOpen]).
 *
 * As long as no window was ever put away it counts as seen: nothing works for the user before one was there.
 */
internal object AppSight {
    private val front = MutableStateFlow(true)
    private val seen = MutableStateFlow(true)
    /** A window can be used. Not so behind a dialog of Android's or beside another app that is used, although it is [visible]. */
    val inFront: StateFlow<Boolean> = front.asStateFlow()
    val visible: StateFlow<Boolean> = seen.asStateFlow()

    private val resumed = mutableSetOf<Any>()
    private val started = mutableSetOf<Any>()
    /** Milliseconds that do not jump when the clock is set. */
    internal var now: () -> Long = SystemClock::elapsedRealtime
    @Volatile private var hiddenAt = 0L
    @Volatile private var openedAt: Long? = null

    /** Follows the windows of [app] that are one of Iris' chats ([isChat]). */
    fun follow(app: Application, isChat: (Activity) -> Boolean) = app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
        override fun onActivityStarted(activity: Activity) { if (isChat(activity)) started(activity) }
        override fun onActivityResumed(activity: Activity) { if (isChat(activity)) resumed(activity) }
        override fun onActivityPaused(activity: Activity) { if (isChat(activity)) paused(activity) }
        override fun onActivityStopped(activity: Activity) { if (isChat(activity)) stopped(activity) }
        override fun onActivityCreated(activity: Activity, state: Bundle?) = Unit
        override fun onActivitySaveInstanceState(activity: Activity, state: Bundle) = Unit
        override fun onActivityDestroyed(activity: Activity) = Unit
    })

    internal fun started(window: Any) { started += window; seen.value = true }
    internal fun resumed(window: Any) { resumed += window; front.value = true }
    internal fun paused(window: Any) { resumed -= window; front.value = resumed.isNotEmpty() }
    internal fun stopped(window: Any) {
        started -= window
        if (started.isEmpty()) { hiddenAt = now(); seen.value = false }
    }

    /** Iris opened another app, which is about to cover her or does already. */
    fun opened() { openedAt = now() }

    /** Iris is out of sight only because of an app she opened herself. */
    val coveredByOwnDoing: Boolean get() = !visible.value && openedAt?.let { abs(hiddenAt - it) < TOGETHER_MS } == true

    /** How long she has been out of sight; 0 while she is not. */
    val hiddenFor: Long get() = if (visible.value) 0 else now() - hiddenAt

    /** Whether Iris may put another app on the screen now. "Open the gallery and set an alarm" is one request, so right after the first app the second may follow. */
    fun mayOpen(): Boolean = visible.value || coveredByOwnDoing && hiddenFor < FOLLOWS_MS

    /** For tests, which share the process. */
    internal fun reset() { resumed.clear(); started.clear(); openedAt = null; now = SystemClock::elapsedRealtime; front.value = true; seen.value = true }

    private const val TOGETHER_MS = 3_000L
    private const val FOLLOWS_MS = 5_000L
}
