# GitHub-APK-Bereitstellung (02.11.2026)

Ziel: normaler GitHub-Download statt eines für den Nutzer nicht erreichbaren Workspace-Dateilinks.
Keine Änderung am Android-App-Code gegenüber 079a686b.

Direkter Upload aus der Arbeitsumgebung erneut tatsächlich versucht: `uploads.github.com` antwortete
HTTP401. Leere eigene Draft-Release wieder entfernt. Anschließend neuer Workflow auf eigenem Branch
`codex/apk-release-workflow`; kein Merge nach main, keine APK-/Signierschlüssel-Commits.

## Ergebnis

- GitHub-Lauf: https://github.com/madebycli/Iris/actions/runs/41506293892, Quell-Commit fc888ac723b54edfbe58fb4eef1885d3f685f8a0.
- Status: erfolgreich; 528 JVM-Tests, 0 Fehler / 0 übersprungen; Debug-APK gebaut.
- SDK36 / NDK26.3.11579264 / CMake3.22.1, JDK17/21, Ubuntu24.04.
- Signatur v2 und 16-KB-ZIP-Ausrichtung geprüft. Keine Native-/Pixel-Gerätetests.
- Veröffentlichte Prerelease: https://github.com/madebycli/Iris/releases/tag/iris-test-1-fc888ac7.
- Tatsächliches APK-Asset: https://github.com/madebycli/Iris/releases/download/iris-test-1-fc888ac7/iris-test-arm64.apk, Größe 216664651 Bytes, SHA-256 8ef50f621a48a7bca3691c0428bbb6c40f468a7970c642717cb521107953033d.
- Öffentlicher Download im Anschluss streamend nach SHA-256 und Byteanzahl geprüft;
  identisch zu den beim GitHub-Build veröffentlichten Prüfwerten.
- CI-Debugsignatur unterscheidet sich von vorherigen lokalen Builds. Ein Signaturkonflikt kann
  nach Datensicherung eine Neuinstallation erfordern; keine Behauptung dauerhaft gleicher CI-Schlüssel.

Prüfsumme/Test-/Signaturberichte sind als zusätzliche Release-Assets verfügbar. Der Workflow bewahrt
JUnit-Ergebnisse außerdem als Actions-Artefakt auf. Gepinnte Actions und Repository-Token nur mit
`contents: write` für die Veröffentlichung. Keine Schlüsselwerte in den Buildlogs oder im Repository.

Native Audio-/STT-/Breezy-/Wecker-/UI-Abnahme, Performance/Leerlauf und dauerhafte Signaturverwaltung
bleiben weiterhin offen. Dieser CI-Neubau ersetzt keine Pixel-Tests und vervollständigt nicht M0–M7.
