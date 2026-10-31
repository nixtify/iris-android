package org.stypox.dicio.iris.agent

/**
 * Detects sentences in which the assistant claims or promises a device action ("Wecker ist gestellt",
 * "Ich werde dich um 6 Uhr wecken"). Such a sentence may only be spoken after a tool really reported ok.
 * Small models otherwise happily "do" things they never did.
 */
object ClaimGuard {
    private val done = Regex(
        "\\b(gestellt|gesetzt|gespeichert|gestartet|geöffnet|eingeschaltet|ausgeschaltet|angeschaltet|angelegt|hinzugefügt|abgespielt|" +
            "gesendet|erstellt|aktiviert|deaktiviert|gelöscht|angehalten|pausiert|übersprungen|eingetragen|notiert|vorbereitet|übergeben|gewechselt)\\b",
        RegexOption.IGNORE_CASE,
    )
    private val promise = Regex(
        "\\b(werde|wird|will|mache|stelle|setze|öffne|starte|schalte|spiele|füge|trage|speichere|lege)\\b.*\\b(wecken|erinnern|stellen|setzen|öffnen|starten|einschalten|ausschalten|abspielen|hinzufügen|eintragen|speichern|anlegen|aktivieren|pausieren|überspringen)\\b",
        RegexOption.IGNORE_CASE,
    )
    private val negated = Regex("\\b(nicht|kein|keine|keinen|nie|nichts|leider|ohne|noch nicht)\\b", RegexOption.IGNORE_CASE)
    private val question = Regex("\\?\\s*$")

    private val refusal = Regex(
        "(kann|könnte|darf|vermag)\\b.*\\b(nicht|kein|keine|keinen)\\b|\\bkeine?n? (aktuellen? )?(daten|informationen|möglichkeit|zugriff|zugriffsmöglichkeit|funktion)|" +
            "nicht in der lage|\\bnicht möglich\\b|\\bsorry\\b|\\bentschuldigung\\b|ich habe (leider )?keine",
        RegexOption.IGNORE_CASE,
    )

    /** "Das kann ich leider nicht" - harmful when a matching tool was available and not even tried. */
    fun refuses(sentence: String): Boolean = refusal.containsMatchIn(sentence)

    fun claimsAction(sentence: String): Boolean {
        if (question.containsMatchIn(sentence)) return false
        if (negated.containsMatchIn(sentence)) return false
        return done.containsMatchIn(sentence) || promise.containsMatchIn(sentence)
    }
}
