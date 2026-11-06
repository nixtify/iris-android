# Iris integration: draft for Kiyori (NOT compiled, NOT tested)

Written without being able to build Kiyori. Treat every file as a design draft that must be adapted to the real classes and verified on a device.
The specification is `TRACKER_INTERFACE_V2.md`. Iris (client side) already implements it, with the Iris-side switch off by default.

## What to do in the Kiyori repository
1. Copy the permission and strings (`AndroidManifest.snippet.xml`, `strings.snippet.xml`) into `app/`.
2. Replace/extend `app/src/main/java/com/axiel7/anihyou/TrackerProvider.kt` with `TrackerProvider.v2.kt`: it adds `call()` (capabilities, set_progress, set_status, refresh)
   and the `calendar` path, keeps the existing credential-free snapshot reading, and adds the extension columns.
3. Add `TrackerActionReceiver.kt` (main process, not exported): receives the explicit broadcast from the provider and runs the change through the normal list-update
   path (the same use case the edit-media screen uses; TODO name), then re-publishes the snapshot. Never perform network work inside the provider process.
4. Snapshot: extend `TrackerEntry` (core/domain/.../TrackerSnapshotStore.kt) with `releaseSource`, `previousAiringAt`, `releaseCheckedAt` and fill them where the
   normal list screens call `recordPage`, using the extension release data: `private/release-data` (`RoomReleasePresentationRepository`, `FileExtensionPostponementStore`)
   already knows extension times and postponements; the extension time wins over AniList's and the old time is kept as `previous_airing_at` when it moved.
5. Calendar snapshot: write what the calendar screen shows (after the user's calendar filters) into a second small file `calendar.json` (same atomic store pattern,
   limits 31 days x 500 rows) whenever the calendar screen loads or refreshes; `scope=mine` filters it to CURRENT/REPEATING. The provider never queries the network.
6. `refresh` should enqueue the existing refresh worker (lists + extension sync) at most once per 15 minutes.
7. Tests: pure tests for argument validation, rate limiting, range limits and the snapshot additions; a device test for the permission prompt and the real roundtrip.

## Rules that must hold
- Separate permissions for read and write, both `dangerous`, revocable. No SQL, no free-form arguments, unknown methods throw.
- Writes touch one show per call, only shows already on the user's list, only progress and the five statuses; no delete, score or notes.
- Results never contain titles, account ids or tokens. Log only method name and result code.
- At most 30 writes per hour per calling uid; `refresh` at most once per 15 minutes.
