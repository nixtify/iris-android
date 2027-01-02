package app.iris.notes

import android.content.Context
import app.iris.core.CoreBridge
import app.iris.core.CoreWorkspace
import app.iris.core.wellFormed
import org.json.JSONArray
import org.json.JSONObject
import uniffi.iris_ffi.InternalException
import uniffi.iris_ffi.Workspace

/**
 * What the pages of the notes and of the lists say to the core's workspace, and its answers in the words of the app. Throws [NotesFailed]
 * when the store cannot do it. [part] is what the page is about.
 */
internal class NotesCore(private val context: Context, private val part: CoreWorkspace.Part = CoreWorkspace.Part.Notes) {
    /** For whatever changes something, and for reading what a change needs: not before every old entry of the [part] is in the workspace. */
    fun workspace(): Workspace = CoreWorkspace.ready(context, part) ?: throw NotesFailed("not_ready")

    fun ask(query: JSONObject, file: Workspace = workspace()): JSONObject = tryAsk(query, file).also { if (!it.getBoolean("ok")) throw NotesFailed(it.getString("error")) }

    /** Null when what is asked about is not there. */
    fun find(query: JSONObject, file: Workspace = workspace()): JSONObject? {
        val answer = tryAsk(query, file)
        return if (answer.getBoolean("ok")) answer else if (answer.getString("error") == "not_found") null else throw NotesFailed(answer.getString("error"))
    }

    private fun tryAsk(query: JSONObject, file: Workspace) = JSONObject(call { file.query(query.toString().wellFormed()) })

    fun apply(change: JSONObject): Answer = apply(listOf(change))

    /** All [changes] or none, as one step. */
    fun apply(changes: List<JSONObject>): Answer {
        val answer = send(changes)
        return if (answer.getBoolean("ok")) Answer.Done(answer.text("step")) else Answer.Refused(why(answer, changes))
    }

    /** Carries out [make], and then with the id of what it made what [then] says, all as one step. Nothing stays of it when a part is refused. */
    fun apply(make: JSONObject, then: (id: String) -> List<JSONObject>): Answer {
        val made = send(listOf(make), keepOpen = true)
        if (!made.getBoolean("ok")) return Answer.Refused(why(made, listOf(make)))
        val step = made.getString("step")
        val changes = then(made.getJSONArray("ids").getString(0))
        val answer = send(changes, step)
        if (answer.getBoolean("ok")) return Answer.Done(step)
        send(emptyList(), step)
        undo(step)
        return Answer.Refused(why(answer, changes))
    }

    /**
     * Carries out [changes] as part of [step], or of a new one when that is null or has been closed. It stays open until [end], so that
     * all that is written in one go is taken back together. Returns the step and the id of what the first change made, if it made something.
     */
    fun write(changes: List<JSONObject>, step: String?, refused: (Refusal) -> Written, done: (step: String, made: String?) -> Written): Written {
        var answer = send(changes, step, keepOpen = true)
        if (step != null && !answer.getBoolean("ok") && answer.getString("error") in NoLongerOpen) answer = send(changes, keepOpen = true)
        return if (answer.getBoolean("ok")) done(answer.getString("step"), answer.getJSONArray("ids").let { if (it.isNull(0)) null else it.getString(0) }) else refused(why(answer, changes))
    }

    fun end(step: String) { send(emptyList(), step) }

    /** The request goes on with the open [step], and leaves it open when [keepOpen]. */
    private fun send(changes: List<JSONObject>, step: String? = null, keepOpen: Boolean = false): JSONObject {
        val request = JSONObject().put("changes", JSONArray(changes)).putOpt("step", step).put("keep_open", keepOpen)
        return JSONObject(call { workspace().apply(request.toString().wellFormed()) })
    }

    fun undo(step: String): Undone {
        val answer = JSONObject(call { workspace().undo(step) })
        if (answer.getBoolean("ok")) return Undone.Back(answer.getString("step"), answer.getJSONArray("lost").map { it.optString("tag").ifEmpty { it.getString("title") } }.distinct())
        return if (answer.getString("error") in setOf("changed_since", "gone")) Undone.Late else throw NotesFailed(answer.getString("error"))
    }

    /** `field` says which of the [changes] it was about and which part of it, such as `changes[1].name` or `changes[0].add[2]`. */
    private fun why(refused: JSONObject, changes: List<JSONObject>): Refusal {
        val field = Field.matchEntire(refused.optString("field"))
        val change = field?.let { changes.getOrNull(it.groupValues[1].toInt()) }
        val part = field?.groupValues?.get(2)
        return when (val error = refused.getString("error")) {
            "not_found" -> Refusal.Gone
            "cycle" -> Refusal.InItself
            "name_taken" -> Refusal.NameTaken(refused.getString("name"))
            "invalid" -> {
                val tooLong = refused.optString("fault") == "too_long"
                val tag = field?.groupValues?.get(3)?.toIntOrNull()?.let { change?.optJSONArray(part)?.optString(it) }
                val given = tag ?: change?.text("name").orEmpty()
                when {
                    part == "title" -> if (tooLong) Refusal.TitleTooLong else Refusal.TitleUnusable
                    tooLong -> Refusal.NameTooLong(given, if (tag != null) TAG_MAX else FOLDER_MAX)
                    else -> Refusal.NameUnusable(given)
                }
            }
            else -> throw NotesFailed(error)
        }
    }

    private fun call(what: () -> String): String = try { what() } catch (_: InternalException) { CoreBridge.reset(); throw NotesFailed("panic") }

    private companion object {
        val Field = Regex("""changes\[(\d+)]\.(\w+)(?:\[(\d+)])?""")
        val NoLongerOpen = setOf("step_closed", "gone")
        /** The core's own limits (`iris-store`, notes/folder.rs, lists/list.rs and tags.rs). */
        const val FOLDER_MAX = 80
        const val TAG_MAX = 40
    }
}

internal fun change(what: String, vararg with: Pair<String, Any?>) = JSONObject().put("do", what).also { change -> with.forEach { (name, value) -> change.put(name, value ?: JSONObject.NULL) } }
internal fun query(what: String, vararg with: Pair<String, Any?>) = JSONObject().put("get", what).also { query -> with.forEach { (name, value) -> query.put(name, value ?: JSONObject.NULL) } }
internal fun JSONObject.text(name: String): String? = if (isNull(name)) null else getString(name)
internal fun JSONObject.texts(name: String): List<String> = getJSONArray(name).let { texts -> List(texts.length(), texts::getString) }
internal fun <T> JSONArray.map(of: (JSONObject) -> T): List<T> = List(length()) { of(getJSONObject(it)) }
