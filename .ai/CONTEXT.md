# Iris-Projektkontext

**Aktuelles Ziel (02.11.2026): ../docs/ALEXA2_PLAN.md; Umsetzungs-Prompt: ../docs/IMPLEMENTATION_PROMPT.md.** Plan (Gesamtvision): ../PLAN.md · Stand: ../IMPLEMENTATION_STATUS.md · Übergabe: ../HANDOFF.md · Test: ../TESTANLEITUNG.md · Stand 31.10.2026
(Branch `claude/iris-llm-first`, nicht in `main` gemergt).

Phase 1 „gute Alexa" ohne KI: Dicio (Befehle) + Marmalade STT + Marmalade TTS in einer APK, Persönlichkeit als importierbares Vorlagen-Format
(`docs/PERSONALITY_WORKFLOW.md`). KI-Code ausgebaut, erhalten in `dicio/app/src/ai-disabled/`. Nächste große Aufgabe: Pop-up über allen Apps (`docs/POPUP_DESIGN.md`).

Gebaut und getestet: Gesamtbuild, 35 Unit-Tests. Gerätelauf des Nutzers: Start ok, TTS ok, STT-Einrichtung stürzte ab (inzwischen im Quellcode behoben, nicht bestätigt).
Nicht gemessen: Antwortzeit auf dem Pixel. Keine NPU-Nutzung. Regeln: ehrlich bleiben (kein erfundener Erfolg), Marmalade-STT/TTS-Oberflächen erhalten, kein
Hintergrunddienst ohne Zustimmung, keine Zugangsdaten/APKs ins Repo.
