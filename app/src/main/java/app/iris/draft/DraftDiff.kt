package app.iris.draft

import org.json.JSONArray
import org.json.JSONObject

/** What became of one thing in a waiting draft, in the order in which a row shows it first. */
internal enum class ChangeKind { ADDED, REMOVED, MERGED, MOVED, CHANGED }

/** One changed thing, as `Workspace.query({"get":"draft"})` of the core reports it. Nothing of it comes from the model. */
internal data class DraftRow(
    val kinds: List<ChangeKind>,
    /** `folder`, `note`, `tag`, `list`, `section`, `list_item`, `place` or `reminder`. */
    val obj: String,
    val id: String,
    val title: String,
    /** The names above it, from the top, where it is now. */
    val path: List<String> = emptyList(),
    val from: List<String>? = null,
    val into: String? = null,
    /** What the title was, when it is another one now. */
    val wasTitle: String? = null,
    val tagsGiven: List<String> = emptyList(),
    val tagsTaken: List<String> = emptyList(),
    /** How many lines of its text differ; the comparison itself is read when the row is opened. */
    val textLines: Int? = null,
    /** It stays, but words of it are gone. */
    val loses: Boolean = false,
    /** What else differs, by the column: before and now, null for nothing there. */
    val fields: Map<String, Pair<Any?, Any?>> = emptyMap(),
) {
    /** Text can be compared for notes and for the description of an item. */
    val opens: Boolean get() = textLines != null && (obj == NOTE || obj == ITEM)

    companion object {
        const val NOTE = "note"
        const val ITEM = "list_item"
    }
}

internal data class DraftCounts(val added: Int = 0, val removed: Int = 0, val merged: Int = 0, val changed: Int = 0, val moved: Int = 0, val unchanged: Int = 0) {
    operator fun plus(o: DraftCounts) = DraftCounts(added + o.added, removed + o.removed, merged + o.merged, changed + o.changed, moved + o.moved, unchanged + o.unchanged)
}

internal data class DraftDiff(val revision: Long, val counts: Map<String, DraftCounts>, val rows: List<DraftRow>, val done: List<DraftRow>) {
    val total: DraftCounts get() = counts.values.fold(DraftCounts(), DraftCounts::plus)
    /** How many things of [obj] go, or lose words: what a yes must name. */
    fun deletes(obj: String): Int = (counts[obj]?.removed ?: 0) + rows.count { it.obj == obj && it.loses }

    companion object {
        /** Null when the core says that there is no such draft, or cannot read it. */
        fun parse(json: JSONObject): DraftDiff? {
            if (!json.optBoolean("ok")) return null
            val counts = json.getJSONObject("counts")
            return DraftDiff(
                json.optLong("revision"),
                counts.keys().asSequence().associateWith { key -> counts.getJSONObject(key).counts() },
                json.getJSONArray("rows").map(::row),
                json.optJSONArray("done")?.map(::row).orEmpty(),
            )
        }

        private fun JSONObject.counts() = DraftCounts(optInt("added"), optInt("removed"), optInt("merged"), optInt("changed"), optInt("moved"), optInt("unchanged"))

        private fun row(o: JSONObject) = DraftRow(
            o.optJSONArray("kinds")?.let { a -> (0 until a.length()).mapNotNull { kind(a.getString(it)) } }.orEmpty(),
            o.getString("object"), o.getString("id"), o.optString("title"),
            o.strings("path").orEmpty(), o.strings("from"),
            o.optJSONObject("into")?.optString("title"),
            o.optJSONObject("was")?.let { it.optString("title").ifBlank { it.optString("name") } }?.takeIf { it.isNotBlank() && it != o.optString("title") },
            o.strings("tags_given").orEmpty(), o.strings("tags_taken").orEmpty(),
            if (o.has("text")) o.getInt("text") else null,
            o.optBoolean("loses"), fields(o),
        )

        /** The title, or the name of a folder or a list, is told as [DraftRow.wasTitle]. */
        private fun fields(o: JSONObject): Map<String, Pair<Any?, Any?>> {
            val was = o.optJSONObject("was") ?: return emptyMap()
            val now = o.optJSONObject("now") ?: JSONObject()
            fun JSONObject.value(key: String): Any? = opt(key)?.takeIf { it != JSONObject.NULL && it != "" }
            return (was.keys().asSequence() + now.keys().asSequence()).filter { it != "title" && it != "name" }.distinct().associateWith { was.value(it) to now.value(it) }
        }

        private fun kind(name: String) = ChangeKind.entries.firstOrNull { it.name.equals(name, ignoreCase = true) }

        private fun JSONObject.strings(name: String): List<String>? = optJSONArray(name)?.let { a -> List(a.length()) { a.getString(it) } }

        private fun <T> JSONArray.map(one: (JSONObject) -> T): List<T> = List(length()) { one(getJSONObject(it)) }
    }
}

/** A piece of a compared line; [marked]: this part differs. */
internal data class TextPiece(val text: String, val marked: Boolean)

internal enum class TextSide { BOTH, OLD, NEW }

internal data class TextLine(val side: TextSide, val pieces: List<TextPiece>)

/** The text of one row before and after: line by line where the core had the time to compare, else both whole. */
internal sealed interface DraftText {
    data class Places(val places: List<List<TextLine>>) : DraftText
    data class Whole(val old: String, val new: String) : DraftText

    companion object {
        fun parse(json: JSONObject): DraftText? {
            if (!json.optBoolean("ok")) return null
            val places = json.optJSONArray("places") ?: return Whole(json.optString("old"), json.optString("new"))
            return Places(List(places.length()) { i ->
                val lines = places.getJSONObject(i).getJSONArray("lines")
                List(lines.length()) { j ->
                    val line = lines.getJSONObject(j)
                    val pieces = line.getJSONArray("pieces")
                    TextLine(
                        TextSide.valueOf(line.getString("side").uppercase()),
                        List(pieces.length()) { k -> pieces.getJSONObject(k).let { TextPiece(it.getString("text"), it.optBoolean("marked")) } },
                    )
                }
            })
        }
    }
}
