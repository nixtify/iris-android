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
- The plan and the current phase are in `docs/ROADMAP.md`. Read it before feature work; the PR that finishes an item updates the status table there.
- "Only AI" is the default mode: a new capability is a tool for the model first, a Brain label only for what must work offline (core `docs/adr/0008`).
- Tools return data and the model writes the answer. Cards are built from the data, never by parsing the answer text.
- Other apps: use their MCP server if they have one (Settings › Integrations, core crate `iris-mcp`), otherwise their public provider behind one adapter (Tasks.org `org.tasks.api`). No per-app logic in the agent path.
- One model runs the assistant (one slot, Venice); there are no tiers. Only the reasoning level changes with the request. Research is the one tool with its own model setting.
- Everything runs in the app's process: no VM, no bundled Linux, no coding agent on the phone. Only the model is remote.
- In AI mode Iris has no fixed sentences. Interim messages and answers come from the model (`say` events); the app only merges and shows them. `PersonaPack` templates are for the Brain's offline replies.
- A persona pack changes wording, never behaviour: do not branch on the persona in capability code.
- Tokens and keys are added in the HTTP layer for their own host only and never cross into the core.

# Gotchas
- `-Piris.abis=arm64-v8a` builds the core for one ABI. Without it every build compiles the core four times.
- The Brain loads `libonnxruntime.so` from the `onnxruntime-android` dependency; `verify<Variant>NativeLibraries` stops an assemble whose APK lacks it or the core's `libiris_ffi.so` for one of its ABIs.
- The `core` submodule must point at a commit on iris-core `main`, never at a branch commit (branches are deleted after merge).
- Cleartext HTTP is allowed for `127.0.0.1` only (local MCP servers such as Metrolist). Do not widen it.
- Metrolist's MCP server only runs while its UI exists; an unreachable server is a normal case, not an error to log as a crash.

# Git and releases
- Branch from `main`, open a PR, squash-merge; GitHub deletes merged branches. Stack dependent PRs on each other.
- Merge only when the user says "merge". Release only when the user says "release" (skills `preview-release`, `release`).
