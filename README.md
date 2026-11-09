# Iris

This work branch is based exclusively on `brain/v1` at `417508dc`. New work:
[`codex/brain-v1-lumo-cloud-providers`](https://github.com/madebycli/Iris/tree/codex/brain-v1-lumo-cloud-providers).
See [cloud settings, implementation and verification](docs/BRAIN_V1_CLOUD_SETTINGS.md).
The local Brain/model/training remain unchanged; no older Iris branch was merged.

A private, offline-first voice assistant for Android (English and German), built on the
**AniSync** app shell (Material 3 Expressive) with **Marmalade** speech engines.

This is the current **AniSync-based** implementation on `main` and `claude/anisync-base`.
The old architecture remains on `legacy/main-before-anisync` and is not used here.

## Earlier AniSync test APK (historical)

The APK below predates this brain/v1 work. Use the new branch build linked in the cloud-settings document when available.

**[Current Pixel test APK: iris-anisync-e4cffe75](https://github.com/madebycli/Iris/releases/tag/iris-anisync-e4cffe75)**
(5 November 2026): `Iris-Pixel-arm64.apk`, 59,547,483 bytes. GitHub sign-in with repository
access is required. Full CI passed **722 JVM tests**, zero failures/errors/skips, assembled
`stablePerf`, verified the APK signature and uploaded all five release assets. No device test.


Pixel ARM64 test builds, SHA-256 checksums, APK signature reports and raw JVM results are published
as assets of [GitHub test releases](https://github.com/madebycli/Iris/releases).
Choose `Iris-Pixel-arm64.apk` from the matching AniSync release. Models/voices are downloaded in
Iris, not bundled in Git. Test builds use a temporary debug signature: an existing installation
may require backup/reinstallation if its signing certificate differs.

[Device acceptance guide (German)](docs/DEVICE_ACCEPTANCE.md) ·
[Implementation and actual verification](docs/IMPLEMENTATION_TASKS_TRACKER_OVERLAY.md)

Compiled/tested does not mean confirmed on a Pixel. The owner's conversation feedback identifies
real phrase-routing failures; the new fixes, permissions, provider round-trips, gestures, audio and
card layout still need device acceptance. No emulator or phone was used by this development run.

## Implemented areas

| Area | Implementation / limits |
|---|---|
| AniSync shell and unified settings | Material 3 Expressive, setup, model/voice downloads, chat, floating assistant. |
| Marmalade STT and TTS | Library engines and original upstream patch workflow retained; audio quality/startup requires device testing. |
| Local assistant | Small talk, time/date, notifications, contacts, media controls, search, calculator, flashlight and other existing skills. Alarms/timers hand over to the clock app; Android does not confirm timer creation. |
| Untis | Timetable/homework/exams/messages; **one large next/current lesson card**, room questions in DE/EN; exams/events replace overlapping lessons, alternatives on explicit request, repeated rooms deduplicated. Access depends on school/account rights. |
| Tasks.org | Local permission-protected reading with dated lists and cards; creation hands over to Tasks.org without claiming it was saved. Existing optional CalDAV remains. |
| Kiyori tracker | Local read-only account-bound snapshot interface implemented **on both sides**. Requires the matching Kiyori build, a normal list refresh and Android permission. Only next known upcoming episodes of the stored watching/repeating list, no full airing calendar. Remote covers have a separate default-off opt-in. |
| Weather / calendar | Existing Breezy Weather integration and calendar read/create with confirmation retained. |
| Online features | Optional Lumo/OpenRouter and song recognition/lyrics/translation; require the existing explicit activation/consent. No provider is silently enabled by these changes. |

[Tasks.org contract](docs/TASKS_ORG.md) · [Tracker contract](docs/TRACKER_CONTRACT.md) ·
[Port plan](docs/PORT_PLAN.md) · [Repository history](docs/REPOS.md)

## Build
Requirements: JDK 21, Android SDK (compileSdk 37), NDK 26.3.11579264 and CMake 3.22.1 for the speech modules.

```bash
git submodule update --init --recursive  # pinned native sources for the speech modules
./gradlew :app:testStableDebugUnitTest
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
