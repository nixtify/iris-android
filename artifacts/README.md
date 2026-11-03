# Aktuelle Test-APK: Lumo nach dem Gerätetest

App-Commit `c9b57cacead69cb58017225a92e66281201805d4`, Branch `codex/iris-lumo-webview-fixes`, Basis `codex/iris-lumo-tools`; main unverändert.
[GitHub-Testrelease](https://github.com/madebycli/Iris/releases/tag/iris-test-10-c9b57cac) · [APK](https://github.com/madebycli/Iris/releases/download/iris-test-10-c9b57cac/iris-test-arm64.apk) · [CI](https://github.com/madebycli/Iris/actions/runs/41622838039) · [PR #8](https://github.com/madebycli/Iris/pull/8)
SHA-256 `9ad4203f176846031882af4ccb89a8029d8345160a24e749b037b0d4272bdcca`, 218547381 Bytes, ARM64, minSdk28/targetSdk36, Paket `app.iris.assistant.debug`.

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

**720 JVM-Tests, 0 Fehler, 0 übersprungen**, Gesamt-APK-Build und AndroidTest-Kotlin erfolgreich.
31 Offline-Chromium-Fixtures/0 Fehler. Mobile Browseremulation: drei echte synthetische Lumo-Fragen
beantwortet (Text, Zeit-/Wetter-Tool), Anbieter-Auswahlsperre korrekt erkannt; vier gültige Fälle.
Keine Android-Aktion ausgeführt. ICU86 echte Muster/5 Unicodefälle/negative Kontrolle, ein Rust-
Hosttest, ARM64/JNI/API28, APK-Signatur/16-KB-ZIP geprüft. Alle neun öffentlichen Release-Assets
vollständig gelesen, Größen/GitHub-Digests/SHA256SUMS stimmen. **Kein eigener Pixel-/Login-/WebView-/
Mikrofon-/TTS-/Provider-Gerätetest.** Browsererfolg beweist keine erfolgreiche Android-Aktion.

Keine APKs oder Schlüssel im Git. [Download/Installation](../docs/GITHUB_DOWNLOAD.md),
[Erneuter Pixel-Test](../TESTANLEITUNG.md), [Prüfbericht](../reports/LUMO_WEBVIEW_FIXES.md).
CI-Signaturen können abweichen; bei nötiger Neuinstallation Daten/Modelle sichern, Deinstallation
löscht lokale Daten. Historische Fassung: [Archiv](../docs/history/STATE_BEFORE_LUMO_WEBVIEW_FIXES.md).
