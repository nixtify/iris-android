package org.stypox.dicio.iris.agent

import org.json.JSONArray
import org.json.JSONObject
import kotlin.random.Random

/** A situation Iris can answer, with the values it fills in and which of them every template must keep. */
enum class Situation(val key: String, val required: Set<String>, val allowed: Set<String>) {
    WEATHER_IMPORTED("weather_imported", setOf("city", "period", "temperature"), setOf("city", "period", "temperature", "advice", "condition")),
    WEATHER_CONNECTION("weather_connection", emptySet(), emptySet()),
    WEATHER_CITY_MISSING("weather_city_missing", setOf("city"), setOf("city")),
    WEATHER_PERIOD_MISSING("weather_period_missing", setOf("city", "period"), setOf("city", "period")),
    WEATHER_STALE("weather_stale", setOf("city"), setOf("city")),
    ALARM_DATED_SET("alarm_dated_set", setOf("date", "time", "status"), setOf("date", "time", "status")),
    WEATHER("weather", setOf("city", "temp"), setOf("city", "temp", "description", "wind")),
    TIME("time", setOf("time"), setOf("time")),
    ALARM_SET("alarm_set", setOf("time", "status"), setOf("time", "status")),
    ALARM_NEXT("alarm_next", setOf("time"), setOf("time", "day")),
    ALARM_LIST_LIMIT("alarm_list_limit", emptySet(), emptySet()),
    ALARM_OTHER_DAY("alarm_other_day", setOf("date", "time", "day"), setOf("date", "time", "day")),
    ALARM_DATE_UNKNOWN("alarm_date_unknown", setOf("date"), setOf("date")),
    ALARM_NONE("alarm_none", emptySet(), emptySet()),
    TIMER_SET("timer_set", setOf("duration"), setOf("duration")),
    FLASHLIGHT_ON("flashlight_on", emptySet(), emptySet()),
    FLASHLIGHT_OFF("flashlight_off", emptySet(), emptySet()),
    MEDIA("media", emptySet(), setOf("action")),
    APP_OPENED("app_opened", setOf("app"), setOf("app")),
    APP_NOT_FOUND("app_not_found", setOf("app"), setOf("app")),
    CALCULATION("calculation", setOf("result"), setOf("result")),
    FORECAST_UNAVAILABLE("forecast_unavailable", setOf("city", "period"), setOf("city", "period")),
    ASK_PLACE("ask_place", emptySet(), emptySet()),
    ASK_TIME("ask_time", emptySet(), emptySet()),
    ASK_DURATION("ask_duration", emptySet(), emptySet()),
    INVALID_DATE("invalid_date", emptySet(), emptySet()),
    INVALID_TIME("invalid_time", emptySet(), emptySet()),
    CAPABILITY_UNAVAILABLE("capability_unavailable", setOf("action"), setOf("action")),
    DATE("date", setOf("date"), setOf("date")),
    LUMO_ASK("lumo_ask", setOf("question"), setOf("question")),
    LUMO_REPLY("lumo_reply", setOf("text"), setOf("text")),
    LUMO_CONFIRM("lumo_confirm", setOf("command"), setOf("command")),
    LUMO_FAILED("lumo_failed", setOf("reason"), setOf("reason")),
    USER_ACTION_MISSING("user_action_missing", emptySet(), emptySet()),
    USER_ACTION_CONFIRM("user_action_confirm", setOf("action"), setOf("action")),
    SYSTEM_PANEL("system_panel", setOf("setting"), setOf("setting")),
    SYSTEM_STATE("system_state", setOf("setting", "state"), setOf("setting", "state")),
    MUSIC_CONSENT("music_consent", emptySet(), emptySet()),
    MUSIC_FOUND("music_found", setOf("title", "source"), setOf("title", "artist", "source")),
    MUSIC_NO_MATCH("music_no_match", emptySet(), emptySet()),
    MUSIC_FAILED("music_failed", setOf("reason"), setOf("reason")),
    CALENDAR_AGENDA("calendar_agenda", setOf("date", "events"), setOf("date", "events")),
    CALENDAR_ASK_DATE("calendar_ask_date", emptySet(), emptySet()),
    CALENDAR_ASK_TITLE("calendar_ask_title", emptySet(), emptySet()),
    CALENDAR_CHOOSE("calendar_choose", setOf("choices"), setOf("choices")),
    CALENDAR_CONFIRM("calendar_confirm", setOf("title", "date", "time", "end", "calendar"), setOf("title", "date", "time", "end", "calendar")),
    CALENDAR_CREATED("calendar_created", setOf("title", "date", "time", "calendar"), setOf("title", "date", "time", "calendar")),
    CALENDAR_UNCONFIRMED("calendar_unconfirmed", setOf("title"), setOf("title")),
    ACTION_SENT("action_sent", setOf("action"), setOf("action")),
    BATTERY_STATUS("battery_status", setOf("level"), setOf("level", "state")),
    MEDIA_STATUS("media_status", setOf("details"), setOf("details")),
    CONTACT_CHOICES("contact_choices", setOf("choices"), setOf("choices")),
    DIALOG_RETRY("dialog_retry", emptySet(), emptySet()),
    DIALOG_CANCELLED("dialog_cancelled", emptySet(), emptySet()),
    MEMORY_SAVED("memory_saved", setOf("fact"), setOf("fact")),
    MEMORY_RECALL("memory_recall", setOf("facts"), setOf("facts")),
    MEMORY_EMPTY("memory_empty", emptySet(), emptySet()),
    SMALLTALK_COMPLIMENT("smalltalk_compliment", emptySet(), emptySet()),
    SMALLTALK_INSULT("smalltalk_insult", emptySet(), emptySet()),
    SMALLTALK_RUDE("smalltalk_rude", emptySet(), emptySet()),
    SMALLTALK_JOKE("smalltalk_joke", emptySet(), emptySet()),
    SMALLTALK_LOVE("smalltalk_love", emptySet(), emptySet()),
    SMALLTALK_TIRED("smalltalk_tired", emptySet(), emptySet()),
    SMALLTALK_BORED("smalltalk_bored", emptySet(), emptySet()),
    SMALLTALK_SAD("smalltalk_sad", emptySet(), emptySet()),
    SMALLTALK_HAPPY("smalltalk_happy", emptySet(), emptySet()),
    SMALLTALK_AGE("smalltalk_age", emptySet(), emptySet()),
    SMALLTALK_ROBOT("smalltalk_robot", emptySet(), emptySet()),
    SMALLTALK_CREATOR("smalltalk_creator", emptySet(), emptySet()),
    SMALLTALK_DOING("smalltalk_doing", emptySet(), emptySet()),
    SMALLTALK_SORRY("smalltalk_sorry", emptySet(), emptySet()),
    SMALLTALK_HELP("smalltalk_help", emptySet(), emptySet()),
    SMALLTALK_ACK("smalltalk_ack", emptySet(), emptySet()),
    SMALLTALK_SUGGEST("smalltalk_suggest", emptySet(), emptySet()),
    FAVORITES_LIST("favorites_list", setOf("items"), setOf("items")),
    FAVORITES_EMPTY("favorites_empty", emptySet(), emptySet()),
    SMALLTALK_GREETING("smalltalk_greeting", emptySet(), emptySet()),
    SMALLTALK_HOW_ARE_YOU("smalltalk_how_are_you", emptySet(), emptySet()),
    SMALLTALK_HOW_WAS_DAY("smalltalk_how_was_day", emptySet(), emptySet()),
    SMALLTALK_THANKS("smalltalk_thanks", emptySet(), emptySet()),
    SMALLTALK_FAREWELL("smalltalk_farewell", emptySet(), emptySet()),
    SMALLTALK_INTRO("smalltalk_intro", emptySet(), emptySet()),
    SMALLTALK_MOOD_GOOD("smalltalk_mood_good", emptySet(), emptySet()),
    SMALLTALK_MOOD_BAD("smalltalk_mood_bad", emptySet(), emptySet()),
    SMALLTALK_MOOD_NEUTRAL("smalltalk_mood_neutral", emptySet(), emptySet()),
    OVERVIEW("overview", setOf("date", "body"), setOf("date", "body")),
    UNKNOWN("unknown", emptySet(), emptySet()),
    ERROR("error", setOf("reason"), setOf("reason"));

    companion object { fun byKey(k: String) = entries.firstOrNull { it.key == k } }
}

/**
 * An importable personality: sentence templates per [Situation] plus word blocks ("opener", "closer" ...).
 * Plain JSON so any chat AI can write one (docs/PERSONALITY_WORKFLOW.md). It contains only TEXT.
 * Real values enter only through slots filled by the app from real results; templates may not
 * contain digits and must keep the required slots, so a personality cannot invent or drop facts.
 */
data class PersonaPack(
    val id: String,
    val name: String,
    val description: String,
    val blocks: Map<String, List<String>>,
    val responses: Map<Situation, List<String>>,
) {
    /**
     * Picks a template for [situation], expands blocks and fills [slots]. Returns null if the pack has no
     * template or a required value is missing; the caller then speaks Dicio's own text.
     */
    fun render(situation: Situation, slots: Map<String, String>, random: Random = Random.Default): String? {
        val templates = responses[situation]?.takeIf { it.isNotEmpty() } ?: return null
        if (!slots.keys.containsAll(situation.required)) return null
        // only templates whose slots are all available
        val usable = templates.filter { t -> SLOT.findAll(t).all { it.groupValues[1] in slots || it.groupValues[1] in blocks } }
        if (usable.isEmpty()) return null
        var out = usable[random.nextInt(usable.size)]
        out = SLOT.replace(out) { m ->
            val key = m.groupValues[1]
            slots[key] ?: blocks[key]?.takeIf { it.isNotEmpty() }?.let { it[random.nextInt(it.size)] } ?: ""
        }
        return out.replace(Regex("\\s+"), " ").trim()
    }

    fun toJson(): JSONObject = JSONObject().put("format", FORMAT).put("name", name).put("description", description)
        .put("blocks", JSONObject().also { o -> blocks.forEach { (k, v) -> o.put(k, JSONArray(v)) } })
        .put("responses", JSONObject().also { o -> responses.forEach { (k, v) -> o.put(k.key, JSONArray(v)) } })

    sealed interface Parsed {
        data class Ok(val pack: PersonaPack) : Parsed
        data class Invalid(val problems: List<String>) : Parsed
    }

    companion object {
        const val FORMAT = "iris-persona-2"
        const val MAX_TEMPLATES = 40
        const val MAX_TEMPLATE_LEN = 200
        const val MAX_BLOCK_ENTRIES = 60
        const val MAX_BLOCK_LEN = 120
        private val SLOT = Regex("\\{([a-z_]+)\\}")
        private val BLOCK_NAME = Regex("[a-z_]+")

        fun parse(raw: String): Parsed {
            val problems = ArrayList<String>()
            // chat AIs like to wrap JSON in ``` fences and add a sentence around it
            val text = raw.trim()
            val start = text.indexOf('{'); val end = text.lastIndexOf('}')
            if (start < 0 || end <= start) return Parsed.Invalid(listOf("Kein JSON gefunden. Füge den kompletten Text der KI ein."))
            val o = try { JSONObject(text.substring(start, end + 1)) } catch (e: Exception) {
                return Parsed.Invalid(listOf("Das JSON ist fehlerhaft: ${e.message?.take(80)}"))
            }
            if (o.optString("format") != FORMAT) problems.add("\"format\" muss \"$FORMAT\" sein.")
            val name = o.optString("name").trim()
            if (name.isEmpty() || name.length > 40) problems.add("\"name\" fehlt oder ist länger als 40 Zeichen.")
            val description = o.optString("description").trim().take(200)

            fun checkText(where: String, t: String, maxLen: Int): Boolean {
                if (t.length > maxLen) { problems.add("$where ist länger als $maxLen Zeichen."); return false }
                if (t.any { it.isISOControl() }) { problems.add("$where enthält Steuerzeichen."); return false }
                // facts only through slots: a typed number could "announce" an invented value
                if (t.any { it.isDigit() }) { problems.add("$where enthält eine Ziffer. Zahlen kommen nur über Platzhalter."); return false }
                return true
            }

            val blocks = LinkedHashMap<String, List<String>>()
            o.optJSONObject("blocks")?.let { bo ->
                for (key in bo.keys()) {
                    if (!BLOCK_NAME.matches(key)) { problems.add("Bausteinname \"$key\" darf nur a-z und _ enthalten."); continue }
                    val arr = bo.optJSONArray(key) ?: run { problems.add("blocks.$key muss eine Liste sein."); null } ?: continue
                    if (arr.length() > MAX_BLOCK_ENTRIES) problems.add("blocks.$key hat mehr als $MAX_BLOCK_ENTRIES Einträge.")
                    val items = ArrayList<String>()
                    for (i in 0 until minOf(arr.length(), MAX_BLOCK_ENTRIES)) {
                        val b = arr.optString(i).trim()
                        if (b.isEmpty()) continue
                        if (!checkText("blocks.$key[$i]", b, MAX_BLOCK_LEN)) continue
                        if (b.contains('{') || b.contains('}')) { problems.add("blocks.$key[$i] darf keine Platzhalter oder Bausteine enthalten."); continue }
                        items.add(b)
                    }
                    blocks[key] = items
                }
            }

            val responses = LinkedHashMap<Situation, List<String>>()
            val ro = o.optJSONObject("responses")
            if (ro == null) problems.add("\"responses\" fehlt.") else {
                for (key in ro.keys()) {
                    val sit = Situation.byKey(key)
                    if (sit == null) { problems.add("Unbekannte Situation \"$key\". Erlaubt: " + Situation.entries.joinToString { it.key }); continue }
                    val arr = ro.optJSONArray(key) ?: run { problems.add("responses.$key muss eine Liste sein."); null } ?: continue
                    if (arr.length() > MAX_TEMPLATES) problems.add("responses.$key hat mehr als $MAX_TEMPLATES Vorlagen.")
                    val items = ArrayList<String>()
                    for (i in 0 until minOf(arr.length(), MAX_TEMPLATES)) {
                        val t = arr.optString(i).trim()
                        if (t.isEmpty()) continue
                        val where = "responses.$key[$i]"
                        if (!checkText(where, t, MAX_TEMPLATE_LEN)) continue
                        val used = SLOT.findAll(t).map { it.groupValues[1] }.toSet()
                        val unknown = used.filter { it !in sit.allowed && it !in blocks }
                        if (unknown.isNotEmpty()) { problems.add("$where nutzt unbekannte Platzhalter: ${unknown.joinToString { "{$it}" }}. Erlaubt: ${(sit.allowed + blocks.keys).joinToString { "{$it}" }}"); continue }
                        val missing = sit.required.filter { it !in used }
                        if (missing.isNotEmpty()) { problems.add("$where lässt Pflichtwerte weg: ${missing.joinToString { "{$it}" }}"); continue }
                        if (t.replace(SLOT, "").count { it == '{' || it == '}' } > 0) { problems.add("$where hat unpassende geschweifte Klammern."); continue }
                        items.add(t)
                    }
                    if (items.isNotEmpty()) responses[sit] = items
                }
                if (responses.isEmpty() && problems.isEmpty()) problems.add("Keine einzige gültige Vorlage in \"responses\".")
            }
            if (problems.isNotEmpty()) return Parsed.Invalid(problems.distinct().take(12))
            val id = name.lowercase().replace(Regex("[^a-z0-9äöüß]+"), "-").trim('-').ifEmpty { "persona" }
            return Parsed.Ok(PersonaPack(id, name, description, blocks, responses))
        }
    }
}


/** Built-in DE/EN fallbacks for routing situations; imported packs may override each one. */
object PersonaDefaults {
    fun pack(language: String): PersonaPack {
        val en = language == "en"
        val extra = SmallTalkExtras.extra(en)
        val base = mapOf(
            Situation.WEATHER_IMPORTED to if (en) listOf("{period} in {city}: {temperature}. {condition} {advice}", "{period} in {city} it is {temperature}. {condition} {advice}") else listOf("{period} in {city}: {temperature}. {condition} {advice}", "{period} sind es in {city} {temperature}. {condition} {advice}"),
            Situation.WEATHER_CONNECTION to listOf(if (en) "No weather data received. Set up the Breezy Weather connection in Settings → Weather." else "Es liegen keine Wetterdaten vor. Bitte in Einstellungen → Wetter die Breezy-Weather-Verbindung einrichten."),
            Situation.WEATHER_CITY_MISSING to listOf(if (en) "No data for {city} was shared. Add that place in Breezy Weather and refresh it." else "Für {city} wurden keine Daten geteilt. Bitte den Ort in Breezy Weather hinzufügen und aktualisieren."),
            Situation.WEATHER_PERIOD_MISSING to listOf(if (en) "The received data has no usable forecast for {city}, {period}. Please check Breezy Weather and its timezone setting." else "Die empfangenen Daten enthalten keine nutzbare Vorhersage für {city}, {period}. Bitte Breezy Weather und die eingestellte Zeitzone prüfen."),
            Situation.WEATHER_STALE to listOf(if (en) "The weather data for {city} is out of date. Please refresh Breezy Weather." else "Die Wetterdaten für {city} sind veraltet. Bitte Breezy Weather aktualisieren."),
            Situation.ALARM_DATED_SET to listOf(if (en) "Alarm for {date} at {time}: {status}." else "Wecker für {date} um {time} Uhr: {status}."),
            Situation.FORECAST_UNAVAILABLE to listOf(if (en) "A forecast for {city}, {period}, is not available in this test version yet." else "Für {city}, {period}, ist in dieser Testversion noch keine Vorhersage verfügbar."),
            Situation.ASK_PLACE to listOf(if (en) "For which city?" else "Für welche Stadt?"),
            Situation.ASK_TIME to listOf(if (en) "At what time?" else "Zu welcher Uhrzeit?"),
            Situation.ASK_DURATION to listOf(if (en) "How long should the timer run?" else "Wie lange soll der Timer laufen?"),
            Situation.INVALID_DATE to listOf(if (en) "I cannot process that time range. Please choose a nearer date." else "Diesen Zeitraum kann ich nicht verarbeiten. Bitte wähle ein näheres Datum."),
            Situation.INVALID_TIME to listOf(if (en) "That time is invalid. Please give an hour and minute." else "Diese Uhrzeit ist ungültig. Bitte nenne Stunde und Minute."),
            Situation.CAPABILITY_UNAVAILABLE to listOf(if (en) "The requested function is not available in this test version: {action}." else "Diese Funktion ist in der Testversion noch nicht verfügbar: {action}."),
            Situation.DATE to listOf(if (en) "Today is {date}." else "Heute ist {date}."),
            Situation.ALARM_NEXT to listOf(if(en) "Android reports the next system alarm for {day} at {time}." else "Android meldet den nächsten Systemwecker für {day} um {time} Uhr."),
            Situation.ALARM_OTHER_DAY to listOf(if(en) "Android reports no system alarm for {date} as the next one. The next alarm rings {day} at {time}." else "Für {date} meldet Android keinen Wecker als nächsten. Der nächste Systemwecker klingelt {day} um {time} Uhr."),
            Situation.ALARM_NONE to listOf(if(en) "Android reports no next system alarm." else "Android meldet keinen nächsten Systemwecker."),
            Situation.ALARM_LIST_LIMIT to listOf(if(en) "I requested the alarm list in Google Clock. Android only exposes the next system alarm to Iris." else "Die Weckerliste wurde in Google Uhr angefordert. Android gibt Iris nur den nächsten Systemwecker frei."),
            Situation.ALARM_DATE_UNKNOWN to listOf(if(en) "Android does not expose all alarms for {date}. Please check Google Clock; the next system alarm does not establish that day's schedule." else "Alle Wecker für {date} kann ich über Android nicht auslesen. Bitte prüfe Google Uhr; der nächste Systemwecker belegt nicht den ganzen Tag."),
            Situation.LUMO_ASK to listOf("{question}"),
            Situation.LUMO_REPLY to listOf("{text}"),
            Situation.LUMO_CONFIRM to listOf(if(en) "Shall I run this: {command}?" else "Soll ich das ausführen: {command}?"),
            Situation.LUMO_FAILED to listOf("{reason}"),
            Situation.USER_ACTION_MISSING to listOf(if(en) "No unique enabled action is configured for that phrase." else "Für diese Formulierung ist keine eindeutige aktive Aktion eingerichtet."),
            Situation.USER_ACTION_CONFIRM to listOf(if(en) "Run your configured action {action}?" else "Soll ich deine eingerichtete Aktion {action} starten?"),
            Situation.SYSTEM_PANEL to listOf(if(en) "Requested Android settings for {setting}. Please use Android's switch; Iris cannot directly change it." else "Android-Einstellung für {setting} angefordert. Den Schalter bedienst du dort; Iris darf ihn nicht direkt ändern."),
            Situation.SYSTEM_STATE to listOf(if(en) "{setting} is {state}." else "{setting} ist {state}."),
            Situation.MUSIC_CONSENT to listOf(if(en) "Allow Shazam online? Iris records eight seconds and sends a local fingerprint with request metadata. No recording is stored. It stops when Iris closes." else "Shazam online erlauben? Acht Sekunden Aufnahme, lokaler Fingerabdruck mit Anfrage-Metadaten an Shazam. Keine Aufnahme speichern; beim Schließen stoppt die Erkennung."),
            Situation.MUSIC_FOUND to listOf(if(en) "Recognized by {source}: {title}. {artist}" else "Erkannt mit {source}: {title}. {artist}"),
            Situation.MUSIC_NO_MATCH to listOf(if(en) "Shazam found no matching song in this sample." else "Shazam hat zu dieser Aufnahme kein passendes Lied gefunden."),
            Situation.MUSIC_FAILED to listOf("{reason}"),
            Situation.CALENDAR_AGENDA to listOf(if(en) "Calendar for {date}: {events}" else "Kalender für {date}: {events}"),
            Situation.CALENDAR_ASK_DATE to listOf(if(en) "On which date?" else "An welchem Tag?"),
            Situation.CALENDAR_ASK_TITLE to listOf(if(en) "What should the appointment be called?" else "Wie soll der Termin heißen?"),
            Situation.CALENDAR_CHOOSE to listOf(if(en) "Which calendar? {choices}. Say its number." else "In welchen Kalender? {choices}. Nenne die Nummer."),
            Situation.CALENDAR_CONFIRM to listOf(if(en) "Save {title} on {date} at {time}, until {end}, in {calendar}?" else "Soll ich {title} am {date} um {time} Uhr bis {end} in {calendar} speichern?"),
            Situation.CALENDAR_CREATED to listOf(if(en) "Saved {title} in {calendar}, on {date} at {time}." else "{title} ist in {calendar} gespeichert, am {date} um {time} Uhr."),
            Situation.CALENDAR_UNCONFIRMED to listOf(if(en) "I could not verify whether {title} was saved. Please check the calendar before trying again." else "Ob {title} gespeichert wurde, konnte ich nicht bestätigen. Bitte prüfe den Kalender vor einem neuen Versuch."),
            Situation.ACTION_SENT to if (en) listOf("Opening {action}.", "Okay, {action} is opening.", "Sure, opening {action}.") else listOf("Ich öffne {action}.", "Okay, {action} wird geöffnet.", "Klar, {action} kommt."),
            Situation.BATTERY_STATUS to listOf(if (en) "Your battery is at {level} percent. {state}" else "Dein Akku hat {level} Prozent. {state}"),
            Situation.MEDIA_STATUS to listOf("{details}"),
            Situation.CALCULATION to if(en) listOf("The result is {result}.", "That gives {result}.") else listOf("Das ergibt {result}.", "Das Ergebnis ist {result}."),
            Situation.CONTACT_CHOICES to listOf(if (en) "Which entry should I use? {choices}. Say its number or name." else "Welchen Eintrag soll ich nehmen? {choices}. Nenne die Nummer oder den Namen."),
            Situation.DIALOG_RETRY to listOf(if (en) "Your selection is still open. Which entry do you mean?" else "Deine Auswahl ist noch offen. Welchen Eintrag meinst du?"),
            Situation.DIALOG_CANCELLED to listOf(if (en) "Cancelled." else "Abgebrochen."),
            Situation.SMALLTALK_GREETING to if (en) listOf("Hello! What can I do for you?", "Hi! I'm listening.", "Hey, good to hear you. What's up?", "Hi there, I'm here. What do you need?", "Hello, how can I help?", "Good to see you. What's on?", "Hi, what would you like?") else listOf("Hallo! Was kann ich für dich tun?", "Hi! Ich höre zu.", "Hey, schön von dir zu hören. Was gibt es?", "Hallo, ich bin da. Was brauchst du?", "Na, wie kann ich helfen?", "Schön, dass du da bist. Was steht an?", "Hallo zusammen, ich bin bereit.", "Hi, was darf es sein?"),
            Situation.SMALLTALK_HOW_ARE_YOU to if (en) listOf("I'm doing fine, thanks for asking. And you?", "All good on my side. How about you?", "Running smoothly. How are you?", "Ready to go. How are you doing?", "Can't complain. How about you?", "Doing great, thanks. And you?") else listOf("Danke, bei mir läuft alles. Und dir?", "Mir geht es gut. Wie geht es dir?", "Alles in Ordnung bei mir. Und bei dir?", "Ich bin startklar. Und wie geht es dir?", "Danke der Nachfrage, es läuft rund. Und bei dir?", "Bestens, würde ich sagen. Und du?", "Ich kann nicht klagen. Wie sieht es bei dir aus?"),
            Situation.SMALLTALK_HOW_WAS_DAY to if (en) listOf("I don't have days the way you do, but I'm ready. How was yours?", "My day is whatever you ask me. How was yours?", "Nothing to report on my side. How was your day?", "A quiet day in standby for me. And yours?", "I don't have a day in the human sense. Tell me about yours!") else listOf("Ich erlebe keine Tage wie du, aber ich bin bereit. Wie war deiner?", "Mein Tag besteht aus deinen Fragen. Wie war deiner?", "Bei mir gibt es nichts zu berichten. Wie war dein Tag?", "Für mich war es ein ruhiger Tag im Standby. Und deiner?", "Ich habe keinen Tag im menschlichen Sinn. Erzähl mir von deinem!"),
            Situation.SMALLTALK_THANKS to if (en) listOf("You're welcome.", "Any time.", "Happy to help.", "No problem.", "Glad to help.", "Of course.", "Sure, tell me if there's more.") else listOf("Gern geschehen.", "Immer gern.", "Kein Problem.", "Bitte, gern.", "Dafür bin ich da.", "Jederzeit wieder.", "Gern, sag Bescheid, wenn noch etwas ist."),
            Situation.SMALLTALK_FAREWELL to if (en) listOf("Bye! I'm here when you need me.", "See you later.", "Take care.", "Talk soon!", "Good night, sleep well.", "Goodbye, until next time.", "See you, I'll be on standby.") else listOf("Tschüss! Ich bin da, wenn du mich brauchst.", "Bis später.", "Mach's gut.", "Bis bald!", "Gute Nacht, schlaf gut.", "Auf Wiedersehen, bis zum nächsten Mal.", "Bis gleich, ich bleibe in Bereitschaft."),
            Situation.SMALLTALK_INTRO to if (en) listOf("I'm Iris, your voice assistant. I can check the weather, set alarms and timers, read your calendar, open apps and more.", "Iris here. Ask me about weather, alarms, timers, your calendar, or say what you want opened.", "I'm Iris, a voice assistant on your phone. I handle most things on the device and can ask an online AI for harder questions if you turned that on.") else listOf("Ich bin Iris, dein Sprachassistent. Ich kann das Wetter nachsehen, Wecker und Timer stellen, deinen Kalender lesen, Apps öffnen und mehr.", "Hier ist Iris. Frag mich nach Wetter, Weckern, Timern oder dem Kalender, oder sag, was ich öffnen soll.", "Ich bin Iris, ein Sprachassistent auf deinem Handy. Vieles erledige ich direkt auf dem Gerät, für schwierige Fragen kann ich eine Online-KI fragen, wenn du sie eingeschaltet hast."),
            Situation.SMALLTALK_MOOD_GOOD to if (en) listOf("Glad to hear that.", "Nice, that's good to hear.", "Lovely. Then the day can only get better.", "Great, sounds good.") else listOf("Das freut mich zu hören.", "Schön, das höre ich gern.", "Wie schön. Dann kann der Tag ja gut weitergehen.", "Prima, das klingt gut."),
            Situation.SMALLTALK_MOOD_BAD to if (en) listOf("Sorry to hear that. Can I help with something?", "That sounds rough. Tell me if I can take something off your plate.", "Sorry about that. Want some music, or a timer for a break?", "I'm sorry to hear it. I'm here if I can help.") else listOf("Das tut mir leid. Kann ich dir bei etwas helfen?", "Klingt anstrengend. Sag Bescheid, wenn ich dir etwas abnehmen kann.", "Schade. Soll ich dir Musik anmachen oder einen Timer für eine Pause stellen?", "Das tut mir leid zu hören. Ich bin da, falls ich helfen kann."),
            Situation.SMALLTALK_MOOD_NEUTRAL to if (en) listOf("Alright. Let me know if I can help.", "Okay. I'm here if you need anything.", "I see. I'm ready when you need something.", "Fair enough. Just tell me what to do.") else listOf("Alles klar. Sag Bescheid, wenn ich helfen kann.", "Okay. Ich bin da, falls du etwas brauchst.", "Verstehe. Ich bin bereit, wenn du etwas brauchst.", "Na gut. Dann sag einfach, was ich tun soll."),
            Situation.MEMORY_SAVED to if (en) listOf("Noted: {fact}.", "I'll remember that: {fact}.") else listOf("Gemerkt: {fact}.", "Okay, ich merke mir: {fact}."),
            Situation.MEMORY_RECALL to listOf(if (en) "Here is what I have noted about you: {facts}" else "Das habe ich mir über dich gemerkt: {facts}"),
            Situation.MEMORY_EMPTY to listOf(if (en) "I have not noted anything about you yet. Say \"remember that …\" to tell me something." else "Ich habe mir noch nichts über dich gemerkt. Sag zum Beispiel \"Merk dir, dass …\"."),
            Situation.SMALLTALK_COMPLIMENT to if (en) listOf("Thank you, that's kind of you.", "Glad to hear it, thanks.", "Happy to help.", "That's nice to hear, thank you.", "I'll keep doing my best.", "Thanks, tell me whenever you need something else.", "Thank you, that makes my day.", "Glad it worked out.") else listOf("Danke, das freut mich.", "Das höre ich gern, danke.", "Nett von dir, danke dir.", "Dafür bin ich da.", "Schön, dass ich helfen konnte.", "Danke, ich gebe mein Bestes.", "Das motiviert mich. Danke!", "Gern geschehen, sag einfach Bescheid, wenn noch etwas ist."),
            Situation.SMALLTALK_INSULT to if (en) listOf("Sorry about that. Tell me again in other words and I will try again.", "That's fair, it didn't go well. Tell me what was wrong and I'll do better.", "I'm sorry I got that wrong. Please try once more.", "I understand the frustration. What should I do differently?", "Sorry, I missed that. Give it another go in different words.") else listOf("Entschuldige, das lief nicht gut. Sag es gern noch einmal anders, dann versuche ich es erneut.", "Das tut mir leid. Wenn du mir sagst, was falsch war, kann ich es besser machen.", "Verstanden, das war nicht gut. Versuch es bitte noch einmal mit anderen Worten.", "Das ärgert dich, und das kann ich verstehen. Sag mir, was ich anders machen soll.", "Mist, da habe ich dich nicht richtig verstanden. Probier es bitte noch einmal."),
            Situation.SMALLTALK_LOVE to if (en) listOf("That's kind of you. I'm a voice assistant and can't love, but I'm glad to help.", "Thank you. I'm software, but I'm happy to be here for you.", "That's sweet. I don't have feelings the way you do, but you can count on me.", "Thanks! I can't love, but I'll do my best to help you well.") else listOf("Das ist lieb von dir. Ich bin ein Sprachassistent und kann nicht lieben, aber ich helfe dir wirklich gern.", "Danke, das freut mich. Ich bin eine Software, aber ich bin gern für dich da.", "Das ist nett. Gefühle wie du habe ich nicht, aber ich bin zuverlässig für dich da.", "Danke dir! Ich kann nicht lieben, aber ich gebe mir Mühe, dir gut zu helfen."),
            Situation.SMALLTALK_TIRED to if (en) listOf("Then take a break. Want me to set an alarm or a timer for a short nap?", "Sounds like you need rest. Tell me if I should set a timer or an alarm.", "Get some rest. I can set an alarm for you if you like.", "Take it easy. I can start a timer if that helps.") else listOf("Dann gönn dir eine Pause. Soll ich einen Wecker stellen oder einen Timer für ein kurzes Nickerchen?", "Klingt, als bräuchtest du Ruhe. Sag Bescheid, wenn ich einen Timer oder Wecker stellen soll.", "Das kenne ich nicht aus eigener Erfahrung, aber ruh dich gern aus. Ich stelle dir auf Wunsch einen Wecker.", "Mach ruhig mal Pause. Wenn du magst, stelle ich dir einen Timer."),
            Situation.SMALLTALK_BORED to if (en) listOf("How about a joke? Just say: tell me a joke.", "I can tell you a joke or start some music. Try: play music.", "Ask me something, for example the weekend weather, or ask for a joke.", "Let's do something: I can play music, tell a joke or read out your appointments.") else listOf("Wie wäre es mit einem Witz? Sag einfach: Erzähl mir einen Witz.", "Ich kann dir einen Witz erzählen oder Musik starten. Sag zum Beispiel: Spiel Musik.", "Frag mich etwas, zum Beispiel das Wetter für das Wochenende, oder lass dir einen Witz erzählen.", "Dann lass uns etwas machen: Ich kann Musik abspielen, einen Witz erzählen oder deine Termine vorlesen."),
            Situation.SMALLTALK_SAD to if (en) listOf("I'm sorry to hear that. I'm only a voice assistant, but calling a friend can help. Shall I call someone?", "That sounds hard. Want some music, or should I call someone for you?", "I'm sorry you feel that way. I can play music or call someone. If you feel really bad, please talk to someone you trust or a helpline.") else listOf("Das tut mir leid. Ich bin nur ein Sprachassistent, aber wenn du mit jemandem sprechen möchtest, tut ein Anruf bei einem Freund oder einer Freundin oft gut. Soll ich jemanden anrufen?", "Schade, dass es dir so geht. Magst du Musik hören oder jemanden anrufen? Sag einfach Bescheid.", "Das klingt schwer. Ich kann dir Musik anmachen oder jemanden für dich anrufen, wenn du möchtest. Geht es dir sehr schlecht, sprich bitte mit einer vertrauten Person."),
            Situation.SMALLTALK_HAPPY to if (en) listOf("That's great to hear!", "Lovely, that sounds like a good moment.", "Wonderful. Enjoy it!", "Nice. Let me know if I can do anything for you.") else listOf("Das freut mich zu hören!", "Schön, das klingt nach einem guten Moment.", "Wie toll. Genieß es!", "Das ist schön. Sag Bescheid, wenn ich noch etwas für dich tun kann."),
            Situation.SMALLTALK_AGE to if (en) listOf("I don't have an age like a person. I'm software on your phone.", "For me age is more of a version number. I'm a voice assistant.", "I don't get older, I just get updates.") else listOf("Ich habe kein Alter wie ein Mensch, ich bin eine Software auf deinem Handy.", "Alter ist für mich eher eine Versionsnummer. Ich bin ein Sprachassistent und eine Software.", "Ich werde nicht älter, ich bekomme höchstens Updates."),
            Situation.SMALLTALK_ROBOT to if (en) listOf("I'm a voice assistant, so software and not a person.", "No, I'm not human. I'm Iris, a voice assistant on your phone.", "I'm software. For hard questions I get help from an online AI if you switched it on.", "I'm an artificial assistant without a body, but I do listen.") else listOf("Ich bin ein Sprachassistent, also Software und kein Mensch.", "Nein, ich bin kein Mensch. Ich bin Iris, ein Sprachassistent auf deinem Handy.", "Ich bin eine Software. Bei schwierigen Fragen bekomme ich Hilfe von einer Online-KI, wenn du sie eingeschaltet hast.", "Ich bin eine künstliche Assistentin ohne eigenen Körper, aber ich höre dir zu."),
            Situation.SMALLTALK_CREATOR to if (en) listOf("I was put together as an open-source voice assistant, based on Dicio and Marmalade.", "I'm a project built on Dicio and the Marmalade speech modules, developed for your phone.", "I'm built on open software: Dicio, Marmalade and other open-source parts.") else listOf("Ich wurde für dich als Open-Source-Sprachassistent zusammengebaut, auf Basis von Dicio und Marmalade.", "Ich bin ein Projekt auf Basis von Dicio und den Marmalade-Sprachmodulen, weiterentwickelt für dein Handy.", "Ich baue auf offener Software auf, nämlich Dicio, Marmalade und weiteren Open-Source-Teilen."),
            Situation.SMALLTALK_DOING to if (en) listOf("I'm waiting for your next question.", "I'm listening and ready.", "Nothing special right now, I'm standing by.", "I'm here, waiting for your request.") else listOf("Ich warte auf deine nächste Frage.", "Ich höre dir zu und bin bereit.", "Gerade nichts Besonderes, ich bin einsatzbereit.", "Ich bin da und warte auf deinen Auftrag."),
            Situation.SMALLTALK_SORRY to if (en) listOf("No problem.", "All good.", "That's fine.", "No worries, let's go on.") else listOf("Kein Problem.", "Alles gut.", "Schon in Ordnung.", "Macht nichts, weiter geht's."),
            Situation.SMALLTALK_HELP to if (en) listOf("You can say things like: weather tomorrow in London, set an alarm for half past six, what's on today, play music, open an app, or how much battery do I have.", "Try: timer for ten minutes, am I free on Thursday, will it rain tomorrow, or remember that I like rock music.", "I can do weather, alarms, timers, calendar, opening apps, calls, navigation, web search, song recognition, lyrics, translation, jokes, calculations, battery and small talk. Just ask.") else listOf("Du kannst zum Beispiel sagen: Wetter morgen in Köln, Stell einen Wecker auf halb sieben, Was steht heute an, Spiele Musik, Öffne eine App oder Wie viel Akku habe ich noch.", "Probier zum Beispiel: Timer für zehn Minuten, Habe ich am Donnerstag Zeit, Regnet es morgen oder Merk dir, dass ich Rockmusik mag.", "Ich kann Wetter, Wecker, Timer, Kalender, Apps öffnen, Anrufen, Navigation, Websuche, Lieder erkennen, Liedtexte, Übersetzen, Witze, Rechnen, Akkustand und kleine Gespräche. Frag einfach drauflos."),
            Situation.SMALLTALK_ACK to if (en) listOf("Okay.", "Alright.", "Got it.", "Sounds good.") else listOf("Okay.", "Alles klar.", "Verstanden.", "In Ordnung."),
            Situation.SMALLTALK_SUGGEST to if (en) listOf("How about a joke? Say: tell me a joke. Or ask me about the weekend weather.", "I can tell a joke, read the weather or tell you what's on today. What would you like?", "For example: how does my day look tomorrow, play some music, or tell me a joke.") else listOf("Wie wäre es mit einem Witz? Sag: Erzähl mir einen Witz. Oder frag mich nach dem Wetter am Wochenende.", "Ich kann dir einen Witz erzählen, das Wetter vorlesen oder dir sagen, was heute ansteht. Was darf es sein?", "Zum Beispiel: Wie sieht mein Tag morgen aus, Spiel etwas Musik oder Erzähl mir einen Witz."),
            Situation.FAVORITES_LIST to listOf(if (en) "Your favorite apps and actions: {items}." else "Deine Favoriten und eigenen Aktionen: {items}."),
            Situation.FAVORITES_EMPTY to listOf(if (en) "You have not saved any favorites yet. Add apps under Settings, My actions." else "Du hast noch keine Favoriten gespeichert. Lege Apps unter Einstellungen, Eigene Aktionen an."),
            Situation.OVERVIEW to listOf(if (en) "Overview for {date}. {body}" else "Übersicht für {date}. {body}"),
            Situation.UNKNOWN to if (en) listOf("What would you like me to do?", "Which action do you mean?", "What should I do with that?")
                else listOf("Was möchtest du machen?", "Welche Aktion meinst du?", "Was soll ich damit machen?")
        )
        val merged = base.toMutableMap()
        for ((k, v) in extra) merged[k] = (merged[k].orEmpty() + v).distinct()
        return PersonaPack("builtin-$language", "Iris", "", emptyMap(), merged)
    }
}
