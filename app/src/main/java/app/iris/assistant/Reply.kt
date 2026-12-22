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
    /** The language to read [spoken] in when it is not the phone's (German subject names under an English phone). */
    val spokenLanguage: String? = null,
    /** Stored interpretations for explicit UI selection; labels are never submitted as new utterances. */
    val suggestions: List<Clarifier.Offer> = emptyList(),
    /** Further cards below [card], when the question was about several things. */
    val moreCards: List<ChatCard> = emptyList(),
    /** What the model wrote before it asked for a yes; it stays above [text], which is the question. Only shown: not spoken, not kept. */
    val before: String = "",
)

/** Iris's own phrase for a situation in the language of the current sentence (the persona pack); "" when it has none. */
internal typealias Say = (Situation, Map<String, String>) -> String
