package app.iris.assistant

import android.content.Context
import androidx.core.app.NotificationManagerCompat
import app.iris.agent.AgentResult
import app.iris.local.EntryKind
import app.iris.local.RingAccess
import app.iris.local.RingFinding
import app.iris.local.RingOutcome
import org.json.JSONObject

/**
 * The cards that say what the phone does not allow Iris, with the way to change it. They are built from the results of the actions
 * (iris-core, docs/AI_INTEGRATION.md) and shown whatever the model makes of these in its answer.
 */
internal class PermissionCards(private val context: Context) {
    /** For what the model did in a turn: at most one card about ringing and one about the notifications of other apps. */
    fun of(actions: List<AgentResult.Action>): List<ChatCard> = listOfNotNull(
        ring(actions.flatMap(::findings)),
        ChatCard.NotificationAccess.takeIf { actions.any { readsNotifications(it.result) } && context.packageName !in NotificationManagerCompat.getEnabledListenerPackages(context) },
    )

    /** One card for all of [findings]; none when what was in the way is gone by now. */
    fun ring(findings: List<RingFinding>): ChatCard.Ring? {
        // what comes late is not worth a word beside something that does not come at all
        val told = findings.filter { it.outcome != RingOutcome.LATE }.ifEmpty { findings }.toSet()
        return ChatCard.Ring(told).takeIf { told.any(RingFinding::refused) || RingAccess(context).obstacle(told) != null }
    }

    private fun findings(action: AgentResult.Action): List<RingFinding> {
        val result = action.result
        return when {
            action.id == "entry.undo" -> result.optJSONArray("undone")?.let { undone ->
                (0 until undone.length()).mapNotNull { i -> undone.optJSONObject(i)?.let { finding(kind(it.optString("kind")), it) } }
            }.orEmpty()
            else -> listOfNotNull(finding(kind(action.id.substringBefore('.')), result))
        }
    }

    private fun kind(name: String): EntryKind? = when (name) { "timer" -> EntryKind.TIMER; "reminder" -> EntryKind.REMINDER; else -> null }

    private fun finding(kind: EntryKind?, result: JSONObject): RingFinding? {
        val denied = result.optString("permission") == OWN_NOTIFICATIONS
        return when {
            kind == null -> null
            result.optString("error") == "denied" && denied -> RingFinding(kind, RingOutcome.NOT_SET)
            result.has("will_ring") && !result.optBoolean("will_ring") -> RingFinding(kind, RingOutcome.SILENT, refused = !denied)
            result.optBoolean("may_ring_late") -> RingFinding(kind, RingOutcome.LATE)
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
