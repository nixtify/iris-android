# Iris-Projektkontext

Maßgebliche Übergabe: ../HANDOFF.md, Einstieg: ../README.md. Stand 31.10.2026.

Integrationsbasis: dicio/. Root-Nachbarn marmalade-stt/ und marmalade-tts/ sind die erhaltenen Ausgangsquellen. Ziel: eine APK mit Marmalade STT → lokales LLM → Dicio-Aktionen → Marmalade TTS. Keine weiteren reinen Planungsrunden; implementieren und tatsächlich prüfen.

Erfolgreich gebaut: unverändertes ARM64-Marmalade-STT und ein älterer Dicio+LLM-Zwischenstand ohne Marmalade. Vollständiger Integrationsquellstand ist noch nicht erfolgreich gebaut. Letzter Fehler: Hilt-App-Klassenpfad kennt Preferences aus Marmalade nicht; danach Library-Abhängigkeiten auf api geändert, noch nicht erneut geprüft. Details, Risiken, Source-Provenienz und nächste Schritte in HANDOFF.md.

Kein Gerätetest, keine getestete LLM-Datei, keine belegte NPU-/GPU-Laufzeitperformance. Vorhandene APKs sind klar bezeichnete Zwischenstände. Originalwerkzeuge und Tests erhalten, keine Workflows ausführen oder Releases als fertig kennzeichnen, solange Gesamtbuild und Gerätetest fehlen.
