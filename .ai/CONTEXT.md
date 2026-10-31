# Iris-Projektkontext

Maßgebliche Übergabe: ../HANDOFF.md · Status: ../IMPLEMENTATION_STATUS.md · Test: ../TESTANLEITUNG.md · Stand 31.10.2026
(Branch `claude/iris-llm-first`, noch nicht in `main` gemergt).

Integrationsbasis: `dicio/` (Dicio + Marmalade STT/TTS als Library-Module). Neuer LLM-first-Agent unter
`dicio/app/src/main/kotlin/org/stypox/dicio/iris/`. `marmalade-stt/` und `marmalade-tts/` im Root sind die erhaltenen Ausgangsquellen.

Erfolgreich: Gesamtbuild der Debug-APK (257 MB, ARM64), 52 Unit-Tests grün, Modellvergleich auf x86-CPU (Gemma 4 E2B 19/20,
Qwen2.5-1.5B 16/20 direkt). **Nicht** erfolgt: jeder Test auf einem Gerät (Pixel 9/GrapheneOS), Latenz-/Akkumessung, GPU-Betrieb
von LiteRT-LM, Assistant-Pop-up. Keine NPU-Nutzung behaupten.

Regeln: Das Modell führt nie selbst aus; alles läuft über `ToolRegistry`. Keine Erfolgsmeldung ohne Tool-`ok`. Cloud nur freiwillig.
Marmalade-Einrichtung/Oberflächen original erhalten. Keine Workflows/Releases als „fertig" kennzeichnen, solange der Gerätetest fehlt.
