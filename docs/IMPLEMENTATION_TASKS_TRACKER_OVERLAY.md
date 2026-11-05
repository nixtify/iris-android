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

Local pure checks:18 passed against the production school projection, date parser and assistant
invocation logic (Kotlin CLI, domain record declarations extracted unchanged from UntisModels;
no WebUntis parser/network/Android execution). Kiyori snapshot/range tests:9 passed with actual
JUnit4 and Kotlin serialization; the provider also type-checks against a separately compiled domain.

First Iris CI42002430764 compiled app Kotlin but failed before full testing/assembly because the
import had no native gitlinks. First Kiyori focused CI42002290924 failed at a cross-module nullable
smart cast, now reproduced and corrected. Neither failed run is an APK/device success.
Full CI results remain pending. The existing README test count is historical.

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

Local probes:36 production helper checks (tasks/date/school/invocation),35 additional next-lesson/
routing/selection checks, and9 Kiyori snapshot JUnit tests passed. These overlap JVM cases; they
are not extra device tests. Full source-context notes and final build links follow after CI.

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
additional correction; final verification must use the newer source.
