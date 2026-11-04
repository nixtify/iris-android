# Iris

A private, offline-first voice assistant for Android (English and German), built on the
**AniSync** app shell (Material 3 Expressive) with **Marmalade** speech engines.

> **Status: early rebuild. Not a finished app.** What exists today is the interface shell plus the speech
> engine code as library modules. See "What works" for what has and has not been run.

## What works (honest status)
Nothing below has been run on a device in this rebuild except the interface shell. "Built" means it compiles, is wired in
and has unit tests where the logic is pure; it does **not** mean it was seen working. The 650 unit tests pass on the JVM.

| Area | State |
|---|---|
| App shell, theming, settings, floating chat UI | Built, and used on a phone (UI shell only). |
| First-run setup (welcome, speech model, voice, permissions, optional AI) | Built, untested on a device. |
| Speech recognition (Marmalade STT engines, model cards, download) | Built, native libs compile; not run on a device. |
| Voice mode (tap the microphone: live text, auto-send, spoken answer, follow-up questions) | Built, not run on a device. |
| Voice output (Marmalade TTS engines; menu with voice and speech, profiles, sounds, engines) | Built, not run on a device. |
| Assistant: small talk, time/date, alarms and timers (clock-app hand-over), daily overview, memory | Built, not run on a device. |
| Calendar read/create (asks first), weather (via Breezy Weather), Untis, tasks on a CalDAV server | Built, not run against real data or servers. |
| Flashlight, phone switches, favorites, notifications (with access), media keys, battery, calculator, search | Built, not run on a device. |
| Song recognition (Shazam or AudD, you choose; off by default) | Built, not run on a device. |
| Online AI: OpenRouter (your key) and Lumo (your Proton session), one consent, off by default | Built, not run on a device; Lumo depends on Proton's web page. |
| Kiyori | Not part of this rebuild (to be decided with the owner). |

## Repositories and branches
See [`docs/REPOS.md`](docs/REPOS.md). The rebuild lives on `claude/anisync-base`; the interface-only snapshot
is preserved on `claude/ui-shell-frozen`; the earlier prototype is `claude/iris-assistant-core`.

## Build
Requirements: JDK 21, Android SDK (compileSdk 37), NDK 26.3.11579264 and CMake 3.22.1 for the speech modules.

```bash
git submodule update --init          # native sources for the speech modules
./gradlew :app:assembleStablePerf    # release-like build with full logs (tag Iris.*)
```
Build types: `debug`, `release`, and `perf` (R8-optimised, not debuggable, full logs, debug-signed, for testing).
Local builds can use a native-source checkout kept elsewhere via
`-Piris.marmaladesttThirdParty=/path` and `-Piris.marmaladettsThirdParty=/path`.

## Updating the speech engines
They are kept close to upstream so they can be updated: see
[`docs/UPSTREAM-MARMALADE.md`](docs/UPSTREAM-MARMALADE.md) and `tools/marmalade-sync.sh`.

## License
GPL-3.0, see [`LICENSE`](LICENSE). The app is a combined work; what it is based on and the license of every
component is listed in [`NOTICE.md`](NOTICE.md) (AniSync GPL-3.0, Dicio GPL-3.0, Marmalade MIT, espeak-ng
GPL-3.0-or-later, sherpa-onnx and others Apache-2.0, and more). Full texts are in [`licenses/`](licenses/).
Iris is not affiliated with AniSync, Dicio, Marmalade or any of the projects above.
