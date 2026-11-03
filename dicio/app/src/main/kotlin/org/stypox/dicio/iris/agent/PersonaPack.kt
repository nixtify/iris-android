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
        return PersonaPack("builtin-$language", "Iris", "", emptyMap(), mapOf(
            Situation.WEATHER_IMPORTED to listOf(if (en) "For {city}, {period}: {temperature}. {condition} {advice}" else "Für {city}, {period}: {temperature}. {condition} {advice}"),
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
            Situation.ALARM_NONE to listOf(if(en) "Android reports no next system alarm." else "Android meldet keinen nächsten Systemwecker."),
            Situation.ALARM_LIST_LIMIT to listOf(if(en) "I requested the alarm list in Google Clock. Android only exposes the next system alarm to Iris." else "Die Weckerliste wurde in Google Uhr angefordert. Android gibt Iris nur den nächsten Systemwecker frei."),
            Situation.ALARM_DATE_UNKNOWN to listOf(if(en) "Android does not expose all alarms for {date}. Please check Google Clock; the next system alarm does not establish that day's schedule." else "Alle Wecker für {date} kann ich über Android nicht auslesen. Bitte prüfe Google Uhr; der nächste Systemwecker belegt nicht den ganzen Tag."),
            Situation.LUMO_ASK to listOf("{question}"),
            Situation.LUMO_REPLY to listOf("{text}"),
            Situation.LUMO_CONFIRM to listOf(if(en) "Lumo proposes: {command}. Shall Iris run this?" else "Lumo schlägt vor: {command}. Soll Iris das ausführen?"),
            Situation.LUMO_FAILED to listOf(if(en) "Lumo: {reason}" else "Lumo: {reason}"),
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
            Situation.ACTION_SENT to listOf(if (en) "Request sent: {action}." else "Anfrage übergeben: {action}."),
            Situation.BATTERY_STATUS to listOf(if (en) "Your battery is at {level} percent. {state}" else "Dein Akku hat {level} Prozent. {state}"),
            Situation.MEDIA_STATUS to listOf("{details}"),
            Situation.CALCULATION to if(en) listOf("The result is {result}.", "That gives {result}.") else listOf("Das ergibt {result}.", "Das Ergebnis ist {result}."),
            Situation.CONTACT_CHOICES to listOf(if (en) "Which entry should I use? {choices}. Say its number or name." else "Welchen Eintrag soll ich nehmen? {choices}. Nenne die Nummer oder den Namen."),
            Situation.DIALOG_RETRY to listOf(if (en) "Your selection is still open. Which entry do you mean?" else "Deine Auswahl ist noch offen. Welchen Eintrag meinst du?"),
            Situation.DIALOG_CANCELLED to listOf(if (en) "Cancelled." else "Abgebrochen."),
            Situation.UNKNOWN to if (en) listOf("What would you like me to do?", "Which action do you mean?", "What should I do with that?")
                else listOf("Was möchtest du machen?", "Welche Aktion meinst du?", "Was soll ich damit machen?")
        ))
    }
}
