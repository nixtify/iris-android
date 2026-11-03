# Aktuelle Test-APK: Lumo-Selbstabbruch vor dem Senden korrigiert

App-Commit `d1d4b7ebd49123ced9f636d3055839b4ed7b5c31`, Branch `codex/iris-lumo-request-cancel`, Basis `codex/iris-lumo-webview-fixes`; main unverändert.
[GitHub-Testrelease](https://github.com/madebycli/Iris/releases/tag/iris-test-11-d1d4b7eb) · [APK](https://github.com/madebycli/Iris/releases/download/iris-test-11-d1d4b7eb/iris-test-arm64.apk) · [CI](https://github.com/madebycli/Iris/actions/runs/41633804939) · [PR #9](https://github.com/madebycli/Iris/pull/9)
SHA-256 `d4ff0dd679eae296fc4aebbbebc3234b72cc4b46769104e7ac4e575b40bab696`, 218547381 Bytes, ARM64, minSdk28/targetSdk36, Paket `app.iris.assistant.debug`.

Der zweite Nutzerlog von Release10 zeigt einen bereiten Webclient, aber keinen Sendebeginn.
Konkrete Ursache reproduziert: `cancel()` in `supervisorScope` wählte `CoroutineScope.cancel`
statt der gleichnamigen LumoSession-Methode. Die neue Anfrage brach sich vor dem Senden selbst ab.
Der gemeinsame Produktions-RequestRunner für Chat und Verbindungstest stoppt jetzt gezielt den
vorherigen Worker, wartet auf Cleanup und startet den neuen Auftrag. Status und Aufrufer bleiben
korrekt getrennt; Owner-Schließen verhindert einen späteren Sendebeginn. Kein neuer Server/Dienst
oder neue Berechtigung. Die früheren Browsertests deckten diese Kotlin-Aufrufstelle nicht ab.
Die Korrektur ist durch echte Kotlin-Regressionen und Gesamtbuild geprüft; **auf dem Pixel ist der
vollständige STT → Lumo → Skill → TTS-Ablauf weiterhin nicht bestätigt**.

**728 JVM-Tests, 0 Fehler, 0 übersprungen**, Gesamt-APK-Build und AndroidTest-Kotlin erfolgreich.
Darin acht neue Request-Lifecycle-Fälle einschließlich Reproduktion des alten Fehlers; dieselben
acht Fälle zusätzlich per Kotlin-CLI gegen den Produktionsrunner ausgeführt, kein zusätzlicher
separater Testsatz. 31 Offline-Chromium-Fixtures/0 Fehler. ICU86 Muster/5 Unicodefälle/negative
Kontrolle, ein Rust-Hosttest, ARM64/JNI/API28 und APK-Signatur/16-KB-ZIP geprüft. Alle zehn öffentlichen
Release-Assets vollständig gelesen; Größen/GitHub-Digests/SHA256SUMS stimmen. **Kein eigener Pixel-/
Android-End-to-End-/Login-/Audio-Gerätetest dieser Korrektur; keine neue Live-Cloudanfrage in dieser
Sitzung.** Frühere Browser-Liveberichte sind ausdrücklich historische Referenzen.

Keine APKs oder Schlüssel im Git. [Installation](../docs/GITHUB_DOWNLOAD.md),
[Handy-Test](../TESTANLEITUNG.md), [Ursache/Prüfung](../reports/LUMO_REQUEST_CANCELLATION.md).
CI-Signatur kann abweichen. Nötige Neuinstallation löscht App-Daten/Modelle; vorher sichern, soweit
möglich. Historischer Stand: [Archiv](../docs/history/STATE_BEFORE_LUMO_REQUEST_FIX.md).
