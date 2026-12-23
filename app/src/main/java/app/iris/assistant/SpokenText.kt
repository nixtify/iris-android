package app.iris.assistant

/**
 * What the screen shows is not what a voice should read. Before a reply goes to the speech engine it is rewritten here:
 * room and code names are spelled ("B12" becomes "Be zwölf", "A1.8" becomes "A eins Punkt acht"), abbreviations
 * are written out ("evang. Religion" becomes "evangelische Religion"), and dates, clock times and numbers are put into
 * words. The text on screen stays as it is; only the voice gets this version.
 *
 * German is rewritten in full. For other languages the engine reads numbers well on its own; there only codes are
 * spaced out and symbols replaced.
 */
object SpokenText {
    /** [listed]: [text] is one item of a numbered list, read on its own. */
    fun prepare(text: String, language: String?, listed: Boolean = false): String {
        val de = (language ?: java.util.Locale.getDefault().language).startsWith("de")
        var t = text.replace(' ', ' ')
        t = symbols(t, de)
        if (de) t = abbreviations(t)
        t = codes(t, de)
        if (de) { t = dates(t); t = clockTimes(t); t = numbers(t, listed) }
        return t.replace(Regex("[ \\t]{2,}"), " ").replace(Regex(" ([,.;:!?])"), "$1").trim()
    }

    // region symbols
    private fun symbols(text: String, de: Boolean): String {
        var t = text
            .replace(Regex("\\s*[·•|]\\s*"), ", ")
            .replace(Regex("\\s*→\\s*"), if (de) " nach " else " to ")
            .replace(Regex("(?<=\\d)\\s*[–—-]\\s*(?=\\d{1,2}[:.]\\d{2})"), if (de) " bis " else " to ")
            .replace(Regex("(?<=\\d)\\s?°C\\b"), if (de) " Grad Celsius" else " degrees Celsius")
            .replace(Regex("(?<=\\d)\\s?°"), if (de) " Grad" else " degrees")
            .replace(Regex("(?<=\\d)\\s?%"), if (de) " Prozent" else " percent")
            .replace(Regex("(?<=\\d)\\s?km/h\\b"), if (de) " Kilometer pro Stunde" else " kilometres per hour")
            .replace(" & ", if (de) " und " else " and ")
        // Quotation marks are not read; left in, some engines say "Anführungszeichen".
        t = t.replace(Regex("[„“”\"«»]"), "")
        return t
    }
    // endregion

    // region abbreviations
    private val Abbreviations: List<Pair<Regex, String>> = listOf(
        "evang\\.|ev\\.(?= ?Rel)" to "evangelische", "kath\\." to "katholische", "Rel\\." to "Religion",
        "z\\. ?B\\." to "zum Beispiel", "u\\. ?a\\." to "unter anderem", "d\\. ?h\\." to "das heißt", "o\\. ?ä\\." to "oder ähnlich",
        "usw\\." to "und so weiter", "bzw\\." to "beziehungsweise", "ggf\\." to "gegebenenfalls", "evtl\\." to "eventuell",
        "ca\\." to "circa", "inkl\\." to "inklusive", "zzgl\\." to "zuzüglich", "vgl\\." to "vergleiche", "Nr\\." to "Nummer",
        "Std\\." to "Stunde", "Min\\." to "Minuten", "Sek\\." to "Sekunden", "Tel\\." to "Telefon", "Str\\." to "Straße",
        "Dr\\." to "Doktor", "Prof\\." to "Professor", "Hr\\." to "Herr", "Fr\\.(?= \\p{Lu})" to "Frau",
        "Vertr\\." to "Vertretung", "Entf\\." to "Entfall", "Kl\\." to "Klasse", "Jg\\." to "Jahrgang", "AG\\b" to "A G",
        "Mo\\." to "Montag", "Di\\." to "Dienstag", "Mi\\." to "Mittwoch", "Do\\." to "Donnerstag", "Fr\\." to "Freitag", "Sa\\." to "Samstag", "So\\." to "Sonntag",
        "Jan\\." to "Januar", "Feb\\." to "Februar", "Mär\\.|Mrz\\." to "März", "Apr\\." to "April", "Jun\\." to "Juni", "Jul\\." to "Juli",
        "Aug\\." to "August", "Sep\\.|Sept\\." to "September", "Okt\\." to "Oktober", "Nov\\." to "November", "Dez\\." to "Dezember",
    ).map { (pattern, word) -> Regex("(?<![\\p{L}\\d])(?:$pattern)") to word }

    private fun abbreviations(text: String): String = Abbreviations.fold(text) { t, (pattern, word) -> t.replace(pattern, word) }
    // endregion

    // region codes: rooms, model numbers
    private val GermanLetters = mapOf(
        'A' to "A", 'B' to "Be", 'C' to "Ce", 'D' to "De", 'E' to "E", 'F' to "Eff", 'G' to "Ge", 'H' to "Ha", 'I' to "I", 'J' to "Jott",
        'K' to "Ka", 'L' to "Ell", 'M' to "Emm", 'N' to "Enn", 'O' to "O", 'P' to "Pe", 'Q' to "Ku", 'R' to "Err", 'S' to "Ess", 'T' to "Te",
        'U' to "U", 'V' to "Vau", 'W' to "We", 'X' to "Ix", 'Y' to "Ypsilon", 'Z' to "Zett", 'Ä' to "Ä", 'Ö' to "Ö", 'Ü' to "Ü",
    )

    /** "B12", "A1.8", "A-102", "R 204b": one to three capital letters right before a number, optionally with a decimal part. */
    private val Code = Regex("(?<![\\p{L}\\d])(\\p{Lu}{1,3})[ -]?(\\d{1,4})(?:[.,](\\d{1,3}))?([a-z])?(?![\\p{L}\\d])")

    private fun codes(text: String, de: Boolean): String = Code.replace(text) { m ->
        val (letters, whole, fraction, suffix) = m.destructured
        // A unit after a number ("5 GB") or an ordinary word is not a code; a code has its letters first, directly at the number.
        if (m.value.contains(' ') && letters.length > 1) return@replace m.value
        val spelled = letters.map { if (de) GermanLetters[it] ?: it.toString() else it.toString() }.joinToString(" ")
        val number = if (!de) whole else if (whole.length > 1 && whole.startsWith('0')) digits(whole) else words(whole.toInt())
        val rest = when {
            fraction.isEmpty() -> ""
            de -> " Punkt " + if (fraction.length > 1) digits(fraction) else words(fraction.toInt())
            else -> " point " + fraction.toCharArray().joinToString(" ")
        }
        "$spelled $number$rest" + if (suffix.isEmpty()) "" else " " + (if (de) GermanLetters[suffix.single().uppercaseChar()] ?: suffix else suffix)
    }
    // endregion

    // region dates and times (German)
    private val Months = listOf("Januar", "Februar", "März", "April", "Mai", "Juni", "Juli", "August", "September", "Oktober", "November", "Dezember")

    private val Dative = setOf("in der", "zur", "zum", "im", "am", "vom", "von der", "bei der", "nach der", "vor der", "seit der", "dem", "den", "deinem", "meinem")

    private fun dates(text: String): String {
        // "am 12.11.2026", "12.11.", "12. November"
        var t = Regex("(?<![\\d.])(?:((?i:am|vom|zum|dem|den|bis zum|ab dem|seit dem)) )?(\\d{1,2})\\.\\s?(\\d{1,2})\\.(?:\\s?(\\d{4}|\\d{2})(?!\\d))?").replace(text) { m ->
            val day = m.groupValues[2].toInt(); val month = m.groupValues[3].toInt()
            if (day !in 1..31 || month !in 1..12) return@replace m.value
            val lead = m.groupValues[1]
            val year = m.groupValues[4].takeIf { it.isNotEmpty() }?.let { " " + words(if (it.length == 2) 2000 + it.toInt() else it.toInt()) }.orEmpty()
            (if (lead.isEmpty()) "" else "$lead ") + ordinal(day, bent = lead.isNotEmpty()) + " " + Months[month - 1] + year
        }
        t = Regex("(?<![\\d.])(?:((?i:am|vom|zum|dem|den|bis zum|ab dem|seit dem)) )?(\\d{1,2})\\. (?=(?:${Months.joinToString("|")})\\b)").replace(t) { m ->
            val day = m.groupValues[2].toInt()
            if (day !in 1..31) return@replace m.value
            val lead = m.groupValues[1]
            (if (lead.isEmpty()) "" else "$lead ") + ordinal(day, bent = lead.isNotEmpty()) + " "
        }
        // "3. Stunde", "2. Pause", "1. Stunde": an ordinal before a noun, said as an ordinal ("die dritte", "in der ersten"), not as a count.
        t = Regex("(?<![\\d.])(?:((?i:in der|zur|zum|im|am|vom|von der|bei der|nach der|vor der|seit der|dem|den|deinem|meinem|der|die|das|deine|meine|seine|ihre|unsere|eure)) )?(\\d{1,2})\\. (?=(?:Stunde|Pause|Klasse|Block|Etage|Stock|Raum|Tag|Woche|Platz|Mal|Jahr|Jahrhundert|Semester|Weltkrieg|Auflage|Liga|Runde|Staffel|Reihe|Spalte|Zeile|Seite|Antwort|Frage|Wahl|Hälfte)\\b)").replace(t) { m ->
            val lead = m.groupValues[1]
            (if (lead.isEmpty()) "" else "$lead ") + ordinal(m.groupValues[2].toInt(), bent = lead.lowercase() in Dative) + " "
        }
        return t
    }

    /** "18:30 Uhr", "8:05", "18.30 Uhr": said as "achtzehn Uhr dreißig". */
    private fun clockTimes(text: String): String =
        Regex("(?<![\\d:.])(\\d{1,2})(?::(\\d{2})(?!\\d)|\\.(\\d{2})(?= Uhr))(?: Uhr)?").replace(text) { m ->
            val hour = m.groupValues[1].toInt(); val minute = (m.groupValues[2].ifEmpty { m.groupValues[3] }).toInt()
            if (hour > 24 || minute > 59) return@replace m.value
            words(hour) + " Uhr" + if (minute == 0) "" else " " + words(minute)
        }.replace("eins Uhr", "ein Uhr")
    // endregion

    // region numbers (German)
    private val countedNoun = Regex("^\\d{1,2}\\. (?:Stunde|Klasse|Halbjahr|Halbzeit|Quartal|Woche|Tag|Mal|Platz|Stock|Etage|Kapitel|Teil|Staffel|Folge|Advent|Weihnachtstag)\\b")
    private fun numbers(text: String, item: Boolean): String {
        // An enumeration ("1. AniHyou, 2. Info") is counted aloud, not read as a date or an ordinal.
        // "1. Stunde: Mathe" at the beginning of a line looks like an item, but names the first lesson.
        val listed = item && !countedNoun.containsMatchIn(text) || Regex("(?<![\\d.])\\d{1,2}\\. \\p{Lu}").findAll(text).count() >= 2
        var t = Regex("(?<![\\d.])(\\d{1,2})\\. (?=\\p{Lu})").replace(text) { m ->
            val n = m.groupValues[1].toInt()
            // "1. AniHyou, 2. Info" is counted off as "erstens, zweitens"; a lone "1. Hilfe" is read as the ordinal it is.
            if (listed && n in 1..9) ordinal(n, bent = false).removeSuffix("e") + "ens " else ordinal(n, bent = false) + " "
        }
        // A year is said in hundreds: 1966 is "neunzehnhundertsechsundsechzig", not "eintausendneunhundert...".
        t = Regex("(?<![\\d\\p{L}.,:])(1[1-9])(\\d\\d)(?![\\d:]|[.,]\\d)(?!\\s?(?:Euro|€|Meter|Kilometer|km|Stück|Grad|Prozent|Einwohner|Personen|Menschen|Gramm|Kilo|Liter|Schritte|Punkte|Mal))").replace(t) { m ->
            val rest = m.groupValues[2].toInt()
            words(m.groupValues[1].toInt()) + "hundert" + if (rest == 0) "" else words(rest)
        }
        t = Regex("(?<![\\d\\p{L}])(\\d{1,6}),(\\d{1,3})(?![\\d\\p{L}])").replace(t) { words(it.groupValues[1].toInt()) + " Komma " + digits(it.groupValues[2]) }
        t = Regex("(?<![\\d\\p{L}.,:])(\\d{1,6})(?![\\d:]|[.,]\\d)").replace(t) { m ->
            val raw = m.groupValues[1]
            if (raw.length > 1 && raw.startsWith('0')) digits(raw) else words(raw.toInt())
        }
        return t.replace(Regex("\\beins (?=(?:Uhr|Minute|Stunde|Sekunde|Stück|Prozent)\\b)"), "ein ").replace("ein Minute", "eine Minute").replace("ein Stunde", "eine Stunde").replace("ein Sekunde", "eine Sekunde")
    }

    private val Units = listOf("null", "eins", "zwei", "drei", "vier", "fünf", "sechs", "sieben", "acht", "neun", "zehn", "elf", "zwölf",
        "dreizehn", "vierzehn", "fünfzehn", "sechzehn", "siebzehn", "achtzehn", "neunzehn")
    private val Tens = listOf("", "", "zwanzig", "dreißig", "vierzig", "fünfzig", "sechzig", "siebzig", "achtzig", "neunzig")

    /** A German number in words, 0 to 999 999. */
    fun words(n: Int): String = when {
        n < 0 -> "minus " + words(-n)
        n < 20 -> Units[n]
        n < 100 -> (if (n % 10 == 0) "" else (if (n % 10 == 1) "ein" else Units[n % 10]) + "und") + Tens[n / 10]
        n < 1000 -> (if (n / 100 == 1) "ein" else Units[n / 100]) + "hundert" + if (n % 100 == 0) "" else words(n % 100)
        n < 1_000_000 -> (if (n / 1000 == 1) "ein" else words(n / 1000).removeSuffix("s").let { if (it.endsWith("ein")) it else words(n / 1000) }) + "tausend" + if (n % 1000 == 0) "" else words(n % 1000)
        else -> n.toString()
    }

    private fun digits(s: String): String = s.map { Units[it - '0'] }.joinToString(" ")

    /** "zwölfte" ("die zwölfte Stunde"), or "zwölften" after "am", "vom", "in der" and the like ([bent]). */
    private fun ordinal(n: Int, bent: Boolean): String {
        val stem = when (n) { 1 -> "erst"; 3 -> "dritt"; 7 -> "siebt"; 8 -> "acht"; else -> if (n < 20) words(n) + "t" else words(n) + "st" }
        return stem + if (bent) "en" else "e"
    }
    // endregion
}
