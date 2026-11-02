## Verbindliche Aktualisierung vom 02.11.2026: gemeinsame Oberfläche

Der jüngste Nutzerauftrag priorisiert die UI-/Einrichtungsintegration und die Basisbefehle vor der
übrigen M0–M7-Reihenfolge. Kein LLM. M2 verwendet auf ausdrücklichen Wunsch **Breezy Weather über
das Gadgetbridge-Broadcast-Format** statt Open-Meteo/OWM, eigener Geokodierung oder eigenem Wetterabruf.
Die frühere offene Dienstfrage ist damit erledigt. `docs/WEATHER_SERVICE_REVIEW.md` ist historische Recherche.

1. Sichtbare Dicio-Oberfläche ersetzen; Dicio-Evaluator, Berechtigungen und Skill-Ausgaben erhalten.
2. Originale Marmalade-Seiten in einen gemeinsamen NavHost einbetten, Routen kollisionsfrei machen,
   Einstellungen zentral verlinken und ein gemeinsames Erscheinungsbild verwenden.
3. STT- und TTS-Originaleinrichtung hintereinander mit echten Seitenzahlen anzeigen; Wecker-/Wetterfreigaben
   und abschließenden Sprachtest ergänzen. Alle ursprünglichen Installations-/Diktat-/Stimmenwerkzeuge erhalten.
4. Zeit lokal; datierte einmalige Wecker über AlarmManager mit expliziten Freigaben und ehrlichem Status;
   Wetter aus lokalem Breezy-Snapshot mit Ort/Tag, Einheiten und verifizierten Zeitstempeln.
5. JVM-Tests + APK bauen, tatsächlich ausgeführte Prüfungen dokumentieren, eigene Branch pushen.
   Gerätetest bleibt offen, solange kein Pixel angeschlossen ist. Keine APKs oder Schlüssel committen.

Begründete Ausnahmen zur alten UI: Dicios Vosk-/Wakeword-/Ausgabeauswahl und eigenes Theme werden
ersetzt durch die aktive Marmalade-Pipeline und das gemeinsame Theme. Dauerlauschen und Marmalade-TTS-
Keepalive sind deaktiviert, da ein dauerhaft laufender Dienst dem Auftrag widerspricht. Die zugehörigen
Upstream-Quellen bleiben erhalten. Modelle, Stimmen, Effekte, Reader, Wörterbuch, Snippets, Benchmarks,
Tastatur und System-Spracherkennung bleiben verfügbar. Andere Apps können Iris weiterhin als TTS/STT nutzen.

Nicht als vollständig abgenommen melden: M0-Geräteabnahme, M2 nächste Stunden/Geokodierung (bewusst
kein eigener Dienst), M3 Kalender, M4 Notizen/Tasks.org, M5 UI-Gerätetests und M7 Performance auf dem Pixel.

# Plan und Ziel (Stand 02.11.2026) – Quelle der Wahrheit für jede weitere KI/Entwicklung

> **Aktuelles Ziel (02.11.2026): Alexa 2.0 ohne KI.** Detaillierter Plan mit Architektur, Meilensteinen M0–M7 und Abnahmekriterien: **[docs/ALEXA2_PLAN.md](docs/ALEXA2_PLAN.md)**.
> Prompt zum Umsetzen durch eine andere KI: **[docs/IMPLEMENTATION_PROMPT.md](docs/IMPLEMENTATION_PROMPT.md)**.
> Kurz: Iris wird auf Basis der Marmalade-Apps (Theme/UI-Bausteine) **eine** App mit Mikrofon-Knopf und Chatverlauf; Dicio ist nur noch das Backend (Skills).
> Verstehen wird ohne LLM deutlich besser (eigene Slot-Erkennung für Ort/Datum/Zeit, Wetter-Vorhersage, Wecker/Timer/Kalender), **Deutsch und Englisch zuerst**, dann Französisch u. a.
> Einstellungen und Navigation werden zusammengeführt (Marmalade-STT/TTS-Bildschirme als Unterseiten, nicht als App in der App). KI, Pop-up und Aktivierungswort kommen später.

## Vision (Nutzer)

**Iris**: ein persönlicher, sprachgesteuerter Assistent für Android (Pixel 9, GrapheneOS, Deutsch, ohne Google-Dienste), der
sich wie ein „Jarvis" anfühlt: Er hört zu (Marmalade STT), erledigt Dinge (Dicio-Skills + Android-Aktionen), antwortet gesprochen
(Marmalade TTS) und hat eine **einstellbare Persönlichkeit** (nett, frech, Coach …). Er soll **innerhalb von 2–5 Sekunden**
antworten, **im Leerlauf nichts verbrauchen** (kein Hintergrunddienst, kein Akku) und als **schwebendes Pop-up über jeder App**
erscheinen, wie der Google Assistant. Später soll eine **KI** dazukommen, die freie Gespräche führt.

## Entscheidung vom 31.10.2026

1. **Phase 1 (jetzt): „gute Alexa" ohne KI.** Befehle laufen deterministisch über Dicio (sofort, offline, kein Modell). Die
   Persönlichkeit kommt über importierbare **Satzvorlagen-Dateien** (`docs/PERSONALITY_WORKFLOW.md`), die man sich von einer beliebigen
   KI schreiben lässt. Marmalade STT/TTS bleiben fest eingebaut und mit ihren Original-Oberflächen erhalten.
2. **Phase 2: Pop-up** über allen Apps (siehe `docs/POPUP_DESIGN.md`).
3. **Phase 3: KI als optionaler Zusatz**, erst wenn sie zu den Randbedingungen passt. Der fertige KI-Code ist ausgebaut in
   `dicio/app/src/ai-disabled/` erhalten (nicht Teil der APK). Messungen und Gründe: `docs/LLM_TEST_REPORT.md`.

## Warum die KI draußen ist (gemessen, nicht vermutet)

- Auf dem Pixel 9 lief **Gemma 4 E2B über LiteRT-LM auf der GPU** (Log des Nutzers), aber der **Kaltstart dauerte ~40 s**, weil ein
  2,6-GB-Modell geladen und GPU-Kernel kompiliert werden. Das widerspricht „2–5 s nach langer Pause".
- Ein Hintergrunddienst würde das Modell im Speicher halten, kostet aber dauerhaft RAM/Akku, was der Nutzer ausdrücklich nicht will.
- Die Antwortzeit **bei geladenem Modell auf dem Pixel** wurde nie gemessen (nur x86-CPU: 1,7 s).

### Wege zur KI später (Optionen, noch nicht entschieden)

| Weg | Latenz | Akku im Leerlauf | Datenschutz | Aufwand/Risiko |
|---|---|---|---|---|
| Kleineres lokales Modell (< 1 GB) | evtl. 5–15 s Kaltstart | 0 | lokal | Qualität schwächer; Deutsch wackelig (Qwen2.5-1.5B hatte Fehlbildungen) |
| Eigener Server (OpenAI-kompatibel, z. B. Mini-PC mit GPU) | ~1–2 s | 0 | eigene Hardware | Server-Betrieb; `http` im Heimnetz müsste erlaubt werden; Raspberry Pi vermutlich zu langsam |
| EU-Anbieter ohne Datenspeicherung (Scaleway, IONOS, Regolo …) | ~1–2 s | 0 | Anbietertext prüfen | API-Schlüssel nötig; Anbieter nicht geprüft |
| Proton Lumo (Free-Tier) über WebView der GPL-3.0-App `ProtonLumo/android-lumo` | laut Nutzer 1–1,5 s im Schnellmodus | 0 | E2E-verschlüsselt laut Proton (ungeprüft) | **keine offizielle API**; Webseite fernsteuern ist fragil; nur Text, keine Werkzeug-Aufrufe; Nutzungsbedingungen ungeprüft. Kein Umgehen von Limits (z. B. Cookie-Löschen zum Zurücksetzen) bauen. |
| Lokales Modell mit Dauerdienst | ~2 s | hoch | lokal | vom Nutzer abgelehnt |

Eine KI darf (wie im ausgebauten Code) **nie selbst ausführen**: nur Vorschläge für Werkzeuge aus einer Whitelist, validiert, mit
Wächtern gegen erfundene Erfolge/Zahlen. Siehe `dicio/app/src/ai-disabled/README.md`.

## Phasen und Aufgaben

### Phase 1 – Alexa 2.0 (Plan: docs/ALEXA2_PLAN.md; Stand: Grundgerüst gebaut, Verstehen/UI/Wetter/Kalender stehen aus)
- [x] Gesamtbuild mit Marmalade STT + TTS + Dicio in einer APK
- [x] KI-Code ausgebaut (erhalten), kein Modell, keine KI-Bibliotheken in der APK
- [x] Schnellpfad: Dicio-Skills sofort; Wecker-Befehle (`ClassicIntents`: „Wecker auf 17 Uhr", „Timer für 17 Uhr" = Wecker, „nächster Wecker")
- [x] Persönlichkeit: 5 eingebaute Stile + importierbare Pakete `iris-persona-2` (Vorlagen, Wortbausteine, Platzhalter, Validierung)
- [x] Einstellungen: Marmalade-STT/TTS-Einstieg, Persönlichkeit wählen/importieren/löschen, Vorlage für die KI kopieren
- [ ] **Gerätetest** nach `TESTANLEITUNG.md` (Nutzer), Fehler zurückmelden
- [ ] **M1–M7 aus `docs/ALEXA2_PLAN.md`**: IntentRouter + Slot-Extraktoren (DE/EN), Wetter v2 (Forecast, Geokodierung), Wecker/Timer/Kalender v2, neue Marmalade-UI mit Chatverlauf, zusammengeführte Einstellungen, Sprachen-Matrix, Politur
- [ ] Neue Werkzeuge, siehe Liste unten
- [ ] Release-Build (R8, kleinere APK), Release-Signatur, CI

### Phase 2 – Pop-up (nach Phase 1)
Details: `docs/POPUP_DESIGN.md`. Kompakte, durchscheinende Karte über der aktuellen App mit Live-Transkript, Antwort und Mikrofon;
Start per Assist-Geste/Power-Taste/Kachel; schließt von selbst.

### Phase 3 – KI (optional, später)
Option wählen (Tabelle oben), dann `ai-disabled` zurückholen oder neu anbinden. Erst nach Pixel-Messung der Warm-Antwortzeit entscheiden.

## Werkzeuge (Tools) – Wunschliste des Nutzers und Stand

| Werkzeug | Wunsch | Stand |
|---|---|---|
| Zeit/Datum | ja | ✅ Dicio `current_time` |
| Wetter (Köln usw.) | ja | ✅ aktuell (OpenWeatherMap); ❌ Vorhersage „morgen" |
| Wecker stellen / nächster Wecker | ja | ✅ Uhr-App-Intent; Bestätigung nur über `getNextAlarmClock` |
| Timer (Dauer) | ja | ✅ Dicio `timer` |
| Taschenlampe | ja | ✅ Dicio `flashlight` (deutsche Sätze neu) |
| Medien (Play/Pause/Weiter) | ja | ✅ Dicio `media` |
| App öffnen | ja | ✅ Dicio `open` |
| Rechner | ja | ✅ Dicio `calculator` |
| Benachrichtigungen vorlesen | ja | ✅ Dicio `notify` (Benachrichtigungszugriff nötig; deutsche Sätze neu) |
| Suche / Navigation / Lyrics | ja | ✅ Dicio (online) |
| Telefon/Kontakte | ja | ✅ Dicio `telephone`, ungetestet |
| Übersetzung, Witz | ja | ✅ Dicio, Witz deutsch neu, ungetestet |
| Kalender lesen/anlegen | ja | ⏳ Code im `ai-disabled/…/tools/AndroidTools.kt` (Provider-Zugriff, Berechtigungen); als Befehle neu verdrahten |
| Notizen | ja | ⏳ dito (`NotesStore`, app-intern) |
| Tasks.org-Aufgaben | ja | ⏳ dito (`ACTION_SEND` an `org.tasks`, öffnet den Editor) |
| Diktat in anderen Apps | ja | ✅ Marmalade „voice typing" (IME) eingebaut, ungetestet; ❌ KI-Textkorrektur |
| Freie Gespräche, Rückfragen | ja | ❌ braucht KI (Phase 3) |

Neue Werkzeuge als deterministische Befehle ergänzen: Satzmuster in `dicio/app/src/main/sentences/de/*.yml` +
`skill_definitions.yml`, Skill-Klasse, Ausgabe-Mapping in `iris/classic/OutputMapper.kt`, Situation in `agent/PersonaPack.kt`
(`Situation`) und `docs/PERSONALITY_WORKFLOW.md`, Test in `src/test/.../iris/`.

## Regeln für jede weitere KI / jeden Entwickler

1. Erst `README.md`, `HANDOFF.md`, `IMPLEMENTATION_STATUS.md`, dann dieses `PLAN.md` lesen. `.ai/CONTEXT.md` ist der Projektkontext.
2. **Ehrlichkeit**: nie Erfolg melden, den die App nicht bestätigen kann (Wecker!), nie Messwerte erfinden, Gerätetests nur als bestanden
   melden, wenn sie wirklich liefen. Kein UI, das etwas vortäuscht.
3. Marmalade STT/TTS bleiben als Original-Oberflächen eingebaut; Einrichtung/Modelle/Stimmen verwaltet der Nutzer dort.
4. Kein Hintergrunddienst und kein Dauer-Speicherverbrauch ohne ausdrückliche Zustimmung des Nutzers.
5. Persönlichkeiten enthalten nur Text und dürfen keine Fakten erfinden oder weglassen (Platzhalter-Regeln werden beim Import geprüft).
6. Keine Zugangsdaten/Schlüssel committen. APKs gehören nicht ins Repo (> 100 MB), Prüfsumme in `artifacts/README.md`.
7. Build-Anleitung und Fallstricke: `HANDOFF.md`. Nach jeder Änderung `./gradlew :app:testDebugUnitTest :app:assembleDebug`.

## Natürliche Formulierungen / Fuzzy-Ausbau

Nutzer-Nachtrag: Wörter/Satzteile frei umstellen und explizite Ortsbezüge erkennen („Ich bin gerade
in Köln … Wetter morgen hier“). In der ersten Erweiterung stehen Satzteilgrenzen, Referenzauflösung
im selben Satz und gezielte Rückfragen vor unscharfer Aktionsauswahl. Bekannte Zeitgrammatiken bleiben
maßgeblich; widersprüchliche Uhrzeiten werden nicht geraten. Späterer Fuzzy-/Kontext-Ausbau und Grenzen
in `docs/NLU_EVOLUTION.md`; neue Golden-Beispiele dokumentieren die tatsächlich unterstützten Varianten.
