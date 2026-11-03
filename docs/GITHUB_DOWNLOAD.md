# Iris über GitHub herunterladen

App-Commit `d1d4b7ebd49123ced9f636d3055839b4ed7b5c31`, Branch `codex/iris-lumo-request-cancel`, Basis `codex/iris-lumo-webview-fixes`; main unverändert.
[GitHub-Testrelease](https://github.com/madebycli/Iris/releases/tag/iris-test-11-d1d4b7eb) · [APK](https://github.com/madebycli/Iris/releases/download/iris-test-11-d1d4b7eb/iris-test-arm64.apk) · [CI](https://github.com/madebycli/Iris/actions/runs/41633804939) · [PR #9](https://github.com/madebycli/Iris/pull/9)
SHA-256 `d4ff0dd679eae296fc4aebbbebc3234b72cc4b46769104e7ac4e575b40bab696`, 218547381 Bytes, ARM64, minSdk28/targetSdk36, Paket `app.iris.assistant.debug`.

Auf der Release-Seite **Assets → iris-test-arm64.apk** herunterladen. Eine App, keine separaten
Dicio-/Marmalade-Installationen. Android kann „Unbekannte Apps installieren“ für den Browser
verlangen. Bei Signaturkonflikt kann Neuinstallation nötig sein; sie löscht lokale Daten/Modelle.

KI / Lumo → Seite laden → Verbindung testen. Diagnose muss jetzt request_entered → request_preparing
→ request_sent → model_reply_received oder konkreter Fehler zeigen. Danach Home-Symbol → erst
getippte Uhrzeit, dann Sprache mit TTS, danach bestätigter Testwecker/Breezy-Wetter. Modell-/Moduswahl
bleibt abhängig von Protons Freigabe; im letzten Gasttest gesperrt. Keine neuen Rechte/Server nötig.

**728 JVM-Tests, 0 Fehler, 0 übersprungen**, Gesamt-APK-Build und AndroidTest-Kotlin erfolgreich.
Darin acht neue Request-Lifecycle-Fälle einschließlich Reproduktion des alten Fehlers; dieselben
acht Fälle zusätzlich per Kotlin-CLI gegen den Produktionsrunner ausgeführt, kein zusätzlicher
separater Testsatz. 31 Offline-Chromium-Fixtures/0 Fehler. ICU86 Muster/5 Unicodefälle/negative
Kontrolle, ein Rust-Hosttest, ARM64/JNI/API28 und APK-Signatur/16-KB-ZIP geprüft. Alle zehn öffentlichen
Release-Assets vollständig gelesen; Größen/GitHub-Digests/SHA256SUMS stimmen. **Kein eigener Pixel-/
Android-End-to-End-/Login-/Audio-Gerätetest dieser Korrektur; keine neue Live-Cloudanfrage in dieser
Sitzung.** Frühere Browser-Liveberichte sind ausdrücklich historische Referenzen.

[Ursache und Befunde](../reports/LUMO_REQUEST_CANCELLATION.md), [Testanleitung](../TESTANLEITUNG.md),
[Lumo-Vertrag](LUMO_INTEGRATION.md). Bestehende Clock-/Timer-/Cloud-/Provider-Grenzen bleiben.
