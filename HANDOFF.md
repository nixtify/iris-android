## Aktuelle Übergabe: `codex/unified-voice-ui` (02.11.2026)

Dieser Abschnitt ersetzt widersprechende ältere Angaben weiter unten. Ausgangsbasis: `codex/alexa2-m0-m1`
(d693d98d), davor `claude/iris-llm-first`. Der neueste Nutzerauftrag priorisiert die gemeinsame UI und
Breezy Weather; kein LLM und keine neue Wetterdienst-Integration.

- `MainActivity`: einziges sichtbares Hauptfenster, Marmalade-Theme. Alte STT/TTS-/Iris-Settings-Activities
  sind nur Weiterleitungsadapter für bestehende Android-Einstiege; IME/Sprachsheet/Reader-Dienste bleiben.
- `iris/ui/IrisRoot.kt`: gemeinsamer NavHost, Home-Sprachchat, Einstellungen, zusammenhängender
  STT→TTS→Wecker→Wetter→Test-Ablauf. `SetupProgress` zählt die tatsächlichen Originalschritte.
- Je `marmalade-{stt,tts}/…/ui/IrisDestinations.kt`: sämtliche Original-Compose-Ziele ohne deren separate
  AppRoots. Routen `stt/…`, `tts/…`; Originalquellen im Repo bleiben erhalten.
- `iris/weather/`: begrenzter Gadgetbridge-JSON/Gzip-Parser, freiwillig aktivierter Broadcast-Empfang,
  lokale Ablage und situationsbasierte Antworten. Kein HTTP, keine Standortabfrage. Siehe `docs/BREEZY_WEATHER.md`.
- `iris/alarm/`: einmalige datierte Alarme über `setAlarmClock`, Aufwecken per Notification/Full-Screen-
  Intent und Klingelseite derselben MainActivity. DST-Lücken/Mehrdeutigkeiten werden abgelehnt.
  Kein Alarm-Dauerdienst. Neustartwiederherstellung nach Entsperren; unbedingt Gerätetest nach Anleitung.
- `SpokenOutput`: Chat zeigt exakt die gesprochene Persönlichkeitsantwort; grafische Dicio-Skill-Ausgaben
  bleiben darunter bedienbar, Backend-Konversationen erhalten das originale Ergebnisobjekt.
- Erscheinungsbild: STT und TTS lesen dieselben Appearance-Schlüssel im TTS-Preferences-Store.
  Frühere getrennte STT-Farbwahl wird nicht migriert; der bestehende TTS-Wert ist maßgeblich.
- Dicio-WakeService/Boot-Autostart und TTS-Keepalive sind deaktiviert; keine STT-Vorladung beim Appstart.
  Mikrofonressourcen und eigener TTS-Client werden beim Verlassen des Hauptfensters freigegeben.
  Externe explizite TTS-/Diktat-Sitzungen behalten ihre Originallebensdauer.

Prüfergebnisse, APK-Prüfsumme und offene Punkte: `reports/UNIFIED_UI_VERIFICATION.md`.
Nicht als vollständigen Abschluss M0–M7 ausgeben. Kalender/Notizen/Tasks.org, stündliches Wetter,
Pop-up über allen Apps, Instrumentierung und Pixel-Latenz bleiben Folgearbeit.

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

Aktuelle automatische Prüfung: **437 Tests / 0 Fehler**, APK-Build grün, AndroidTest-Kotlin kompiliert; Signatur und 16-KB-ZIP-Ausrichtung erfolgreich. Kein Gerät angeschlossen. APK-SHA-256 `45a76286eefbf999ec5dd4f8d2ac8b7371296cf563f8fbcfceff741ffead4ef2`.

Bereitstellung: https://github.com/madebycli/Iris/pull/2. Release-Asset-Upload scheitert mit HTTP401 am uploads.github.com-Endpunkt; leere Draft-Release entfernt. APK lokal `/workspace/iris-unified-voice-ui-debug.apk`. Kein APK im Commit.

## Natürliche Formulierungen / Ortsreferenzen

Erweiterung auf `codex/unified-voice-ui`: `PlaceExtractor.resolve` liefert Ort plus explizite
Rückfragepflicht. Satzteilgrenzen trennen Ortsname vom folgenden Fragesatz; expliziter Wetterort
übersteuert „Ich bin in …“. `Clarification.PLACE_UNCLEAR` wird in IntentBridge **vor** dem
Wetteradapter als Ortsrückfrage behandelt, damit ein Standardort keine unaufgelöste „hier“-Referenz
verdeckt. Follow-up erhält Datum/Advice. Kein global gemerkter Aufenthaltsort.
`TimeExtractor` fragt bei unterschiedlichen Zeitkandidaten/Alternativen zurück; Zahlwort-Tippfehler
werden nicht fuzzy auf ausführbare Uhrzeiten abgebildet. Golden-Korpus DE196/EN192 plus
`NluCompositionTest`; Prüfergebnisse in `reports/NATURAL_PHRASES_VERIFICATION.md`.
Spätere Fuzzy-/Grammatik-/Kontextarbeit in `docs/NLU_EVOLUTION.md`.
