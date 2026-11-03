# Aktueller Ausbau: Hybrid-Routing und Gast-Wiederanlauf (03.11.2026)

Nutzer bestätigt APK11 größtenteils funktionsfähig. Neuer Branch codex/iris-hybrid-sessions. Lokale
Iris-/Dicio-Funktionen vor Cloud (Standard), einmalige Regeln und kurze Folgeprompts. Modell-/Modus-
wunsch speichern, nach Refresh tatsächlich prüfen. Automatische Gast-Webdaten-Bereinigung an der
20-Anfragen-Kontextgrenze und nach erkanntem Limit; Aktivierung/Modellwunsch erhalten. Providerlimit
samt Tag bleibt über Webdaten-Löschen/Prozessneustart gespeichert. Keine Anfragenserie bei Limit;
normaler Verfügbarkeitsversuch beim Öffnen an einem folgenden Tag. Angemeldete Konten nicht automatisch
abmelden. Manuelles Löschen schaltet Lumo nicht mehr aus. Details: reports/LUMO_HYBRID_SESSIONS.md.
39 Browser-Fixtures und acht Request-Lifecycle-Fälle grün; vollständiger Build/754 Tests/APK folgen.
Kein eigener Geräte-/Tageswechseltest. Unten verlinkte APK11 ist der Vorgänger dieses Ausbaus.

# Tatsächlicher Stand: Iris mit optionalem Lumo (03.11.2026)

Der zweite Nutzerlog von Release10 zeigt einen bereiten Webclient, aber keinen Sendebeginn.
Konkrete Ursache reproduziert: `cancel()` in `supervisorScope` wählte `CoroutineScope.cancel`
statt der gleichnamigen LumoSession-Methode. Die neue Anfrage brach sich vor dem Senden selbst ab.
Der gemeinsame Produktions-RequestRunner für Chat und Verbindungstest stoppt jetzt gezielt den
vorherigen Worker, wartet auf Cleanup und startet den neuen Auftrag. Status und Aufrufer bleiben
korrekt getrennt; Owner-Schließen verhindert einen späteren Sendebeginn. Kein neuer Server/Dienst
oder neue Berechtigung. Die früheren Browsertests deckten diese Kotlin-Aufrufstelle nicht ab.
Die Korrektur ist durch echte Kotlin-Regressionen und Gesamtbuild geprüft; **auf dem Pixel ist der
vollständige STT → Lumo → Skill → TTS-Ablauf weiterhin nicht bestätigt**.

App-Commit `d1d4b7ebd49123ced9f636d3055839b4ed7b5c31`, Branch `codex/iris-lumo-request-cancel`, Basis `codex/iris-lumo-webview-fixes`; main unverändert.
[GitHub-Testrelease](https://github.com/madebycli/Iris/releases/tag/iris-test-11-d1d4b7eb) · [APK](https://github.com/madebycli/Iris/releases/download/iris-test-11-d1d4b7eb/iris-test-arm64.apk) · [CI](https://github.com/madebycli/Iris/actions/runs/41633804939) · [PR #9](https://github.com/madebycli/Iris/pull/9)
SHA-256 `d4ff0dd679eae296fc4aebbbebc3234b72cc4b46769104e7ac4e575b40bab696`, 218547381 Bytes, ARM64, minSdk28/targetSdk36, Paket `app.iris.assistant.debug`.

Optionaler direkter Lumo-Webclient von Proton mit nativen Iris-/Dicio-Funktionsaufrufen.
Kein zusätzlicher Server, keine Early-Access-API, kein API-Key. Marmalade STT/TTS bleiben lokal;
klassische Bedienung ohne Cloud bleibt Standard. Zehn Einstellungsbereiche, Setup maximal sieben
Schritte mit Restzähler, keine Tastatur-/Systemrollen-Einrichtung. Alle Testwerkzeuge erhalten.

## Geprüft

**728 JVM-Tests, 0 Fehler, 0 übersprungen**, Gesamt-APK-Build und AndroidTest-Kotlin erfolgreich.
Darin acht neue Request-Lifecycle-Fälle einschließlich Reproduktion des alten Fehlers; dieselben
acht Fälle zusätzlich per Kotlin-CLI gegen den Produktionsrunner ausgeführt, kein zusätzlicher
separater Testsatz. 31 Offline-Chromium-Fixtures/0 Fehler. ICU86 Muster/5 Unicodefälle/negative
Kontrolle, ein Rust-Hosttest, ARM64/JNI/API28 und APK-Signatur/16-KB-ZIP geprüft. Alle zehn öffentlichen
Release-Assets vollständig gelesen; Größen/GitHub-Digests/SHA256SUMS stimmen. **Kein eigener Pixel-/
Android-End-to-End-/Login-/Audio-Gerätetest dieser Korrektur; keine neue Live-Cloudanfrage in dieser
Sitzung.** Frühere Browser-Liveberichte sind ausdrücklich historische Referenzen.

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

[Verifikation](reports/LUMO_REQUEST_CANCELLATION.md), [Übergabe](HANDOFF.md), [Tests](TESTANLEITUNG.md),
[Ausbauplan](docs/roadmap/IRIS_EXPANSION.md). M0–M7 nicht insgesamt fertig. Frühere No-LLM-Stände
sind historisch: [Archiv](docs/history/STATE_BEFORE_LUMO_REQUEST_FIX.md).
