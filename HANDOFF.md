# Aktueller Lumo-Nachtrag (03.11.2026)

Neuer Branch codex/iris-lumo-tools. Optionaler direkter Lumo-Webclient mit nativen Iris-Tool-Aufrufen,
keine externe API-Middleware oder Early-Access-API. 713 JVM-Tests/0 Fehler, AndroidTest kompiliert;
23 Offline-Chromium-Fixtures/0 Fehler, drei echte Webclient-Anfragen gültig (zwei native Callbacks).
Keine Android-/Pixel-/Login-/Audio-/Provider-Abnahme. Neuer Gesamt-APK-Build folgt, alte Downloads
unten sind Vorgänger. Vertrag docs/LUMO_INTEGRATION.md; Prüfung reports/LUMO_VERIFICATION.md.

# Übergabe: Iris Sprachaktionen und Musik (03.11.2026)

App-Commit `31e248f9eb23b59e9fdfb186a46c2d9b0e4f44eb`, Branch `codex/iris-shortcuts-music`, [PR #6](https://github.com/madebycli/Iris/pull/6),
Basis `codex/iris-dialogue-expansion`, ursprünglich `claude/iris-llm-first`; main unverändert.
[GitHub-Testrelease](https://github.com/madebycli/Iris/releases/tag/iris-test-7-31e248f9) · [APK](https://github.com/madebycli/Iris/releases/download/iris-test-7-31e248f9/iris-test-arm64.apk) · [CI](https://github.com/madebycli/Iris/actions/runs/41550682480).
SHA-256 `07f033639b0a55e5eb32c09b24869a8c521565bbe3cb7749d79dab5cccaf361b`, 218145004 Bytes, ARM64, minSdk28/targetSdk36, Paket `app.iris.assistant.debug`.

## Tatsächliche Prüfung

**679 JVM-Tests, 0 Fehler, 0 übersprungen**; APK-Gesamtbuild und AndroidTest-Kotlin erfolgreich.
Host-ICU: 78 echte Muster/5 Unicodefälle plus negative Kontrolle, 1 deterministischer Rust-Hosttest,
JNI-ARM64/API28 kompiliert (neue Bibliothek: LOAD-Ausrichtung 0x4000), APK-Signatur/16-KB-ZIP geprüft.
Alle sechs öffentlichen Release-Assets vollständig gelesen, Größen/GitHub-Digests/SHA256SUMS geprüft.
**Kein Pixel-/Android-Gerätetest**: AndroidTest nur kompiliert, JNI nicht auf einem Gerät aufgerufen.
Ein tatsächlicher HTTP-Protokolltest mit synthetischem Signal liefert 200 und keine Treffer; kein echter
Song-/Mikrofonerfolg. 36 Cargo-Registry-Archive anhand Lockfile-Hash auf Lizenztexte geprüft.

## Code-Einstiege

- `MainActivity`: einziges Fenster/Theme, Lifecycle stoppt Erkennung/Ausgabe beim Verlassen.
- `iris/ui/IrisRoot.kt`: gemeinsamer NavHost, Home/Settings, Spracheingabe/Textverlauf und reale
  Audiophasen. Dicio Home/Drawer nicht sichtbar. Rich MusicResultOutput trotz gesprochener Hülle.
- `iris/ui/IrisSttSetup.kt` + originale TTS-Onboardingseiten (`assistantOnly`):7 Schritte zählen,
  Hilt-ViewModels, installierte Modelle und gespeicherte Stimme vor Abschluss prüfen. Kein IME/Service-
  Rollen-Setup. `IrisEssentialSettings.kt` und Marmalade-IrisDestinations betten nötige Seiten ein.
- `iris/language/`: UtteranceEnvelope/CommandCorrections/Paraphrases vor Router UND altem SkillRanker.
  Unicode-Grenzen über `nluRegex`, keine Java-only-Flags. Transkript bleibt unverändert angezeigt.
- `iris/nlu/`: Normalizer, Slot-Extraktoren, IntentRouter, IntentBridge. Nach Datenanfragen Rückfragen
  erhalten, explizite neue Aufgabe löscht alte Bestätigung; Ort im selben Satz, kein GPS-/Langzeitort.
- `eval/SkillEvaluator.kt`: typisierter Router, Extras, Dicio-Fallback. Eingaben serialisiert; neue
  Sprache/Text bricht Musik ab. Kontakt-/Kalender-/Musik-/eigene-Aktions-Zustimmungen einmalig.
- `iris/dialogue/`: volle Ja/Nein-Antworten, Ordinalwahl, konservative Kontakte, lazy 5min DialogMemory.
  „Y-A“ nur im passenden Zustand akzeptieren, mehrdeutige/negative Sätze nicht als Ja ausführen.
- `iris/actions/`: Rechner (explizite Operatoren), Suchanbieter/Web/Akku/Medien/Notif-Filter;
  Android-Übergaben nie als bestätigte externe Ausführung oder erfundene Suchergebnisse benennen.
- `iris/calendar/`: Provider-Lesen, fehlende Slots/Kalenderwahl, bestätigter Entwurf, dann Schreibrecht,
  Insert und Rücklesen. Keine „garantiert freie Zeit“ aus einem leeren Kalender schließen.
- `iris/alarm/ClockPlan` und Clock-Adapter: Google Clock für neue Wecker, nur echte nächste
  Vorkommnis. Alte DatedAlarms erhalten/löschbar. Alte Timer bleiben prozessgebunden.
- `iris/weather/`: Breezy-Receiver/Cache/Forecast, nur gültige echte Felder. Legacy Wetterquelle umgangen.
- `iris/music/`: AudioRecord8s, Padding12s wie Audile, private JNI-Klasse, OkHttp/Antwortgrenzen,
  MusicResultOutput mit echten Covers und Suchlinks. MusicPrefs opt-in, kein Service/Worker.
- `third_party/audile-songrecfp/`: GPL-Quelle/immutable Herkunft, Android-only-JNI-Modul und Hosttest.
- `iris/shortcuts/` + `ui/IrisUserActions.kt`: datenbasierte App/Web/öffentliche Shortcut-Aktionen,
  eindeutige Sprachvarianten und immer Bestätigung bei Tippfehler; exportierte Eigentümer-Activity
  prüfen, gefährliche Intent-/URI-/Extraformen ablehnen. Keine private DB/Launcher-Rolle.
- `iris/device/`: Settings-Panels und echte zugängliche Zustände. Keine privilegierten Systemtoggles.
- `iris/speech/SpeechSession.kt`: bounded Cold-Queue, Start/Ende/Stop-IDs, AndroidTTS auf Main.
- `iris/agent/PersonaPack.kt`: Situationen+geprüfte echte Werte; importierte Antwortdaten, kein Modell.

## Build

JDK21 plus JDK17-Toolchain, SDK36/BuildTools36, NDK26.3.11579264, CMake3.22.1 und Rust1.95.0.
Compose-BOM in App und Marmalade-Modulen identisch halten. Vor APK-Build native Bibliothek bauen:

```sh
tools/dev/build-music-fingerprint.sh
cd dicio
./gradlew :app:testDebugUnitTest :app:assembleDebug :app:compileDebugAndroidTestKotlin \
  --no-daemon --max-workers=1 -Dorg.gradle.jvmargs=-Xmx1280m \
  -Pkotlin.compiler.execution.strategy=in-process \
  -I ../tools/dev/gradle-init-maven-mirror.gradle
```

Fehlende `src/main/jniLibs/arm64-v8a/libsongrecfp.so` blockiert APK-Mergen absichtlich.
Unit-/Kotlin-Prüfung ist ohne Rustbibliothek möglich. `tools/dev/collect-rust-notices.py` reproduziert
36 Registry-Lizenznachweise aus gehashten Cargo.lock-Archiven; About zeigt GPL/Crates/Runtime offline.
APKs/Signierschlüssel nicht committen. Kein stabiler Signierschlüssel vorhanden, CI-Updates können
Neuinstallation erfordern. Testwerkzeuge einschließlich ai-disabled/ und tools/llm-eval/ erhalten.

Diese Umgebung: `/tmp/iris-current`, `.git` in `/workspace/scratch/iris-alexa-git`, SDK/Toolchains via
`/workspace/toolchains/activate.sh`; danach JAVA_HOME auf JDK21 setzen. Build/Caches teils symlinked,
wenig freier Speicher; alte Nutzer-APKs/Tools nicht löschen, keine Parallel-Gradle-Builds.
Lokales Cargo fehlt, native Bibliothek tatsächlich via GitHub Actions gebaut. Keine lokalen Pfade
oder private Tokens ins Repo schreiben. Workspace-Release-Uploads401, Actions-Uploads funktionieren.

## Auslieferung und nächste Schritte

Workflow `.github/workflows/test-apk.yml`: Push nach `codex/apk-release-workflow` baut/publiziert
Prerelease; Doku-Commits `[skip ci]` vermeiden unnötige Neubauten. Public Assets streamen und
Größen/Digests/SHA256SUMS vergleichen. PR6 basiert auf PR5, kein Merge nach main durchgeführt.

- Keine allgemeine Bedeutungserkennung beliebiger Sätze: geschlossene DE/EN-Regeln, Höflichkeits-
  hüllen und eindeutige kleine Befehlswortfehler. Namen/Suchtexte/Titel/Orte schützen; kein fuzzy Ja.
- Google Clock: nur nächste tatsächliche Uhrzeit-Vorkommnis über öffentliche AlarmClock-API. Keine
  beliebigen einmaligen Daten oder vollständigen Fremd-Weckerlisten; keine Wochenwecker als Ersatz.
- Bestehende Dicio-Timer bleiben prozessgebunden, noch keine Zuverlässigkeitszusage nach Prozessende.
- Öffentliche statische/CREATE_SHORTCUT-App-Verknüpfungen; private/dynamische Launcher-Shortcuts nicht
  allgemein zugänglich. ComiQ/Reader-Weiterlesen nur bei echter veröffentlichter Schnittstelle.
- WLAN/Daten/Flugmodus öffnen Systemeinstellungen; Iris darf diese Schalter nicht direkt setzen.
- Tasks.org/Notizen/persistenteTimer/WhatsApp-RemoteInput/mehrstufigeAutomationen/Extension-Updates und
  private Usage/Kiyori/Untis-Daten bleiben offen. Keine Änderungen an AI Usage oder Kiyori.
- Keine gemessenen Pixel-Latenz-/RAM-/Akkuwerte, keine zugesicherte NPU-Nutzung oder null RAM.
- CI-Debugsignaturen können sich unterscheiden. Bei Konflikt Modelle/Daten sichern; Neuinstallation
  löscht lokale Daten. Dauerhafte private Signaturverwaltung ist noch offen, keine Schlüssel im Git.

Zuerst Pixel-Abnahme nach `TESTANLEITUNG.md`, danach planmäßig Tasks.org/Notizen und belastbare Timer.
Weitere Ziel-/API-Entscheidungen: `docs/roadmap/IRIS_EXPANSION.md`, reale Funktionen:
`docs/CAPABILITIES.md`. Alte Messungen sind kein Test dieser APK; Archiv:
`docs/history/STATE_BEFORE_MUSIC_SHORTCUTS.md`.

Veröffentlichungsgrenze: Der komplette Lauf41549047756 baute erfolgreich, aber POST/releases gab
HTTP403 trotz Contents:write. Das Quell-Tag `iris-test-7-31e248f9` wurde deshalb vor Publish mit den
autorisierten Benutzer-Git-Rechten angelegt; Lauf41550682480 veröffentlichte danach erfolgreich.
Bei Wiederholung Run-Nummer/Source-SHA prüfen und Tag vor Release-Erstellung anlegen. Kein Grund,
ungetestete APKs/Schlüssel zu committen oder Benutzerzugangsdaten in Workflows zu schreiben.
