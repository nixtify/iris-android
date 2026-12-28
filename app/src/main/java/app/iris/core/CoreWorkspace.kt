package app.iris.core

import android.content.Context
import app.iris.local.EntryKind
import app.iris.local.LocalEntry
import app.iris.local.LocalStore
import app.iris.log.IrisLog
import java.io.File
import java.time.ZoneId
import java.util.EnumSet
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONObject
import uniffi.iris_ffi.InternalException
import uniffi.iris_ffi.Workspace
import uniffi.iris_ffi.WorkspaceException
import uniffi.iris_ffi.WorkspaceListener

/**
 * The file in which the core keeps the notes and the lists, opened once per process. Only the core reads and writes it; the pages and the
 * core's own tools go through the same [Workspace]. Nothing here belongs on the main thread.
 */
internal object CoreWorkspace {
    /** What the app kept in its own table before. Each part moves by itself, so that one that cannot move does not lock the other. */
    enum class Part(val kind: EntryKind, val log: String) { Notes(EntryKind.NOTE, "Notes"), Lists(EntryKind.LIST_ITEM, "Lists") }

    /** What can be done with a part right now. */
    enum class Access {
        Full,
        /** All of it can be read. The old entries have not moved out of their old place yet: one that is deleted now would come back with them. */
        ReadOnly,
        /** The file cannot be opened. Only what has not moved into it can be shown. */
        Closed,
        /** Like [Closed]: a newer version of the app has written it. */
        Newer,
    }

    /** A part as it can be reached now. [old] are the entries that are not in [file] yet, or may not be. */
    class Now(val file: Workspace?, val old: List<LocalEntry>, val access: Access)

    private val changed = MutableStateFlow(0L)
    /** Counts the changes, whoever makes them: a page, the model, an undo. */
    val changes: StateFlow<Long> = changed.asStateFlow()

    private val drafted = MutableStateFlow(0L)
    /** Counts the times a rebuild was begun, shown, worked on again or ended. Nothing in the file has changed by it. */
    val drafts: StateFlow<Long> = drafted.asStateFlow()

    private var file: Workspace? = null
    private val moved = EnumSet.noneOf(Part::class.java)

    /** The workspace for a page that changes [part]. Null until every old entry of it is in it; each call tries that again. */
    fun ready(context: Context, part: Part): Workspace? = now(context, part).run { file.takeIf { access == Access.Full } }

    /**
     * The workspace for the core, which gets it whole or not at all: with old entries still outside, it would say that a list is empty, and
     * begin a second one of the same name.
     */
    fun whole(context: Context): Workspace? = Part.entries.map { ready(context, it) }.takeIf { null !in it }?.first()

    /** Where and when the person is, as the workspace has to know for what is due. */
    fun here(): JSONObject = JSONObject().put("now", System.currentTimeMillis()).put("zone", ZoneId.systemDefault().id)

    @Synchronized
    fun now(context: Context, part: Part): Now {
        val old = OldEntries(LocalStore(context), part)
        val open = try { file ?: open(context).also { file = it } } catch (e: WorkspaceException.Failed) {
            IrisLog.w(part.log, "the workspace does not open: ${e.code}")
            return Now(null, old.rows(), if (e.code == "newer") Access.Newer else Access.Closed)
        }
        if (part !in moved) try { if (old.moveTo(open)) moved += part } catch (e: Exception) {
            // the class only: a message may quote an entry
            IrisLog.w(part.log, "moving the old entries failed: ${e.javaClass.simpleName}")
            if (e is InternalException) forget()
        }
        return if (part in moved) Now(open, emptyList(), Access.Full) else Now(open, old.rows(), Access.ReadOnly)
    }

    private fun open(context: Context): Workspace {
        val dir = File(context.applicationContext.filesDir, "core").apply { mkdirs() }
        return Workspace.open(dir.path, object : WorkspaceListener {
            // on the thread of the change, while the core may be at work: it only leaves word
            override fun changed(tables: List<String>) = if (tables == DRAFT) drafted.update { it + 1 } else changed.update { it + 1 }
        })
    }

    /** Whether a rebuild is being worked out or waits for the person's answer; null when neither, or the file does not open. */
    fun rebuild(context: Context): Rebuild? {
        val answer = whole(context)?.query(JSONObject().put("get", "about").toString()) ?: return null
        return when (JSONObject(answer).optString("draft")) {
            "building" -> Rebuild.BUILDING
            "waiting" -> Rebuild.WAITING
            else -> null
        }
    }

    private val DRAFT = listOf("draft")

    enum class Rebuild { BUILDING, WAITING }

    /** After a panic of the core the locks in it stay unusable: the next use opens the file anew. */
    @Synchronized
    fun forget() { file = null; moved.clear() }
}
