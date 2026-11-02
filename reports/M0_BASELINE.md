# M0 automated baseline – 2026-11-02

Base commit: 082ea8ac, branch codex/alexa2-m0-m1.

Successful command: `cd dicio && ./gradlew :app:testDebugUnitTest :app:assembleDebug --no-daemon --max-workers=1 -Dorg.gradle.jvmargs=-Xmx1536m -Pkotlin.compiler.execution.strategy=in-process -I ../tools/dev/gradle-init-maven-mirror.gradle`.

Build successful in 1m46s (incremental retry). JUnit XML: 35 tests, 0 failures/errors, 0 skipped. Previous unmodified attempts ran the tests but died during the build; Linux cgroup reported OOM kills. No product-code changes were needed. Old generated STT output was cleaned via Gradle after preserving its APK; build caches were relocated without deleting tools. The final command reused valid test outputs from the same unchanged source tree.

APK SHA-256: `d0c61d617fb91809190740b2107e299d74c75585e1dd37a4ce83d4703b88db9b`. No APK committed.

`python3 tools/dev/generate-language-matrix.py --check`: passed. Matrix describes sentence variants, not real language quality.

**M0 device criterion remains OPEN:** no connected Pixel and no new user confirmation of the STT setup fix. No device, microphone, TTS or idle-power test performed. M0 is not fully accepted until that confirmation.
