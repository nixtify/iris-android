package app.iris.local

import android.content.Context

/**
 * Which kinds of ringing the user was told are muted. They are told once: whoever muted them on purpose is not asked again with every
 * timer, and whoever turned the sound on again hears of it when it is off the next time.
 */
internal class MutedRings(private val context: Context) {
    private val prefs = context.getSharedPreferences("iris-local", Context.MODE_PRIVATE)
    private val access = RingAccess(context)

    /** Whether [kind] is muted and the user does not know it from Iris. */
    fun untold(kind: EntryKind): Boolean { look(); return access.soundless(kind) && !prefs.getBoolean(key(kind), false) }

    fun told(kinds: Collection<EntryKind>) = prefs.edit().apply { kinds.filter(access::soundless).forEach { putBoolean(key(it), true) } }.apply()

    /** Forgets what is heard again. Android does not report such a change, so Iris looks whenever it plans. */
    fun look() {
        val heard = KINDS.filter { prefs.contains(key(it)) && !access.soundless(it) }
        if (heard.isNotEmpty()) prefs.edit().apply { heard.forEach { remove(key(it)) } }.apply()
    }

    private fun key(kind: EntryKind) = "ring_muted_told_${kind.name.lowercase()}"

    private companion object { val KINDS = listOf(EntryKind.TIMER, EntryKind.REMINDER) }
}
