# Archiv: Lumo vor dem gemeldeten Gerätetest

Nur historisch. Aktuell: .ai/CONTEXT.md und reports/LUMO_WEBVIEW_FIXES.md.

## Historisch: .ai/CONTEXT.md

# Iris: aktueller Projektkontext (03.11.2026)

App-Commit `7c8f6c5c2e565da80580fa703eddf92475d4f153`, Branch `codex/iris-lumo-tools`, Basis `codex/iris-shortcuts-music`; main unverändert.
[GitHub-Testrelease](https://github.com/madebycli/Iris/releases/tag/iris-test-8-7c8f6c5c) · [APK](https://github.com/madebycli/Iris/releases/download/iris-test-8-7c8f6c5c/iris-test-arm64.apk) · [CI](https://github.com/madebycli/Iris/actions/runs/41615033694) · [PR #7](https://github.com/madebycli/Iris/pull/7)
SHA-256 `3870e9177322ce02b4b289ca0c6e3f7893268a321e0be84bca56f2c07db1769e`, 218497533 Bytes, ARM64, minSdk28/targetSdk36, Paket `app.iris.assistant.debug`.

Optionaler direkter Lumo-Webclient von Proton mit nativen Iris-/Dicio-Funktionsaufrufen.
Kein zusätzlicher Server, keine Early-Access-API, kein API-Key. Marmalade STT/TTS bleiben lokal;
klassische Bedienung ohne Cloud bleibt Standard. Zehn Einstellungsbereiche, Setup maximal sieben
Schritte mit Restzähler, keine Tastatur-/Systemrollen-Einrichtung. Alle Testwerkzeuge erhalten.

Der ausdrückliche spätere Nutzerauftrag ersetzt den früheren LLM-Ausschluss. Protons normaler
Webclient bleibt für Anmeldung/Gastzugang/Modellwahl zuständig. Keine Cookies/Passwörter exportieren.
Client-Tools über window.LumoConnectors/iris_skill; DocumentStart auf exakter Lumo-Origin, sonst
validiertes JSON. Request-ID/aktivierte Skill-ID/Kommando streng prüfen, Scope vor IntentBridge-
Prepare abgleichen. Rechte/Bestätigungen und echte Ergebnisquellen bleiben lokal. Kein Javascript-
Android-Interface und keine freie Ausführung von Modellcode. Lokale Dialoge haben Vorrang.

## Tatsächlicher Prüfstand

**713 JVM-Tests, 0 Fehler, 0 übersprungen**; Gesamt-APK-Build und AndroidTest-Kotlin erfolgreich.
23 echte Offline-Chromium-Fixtures/0 Fehler. Drei tatsächliche Lumo-Webclient-Fragen gültig,
davon zwei native `iris_skill`-Aufrufe; im Browser ausdrücklich keine Android-Aktion ausgeführt.
Native Host-ICU: 86 echte Muster/5 Unicodefälle und negative Kontrolle, ein Rust-Hosttest;
ARM64-JNI/API28 gebaut, APK-Signatur/16-KB-ZIP-Ausrichtung geprüft. Alle acht öffentlichen Release-
Assets vollständig gelesen, Größen/GitHub-Digests/SHA256SUMS geprüft. **Keine Android-/Pixel-/
Login-/Audio-/Provider-Geräteabnahme**. Browsererfolg bestätigt keine reale OS-Aktion.

## Grenzen und nächste Arbeit

- Pro Nutzerturn eine Iris-Funktion; keine fertige native Datei-/Bild-/Projektintegration und kein autonomer Mehrschritt-Agent. Der Webclient-Vertrag kann sich bei Proton ändern.
- Google Clock: nur nächste tatsächliche Uhrzeit-Vorkommnis über öffentliche API. Keine beliebigen einmaligen Daten oder vollständige Fremd-Weckerliste. „Bestätigt“ nur aus tatsächlichem Android-Status.
- Bestehende Dicio-Timer bleiben prozessgebunden. Keine Zuverlässigkeitszusage nach Prozessende.
- Wetter ausschließlich echte Breezy-/Gadgetbridge-Daten; Orte dort speichern/aktualisieren/weitergeben. Kein eigener Wetterdienst/Geocoder, keine erfundenen Werte.
- Kalender-, Kontakt- und Benachrichtigungsinhalte werden nicht als Cloud-Toolresultate übertragen. Eingaben mit Namen gehen bei aktiviertem Lumo an Proton; andere kurze lokale Ergebnisse können als Callback und späterer Kontext übertragen werden.
- Öffentliche App-/Web-/CREATE_SHORTCUT-Verknüpfungen; private dynamische Launcher-Shortcuts nicht allgemein zugänglich. WLAN/Daten/Flugmodus öffnen Systemeinstellungen, keine privilegierten Toggles.
- Tasks.org/Notizen/persistente Timer/WhatsApp-RemoteInput/mehrstufige Automationen/Extension-Updates und private Usage/Kiyori/Untis-Daten bleiben offen. AI Usage/Kiyori nicht geändert.
- Keine gemessenen Pixel-Latenz-/RAM-/Akkuwerte oder NPU-Zusage. Website nur bei aktivem Cloudmodus und geöffneter App; keine eigene Hintergrunddienst-/Leerlauf-Pollschleife. Original-Website kann eigene Netzwerkverbindungen unterhalten.
- CI-Debugsignaturen können abweichen: vor nötiger Neuinstallation Daten/Modelle sichern; Deinstallation löscht lokale Daten. Dauerhafte private Signaturverwaltung noch offen. APKs/Schlüssel nicht committen.

Zuerst Pixel-Abnahme gemäß TESTANLEITUNG.md, besonders Login/WebView → STT → Lumo → Skill → TTS,
Bestätigung/Abbruch/Hintergrund und deaktivierter Modus. M0–M7 nicht insgesamt abgenommen.
Persönlichkeit: Situationen + echte Slots via PersonaPack. Neuer Code unter …/iris/, kleine Dicio-
Eingriffe mit „Iris:“ markieren. Lizenzen/Originalquellen/Testtools erhalten, keine APKs/Schlüssel
committen, main nicht ändern. Keine Arbeit in AI Usage/Kiyori. Details: HANDOFF.md,
docs/LUMO_INTEGRATION.md, reports/LUMO_VERIFICATION.md. Frühere widersprüchliche Stände:
docs/history/STATE_BEFORE_LUMO.md; frühere APK nicht als aktuelle Lumo-Fassung ausgeben.


## Historisch: HANDOFF.md

# Übergabe: direktes Lumo mit nativen Iris-Tools (03.11.2026)

App-Commit `7c8f6c5c2e565da80580fa703eddf92475d4f153`, Branch `codex/iris-lumo-tools`, Basis `codex/iris-shortcuts-music`; main unverändert.
[GitHub-Testrelease](https://github.com/madebycli/Iris/releases/tag/iris-test-8-7c8f6c5c) · [APK](https://github.com/madebycli/Iris/releases/download/iris-test-8-7c8f6c5c/iris-test-arm64.apk) · [CI](https://github.com/madebycli/Iris/actions/runs/41615033694) · [PR #7](https://github.com/madebycli/Iris/pull/7)
SHA-256 `3870e9177322ce02b4b289ca0c6e3f7893268a321e0be84bca56f2c07db1769e`, 218497533 Bytes, ARM64, minSdk28/targetSdk36, Paket `app.iris.assistant.debug`.

Optionaler direkter Lumo-Webclient von Proton mit nativen Iris-/Dicio-Funktionsaufrufen.
Kein zusätzlicher Server, keine Early-Access-API, kein API-Key. Marmalade STT/TTS bleiben lokal;
klassische Bedienung ohne Cloud bleibt Standard. Zehn Einstellungsbereiche, Setup maximal sieben
Schritte mit Restzähler, keine Tastatur-/Systemrollen-Einrichtung. Alle Testwerkzeuge erhalten.

## Tatsächlich geprüft

**713 JVM-Tests, 0 Fehler, 0 übersprungen**; Gesamt-APK-Build und AndroidTest-Kotlin erfolgreich.
23 echte Offline-Chromium-Fixtures/0 Fehler. Drei tatsächliche Lumo-Webclient-Fragen gültig,
davon zwei native `iris_skill`-Aufrufe; im Browser ausdrücklich keine Android-Aktion ausgeführt.
Native Host-ICU: 86 echte Muster/5 Unicodefälle und negative Kontrolle, ein Rust-Hosttest;
ARM64-JNI/API28 gebaut, APK-Signatur/16-KB-ZIP-Ausrichtung geprüft. Alle acht öffentlichen Release-
Assets vollständig gelesen, Größen/GitHub-Digests/SHA256SUMS geprüft. **Keine Android-/Pixel-/
Login-/Audio-/Provider-Geräteabnahme**. Browsererfolg bestätigt keine reale OS-Aktion.

## Lumo-Einstiege

- `iris/lumo/LumoProtocol.kt`: strenges Protokoll, Skill-Scope, Prompts, Ergebnisredaktion, Bestätigungsregeln.
- `LumoPlanner.kt`: höchstens eine Formatkorrektur vor lokaler Ausführung; UUID pro Anfrage.
- `LumoSession.kt`: foreground WebView, reale Client-Tools/Callbacks, Abbruch, begrenzte aktive Beobachtung.
- `LumoPreferences.kt`: Cloud standardmäßig aus; Revision entwertet alte Vorschau nach Ausschalten.
- Assets `iris-lumo-native.js` und `iris-lumo.js`: originales Client-SDK/Composer, keine Auth-Extraktion.
- `ui/IrisLumoSettings.kt`: gemeinsamer Datenhinweis, normale Websitzung, Modellwahl/Verbindungstest.
- `SkillEvaluator`: Lumo zuerst außerhalb lokaler Dialoge, Scope vor Prepare/Handler, Originalrechte/-ausgaben.
- Testtools: `tools/dev/test-lumo-adapter.cjs` (23 Offline-Fixtures), `probe-lumo-live.cjs --live` (bewusst echte Cloudfragen); keine Live-Cloudtests in CI. Playwright1.62.1+Chromium nötig.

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
- `iris/agent/PersonaPack.kt`: Situationen+geprüfte echte Werte; importierte Antwortdaten und kontrollierte Lumo-Reply-Hülle.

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


## Grenzen und nächste Schritte

- Pro Nutzerturn eine Iris-Funktion; keine fertige native Datei-/Bild-/Projektintegration und kein autonomer Mehrschritt-Agent. Der Webclient-Vertrag kann sich bei Proton ändern.
- Google Clock: nur nächste tatsächliche Uhrzeit-Vorkommnis über öffentliche API. Keine beliebigen einmaligen Daten oder vollständige Fremd-Weckerliste. „Bestätigt“ nur aus tatsächlichem Android-Status.
- Bestehende Dicio-Timer bleiben prozessgebunden. Keine Zuverlässigkeitszusage nach Prozessende.
- Wetter ausschließlich echte Breezy-/Gadgetbridge-Daten; Orte dort speichern/aktualisieren/weitergeben. Kein eigener Wetterdienst/Geocoder, keine erfundenen Werte.
- Kalender-, Kontakt- und Benachrichtigungsinhalte werden nicht als Cloud-Toolresultate übertragen. Eingaben mit Namen gehen bei aktiviertem Lumo an Proton; andere kurze lokale Ergebnisse können als Callback und späterer Kontext übertragen werden.
- Öffentliche App-/Web-/CREATE_SHORTCUT-Verknüpfungen; private dynamische Launcher-Shortcuts nicht allgemein zugänglich. WLAN/Daten/Flugmodus öffnen Systemeinstellungen, keine privilegierten Toggles.
- Tasks.org/Notizen/persistente Timer/WhatsApp-RemoteInput/mehrstufige Automationen/Extension-Updates und private Usage/Kiyori/Untis-Daten bleiben offen. AI Usage/Kiyori nicht geändert.
- Keine gemessenen Pixel-Latenz-/RAM-/Akkuwerte oder NPU-Zusage. Website nur bei aktivem Cloudmodus und geöffneter App; keine eigene Hintergrunddienst-/Leerlauf-Pollschleife. Original-Website kann eigene Netzwerkverbindungen unterhalten.
- CI-Debugsignaturen können abweichen: vor nötiger Neuinstallation Daten/Modelle sichern; Deinstallation löscht lokale Daten. Dauerhafte private Signaturverwaltung noch offen. APKs/Schlüssel nicht committen.

Zuerst Pixel-Abnahme gemäß TESTANLEITUNG.md; Browserfixtures ersetzen keine Android-WebView-/Login-
Tests. Danach bestehender Ausbauplan. Vertrag docs/LUMO_INTEGRATION.md und Prüfung
reports/LUMO_VERIFICATION.md. M0–M7 bleiben teilweise offen.

GitHub-Veröffentlichung: `.github/workflows/test-apk.yml`, Push nach `codex/apk-release-workflow`.
Doku-Commits mit [skip ci] vermeiden neue APKs. Workflow-Änderungen benötigen das passende Quell-Tag
vor Publish mit autorisierten Git-Rechten; sonst POST/releases403. Run8: Tag iris-test-8-7c8f6c5c
vorab angelegt, dann Actions-Release. Keine Schlüssel/Token ins Repo; kein Merge nach main.
Historischer Vorgänger: docs/history/STATE_BEFORE_LUMO.md.


## Historisch: IMPLEMENTATION_STATUS.md

# Tatsächlicher Stand: Iris mit optionalem Lumo (03.11.2026)

App-Commit `7c8f6c5c2e565da80580fa703eddf92475d4f153`, Branch `codex/iris-lumo-tools`, Basis `codex/iris-shortcuts-music`; main unverändert.
[GitHub-Testrelease](https://github.com/madebycli/Iris/releases/tag/iris-test-8-7c8f6c5c) · [APK](https://github.com/madebycli/Iris/releases/download/iris-test-8-7c8f6c5c/iris-test-arm64.apk) · [CI](https://github.com/madebycli/Iris/actions/runs/41615033694) · [PR #7](https://github.com/madebycli/Iris/pull/7)
SHA-256 `3870e9177322ce02b4b289ca0c6e3f7893268a321e0be84bca56f2c07db1769e`, 218497533 Bytes, ARM64, minSdk28/targetSdk36, Paket `app.iris.assistant.debug`.

Optionaler direkter Lumo-Webclient von Proton mit nativen Iris-/Dicio-Funktionsaufrufen.
Kein zusätzlicher Server, keine Early-Access-API, kein API-Key. Marmalade STT/TTS bleiben lokal;
klassische Bedienung ohne Cloud bleibt Standard. Zehn Einstellungsbereiche, Setup maximal sieben
Schritte mit Restzähler, keine Tastatur-/Systemrollen-Einrichtung. Alle Testwerkzeuge erhalten.

## Geprüft

**713 JVM-Tests, 0 Fehler, 0 übersprungen**; Gesamt-APK-Build und AndroidTest-Kotlin erfolgreich.
23 echte Offline-Chromium-Fixtures/0 Fehler. Drei tatsächliche Lumo-Webclient-Fragen gültig,
davon zwei native `iris_skill`-Aufrufe; im Browser ausdrücklich keine Android-Aktion ausgeführt.
Native Host-ICU: 86 echte Muster/5 Unicodefälle und negative Kontrolle, ein Rust-Hosttest;
ARM64-JNI/API28 gebaut, APK-Signatur/16-KB-ZIP-Ausrichtung geprüft. Alle acht öffentlichen Release-
Assets vollständig gelesen, Größen/GitHub-Digests/SHA256SUMS geprüft. **Keine Android-/Pixel-/
Login-/Audio-/Provider-Geräteabnahme**. Browsererfolg bestätigt keine reale OS-Aktion.

## Lumo

Normaler Webclient und native Client-Tools implementiert; zwei echte synthetische native Callbacks
und eine Zeitrückfrage erhalten. Eine Iris-Funktion pro Turn, erlaubte Skills dynamisch, Scope vor
Android-Aufruf, lokale Bestätigungen/Ergebnisredaktion und Abbruch. Ältere WebViews: strenges JSON.
KI / Lumo in gemeinsamer Navigation. Keine Pixel-/Kontologin-/STT→Lumo→Android→TTS-Abnahme.

## Eingebaut

| Bereich | Stand | Geräteabnahme |
|---|---|---|
| Einheitliche Oberfläche | Marmalade-NavHost/Theme, Sprachchat/Live-Text/Mikrofon, zehn Settings-Bereiche | offen |
| Einrichtung | bis sieben Schritte, nur Mikrofon/Modelle/Stimme/Test, keine Tastatur-/Systemrollen | offen |
| Verstehen/Dialog | DE/EN Slots, Hülle/kleine Wortfehler, Dicio-Fallback; Y-A/Yeah/Ordinalwahl, lazy 5min Kontext | Korpus grün, reale STT-Fehler offen |
| Wetter | ausschließlich echte Breezy/Gadgetbridge-Daten für Tag/Stunde/Zeitraum, sprechbare Gradwerte | Breezy-Roundtrip offen |
| Alltagsfunktionen | sieben Suchanbieter/Weblinks, Rechner, echte Akku-/MediaSession-/Benachrichtigungsdaten | Rechte und Anbieter am Gerät prüfen |
| Kalender | reale Provider-Lesung, Rückfragen/Kalenderwahl/Entwurf/Ja/Schreibrecht/Rücklesen | echter Provider noch nicht geprüft |
| Wecker/Timer | Google-Clock-Übergabe/nächsterAlarm; benannte alte Timer | Sperre/Neustart/Datumgrenzen prüfen |
| Musikerkennung | sichtbare 8s-Aufnahme → lokaler GPL-Fingerprint → optional Shazam → echte Trackkarte/Cover/Suchlinks | kein Song-/Audio-/JNI-Gerätetest |
| Eigene Aktionen | Dateneditor für App/Web/öffentlichen Shortcut, Varianten/Logos/Bestätigung | installierte Reader-Apps prüfen |
| Android-Einstellungen | Panels, echte verfügbare WiFi/Airplane/BatterySaver-Werte | OS-/OEM-Auflösung offen |
| Leerlauf | kein neuer Dienst/Worker, Musik/Cloud-Anfrage beim Verlassen abgebrochen; keine Vorladung | Akku-/Speichermessung offen |


## Offene Grenzen

- Pro Nutzerturn eine Iris-Funktion; keine fertige native Datei-/Bild-/Projektintegration und kein autonomer Mehrschritt-Agent. Der Webclient-Vertrag kann sich bei Proton ändern.
- Google Clock: nur nächste tatsächliche Uhrzeit-Vorkommnis über öffentliche API. Keine beliebigen einmaligen Daten oder vollständige Fremd-Weckerliste. „Bestätigt“ nur aus tatsächlichem Android-Status.
- Bestehende Dicio-Timer bleiben prozessgebunden. Keine Zuverlässigkeitszusage nach Prozessende.
- Wetter ausschließlich echte Breezy-/Gadgetbridge-Daten; Orte dort speichern/aktualisieren/weitergeben. Kein eigener Wetterdienst/Geocoder, keine erfundenen Werte.
- Kalender-, Kontakt- und Benachrichtigungsinhalte werden nicht als Cloud-Toolresultate übertragen. Eingaben mit Namen gehen bei aktiviertem Lumo an Proton; andere kurze lokale Ergebnisse können als Callback und späterer Kontext übertragen werden.
- Öffentliche App-/Web-/CREATE_SHORTCUT-Verknüpfungen; private dynamische Launcher-Shortcuts nicht allgemein zugänglich. WLAN/Daten/Flugmodus öffnen Systemeinstellungen, keine privilegierten Toggles.
- Tasks.org/Notizen/persistente Timer/WhatsApp-RemoteInput/mehrstufige Automationen/Extension-Updates und private Usage/Kiyori/Untis-Daten bleiben offen. AI Usage/Kiyori nicht geändert.
- Keine gemessenen Pixel-Latenz-/RAM-/Akkuwerte oder NPU-Zusage. Website nur bei aktivem Cloudmodus und geöffneter App; keine eigene Hintergrunddienst-/Leerlauf-Pollschleife. Original-Website kann eigene Netzwerkverbindungen unterhalten.
- CI-Debugsignaturen können abweichen: vor nötiger Neuinstallation Daten/Modelle sichern; Deinstallation löscht lokale Daten. Dauerhafte private Signaturverwaltung noch offen. APKs/Schlüssel nicht committen.

[Verifikation](reports/LUMO_VERIFICATION.md), [Übergabe](HANDOFF.md), [Tests](TESTANLEITUNG.md),
[Ausbauplan](docs/roadmap/IRIS_EXPANSION.md). M0–M7 nicht insgesamt fertig. Frühere No-LLM-Stände
sind historisch: [Archiv](docs/history/STATE_BEFORE_LUMO.md).


## Historisch: README.md

# Iris – Sprachassistent für Android

Optionaler direkter Lumo-Webclient von Proton mit nativen Iris-/Dicio-Funktionsaufrufen.
Kein zusätzlicher Server, keine Early-Access-API, kein API-Key. Marmalade STT/TTS bleiben lokal;
klassische Bedienung ohne Cloud bleibt Standard. Zehn Einstellungsbereiche, Setup maximal sieben
Schritte mit Restzähler, keine Tastatur-/Systemrollen-Einrichtung. Alle Testwerkzeuge erhalten.

[GitHub-Testrelease](https://github.com/madebycli/Iris/releases/tag/iris-test-8-7c8f6c5c) · [APK](https://github.com/madebycli/Iris/releases/download/iris-test-8-7c8f6c5c/iris-test-arm64.apk) · [CI](https://github.com/madebycli/Iris/actions/runs/41615033694) · [PR #7](https://github.com/madebycli/Iris/pull/7)

Eine App aus Dicio, Marmalade STT und Marmalade TTS für Pixel 9 / GrapheneOS ohne verpflichtende
Google-Dienste. Neu: **STT → optional Lumo → echte Iris-/Dicio-Funktion → Marmalade TTS**.
Lumo läuft über den normalen eingebetteten Proton-Webclient. Anmeldung/Gastzugang, Modellwahl und
Kontingente bleiben bei Proton; keine Sitzungsdaten exportieren. Die Online-Nutzung ist freiwillig.

## Starten

1. APK unter Assets herunterladen, installieren und Mikrofon/STT-Modell/TTS-Stimme einrichten.
2. Einstellungen → KI / Lumo → Datenhinweis bestätigen → Lumo aktivieren und verbinden.
3. Normalen Gast-/Anmeldeweg und verfügbares Modell wählen, „Zum Iris-Sprachchat“ drücken.
4. Erst tippen, dann sprechen: Uhrzeit; Wetter morgen Paris (echte Breezy-Daten nötig); Wecker mit konkreter Zeit und lokaler Bestätigung. Cloud ausschalten für den klassischen Modus.

## Enthalten

- Gemeinsamer Sprachchat/Live-Transkript/Verlauf, ein NavHost/Theme, zehn Settings-Bereiche.
- Kurze Modell-/Stimmeneinrichtung mit maximal sieben Seiten; keine Tastatur-/externen Sprachrollen.
- Dicio-Skills und Iris-Adapter: Uhrzeit, Wecker/Timer, Wetter aus Breezy, Rechner, Web/Suchanbieter,
  App-Start, Medien, Benachrichtigungen, Taschenlampe, Batterie und Kalender mit Entwurfsbestätigung.
- Kontextgebundene Ja/Yeah/Y-A-/Ordinalwahl und DE/EN-Regeln; Lumo kann strukturierte Skill-Anfragen
  stellen. Scope, Android-Rechte und Bestätigungen werden lokal geprüft, Ergebnisse lokal gesprochen.
- Eigene App-/Web-/öffentliche Shortcut-Sprachaktionen, Android-Panels und optionale Shazam-kompatible
  Musikerkennung mit Cover und Musik-App-Suchlinks. Aufnahme sichtbar, Online-Abgleich nur nach Zustimmung.
- Kein neuer Hintergrunddienst/Wakeword/Keepalive. Lumo-Website pausiert beim Verlassen der App.

## Tatsächlich geprüft

**713 JVM-Tests, 0 Fehler, 0 übersprungen**; Gesamt-APK-Build und AndroidTest-Kotlin erfolgreich.
23 echte Offline-Chromium-Fixtures/0 Fehler. Drei tatsächliche Lumo-Webclient-Fragen gültig,
davon zwei native `iris_skill`-Aufrufe; im Browser ausdrücklich keine Android-Aktion ausgeführt.
Native Host-ICU: 86 echte Muster/5 Unicodefälle und negative Kontrolle, ein Rust-Hosttest;
ARM64-JNI/API28 gebaut, APK-Signatur/16-KB-ZIP-Ausrichtung geprüft. Alle acht öffentlichen Release-
Assets vollständig gelesen, Größen/GitHub-Digests/SHA256SUMS geprüft. **Keine Android-/Pixel-/
Login-/Audio-/Provider-Geräteabnahme**. Browsererfolg bestätigt keine reale OS-Aktion.

## Grenzen

- Pro Nutzerturn eine Iris-Funktion; keine fertige native Datei-/Bild-/Projektintegration und kein autonomer Mehrschritt-Agent. Der Webclient-Vertrag kann sich bei Proton ändern.
- Google Clock: nur nächste tatsächliche Uhrzeit-Vorkommnis über öffentliche API. Keine beliebigen einmaligen Daten oder vollständige Fremd-Weckerliste. „Bestätigt“ nur aus tatsächlichem Android-Status.
- Bestehende Dicio-Timer bleiben prozessgebunden. Keine Zuverlässigkeitszusage nach Prozessende.
- Wetter ausschließlich echte Breezy-/Gadgetbridge-Daten; Orte dort speichern/aktualisieren/weitergeben. Kein eigener Wetterdienst/Geocoder, keine erfundenen Werte.
- Kalender-, Kontakt- und Benachrichtigungsinhalte werden nicht als Cloud-Toolresultate übertragen. Eingaben mit Namen gehen bei aktiviertem Lumo an Proton; andere kurze lokale Ergebnisse können als Callback und späterer Kontext übertragen werden.
- Öffentliche App-/Web-/CREATE_SHORTCUT-Verknüpfungen; private dynamische Launcher-Shortcuts nicht allgemein zugänglich. WLAN/Daten/Flugmodus öffnen Systemeinstellungen, keine privilegierten Toggles.
- Tasks.org/Notizen/persistente Timer/WhatsApp-RemoteInput/mehrstufige Automationen/Extension-Updates und private Usage/Kiyori/Untis-Daten bleiben offen. AI Usage/Kiyori nicht geändert.
- Keine gemessenen Pixel-Latenz-/RAM-/Akkuwerte oder NPU-Zusage. Website nur bei aktivem Cloudmodus und geöffneter App; keine eigene Hintergrunddienst-/Leerlauf-Pollschleife. Original-Website kann eigene Netzwerkverbindungen unterhalten.
- CI-Debugsignaturen können abweichen: vor nötiger Neuinstallation Daten/Modelle sichern; Deinstallation löscht lokale Daten. Dauerhafte private Signaturverwaltung noch offen. APKs/Schlüssel nicht committen.

## Weiterarbeiten und testen

[Einrichtung/Pixel-Tests](TESTANLEITUNG.md) · [Prüfbericht](reports/LUMO_VERIFICATION.md) ·
[Lumo-Vertrag](docs/LUMO_INTEGRATION.md) · [Download/Prüfsumme](artifacts/README.md) ·
[Funktionsübersicht](docs/CAPABILITIES.md) · [Plan](PLAN.md) ·
[Status](IMPLEMENTATION_STATUS.md) · [Übergabe/Build](HANDOFF.md) ·
[Ausbauplan](docs/roadmap/IRIS_EXPANSION.md).

JDK21+17, SDK36/NDK26.3/CMake3.22.1 und Rust1.95: `tools/dev/build-music-fingerprint.sh`, dann
`cd dicio && ./gradlew :app:testDebugUnitTest :app:assembleDebug --no-daemon`.
Modelle/Stimmen werden über die eingebetteten Marmalade-Seiten verwaltet. Quellen/Testwerkzeuge,
`ai-disabled/` und `tools/llm-eval/` bleiben erhalten. Alte lokale LLM-Messungen sind historisch.
Gesamtwerk GPL-3.0, bestehende Lizenzen bleiben erhalten: [UPSTREAMS.md](UPSTREAMS.md).
Historischer Vorgänger ohne Lumo: [Archiv](docs/history/STATE_BEFORE_LUMO.md).


## Historisch: artifacts/README.md

# Aktuelle Test-APK: direktes Lumo in Iris

App-Commit `7c8f6c5c2e565da80580fa703eddf92475d4f153`, Branch `codex/iris-lumo-tools`, Basis `codex/iris-shortcuts-music`; main unverändert.
[GitHub-Testrelease](https://github.com/madebycli/Iris/releases/tag/iris-test-8-7c8f6c5c) · [APK](https://github.com/madebycli/Iris/releases/download/iris-test-8-7c8f6c5c/iris-test-arm64.apk) · [CI](https://github.com/madebycli/Iris/actions/runs/41615033694) · [PR #7](https://github.com/madebycli/Iris/pull/7)
SHA-256 `3870e9177322ce02b4b289ca0c6e3f7893268a321e0be84bca56f2c07db1769e`, 218497533 Bytes, ARM64, minSdk28/targetSdk36, Paket `app.iris.assistant.debug`.

**713 JVM-Tests, 0 Fehler, 0 übersprungen**; Gesamt-APK-Build und AndroidTest-Kotlin erfolgreich.
23 echte Offline-Chromium-Fixtures/0 Fehler. Drei tatsächliche Lumo-Webclient-Fragen gültig,
davon zwei native `iris_skill`-Aufrufe; im Browser ausdrücklich keine Android-Aktion ausgeführt.
Native Host-ICU: 86 echte Muster/5 Unicodefälle und negative Kontrolle, ein Rust-Hosttest;
ARM64-JNI/API28 gebaut, APK-Signatur/16-KB-ZIP-Ausrichtung geprüft. Alle acht öffentlichen Release-
Assets vollständig gelesen, Größen/GitHub-Digests/SHA256SUMS geprüft. **Keine Android-/Pixel-/
Login-/Audio-/Provider-Geräteabnahme**. Browsererfolg bestätigt keine reale OS-Aktion.

Keine APKs/Schlüssel in Git. Acht öffentliche Release-Assets mit APK, SHA256SUMS und tatsächlichen
Prüfberichten. [Download/Installation](../docs/GITHUB_DOWNLOAD.md), [Pixel-Testanleitung](../TESTANLEITUNG.md),
[Lumo-Verifikation](../reports/LUMO_VERIFICATION.md). CI-Signaturen können sich unterscheiden;
Neuinstallation löscht App-Daten/Modelle. Alte Builds/Hashes nur historisch:
[Archiv](../docs/history/STATE_BEFORE_LUMO.md).


## Historisch: docs/GITHUB_DOWNLOAD.md

# Iris über GitHub herunterladen

App-Commit `7c8f6c5c2e565da80580fa703eddf92475d4f153`, Branch `codex/iris-lumo-tools`, Basis `codex/iris-shortcuts-music`; main unverändert.
[GitHub-Testrelease](https://github.com/madebycli/Iris/releases/tag/iris-test-8-7c8f6c5c) · [APK](https://github.com/madebycli/Iris/releases/download/iris-test-8-7c8f6c5c/iris-test-arm64.apk) · [CI](https://github.com/madebycli/Iris/actions/runs/41615033694) · [PR #7](https://github.com/madebycli/Iris/pull/7)
SHA-256 `3870e9177322ce02b4b289ca0c6e3f7893268a321e0be84bca56f2c07db1769e`, 218497533 Bytes, ARM64, minSdk28/targetSdk36, Paket `app.iris.assistant.debug`.

Auf der Release-Seite **Assets → iris-test-arm64.apk** auswählen. Eine APK, keine separaten
Dicio-/Marmalade-Installationen. Android kann für den Browser „Unbekannte Apps installieren“ verlangen.
Bei Signaturkonflikt Daten/Modelle sichern; nötige Deinstallation löscht lokale Daten. Dauerhafte
private Signaturverwaltung ist noch offen; APK/Schlüssel nicht in Git.

Mikrofon erlauben, STT-Modell installieren, TTS-Modell/Stimme wählen/testen. Maximal sieben Seiten,
keine Tastatur-/Systemrollen. Zehn Settings-Bereiche. Optional KI / Lumo aktivieren, normalen Gast-/
Loginweg und verfügbares Modell wählen, „Zum Iris-Sprachchat“. Kein API-Key/Server/zweite App nötig.
Netzwerkrecht für Lumo erlauben; klassischer Modus funktioniert weiterhin ohne Cloud. Wetter nur
Breezy/Gadgetbridge, neue Wecker über installierte Google Clock. Rechte für Kontakte/Kalender/
Benachrichtigungen werden für die jeweilige Fähigkeit geführt.

**713 JVM-Tests, 0 Fehler, 0 übersprungen**; Gesamt-APK-Build und AndroidTest-Kotlin erfolgreich.
23 echte Offline-Chromium-Fixtures/0 Fehler. Drei tatsächliche Lumo-Webclient-Fragen gültig,
davon zwei native `iris_skill`-Aufrufe; im Browser ausdrücklich keine Android-Aktion ausgeführt.
Native Host-ICU: 86 echte Muster/5 Unicodefälle und negative Kontrolle, ein Rust-Hosttest;
ARM64-JNI/API28 gebaut, APK-Signatur/16-KB-ZIP-Ausrichtung geprüft. Alle acht öffentlichen Release-
Assets vollständig gelesen, Größen/GitHub-Digests/SHA256SUMS geprüft. **Keine Android-/Pixel-/
Login-/Audio-/Provider-Geräteabnahme**. Browsererfolg bestätigt keine reale OS-Aktion.

[Pixel-Anleitung](../TESTANLEITUNG.md), [Lumo-Vertrag](LUMO_INTEGRATION.md),
[Funktionsgrenzen](../IMPLEMENTATION_STATUS.md). Pro Turn eine Iris-Funktion, bestehende Clock-/
Timer-Grenzen bleiben; keine Zusage vollständiger Funktionen oder zuverlässiger Alarme ohne Gerätetest.
