# Persönlichkeiten: Workflow

Ziel: Du lässt dir von **irgendeiner KI** (Lumo, ChatGPT, Claude, Mistral …) eine Persönlichkeit schreiben und
importierst sie in Iris. Iris selbst braucht dafür kein KI-Modell. Eine Persönlichkeit ist **eine JSON-Datei voller
Satzvorlagen und Wortbausteine**. Iris sucht sich zur Situation (Wetter, Wecker, Timer …) eine Vorlage aus, würfelt
Bausteine dazu und setzt die **echten Werte** ein.

## Ablauf in vier Schritten

1. In Iris: *Einstellungen → Iris → Persönlichkeit → „Vorlage für die KI kopieren"*.
2. In einer KI deiner Wahl einfügen und dahinter beschreiben, wie Iris sein soll
   („frech wie ein Berliner Taxifahrer", „trocken-britischer Butler", „Drill-Coach"). Die KI antwortet nur mit JSON.
3. Die Antwort kopieren, in Iris *„Persönlichkeit importieren" → Einfügen* (oder als `.json`-Datei wählen).
   Iris prüft die Datei und nennt dir deutsch, was nicht passt. Dann zurück zur KI: „Behebe: …".
4. Persönlichkeit auswählen. Löschen und Wechseln jederzeit.

## Das Format `iris-persona-2`

```json
{
  "format": "iris-persona-2",
  "name": "Frecher Kumpel",
  "description": "Sarkastisch, aber nie verletzend.",
  "blocks": {
    "opener": ["Na gut.", "Ja, wie du willst, Chef.", "Bitte sehr, Majestät."],
    "closer": ["Gern geschehen.", "Du schuldest mir was.", "Sag nichts."]
  },
  "responses": {
    "weather":       ["{opener} In {city} gibt es gerade {description}, {temp} Grad. {closer}"],
    "time":          ["Es ist {time} Uhr. Du hast also noch Zeit zu trödeln."],
    "alarm_set":     ["{opener} Wecker für {time} Uhr, Status: {status}."],
    "alarm_next":    ["Dein nächster Wecker klingelt {day} um {time} Uhr."],
    "alarm_none":    ["Da ist kein Wecker. Du lebst gefährlich."],
    "timer_set":     ["{opener} Timer läuft, {duration}."],
    "flashlight_on": ["Es werde Licht."],
    "flashlight_off":["Und wieder dunkel."],
    "media":         ["{opener} Medientaste gesendet: {action}."],
    "app_opened":    ["{opener} {app} ist offen."],
    "app_not_found": ["{app}? Kenne ich nicht, ist nicht installiert."],
    "calculation":   ["Das macht {result}. Rechnen kann ich, Zuhören auch."],
    "unknown":       ["Das habe ich nicht verstanden. Sag es bitte anders."],
    "error":         ["Hat nicht geklappt: {reason}"]
  }
}
```

### Situationen und die Werte, die Iris einsetzt

| Situation (`responses.…`) | Pflicht-Platzhalter | weitere erlaubte |
|---|---|---|
| `weather` | `{city}`, `{temp}` | `{description}`, `{wind}` |
| `time` | `{time}` | |
| `alarm_set` | `{time}`, `{status}` | |
| `alarm_next` | `{time}` | `{day}` |
| `alarm_none` | – | |
| `timer_set` | `{duration}` | |
| `flashlight_on`, `flashlight_off` | – | |
| `media` | – | `{action}` |
| `app_opened`, `app_not_found` | `{app}` | |
| `calculation` | `{result}` | |
| `unknown` | – | |
| `error` | `{reason}` | |

`{status}` ist „bestätigt" oder „an die Uhr-App übergeben": Android bestätigt Wecker nicht immer, Iris sagt das ehrlich.
`{reason}` ist die sachliche Fehlermeldung. Jede Situation darf beliebig viele Vorlagen haben (Iris wählt zufällig).

### Wortbausteine

`blocks` sind frei benannte Listen (`opener`, `closer`, `filler`, `anrede`, … nur `a-z` und `_`). In einer Vorlage ersetzt
`{opener}` den Baustein durch einen zufälligen Eintrag der Liste. Bausteine dürfen selbst keine Platzhalter oder Bausteine enthalten.

### Regeln (werden beim Import geprüft)

- Höchstens 40 Vorlagen je Situation, 200 Zeichen je Vorlage, 60 Einträge je Baustein, 120 Zeichen je Baustein.
- **Keine Ziffern** in Vorlagen und Bausteinen. Zahlen kommen nur über Platzhalter aus echten Ergebnissen. So kann eine
  Persönlichkeit keine falschen Werte „vorsagen".
- Jede Vorlage muss die Pflicht-Platzhalter ihrer Situation enthalten und darf nur erlaubte Platzhalter und vorhandene Bausteine benutzen.
  Damit kann eine Persönlichkeit keine Fakten weglassen.
- Erfolgs-Situationen (`alarm_set`, `timer_set`, `flashlight_*`, `app_opened` …) werden **nur gesprochen, nachdem die Aktion wirklich geklappt hat**.
  Bei Fehlern spricht Iris die sachliche Fehlermeldung (`error`-Vorlage mit `{reason}`).
- Eine Persönlichkeit enthält **nur Text**. Sie kann nichts ausführen, keine Einstellungen ändern und keine Regeln der App aushebeln.
- Fehlt für eine Situation eine Vorlage, spricht Iris Dicios Standardtext.

## Vorlage für die KI (so ist sie auch in der App hinterlegt)

```
Du schreibst eine Persönlichkeitsdatei für den Sprachassistenten "Iris" (Deutsch, wird per Sprachausgabe vorgelesen).
Antworte AUSSCHLIESSLICH mit einem JSON-Objekt, ohne Erklärung, ohne Markdown-Umrandung.

Format "iris-persona-2":
{"format":"iris-persona-2","name":"…","description":"…","blocks":{"opener":[…],"closer":[…]},"responses":{…}}

responses braucht diese Situationen, jeweils mit mindestens 8 verschiedenen Vorlagen (Abwechslung ist wichtig!):
weather (Pflicht {city} und {temp}; erlaubt {description}, {wind}), time (Pflicht {time}), alarm_set (Pflicht {time} und {status}),
alarm_next (Pflicht {time}; erlaubt {day}), alarm_none, timer_set (Pflicht {duration}), flashlight_on, flashlight_off,
media (erlaubt {action}), app_opened (Pflicht {app}), app_not_found (Pflicht {app}), calculation (Pflicht {result}),
unknown, error (Pflicht {reason}).

Regeln: Keine Ziffern schreiben, auch nicht als Ziffern in Wörtern; Zahlen kommen nur über die Platzhalter. Eine Vorlage hat höchstens
200 Zeichen. blocks sind Listen kurzer Wortbausteine (höchstens 120 Zeichen), die du in Vorlagen als {opener}, {closer} usw. einsetzt
(Namen nur a-z und _; Bausteine enthalten keine Platzhalter). Nutze mindestens "opener" und "closer", mit je 15 Einträgen.
Sprich den Nutzer so an, wie es zur Persönlichkeit passt. Bleib bei Fehlern und Rückfragen sachlich genug, dass klar ist, was nicht geklappt hat.
Beleidige nie wirklich und schreibe nichts, was Fakten erfindet.

Die Persönlichkeit soll sein: <HIER BESCHREIBEN>
```

## Was die Datei **nicht** kann

Neue Befehle, Wissen oder echte Gespräche. Sie macht aus festen Antworten abwechslungsreiche, charaktervolle Antworten. Freie
Fragen („Warum ist der Himmel blau?") braucht ein Sprachmodell. Der KI-Modus liegt ausgebaut in `dicio/app/src/ai-disabled/`.

## Alexa 2.0: Rückfragen und Routing (M1)

Zusätzliche optionale Situationen im bestehenden Format (alte Pakete bleiben gültig):

| Situation | Pflicht-Platzhalter | Bedeutung |
|---|---|---|
| `ask_place` | – | Ort fehlt; keine stille IP-Ortung |
| `ask_time` | – | eindeutige Uhrzeit fehlt |
| `ask_duration` | – | Timer-Dauer fehlt |
| `invalid_date` | – | ungültiger oder nicht unterstützter Zeitraum |
| `invalid_time` | – | Stunde/Minute außerhalb des gültigen Bereichs |
| `forecast_unavailable` | `{city}`, `{period}` | Vorhersage noch nicht angebunden; nennt Ort und Zeitraum statt aktuelle Werte vorzutäuschen |
| `capability_unavailable` | `{action}` | erkannte Funktion noch nicht verfügbar oder deaktiviert |
| `date` | `{date}` | tatsächliches Datum |

Die DE-/EN-Standardantworten stehen zentral in `PersonaDefaults` in `PersonaPack.kt`, werden mit demselben Parser geprüft und können von importierten Paketen überschrieben werden. Der IntentRouter liefert nur typisierte Intents/Slots. Unbekannte Eingaben gehen weiter an Dicio; der letzte Fallback fragt kurz nach der gewünschten Aktion, ohne Wetter-/Timer-Beispielblock.

## Zusammengeführte Sprachoberfläche / Breezy / datierte Wecker

Aktueller Importpfad: **Einstellungen → Persönlichkeit**. Das Format bleibt `iris-persona-2`;
vorhandene Pakete bleiben gültig. Neue optionale Situationen:

| Situation | Pflicht-Platzhalter | Weitere erlaubte | Bedeutung |
|---|---|---|---|
| `weather_imported` | `{city}`, `{period}`, `{temperature}` | `{advice}`, `{condition}` | reale Breezy-Werte mit Einheiten |
| `weather_connection` | – | – | Empfang/Einrichtung fehlt |
| `weather_city_missing` | `{city}` | – | Ort nicht eindeutig im Snapshot |
| `weather_period_missing` | `{city}`, `{period}` | – | Tag/Stundenwerte fehlen |
| `weather_stale` | `{city}` | – | Daten zu alt / unplausibel zukünftig |
| `alarm_dated_set` | `{date}`, `{time}`, `{status}` | – | datierter Alarm an Android übergeben |

`temperature` enthält bereits die Einheit und ggf. Min/Max: keine zusätzlichen „Grad“ in die Vorlage
schreiben. `status` ist nur dann bestätigt, wenn `AlarmManager.getNextAlarmClock()` den Zeitpunkt meldet;
andernfalls ausdrücklich übergeben/unbestätigt. Keine Vorlage darf daraus eine garantierte Bestätigung
machen. Chat und Sprachausgabe zeigen denselben gerenderten Text. Neue Situationen werden durch den
zentralen Parser und DE/EN-Standardpakettests geprüft. Die alte Wettervorlage `weather` bleibt für die
Kompatibilität importierter Pakete erhalten; aktuelle Breezy-Antworten verwenden `weather_imported`.

### Stundenwerte und TTS-Status

`weather_imported` bleibt dasselbe Format. `{period}` enthält bei Stundenantworten den echten
Timestamp-Bereich, `{temperature}` Werte mit Einheiten. `{advice}` nennt bei Stundenreihen den höchsten
gemeldeten stündlichen Regenwert und gegebenenfalls unvollständige Wahrscheinlichkeiten; das ist keine
berechnete Gesamtwahrscheinlichkeit. Die Standardvorlagen enthalten diese Hinweise. Es wurden keine
neuen Situationen hinzugefügt. Der getestete Wetterdienst liefert weiterhin Situation + reale Werte;
der IntentRouter formuliert keine freie Antwort.

Die Ausgabe wartet beim Kaltstart auf die Engine. „Iris spricht“ wird erst vom echten TTS-Startcallback
ausgelöst; davor heißt es „Sprachausgabe wird vorbereitet“. Stop/Verlassen verwirft alte IDs/Callbacks.
Das belegt keine hörbare Wiedergabe auf dem Pixel; die Geräteabnahme bleibt erforderlich.

## Dialog- und Fähigkeitsausbau

Neue optionale Situationen (Format unverändert, alte Pakete bleiben importierbar):

| Situation | Pflichtwerte | Weitere Werte |
|---|---|---|
| `contact_choices` | `{choices}` | – |
| `dialog_retry`, `dialog_cancelled` | – | – |
| `action_sent` | `{action}` | – |
| `battery_status` | `{level}` | `{state}` |
| `media_status` | `{details}` | – |
| `calendar_agenda` | `{date}`, `{events}` | – |
| `calendar_ask_date`, `calendar_ask_title` | – | – |
| `calendar_choose` | `{choices}` | – |
| `calendar_confirm` | `{title}`, `{date}`, `{time}`, `{end}`, `{calendar}` | – |
| `calendar_created` | `{title}`, `{date}`, `{time}`, `{calendar}` | – |
| `calendar_unconfirmed` | `{title}` | – |
| `alarm_list_limit` | – | – |
| `alarm_date_unknown` | `{date}` | – |

`action_sent` ist ausschließlich eine Übergabe, keine bestätigte Wiedergabe, kein erkannter Song und
keine gelesene Suchergebnisliste. `calendar_created` erst nach bestätigtem Entwurf, Schreibrecht,
Insert und Rücklesen. `calendar_unconfirmed` darf nicht als „nicht gespeichert“ umformuliert werden:
Ein zweiter Versuch kann sonst einen Doppeltermin anlegen. Kalenderlisten sind keine Zusicherung freier Zeit.
`choices` stammen aus genau derselben nummerierten Liste wie die auswählbaren Kontakte/Kalender.
`temperature` enthält jetzt ausgeschriebene Einheiten; keine Symbol-/Grad-Ergänzung in Vorlagen nötig.

Hundert Varianten sind ein Ausbauziel, keine automatische Erkennungsverbesserung. Sprachkorpus,
Slots/Dialogzustände und Antwortbausteine werden getrennt versioniert. Ein externes/locales LLM darf
später Vorlagen vorab erzeugen; Iris benötigt dafür kein Laufzeitmodell. Keine Fakten oder Aktionen
in Vorlagen erfinden. Details: `roadmap/IRIS_EXPANSION.md`.

## Neue Situationen: Musikerkennung, Einstellungen und eigene Aktionen

`music_consent` (keine Slots): nur optionale Fingerprint-Übertragung nach Ja. `music_found`:
`{title}`, `{artist}`, `{source}` aus echter Anbieterantwort; `music_no_match` ohne Slots; `music_failed`:
`{reason}`. `system_panel`: `{setting}` bezeichnet lediglich die geöffnete Android-Einstellung,
niemals einen bestätigten Schaltzustand. `system_state`: `{setting}`, `{state}` sind echte API-Werte.
`user_action_confirm`: `{action}`; `user_action_missing` ohne Slots. Ausführung bestätigt höchstens
die Übergabe (`action_sent`), keine App-interne Remoteaktion. Vorlagen bleiben höchstens 200 Zeichen;
Schreibvarianten/unscharfes Ja gehören nicht in Persönlichkeitsdateien, sondern in geprüfte Parser.

## Viele Antworten ohne Laufzeit-LLM

Der vorhandene Import erlaubt bis zu40 Vorlagen je Situation und60 Einträge je Wortbaustein.
Schon20 Vorlagen mit fünf passenden Einstiegen ergeben100 Formulierungen, ohne Netzwerk oder
Modellinferenz. Die Auswahl bleibt an dieselbe Situation und die echten Werte gebunden; Fehler/
fehlende Daten werden nicht durch besonders selbstsichere Texte ersetzt. Varianten sollten im
Vorlesen geprüft werden: Zahlenwerte als Slots, Einheiten ausgeschrieben, kurze Sätze. Ein anderer
Antworttext erweitert keine Fähigkeit und ersetzt keine neue Slot-/Handler-Implementierung.

## Lumo-Situationen (optionaler Cloudmodus)

`lumo_reply`: Pflichtslot `{text}`, durch den Protokoll-/Claim-Guard akzeptierter Gesprächsinhalt.
`lumo_ask`: `{question}`, ausschließlich native Rückfrage zu einem geprüften Slot-Enum, keine
vom Modell erfundenen Fakten. `lumo_confirm`: `{command}` zeigt den tatsächlich vorgeschlagenen
Befehl vor relevanten Mutationen. `lumo_failed`: `{reason}` ist eine lokale Fehlermeldung, keine
Bestätigung. Native Toolresultate verwenden weiterhin ihre vorhandenen Situationen mit echten
Werten. Persönlichkeitspakete erweitern keine Berechtigungen oder Skill-Scopes.
