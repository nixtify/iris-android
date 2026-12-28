# The Rust core in this app

The assistant's logic lives in its own repository, [iris-core](https://github.com/madebycli/iris-core),
included here as the git submodule `core/` at a fixed commit. Architecture, roadmap and the
decision records are in that repository (`docs/`).

What this app contributes:

- `app/src/main/java/app/iris/core/CoreBridge.kt` implements the core's `Phone` on the app's own
  database (`LocalStore`) and scheduler (`ReminderScheduler`). The trained network is the core's own (`iris-brain`); `BrainRuntime` only
  says when to load and release it.
- `CoreWorkspace` is the only place that opens the core's own file (`filesDir/core/workspace.db`), once per process. It moves
  the notes of the old table there (`OldNotes`) before anything reads or writes notes, and hands the open workspace to the
  assistant. The page (`app.iris.notes`) and the model's tools work on the same rows; `NoteBook` is the page's way to them.
  A test keeps every other Kotlin file from naming the core's files.
- Settings › Services › **New engine (experimental)** switches the core on. Off by default.
  With it on, `Assistant.respondInternal` asks the core first; whatever the core does not claim
  goes the Kotlin way.
- Gradle's `irisCore` task runs `core/build-android.sh` before every build. It writes the native
  library to `app/src/main/jniLibs` and the Kotlin bindings to `app/src/main/java/uniffi`
  (both generated, not committed).
- `CoreBridgeTest` runs a sentence through the assistant into the core on the JVM.

Updating the core: `git -C core pull`, run the tests, commit the new submodule pointer.
