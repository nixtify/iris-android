# KI-Modus (ausgebaut, nicht Teil der APK)

Dieser Ordner ist in **keinem** Gradle-Source-Set. Hier liegt der komplette KI-Code (Agent mit Werkzeug-Aufrufen, Schutzprüfungen,
LiteRT-LM-/MediaPipe-/Cloud-Backends, Modellkatalog mit Download, Tests). Er wurde am 31.10.2026 aus der App genommen:
Iris läuft jetzt als Befehls-Assistent ohne Sprachmodell. Messwerte und Gründe: `docs/LLM_TEST_REPORT.md`.

Wieder einbauen: Ordner `main` und `test` zurück nach `app/src/`, in `app/build.gradle.kts` die Abhängigkeiten
`com.google.mediapipe:tasks-genai` und `com.google.ai.edge.litertlm:litertlm-android` sowie `-Xskip-metadata-version-check` und die
kotlin-stdlib-Pinnung wieder aktivieren (siehe Git-Historie, Commit "LLM-first assistant ..."), `IrisAssistant` und
`SkillEvaluator` aus der Historie wiederherstellen.
