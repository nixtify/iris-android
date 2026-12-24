package app.iris.assistant

import android.content.Context
import androidx.core.app.NotificationManagerCompat
import app.iris.agent.AgentResult
import app.iris.local.EntryKind
import app.iris.local.LocalEntry
import app.iris.local.MutedRings
import app.iris.local.RingAccess
import app.iris.local.RingFinding
import app.iris.local.RingObstacle
import app.iris.local.RingOutcome
import org.json.JSONObject

/**
 * The cards that say what the phone does not allow Iris, with the way to change it. They are built from the results of the actions
 * (iris-core, docs/AI_INTEGRATION.md) and shown whatever the model makes of these in its answer.
 */
internal class PermissionCards(private val context: Context) {
    private val muted = MutedRings(context)

    /**
     * For what the model did in a turn, and [rings], the entries it planned: at most one card about ringing and one about the
     * notifications of other apps. That a kind is muted only the phone knows; the model is not told, for the timer does run.
     */
    fun of(actions: List<AgentResult.Action>, rings: List<LocalEntry>): List<ChatCard> = listOfNotNull(
        ring(actions.flatMap(::findings) + rings.map { RingFinding(it.kind, RingOutcome.SOUNDLESS, steps = it.sequence != null) }.filter { muted.untold(it.kind, it.steps) }),
        ChatCard.NotificationAccess.takeIf { actions.any { readsNotifications(it.result) } && context.packageName !in NotificationManagerCompat.getEnabledListenerPackages(context) },
    )

    /** One card for all of [findings]; none when what was in the way is gone by now. */
    fun ring(findings: List<RingFinding>): ChatCard.Ring? {
        // what comes late or without a sound is not worth a word beside something that does not come at all
        val told = findings.filter { it.outcome > RingOutcome.SOUNDLESS }.ifEmpty { findings.filter { it.outcome == RingOutcome.SOUNDLESS } }.ifEmpty { findings }.toSet()
        if (told.any(RingFinding::refused)) return ChatCard.Ring(told)
        return when (RingAccess(context).obstacle(told)) {
            null -> null
            RingObstacle.SOUND -> if (told.any { muted.untold(it.kind, it.steps) }) ChatCard.Ring(told).also { muted.told(told) } else null
            else -> ChatCard.Ring(told)
        }
    }

    private fun findings(action: AgentResult.Action): List<RingFinding> {
        val result = action.result
        return when {
            action.id == "entry.undo" -> result.optJSONArray("undone")?.let { undone ->
                (0 until undone.length()).mapNotNull { i -> undone.optJSONObject(i)?.let { finding(kind(it.optString("kind")), it) } }
            }.orEmpty()
            else -> listOfNotNull(finding(kind(action.id.substringBefore('.')), result, steps = action.id == "timer.sequence"))
        }
    }

    private fun kind(name: String): EntryKind? = when (name) { "timer" -> EntryKind.TIMER; "reminder" -> EntryKind.REMINDER; else -> null }

    private fun finding(kind: EntryKind?, result: JSONObject, steps: Boolean = false): RingFinding? {
        val denied = result.optString("permission") == OWN_NOTIFICATIONS
        return when {
            kind == null -> null
            result.optString("error") == "denied" && denied -> RingFinding(kind, RingOutcome.NOT_SET, steps = steps)
            // The core asks whether a timer is noticed and does not know that the steps have a channel of their own: it only says that it failed.
            steps && result.optString("error") == "failed" && !RingAccess(context).notificationsAllowed(kind, steps = true) -> RingFinding(kind, RingOutcome.NOT_SET, steps = true)
            result.has("will_ring") && !result.optBoolean("will_ring") -> RingFinding(kind, RingOutcome.SILENT, refused = !denied, steps)
            result.optBoolean("may_ring_late") -> RingFinding(kind, RingOutcome.LATE, steps = steps)
            else -> null
        }
    }

    private fun readsNotifications(result: JSONObject) = OTHERS_NOTIFICATIONS in listOf(result.optString("permission"), result.optString("may_need_permission"))

    private companion object {
        /** Iris' own notifications: without them no timer and no reminder is noticed. */
        const val OWN_NOTIFICATIONS = "own_notifications"
        /** Reading those of other apps, another setting in another place. */
        const val OTHERS_NOTIFICATIONS = "notifications"
    }
}
