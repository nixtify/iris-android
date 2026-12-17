---
name: core-update
description: Move the app to a newer iris-core (the core/ submodule), for example after an iris-core PR was merged or when the user asks to update the core.
---

1. The target must be a commit on iris-core `main`: `git -C core fetch origin main && git -C core checkout origin/main` (or the merged commit the user names). Never a branch commit.
2. Read what changed: `git -C core log --oneline <old>..<new>`. If `crates/iris-ffi` changed, the generated Kotlin bindings change too; the build regenerates them (`irisCore` task runs `core/build-android.sh`).
3. Adapt the Kotlin side where calls or JSON shapes changed (mainly `app.iris.core.CoreBridge` and its callers).
4. Run the `verify` skill.
5. Commit the submodule move together with the Kotlin changes in one PR, and name the core PR it follows.
