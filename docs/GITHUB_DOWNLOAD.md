# Iris über GitHub herunterladen

Die installierbare Testfassung liegt als **GitHub-Prerelease** vor. Die APK ist ein Release-Asset,
kein Bestandteil der Git-Commits. Es sind keine separaten Dicio-/Marmalade-Installationen nötig.

- Release: https://github.com/madebycli/Iris/releases/tag/iris-test-1-fc888ac7
- APK: https://github.com/madebycli/Iris/releases/download/iris-test-1-fc888ac7/iris-test-arm64.apk
- SHA-256: 8ef50f621a48a7bca3691c0428bbb6c40f468a7970c642717cb521107953033d
- Dateigröße: 216664651 Bytes, ARM64, Paket `app.iris.assistant.debug`.

Auf dem Telefon den APK-Link öffnen und den Download installieren. Android kann für die verwendete
Browser-/Datei-App die Freigabe „Unbekannte Apps installieren“ verlangen. Danach führt Iris durch
STT-Modell, Stimme und optionale Wecker-/Wetterfreigaben; Details in `TESTANLEITUNG.md`.

Diese Fassung wird bei GitHub aus dem Quellcode gebaut und mit einer **CI-Debugsignatur** signiert.
Falls eine ältere Test-App mit anderer Signatur installiert ist, kann Android kein direktes Update
zulassen. Lokale Daten/Modelle sichern und die ältere Test-App vor der Neuinstallation entfernen.
Für dauerhafte Updates wird später eine dauerhaft verwaltete Signatur benötigt; keine privaten
Signierschlüssel werden ins Repository eingecheckt.

Verifiziert: 528 Unit-Tests, APK-Build, APK-Signatur und ZIP-Ausrichtung. Kein Gerätetest;
Audio, Breezy-Roundtrip und Wecker bei Sperre/Neustart vor echtem Einsatz prüfen.

## Technische Bereitstellung

Workflow `.github/workflows/test-apk.yml` auf `codex/apk-release-workflow`, Lauf https://github.com/madebycli/Iris/actions/runs/41506293892.
App-Code entspricht dem Stand von `codex/unified-voice-ui` (079a686b); der Workflow ergänzt ausschließlich
die Veröffentlichung. `main` bleibt unverändert. Durch Push auf den Workflow-Branch wird eine neue
Testfassung gebaut. Dokumentations-Commits mit `[skip ci]` lösen keinen weiteren Build aus.

Die Release-Namen enthalten Laufnummer und Quell-Commit; daher ist der konkrete Download-Link
maßgeblich. Das ist ein Prerelease, kein behaupteter stabiler Produktionsstand.
