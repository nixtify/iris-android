# Iris über GitHub herunterladen

Die installierbare Testfassung liegt als **GitHub-Prerelease** vor. Die APK ist ein Release-Asset,
kein Bestandteil der Git-Commits. Es sind keine separaten Dicio-/Marmalade-Installationen nötig.

- Release: https://github.com/madebycli/Iris/releases/tag/iris-test-2-a6a6a866
- APK: https://github.com/madebycli/Iris/releases/download/iris-test-2-a6a6a866/iris-test-arm64.apk
- SHA-256: 24750e48f0cd3618288ca7a0d88f0bf2765953a4f070e989d3896eea481dfac8
- Dateigröße: 216762955 Bytes, ARM64, Paket `app.iris.assistant.debug`.

Auf dem Telefon den APK-Link öffnen und den Download installieren. Android kann für die verwendete
Browser-/Datei-App die Freigabe „Unbekannte Apps installieren“ verlangen. Danach führt Iris durch
Mikrofon, STT-Modell und Stimme (maximal sieben Seiten, ohne Tastatur/System-Sprachrollen); Details in `TESTANLEITUNG.md`.

Diese Fassung wird bei GitHub aus dem Quellcode gebaut und mit einer **CI-Debugsignatur** signiert.
Falls eine ältere Test-App mit anderer Signatur installiert ist, kann Android kein direktes Update
zulassen. Lokale Daten/Modelle sichern und die ältere Test-App vor der Neuinstallation entfernen.
Für dauerhafte Updates wird später eine dauerhaft verwaltete Signatur benötigt; keine privaten
Signierschlüssel werden ins Repository eingecheckt.

Verifiziert: 531 Unit-Tests, APK-Build, APK-Signatur und ZIP-Ausrichtung. Kein Gerätetest;
Öffentlicher Download vollständig gelesen und SHA/Byteanzahl verifiziert.
Native Host-ICU-Prüfung mit 38 Parser-Mustern und fünf Unicode-Fällen bestanden.
Audio, Breezy-Roundtrip und Wecker bei Sperre/Neustart vor echtem Einsatz prüfen.

## Technische Bereitstellung

Workflow `.github/workflows/test-apk.yml` auf `codex/apk-release-workflow`, Lauf https://github.com/madebycli/Iris/actions/runs/41515212852.
App-Code aus `codex/iris-essential-setup`, Commit `a6a6a8662db4af7749cb00e80f0c3b9c6137f0ce`;
[PR #4](https://github.com/madebycli/Iris/pull/4) enthält Kurz-Einrichtung, relevante Settings und Absturzkorrekturen. `main` bleibt unverändert. Durch Push auf den Workflow-Branch wird eine neue
Testfassung gebaut. Dokumentations-Commits mit `[skip ci]` lösen keinen weiteren Build aus.

Die Release-Namen enthalten Laufnummer und Quell-Commit; daher ist der konkrete Download-Link
maßgeblich. Das ist ein Prerelease, kein behaupteter stabiler Produktionsstand.
