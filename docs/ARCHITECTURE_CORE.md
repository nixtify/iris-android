# The Rust core in this app

The assistant's logic lives in its own repository, [iris-core](https://github.com/madebycli/iris-core),
included here as the git submodule `core/` at a fixed commit. Architecture, roadmap and the
decision records are in that repository (`docs/`).

What this app contributes:

- `app/src/main/java/app/iris/core/CoreBridge.kt` implements the core's `Phone` on the app's own
  database (`LocalStore`) and scheduler (`ReminderScheduler`). The trained network is the core's own (`iris-brain`); `BrainRuntime` only
  says when to load and release it.
- Settings › Services › **New engine (experimental)** switches the core on. Off by default.
  With it on, `Assistant.respondInternal` asks the core first; whatever the core does not claim
  goes the Kotlin way.
- Gradle's `irisCore` task runs `core/build-android.sh` before every build. It writes the native
  library to `app/src/main/jniLibs` and the Kotlin bindings to `app/src/main/java/uniffi`
  (both generated, not committed).
- `CoreBridgeTest` runs a sentence through the assistant into the core on the JVM.

Updating the core: `git -C core pull`, run the tests, commit the new submodule pointer.
