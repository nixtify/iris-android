# Iris-Projektkontext

**Aktuelles Ziel (02.11.2026): ../docs/ALEXA2_PLAN.md; Umsetzungs-Prompt: ../docs/IMPLEMENTATION_PROMPT.md.** Plan (Gesamtvision): ../PLAN.md · Stand: ../IMPLEMENTATION_STATUS.md · Übergabe: ../HANDOFF.md · Test: ../TESTANLEITUNG.md · Stand 31.10.2026
(Branch `claude/iris-llm-first`, nicht in `main` gemergt).

Phase 1 „gute Alexa" ohne KI: Dicio (Befehle) + Marmalade STT + Marmalade TTS in einer APK, Persönlichkeit als importierbares Vorlagen-Format
(`docs/PERSONALITY_WORKFLOW.md`). KI-Code ausgebaut, erhalten in `dicio/app/src/ai-disabled/`. Nächste große Aufgabe: Pop-up über allen Apps (`docs/POPUP_DESIGN.md`).

Gebaut und getestet: Gesamtbuild, 35 Unit-Tests. Gerätelauf des Nutzers: Start ok, TTS ok, STT-Einrichtung stürzte ab (inzwischen im Quellcode behoben, nicht bestätigt).
Nicht gemessen: Antwortzeit auf dem Pixel. Keine NPU-Nutzung. Regeln: ehrlich bleiben (kein erfundener Erfolg), Marmalade-STT/TTS-Oberflächen erhalten, kein
Hintergrunddienst ohne Zustimmung, keine Zugangsdaten/APKs ins Repo.

Aktive Arbeit: Branch `codex/alexa2-m0-m1` von `claude/iris-llm-first` (Basis 082ea8ac). M0 automatisiert bestätigt (35 Tests, Build grün), Pixel-/STT-Abnahme bleibt offen. Siehe reports/M0_BASELINE.md. Sprachmatrix erzeugt. Keine neuen APKs im Repository.

M1 automatisiert bestätigt: 402 Tests/0 Fehler und APK-Build grün, Golden-Korpus DE178/EN177. Neuer Code iris/nlu, Dicio-Einbindung IntentBridge vor SkillRanker. Forecast und Kalender noch nicht aktiv; ehrliche Rückfragen/Verfügbarkeitsmeldungen. M0-Pixel-Abnahme offen. M2-Dienstpräferenz ist beim Nutzer angefragt; bis Antwort nur providerunabhängig weiterarbeiten. Doku reports/M1_VERIFICATION.md.

Letzter geprüfter M1-Stand: **407 Unit-Tests / 0 Fehler**, APK-Build erfolgreich in 2m04s. Zusätzlich abgesichert: übergroße/ungültige Zeiträume und explizite Wetter-Uhrzeiten. Aktuelle JUnit-Berichte/Prüfsumme in reports/M1_VERIFICATION.md. M0-Pixel-Abnahme und M2-Wetterdienstwahl weiterhin offen.
