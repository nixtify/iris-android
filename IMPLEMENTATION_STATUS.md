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
