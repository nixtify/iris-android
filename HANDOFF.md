# Übergabe (Stand 31.10.2026, Branch `claude/iris-llm-first`)

> **Nächste Arbeit: `docs/ALEXA2_PLAN.md` (Meilensteine M0–M7). Prompt für eine umsetzende KI: `docs/IMPLEMENTATION_PROMPT.md`.**

## Aktueller Stand in einem Absatz

Phase 1 („gute Alexa" ohne KI) ist gebaut und getestet (35 Unit-Tests). **Lies `PLAN.md` als Erstes**: Vision, Entscheidungen, Phasen, Werkzeugliste, Regeln.
Der KI-Teil (Agent, Werkzeug-Aufrufe, Gemma/Qwen/Cloud, Modelldownload) wurde bewusst **ausgebaut** und liegt unverändert in
`dicio/app/src/ai-disabled/` (nicht Teil der APK, Wiedereinbau in der dortigen README). Gründe: 40 s Kaltstart des lokalen Modells auf dem Pixel,
Nutzer will keinen Dauerverbrauch.

## Wo was liegt (`dicio/app/src/main/kotlin/org/stypox/dicio/iris/`)

- `classic/ClassicIntents.kt` – deterministische Wecker-Befehle; `classic/AlarmActions.kt` – Uhr-App-Intent + Bestätigung über `getNextAlarmClock`.
- `classic/OutputMapper.kt` – übersetzt ein Dicio-Ergebnis in eine **Situation** + **echte Werte** für die Persönlichkeit.
- `agent/PersonaPack.kt` – Format `iris-persona-2`: Situationen, Pflicht-/erlaubte Platzhalter, Wortbausteine, Parser mit deutschen Fehlermeldungen, `render()`.
- `agent/PersonaPrompt.kt` – Vorlage, die der Nutzer in eine beliebige KI kopiert (identisch zu `docs/PERSONALITY_WORKFLOW.md`).
- `classic/PersonaPhrases.kt` – eingebaute Stile (Bestätigungen); `agent/Persona.kt` – Stilliste, Standard „Sekretär (Jarvis)".
- `core/IrisPrefs.kt`, `core/PersonaStore.kt` – Einstellungen, importierte Pakete (JSON in `filesDir/iris-personas`).
- `ui/IrisSettingsActivity.kt` – Einstieg zu den Marmalade-Oberflächen, Persönlichkeit wählen/importieren/löschen.
- `MarmaladeInput.kt` – STT-Adapter (Marmalade → Dicio-Eingabe); Mikrofon-Tippen unterbricht die Sprachausgabe.
- Eingriffe in Dicio (mit „Iris" kommentiert): `eval/SkillEvaluator.kt` (Wecker-Befehle, Persönlichkeit beim Sprechen), `eval/SkillHandler.kt`
  (`skillsById`), `settings/MainSettingsScreen.kt` (Eintrag), `MainActivity.kt` (Erststart-Einrichtung), `*Output.kt` (Felder öffentlich), Manifest
  (Dicios eigener `RecognitionService` entfernt, Label „Iris"), `build.gradle.kts`, `sentences/de/{flashlight,notify,joke}.yml`.

## Build

Siehe `README.md`/`IMPLEMENTATION_STATUS.md` (Umgebungsfallen). `cd dicio && ./gradlew :app:testDebugUnitTest :app:assembleDebug --no-daemon`;
Erstbuild ~8 Minuten, danach ~1 Minute. Ausgabe: `dicio/app/build/outputs/apk/debug/app-debug.apk`.

## Nächste Schritte

Siehe `PLAN.md`: (1) Gerätetest und Fehlerbehebung, (2) Pop-up über allen Apps (`docs/POPUP_DESIGN.md`), (3) mehr deutsche Satzmuster und Wetter-Vorhersage,
(4) Kalender/Notizen/Tasks.org als Befehle, (5) KI als optionaler Zusatz (Optionen in `PLAN.md`).

## Geschichte (Kurzfassung)

Der Vorgänger-Stand baute nie. Diese Sitzung: Build repariert (espeak-ng-Dateien, JDK 17, Maven-429, Compose-BOM), eine vollständige KI-Schicht gebaut und gemessen
(`docs/LLM_TEST_REPORT.md`), auf dem Pixel gestartet (Log des Nutzers), dann auf Wunsch die KI ausgebaut und die Persönlichkeit als importierbares Vorlagen-Format gebaut.

## Update 02.11.2026: M0

Automatischer Ausgangsstand bestätigt: Build erfolgreich, 35 Tests / 0 Fehler. Details und Umgebungsparameter: `reports/M0_BASELINE.md`. Sprachmatrix durch `tools/dev/generate-language-matrix.py` erzeugt und mit `--check` geprüft. M0 bleibt hinsichtlich der STT-Einrichtung auf dem Pixel offen; keine Geräteprüfung in dieser Sitzung. M1 wird unabhängig davon entwickelt.

## Update 02.11.2026: M1 Verstehen v1

IntentRouter und sechs reine DE/EN-Parser unter `iris/nlu/`. IntentBridge bindet Wetter/Zeit/Timer typisiert an Dicio an; Kalender und datierte Wecker bleiben M3. Rückfragen und Follow-ups sowie DE/EN-Standardvorlagen in PersonaPack ergänzt. Kein LLM. Wetter-Zeitwörter werden vor der Ortserkennung entfernt; Vorhersagen werden bis M2 ausdrücklich als nicht verfügbar gemeldet, statt aktuelle Daten vorzutäuschen.

Geprüft: 402 Unit-Tests / 0 Fehler, Build erfolgreich (2m27s), darunter 178 deutsche und 177 englische Golden-Zeilen. Siehe `reports/M1_VERIFICATION.md` und JUnit-XML. Keine Gerätetests, keine Zielgerät-Latenzmessung. M0-Geräteabnahme weiterhin offen. M2-Wetterdienstwahl beim Nutzer angefragt (Open-Meteo: Konditionen gelesen, API-Logs bis 90 Tage); noch kein neuer Dienst eingebaut.

Für die Weiterarbeit: `IntentRouter` → `IntentBridge` → vorhandener SkillEvaluator-Ergebnispfad. Der frühere classicIntent-Aufruf ist aus dem aktiven Pfad entfernt; ClassicIntents bleibt als historische, getestete Vorlage erhalten. Neue Antwortsituationen stehen zentral in PersonaPack/PersonaDefaults und im Persönlichkeits-Workflow.

M2-Vorprüfung: `docs/WEATHER_SERVICE_REVIEW.md` fasst die am 02.11.2026 gelesenen Open-Meteo-Bedingungen zusammen. Die Wetterdienstentscheidung ist beim Nutzer angefragt. Noch kein neuer Netzaufruf und kein neuer Wetterdienst eingebaut.

Letzter geprüfter M1-Stand: **407 Unit-Tests / 0 Fehler**, APK-Build erfolgreich in 2m04s. Zusätzlich abgesichert: übergroße/ungültige Zeiträume und explizite Wetter-Uhrzeiten. Aktuelle JUnit-Berichte/Prüfsumme in reports/M1_VERIFICATION.md. M0-Pixel-Abnahme und M2-Wetterdienstwahl weiterhin offen.
