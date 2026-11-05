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
