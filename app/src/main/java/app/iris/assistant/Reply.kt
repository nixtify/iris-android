package app.iris.assistant

import org.stypox.dicio.iris.agent.Situation

/** What Iris says back. [text] is shown in the chat and spoken. */
data class Reply(
    val text: String,
    val ok: Boolean = true,
    val card: ChatCard? = null,
    /** What is read aloud when it should differ from [text] (shorter, or only what sounds right). Null: read [text]. */
    val spoken: String? = null,
    /** The [card] says it all: no text bubble is shown (the spoken text still plays). */
    val quiet: Boolean = false,
    /** There is nothing to write because the screen says it: no filler in place of the missing text. */
    val shown: Boolean = false,
    /** The language to read [spoken] in when it is not the phone's (German subject names under an English phone). */
    val spokenLanguage: String? = null,
    /** Stored interpretations for explicit UI selection; labels are never submitted as new utterances. */
    val suggestions: List<Clarifier.Offer> = emptyList(),
    /** Further cards below [card], when the question was about several things. */
    val moreCards: List<ChatCard> = emptyList(),
    /**
     * What Iris asks before an action, from the arguments the core checked. The preview panel shows it, so it is not in [text]. Whoever
     * talks with Iris hears it after [text].
     */
    val question: String? = null,
    /** Why the phone answered and not the model: a line of its own above the answer. [spoken] has it only when it is to be heard. */
    val notice: String? = null,
    /** Where the user can change what kept the model from answering. */
    val remedy: Remedy? = null,
    /** Nobody answered and nothing was done: the same line can be sent again as it is. */
    val retry: Boolean = false,
    /** [text] is the model's (or its question), and may repeat what was looked up: as the core said it. Null for everything else, which the core takes for a yes. */
    val informed: Boolean? = null,
    /** The question of the model (its id) that is open and that this reply ends with. */
    val asks: String? = null,
    /** [text] ends by asking the user something, so whoever talks with Iris can answer at once. That opens the microphone and nothing else. */
    val expectsReply: Boolean = false,
    /** What the user said while Iris worked and nobody answered, oldest first. It is a request of its own now. */
    val unheard: List<String> = emptyList(),
    /** A line of its own below the answer: what became of a draft, with the way back where there is one. */
    val rebuilt: app.iris.draft.RebuildNotice? = null,
) {
    /** The answer in words, wherever only one text is kept: [text], or the [question] or the notice of a stop when it is all there was. */
    val told: String get() = text.ifBlank { question ?: (card as? ChatCard.Stopped)?.told.orEmpty() }

    /** What is read aloud: [question] as well, when the user [talks]. */
    fun aloud(talks: Boolean): String = listOfNotNull(spoken ?: text, question.takeIf { talks }).filter { it.isNotBlank() }.joinToString("\n\n")

    /** This reply with [extra] below its other cards. */
    internal fun withCard(extra: ChatCard?): Reply = when {
        extra == null -> this
        card == null -> copy(card = extra)
        else -> copy(moreCards = moreCards + extra)
    }
}

/** A place in the app that helps with a failure. */
enum class Remedy { AI_SETTINGS }

/** Iris's own phrase for a situation in the language of the current sentence (the persona pack); "" when it has none. */
internal typealias Say = (Situation, Map<String, String>) -> String
