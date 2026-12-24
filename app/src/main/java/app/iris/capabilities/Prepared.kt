package app.iris.capabilities

import app.iris.assistant.ChatCard
import app.iris.skills.OnlineService
import org.json.JSONObject

/** What a call is about, said before it happens and before the user is asked (`Phone::prepare` in the core). Finding out changes nothing. */
internal sealed interface Prepared {
    /**
     * It can be carried out. [ask]: only after the user's yes, although the action does not always need one. [args] are arguments of
     * the action with the real names in them: the question shows them, and the call comes with them. [consent]: the same yes lets
     * this service be used from now on, so the question names it; the call then has it in [HostArgs.consent].
     */
    class Ready(private val ask: Boolean = false, private val args: Map<String, Any> = emptyMap(), private val consent: OnlineService? = null) : Prepared {
        override fun json(): JSONObject = JSONObject().put("ask", ask || consent != null).apply {
            if (args.isNotEmpty()) put("args", JSONObject(args))
            if (consent != null) put("consent", consent.host)
        }
    }

    /** There is nothing to ask about: the model reads [answer] as the result of its call. */
    class Refused(private val answer: JSONObject, val cards: List<ChatCard> = emptyList()) : Prepared {
        constructor(why: HostResult.Failed) : this(why.json(), why.cards)

        override fun json(): JSONObject = answer
    }

    /** The answer as the core reads it. */
    fun json(): JSONObject
}
