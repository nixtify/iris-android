package app.iris.assistant

import android.content.Context
import app.iris.capabilities.Capabilities
import app.iris.capabilities.HostArgs
import app.iris.capabilities.HostResult
import java.util.Locale
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.json.JSONObject

/** How the phone's own answers have something done: by the same capability the model calls. The sentence is then made from its data. */
internal class OwnActions(context: Context) {
    private val capabilities by lazy { Capabilities.of(context) }

    /** The capability finishes what it began although the user ended the line; the answer to that line ends here. */
    suspend fun run(action: String, locale: Locale, vararg args: Pair<String, Any?>): HostResult =
        capabilities.run(action, HostArgs(JSONObject(mapOf(*args)), locale)).also { currentCoroutineContext().ensureActive() }
}
