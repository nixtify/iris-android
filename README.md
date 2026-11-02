# Iris – Sprachassistent für Android (Dicio + Marmalade STT + Marmalade TTS)

**Testversion, Phase 1 („gute Alexa" ohne KI).** Eine APK, eine Oberfläche, ein Einstellungsbereich: Marmalade STT (Spracherkennung, Diktat)
→ Dicio erledigt Befehle (Wetter, Zeit, Wecker, Timer, Taschenlampe, Medien, App öffnen, Rechner …) → Marmalade TTS spricht, in einer
**einstellbaren Persönlichkeit**. Sofort, offline (außer Wetter/Suche), kein KI-Modell, kein Hintergrunddienst. Ziel: Pixel 9 mit GrapheneOS,
Deutsch, ohne Google-Dienste. Später: schwebendes Pop-up und optional eine KI.

- **Plan, Vision, Regeln für jede weitere KI:** [PLAN.md](PLAN.md)
- **Aktuelles Ziel (Alexa 2.0) und Plan:** [docs/ALEXA2_PLAN.md](docs/ALEXA2_PLAN.md) · Prompt für die umsetzende KI: [docs/IMPLEMENTATION_PROMPT.md](docs/IMPLEMENTATION_PROMPT.md)
- Stand (was geht, was nicht): [IMPLEMENTATION_STATUS.md](IMPLEMENTATION_STATUS.md) · Übergabe: [HANDOFF.md](HANDOFF.md)
- Test auf dem Pixel: [TESTANLEITUNG.md](TESTANLEITUNG.md)
- Persönlichkeiten per KI erstellen und importieren: [docs/PERSONALITY_WORKFLOW.md](docs/PERSONALITY_WORKFLOW.md)
- Pop-up-Entwurf: [docs/POPUP_DESIGN.md](docs/POPUP_DESIGN.md)
- Ausgebauter KI-Teil und seine Messungen: [dicio/app/src/ai-disabled/README.md](dicio/app/src/ai-disabled/README.md), [docs/LLM_TEST_REPORT.md](docs/LLM_TEST_REPORT.md)
- Herkunft/Lizenzen: [UPSTREAMS.md](UPSTREAMS.md) · Protokolle: [reports/](reports/)

## Struktur

`dicio/` – Integrationsbasis (Dicio + Bibliotheksmodule `marmalade-stt`, `marmalade-tts`, `marmalade-ui`, `textproc`); eigener Code unter
`dicio/app/src/main/kotlin/org/stypox/dicio/iris/`. `marmalade-stt/`, `marmalade-tts/` – gepinnte Ausgangsquellen (UI, Native, Tests).
`tools/llm-eval/` – Skripte der Modelltests. `tools/dev/` – Build-Hilfen.

## Build

JDK 21 **und** 17, Android SDK 36, NDK 26.3.11579264, CMake 3.22.1 (Fallstricke in IMPLEMENTATION_STATUS.md).

```sh
cd dicio && ./gradlew :app:testDebugUnitTest :app:assembleDebug --no-daemon
```

Ergebnis: Debug-signierte APK (258 MB, wegen GitHub-Dateilimit nicht im Repository; Prüfsumme in [artifacts/README.md](artifacts/README.md)).
