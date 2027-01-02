package app.iris.core

import app.iris.local.EntryKind
import app.iris.local.LocalEntry
import app.iris.local.LocalStore
import app.iris.log.IrisLog
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject
import uniffi.iris_ffi.Workspace

/** What the core keeps now, from before it did: rows of the app's own table, all of one [part]. Nothing writes them any more, they only move out. */
internal class OldEntries(private val store: LocalStore, private val part: CoreWorkspace.Part) {
    fun rows(): List<LocalEntry> = store.all(part.kind)

    /**
     * Moves all of them into [workspace], under their ids and with their times. True when none is left here. The rows go only after the
     * core has kept them, so whatever ends this on the way, the next run goes on: what is there already is not added again.
     */
    fun moveTo(workspace: Workspace): Boolean {
        val rows = rows()
        if (rows.isEmpty()) return true
        val request = JSONObject().put("lang", Locale.getDefault().language).put("entries", JSONArray(rows.map(CoreBridge::json)))
        val answer = JSONObject(workspace.importLegacy(request.toString().wellFormed()))
        if (!answer.optBoolean("ok")) return stay(answer.optString("error"))
        // the rows are the only other copy, so what became of them is looked for before these go
        val kept = kept(workspace) ?: return stay("unread")
        if (!rows.all { it.id in kept }) return stay("missing")
        store.deleteMoved(part.kind, rows.map { it.id })
        IrisLog.i(part.log, "${rows.size} moved into the workspace")
        return true
    }

    /** The ids of everything of this part in [workspace], null when it does not say. */
    private fun kept(workspace: Workspace): Set<String>? {
        fun ask(query: JSONObject) = JSONObject(workspace.query(query.toString())).takeIf { it.optBoolean("ok") }
        fun ids(rows: JSONArray) = List(rows.length()) { rows.getJSONObject(it).getString("id") }
        if (part == CoreWorkspace.Part.Notes) return ask(JSONObject().put("get", "notes"))?.let { ids(it.getJSONArray("notes")).toSet() }
        val here = CoreWorkspace.here()
        val lists = ask(JSONObject().put("get", "lists").put("here", here)) ?: return null
        return ids(lists.getJSONArray("lists")).flatMapTo(HashSet()) { list ->
            val found = ask(JSONObject().put("get", "list").put("id", list).put("here", here)) ?: return null
            val sections = found.getJSONArray("sections")
            ids(found.getJSONArray("items")) + List(sections.length()) { ids(sections.getJSONObject(it).getJSONArray("items")) }.flatten()
        }
    }

    private fun stay(why: String): Boolean {
        IrisLog.w(part.log, "the old entries stay for now: $why")
        return false
    }
}
