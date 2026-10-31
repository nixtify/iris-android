# Tatsächlicher Stand

Quellen der neuen KI-Anbindung: `/workspace/scratch/dicio/app/src/main/kotlin/org/stypox/dicio/iris/` und `eval/SkillEvaluator.kt` im selben Quellbaum.

Implementiert, noch nicht erfolgreich gebaut oder auf Gerät ausgeführt:
- MediaPipe LLM-Inferenz mit GPU-Standard und expliziter CPU-Auswahl.
- Import eines passenden `.task`/`.bin`-Modells per Android-Dateiauswahl.
- JSON-Aktionen für Wetter, Uhrzeit, App-Start, Mediensteuerung und Wecker.
- Abgleich des ausgewählten Dicio-Skills mit dem erlaubten Ziel-Skill; vorhandener Berechtigungsablauf bleibt aktiv.
- Wecker an Android-Uhr-App übergeben oder Weckerliste öffnen. Keine Behauptung einer bestätigten Speicherung ohne Rückmeldung der Uhr-App.

Noch offen: erfolgreicher Build, tatsächliche Modellkompatibilität, Geräteprüfung, Marmalade-STT/TTS-Einbindung in diese Anwendung, einheitliches Onboarding, vollständige Tool-Abdeckung und Bereitstellung im Iris-GitHub-Repository.

Erfolgreich ausgeführt: unveränderter ARM64-Marmalade-STT-Build einschließlich nativer Lizenzprüfung.
Abgebrochen: Marmalade-TTS-Tests nach wiederholten Netzwerkfehlern beim Abruf von Robolectric-Testabhängigkeiten.
