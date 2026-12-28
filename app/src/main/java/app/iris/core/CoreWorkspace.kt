package app.iris.core

import android.content.Context
import app.iris.local.LocalEntry
import app.iris.local.LocalStore
import app.iris.log.IrisLog
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import uniffi.iris_ffi.InternalException
import uniffi.iris_ffi.Workspace
import uniffi.iris_ffi.WorkspaceException
import uniffi.iris_ffi.WorkspaceListener

/**
 * The file in which the core keeps the notes, opened once per process. Only the core reads and writes it; the pages and the core's own tools
 * go through the same [Workspace]. Nothing here belongs on the main thread.
 */
internal object CoreWorkspace {
    /** What can be done with the notes right now. */
    enum class Access {
        Full,
        /** All of them can be read. Old ones have not moved out of their old place yet: one that is deleted now would come back with them. */
        ReadOnly,
        /** The file cannot be opened. Only what has not moved into it can be shown. */
        Closed,
        /** Like [Closed]: a newer version of the app has written it. */
        Newer,
    }

    /** The notes as they can be reached now. [old] are those that are not in [file] yet, or may not be. */
    class Now(val file: Workspace?, val old: List<LocalEntry>, val access: Access)

    private val changed = MutableStateFlow(0L)
    /** Counts the changes, whoever makes them: a page, the model, an undo. */
    val changes: StateFlow<Long> = changed.asStateFlow()

    private var file: Workspace? = null
    private var moved = false

    /** The workspace for whoever changes something, and for the core. Null until every old note is in it; each call tries that again. */
    fun ready(context: Context): Workspace? = now(context).run { file.takeIf { access == Access.Full } }

    @Synchronized
    fun now(context: Context): Now {
        val old = OldNotes(LocalStore(context))
        val open = try { file ?: open(context).also { file = it } } catch (e: WorkspaceException.Failed) {
            IrisLog.w("Notes", "the workspace does not open: ${e.code}")
            return Now(null, old.rows(), if (e.code == "newer") Access.Newer else Access.Closed)
        }
        if (!moved) moved = try { old.moveTo(open) } catch (e: Exception) {
            // the class only: a message may quote a note
            IrisLog.w("Notes", "moving the old notes failed: ${e.javaClass.simpleName}")
            if (e is InternalException) forget()
            false
        }
        return if (moved) Now(open, emptyList(), Access.Full) else Now(open, old.rows(), Access.ReadOnly)
    }

    private fun open(context: Context): Workspace {
        val dir = File(context.applicationContext.filesDir, "core").apply { mkdirs() }
        return Workspace.open(dir.path, object : WorkspaceListener {
            // on the thread of the change, while the core may be at work: it only leaves word
            override fun changed(tables: List<String>) = changed.update { it + 1 }
        })
    }

    /** After a panic of the core the locks in it stay unusable: the next use opens the file anew. */
    @Synchronized
    fun forget() { file = null; moved = false }
}
