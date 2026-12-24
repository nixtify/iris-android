package com.anisync.android.presentation.home.cards

import android.Manifest
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import app.iris.assistant.ChatCard
import app.iris.local.EntryKind
import app.iris.local.ReminderScheduler
import app.iris.local.RingAccess
import app.iris.local.RingFinding
import app.iris.local.RingObstacle
import app.iris.local.RingOutcome
import com.anisync.android.R
import com.anisync.android.presentation.components.orion.OrionAccent

/**
 * Timers or reminders that will not ring as asked: what became of them, why, and the button that leads to the setting. Once the setting
 * is right, everything open is planned again and the card says so.
 */
@Composable
fun RingCard(card: ChatCard.Ring, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val access = remember { RingAccess(context.applicationContext) }
    var obstacle by remember(card) { mutableStateOf(access.obstacle(card.findings)) }
    fun look() {
        val before = obstacle
        obstacle = access.obstacle(card.findings)
        if (before != null && obstacle != before) ReminderScheduler.replanSoon(context)
    }
    fun open(what: RingObstacle) { runCatching { context.startActivity(access.settings(what, card.findings.map { it.kind }.toSet(), steps = card.findings.any { it.steps })) } }
    fun mayExplain() = activity != null && ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.POST_NOTIFICATIONS)
    var explained by remember { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        look()
        // Android answered by itself, without a question: it no longer asks for this app, and only the settings are left
        if (!granted && !explained && !mayExplain()) open(RingObstacle.NOTIFICATIONS)
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { look() }

    val refused = card.findings.any(RingFinding::refused)
    val open = obstacle
    val solved = open == null && !refused
    AllowCard(
        title = stringResource(when { solved -> R.string.ring_solved_title; open?.onlyLate == true -> R.string.ring_late_title; open == RingObstacle.SOUND -> R.string.ring_soundless_title; else -> R.string.ring_silent_title }),
        lines = when {
            solved -> listOf(solved(card.findings))
            open == RingObstacle.SOUND -> card.findings.sortedByDescending { it.outcome }.mapNotNull { onlyMuted(it, access) }.distinct() + reason(open, card.findings, access)
            else -> card.findings.flatMap { standing(it, open) }.sortedByDescending { it.outcome }.map { outcome(it) }.distinct() + reason(open, card.findings, access)
        },
        button = open?.let { stringResource(if (it == RingObstacle.NOTIFICATIONS) R.string.ring_allow else R.string.ring_open_settings) },
        solved = solved, modifier = modifier.testTag("ring-card"),
    ) {
        if (open == RingObstacle.NOTIFICATIONS && access.canAsk()) { explained = mayExplain(); ask.launch(Manifest.permission.POST_NOTIFICATIONS) }
        else if (open != null) open(open)
    }
}

/** Iris cannot read the notifications of other apps: another permission than the one for her own, given on another page. */
@Composable
fun NotificationAccessCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    fun given() = context.packageName in NotificationManagerCompat.getEnabledListenerPackages(context)
    var solved by remember { mutableStateOf(given()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { solved = given() }
    AllowCard(
        title = stringResource(if (solved) R.string.ring_solved_title else R.string.access_notifications_title),
        lines = listOf(stringResource(if (solved) R.string.access_notifications_solved else R.string.access_notifications_text)),
        button = stringResource(R.string.ring_open_settings).takeUnless { solved },
        solved = solved, modifier = modifier.testTag("notification-access-card"),
    ) { runCatching { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AllowCard(title: String, lines: List<String>, button: String?, solved: Boolean, modifier: Modifier, onClick: () -> Unit) {
    OrionCard(title, if (solved) Icons.Outlined.NotificationsActive else Icons.Outlined.NotificationsOff, if (solved) OrionAccent.Green else OrionAccent.Orange, MaterialShapes.Cookie9Sided, modifier) {
        CardTile {
            Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp)) {
                // "Benachrichtigungen" alone is wider than a small phone with large text
                Text(lines.joinToString(" "), style = MaterialTheme.typography.bodyLarge.copy(hyphens = Hyphens.Auto))
            }
        }
        if (button != null && LocalCardsLive.current) FilledTonalButton(onClick, shapes = ButtonDefaults.shapes()) { Text(button) }
    }
}

/** What holds for [finding] as things are now: the user may have changed one setting while another is still in the way. */
private fun standing(finding: RingFinding, obstacle: RingObstacle?): List<RingFinding> = when {
    obstacle == null || finding.refused -> listOf(finding)
    // a timer that was not set stays so; the next one may be late
    obstacle.onlyLate -> listOfNotNull(finding.takeIf { it.outcome == RingOutcome.NOT_SET }, finding.copy(outcome = RingOutcome.LATE, refused = false))
    finding.outcome < RingOutcome.SILENT -> listOf(finding.copy(outcome = RingOutcome.SILENT))
    else -> listOf(finding)
}

/** What holds for [finding] when all that is left is a muted kind. That never keeps a timer from being set, so it is not called the reason. */
@Composable
private fun onlyMuted(finding: RingFinding, access: RingAccess): String? {
    val muted = access.soundless(finding.kind, finding.steps)
    return when {
        finding.refused -> outcome(finding)
        finding.outcome == RingOutcome.NOT_SET -> stringResource(if (muted) R.string.ring_timer_settable_soundless else R.string.ring_solved_timer)
        // it rings at its end, only the change from one step to the next is not heard
        muted && !access.soundless(finding.kind) -> stringResource(R.string.ring_steps_soundless)
        muted -> outcome(finding.copy(outcome = RingOutcome.SOUNDLESS))
        else -> null
    }
}

@Composable
private fun outcome(finding: RingFinding): String = stringResource(when (finding.outcome) {
    RingOutcome.NOT_SET -> R.string.ring_timer_not_set
    RingOutcome.SILENT -> if (finding.kind == EntryKind.TIMER) R.string.ring_timer_silent else R.string.ring_reminder_silent
    RingOutcome.SOUNDLESS -> if (finding.kind == EntryKind.TIMER) R.string.ring_timer_soundless else R.string.ring_reminder_soundless
    RingOutcome.LATE -> R.string.ring_late
})

@Composable
private fun reason(obstacle: RingObstacle?, findings: Set<RingFinding>, access: RingAccess): String =
    stringResource(ringReason(obstacle, timer = findings.any { it.kind == EntryKind.TIMER }, access))

/** Why a timer or reminder does not ring as asked. No [obstacle]: Android did not take the alarm. */
internal fun ringReason(obstacle: RingObstacle?, timer: Boolean, access: RingAccess): Int = when (obstacle) {
    RingObstacle.NOTIFICATIONS -> R.string.ring_reason_notifications
    RingObstacle.CHANNEL -> R.string.ring_reason_channel
    RingObstacle.SOUND -> R.string.ring_reason_soundless
    RingObstacle.BATTERY -> access.batteryReason()
    RingObstacle.EXACT_ALARMS -> R.string.ring_reason_exact
    null -> if (timer) R.string.ring_reason_refused_timer else R.string.ring_reason_refused_reminder
}

@Composable
private fun solved(findings: Set<RingFinding>): String =
    stringResource(if (findings.any { it.outcome == RingOutcome.NOT_SET }) R.string.ring_solved_timer else R.string.ring_solved)
