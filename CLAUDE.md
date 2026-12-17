# Commands
- First checkout: `git submodule update --init --recursive` (the Rust core is the submodule `core/`)
- Unit tests: `./gradlew :app:testStableDebugUnitTest -Piris.abis=arm64-v8a`
- With UI render and end-to-end tests: add `-Piris.uiTests=true`
- Optimised test APK for a phone: `./gradlew :app:assembleStablePerf -Piris.abis=arm64-v8a`
- Core alone, without Android: `cd core && cargo test --workspace --locked`
- Needs JDK 21, Android SDK (compileSdk 37), NDK 26.3.11579264, CMake 3.22.1, Rust with the Android targets and `cargo-ndk`.

# Conventions
- Logic that does not need Android belongs in the core (`core/`, repo iris-core). This app keeps the UI and what only Android can do. The direction is in `core/docs/adr/0007-tools-modules-skills.md`: native tool calling, capabilities as tools, no new JSON-plan code.
- New Kotlin code goes under `app.iris.*`. `com.anisync.android` (AniSync) and `org.stypox.dicio` (Dicio) are inherited package names that will be renamed; do not copy their patterns into new packages.
- Never change `applicationId`: installed apps would stop receiving updates.
- One responsibility per file, and keep files under 400 lines where possible: a reviewer reads a file whole, and an AI working on it holds it in its context. CI fails a PR that adds or changes a `.kt` file of more than 600 lines (`scripts/file-size.py`); files that were longer before are in `.github/file-size-allowlist.txt` and may only shrink.
- User-visible text lives in string resources, English and German.
- No personal data in code, tests, fixtures, screenshots or logs; use invented examples.
- Code or assets from other projects must be GPL-3.0 compatible and listed in `NOTICE.md` and in Settings › About.
- Nothing goes online without the user's consent, and every online feature names its service.

# Gotchas
- `-Piris.abis=arm64-v8a` builds the core for one ABI. Without it every build compiles the core four times.
- The Brain loads `libonnxruntime.so` from the `onnxruntime-android` dependency; `verify<Variant>OnnxRuntime` stops an assemble whose APK lacks it.
- The `core` submodule must point at a commit on iris-core `main`, never at a branch commit (branches are deleted after merge).

# Git and releases
- Branch from `main`, open a PR, squash-merge; GitHub deletes merged branches. Stack dependent PRs on each other.
- Merge only when the user says "merge". Release only when the user says "release" (skills `preview-release`, `release`).
