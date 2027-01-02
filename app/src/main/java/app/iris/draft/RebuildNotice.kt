package app.iris.draft

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.iris.core.CoreWorkspace
import app.iris.log.IrisLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** The line in the chat after a rebuild: that it happened, and the way back while there is one. */
sealed interface RebuildNotice {
    /** The yes went through. [step] takes back exactly this rebuild, whatever was asked since. */
    class Kept(private val step: String) : RebuildNotice {
        enum class State { OFFERED, UNDOING, UNDONE }

        var state by mutableStateOf(State.OFFERED)
            private set
        /** Why it could not be taken back the last time, as the core's code; the way back is gone then. */
        var refused by mutableStateOf<String?>(null)
            private set

        /** Takes the rebuild back. It runs to its end also when the line leaves the screen. */
        suspend fun undo(context: Context) {
            if (state != State.OFFERED || !canUndo) return
            state = State.UNDOING; refused = null
            // what came of it too: coming back from another thread would else end here, and the line would say "working" for good
            withContext(NonCancellable) {
                val answer = withContext(Dispatchers.IO) {
                    try { CoreWorkspace.whole(context)?.undo(step)?.let(::JSONObject) } catch (e: Exception) {
                        IrisLog.w("Draft", "undo failed: ${e.javaClass.simpleName}")
                        null
                    }
                }
                if (answer?.optBoolean("ok") == true) state = State.UNDONE
                else { state = State.OFFERED; refused = answer?.optString("error")?.ifBlank { null } ?: "failed" }
            }
        }

        /** Whether another try makes sense: only while a later proposal is still undecided, or after a failure of the store. */
        val canUndo: Boolean get() = refused == null || refused == DRAFT_OPEN || refused == "busy" || refused == "failed"

        private companion object { const val DRAFT_OPEN = "draft_open" }
    }

    /** The no threw the draft away, and with it what the request had changed before there was one: [titles] of that. */
    class TakenBack(val titles: List<String>) : RebuildNotice
}
