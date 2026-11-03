# Aktueller Nachtrag: Lumo nach dem Nutzer-Gerätetest (03.11.2026)

Neuer Branch `codex/iris-lumo-webview-fixes` von `codex/iris-lumo-tools`. Der Nutzer meldet für
Release8 keine Antwort und verdeckte Web-Bedienelemente. Keine bestätigte Ursache aus dem Log;
kein eigener Pixel-Test. Korrekturen: normal gerenderter begrenzter Browser hinter dem nativen Chat,
kompakte Leiste/Home, nutzerinitiierte Pop-ups, direkte Proton-Anmeldeschaltfläche, native Modell-/
Moduswahl nach tatsächlicher Freigabe und Zustandsrücklesung. Im aktuellen Gasttest beides gesperrt.
Sichtbare Wartezeit, Provider-/Limitfehler und bereinigte `IrisLumo`-Diagnose. Kein neuer Server/API.

720 JVM-Tests/0 Fehler, AndroidTest kompiliert, 31 Offline-Browser-Fixtures grün. Mobile Browser-
emulation: drei echte Antworten (Verbindungstext, Zeit/Wetter als native Tools), Anbieter-Sperre
korrekt erkannt; insgesamt vier gültige Prüffälle. Keine Android-Ausführung/Login-Abnahme. Bericht:
`reports/LUMO_WEBVIEW_FIXES.md`. Neuer Gesamtbuild folgt; unten verlinkte APK8 ist der Vorgänger.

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
