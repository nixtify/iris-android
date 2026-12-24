package app.iris.assistant

import android.content.Context
import app.iris.capabilities.Capabilities
import app.iris.capabilities.HostArgs
import app.iris.capabilities.HostResult
import app.iris.core.CoreBridge
import java.util.Locale
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.json.JSONObject

/**
 * How the phone's own answers have something done. What did something is reported to the core, so that "rückgängig" means it and not what
 * came before.
 */
internal class OwnActions(private val context: Context) {
    private val capabilities by lazy { Capabilities.of(context) }

    /**
     * By the same capability the model calls; the sentence is then made from its data. It finishes what it began although the user ended
     * the line; the answer to that line ends here.
     */
    suspend fun run(action: String, locale: Locale, vararg args: Pair<String, Any?>): HostResult {
        suspend fun result() = capabilities.run(action, HostArgs(JSONObject(mapOf(*args)), locale))
        val result = if (capabilities.acts(action)) reported(action, *args, nothing = { it !is HostResult.Ok }) { result() } else result()
        currentCoroutineContext().ensureActive()
        return result
    }

    /**
     * [work], which has no capability, and its report. [action] and [args] are named as in the core's registry. Only when [nothing] says of
     * the result that surely nothing was done is there no report. In doubt there is one, also when the user ends the line in the middle or
     * [work] throws: "undo" may then name something that did not happen, but never takes back something older without a word.
     */
    suspend fun <T> reported(action: String, vararg args: Pair<String, Any?>, nothing: (T) -> Boolean = { false }, work: suspend () -> T): T {
        currentCoroutineContext().ensureActive()   // whoever is cancelled already begins nothing
        var done = true
        try {
            return work().also { done = !nothing(it) }
        } finally {
            if (done) CoreBridge.actedElsewhere(context, action, *args)
        }
    }
}
