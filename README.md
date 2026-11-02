Aktuelle Parser-Erweiterung: „Ich bin gerade in Köln … wie das Wetter morgen hier wird“ und
weitere DE/EN-Satzreihenfolgen. Ortsbezug gilt innerhalb desselben Satzes; unbekanntes „hier“ und
widersprüchliche Uhrzeiten führen zu Rückfragen. Fuzzy-Ausbaurichtung: [docs/NLU_EVOLUTION.md](docs/NLU_EVOLUTION.md).
Prüfungen dieser Erweiterung: [reports/NATURAL_PHRASES_VERIFICATION.md](reports/NATURAL_PHRASES_VERIFICATION.md).

## Aktuelle Testfassung: gemeinsame Sprachoberfläche (02.11.2026)

Branch `codex/unified-voice-ui`, aufbauend auf `codex/alexa2-m0-m1` / `claude/iris-llm-first`.
**Kein LLM:** Marmalade STT → IntentRouter/Dicio-Skills → Marmalade TTS.
Die sichtbare Dicio-Startseite/Drawer sind durch einen Marmalade-Sprachchat ersetzt: Du/Iris-Verlauf,
Live-Transkript, Texteingabe und Mikrofon unten. Ein Hauptfenster, ein NavHost, ein gemeinsames Theme.

Ein gemeinsames Menü enthält die Dicio-Sprache/Skills, die originalen Marmalade-STT-/TTS-Unterseiten,
Persönlichkeit, Weckerfreigaben und Wetterverbindung. Die Original-Einrichtungen bleiben als Schritte
im selben Ablauf eingebettet; der Kopf zeigt Seite/Gesamtzahl und verbleibende Seiten.

Wetter kommt **ausschließlich über Breezy Weathers Gadgetbridge-Weitergabe**. Iris kontaktiert keinen
Wetterdienst. Für „Wie wird das Wetter morgen in Paris?“ Paris in Breezy speichern, Iris als Empfänger
aktivieren und die Wetterdaten aktualisieren. Einrichtung, Grenzen und Geräteschritte:
[TESTANLEITUNG.md](TESTANLEITUNG.md), [Breezy-Protokoll](docs/BREEZY_WEATHER.md).
Datierte Wecker nutzen Android AlarmManager, ohne dauerhaften Dienst; Freigaben unter Einstellungen → Wecker.

Der folgende ältere Projekttext und ältere Berichte dokumentieren Vorgängerstände.
Maßgeblich für diese Fassung: [HANDOFF.md](HANDOFF.md) und [IMPLEMENTATION_STATUS.md](IMPLEMENTATION_STATUS.md).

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
