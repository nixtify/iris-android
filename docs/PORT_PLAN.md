# Iris backend port: plan (clean rebuild, not a copy)

Current status (2026-11-05): the AniSync port is implemented on `main` and `claude/anisync-base`.
This document retains the original design/phases below; it is not a claim that each phase has
passed device acceptance. Current implementation, build evidence and remaining acceptance are in
[IMPLEMENTATION_TASKS_TRACKER_OVERLAY.md](IMPLEMENTATION_TASKS_TRACKER_OVERLAY.md) and
[DEVICE_ACCEPTANCE.md](DEVICE_ACCEPTANCE.md). The older architecture on
`legacy/main-before-anisync` is not a source for new UI work. The UI-only snapshot remains on
`claude/ui-shell-frozen`.

## Rules (from the owner)
1. **No old UI.** Not one composable from the old Iris/Dicio/Marmalade UI is copied. Every screen is
   built new from AniSync components (CollapsingTopBarScaffold, SettingsGroup/SettingsItem, bubbles,
   floating controls, motion).
2. **Only backend moves over** and only what is needed: Marmalade STT/TTS engines, model catalog and
   download logic, the Iris agent logic (`org.stypox.dicio.iris.*`, already ported), skills that are used.
3. **Every setting has exactly one home.** No downloading or managing the same model in three places.
4. Lean APK. Measured on the previous test build (257 MB, debug):
   | part | size | decision |
   |---|---|---|
   | dex (unshrunk debug) | 86 MB | release/perf with R8 and resource shrinking, expect ~15-25 MB |
   | bundled `engines-seed/kitten-direct` | 50 MB | not in the APK: offered as a download in setup/settings |
   | `libonnxruntime.so` | 29 MB | needed (Marmalade), arm64 only |
   | `libvosk.so` | 10 MB | only if Vosk stays an STT option; otherwise drop |
   | `libopenjdtalk/openjtalk` | 8.7 MB | only for Japanese TTS; drop unless wanted |
   | `libtensorflowlite_jni.so` | 4.3 MB | only for song recognition; decide with the provider choice |
   | assets: smart-turn 8.7, espeak dicts 8.5+, granite formatter 7.5 | ~25 MB | keep only languages in use; download the rest |
   Target: a perf APK well below 100 MB, bundled voices/models none.

## Settings information architecture (replaces the stacked Assistant tab)
Main list (each entry is one screen, big topics sit in the main list, no deep nesting):
- **Speech recognition**: engine (on-device / cloud), model list with quality + speed, download/manage here only.
- **Voice output**: engine, voices, speed, download/manage here only.
- **AI assistant**: provider (Lumo, OpenRouter, ...), persona, memory.
- **Services**: weather provider, calendar, alarm, Untis, song recognition (with provider choice). Each shows
  whether its permission/login is set up.
- **Permissions**: one list of everything the app may ask for (microphone, calendar, notifications, alarm).
- General, Look and feel, Storage, About (exist).

## Setup (first start), built from AniSync's onboarding
Welcome (Iris logo springs in) -> Speech recognition -> Voice output -> AI provider -> Permissions
(microphone, calendar, notifications, alarms) -> Services (weather, Untis, ...) -> Done. Every step can be
skipped and is reachable later from the matching settings screen.

## Phases
1. Toolchain: bring the Marmalade STT/TTS modules into AniSync's build (AGP 9 / Kotlin 2.4). Risk: they
   were built with AGP 8.13 / Kotlin 2.2 and NDK/CMake; may need `includeBuild` or version bumps.
2. STT + TTS settings screens and the model download manager (single place), then setup steps for them.
3. AI provider screens (Lumo, OpenRouter) + agent wiring to Home (replaces "not connected").
4. Services (weather, calendar, alarm, Untis, song recognition) + permissions screen + setup steps.
5. Size pass with a release/perf build; remove anything unused.

Honesty: distinguish implementation, compilation/JVM verification and device acceptance. The
owner has supplied real Untis conversation feedback; this is evidence about that tested version,
not a passed device test for newly changed code. Song recognition and current audio/overlay/provider
changes still need explicit device results.
