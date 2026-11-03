package org.stypox.dicio.iris.lumo

import java.time.LocalDate

/** Conversation length is local context management, never an estimate/reset of Proton's quota. */
internal class LumoConversationState(val maxMessages: Int = 20) {
    var sent = 0; private set
    var limitBlocked = false; private set
    var limitedOn: LocalDate? = null; private set
    private var preparedKey: String? = null
    private var preparedContext = ""
    fun sent() { sent++ }
    fun restoreCount(value: Int) { sent = value.coerceIn(0, maxMessages) }
    fun needsFreshChat(reserve: Int = 1) = sent > 0 && sent + reserve > maxMessages
    fun ready(key: String, context: String) = context.isNotEmpty() && preparedKey == key && preparedContext == context
    fun prepared(key: String, context: String) { preparedKey = key; preparedContext = context }
    fun invalidate() { preparedKey = null; preparedContext = "" }
    fun freshChat() { sent = 0; invalidate() } // Deliberately retain provider limit state.
    fun hitLimit(day: LocalDate = LocalDate.now()) { limitBlocked = true; limitedOn = day }
    fun restoreLimit(day: String) { runCatching { LocalDate.parse(day) }.getOrNull()?.let { hitLimit(it) } }
    fun retryOnLaterDay(today: LocalDate = LocalDate.now()): Boolean {
        if (limitBlocked && limitedOn?.isBefore(today) == true) { userRetry(); return true }
        return false
    }
    fun userRetry() { limitBlocked = false; limitedOn = null } // A single user-initiated retry; provider still enforces its quota.
}

internal object LumoHybridRouting {
    fun cloud(cloudEnabled: Boolean, allowCloud: Boolean, localFirst: Boolean, dialogPending: Boolean, matchedSkill: String?): Boolean =
        cloudEnabled && allowCloud && !dialogPending && (!localFirst || matchedSkill == "text")
}
