package app.iris.skills

/**
 * The small, deliberate set of things Iris may ask a tracker app (Kiyori) to do, modelled on how Tasks.org shares data: a separate
 * Android permission per direction, fixed methods, no free-form data. Iris never sends account data (no login, no scores, no notes);
 * a write carries only the show's number and one value, and only after the user said yes in the chat.
 */
object TrackerContract {
    const val READ_PERMISSION = ".permission.READ_TRACKER_DATA"
    const val WRITE_PERMISSION = ".permission.WRITE_TRACKER_ACTIONS"

    /** The only list states Iris can set. REPEATING and anything else stays in the tracker app. */
    val STATUSES = listOf("CURRENT", "PLANNING", "COMPLETED", "PAUSED", "DROPPED")

    sealed interface Action {
        data class SetProgress(val mediaId: Long, val progress: Int) : Action
        data class SetStatus(val mediaId: Long, val status: String) : Action
        /** Asks the tracker to refresh its lists and the extension release times; it decides if and when. */
        data object Refresh : Action
    }

    data class Capabilities(val version: Int, val write: Boolean, val refresh: Boolean, val extensionTimes: Boolean, val calendar: Boolean = false) {
        companion object { val NONE = Capabilities(1, false, false, false, false) }
    }

    fun parseCapabilities(values: Map<String, Any?>?): Capabilities {
        if (values == null) return Capabilities.NONE
        val version = (values["contract_version"] as? Number)?.toInt() ?: 1
        fun flag(k: String) = values[k] as? Boolean ?: false
        return Capabilities(version, flag("write_progress") && flag("write_status"), flag("refresh"), flag("extension_times"), flag("calendar"))
    }

    /** The tracker's name for a list status as the core's modules spell it ("watching", "paused", ...). */
    fun status(id: String): String = if (id == "watching") "CURRENT" else id.uppercase(java.util.Locale.ROOT)

    /** Null if the action is allowed for this show; otherwise a short reason key. Totals unknown means only a non-negative number is checked. */
    fun check(action: Action, item: WatchingItem?, total: Int?): String? = when (action) {
        is Action.SetProgress -> when {
            item == null -> "not_in_list"
            action.progress < 0 -> "negative"
            total != null && total > 0 && action.progress > total -> "beyond_total"
            action.progress > 5000 -> "too_big"
            else -> null
        }
        is Action.SetStatus -> when {
            item == null -> "not_in_list"
            action.status !in STATUSES -> "bad_status"
            else -> null
        }
        Action.Refresh -> null
    }

    /** At most [max] writes per [windowMs]; a runaway loop or a mis-heard burst cannot rewrite a list. */
    class RateLimiter(private val max: Int = 10, private val windowMs: Long = 60 * 60_000L, private val clock: () -> Long = System::currentTimeMillis) {
        private val times = ArrayDeque<Long>()
        @Synchronized fun tryAcquire(): Boolean {
            val now = clock()
            while (times.isNotEmpty() && now - times.first() > windowMs) times.removeFirst()
            if (times.size >= max) return false
            times.addLast(now); return true
        }
    }

    private val words = listOf(
        "CURRENT" to Regex("(?iu)\\b(?:schaue|schau|sehe|gucke|am schauen|schaue ich|watching|currently watching|am watching|laufend|aktuell)\\b"),
        "PLANNING" to Regex("(?iu)\\b(?:geplant|plane|vormerken|merken|auf die liste|planning|plan to watch|watch later|später schauen|spaeter schauen)\\b"),
        "COMPLETED" to Regex("(?iu)\\b(?:fertig|abgeschlossen|durch|gesehen|beendet|completed|finished|done)\\b"),
        "PAUSED" to Regex("(?iu)\\b(?:pausiert|pause|pausieren|on hold|paused|ruhen|angehalten)\\b"),
        "DROPPED" to Regex("(?iu)\\b(?:abgebrochen|abbrechen|aufgegeben|gedroppt|droppen|dropped|drop|aufhören|aufhoeren|nicht mehr)\\b"),
    )

    /** The list state a sentence asks for, or null. Order matters: "nicht mehr schauen" must not read as "schauen". */
    fun parseStatus(text: String): String? = words.reversed().firstOrNull { it.second.containsMatchIn(text) }?.first.let { found ->
        // DROPPED, PAUSED, COMPLETED, PLANNING win over CURRENT because "schaue" also appears in "nicht mehr schauen".
        found
    }

    fun statusWord(status: String, de: Boolean): String = when (status) {
        "CURRENT" -> if (de) "„Ich schaue“" else "“Watching”"
        "PLANNING" -> if (de) "„Geplant“" else "“Planning”"
        "COMPLETED" -> if (de) "„Abgeschlossen“" else "“Completed”"
        "PAUSED" -> if (de) "„Pausiert“" else "“Paused”"
        "DROPPED" -> if (de) "„Abgebrochen“" else "“Dropped”"
        else -> status
    }

    /** The question Iris asks before changing anything, naming exactly what leaves Iris. */
    fun describe(action: Action, title: String, de: Boolean): String = when (action) {
        is Action.SetProgress -> if (de) "Soll ich bei „$title“ den Fortschritt auf Folge ${action.progress} setzen? Kiyori bekommt nur die Anime-Nummer und diese Zahl."
            else "Shall I set “$title” to episode ${action.progress}? The tracker only receives the show's number and this value."
        is Action.SetStatus -> if (de) "Soll ich „$title“ auf ${statusWord(action.status, true)} setzen? Kiyori bekommt nur die Anime-Nummer und den Status."
            else "Shall I set “$title” to ${statusWord(action.status, false)}? The tracker only receives the show's number and the status."
        Action.Refresh -> if (de) "Soll ich Kiyori bitten, seine Listen und die Erweiterungs-Zeiten zu aktualisieren? Es werden keine Daten gesendet."
            else "Shall I ask the tracker to refresh its lists and the extension times? No data is sent."
    }

    fun refusal(reason: String, de: Boolean): String = when (reason) {
        "not_in_list" -> if (de) "Den Anime finde ich nicht auf deiner Liste." else "I cannot find that show on your list."
        "negative", "too_big" -> if (de) "Diese Folgennummer ergibt keinen Sinn." else "That episode number does not make sense."
        "beyond_total" -> if (de) "Die Serie hat weniger Folgen." else "The show has fewer episodes than that."
        "bad_status" -> if (de) "Diesen Status kann ich nicht setzen." else "I cannot set that status."
        "rate_limit" -> if (de) "Das waren zu viele Änderungen in kurzer Zeit. Versuche es in einer Stunde noch einmal." else "That was too many changes in a short time. Try again in an hour."
        "disabled" -> if (de) "Änderungen an der Anime-Liste sind ausgeschaltet. Du kannst sie unter Einstellungen, Fähigkeiten, Anime-Tracker erlauben." else "Changes to the anime list are switched off. You can allow them under Settings, Skills, Anime tracker."
        "no_permission" -> if (de) "Kiyori hat Iris das Ändern noch nicht erlaubt. Erlaube es unter Einstellungen, Fähigkeiten, Anime-Tracker." else "The tracker has not allowed Iris to change anything yet. Allow it under Settings, Skills, Anime tracker."
        "unsupported" -> if (de) "Deine Version der Tracker-App unterstützt das Ändern noch nicht." else "Your version of the tracker app does not support changes yet."
        "no_app" -> if (de) "Ich sehe keine Anime-Tracker-App, die mit mir sprechen darf. Siehe Einstellungen, Fähigkeiten, Anime-Tracker." else "I do not see an anime tracker app that may talk to me. See Settings, Skills, Anime tracker."
        else -> if (de) "Das hat nicht geklappt." else "That did not work."
    }
}
