---
name: verify
description: Check a change to the Iris Android app before calling it done or opening a PR. Use after editing Kotlin, resources, Gradle files or the core submodule.
---

Run from the repository root and report each result as it came out (passed, failed, or not run and why):

1. `./gradlew :app:testStableDebugUnitTest -Piris.abis=arm64-v8a --console=plain`
2. For UI changes, also the render tests: add `-Piris.uiTests=true`. Look at the rendered images the tests write before saying the UI is right.
3. If the core submodule moved: `cd core && cargo test --workspace --locked`.
4. When a device test is needed (microphone hand-off, notifications, permissions, other apps), say so plainly. A host render or a JVM test does not prove behaviour on a phone. Offer the `Pixel test APK` workflow (manual) for an installable build.

A full build can take long here; if the environment cannot build Android at all, say which step could not run instead of claiming it passed.
