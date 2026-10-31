Entwicklungsübergabe – keine fertige Gesamtversion.

Der Quellstand auf main enthält Dicio, beide Marmalade-Ausgangsprojekte und den begonnenen gemeinsamen Integrationscode. Einstieg: README.md und HANDOFF.md. Dort stehen Architektur, tatsächlich ausgeführte Builds, letzter Fehler und nächste Schritte für eine andere KI oder Entwickler.

Die APKs hier sind ältere Zwischenstände:
- iris-dicio-llm-arm64-debug.apk: erfolgreicher Build von Dicio plus lokaler LLM-Anbindung, OHNE eingebautes Marmalade STT/TTS. Modell muss passend für MediaPipe importiert werden; keine getestete Modelldatei beigelegt.
- app-fdroid-arm64-v8a-debug.apk: unverändertes Marmalade-STT-Ausgangsprojekt, separat gebaut. Keine integrierte Iris-App.

Die jetzige vollständige Zusammenführung aller drei Projekte ist NICHT erfolgreich gebaut. Letzter Build scheiterte in Hilt am Klassenpfad; eine Korrektur wurde danach angewandt, aber noch nicht erneut gebaut. Keine Installation oder Funktion auf Pixel 9/GrapheneOS getestet. Keine behauptete NPU-Beschleunigung. Details und Buildlogs sind im Repository.

Der Release-Asset-Upload scheiterte mit HTTP 401 am Upload-Endpunkt. Die Dateien wurden deshalb direkt im Repository unter artifacts/ gesichert.

Beide APKs sind nur mit Debug-Schlüssel signierte Testartefakte. Die funktionierenden Buildartefakte ermöglichen Sichtung des früheren Stands, ersetzen aber keine Gesamtversion.
