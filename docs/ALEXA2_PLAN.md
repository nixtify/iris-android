> Fortschreibung 03.11.2026: Der spätere Nutzerauftrag ergänzt optionales Lumo direkt im
> eingebetteten normalen Webclient, ohne zusätzlichen API-Server/Early Access. Frühere No-LLM-
> Vorgaben gelten für den weiterhin verfügbaren klassischen Modus. Aktueller Stand/Abnahme:
> `.ai/CONTEXT.md`, `IMPLEMENTATION_STATUS.md`, `docs/LUMO_INTEGRATION.md`.
> Frühere Meilensteine sind durch den neuen Einbau nicht automatisch abgeschlossen.

# Aktuelle Fortschreibung (03.11.2026)

Kein Laufzeit-LLM. Gemeinsame Iris-Einrichtung/Sprachchat und neun Settings-Bereiche, Dialoge/
Alltagsadapter/Kalender sowie jetzt eigene Sprachaktionen, Systempanels und optionale Shazam-
Kompatibilität sind implementiert. Die frühere Zurückstellung der Musikerkennung ist durch späteren
Nutzerauftrag aufgehoben. Neuer Ausbauplan: `docs/roadmap/IRIS_EXPANSION.md`, echte Befehle:
`docs/CAPABILITIES.md`, Build-/Gerätestand: `IMPLEMENTATION_STATUS.md`. Bei diesem Plan im docs-
Unterordner gelten diese Pfade ab Repository-Wurzel. M0–M7 nicht insgesamt fertig: reale Pixelabnahme,
Tasks.org/Notizen, belastbare Timer, weitere Sprachen und Release-/Performancearbeit bleiben offen.
Die folgenden Architektur-/Milestone-Vorgaben gelten, soweit nicht durch diese neuere Entscheidung
oder den expliziten Nutzerauftrag ersetzt. Alte LLM-Vision ist keine aktive Implementierungsaufgabe.

## Aktueller Nutzer-Nachtrag: Iris-Einrichtung (02.11.2026)

Der Nutzer möchte ausschließlich für Iris relevante Einstellungen und eine kurze Einrichtung.
Das ersetzt ältere Vorgaben zur Anzeige sämtlicher Marmalade-Seiten: Quellen, Lizenzen und
Testwerkzeuge bleiben erhalten, Tastatur und externer STT-Dienst sind im Iris-Manifest deaktiviert.
Die normale Oberfläche zeigt weder Reader/Diktat noch Systemrollen-/Akku-Ausnahme-Dialoge.
Einrichtung: Start → Mikrofon → originales STT-Modellmanagement → TTS-Modellwahl → Download →
Stimme → Sprachtest (maximal sieben Seiten mit Gesamt-/Restzähler). Wecker/Breezy bei Bedarf.
Einstellungen: Sprache/Design, STT-Modelle/Aufnahmeende, TTS-Stimme/Modelle/Laufzeit, Skills/Rechte,
Persönlichkeit, Wecker, Breezy, Über/Lizenzen. Testwerkzeuge separat in Debug; keine leeren AI-Menüs.
Originalmodell-Downloads und Stimmenvorschau werden wiederverwendet. Keine Google-Dienste nötig.

> **Verbindlicher Nutzer-Nachtrag 02.11.2026:** Die gemeinsame Oberfläche/Einrichtung und Basisbefehle
> haben jetzt Vorrang vor der alten Reihenfolge M0–M7. **Kein LLM. Wetter nur über Breezy Weathers
> Gadgetbridge-Weitergabe**, kein eigener Wetterdienst oder Geocoder. Die folgende ursprüngliche
> Open-Meteo/OWM-Planung ist dadurch überholt. Siehe `docs/BREEZY_WEATHER.md`, `PLAN.md` (oberster
> Abschnitt), `reports/UNIFIED_UI_VERIFICATION.md`. Stunden-/Tageszeitdaten sind inzwischen implementiert und JVM-geprüft; Kalender und Geräteabnahmen
> bleiben offen; nicht alle Meilensteine als abgeschlossen melden. Aktiver Branch `codex/unified-voice-ui`.

# Iris „Alexa 2.0" – Plan (Stand 02.11.2026)

Dieser Plan beschreibt das **aktuelle Ziel** des Nutzers. Er ersetzt in `PLAN.md` die Phase 1. Die KI (Sprachmodell) ist ausdrücklich **nicht** Teil davon.
Prompt zum Umsetzen durch eine andere KI: [IMPLEMENTATION_PROMPT.md](IMPLEMENTATION_PROMPT.md).

## 1. Ziel in einem Satz

**Iris** ist ein sprachgesteuerter Assistent wie Alexa: Man drückt den Mikrofon-Knopf (oder sagt später ein Aktivierungswort), spricht frei auf **Deutsch oder Englisch**
(später weitere Sprachen), Iris **versteht** die Absicht samt Ort, Datum und Uhrzeit, führt die Funktion aus (Wetter, Wecker, Timer, Kalender, Medien, Taschenlampe, Apps …)
und antwortet gesprochen und im Chatverlauf. Alles **ohne Sprachmodell**, sofort, offline wo möglich, ohne Hintergrunddienst.

## 2. Was der Nutzer ausdrücklich will

1. **Alexa 2.0 zuerst, KI später.** Kein LLM in dieser Runde. Der ausgebaute KI-Code liegt unverändert in `dicio/app/src/ai-disabled/`.
2. **Alle Dicio-Funktionen zum Laufen bringen**, und was nicht für Deutsch gemacht ist, **nach Deutsch portieren**. **Deutsch und Englisch zuerst und erstklassig**,
   danach Französisch und weitere. (Dicio hat schon viele Sprachordner: `cs de el en es fr it nl pl ru sl sv tr uk`; Lücken sind zu erfassen.)
3. **Verstehen verbessern** („Matching-Modell"): Freie Formulierungen müssen die richtige Funktion mit den richtigen Werten treffen, zum Beispiel
   „Was sagt das Wetter heute?", „Wetter morgen in Köln", „Wie wird das Wetter morgen in Hamburg?", „Wetter Berlin". Das heutige Fehlverhalten („Stadt *morgen in Köln* nicht gefunden") muss weg.
   Auch die **Antworten** müssen besser zur Frage passen (Datum, Zeitraum, Ort nennen).
4. **Bessere Tool-/Funktionsaufrufe ohne LLM:** Kalender- und Uhrfunktionen (Wecker, Timer, Termine) für **Deutsch und Englisch** verbessern.
5. **STT und TTS von Marmalade** bleiben der Ein- und Ausgang (Spracherkennung, Diktat-Tastatur, Stimmen). Dicio ist nur noch das **Backend** (Funktionen/Skills).
6. **Neue Oberfläche auf Basis der Marmalade-Apps** (Theme und UI-Bausteine), **nicht** Dicios Oberfläche (ist dem Nutzer nicht „clean"). Eine App, ein Look,
   **keine „App in der App"**: Einstellungen und Navigation müssen zusammenpassen, nicht wie zwei ineinandergesteckte Apps wirken. Heute öffnet Iris die Marmalade-Bildschirme als eigene Activities.
7. **Hauptansicht:** Mikrofon-Knopf mit **Chatverlauf** (was ich gesagt habe, was Iris geantwortet hat), Live-Transkription während des Sprechens.
8. Nebenbei bleibt: einstellbare **Persönlichkeit** (Vorlagen-Dateien, schon gebaut), Stimme „Thomas" (älterer seriöser Mann, Standardstil „Sekretär (Jarvis)").
9. Später (nicht jetzt): **Pop-up über allen Apps** (`POPUP_DESIGN.md`) und eine **KI** (Optionen in `PLAN.md`).

## 3. Ausgangslage (belegt)

- Ein APK mit Dicio + Marmalade STT + Marmalade TTS baut und startet auf dem Pixel 9 (Log des Nutzers vom 31.10.2026). Marmalade TTS spricht; STT-Einrichtung stürzte ab (Compose-Konflikt, im Quellcode behoben, ungeprüft).
- **Ursache des Städte-Fehlers:** `dicio/app/src/main/sentences/de/weather.yml` enthält `wetter .where.` – das Muster fängt **alles** nach „Wetter" als Ort, auch „morgen in Köln".
  Die Muster kennen weder Datum noch Zeitraum. `WeatherSkill` ruft nur `/data/2.5/weather` (aktuell) auf; ohne Ort fällt es auf IP-Ortung über ipinfo.io zurück.
- Dicios Erkennung ist ein Satzmuster-Matcher (`StandardRecognizerSkill`, Muster in `sentences/<sprache>/*.yml`, kompiliert zu `Sentences.*`). Er kennt Erfassungstypen `string` und `duration`, kein Datum/Ort.
- Dicios UI: `ui/home` (`HomeScreen`, `SttButton`, `InteractionComponents`), `ui/nav` (Drawer, AppBar). Marmalade-UI: Theme/Bausteine in `marmalade-ui` (Pfad
  `marmalade-stt/third_party/marmalade-ui-android/marmalade-ui/…/ui/{theme,components}`), Bildschirme in `app.marmalade.stt.ui.*` (`AppRoot`, `screen/*`, `onboarding/*`) und `app.marmalade.tts.ui.*`.
- Die Persönlichkeits-Schicht (`iris/agent/PersonaPack.kt`, `iris/classic/OutputMapper.kt`) und die Wecker-Befehle (`iris/classic/ClassicIntents.kt`, `AlarmActions.kt`) existieren und sind getestet.

## 4. Zielarchitektur

```
 Mikrofon ─▶ Marmalade STT (de/en, Live-Teilergebnisse) ─▶  IntentRouter  ─▶ Skill/Service ─▶ Ergebnis (strukturiert)
                                                              │ 1. Iris-Regeln: Intent + Slots (Ort, Datum, Zeit, Dauer, Name)
                                                              │ 2. Dicio-Satzmuster (Fallback, bestehende Skills)
                                                              │ 3. "nicht verstanden" + Vorschläge
                                                              ▼
   Chatverlauf-UI (Marmalade-Theme) ◀─ Ergebnis + Persönlichkeit (Vorlagen/Platzhalter) ─▶ Marmalade TTS (Sprache folgt der App-Sprache)
```

### 4.1 Verstehen (ohne LLM)

Ziel: deterministisch, schnell (< 50 ms), testbar, mehrsprachig.

- **Neue Schicht `IntentRouter`** (Paket `iris/nlu/`): normalisiert den STT-Text (Kleinschreibung, Umlaute, Satzzeichen, Zahlwörter → Ziffern), erkennt **Absicht** und **Slots**, und ruft die passende Funktion **mit typisierten Werten** auf – ohne den Umweg über erneutes Satzmatchen.
- **Slot-Extraktoren** (rein Kotlin, je Sprache, mit Tests): `Date` (heute, morgen, übermorgen, Wochentage, „am Samstag", „in drei Tagen", „heute Abend", „nächste Woche" / today, tomorrow, weekdays, "in three days", "tonight", "next week"),
  `Time` („17 Uhr", „halb acht", „viertel nach drei", „in zehn Minuten" / "5 pm", "half past seven", "in ten minutes"), `Place` („in Köln", „für Hamburg", „in New York", Städte mit Leerzeichen und Artikeln), `Duration`, `Name` (Timer-Name), `Query` (Suche).
  Der Ort wird **erst nach Entfernen von Datums-/Zeitwörtern** bestimmt – das behebt „morgen in Köln".
- **Ortsauflösung (aktualisiert):** Abgleich gegen tatsächlich empfangene Breezy-Orte. Standardort oder eindeutiger gespeicherter Ort, sonst Rückfrage; unaufgelöstes „hier“ verwendet keinen Standardort. Kein eigener Geocoder, kein GPS-/IP-Fallback. Ortsaliase bleiben ein Ausbaupunkt.
- **Dicio als Fallback:** Alles, was die Iris-Regeln nicht treffen, geht an Dicios `SkillRanker` (bestehende Skills bleiben nutzbar). Bei Unklarheit: kurze Rückfrage („Für welche Stadt?") statt Fehlermeldung.
- **Tonfall/Persönlichkeit** bleibt Sache der Vorlagen (`PersonaPack`); der Router liefert **Situation + echte Werte**, nie Fließtext.
- **Golden-Tests:** Korpus-Dateien `dicio/app/src/test/resources/nlu/de.tsv` und `en.tsv` (Äußerung → Intent + Slots), mindestens 150 Zeilen je Sprache, darunter alle Beispiele des Nutzers. Neue Regel = neue Zeilen. STT-typische Fehler (fehlende Satzzeichen, „wie wird das wetter morgen in köln") mit aufnehmen.

### 4.2 Funktionen (Skills/Dienste), DE + EN erstklassig

| Funktion | Beispiele (DE / EN) | Umsetzung |
|---|---|---|
| **Wetter** | „Was sagt das Wetter heute?", „Wetter morgen in Köln", „Wie wird das Wetter am Samstag in Berlin?", „Regnet es in den nächsten Stunden?", „Brauche ich einen Schirm/eine Jacke?" / "weather tomorrow in London", "will it rain this afternoon", "do I need an umbrella" | Forecast-Dienst mit Zeitraum (jetzt, heute, morgen, Wochentag, nächste Stunden). **Breezy Weather** liefert Tages- und Stundenwerte über seine Gadgetbridge-Weitergabe; Iris ruft keinen eigenen Wetterdienst ab. „Jacke/Schirm" als **feste Regel** aus den Daten (Regenwahrscheinlichkeit, Temperatur), nicht per KI. Antwort nennt Ort **und** Zeitraum. Einheiten aus Einstellungen. |
| **Uhrzeit/Datum** | „Wie spät ist es?", „Welcher Tag ist heute?" / "what time is it", "what's the date" | Dicio `current_time` + Datum, lokalisiert. |
| **Wecker** | „Stell einen Wecker auf halb sieben", „Wecker für morgen um sieben", „Wann klingelt mein Wecker?", „Wann muss ich morgen aufstehen?" / "set an alarm for 6:30", "when is my next alarm", "when do I have to get up tomorrow" | Datierte einmalige Alarme über `AlarmManager.setAlarmClock`, datumslose Wecker über Uhr-App-Intent; `getNextAlarmClock()`; Bestätigung nur, wenn Android sie liefert (ehrlich). Löschen über `ACTION_DISMISS_ALARM` nur wo möglich, sonst Uhr-App öffnen. „Morgen früh" ohne Uhrzeit → Rückfrage. |
| **Timer** | „Timer für zehn Minuten", „Stoppe den Timer", „Wie lange läuft der Timer noch?" / "set a timer for ten minutes" | Dicio `timer`; Dauer-Parser mit Zahlwörtern; „Timer für 17 Uhr" = Wecker (schon umgesetzt). |
| **Kalender** | „Habe ich morgen Zeit?", „Was steht heute an?", „Trag Zahnarzt morgen um 15 Uhr ein" / "do I have anything tomorrow", "add dentist tomorrow at 3 pm" | `CalendarContract` lesen (Berechtigung erst bei Bedarf), „Zeit?" = freie Fenster/Terminliste für den Tag; Anlegen mit Rückfrage/Bestätigung, bevorzugt direkt speichern, sonst Kalender-Editor. Code-Vorlage: `dicio/app/src/ai-disabled/.../tools/AndroidTools.kt`. |
| **Medien, Taschenlampe, App öffnen, Rechner, Suche, Navigation, Lyrics, Benachrichtigungen, Telefon, Übersetzung, Witz** | wie Dicio | Dicio-Skills prüfen, Muster für DE/EN erweitern (mehr Formulierungen), Ergebnis über `OutputMapper`/Persönlichkeit sprechen. Telefon nur mit Bestätigung. |
| **Notizen, Tasks.org** | „Schreib auf: Milch kaufen", „Aufgabe: Steuer machen" | Code-Vorlage in `ai-disabled` (`NotesStore`, `ACTION_SEND` an `org.tasks`), als Befehle verdrahten. |

### 4.3 Sprachen

1. **Pflicht jetzt:** Deutsch, Englisch – vollständige Slot-Extraktoren, Satzmuster, Golden-Tests, Persönlichkeits-Vorlagen, App-Texte, TTS-/STT-Sprache.
2. **Lückenliste:** Skript/Test, das aus `sentences/<sprache>/` und `skill_definitions.yml` eine Matrix „Skill × Sprache" erzeugt (`docs/LANGUAGE_MATRIX.md`). Fehlende deutsche/englische Muster zuerst schließen
   (heute fehlten de: flashlight, notify, joke – ergänzt, ungetestet).
3. **Danach:** Französisch (Dicio hat 12 Dateien), dann Spanisch, Italienisch, weitere. Gleiche Router-Schnittstelle, pro Sprache nur Extraktoren + Muster + Korpus.
4. **STT/TTS-Sprache folgt der App-Sprache.** `MarmaladeInput` verwendet inzwischen `LocaleManager`. TTS fordert die App-Sprache an und berücksichtigt die ausgewählte Marmalade-Stimme, wenn sie diese Sprache unterstützt. Stimmenwahl und tatsächliche Geräteprüfung bleiben erforderlich.

### 4.4 Oberfläche (Marmalade-Design, eine App)

- **Eine Activity** (`IrisActivity`), **ein** `NavHost`, **ein** Theme: das Marmalade-Theme (`marmalade-ui`: `Theme/Color/Type/Shape/Depth/Motion`, Bausteine `Surfaces`, `Navigation`).
  Dicios `ui/home` und `ui/nav` (Drawer/AppBar) werden **nicht** mehr angezeigt; Dicios Compose-Ausgaben einzelner Skills (z. B. Wetterkarte) werden neu im Marmalade-Stil gezeichnet oder gekapselt.
- **Hauptansicht „Sprechen":** Chatverlauf (Sprechblasen: *Du* = erkannter Text, *Iris* = Antwort; Skill-Karte unter der Antwort, z. B. Wetter, Terminliste, Timer-Anzeige),
  unten großer Mikrofon-Knopf mit Zuständen (bereit, hört zu mit Live-Transkript, denkt, spricht, Fehler), optional Textfeld zum Tippen, Knopf „Stopp" unterbricht Sprachausgabe.
  Leerer Zustand: 3–4 Beispielsätze („Wie wird das Wetter morgen?"). Fehlertexte ehrlich und freundlich.
- **Einstellungen (zusammengeführt), im Marmalade-Stil, ein Menü:**
  1. *Sprache der App und des Assistenten* (de/en/…)
  2. *Spracherkennung* → die **vorhandenen Marmalade-STT-Bildschirme als Unterseiten** (Modelle, Engines, Ende-der-Sprache, Wörterbuch, Bereinigung, Test/Benchmark), **in dieselbe Navigation eingebettet**, nicht als fremde Activity
  3. *Stimme* → die **Marmalade-TTS-Bildschirme als Unterseiten** (Stimmen, Engines, Geschwindigkeit, Aussprache/Effekte)
  4. *Fähigkeiten* → je Skill an/aus und eigene Einstellungen (Wetter: Standardort/Einheiten; Wecker; Kalender: welche Kalender; Benachrichtigungen)
  5. *Persönlichkeit* → Stile und Import (schon gebaut, ins neue Design übernehmen)
  6. *Eingabe* → Diktat-Tastatur aktivieren, Systemrollen (Assistent, Spracheingabe) mit direkten Links in die Android-Einstellungen
  7. *Über / Lizenzen / Datenschutz*
- **Onboarding (einmalig, im Marmalade-Stil):** Mikrofon → STT-Modell wählen/laden → Stimme wählen/laden → Beispiel sprechen. Berechtigungen nur bei Bedarf.
- Technischer Weg: Marmalades Bildschirme sind Compose (`app.marmalade.stt.ui.AppRoot`, `…ui.screen.*`, `…ui.onboarding.*`; TTS entsprechend). Sie als `composable(route)`-Ziele einer gemeinsamen Navigation einhängen
  (ViewModels über Hilt), die jeweiligen `AppRoot`-Wrapper/Scaffolds entfernen, damit nicht zwei Kopfzeilen entstehen. Wo ein Marmalade-Bildschirm eine eigene Activity/Intent erwartet, einen schmalen Adapter bauen.
  **Original-Funktionen und -Texte der Marmalade-Einrichtung dürfen nicht verloren gehen.**

### 4.5 Qualität

- **Latenz-Budget** (Ende des Sprechens → gesprochene Antwort): lokale Skills ≤ 1,5 s, mit Netz (Wetter) ≤ 3 s typisch. Messpunkte im Code protokollieren (`Log` mit Zeitstempeln: STT-Final, Intent, Skill fertig, TTS-Start) und im Chatverlauf-Debug anzeigen (Entwickleroption).
- **Ehrlichkeit:** Keine Erfolgsmeldung ohne Bestätigung (Wecker). Fehler und fehlende Berechtigungen klar nennen. Keine erfundenen Werte; alle Zahlen kommen aus Ergebnissen.
- **Kein Hintergrunddienst, kein Dauerverbrauch.** Die App läuft nur, wenn sie offen ist.
- **Tests:** Golden-NLU-Tests (JVM), Skill-Tests mit festem Datum und Fake-Netz, Persönlichkeits-Tests, Compose-UI-Tests (Robolectric oder Instrumented) für Chatverlauf und Navigation, manueller Gerätetest nach `TESTANLEITUNG.md`.

## 5. Meilensteine und Abnahmekriterien

| # | Meilenstein | Abnahme |
|---|---|---|
| **M0** | Baseline bestätigen | Build grün, 35 Tests grün; Nutzer meldet: STT-Einrichtung stürzt nicht mehr ab (Gerät). |
| **M1** | **Verstehen v1:** `IntentRouter`, Slot-Extraktoren DE/EN, Golden-Korpus, Wetter-Muster-Fix | Alle Beispiele aus Abschnitt 2 Punkt 3 liefern Intent + Ort + Datum richtig; ≥ 150 Korpuszeilen je Sprache grün; „Wetter morgen in Köln" nennt Köln und morgen. |
| **M2** | **Wetter v2** | Breezy-Import für jetzt/Tag/Stunde/Tageszeit/nächste Stunden, Abgleich gespeicherter Orte, Regel „Jacke/Schirm", Ort/Zeitraum in Antworten, ehrliche Datenlücken. Fixture-/Uhr-Tests und echter Breezy-Geräteroundtrip; eigener Geocoder entfällt auf Nutzerwunsch. |
| **M3** | **Wecker/Timer/Kalender v2** DE+EN | „Wann muss ich morgen aufstehen?", „Habe ich morgen Zeit?", Termin anlegen mit Bestätigung, Timer-Befehle; Berechtigungen erst bei Bedarf; Tests. |
| **M4** | **Neue Oberfläche** | Eine Activity, Marmalade-Theme, Chatverlauf + Mikrofon + Live-Transkript; Dicios Home/Drawer nicht mehr sichtbar; alle bisherigen Skill-Ausgaben angezeigt. |
| **M5** | **Einstellungen und Onboarding zusammengeführt** | Ein Menü, Marmalade-STT/TTS-Bildschirme als Unterseiten der gemeinsamen Navigation, keine zweite Activity/Kopfzeile; Onboarding-Ablauf; Persönlichkeit im neuen Design. |
| **M6** | **Sprachen** | STT/TTS-Sprache folgt App-Sprache; `LANGUAGE_MATRIX.md`; Lücken DE/EN geschlossen; Französisch begonnen (Router + Korpus). |
| **M7** | **Politur** | Release-Build (R8), kleinere APK, Latenzmessung auf dem Pixel (Zahlen ins Repo), Dokumentation, Gerätetest-Bericht. |

Reihenfolge: M0 → M1 → M2 → M3 (Funktionen, UI-unabhängig, testbar am PC) → M4 → M5 → M6 → M7. Der Nutzer testet nach M2 und nach M5 auf dem Pixel.

## 6. Risiken und Entscheidungen

- **Breezy-Vertrag:** optionale externe Datenquelle, kein Iris-Wetterdienst. Gepinnte Protokollquellen, Datenlimits und Zeitstempel-/Zeitzonen-Grenzen stehen in `docs/BREEZY_WEATHER.md`. Echten Geräte-Roundtrip prüfen.
- **UI-Einbettung der Marmalade-Bildschirme** kann an Activity-/Intent-Annahmen scheitern. Notfalls zuerst Links, dann schrittweise einbetten; dabei Design und Menüstruktur vereinheitlichen.
- **Zwei Hilt-Graphen/Preferences:** Dicio und Marmalade haben eigene Initialisierer und Datastores (STT nutzt `@Named("iris-stt-settings")`). Beim Einbetten nicht vermischen.
- **ONNX Runtime:** STT 1.28.0 und TTS (früher 1.26.0) laufen gemeinsam auf 1.28.0; Verträglichkeit auf dem Gerät beobachten.
- **Dicio-Satzcompiler** erzeugt `Sentences.*`; neue Captures (Datum/Ort) gibt es dort nicht. Deshalb die eigene Router-Schicht, die Dicio nur als Fallback nutzt.
- **GPL-3.0** (Dicio, espeak-ng): Gesamtwerk bleibt GPL; Quellcode öffentlich halten.

## 7. Nicht Teil dieser Runde

Sprachmodell/KI, Pop-up über allen Apps, Aktivierungswort, Hintergrunddienste, Cloud-Anbindungen. (Pläne dazu: `PLAN.md`, `docs/POPUP_DESIGN.md`.)
