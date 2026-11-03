# Iris über GitHub herunterladen

App-Commit `7c8f6c5c2e565da80580fa703eddf92475d4f153`, Branch `codex/iris-lumo-tools`, Basis `codex/iris-shortcuts-music`; main unverändert.
[GitHub-Testrelease](https://github.com/madebycli/Iris/releases/tag/iris-test-8-7c8f6c5c) · [APK](https://github.com/madebycli/Iris/releases/download/iris-test-8-7c8f6c5c/iris-test-arm64.apk) · [CI](https://github.com/madebycli/Iris/actions/runs/41615033694) · [PR #7](https://github.com/madebycli/Iris/pull/7)
SHA-256 `3870e9177322ce02b4b289ca0c6e3f7893268a321e0be84bca56f2c07db1769e`, 218497533 Bytes, ARM64, minSdk28/targetSdk36, Paket `app.iris.assistant.debug`.

Auf der Release-Seite **Assets → iris-test-arm64.apk** auswählen. Eine APK, keine separaten
Dicio-/Marmalade-Installationen. Android kann für den Browser „Unbekannte Apps installieren“ verlangen.
Bei Signaturkonflikt Daten/Modelle sichern; nötige Deinstallation löscht lokale Daten. Dauerhafte
private Signaturverwaltung ist noch offen; APK/Schlüssel nicht in Git.

Mikrofon erlauben, STT-Modell installieren, TTS-Modell/Stimme wählen/testen. Maximal sieben Seiten,
keine Tastatur-/Systemrollen. Zehn Settings-Bereiche. Optional KI / Lumo aktivieren, normalen Gast-/
Loginweg und verfügbares Modell wählen, „Zum Iris-Sprachchat“. Kein API-Key/Server/zweite App nötig.
Netzwerkrecht für Lumo erlauben; klassischer Modus funktioniert weiterhin ohne Cloud. Wetter nur
Breezy/Gadgetbridge, neue Wecker über installierte Google Clock. Rechte für Kontakte/Kalender/
Benachrichtigungen werden für die jeweilige Fähigkeit geführt.

**713 JVM-Tests, 0 Fehler, 0 übersprungen**; Gesamt-APK-Build und AndroidTest-Kotlin erfolgreich.
23 echte Offline-Chromium-Fixtures/0 Fehler. Drei tatsächliche Lumo-Webclient-Fragen gültig,
davon zwei native `iris_skill`-Aufrufe; im Browser ausdrücklich keine Android-Aktion ausgeführt.
Native Host-ICU: 86 echte Muster/5 Unicodefälle und negative Kontrolle, ein Rust-Hosttest;
ARM64-JNI/API28 gebaut, APK-Signatur/16-KB-ZIP-Ausrichtung geprüft. Alle acht öffentlichen Release-
Assets vollständig gelesen, Größen/GitHub-Digests/SHA256SUMS geprüft. **Keine Android-/Pixel-/
Login-/Audio-/Provider-Geräteabnahme**. Browsererfolg bestätigt keine reale OS-Aktion.

[Pixel-Anleitung](../TESTANLEITUNG.md), [Lumo-Vertrag](LUMO_INTEGRATION.md),
[Funktionsgrenzen](../IMPLEMENTATION_STATUS.md). Pro Turn eine Iris-Funktion, bestehende Clock-/
Timer-Grenzen bleiben; keine Zusage vollständiger Funktionen oder zuverlässiger Alarme ohne Gerätetest.
