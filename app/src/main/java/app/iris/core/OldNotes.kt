package app.iris.core

import app.iris.local.EntryKind
import app.iris.local.LocalEntry
import app.iris.local.LocalStore
import app.iris.log.IrisLog
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject
import uniffi.iris_ffi.Workspace

/** The notes from before the core kept them: rows of the app's own table. Nothing writes them any more, they only move out. */
internal class OldNotes(private val store: LocalStore) {
    fun rows(): List<LocalEntry> = store.all(EntryKind.NOTE)

    /**
     * Moves all of them into [workspace], under their ids and with their times. True when none is left here. The rows go only after the
     * core has kept the notes, so whatever ends this on the way, the next run goes on: what is there already is not added again.
     */
    fun moveTo(workspace: Workspace): Boolean {
        val rows = rows()
        if (rows.isEmpty()) return true
        val request = JSONObject().put("lang", Locale.getDefault().language).put("entries", JSONArray(rows.map(CoreBridge::json)))
        val answer = JSONObject(workspace.importLegacy(request.toString().wellFormed()))
        if (!answer.optBoolean("ok")) return stay(answer.optString("error"))
        // the rows are the only other copy, so their notes are looked for before these go
        val kept = JSONObject(workspace.query("""{"get":"notes"}""")).optJSONArray("notes") ?: return stay("unread")
        val ids = (0 until kept.length()).mapTo(HashSet()) { kept.getJSONObject(it).getString("id") }
        if (!rows.all { it.id in ids }) return stay("missing")
        store.deleteNotes(rows.map { it.id })
        IrisLog.i("Notes", "${rows.size} notes moved into the workspace")
        return true
    }

    private fun stay(why: String): Boolean {
        IrisLog.w("Notes", "the old notes stay for now: $why")
        return false
    }
}
