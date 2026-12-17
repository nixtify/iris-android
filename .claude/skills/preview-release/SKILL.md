---
name: preview-release
description: Publish a preview of the Iris app as a GitHub pre-release. Only when the user asks for a preview release.
disable-model-invocation: true
---

1. Make sure `main` has everything that should be in it (open PRs merged by the user) and the last CI run on `main`'s PRs passed.
2. Pick the version: the app's `versionName` from `app/build.gradle.kts` plus `-preview.N`, where N is one more than the highest existing `v<versionName>-preview.*` tag (`gh release list`).
3. Start the workflow: `gh workflow run release.yml -f channel=preview -f version=<version>` and follow it with `gh run watch`.
4. When it finishes, give the user the release link (`gh release view v<version> --json url`). Do not post APKs in the chat.
5. If it fails, read the failing step's log, say what broke, and do not retry blindly.
