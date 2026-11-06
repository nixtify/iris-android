# Anime tracker interface (read-only)

A tracker app (an AniList client such as Kiyori/AniHyou) can share the signed-in user's anime data with other apps on the
same phone through a **read-only Android content provider**. The interface is generic: it names no client app, and the
tracker needs no knowledge of Iris. Any app that holds the read permission can use it.

## Provider
- Authority: `<applicationId>.tracker`
- Read permission (declared by the tracker, runtime, `dangerous`): `<applicationId>.permission.READ_TRACKER_DATA`
- Nothing can be written. No network access is implied for the reader; the tracker serves what it already has.

## `content://<authority>/watching`
The user's list entries with status CURRENT or REPEATING.

| column | type | meaning |
|---|---|---|
| `media_id` | long | AniList media id |
| `title_romaji`, `title_english` | text | titles (`title_english` may be null) |
| `cover_url` | text | https cover image |
| `progress` | int | episodes the user has watched |
| `episodes_total` | int? | total episodes if known |
| `latest_episode` | int? | latest episode that has aired |
| `next_episode` | int? | next episode to air |
| `next_airing_at` | long? | epoch seconds of that airing |
| `site_url` | text | https page of the show (the tracker app opens its own page for it) |

## `content://<authority>/airing?from=<epoch s>&to=<epoch s>&mine=1`
Next known episodes in the half-open range `[from,to)`, at most31 days. `mine=1` uses the watching list. The Kiyori implementation explicitly rejects `mine=0`; it does not pretend to supply a global or complete future schedule.

| column | type | meaning |
|---|---|---|
| `media_id`, `title_romaji`, `title_english`, `cover_url`, `site_url` | | as above |
| `episode` | int | episode number |
| `airing_at` | long | epoch seconds |
| `in_my_list` | int | 1 if on the user's list |
| `list_status` | text? | `CURRENT`, `PLANNING`, ... |

## How Iris uses it
- Iris finds an installed tracker by the authority `<package>.tracker` (known packages are listed in `TrackerService.KNOWN_PACKAGES`)
  and asks for the read permission in Settings, Services, Anime tracker.
- "Which anime comes out today?" reads `airing`, "what am I behind on?" reads `watching` (`latest_episode - progress`),
  "when does X air?" matches the spoken title against both lists with a forgiving fuzzy match.
- Answers are drawn as a list with covers; tapping a row opens `site_url`, which the tracker app handles itself.
- Only English titles are read aloud (the voice garbles Japanese ones); the list shows everything.

## Result metadata

Kiyori returns cursor extras `tracker_status=ok|cache_missing|signed_out|unsupported`,
`contract_version=1`, `scope=watching` and `cached_at_millis` (publication time, not live freshness).
Iris checks status before treating an empty list as data. No network refresh is triggered.
All cached pages must be complete. Unknown latest episode counts do not mean caught up.
Remote cover images require the separate **Download anime covers** switch (default off) in
Services, Anime tracker. The local provider permission never implies permission for HTTPS image
requests. Disabling covers removes remote image models from existing cards; unsafe URL schemes
are rejected. A missing airing result describes only the saved next-known-episode scope.

## Tracker side (implemented 2026-11-05; device acceptance pending)

The provider is implemented in `animine-ai/Anihyou` as `TrackerProvider`, with a separate
`:tracker` process and credential-free account-bound snapshots. Actual package IDs are
`app.kiyori` and `app.kiyori.debug`; Iris declares both read permissions and package visibility.
The main app publishes existing list results; the provider process skips networking and schedulers.
Refresh the watching list in the matching new Kiyori build before granting Iris access.

### Historical draft
`docs/tracker/TrackerProvider.kt` and `docs/tracker/AndroidManifest.snippet.xml` are a draft implementation for the
Kiyori/AniHyou code base (Koin, `MediaListRepository`). These historical drafts are not the shipped implementation. The actual provider and snapshot
store were implemented and compiled in Kiyori at `c956190f`; see its `docs/TRACKER_INTERFACE.md`.
Runtime permission/provider acceptance on the phone remains open. Do not copy the older draft over it.

## Version 2 (proposal; Iris speaks it when the tracker offers it)
See `TRACKER_CONTRACT_V2.md`: a `calendar` read path (past days, own list or what the tracker's calendar screen shows with its filters),
extension-aware columns (`release_source`, `previous_airing_at`, `postponed`), and three permissioned actions (`set_progress`, `set_status`,
`refresh`) behind a separate `WRITE_TRACKER_ACTIONS` permission. Iris-side switch default off; every change is confirmed in the chat; at most
ten per hour; only a show number and one value are sent. The Kiyori-side draft lives on the branch `reference/kiyori` (`iris-integration/`).
