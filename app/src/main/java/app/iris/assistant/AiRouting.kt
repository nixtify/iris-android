package app.iris.assistant

/**
 * How readily a sentence goes to the online AI instead of staying with the local brain. A stepped setting
 * (Settings, AI assistant, AI use): the more help the user wants, the more sentences go out; the fewer, the fewer tokens are spent.
 *
 * The online AI cannot run commands. It has two jobs here: [Decision.Talk] (answer in text: questions about what was said or done
 * before, "why ...") and [Decision.Split] (rewrite a long or multi-task sentence into short single commands, each of which the local
 * core then runs as usual). Both need the user's consent for the online AI; the caller checks that.
 */
enum class AiLevel(val step: Int) {
    /** Only what Iris does not understand: today's behaviour. */
    SPARING(1),
    /** Also questions about earlier turns and long or multi-task sentences. */
    BALANCED(2),
    /** Also any longer sentence that is not a simple command. */
    SMART(3),
    /** Only clear simple commands stay local. */
    AI_FIRST(4);

    companion object {
        fun of(step: Int): AiLevel = entries.firstOrNull { it.step == step } ?: BALANCED
    }
}

object AiRouting {
    enum class Decision { LOCAL, TALK, SPLIT }

    private val REFERENCE = Regex("(?iu)\\b(warum|wieso|weshalb|weswegen|wann wollte ich|was (?:habe|hab) ich (?:gesagt|gemeint|gewollt)|was meinst du|wie kommt es|erkl[äa]r\\w*|why|what did i (?:say|mean|want)|how come|explain)\\b")
    private val SEQUENCE = Regex("(?iu)\\b(und danach|und dann|danach|dann noch|au[ßs]erdem|und au[ßs]erdem|als n[äa]chstes|und noch|and then|after that|also|as well as)\\b")
    /** A request in question form ("kannst du eine Erinnerung erstellen?") is a command, not a question for the AI to answer. */
    private val COMMAND = Regex("(?iu)\\b(erstell\\w*|erinner\\w*|stell\\w*|l[öo]sch\\w*|f[üu]g\\w*|trag\\w*|schreib\\w*|speicher\\w*|ruf\\w*|[öo]ffne\\w*|setz\\w*|[äa]nder\\w*|verschieb\\w*|wecker|timer|erinnerung|notiz|liste|termin|aufgabe|create|remind\\w*|set|add|delete|change|move|call|open|alarm|reminder|note|list)\\b")
    private val QUESTION = Regex("(?iu)^\\s*(wer|was|wann|wo|wie|warum|wieso|weshalb|welche[rsmn]?|wozu|who|what|when|where|how|why|which)\\b|\\?\\s*$")

    /** Clear, short commands the local brain does well; they stay local at every level. */
    private val SIMPLE = listOf(
        "(?iu)^\\W*(?:stell\\w*|start\\w*|setz\\w*|mach\\w*)?\\s*(?:mir\\s+)?(?:einen\\s+|den\\s+)?timer\\s+(?:auf|f[üu]r)\\s+\\d+\\s*\\w*\\W*$",
        "(?iu)^\\W*(?:set|start)\\s+(?:a\\s+)?timer\\s+(?:for|to)\\s+\\d+\\s*\\w*\\W*$",
        "(?iu)\\b(wie sp[äa]t|wie viel uhr|welcher tag|welches datum|what time|what day)\\b",
        "(?iu)\\b(lauter|leiser|lautst[äa]rke|heller|dunkler|taschenlampe|licht (?:an|aus)|nicht st[öo]ren|volume|brightness|flashlight)\\b",
        "(?iu)^\\W*(?:stopp?|abbrechen|r[üu]ckg[äa]ngig|ja|nein|danke|hallo|hi|stop|cancel|undo|yes|no|thanks)\\W*$",
        "(?iu)^\\W*(?:zeig\\w*|show)\\b.{0,30}\\b(?:erinnerungen|timer|wecker|listen|notizen|reminders|alarms|lists|notes)\\W*$",
    ).map { Regex(it) }

    fun wordCount(text: String): Int = text.trim().split(Regex("\\s+")).count { it.isNotBlank() }

    fun isSimple(text: String): Boolean = SIMPLE.any { it.containsMatchIn(text) }

    /**
     * What to do with [text]. [openQuestion]: Iris asked something and this is the answer; it always stays local.
     * At [AiLevel.SPARING] nothing is decided here at all: the old routing (unsure sentences, knowledge, follow-ups) applies.
     */
    fun decide(level: AiLevel, text: String, openQuestion: Boolean): Decision {
        if (level == AiLevel.SPARING || openQuestion) return Decision.LOCAL
        val words = wordCount(text)
        if (words <= 2 || isSimple(text)) return Decision.LOCAL
        val reference = REFERENCE.containsMatchIn(text)
        val multi = (SEQUENCE.containsMatchIn(text) && words >= 9) || words >= 25
        val question = QUESTION.containsMatchIn(text) && !COMMAND.containsMatchIn(text)
        return when (level) {
            AiLevel.SPARING -> Decision.LOCAL
            // questions about earlier turns, and long sentences with several tasks
            AiLevel.BALANCED -> when { reference -> Decision.TALK; multi -> Decision.SPLIT; else -> Decision.LOCAL }
            // plus any sentence of some length that is not a simple command
            AiLevel.SMART -> when { reference -> Decision.TALK; multi -> Decision.SPLIT; words >= 9 -> if (question) Decision.TALK else Decision.SPLIT; else -> Decision.LOCAL }
            // everything but the simple commands
            AiLevel.AI_FIRST -> if (reference || question) Decision.TALK else Decision.SPLIT
        }
    }

    /**
     * The commands the AI wrote, one per line: bullets and numbers stripped, at most five, each short and free of control characters.
     * Null when the AI answered QUESTION (the message is no instruction). Empty when nothing usable came back.
     */
    fun commands(raw: String): List<String>? {
        val lines = raw.lines().map { it.trim().replace(Regex("^(?:[-*•]|\\d+[.)])\\s*"), "").trim().trim('"', '“', '”', '„') }.filter { it.isNotBlank() }
        if (lines.size == 1 && lines[0].trim('.', ' ').equals("QUESTION", ignoreCase = true)) return null
        return lines.filter { !it.equals("QUESTION", ignoreCase = true) && it.length in 3..200 && it.none { c -> c.isISOControl() } }.take(5)
    }
}
