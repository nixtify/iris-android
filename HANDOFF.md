# Aktuell: Ursache für Lumo-Sendeabbruch reproduziert (03.11.2026)

Release10: Nutzer meldet erneut fehlgeschlagenen Verbindungstest. Neues Log zeigt bereite Website,
aber keinen Sendebeginn. Kotlin-Negativkontrolle bestätigt: unqualifiziertes cancel() in supervisorScope
bricht den neuen Auftrag ab, statt den vorherigen Lumo-Worker zu stoppen. Gemeinsamer Produktions-
RequestRunner ersetzt diesen Pfad. Acht echte Kotlin-Lifecycle-Tests und31 Browser-Fixtures grün;
vollständiger Android-Build/JVM-Suite und neue APK folgen über GitHub. Kein eigener Pixel-Test.
Details: reports/LUMO_REQUEST_CANCELLATION.md. Die unten verlinkte APK10 ist der fehlerhafte Vorgänger.

# Übergabe: direktes Lumo mit nativen Iris-Tools (03.11.2026)

Release8 lieferte dem Nutzer am Handy keine Antwort; Login-/Modellbedienung war überlagert.
Aus dessen Log ist die genaue Ursache der fehlenden Lumo-Antwort nicht sicher bestimmbar.
Diese Fassung korrigiert die WebView-Einbettung und liefert Ablaufdiagnose für die erneute Abnahme:
normal gerenderte Website unter deckendem nativem Chat, explizite Android-/Compose-Begrenzung,
keine doppelten Insets, kompakte Toolbar/Home, nutzerinitiierte Pop-ups innerhalb von Iris.
Native Anmeldeschaltfläche öffnet direkt das echte Proton-Formular. Native Modell-/Modusknöpfe
beachten Provider-Freigabe und lesen den tatsächlichen Zustand zurück. Im beobachteten Gastzugang
ist beides gesperrt; Gast-Text-/Toolantworten funktionieren im Browser trotzdem. Sichtbare Sekunden,
Provider-/Limit-/Sendeannahmefehler und bereinigtes Debug-Log `IrisLumo`, ohne Gesprächs-/Authdaten.
Die Behebung auf dem Nutzer-Pixel ist **noch nicht bestätigt**.

App-Commit `c9b57cacead69cb58017225a92e66281201805d4`, Branch `codex/iris-lumo-webview-fixes`, Basis `codex/iris-lumo-tools`; main unverändert.
[GitHub-Testrelease](https://github.com/madebycli/Iris/releases/tag/iris-test-10-c9b57cac) · [APK](https://github.com/madebycli/Iris/releases/download/iris-test-10-c9b57cac/iris-test-arm64.apk) · [CI](https://github.com/madebycli/Iris/actions/runs/41622838039) · [PR #8](https://github.com/madebycli/Iris/pull/8)
SHA-256 `9ad4203f176846031882af4ccb89a8029d8345160a24e749b037b0d4272bdcca`, 218547381 Bytes, ARM64, minSdk28/targetSdk36, Paket `app.iris.assistant.debug`.

Optionaler direkter Lumo-Webclient von Proton mit nativen Iris-/Dicio-Funktionsaufrufen.
Kein zusätzlicher Server, keine Early-Access-API, kein API-Key. Marmalade STT/TTS bleiben lokal;
klassische Bedienung ohne Cloud bleibt Standard. Zehn Einstellungsbereiche, Setup maximal sieben
Schritte mit Restzähler, keine Tastatur-/Systemrollen-Einrichtung. Alle Testwerkzeuge erhalten.

## Tatsächlich geprüft

**720 JVM-Tests, 0 Fehler, 0 übersprungen**, Gesamt-APK-Build und AndroidTest-Kotlin erfolgreich.
31 Offline-Chromium-Fixtures/0 Fehler. Mobile Browseremulation: drei echte synthetische Lumo-Fragen
beantwortet (Text, Zeit-/Wetter-Tool), Anbieter-Auswahlsperre korrekt erkannt; vier gültige Fälle.
Keine Android-Aktion ausgeführt. ICU86 echte Muster/5 Unicodefälle/negative Kontrolle, ein Rust-
Hosttest, ARM64/JNI/API28, APK-Signatur/16-KB-ZIP geprüft. Alle neun öffentlichen Release-Assets
vollständig gelesen, Größen/GitHub-Digests/SHA256SUMS stimmen. **Kein eigener Pixel-/Login-/WebView-/
Mikrofon-/TTS-/Provider-Gerätetest.** Browsererfolg beweist keine erfolgreiche Android-Aktion.

## Lumo-Einstiege

- `iris/lumo/LumoProtocol.kt`: strenges Protokoll, Skill-Scope, Prompts, Ergebnisredaktion, Bestätigungsregeln.
- `LumoPlanner.kt`: höchstens eine Formatkorrektur vor lokaler Ausführung; UUID pro Anfrage.
- `LumoSession.kt`: foreground WebView, reale Client-Tools/Callbacks, Abbruch, begrenzte aktive Beobachtung.
- `LumoPreferences.kt`: Cloud standardmäßig aus; Revision entwertet alte Vorschau nach Ausschalten.
- Assets `iris-lumo-native.js` und `iris-lumo.js`: originales Client-SDK/Composer, keine Auth-Extraktion.
- `LumoWebState.kt`: begrenzte Provider-Freigaben und tatsächliche Zustandsbestätigung; keine freien Methoden/Modelle.
- `ui/IrisLumoHost.kt`: Android-FrameLayout/Clipping, normal gerenderte verdeckte Seite, Fokus-/Touchsperre und nutzerinitiierte Pop-ups.
- `ui/IrisLumoSettings.kt`: gemeinsamer Datenhinweis, normale Websitzung, Modellwahl/Verbindungstest.
- `SkillEvaluator`: Lumo zuerst außerhalb lokaler Dialoge, Scope vor Prepare/Handler, Originalrechte/-ausgaben.
- Testtools: `tools/dev/test-lumo-adapter.cjs` (31 Offline-Fixtures), `probe-lumo-live.cjs --live` (bewusst echte Cloudfragen); keine Live-Cloudtests in CI. Playwright1.62.1+Chromium nötig.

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
reports/LUMO_WEBVIEW_FIXES.md. M0–M7 bleiben teilweise offen.

GitHub-Veröffentlichung: `.github/workflows/test-apk.yml`, Push nach `codex/apk-release-workflow`.
Doku-Commits mit [skip ci] vermeiden neue APKs. Workflow-Änderungen benötigen das passende Quell-Tag
vor Publish mit autorisierten Git-Rechten; sonst POST/releases403. Run10: Tag iris-test-10-c9b57cac
vorab angelegt, dann Actions-Release. Mobile Probe: tools/dev/probe-lumo-mobile.cjs --live,
vier Fälle/3 echte Fragen; früherer Moduswechsel-Fehlversuch erhalten. Keine Gerätebelege ersetzen. Keine Schlüssel/Token ins Repo; kein Merge nach main.
Historischer Vorgänger: docs/history/STATE_BEFORE_LUMO_WEBVIEW_FIXES.md.
