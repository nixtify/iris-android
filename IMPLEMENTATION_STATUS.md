# Aktuell: Ursache für Lumo-Sendeabbruch reproduziert (03.11.2026)

Release10: Nutzer meldet erneut fehlgeschlagenen Verbindungstest. Neues Log zeigt bereite Website,
aber keinen Sendebeginn. Kotlin-Negativkontrolle bestätigt: unqualifiziertes cancel() in supervisorScope
bricht den neuen Auftrag ab, statt den vorherigen Lumo-Worker zu stoppen. Gemeinsamer Produktions-
RequestRunner ersetzt diesen Pfad. Acht echte Kotlin-Lifecycle-Tests und31 Browser-Fixtures grün;
vollständiger Android-Build/JVM-Suite und neue APK folgen über GitHub. Kein eigener Pixel-Test.
Details: reports/LUMO_REQUEST_CANCELLATION.md. Die unten verlinkte APK10 ist der fehlerhafte Vorgänger.

# Tatsächlicher Stand: Iris mit optionalem Lumo (03.11.2026)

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

## Geprüft

**720 JVM-Tests, 0 Fehler, 0 übersprungen**, Gesamt-APK-Build und AndroidTest-Kotlin erfolgreich.
31 Offline-Chromium-Fixtures/0 Fehler. Mobile Browseremulation: drei echte synthetische Lumo-Fragen
beantwortet (Text, Zeit-/Wetter-Tool), Anbieter-Auswahlsperre korrekt erkannt; vier gültige Fälle.
Keine Android-Aktion ausgeführt. ICU86 echte Muster/5 Unicodefälle/negative Kontrolle, ein Rust-
Hosttest, ARM64/JNI/API28, APK-Signatur/16-KB-ZIP geprüft. Alle neun öffentlichen Release-Assets
vollständig gelesen, Größen/GitHub-Digests/SHA256SUMS stimmen. **Kein eigener Pixel-/Login-/WebView-/
Mikrofon-/TTS-/Provider-Gerätetest.** Browsererfolg beweist keine erfolgreiche Android-Aktion.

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

[Verifikation](reports/LUMO_WEBVIEW_FIXES.md), [Übergabe](HANDOFF.md), [Tests](TESTANLEITUNG.md),
[Ausbauplan](docs/roadmap/IRIS_EXPANSION.md). M0–M7 nicht insgesamt fertig. Frühere No-LLM-Stände
sind historisch: [Archiv](docs/history/STATE_BEFORE_LUMO_WEBVIEW_FIXES.md).
