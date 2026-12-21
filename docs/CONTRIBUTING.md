# Contributing to Iris

Thank you for helping. Iris is free software under the GPL-3.0; by contributing you agree that your contribution is licensed the same way.

## Before you start
- Open an issue or a discussion for anything larger than a fix, so the direction is clear first.
- Read the [roadmap](ROADMAP.md) for the plan and the current phase, then [`ARCHITECTURE_CORE.md`](ARCHITECTURE_CORE.md), the direction in iris-core's [ADR 0007](https://github.com/madebycli/iris-core/blob/main/docs/adr/0007-tools-modules-skills.md) and, for language understanding, [`ARCHITECTURE_BRAIN.md`](ARCHITECTURE_BRAIN.md).
- Working with Claude Code: `CLAUDE.md` and the skills in `.claude/skills/` hold the commands and rules.

## Build and test
```bash
git submodule update --init --recursive
./gradlew :app:testStableDebugUnitTest
./gradlew :app:testStableDebugUnitTest -Piris.uiTests=true   # also the UI render tests
```
The end-to-end tests (`EndToEndTest`, real Brain, no UI) run with `-Piris.uiTests=true`. They load the Rust core as a desktop library and ONNX Runtime 1.28 for
its network; Gradle takes the desktop library out of the Maven artifact `com.microsoft.onnxruntime:onnxruntime:1.28.0` (task `ortHostLib`), nothing to install by hand.
Requirements: JDK 21, Android SDK (compileSdk 37), NDK 26.3.11579264, CMake 3.22.1.

## Rules
- **No personal data** in code, tests, fixtures, screenshots or logs: no real names, schools, teachers, rooms, addresses, contacts, tokens or recordings. Use invented examples.
- **Licenses first.** Code or assets taken from another project must be GPL-3.0 compatible, keep their copyright and license notice, and be listed in [`NOTICE.md`](../NOTICE.md) and in the app (Settings, About). Say what changed.
- Nothing goes online without the user's consent; new online features name the service they use.
- Keep changes small and tested. Add a unit test for behaviour you change; UI changes should come with a render test.
- Text the user sees belongs in the string resources, in English and German.

## Pull requests
Describe what changed and why, and mention how you tested it (device, Android version). Do not include generated files, keystores or build output.

## The Rust core

The assistant's logic is moving into [iris-core](https://github.com/madebycli/iris-core), a git
submodule at `core/` (`git submodule update --init core`). Building the app builds the core, so
you need Rust (`rustup target add aarch64-linux-android`), `cargo install cargo-ndk` and an
Android NDK. `cd core && cargo test` runs the core's tests on your machine without Android.
See `docs/ARCHITECTURE_CORE.md`.
