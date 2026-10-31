# Übergabe (Stand 31.10.2026, Branch `claude/iris-llm-first`)

Dieses Dokument ersetzt die frühere Übergabe. Lies zuerst `IMPLEMENTATION_STATUS.md` (was geht/fehlt),
`docs/LLM_TEST_REPORT.md` (Modellwahl mit Messwerten) und `TESTANLEITUNG.md`.

## Nutzerziel (unverändert)

Ein Android-Sprachassistent wie „Jarvis": Sprache → Text (Marmalade STT) → **KI entscheidet** und nutzt Werkzeuge
(Dicio-Skills, Android-Aktionen) → Antwort gesprochen (Marmalade TTS), responsiv, mit einstellbarer Persönlichkeit
(nett / frech / Coach …). Offline als Standard, Cloud nur freiwillig. Pixel 9, GrapheneOS, Deutsch. Die gesamte
Einrichtung und Verwaltung von STT/TTS bleibt die originale Marmalade-Oberfläche. Dicio ist Skill-Referenz, **nicht** der Entscheider.

## Was sich gegenüber dem Vorgänger-Stand geändert hat

Der Vorgänger lief als „STT → Dicio-Satzmatcher → nur bei Nichterkennen LLM → LLM-Text zurück in einen Dicio-Satz
übersetzen". Das war nicht LLM-first und mischte Zuständigkeiten. Jetzt:

1. **Build funktioniert** (vorher nie): Ursachen waren fehlende espeak-ng-`CMakeLists.txt` (siehe unten), `dicio/` ohne eigenes
   `.git`, JDK-17-Toolchain, Maven-429, Kotlin-2.4-Metadaten von LiteRT-LM.
2. **Neuer Agent** in `dicio/app/src/main/kotlin/org/stypox/dicio/iris/`:
   - `agent/Agent.kt` – Schleife Nutzertext → Modell → validierte Tool-Aufrufe → Ergebnis → Modell; streamt Sätze zur Sprachausgabe.
   - `agent/Tool.kt` – `Tool`, `ToolRegistry` (Whitelist, Parameter-/Bereichsprüfung, `precheck` gegen den Nutzerwortlaut), `SpokenNumbers`.
   - `agent/ToolSelector.kt` – bietet pro Anfrage nur passende Tools an (Stichwörter je Tool; Gründe in `docs/LLM_TEST_REPORT.md`).
   - `agent/ClaimGuard.kt`, `NumberGuard.kt` – keine ungedeckten Erfolgsbehauptungen, keine erfundenen Zahlen (inkl. Zahlwörter).
   - `agent/PromptBuilder.kt`, `TextProtocolBackend.kt`, `ChatTemplate.kt`, `StreamGate.kt`, `SentenceSplitter.kt`, `ToolCallParser.kt`, `Persona.kt`.
   - `backend/LiteRtLmBackend.kt` (Gemma 4, natives Tool-Calling), `backend/MediaPipeBackend.kt` (Qwen, Text-Protokoll),
     `backend/OpenAiCompatBackend.kt` (optionale Cloud).
   - `tools/SkillTools.kt` (Dicio-Skills als typisierte Tools, rufen `generateOutput(ctx, Sentences.X.Y(...))` direkt), `tools/AndroidTools.kt`.
   - `core/` – Einstellungen (`IrisPrefs`), Modellkatalog mit SHA-256 (`ModelCatalog`), Download/Import (`ModelManager`).
   - `ui/IrisSettingsActivity.kt` – Modellverwaltung, Persönlichkeit, Verhalten, Cloud, Modelltest; Einstieg zu den Marmalade-Oberflächen.
   - `IrisAssistant.kt` – verdrahtet alles (Hilt-Singleton). `MarmaladeInput.kt` – STT-Adapter (Mikrofon-Tippen unterbricht die Sprachausgabe).
3. **Kleine Eingriffe in Dicio** (alle mit „Iris" kommentiert): `SkillEvaluator.kt` (LLM-Pfad, Barge-in, Schnellbefehle),
   `SkillHandler.kt` (`skillsById`), `MainSettingsScreen.kt` (Eintrag), `MainActivity.kt` (Erststart-Einrichtung),
   `OpenOutput.kt`/`FlashlightOutput.kt` (Felder öffentlich), Manifest (Kalenderrechte, `<queries>` für Tasks.org, eigener
   `RecognitionService` von Dicio entfernt, fester Label „Iris"), `build.gradle.kts`.
4. Deutsche Dicio-Sätze ergänzt: `sentences/de/{flashlight,notify,joke}.yml`.
5. Alter `LocalRouter`/`ModelSetupActivity` entfernt.

## Wichtigste Entscheidung: Gemma 4 E2B statt Qwen2.5

Gemessen (x86-CPU, 20 Aufgaben): Gemma 4 E2B 19/20 beim ersten Versuch, 1,7 s; Qwen2.5-1.5B 16/20 direkt (20/20 erst mit
Korrekturversuch), 3,8 s, mit deutschen Fehlbildungen. Details und Einschränkungen: `docs/LLM_TEST_REPORT.md`.
`.litertlm` läuft über `litertlm-android:0.19.0`; `.task` weiter über MediaPipe `tasks-genai:0.10.24`.

## Build (reproduziert, siehe `reports/iris-build-debug-apk-success.log`)

```sh
export ANDROID_HOME=/opt/android-sdk          # SDK 36, build-tools 36.0.0, NDK 26.3.11579264, CMake 3.22.1
cp tools/dev/gradle-init-maven-mirror.gradle ~/.gradle/init.d/   # nur nötig bei Maven-429
# ~/.gradle/gradle.properties: org.gradle.java.installations.paths=<JDK17>,<JDK21>
cd dicio && ./gradlew :app:assembleDebug --no-daemon     # → app/build/outputs/apk/debug/app-debug.apk (~257 MB)
./gradlew :app:testDebugUnitTest --no-daemon              # 52 Tests
```
Lauf auf 4 Kernen/15 GB: Erstbuild ~8 Minuten, danach ~1 Minute.

## Nächste Schritte (nach Wichtigkeit)

1. **Pixel-9-Test** nach `TESTANLEITUNG.md`. Zuerst: Modell-Download, „Modell testen" (GPU vs. CPU), TTS-Selbstbindung
   (`AndroidTtsSpeechDevice` mit eigener Paket-ID), STT-Adapter. Ergebnisse hier eintragen.
2. Falls Gemma auf der Tensor-G4-GPU nicht läuft/zu langsam ist: CPU-Wert messen; Alternative E4B oder anderes `.litertlm`
   (z. B. Qwen3) im Katalog; Prefill-Zeit der Systemprompts (~300–550 Tokens) beobachten.
3. **Assistant-Pop-up** (kompaktes Overlay mit Live-Transkript, wie Marmalades Recognize-Sheet) als eigene Activity auf Basis
   des `SkillEvaluator.state`-Flows bauen, `ASSIST`-Intent darauf umstellen.
4. Echtes Dazwischenreden: Mikrofon während der Ausgabe offen lassen erfordert Echo-Unterdrückung (AEC) – eigenes Thema.
5. Weitere Tools: Telefon (mit Bestätigung), Übersetzung, Kontakte lesen, Medien-Details, Kalender ändern (mit Bestätigung).
6. Diktat-Textkorrektur per KI (Marmalade-IME → Agent mit Modus „nur korrigieren").
7. STT-JNI aus dem Quellbaum bauen statt vorkompilierte `.so` zu übernehmen; ONNX-Runtime-Versionen verifizieren.
8. Release-Signatur, CI, Lizenz-/Notice-Seite in der App, Cloud-Schlüssel im Keystore.

## Fallstricke, die schon Zeit gekostet haben

- Verschachtelte `.gitignore` (`*.txt`) in `marmalade-tts/third_party/espeak-ng` hat beim Hochladen alle `CMakeLists.txt` gelöscht → `git add -f`.
- Kleine Modelle verweigern Tools oder erfinden Erfolge, sobald viele Tools im Prompt stehen. Nicht alle Tools anbieten.
- JSON-Zahlen aus nativen Laufzeiten sind `Double` (7.0); der Validator akzeptiert ganzzahlige `Number`.
- „einen" ist keine Zahl (`SpokenNumbers`): „Stell einen Timer" ohne Dauer muss eine Rückfrage auslösen.
- Android liefert nach `ACTION_SET_ALARM` keine Bestätigung; `SetAlarmTool` vergleicht `AlarmManager.getNextAlarmClock()` mit der Zielzeit.
