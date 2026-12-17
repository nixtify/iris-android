---
name: release
description: Publish a stable release of the Iris app on GitHub. Only when the user says "release".
disable-model-invocation: true
---

1. Confirm with the user which version this is. Bump `versionCode` and `versionName` in `app/build.gradle.kts` and add the entry to `CHANGELOG.md` in a PR; the user merges it.
2. From the merged `main`: `gh workflow run release.yml -f channel=stable -f version=<versionName>` and follow it with `gh run watch`.
3. The workflow builds signed APKs for arm64-v8a, armeabi-v7a, x86_64, x86 and a universal APK, writes `SHA256SUMS.txt` and publishes release `v<versionName>`.
4. Give the user the release link. If a step fails, report the failing step and its log; do not delete or re-create tags without asking.
