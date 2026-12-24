package com.anisync.android.presentation.onboarding

import android.Manifest
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BatteryAlert
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import app.iris.local.EntryKind
import app.iris.local.ReminderScheduler
import app.iris.local.RingAccess
import app.iris.local.RingObstacle
import com.anisync.android.R

/** What timers and reminders need to be heard: notifications always, the rest only on a phone that lacks it. And Iris as the assistant. */
@Composable
internal fun RingPage() {
    val context = LocalContext.current
    val access = remember { RingAccess(context.applicationContext) }
    var missing by remember { mutableStateOf(access.obstacles()) }
    var assistant by remember { mutableStateOf(isAssistant(context)) }
    fun look() {
        val before = missing
        missing = access.obstacles()
        // what was set while something was in the way is planned anew, as the card in the chat does it
        if (before != missing) ReminderScheduler.replanSoon(context)
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { look(); assistant = isAssistant(context) }
    fun settings(of: RingObstacle) = access.settings(of, setOf(EntryKind.TIMER, EntryKind.REMINDER))

    val ask = rememberPermissionAsk(Manifest.permission.POST_NOTIFICATIONS, settings = settings(RingObstacle.NOTIFICATIONS), onChange = ::look)
    PermissionCard(Icons.Outlined.Notifications, stringResource(R.string.onb_perm_notifications), stringResource(R.string.onb_perm_notifications_desc),
        granted = RingObstacle.NOTIFICATIONS !in missing, refused = ask.refused) {
        // before Android 13 there is no question, only the switch in the settings
        if (access.canAsk()) ask.ask() else context.open(settings(RingObstacle.NOTIFICATIONS))
    }
    missing.forEach { obstacle ->
        val (icon, title, text) = when (obstacle) {
            RingObstacle.NOTIFICATIONS -> return@forEach
            RingObstacle.CHANNEL -> Triple(Icons.Outlined.NotificationsOff, R.string.setup_ring_channel, R.string.ring_reason_channel)
            RingObstacle.SOUND -> Triple(Icons.AutoMirrored.Outlined.VolumeOff, R.string.ring_soundless_title, R.string.ring_reason_soundless)
            RingObstacle.BATTERY -> Triple(Icons.Outlined.BatteryAlert, R.string.setup_ring_battery, access.batteryReason())
            RingObstacle.EXACT_ALARMS -> Triple(Icons.Outlined.Alarm, R.string.setup_exact, R.string.ring_reason_exact)
        }
        PermissionCard(icon, stringResource(title), stringResource(text), granted = false) { context.open(settings(obstacle)) }
    }
    PermissionCard(Icons.Outlined.AutoAwesome, stringResource(R.string.setup_assistant), stringResource(R.string.setup_assistant_detail), assistant) { openAssistantChoice(context) }
}
