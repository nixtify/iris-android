# Repositories and branches of the Iris project

Which repo or branch is which. Keep this file identical in every repo that has it.

| Where | What it is | State |
|---|---|---|
| `madebycli/Iris`, branch `claude/anisync-base` | **The rebuild.** Iris on top of AniSync's real UI code (Material 3 Expressive). Single module, package `com.anisync.android` for the UI, `org.stypox.dicio.iris.*` for ported assistant logic, `app.iris.*` for new Iris code. App id `app.iris`. | UI shell done and installable; assistant backend being ported in phases |
| `madebycli/Iris`, branch `claude/iris-assistant-core` | **The proof of concept.** Dicio + Marmalade STT/TTS based assistant with Lumo/OpenRouter, memory, Untis, weather, calendar. Has the working backend, but its own, different UI. Source of everything that is being ported into the rebuild. | Frozen reference; bug fixes only |
| `madebycli/iris-ui` (planned, private) | **Design repo.** A copy of the rebuild's UI shell without any backend work, so the design can be refined with another tool or AI without touching the assistant code. Changes come back by pull request into `claude/anisync-base`. | Waiting for the repo to be created |
| `Marco-9456/AniSync` (upstream, GPL-3.0) | The UI base. Imported unchanged as the first commit of `claude/anisync-base` (see `UPSTREAM.md`). Not modified there. | Upstream |
| `Stypox/dicio-android`, `marmalade-stt`, `marmalade-tts` (upstream) | Assistant framework and speech engines used by the proof of concept. | Upstream |

Not touched by this project: Kiyori, AI-Usage-Android (read only reference).

## Rules for the design repo

- Only UI: `ui/theme`, `presentation/**`, resources. No assistant logic, no secrets.
- Use AniSync's existing components (`CollapsingTopBarScaffold`, `SettingsScreenScaffold`,
  `SettingsGroup`, `RoundedIconButton`, `AppModalBottomSheet`, ...). A new look that does not come
  from them is a defect.
- Every new screen must follow the Look and feel settings (palette, avatar shape, bottom bar
  style and corner radius).
- GPL-3.0 applies to everything.
