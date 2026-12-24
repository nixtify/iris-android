package app.iris.core

import android.content.Context
import app.iris.local.EntryKind
import app.iris.local.LocalEntry
import app.iris.local.LocalStore
import app.iris.local.MutedRings
import app.iris.local.RingAccess
import app.iris.local.RingFinding
import app.iris.local.RingOutcome
import java.util.concurrent.ConcurrentHashMap

/**
 * What the phone answered when the core planned a timer or reminder. A sentence the core carries out without the model comes back as
 * text only, so this is where the app learns that something will not ring. (A turn of the model names it in its results.)
 */
internal class RingNotes {
    /** Null while no sentence is being carried out: nobody asks then. */
    @Volatile private var planned: ConcurrentHashMap<String, Pair<LocalEntry, Boolean>>? = null

    fun begin() { planned = ConcurrentHashMap() }

    fun note(entry: LocalEntry, heard: Boolean) { planned?.put(entry.id, entry to heard) }

    /** Ends what [begin] began: everything planned meanwhile that will not ring as asked. */
    fun end(context: Context): List<RingFinding> {
        val noted = planned?.values.orEmpty(); planned = null
        val access = RingAccess(context); val muted = MutedRings(context); val store = LocalStore(context)
        return noted.mapNotNull { (entry, heard) ->
            // the core takes back a timer nobody would hear; a reminder and a running timer it keeps
            val kept = store.get(entry.id) != null
            val steps = entry.sequence != null
            val allowed = access.notificationsAllowed(entry.kind, steps)
            when {
                !heard && kept -> RingFinding(entry.kind, RingOutcome.SILENT, refused = allowed, steps)
                !heard && entry.kind == EntryKind.TIMER && !allowed -> RingFinding(entry.kind, RingOutcome.NOT_SET, steps = steps)
                heard && kept && !entry.paused && muted.untold(entry.kind, steps) -> RingFinding(entry.kind, RingOutcome.SOUNDLESS, steps = steps)
                heard && kept && !entry.paused && !access.onTime() -> RingFinding(entry.kind, RingOutcome.LATE, steps = steps)
                else -> null
            }
        }
    }
}
