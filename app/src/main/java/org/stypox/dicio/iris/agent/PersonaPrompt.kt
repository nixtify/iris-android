package org.stypox.dicio.iris.agent

/** The prompt users copy into any chat AI to get an importable personality (same text as docs/PERSONALITY_WORKFLOW.md). */
object PersonaPrompt {
    val TEMPLATE: String = """
Du schreibst eine Persönlichkeitsdatei für den Sprachassistenten "Iris" (Deutsch, wird per Sprachausgabe vorgelesen).
Antworte AUSSCHLIESSLICH mit einem JSON-Objekt, ohne Erklärung, ohne Markdown-Umrandung.

Format "iris-persona-2":
{"format":"iris-persona-2","name":"…","description":"…","blocks":{"opener":[…],"closer":[…]},"responses":{…}}

responses braucht diese Situationen, jeweils mit mindestens 8 verschiedenen Vorlagen (Abwechslung ist wichtig!):
weather (Pflicht {city} und {temp}; erlaubt {description}, {wind}), time (Pflicht {time}), alarm_set (Pflicht {time} und {status}),
alarm_next (Pflicht {time}; erlaubt {day}), alarm_none, timer_set (Pflicht {duration}), flashlight_on, flashlight_off,
media (erlaubt {action}), app_opened (Pflicht {app}), app_not_found (Pflicht {app}), calculation (Pflicht {result}),
unknown, error (Pflicht {reason}).
Optionale aktuelle Situationen: weather_imported (Pflicht {city}, {period}, {temperature}; erlaubt {condition}, {advice}),
weather_connection, weather_city_missing (Pflicht {city}), weather_period_missing (Pflicht {city}, {period}),
weather_stale (Pflicht {city}), alarm_dated_set (Pflicht {date}, {time}, {status}).
{temperature} enthält bereits Einheiten. {status} unverändert wiedergeben: übergeben ist keine Bestätigung.

Regeln: Keine Ziffern schreiben; Zahlen kommen nur über die Platzhalter. Eine Vorlage hat höchstens 200 Zeichen.
blocks sind Listen kurzer Wortbausteine (höchstens 120 Zeichen), die du in Vorlagen als {opener}, {closer} usw. einsetzt
(Namen nur a-z und _; Bausteine enthalten keine Platzhalter). Nutze mindestens "opener" und "closer", mit je 15 Einträgen.
Sprich den Nutzer so an, wie es zur Persönlichkeit passt. Bleib bei Fehlern sachlich genug, dass klar ist, was nicht geklappt hat.
Beleidige nie wirklich und schreibe nichts, was Fakten erfindet.

Die Persönlichkeit soll sein: <HIER BESCHREIBEN>
""".trimIndent()
}
