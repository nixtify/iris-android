package app.iris.local

import java.util.Locale

data class CommandIdea(val id: String, val label: String, val command: String)

/** Local suggestions only: no typed text is sent to a server to build this list. */
object CommandIdeas {
    private data class Idea(val id: String, val de: String, val en: String, val cmdDe: String, val cmdEn: String, val words: String)
    private val ideas = listOf(
        Idea("reminder", "Erinnere mich …", "Remind me …", "Erinnere mich", "Remind me", "erinner remind später later"),
        Idea("timer", "5-Minuten-Timer", "5-minute timer", "Timer für 5 Minuten", "Timer for 5 minutes", "timer minuten minutes zeit time"),
        Idea("reminders", "Meine Erinnerungen", "My reminders", "Zeig meine Erinnerungen", "Show my reminders", "erinnerungen reminders liste list"),
        Idea("media", "Was läuft gerade?", "What is playing?", "Was läuft gerade", "What is playing", "musik music lied song player"),
        Idea("shopping", "Einkaufsliste", "Shopping list", "Lies die Einkaufsliste", "Read my shopping list", "einkauf shopping liste milch milk"),
        Idea("notes", "Meine Notizen", "My notes", "Zeig meine Notizen", "Show my notes", "notiz notes schreiben note"),
        Idea("stopwatch", "Stoppuhr starten", "Start stopwatch", "Starte die Stoppuhr", "Start the stopwatch", "stoppuhr stopwatch laufen running messen"),
        Idea("volume", "Etwas leiser", "A little quieter", "Leiser", "Quieter", "lautstärke laut leise volume audio ton sound"),
        Idea("calendar", "Was steht morgen an?", "What is on tomorrow?", "Was steht morgen im Kalender", "What is on my calendar tomorrow", "kalender calendar termine appointments morgen tomorrow"),
        Idea("alarm", "Mein nächster Wecker", "My next alarm", "Wann klingelt mein nächster Wecker", "When is my next alarm", "wecker alarm aufstehen wake"),
        Idea("weather", "Wetter morgen", "Weather tomorrow", "Wie wird das Wetter morgen", "What is the weather tomorrow", "wetter weather regen rain morgen tomorrow"),
        Idea("apps", "Meine Favoriten", "My favorites", "Zeig meine Favoriten", "Show my favorites", "app öffnen open favoriten favorites"),
    )
    fun suggest(raw: String, de: Boolean, limit: Int = 4): List<CommandIdea> {
        val words = raw.lowercase(Locale.ROOT).split(Regex("[^\\p{L}\\p{N}]+")).filter { it.length >= 3 && it !in setOf("bitte", "please", "kannst", "könntest", "the", "meine", "mein", "mir", "ich", "show", "zeig") }
        return ideas.withIndex().sortedWith(compareByDescending<IndexedValue<Idea>> { (_, i) -> words.sumOf { word -> if (i.words.split(' ').any { it.startsWith(word) || word.startsWith(it) }) 1 else 0 } }.thenBy { it.index })
            .take(limit.coerceIn(0, 8)).map { (_, i) -> CommandIdea(i.id, if (de) i.de else i.en, if (de) i.cmdDe else i.cmdEn) }
    }
}
