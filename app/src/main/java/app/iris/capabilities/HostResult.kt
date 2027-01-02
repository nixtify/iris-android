package app.iris.capabilities

import app.iris.assistant.ChatCard
import org.json.JSONArray
import org.json.JSONObject

/**
 * What came of a call: data for the model, in the shape of "What the phone returns" in the core's docs/AI_INTEGRATION.md, and the
 * cards for the user. No sentences: the model writes them.
 */
internal sealed interface HostResult {
    val cards: List<ChatCard>

    /** [leaves]: another app takes the screen now, so the cards must be visible before the answer is. */
    class Ok(val data: JSONObject = JSONObject(), override val cards: List<ChatCard> = emptyList(), val leaves: Boolean = false) : HostResult {
        override fun json(): JSONObject = JSONObject().put("ok", true).also { all -> data.keys().forEach { all.put(it, data.get(it)) } }
    }

    /**
     * [choices] belong to [Code.AMBIGUOUS] and to nothing else: the next call with exactly one of them must hit. [message] is only
     * for a reason the code does not say: what somebody else gave, like the school's server, that no calendar is visible, or where the
     * user allows it. [max] says what would not have been [Code.TOO_LONG].
     */
    class Failed(
        val code: Code, val choices: List<String> = emptyList(), val message: String? = null, override val cards: List<ChatCard> = emptyList(), val max: Int? = null,
    ) : HostResult {
        init {
            require((code == Code.AMBIGUOUS) == choices.isNotEmpty()) { "choices go with ambiguous, not with ${code.id}" }
            require((code == Code.TOO_LONG) == (max != null)) { "a maximum goes with too_long, not with ${code.id}" }
        }

        override fun json(): JSONObject = JSONObject().put("ok", false).put("error", code.id).apply {
            if (choices.isNotEmpty()) put("choices", JSONArray(choices))
            if (!message.isNullOrBlank()) put("message", message)
            if (max != null) put("max", max)
        }
    }

    /** The answer as the core reads it. */
    fun json(): JSONObject

    /** The contract's codes. */
    enum class Code(val id: String) {
        /** A permission or the user's yes to a service is missing. */
        DENIED("denied"),
        /** Not set up, not on this phone, not known to this version of the app, or not taken by Android or the other app. */
        UNAVAILABLE("unavailable"),
        NOT_FOUND("not_found"),
        AMBIGUOUS("ambiguous"),
        /** Broken off or without a clear answer: an action may be done all the same, and "undo" then means it. Not for one that surely did nothing. */
        FAILED("failed"),

        /** Another app would have to come to the screen, and the user is not looking at Iris. Surely nothing was done. */
        NOT_VISIBLE("not_visible"),

        // the memory's own
        TOO_LONG("too_long"),
        FULL("full"),

        // the anime tracker's own
        NOT_IN_LIST("not_in_list"),
        BEYOND_TOTAL("beyond_total"),
        RATE_LIMIT("rate_limit"),
        DISABLED("disabled"),
        NO_PERMISSION("no_permission"),
        UNSUPPORTED("unsupported"),
        NO_APP("no_app"),
    }
}
