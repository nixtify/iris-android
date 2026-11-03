# Iris über GitHub herunterladen

App-Commit `c9b57cacead69cb58017225a92e66281201805d4`, Branch `codex/iris-lumo-webview-fixes`, Basis `codex/iris-lumo-tools`; main unverändert.
[GitHub-Testrelease](https://github.com/madebycli/Iris/releases/tag/iris-test-10-c9b57cac) · [APK](https://github.com/madebycli/Iris/releases/download/iris-test-10-c9b57cac/iris-test-arm64.apk) · [CI](https://github.com/madebycli/Iris/actions/runs/41622838039) · [PR #8](https://github.com/madebycli/Iris/pull/8)
SHA-256 `9ad4203f176846031882af4ccb89a8029d8345160a24e749b037b0d4272bdcca`, 218547381 Bytes, ARM64, minSdk28/targetSdk36, Paket `app.iris.assistant.debug`.

Auf der Release-Seite **Assets → iris-test-arm64.apk** herunterladen. Eine App, keine getrennten
Dicio-/Marmalade-Installationen. Android kann „Unbekannte Apps installieren“ für den Browser
verlangen. Bei Signaturkonflikt Daten/Modelle sichern; Deinstallation löscht lokale Daten.

Mikrofon/STT-Modell/TTS-Stimme einrichten. KI / Lumo → Seite neu laden. „Bei Proton anmelden“ führt
direkt zum echten Formular; Gastzugang ist ebenfalls möglich. Home-Symbol rechts oben führt zum
Sprachchat. „Status aktualisieren“ liest native Modell-/Modusfreigaben und den echten Zustand.
Im aktuellen Gasttest Modell-/Moduswahl gesperrt, Text-/Toolantworten im Browser möglich.
„Verbindung testen“, danach zunächst Uhrzeit tippen und dann sprechen. Sichtbare Wartezeit/Stoppen;
bei erneutem Fehler neues Log mit IrisLumo-Diagnose teilen, keine Passwörter/Tokens erforderlich.

**720 JVM-Tests, 0 Fehler, 0 übersprungen**, Gesamt-APK-Build und AndroidTest-Kotlin erfolgreich.
31 Offline-Chromium-Fixtures/0 Fehler. Mobile Browseremulation: drei echte synthetische Lumo-Fragen
beantwortet (Text, Zeit-/Wetter-Tool), Anbieter-Auswahlsperre korrekt erkannt; vier gültige Fälle.
Keine Android-Aktion ausgeführt. ICU86 echte Muster/5 Unicodefälle/negative Kontrolle, ein Rust-
Hosttest, ARM64/JNI/API28, APK-Signatur/16-KB-ZIP geprüft. Alle neun öffentlichen Release-Assets
vollständig gelesen, Größen/GitHub-Digests/SHA256SUMS stimmen. **Kein eigener Pixel-/Login-/WebView-/
Mikrofon-/TTS-/Provider-Gerätetest.** Browsererfolg beweist keine erfolgreiche Android-Aktion.

[Handy-Testanleitung](../TESTANLEITUNG.md), [Befund/Grenzen](../reports/LUMO_WEBVIEW_FIXES.md),
[Lumo-Vertrag](LUMO_INTEGRATION.md). Bestehende Clock-/Timer-/Provider-Grenzen bleiben. Keine
Zuverlässigkeitszusage für vollständigen Sprachpfad oder Alarme ohne eigene Geräteabnahme.
