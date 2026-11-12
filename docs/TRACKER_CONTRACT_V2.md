# Tracker interface v2 (proposal for Kiyori; Iris already speaks it, falls back to v1)

Goal: let a voice assistant (Iris) do a few precise, permissioned things with Kiyori, in the spirit of how Tasks.org shares data
with other apps: separate Android permission per direction, fixed methods, tiny payloads, no account data, user stays in control.
Nothing here is implemented in Kiyori yet; this file is the specification and `kiyori-patch/` holds a first, UNCOMPILED draft.

## Permissions (declared by Kiyori, requested by the client at runtime)
| Permission | Allows |
| --- | --- |
| `<applicationId>.permission.READ_TRACKER_DATA` (exists) | `query()` on `watching`, `airing`, and the new `calendar` |
| `<applicationId>.permission.WRITE_TRACKER_ACTIONS` (new) | `call()` with exactly the methods below, nothing else |
Both are `protectionLevel="dangerous"`, with a label and description in Kiyori's language files. The user can revoke either in Android settings.

## Discovery
`call("capabilities")` (read permission is enough) returns a Bundle:
`contract_version=2`, `write_progress`, `write_status`, `refresh`, `extension_times`, `calendar` (all Boolean). A v1 Kiyori throws
`IllegalArgumentException`/returns null, and the client then behaves as v1 (read only).

## New read path: calendar (what Kiyori's own calendar screen shows)
`content://<applicationId>.tracker/calendar?from=<epoch s>&to=<epoch s>&scope=mine|all`
- `scope=mine` (default): only entries on the user's CURRENT/REPEATING list.
- `scope=all`: exactly the entries Kiyori's calendar screen shows for that range **with the user's current calendar filters applied**
  (not "every anime that exists"). The client sends `all` only when the user explicitly asks for everything.
- Past days are allowed (history, "what aired yesterday"); the range is half-open `[from,to)`, at most 31 days, at most 500 rows.
- Columns: `media_id`, `title_romaji`, `title_english`, `cover_url`, `episode`, `airing_at`, `in_my_list`, `list_status`, `site_url`,
  and the extension-aware columns below. Cursor extras as in v1 plus `scope`.

## Extension release times and shifts (additive columns, also on `watching` and `airing`)
`release_source` (`anilist` | `extension:<providerId>`), `previous_airing_at` (epoch s, only if the time was moved; null otherwise),
`postponed` (0/1), `release_checked_at` (epoch s of the last extension sync). When an extension supplies a time it wins over AniList's and
`release_source` says so. Clients show "verschoben von ... auf ..." only when `previous_airing_at` is set.

## Write methods (`ContentProvider.call(method, arg, extras)`), WRITE permission required
| Method | Extras | Effect |
| --- | --- | --- |
| `set_progress` | `media_id` (long), `progress` (int) | sets the watched episode count of one show that is already on the user's list; 0 <= progress <= total (if known) |
| `set_status` | `media_id` (long), `status` (`CURRENT`,`PLANNING`,`COMPLETED`,`PAUSED`,`DROPPED`) | changes the list status of one show already on the list |
| `refresh` | none | asks Kiyori to refresh its lists and extension release times; Kiyori may refuse (`ok=false, error=rate_limited`), at most once per 15 min |
Result Bundle: `ok` (Boolean; true means the request was ACCEPTED, Kiyori carries it out asynchronously in its main process and the read paths reflect it after the next snapshot refresh), `error` (`not_in_list`|`invalid`|`rate_limited`|`signed_out`|`failed`), nothing else. No titles, no account id, no tokens.
Rules for Kiyori: one show per call; at most 30 writes per hour per caller uid; reject unknown methods/extras; never add, delete or
score; log only the method name and the result code. The write is carried out by Kiyori's normal list-update path in its main process
(the provider process stays credential-free) and the tracker snapshot is refreshed afterwards so reads agree with the write.

## What the client promises
Iris asks the user in the chat before every write ("Soll ich bei X den Fortschritt auf Folge 5 setzen? Kiyori bekommt nur die Anime-Nummer
und diese Zahl."), sends at most 10 writes per hour, never sends titles or any account data, and defaults all reads to the user's own list.
