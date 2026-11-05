# Tasks.org, tracker, overlay and school timetable

Work starts from `main` / `claude/anisync-base` at `2f2e876a` (2026-11-05).
The legacy branch is not changed.

## Implementation and acceptance

1. Read Tasks.org locally through its permission-protected provider, following Kvaesitso's
   `org.tasks/todoagenda` integration. Keep the optional CalDAV route. Show missing access explicitly;
   a hand-over to Tasks.org is never reported as a saved task. Add DE/EN date/phrase tests.
2. Open the existing translucent assistant from Android's assistant role, ASSIST and VOICE_COMMAND.
   Repeated invocations must work. Draw a fading shadow in the lower half only and allow a larger
   conversation panel within the available screen/keyboard space. No overlay polling/service.
3. Implement the tracker contract in Kiyori (`animine-ai/Anihyou`) and update Iris for its actual
   `app.kiyori` application IDs. Read only cached data, with explicit permission, bounded queries,
   account checks, no credentials and no network request on behalf of the reader. Do not turn
   missing cached data into an empty confirmed list. Keep Kiyori's AI context in its central repo.
4. Use one pure timetable projection for cards, text, speech and room selection. Timed exams and
   events replace overlapping lessons by default. An explicit alternatives question shows those
   lessons beside the event. Longer events get taller blocks; room names are deduplicated.
5. Run JVM tests and the optimized `stablePerf` build. Publish actual results and a test APK through
   GitHub. No emulator/phone is available: permissions, gestures, providers, speech and layout on
   the Pixel remain device acceptance items.

## Verification

Source for the current feature build: `e4cffe757324091f733c482320355e1872ef2b5d`.
[Final full CI run42011608982](https://github.com/madebycli/Iris/actions/runs/42011608982)
**SUCCESS**. Actual job127191950743 logs read: **722 JVM tests,0 failures/errors/skips**;
`testStableDebugUnitTest` and `assembleStablePerf` passed. The workflow checked that all six
new regression classes were present, verified the ARM64 APK with apksigner, and published
[GitHub Release iris-anisync-e4cffe75](https://github.com/madebycli/Iris/releases/tag/iris-anisync-e4cffe75).

All five release assets are uploaded: APK, SHA256SUMS, TEST_RESULTS.json, APK_VERIFICATION.txt,
and raw UNIT_TEST_REPORTS.zip. The release is a non-draft prerelease. APK size59,547,483bytes,
GitHub asset SHA256`4ca5f09447f57cf431e38984602ccdd5cee6facd59d0eda59d0e1d9014be8920`.
This is CI assembly/signature verification, not installation or runtime verification on a Pixel.
The repository is private; download requires a signed-in GitHub account with access.
[Machine-readable verification](../reports/2026-11-05/iris-test.json).

Local probes passed against production helpers:36 tasks/date/school/invocation checks,35
next-lesson/routing/selection checks, and19 final room-direction/cover-policy checks. These
partly overlap the Gradle tests and are not additional Android/device tests. Earlier school
probes used domain record declarations extracted unchanged from UntisModels, not its network
parser. Local Kiyori tests:9 real JUnit4 snapshot tests with serialization; provider also compiled
against a separately compiled domain module and Android SDK. 

Kiyori source `c956190ffea91cc945924c0a72d8ebc87c148b48`: focused CI
[42003573770](https://github.com/animine-ai/Anihyou/actions/runs/42003573770) **passed1040 tests
(195+845),0 failures/errors/skips**, including9 snapshot tests. App and AndroidTest Kotlin compiled.
Foss APK/lint job127166805207 in V3 run42003573750 succeeded; the entire V3 gate is not passed
because separate legacy Room schema-export jobs failed. No own provider runtime/device test.

Kiyori ARM64 debug APK was actually downloaded from GitHub artifact13403954325; archive SHA-256
matches GitHub, APK signature verifies and the manifest has the expected dangerous read permission,
exported provider and isolated `:tracker` process. Package `app.kiyori.debug`, version138,
`1.8-DEBUG-c956190f`. [Hashes and build evidence](../reports/2026-11-05/kiyori-tracker.json).
This is a separate debug test app, not a signed stable Kiyori update. Its context/handoff was
updated in its own central `animine-ai/master-context` project, not copied into its app repo.

First Iris CI42002430764 compiled app Kotlin but failed before full testing/assembly because the
import had no native gitlinks. First Kiyori focused CI42002290924 failed at a cross-module nullable
smart cast; corrected in c956190f. Neither failed run proves a successful APK/device test.

## Device checklist

- Grant Tasks.org read access in Services; list all tasks and tasks due tomorrow, open a task,
  and hand over a new task. Denied permission must not cause a network fallback.
- Select Iris as the digital assistant. Invoke from another app using the configured system
  gesture (long Home with three-button navigation where supported); invoke twice and cancel.
  Check keyboard, landscape, back/outside tap, large text and the lower-half gradient.
- Install the matching Kiyori build; refresh its list normally, grant Iris tracker permission,
  ask for releases and backlog; revoke permission, sign out and switch accounts.
- Ask for the normal timetable, then the lessons replaced by an exam/trip. Compare dates,
  lengths, side-by-side alternatives and room speech with actual Untis data.

## Conversation-feedback extension

The owner supplied a conversation log. It is not committed; only non-personal command phrases are
used in tests, with invented lesson names/teachers/rooms. NEXT_LESSON selects a single upcoming
lesson across the requested days; current/now may select the running lesson. Room queries share
that selection. Cancelled future lessons are skipped; an exam/event replaces ordinary lessons.
A large single-lesson card shows subject, date, time, room and teacher. "Show" as an imperative
no longer makes a room/class question an anime query. School routing precedes tracker routing.
"Time table", "my next lesson/hour", "next room", "my room", German equivalents and "class test"
are covered. Ambiguous "We have to go" needs the short school context; unknown inputs do not
silently erase it. "Next class test" narrows to one exam. No live timetable values are invented.

Foreground changes: main/overlay visibility is reference-counted; only a resumed UI owns a Lumo
web host. The overlay mounts it only after cloud consent and provider selection. Pausing a
conversation cancels microphone, answer and speech. Passive system assistant binding does not
start speech warm-up; initialization is deferred to a visible activity.

Earlier source27e91135 passed697 JVM tests and built/verified the optimized APK in CI42004146083.
The job then failed only because the account's Actions artifact storage quota was exhausted;
no release was published. Distribution now goes directly to GitHub Release assets, including
raw JVM XML reports, without deleting any user's artifacts. This earlier build does not verify
these newer conversation/foreground changes; a new full run is required.

Local probes overlap the Gradle cases and are not extra device tests. The final build and
verification links above are the authoritative result for the current source.

CI42008259689 compiled the new app and ran715 JVM tests; one existing room-intent regression
failed (a directions question had started selecting the running lesson). That distinction is
restored: directions/next select the upcoming lesson; explicit now/current or bare my-room
may select the running one. A regression test covers both. No APK was built by that failed run.

Final privacy audit found that the pre-existing MediaListCard fetched HTTPS cover URLs without
separate consent when a local tracker list became available. Remote covers now require a new,
default-off Anime-tracker switch; existing lyrics/translation consent is not broadened. The card
observes revocation and stops rendering remote models. Six pure policy tests cover local/remote,
malformed URLs, unsafe schemes and revocation. Empty tracker answers explicitly describe only
the saved next-known-episode scope. Source e6181a4a passed its JVM step but is superseded by this
additional correction. The final successful run above verifies the newer source including this fix.

For complete on-phone steps, expected commands and provider/permission caveats, see
[DEVICE_ACCEPTANCE.md](DEVICE_ACCEPTANCE.md). In particular, next/current lessons are distinct,
read permissions do not imply image-network consent, and no school account failure is replaced
with invented data. Local full Gradle execution was blocked by wrapper download connectivity;
the full Android verification is performed in GitHub CI.
