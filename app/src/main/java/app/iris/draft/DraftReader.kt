package app.iris.draft

import android.content.Context
import app.iris.core.CoreWorkspace
import app.iris.log.IrisLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import uniffi.iris_ffi.InternalException

/**
 * Reads a waiting draft from the core's workspace, which the core's own tools use too. Comparing two long texts can take half a second,
 * so nothing of it runs on the main thread.
 */
internal interface DraftSource {
    /** Null when the draft is gone or cannot be read. */
    suspend fun diff(draft: String): DraftDiff?
    suspend fun text(draft: String, obj: String, id: String): DraftText?
}

internal class CoreDrafts(private val context: Context) : DraftSource {
    override suspend fun diff(draft: String): DraftDiff? = ask(JSONObject().put("get", "draft").put("draft", draft), DraftDiff::parse)

    override suspend fun text(draft: String, obj: String, id: String): DraftText? =
        ask(JSONObject().put("get", "draft_text").put("draft", draft).put("object", obj).put("id", id), DraftText::parse)

    private suspend fun <T> ask(request: JSONObject, read: (JSONObject) -> T?): T? = withContext(Dispatchers.IO) {
        try {
            CoreWorkspace.whole(context)?.let { read(JSONObject(it.query(request.toString()))) }
        } catch (e: InternalException) {
            CoreWorkspace.forget()
            null
        } catch (e: Exception) {
            // the class only: a message may quote a note
            IrisLog.w("Draft", "reading the draft failed: ${e.javaClass.simpleName}")
            null
        }
    }
}
