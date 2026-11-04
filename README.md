# Iris

A private, offline-first voice assistant for Android (English and German), built on the
**AniSync** app shell (Material 3 Expressive) with **Marmalade** speech engines.

> **Status: early rebuild. Not a finished app.** What exists today is the interface shell plus the speech
> engine code as library modules. See "What works" for what has and has not been run.

## What works (honest status)
| Area | State |
|---|---|
| App shell, theming, settings (General, Look and feel, Storage, About), floating chat UI | Built and used on a phone (UI shell only). |
| Assistant conversation | **Not connected.** The chat answers with a "not connected in this build" line. |
| Speech recognition (`marmalade-stt`) | Kotlin code compiles. Native build and device behaviour **not verified**. Not wired into the app. |
| Voice output (`marmalade-tts`) | Kotlin code compiles. Native build and device behaviour **not verified**. Not wired into the app. |
| Setup screen, STT/TTS/AI-provider/service settings, permissions screen | Planned, see [`docs/PORT_PLAN.md`](docs/PORT_PLAN.md). |
| Weather, calendar, alarms, Untis, song recognition | Not part of this rebuild yet. Earlier prototypes were never tested against real services. |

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
