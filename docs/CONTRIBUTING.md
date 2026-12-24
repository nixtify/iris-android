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

## Something new the phone does for the model (a capability)

An action with `exec = "host"` in one of the core's modules (`core/modules/<module>/module.toml`) is carried out here, by one class in
`app/src/main/java/app/iris/capabilities/<module>/`:

1. Implement `Capability`: `action` is the core's id, `run` calls a service in `app/iris/skills/` and gives back a `HostResult`. Its data and error
   codes are the ones in the core's `docs/AI_INTEGRATION.md`, "What the phone returns". No sentences: the model writes them.
2. Bind it in the module's own `<Module>Bindings.kt` (`@Binds @IntoSet`). There is no list to extend.
   An action that asks first, or touches one thing by its name, also implements `prepare`: it looks up what is meant before the question and
   changes nothing. `Prepared.Ready` carries the real name into the question and the call, whether a yes is needed (`ask`), and the online
   service the yes would also allow (`consent`); `Prepared.Refused` gives the error back without asking.
3. An action with `risk = "read"` sets `endsWithTurn = true`: it ends at once when the user ends the turn, everything else is finished first. What is not
   `read` counts for "undo" (`acts`). Catch
   no `CancellationException` (a bare `catch (e: Exception)` does), or it goes on.
4. Keep nothing between two calls; lookups run at the same time. `ambiguous` names its `choices`, and a call with exactly one of them hits.
   Threads, the time limit and exceptions are handled in `Capabilities`.
5. An offline answer calls the same capability and makes its sentence from the data (`DeviceAnswers`).
6. Test success and every error (`AgentDeviceCapabilitiesTest`). `AgentCapabilityListTest` fails while an action of the core has no
   capability. Tests that reach one run with `application = HiltTestApp::class`.
