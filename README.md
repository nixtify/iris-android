# Iris – lokaler, KI-gesteuerter Sprachassistent für Android

**Testversion, noch nicht auf einem Gerät ausgeführt.** Eine APK, eine Oberfläche, ein Einstellungsbereich:
Marmalade STT (Spracherkennung, Diktat) → lokales Sprachmodell entscheidet und nutzt Werkzeuge → Marmalade TTS spricht.
Dicio liefert die Skills (Wetter, Timer, Medien, Taschenlampe, App-Start …) als kontrollierte Werkzeuge. Ziel: Pixel 9 mit
GrapheneOS, Deutsch, offline zuerst, ohne Google-Dienste.

- Was geht und was **nicht**: [IMPLEMENTATION_STATUS.md](IMPLEMENTATION_STATUS.md)
- Test auf dem Pixel: [TESTANLEITUNG.md](TESTANLEITUNG.md)
- Modellwahl mit Messwerten: [docs/LLM_TEST_REPORT.md](docs/LLM_TEST_REPORT.md)
- Übergabe, Architektur, nächste Schritte: [HANDOFF.md](HANDOFF.md) · Plan: [PLAN.md](PLAN.md)
- Herkunft/Lizenzen: [UPSTREAMS.md](UPSTREAMS.md) · Build-/Testprotokolle: [reports/](reports/)

## Kern in drei Sätzen

Das Sprachmodell (Standard: Gemma 4 E2B über LiteRT-LM; austauschbar, optional Cloud) bekommt pro Anfrage nur die passenden
Werkzeuge, schlägt Aufrufe strukturiert vor und kann selbst nichts ausführen. Die App validiert jeden Aufruf, führt ihn aus
und lässt jeden gesprochenen Satz prüfen (keine behaupteten Aktionen ohne Tool-Bestätigung, keine erfundenen Zahlen). Sätze
werden schon gesprochen, während das Modell weiterschreibt; Charakter (frech, Coach, Jarvis …) ist in den Einstellungen wählbar.

## Struktur

`dicio/` – Integrationsbasis (Dicio + Bibliotheksmodule `marmalade-stt`, `marmalade-tts`, `marmalade-ui`, `textproc`);
neuer Code unter `dicio/app/src/main/kotlin/org/stypox/dicio/iris/`. `marmalade-stt/`, `marmalade-tts/` – gepinnte
Ausgangsquellen (UI, Native, Tests). `tools/llm-eval/` – Skripte der Modelltests. `tools/dev/` – Build-Hilfen.

## Build

JDK 21 **und** 17, Android SDK 36, NDK 26.3.11579264, CMake 3.22.1 (Details in HANDOFF.md).

```sh
cd dicio && ./gradlew :app:assembleDebug --no-daemon && ./gradlew :app:testDebugUnitTest --no-daemon
```

Das Ergebnis ist eine Debug-signierte Testversion. Die APK (257 MB) liegt wegen der GitHub-Dateigrößengrenze nicht im
Repository, Prüfsumme in [artifacts/README.md](artifacts/README.md).
