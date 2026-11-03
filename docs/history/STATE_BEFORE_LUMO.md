# Archiv vor dem Lumo-Nutzerauftrag

Nur historisch; aktueller Stand in .ai/CONTEXT.md und IMPLEMENTATION_STATUS.md.

## Historisch: .ai/CONTEXT.md

# Iris: eindeutiger aktueller Projektkontext (03.11.2026)

App-Commit `31e248f9eb23b59e9fdfb186a46c2d9b0e4f44eb`, Branch `codex/iris-shortcuts-music`, [PR #6](https://github.com/madebycli/Iris/pull/6),
Basis `codex/iris-dialogue-expansion`, ursprünglich `claude/iris-llm-first`; main unverändert.
[GitHub-Testrelease](https://github.com/madebycli/Iris/releases/tag/iris-test-7-31e248f9) · [APK](https://github.com/madebycli/Iris/releases/download/iris-test-7-31e248f9/iris-test-arm64.apk) · [CI](https://github.com/madebycli/Iris/actions/runs/41550682480).
SHA-256 `07f033639b0a55e5eb32c09b24869a8c521565bbe3cb7749d79dab5cccaf361b`, 218145004 Bytes, ARM64, minSdk28/targetSdk36, Paket `app.iris.assistant.debug`.

## Verbindlicher Nutzerstand

Kein Laufzeit-LLM. Marmalade STT → deterministische Iris-DE/EN-Slots/Dialoge → Dicio-Skills → Marmalade
TTS. Eine App, keine Google-Play-Services-Pflicht, Pixel 9/GrapheneOS. Neue Arbeit nur auf eigenem
Branch vom aktuellen Stand; main nicht ändern. Wetter ausschließlich Breezy/Gadgetbridge, kein
neuer Wetterdienst/Geocoder. Nutzer möchte nur Iris-relevante Settings, Originalquellen/Lizenzen/
Testwerkzeuge erhalten. Maximal 7 Setupseiten und 9 Settings-Bereiche; Tastatur/externer STT/Keepalive
bleiben deaktiviert. Mikrofon und lokale Modell-/Stimmenwahl, keine unnötigen Systemrollen.

Die ältere Entscheidung „Musikerkennung nur planen“ ist durch späteren ausdrücklichen Auftrag
aufgehoben: GPL-Audile/SongRec-Kern jetzt eingebettet, optionale Shazam-Kompatibilität nur nach
Zustimmung, acht Sekunden sichtbare Einmalaufnahme, nur Fingerprint/Metadaten hochladen. Abbruch
beim Verlassen, echte Track-/Coverdaten, installierte Musik-App-Logos/Suchlinks. Keine zweite App-UI.
Keine Änderungen an AI Usage/Kiyori-Apps oder Repositories; keine privaten Dateien/Tokens lesen.

## Aktueller Prüfstand

**679 JVM-Tests, 0 Fehler, 0 übersprungen**; APK-Gesamtbuild und AndroidTest-Kotlin erfolgreich.
Host-ICU: 78 echte Muster/5 Unicodefälle plus negative Kontrolle, 1 deterministischer Rust-Hosttest,
JNI-ARM64/API28 kompiliert (neue Bibliothek: LOAD-Ausrichtung 0x4000), APK-Signatur/16-KB-ZIP geprüft.
Alle sechs öffentlichen Release-Assets vollständig gelesen, Größen/GitHub-Digests/SHA256SUMS geprüft.
**Kein Pixel-/Android-Gerätetest**: AndroidTest nur kompiliert, JNI nicht auf einem Gerät aufgerufen.
Ein tatsächlicher HTTP-Protokolltest mit synthetischem Signal liefert 200 und keine Treffer; kein echter
Song-/Mikrofonerfolg. 36 Cargo-Registry-Archive anhand Lockfile-Hash auf Lizenztexte geprüft.

## Grenzen und nächste Arbeit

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

Lies `HANDOFF.md` für Build/Einstiege, `IMPLEMENTATION_STATUS.md` und
`reports/SHORTCUTS_MUSIC_VERIFICATION.md` für tatsächliche Prüfung. `docs/CAPABILITIES.md` erklärt
reale Befehle, `docs/roadmap/IRIS_EXPANSION.md` den großen Ausbau. M0–M7 nicht insgesamt fertig.
Persönlichkeit nur Situation+echte Slots via PersonaPack, keine erfundenen Fakten/Erfolge.
Kleine Dicio-Eingriffe mit „Iris:“ markieren, neuer Code unter `…/iris/`. Keine APKs/Schlüssel
committen. GitHub-Release per Actions-Workflow, Uploads aus Workspace können401 scheitern.

Ältere widersprüchliche Stände sind nur historisch: `docs/history/STATE_BEFORE_MUSIC_SHORTCUTS.md`.


## Historisch: HANDOFF.md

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


## Historisch: IMPLEMENTATION_STATUS.md

# Tatsächlicher Stand: Sprachaktionen und Musikerkennung (03.11.2026)

App-Commit `31e248f9eb23b59e9fdfb186a46c2d9b0e4f44eb`, Branch `codex/iris-shortcuts-music`, [PR #6](https://github.com/madebycli/Iris/pull/6),
Basis `codex/iris-dialogue-expansion`, ursprünglich `claude/iris-llm-first`; main unverändert.
[GitHub-Testrelease](https://github.com/madebycli/Iris/releases/tag/iris-test-7-31e248f9) · [APK](https://github.com/madebycli/Iris/releases/download/iris-test-7-31e248f9/iris-test-arm64.apk) · [CI](https://github.com/madebycli/Iris/actions/runs/41550682480).
SHA-256 `07f033639b0a55e5eb32c09b24869a8c521565bbe3cb7749d79dab5cccaf361b`, 218145004 Bytes, ARM64, minSdk28/targetSdk36, Paket `app.iris.assistant.debug`.

## Geprüft

**679 JVM-Tests, 0 Fehler, 0 übersprungen**; APK-Gesamtbuild und AndroidTest-Kotlin erfolgreich.
Host-ICU: 78 echte Muster/5 Unicodefälle plus negative Kontrolle, 1 deterministischer Rust-Hosttest,
JNI-ARM64/API28 kompiliert (neue Bibliothek: LOAD-Ausrichtung 0x4000), APK-Signatur/16-KB-ZIP geprüft.
Alle sechs öffentlichen Release-Assets vollständig gelesen, Größen/GitHub-Digests/SHA256SUMS geprüft.
**Kein Pixel-/Android-Gerätetest**: AndroidTest nur kompiliert, JNI nicht auf einem Gerät aufgerufen.
Ein tatsächlicher HTTP-Protokolltest mit synthetischem Signal liefert 200 und keine Treffer; kein echter
Song-/Mikrofonerfolg. 36 Cargo-Registry-Archive anhand Lockfile-Hash auf Lizenztexte geprüft.

## Eingebaut

| Bereich | Stand | Geräteabnahme |
|---|---|---|
| Einheitliche Oberfläche | Marmalade-NavHost/Theme, Sprachchat/Live-Text/Mikrofon, neun Settings-Bereiche | offen |
| Einrichtung | bis sieben Schritte, nur Mikrofon/Modelle/Stimme/Test, keine Tastatur-/Systemrollen | offen |
| Verstehen/Dialog | DE/EN Slots, Hülle/kleine Wortfehler, Dicio-Fallback; Y-A/Yeah/Ordinalwahl, lazy 5min Kontext | Korpus grün, reale STT-Fehler offen |
| Wetter | ausschließlich echte Breezy/Gadgetbridge-Daten für Tag/Stunde/Zeitraum, sprechbare Gradwerte | Breezy-Roundtrip offen |
| Alltagsfunktionen | sieben Suchanbieter/Weblinks, Rechner, echte Akku-/MediaSession-/Benachrichtigungsdaten | Rechte und Anbieter am Gerät prüfen |
| Kalender | reale Provider-Lesung, Rückfragen/Kalenderwahl/Entwurf/Ja/Schreibrecht/Rücklesen | echter Provider noch nicht geprüft |
| Wecker/Timer | Google-Clock-Übergabe/nächsterAlarm; benannte alte Timer | Sperre/Neustart/Datumgrenzen prüfen |
| Musikerkennung | sichtbare 8s-Aufnahme → lokaler GPL-Fingerprint → optional Shazam → echte Trackkarte/Cover/Suchlinks | kein Song-/Audio-/JNI-Gerätetest |
| Eigene Aktionen | Dateneditor für App/Web/öffentlichen Shortcut, Varianten/Logos/Bestätigung | installierte Reader-Apps prüfen |
| Android-Einstellungen | Panels, echte verfügbare WiFi/Airplane/BatterySaver-Werte | OS-/OEM-Auflösung offen |
| Leerlauf | kein neuer Dienst/Worker, Musik wird beim Verlassen abgebrochen; keine Vorladung | Akku-/Speichermessung offen |

## Offene Grenzen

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

## Weiterarbeit

[Ausbauplan](docs/roadmap/IRIS_EXPANSION.md), [Cheat Sheet](docs/CAPABILITIES.md),
[Testanleitung](TESTANLEITUNG.md), [Prüfbericht](reports/SHORTCUTS_MUSIC_VERIFICATION.md),
[Musikvertrag](docs/MUSIC_RECOGNITION.md). M0–M7 sind nicht insgesamt abgenommen. Historische
Stände/ältere Tests: [Archiv](docs/history/STATE_BEFORE_MUSIC_SHORTCUTS.md), `reports/`.


## Historisch: README.md

## Neuer Ausbau

[Großer Plan](docs/roadmap/IRIS_EXPANSION.md) · [Befehle mit tatsächlichem Status](docs/CAPABILITIES.md).
DE/EN-Sprachhülle/Tippfehler, kontextgebundene Y-A/Yeah/Kontaktwahl, Rechner/Suchanbieter, Medien/Akku,
Kalender mit Bestätigung, Google Clock; jetzt eigene App-/Web-/Shortcut-Sprachaktionen und Android-
Panels. Optionale Shazam-kompatible Musikerkennung im Chat mit Cover/Suchlinks, kein Activity-Wechsel
zur Erkennungs-App. Nur Fingerprint/Metadaten nach Zustimmung, kein Roh-Audio-Upload. Vertrag:
[Musikerkennung](docs/MUSIC_RECOGNITION.md). Kein allgemeines Verstehen beliebiger Sätze versprechen.

Der unten verlinkte neue Build enthält diese Funktionen; Geräteabnahme bleibt offen.

# Iris – Sprachassistent für Android

Eine integrierte Android-Test-App aus **Dicio**, **Marmalade STT** und **Marmalade TTS**, entwickelt
für Pixel 9 / GrapheneOS ohne verpflichtende Google-Dienste. **Kein LLM:** Sprache wird über
DE-/EN-Regeln und Dicio-Skills verarbeitet; Persönlichkeiten sind importierbare Antwortvorlagen.

[**Test-APK über GitHub herunterladen**](https://github.com/madebycli/Iris/releases/download/iris-test-7-31e248f9/iris-test-arm64.apk) · [Release](https://github.com/madebycli/Iris/releases/tag/iris-test-7-31e248f9)

## Aktuelle Testfassung (03.11.2026)

- Ein Marmalade-Hauptfenster mit Sprachchat, Verlauf, Live-Transkript, Texteingabe und Mikrofon.
- Neun Iris-Einstellungsbereiche: Sprache/Design, STT, TTS, Skills/Rechte, Persönlichkeit, Wecker,
  Breezy, eigene Aktionen und Über/Lizenzen. Modell-/Stimmenverwaltung wiederverwendet; Debug-Testwerkzeuge separat.
- Kurze, fortsetzbare Einrichtung mit maximal sieben Seiten und Gesamt-/Restzähler: Mikrofon,
  STT-Modell, TTS-Modell/Download, Stimme und Sprachtest. Keine Tastatur-/Systemrollen-Einrichtung.
- Uhrzeit, Timer und bestehende Dicio-Skills; neue Wecker über Google Clock mit Android-Datumsgrenzen. Weckerfreigaben werden geführt;
  „bestätigt“ nur, wenn Android den Wecker als nächsten meldet.
- Wetter ausschließlich aus **Breezy Weathers Gadgetbridge-Weitergabe**: aktuelle/Tageswerte,
  Stunden, Vormittag/Nachmittag/Abend und nächste Stunden, soweit vollständig übertragen.
  Kein eigener Wetterabruf/Geocoder. Paris/Köln zuvor in Breezy speichern und an Iris weitergeben.
- Natürliche Wetter-Satzteile wie „Ich bin gerade in Köln … Wetter morgen hier“. Unklare Orts-
  oder Uhrzeitangaben fragen zurück. Noch kein allgemeiner Fuzzy-Matcher oder Langzeit-Dialogkontext.
- Frühe Antworten warten auf TTS-Bereitschaft; Aufnahme-/Ausgabe-Stopp und Verlassen verwerfen
  veraltete Antworten/Callbacks. Keine automatische Wakeword-/Keepalive-Dauerfunktion.

**679 Unit-Tests grün**, AndroidTest-Kotlin kompiliert. Host-ICU prüft 78 reale Muster und fünf Unicode-Fälle.
GPL-Rust-Fingerprintkern für ARM64 gebaut und 1 Hosttest bestanden; APK/Signatur/ZIP geprüft.
Öffentlichen Download vollständig gelesen und Hash verifiziert. Synthetischer HTTP-Test:200/kein Treffer.
**Keine Gerätetests dieser Fassung**, keine gemessene Pixel-Latenz oder Akku-/RAM-Werte.
Aktuelle APK und Prüfsumme: [artifacts/README.md](artifacts/README.md).

## Weiterarbeiten und testen

- [PLAN.md](PLAN.md): Entscheidungen und nächste Schritte; [Detailplan M0–M7](docs/ALEXA2_PLAN.md).
- [IMPLEMENTATION_STATUS.md](IMPLEMENTATION_STATUS.md): tatsächlicher Stand und offene Abnahmen.
- [HANDOFF.md](HANDOFF.md): Code-Einstiege, Build und bekannte Umgebungsfallen.
- [TESTANLEITUNG.md](TESTANLEITUNG.md): Einrichtung, Freigaben und Pixel-Tests.
- [Aktueller Prüfbericht](reports/SHORTCUTS_MUSIC_VERIFICATION.md), [Breezy-Vertrag](docs/BREEZY_WEATHER.md).
- [Persönlichkeiten](docs/PERSONALITY_WORKFLOW.md), [Fuzzy-Ausbau](docs/NLU_EVOLUTION.md), [späteres Pop-up](docs/POPUP_DESIGN.md).

## Build und Herkunft

JDK21 plus JDK17-Toolchain, SDK36, NDK26.3.11579264, CMake3.22.1:

```sh
tools/dev/build-music-fingerprint.sh # Rust1.95.0 + Android-NDK, siehe docs/MUSIC_RECOGNITION.md
cd dicio
./gradlew :app:testDebugUnitTest :app:assembleDebug --no-daemon
```

Ausgabe: `dicio/app/build/outputs/apk/debug/app-debug.apk`. Modelle/Stimmpakete verwaltet der Nutzer
in den eingebetteten Marmalade-Seiten. APKs und Signierschlüssel werden nicht neu eingecheckt.

`dicio/` enthält die Integration; neuer Code liegt unter `…/iris/`. `marmalade-stt/` und
`marmalade-tts/` behalten die Ausgangsquellen. Alle bisherigen Testwerkzeuge einschließlich
`tools/llm-eval/` bleiben erhalten; der ausgebaute LLM-Code liegt in `dicio/app/src/ai-disabled/`.
Historische Modellmessungen: [docs/LLM_TEST_REPORT.md](docs/LLM_TEST_REPORT.md).

Gesamtwerk GPL-3.0 (Dicio/espeak-ng), bestehende Lizenzen bleiben gültig.
Herkunft und weitere Bedingungen: [UPSTREAMS.md](UPSTREAMS.md).


## Historisch: artifacts/README.md

# Aktueller öffentlicher Download: Sprachaktionen und Musik

[**Iris-Test-APK auf GitHub**](https://github.com/madebycli/Iris/releases/tag/iris-test-7-31e248f9) · [APK-Datei](https://github.com/madebycli/Iris/releases/download/iris-test-7-31e248f9/iris-test-arm64.apk)

App-Commit `31e248f9eb23b59e9fdfb186a46c2d9b0e4f44eb`, Branch `codex/iris-shortcuts-music`, [PR #6](https://github.com/madebycli/Iris/pull/6),
Basis `codex/iris-dialogue-expansion`, ursprünglich `claude/iris-llm-first`; main unverändert.
[GitHub-Testrelease](https://github.com/madebycli/Iris/releases/tag/iris-test-7-31e248f9) · [APK](https://github.com/madebycli/Iris/releases/download/iris-test-7-31e248f9/iris-test-arm64.apk) · [CI](https://github.com/madebycli/Iris/actions/runs/41550682480).
SHA-256 `07f033639b0a55e5eb32c09b24869a8c521565bbe3cb7749d79dab5cccaf361b`, 218145004 Bytes, ARM64, minSdk28/targetSdk36, Paket `app.iris.assistant.debug`.

**679 JVM-Tests, 0 Fehler, 0 übersprungen**; APK-Gesamtbuild und AndroidTest-Kotlin erfolgreich.
Host-ICU: 78 echte Muster/5 Unicodefälle plus negative Kontrolle, 1 deterministischer Rust-Hosttest,
JNI-ARM64/API28 kompiliert (neue Bibliothek: LOAD-Ausrichtung 0x4000), APK-Signatur/16-KB-ZIP geprüft.
Alle sechs öffentlichen Release-Assets vollständig gelesen, Größen/GitHub-Digests/SHA256SUMS geprüft.
**Kein Pixel-/Android-Gerätetest**: AndroidTest nur kompiliert, JNI nicht auf einem Gerät aufgerufen.
Ein tatsächlicher HTTP-Protokolltest mit synthetischem Signal liefert 200 und keine Treffer; kein echter
Song-/Mikrofonerfolg. 36 Cargo-Registry-Archive anhand Lockfile-Hash auf Lizenztexte geprüft.

Keine Binärdateien/Schlüssel im Git. Details: [Prüfbericht](../reports/SHORTCUTS_MUSIC_VERIFICATION.md),
[Installation](../docs/GITHUB_DOWNLOAD.md), [Testanleitung](../TESTANLEITUNG.md).
CI-Signatur kann von älteren Test-Apps abweichen; Daten/Modelle vor nötiger Neuinstallation sichern.

Nachfolgende Downloads und Hashes sind ausschließlich historisch.

# Aktueller öffentlicher GitHub-Download

[**Iris-Test-APK herunterladen**](https://github.com/madebycli/Iris/releases/download/iris-test-2-a6a6a866/iris-test-arm64.apk) · [Release öffnen](https://github.com/madebycli/Iris/releases/tag/iris-test-2-a6a6a866)

Kurze Iris-Einrichtung (maximal sieben Seiten), relevante Settings und Hilt-/ICU-Absturzkorrekturen.
**531 Unit-Tests grün**, AndroidTest-Kotlin kompiliert, APK-Build/Signatur/ZIP-Ausrichtung geprüft.
Native Host-ICU: 38 echte Muster, fünf Unicode-Fälle; keine Pixel-Gerätetests.
Datei `iris-test-arm64.apk`, 216762955 Bytes, ARM64, minSdk28, Paket `app.iris.assistant.debug`.
SHA-256: `24750e48f0cd3618288ca7a0d88f0bf2765953a4f070e989d3896eea481dfac8`. Öffentlichen Download vollständig gelesen und Hash/Byteanzahl verifiziert.
CI-Debugsignatur; eine abweichende bisherige Signatur kann eine Neuinstallation erfordern, die
App-Daten löscht. [Download/Installation](../docs/GITHUB_DOWNLOAD.md), [Prüfbericht](../reports/ESSENTIAL_SETUP_VERIFICATION.md).

APK/Schlüssel nicht im Git-Commit. Folgende Abschnitte sind ältere lokale Builds mit anderen Signaturen/Hashes.

# Aktuell: Stundenwetter und Sprach-/UI-Politur (02.11.2026)

`iris-weather-polish-debug.apk` · 216664651 Bytes · ARM64 · minSdk28 / targetSdk36.
Lokal: `/workspace/iris-weather-polish-debug.apk`.
SHA-256: `e45c09959d463fda080a5bd3f942ee22c87d967ba409113fa5298f86c9246956`.
Paket `app.iris.assistant.debug`, `4.2-debug` / Code19, Debug-Signatur v2.
528 Unit-Tests bestanden, APK-Build und AndroidTest-Kotlin erfolgreich, Signatur und 16-KB-ZIP-Ausrichtung geprüft.
**Keine Gerätetests.** Details: `reports/WEATHER_POLISH_VERIFICATION.md`, Anleitung `TESTANLEITUNG.md`.
APK/Schlüssel nicht neu eingecheckt. Vorherige bereitgestellte APKs bleiben unverändert.
Direkte GitHub-Release-Uploads waren in dieser Umgebung mit HTTP401 blockiert; Code/Prüfberichte
werden im bestehenden Draft-PR #2 aktualisiert. Folgende Abschnitte beschreiben ältere Fassungen.

# Aktuell: natürliche Wetterformulierungen (02.11.2026)

`iris-natural-phrases-debug.apk` · 216582731 Bytes · ARM64 · minSdk28 / targetSdk36.
Lokal: `/workspace/iris-natural-phrases-debug.apk`, ohne APK-/Schlüssel-Commit.
SHA-256: `a18ab342abb3f9ff83ae8cebc1b4cb92ddba05e80806401d4983243e13bde552`.
Paket/Version weiterhin `app.iris.assistant.debug`, `4.2-debug` / Code19; Debug-Signatur v2 geprüft.
479 Unit-Tests grün, APK-Build erfolgreich; Signatur und 16-KB-ZIP-Ausrichtung geprüft. Keine Gerätetests.
Ergänzt die vorherige gemeinsame Oberfläche um Satzteil-/Ortsbezüge und Rückfragen bei Uhrzeitalternativen.
Beispiel: „Ich bin gerade in Köln kannst du mir sagen wie das Wetter morgen hier wird“.
Kein allgemeiner Fuzzy-Matcher. Siehe `reports/NATURAL_PHRASES_VERIFICATION.md`.
Vorherige lokal bereitgestellte APK bleibt unverändert; folgende Abschnitte sind ältere Stände.

# Aktuelle Test-APK: gemeinsame Sprachoberfläche (02.11.2026)

`iris-unified-voice-ui-debug.apk` · 219,224,154 Bytes · ARM64 · minSdk 28 / targetSdk 36.
Paket `app.iris.assistant.debug`, Version `4.2-debug` / Code 19, Debug-Signatur (v2).
SHA-256: `45a76286eefbf999ec5dd4f8d2ac8b7371296cf563f8fbcfceff741ffead4ef2`.

APK nicht eingecheckt. GitHub-Release-Upload versucht, vom Upload-Endpunkt mit HTTP 401 abgewiesen; keine Release veröffentlicht. Quellcode: https://github.com/madebycli/Iris/pull/2. Lokal bereitgestellt als `/workspace/iris-unified-voice-ui-debug.apk`.
437 Unit-Tests grün, Gesamtbuild und Instrumentierungscode kompiliert, Signatur/16-KB-ZIP-Ausrichtung geprüft.
**Keine Installation oder Gerätetests dieser Fassung.** Anleitung `TESTANLEITUNG.md`, Details `reports/UNIFIED_UI_VERIFICATION.md`.
Ältere APKs im Git-Verlauf oder unten sind Vorgängerstände und enthalten diese neue Oberfläche nicht.

# Artefakte

**Aktuelle Testversion (nicht im Repository, 258 MB > GitHub-Dateilimit):** `app-debug.apk`
Paket `app.iris.assistant.debug`, ARM64, Debug-Schlüssel. SHA-256: `3a238d9a2686b58a372d5a7242617fe18fbd7ce15dbc58f4401cdad9d908464b`
(Stand dieses Branches ohne KI). Beim Verschicken wird der Dateiname teils um `.zip` ergänzt: `.zip` entfernen, dann ist es die APK.

Ältere Dateien in diesem Ordner sind überholte Zwischenstände der Vorgänger-KI.

## M1, 02.11.2026

Branch `codex/alexa2-m0-m1`: Build grün, 407 Tests / 0 Fehler. APK-SHA-256: `d27b14076cee4515a597a5892d916778ff5d5feb79fa8ffc755406afa1cd80d5`. APK nicht eingecheckt und noch nicht auf Pixel geprüft. Forecast noch nicht aktiv; siehe reports/M1_VERIFICATION.md.


## Historisch: docs/GITHUB_DOWNLOAD.md

# Iris über GitHub herunterladen

[**Neue Test-APK: Release öffnen**](https://github.com/madebycli/Iris/releases/tag/iris-test-7-31e248f9) · [Direkte APK-Datei](https://github.com/madebycli/Iris/releases/download/iris-test-7-31e248f9/iris-test-arm64.apk)

Auf der Release-Seite unter **Assets → iris-test-arm64.apk** herunterladen. Eine APK, keine getrennten
Dicio-/Marmalade-Installationen. ARM64/Pixel 9/GrapheneOS, minSdk28, Paket `app.iris.assistant.debug`.
218145004 Bytes, SHA-256 `07f033639b0a55e5eb32c09b24869a8c521565bbe3cb7749d79dab5cccaf361b`. APK/Schlüssel nicht in Git-Commits.

Android kann für Browser/Dateimanager „Unbekannte Apps installieren“ verlangen. CI-Debugsignaturen
können von älteren Fassungen abweichen. Bei Signaturkonflikt Modelle/Daten sichern und neu installieren;
Deinstallation löscht lokale Daten. Eine dauerhafte private Signaturverwaltung ist noch offen.

Einrichtung: Mikrofon erlauben, lokales STT-Modell installieren, TTS-Modell/Stimme wählen und testen.
Maximal 7 Seiten mit Restzähler; keine Tastatur-/System-Sprachrollen-Einrichtung. Einstellungen sind in
neun Iris-Bereichen vereint. Kalender/Kontakte/Benachrichtigungszugriff nur für jeweilige Fähigkeiten;
Musikabgleich benötigt freiwillige Online-Freigabe. Neue Wecker über installierte Google Clock,
Wetter über Breezy/Gadgetbridge (Ort dort speichern/aktualisieren/weitergeben).

**679 JVM-Tests, 0 Fehler, 0 übersprungen**; APK-Gesamtbuild und AndroidTest-Kotlin erfolgreich.
Host-ICU: 78 echte Muster/5 Unicodefälle plus negative Kontrolle, 1 deterministischer Rust-Hosttest,
JNI-ARM64/API28 kompiliert (neue Bibliothek: LOAD-Ausrichtung 0x4000), APK-Signatur/16-KB-ZIP geprüft.
Alle sechs öffentlichen Release-Assets vollständig gelesen, Größen/GitHub-Digests/SHA256SUMS geprüft.
**Kein Pixel-/Android-Gerätetest**: AndroidTest nur kompiliert, JNI nicht auf einem Gerät aufgerufen.
Ein tatsächlicher HTTP-Protokolltest mit synthetischem Signal liefert 200 und keine Treffer; kein echter
Song-/Mikrofonerfolg. 36 Cargo-Registry-Archive anhand Lockfile-Hash auf Lizenztexte geprüft.

Quelle `31e248f9eb23b59e9fdfb186a46c2d9b0e4f44eb`, [CI](https://github.com/madebycli/Iris/actions/runs/41550682480), [PR6](https://github.com/madebycli/Iris/pull/6).
`main` unverändert. [Testanleitung](../TESTANLEITUNG.md), [Fähigkeiten](CAPABILITIES.md),
[Musikvertrag](MUSIC_RECOGNITION.md), [Restplan](roadmap/IRIS_EXPANSION.md).

Öffentliche Grenzen: keine allgemeine KI, keine beliebigen Google-Clock-Einmaldaten/volle Weckerliste;
Timer noch prozessgebunden, private App-Daten ohne Schnittstelle nicht lesbar. Gerätetests vor realer
Nutzung durchführen; automatischer Build ist keine Audio-/Wecker-Zuverlässigkeitszusage.
