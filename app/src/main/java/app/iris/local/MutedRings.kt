package app.iris.local

import android.content.Context

/**
 * Which kinds of ringing the user was told are muted. They are told once: whoever muted them on purpose is not asked again with every
 * timer, and whoever turned the sound on again hears of it when it is off the next time.
 */
internal class MutedRings(private val context: Context) {
    private val prefs = context.getSharedPreferences("iris-local", Context.MODE_PRIVATE)
    private val access = RingAccess(context)

    /** Whether entries of [kind] are muted and the user does not know it from Iris. [steps]: also between the steps of a sequence. */
    fun untold(kind: EntryKind, steps: Boolean = false): Boolean {
        look()
        return access.mutedChannels(kind, steps).any { !prefs.getBoolean(key(it), false) }
    }

    fun told(findings: Collection<RingFinding>) = prefs.edit().apply {
        findings.flatMap { access.mutedChannels(it.kind, it.steps) }.forEach { putBoolean(key(it), true) }
    }.apply()

    /** Forgets what is heard again. Android does not report such a change, so Iris looks whenever it plans. */
    fun look() {
        val heard = NAMES.keys.filter { prefs.contains(key(it)) && !access.muted(it) }
        if (heard.isNotEmpty()) prefs.edit().apply { heard.forEach { remove(key(it)) } }.apply()
    }

    private fun key(channel: String) = "ring_muted_told_${NAMES.getValue(channel)}"

    private companion object {
        /** The channels by the names they are stored under. */
        val NAMES = mapOf(ReminderScheduler.TIMER_RING to "timer", ReminderScheduler.REMINDERS to "reminder", ReminderScheduler.TIMER_STEP to "timer_step")
    }
}
