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

# Iris – Sprachassistent für Android

Der zweite Nutzerlog von Release10 zeigt einen bereiten Webclient, aber keinen Sendebeginn.
Konkrete Ursache reproduziert: `cancel()` in `supervisorScope` wählte `CoroutineScope.cancel`
statt der gleichnamigen LumoSession-Methode. Die neue Anfrage brach sich vor dem Senden selbst ab.
Der gemeinsame Produktions-RequestRunner für Chat und Verbindungstest stoppt jetzt gezielt den
vorherigen Worker, wartet auf Cleanup und startet den neuen Auftrag. Status und Aufrufer bleiben
korrekt getrennt; Owner-Schließen verhindert einen späteren Sendebeginn. Kein neuer Server/Dienst
oder neue Berechtigung. Die früheren Browsertests deckten diese Kotlin-Aufrufstelle nicht ab.
Die Korrektur ist durch echte Kotlin-Regressionen und Gesamtbuild geprüft; **auf dem Pixel ist der
vollständige STT → Lumo → Skill → TTS-Ablauf weiterhin nicht bestätigt**.

Optionaler direkter Lumo-Webclient von Proton mit nativen Iris-/Dicio-Funktionsaufrufen.
Kein zusätzlicher Server, keine Early-Access-API, kein API-Key. Marmalade STT/TTS bleiben lokal;
klassische Bedienung ohne Cloud bleibt Standard. Zehn Einstellungsbereiche, Setup maximal sieben
Schritte mit Restzähler, keine Tastatur-/Systemrollen-Einrichtung. Alle Testwerkzeuge erhalten.

[GitHub-Testrelease](https://github.com/madebycli/Iris/releases/tag/iris-test-11-d1d4b7eb) · [APK](https://github.com/madebycli/Iris/releases/download/iris-test-11-d1d4b7eb/iris-test-arm64.apk) · [CI](https://github.com/madebycli/Iris/actions/runs/41633804939) · [PR #9](https://github.com/madebycli/Iris/pull/9)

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

**728 JVM-Tests, 0 Fehler, 0 übersprungen**, Gesamt-APK-Build und AndroidTest-Kotlin erfolgreich.
Darin acht neue Request-Lifecycle-Fälle einschließlich Reproduktion des alten Fehlers; dieselben
acht Fälle zusätzlich per Kotlin-CLI gegen den Produktionsrunner ausgeführt, kein zusätzlicher
separater Testsatz. 31 Offline-Chromium-Fixtures/0 Fehler. ICU86 Muster/5 Unicodefälle/negative
Kontrolle, ein Rust-Hosttest, ARM64/JNI/API28 und APK-Signatur/16-KB-ZIP geprüft. Alle zehn öffentlichen
Release-Assets vollständig gelesen; Größen/GitHub-Digests/SHA256SUMS stimmen. **Kein eigener Pixel-/
Android-End-to-End-/Login-/Audio-Gerätetest dieser Korrektur; keine neue Live-Cloudanfrage in dieser
Sitzung.** Frühere Browser-Liveberichte sind ausdrücklich historische Referenzen.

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

[Einrichtung/Pixel-Tests](TESTANLEITUNG.md) · [Prüfbericht](reports/LUMO_REQUEST_CANCELLATION.md) ·
[Lumo-Vertrag](docs/LUMO_INTEGRATION.md) · [Download/Prüfsumme](artifacts/README.md) ·
[Funktionsübersicht](docs/CAPABILITIES.md) · [Plan](PLAN.md) ·
[Status](IMPLEMENTATION_STATUS.md) · [Übergabe/Build](HANDOFF.md) ·
[Ausbauplan](docs/roadmap/IRIS_EXPANSION.md).

JDK21+17, SDK36/NDK26.3/CMake3.22.1 und Rust1.95: `tools/dev/build-music-fingerprint.sh`, dann
`cd dicio && ./gradlew :app:testDebugUnitTest :app:assembleDebug --no-daemon`.
Modelle/Stimmen werden über die eingebetteten Marmalade-Seiten verwaltet. Quellen/Testwerkzeuge,
`ai-disabled/` und `tools/llm-eval/` bleiben erhalten. Alte lokale LLM-Messungen sind historisch.
Gesamtwerk GPL-3.0, bestehende Lizenzen bleiben erhalten: [UPSTREAMS.md](UPSTREAMS.md).
Historischer Vorgänger ohne Lumo: [Archiv](docs/history/STATE_BEFORE_LUMO_REQUEST_FIX.md).
