# Aktuelle Test-APK: direktes Lumo in Iris

App-Commit `7c8f6c5c2e565da80580fa703eddf92475d4f153`, Branch `codex/iris-lumo-tools`, Basis `codex/iris-shortcuts-music`; main unverändert.
[GitHub-Testrelease](https://github.com/madebycli/Iris/releases/tag/iris-test-8-7c8f6c5c) · [APK](https://github.com/madebycli/Iris/releases/download/iris-test-8-7c8f6c5c/iris-test-arm64.apk) · [CI](https://github.com/madebycli/Iris/actions/runs/41615033694) · [PR #7](https://github.com/madebycli/Iris/pull/7)
SHA-256 `3870e9177322ce02b4b289ca0c6e3f7893268a321e0be84bca56f2c07db1769e`, 218497533 Bytes, ARM64, minSdk28/targetSdk36, Paket `app.iris.assistant.debug`.

**713 JVM-Tests, 0 Fehler, 0 übersprungen**; Gesamt-APK-Build und AndroidTest-Kotlin erfolgreich.
23 echte Offline-Chromium-Fixtures/0 Fehler. Drei tatsächliche Lumo-Webclient-Fragen gültig,
davon zwei native `iris_skill`-Aufrufe; im Browser ausdrücklich keine Android-Aktion ausgeführt.
Native Host-ICU: 86 echte Muster/5 Unicodefälle und negative Kontrolle, ein Rust-Hosttest;
ARM64-JNI/API28 gebaut, APK-Signatur/16-KB-ZIP-Ausrichtung geprüft. Alle acht öffentlichen Release-
Assets vollständig gelesen, Größen/GitHub-Digests/SHA256SUMS geprüft. **Keine Android-/Pixel-/
Login-/Audio-/Provider-Geräteabnahme**. Browsererfolg bestätigt keine reale OS-Aktion.

Keine APKs/Schlüssel in Git. Acht öffentliche Release-Assets mit APK, SHA256SUMS und tatsächlichen
Prüfberichten. [Download/Installation](../docs/GITHUB_DOWNLOAD.md), [Pixel-Testanleitung](../TESTANLEITUNG.md),
[Lumo-Verifikation](../reports/LUMO_VERIFICATION.md). CI-Signaturen können sich unterscheiden;
Neuinstallation löscht App-Daten/Modelle. Alte Builds/Hashes nur historisch:
[Archiv](../docs/history/STATE_BEFORE_LUMO.md).
