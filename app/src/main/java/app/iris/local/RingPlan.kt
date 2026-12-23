package app.iris.local

import android.content.Context
import android.util.AtomicFile
import app.iris.log.IrisLog
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * What the plan knows of one open timer or reminder: when it rings ([times], the next first; more than one only when it repeats), and
 * the last of these times it was [shown] for before the phone was unlocked. Whether it was stopped then, the screen tells.
 */
internal data class PlannedRing(val id: String, val kind: EntryKind, val times: List<Long>, val shown: Long? = null) {
    /** What rings next: the last time missed, so that several missed ones ring once, otherwise the first to come. */
    fun next(now: Long): Long? {
        val left = times.filter { shown == null || it > shown }
        return left.lastOrNull { it <= now } ?: left.firstOrNull()
    }
}

/**
 * A copy of what is open, in the storage Android can read before the phone is unlocked for the first time after a restart. Everybody
 * who holds the phone could read it there, so it says when something rings and never what it is about. The database stays the truth:
 * [LocalStore] writes the copy anew with every change, and [ReminderScheduler] takes over what happened while only the copy was there.
 * Used under [LocalStore.lock].
 */
internal class RingPlan(private val context: Context) {
    private val file by lazy { AtomicFile(File(context.createDeviceProtectedStorageContext().filesDir, FILE)) }

    fun read(): List<PlannedRing> = try {
        JSONArray(file.readFully().decodeToString()).let { a -> List(a.length()) { ring(a.getJSONObject(it)) } }
    } catch (_: FileNotFoundException) {
        // nothing was ever planned
        emptyList()
    } catch (e: IOException) { unreadable(e) } catch (e: JSONException) { unreadable(e) } catch (e: IllegalArgumentException) { unreadable(e) }

    /** The plan for [open], the entries of the database. What rang before the unlocking stays noted until it was taken over. */
    fun mirror(open: List<LocalEntry>) {
        val noted = read().filter { it.shown != null }
        write(noted + open.filter { entry -> entry.rings && noted.none { it.id == entry.id } }.map(::planned))
    }

    /** The plan for [open], and nothing else: what rang before the unlocking is in the database now. */
    fun replace(open: List<LocalEntry>) = write(open.filter { it.rings }.map(::planned))

    fun note(ring: PlannedRing) = write(read().map { if (it.id == ring.id) ring else it })

    private fun write(rings: List<PlannedRing>) {
        if (rings == read()) return
        try {
            val out = file.startWrite()
            try { out.write(JSONArray(rings.map(::json)).toString().encodeToByteArray()); file.finishWrite(out) }
            catch (e: IOException) { file.failWrite(out); throw e }
        } catch (e: IOException) { IrisLog.w("Reminder", "the plan for a restart was not written: ${e.javaClass.simpleName}") }
    }

    private fun unreadable(e: Exception): List<PlannedRing> {
        IrisLog.w("Reminder", "the plan for a restart is unreadable: ${e.javaClass.simpleName}")
        return emptyList()
    }

    private fun planned(entry: LocalEntry) = PlannedRing(entry.id, entry.kind, entry.times().take(TIMES).toList())

    private fun json(ring: PlannedRing) = JSONObject().put("id", ring.id).put("kind", ring.kind.name).put("times", JSONArray(ring.times))
        .apply { ring.shown?.let { put("shown", it) } }

    private fun ring(o: JSONObject) = PlannedRing(o.getString("id"), EntryKind.valueOf(o.getString("kind")),
        o.getJSONArray("times").let { a -> List(a.length(), a::getLong) }, if (o.has("shown")) o.getLong("shown") else null)

    companion object {
        const val FILE = "ring-plan.json"
        /** How many times of a repeating reminder are noted: a week of a daily one, should the phone stay locked that long. */
        const val TIMES = 7
    }
}
