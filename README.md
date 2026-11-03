# Aktuell: Ursache für Lumo-Sendeabbruch reproduziert (03.11.2026)

Release10: Nutzer meldet erneut fehlgeschlagenen Verbindungstest. Neues Log zeigt bereite Website,
aber keinen Sendebeginn. Kotlin-Negativkontrolle bestätigt: unqualifiziertes cancel() in supervisorScope
bricht den neuen Auftrag ab, statt den vorherigen Lumo-Worker zu stoppen. Gemeinsamer Produktions-
RequestRunner ersetzt diesen Pfad. Acht echte Kotlin-Lifecycle-Tests und31 Browser-Fixtures grün;
vollständiger Android-Build/JVM-Suite und neue APK folgen über GitHub. Kein eigener Pixel-Test.
Details: reports/LUMO_REQUEST_CANCELLATION.md. Die unten verlinkte APK10 ist der fehlerhafte Vorgänger.

# Iris – Sprachassistent für Android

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

Optionaler direkter Lumo-Webclient von Proton mit nativen Iris-/Dicio-Funktionsaufrufen.
Kein zusätzlicher Server, keine Early-Access-API, kein API-Key. Marmalade STT/TTS bleiben lokal;
klassische Bedienung ohne Cloud bleibt Standard. Zehn Einstellungsbereiche, Setup maximal sieben
Schritte mit Restzähler, keine Tastatur-/Systemrollen-Einrichtung. Alle Testwerkzeuge erhalten.

[GitHub-Testrelease](https://github.com/madebycli/Iris/releases/tag/iris-test-10-c9b57cac) · [APK](https://github.com/madebycli/Iris/releases/download/iris-test-10-c9b57cac/iris-test-arm64.apk) · [CI](https://github.com/madebycli/Iris/actions/runs/41622838039) · [PR #8](https://github.com/madebycli/Iris/pull/8)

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

**720 JVM-Tests, 0 Fehler, 0 übersprungen**, Gesamt-APK-Build und AndroidTest-Kotlin erfolgreich.
31 Offline-Chromium-Fixtures/0 Fehler. Mobile Browseremulation: drei echte synthetische Lumo-Fragen
beantwortet (Text, Zeit-/Wetter-Tool), Anbieter-Auswahlsperre korrekt erkannt; vier gültige Fälle.
Keine Android-Aktion ausgeführt. ICU86 echte Muster/5 Unicodefälle/negative Kontrolle, ein Rust-
Hosttest, ARM64/JNI/API28, APK-Signatur/16-KB-ZIP geprüft. Alle neun öffentlichen Release-Assets
vollständig gelesen, Größen/GitHub-Digests/SHA256SUMS stimmen. **Kein eigener Pixel-/Login-/WebView-/
Mikrofon-/TTS-/Provider-Gerätetest.** Browsererfolg beweist keine erfolgreiche Android-Aktion.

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

[Einrichtung/Pixel-Tests](TESTANLEITUNG.md) · [Prüfbericht](reports/LUMO_WEBVIEW_FIXES.md) ·
[Lumo-Vertrag](docs/LUMO_INTEGRATION.md) · [Download/Prüfsumme](artifacts/README.md) ·
[Funktionsübersicht](docs/CAPABILITIES.md) · [Plan](PLAN.md) ·
[Status](IMPLEMENTATION_STATUS.md) · [Übergabe/Build](HANDOFF.md) ·
[Ausbauplan](docs/roadmap/IRIS_EXPANSION.md).

JDK21+17, SDK36/NDK26.3/CMake3.22.1 und Rust1.95: `tools/dev/build-music-fingerprint.sh`, dann
`cd dicio && ./gradlew :app:testDebugUnitTest :app:assembleDebug --no-daemon`.
Modelle/Stimmen werden über die eingebetteten Marmalade-Seiten verwaltet. Quellen/Testwerkzeuge,
`ai-disabled/` und `tools/llm-eval/` bleiben erhalten. Alte lokale LLM-Messungen sind historisch.
Gesamtwerk GPL-3.0, bestehende Lizenzen bleiben erhalten: [UPSTREAMS.md](UPSTREAMS.md).
Historischer Vorgänger ohne Lumo: [Archiv](docs/history/STATE_BEFORE_LUMO_WEBVIEW_FIXES.md).
