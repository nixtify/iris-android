# Rust core: where it stands and what comes next

Read [`ARCHITECTURE_CORE.md`](ARCHITECTURE_CORE.md) and the decisions in [`adr/`](adr) first.
The rules of the house: a behaviour is a spec line before it is code; no word of a language in
Rust; nothing is "done" without `cargo test` and `cargo clippy --all-targets` clean; the Kotlin
counterpart of a feature is deleted only after its sentences pass in the core.

## Done

- `iris-core`: pipeline with four tiers, language packs (de, en), time expressions (relative,
  clock, half/quarter, parts of the day, weekdays, dates, repetition), `Skill` / `Host` /
  `Store` contracts, replies with cards, dialogue state as data, repeating entries.
- `iris-skills`: **timer** (set, named, several at once, query, cancel, guided) and
  **reminder** (one sentence or guided time-first, list, next, per day, delete one / all with
  confirmation, repetition, destination Iris / task app / calendar / both with named task
  list and fallback to Iris when the app cannot be reached).
- `iris-cli`: terminal, fake phone, spec runner. 117 spec checks and 6 pipeline tests pass.

Not done, and nothing in the app uses the core yet: the Android app still runs the Kotlin
assistant. Nothing here was run on a phone.

## Next, in this order

Each task is self-contained. "Source" is the Kotlin that defines today's behaviour.

### 1. Lists and notes skill
Source: `app/src/main/java/app/iris/local/LocalCommand.kt`, `LocalActions.kt`; sentences in
`EndToEndTest.kt` and `FeatureStormTest.kt`. Start from `core/specs/pending/lists_de.spec` and
port the list and note sentences of those two tests into specs.
Must hold: "Einkaufsliste", "Einkaufszettel" and "Liste Einkauf" are one list named
"Einkauf"; "Spieleliste" is "Spiele"; several items in one sentence; "und noch X" continues
the last list for ten minutes; the "Noch etwas?" flow ends on a done-word and never stores
one; tick one / all / today's; delete one / all (asks first); read a list; notes add / read.
Done when: every such sentence of the two Kotlin tests passes as a spec.

### 2. SQLite store
A `SqliteStore` implementing `Store` (`rusqlite`, feature `bundled`) in a new crate
`iris-store`, reading and writing the table the app already has
(`app/src/main/java/app/iris/local/LocalStore.kt` defines it). Done when: the store tests of
`MemoryStore` behaviour pass against it and a database file written by the app is read.

### 3. The network in Rust (`iris-brain`)
Source: `app/src/main/java/app/iris/brain/*.kt` (tokenizer 52 lines, context features,
runtime), assets `brain/pieces.tsv`, `brain/meta.txt`; parity vectors
`app/src/test/resources/brain/golden.tsv`.
Port the tokenizer and the input features, run the ONNX file with the `ort` crate, implement
`Classifier`. The follow-up acts (`op_*`) need the previous turn: extend `Classifier::classify`
with a context argument and have the engine pass what the last reply was about.
Done when: the golden vectors match and `nlu/brain/eval.py`'s sets score as the Kotlin
runtime does. `brain.onnx` is never committed.

### 4. The boundary (`iris-ffi`) and the Android host
UniFFI crate exposing `process`, `fired`, registration of a host callback interface; Gradle
builds it with `cargo ndk` for `arm64-v8a`. Kotlin implements `Host` with what exists:
`ReminderScheduler.kt` (schedule), `TasksOrg.kt` / `CalDavTasks.kt` (tasks), `CalendarService.kt`
(calendar), settings. `Assistant.kt` asks the core first for the skills the core has and keeps
its own path for the rest, so the move is one skill at a time.
Done when: a timer and a reminder set by voice on a phone come from the core, and the
existing Kotlin tests still pass.

### 5. The remaining skills, one at a time
Alarms (`HalfDay::AsSaid`), calendar, weather, Untis / school, anime tracker, device controls,
music, navigation, calls, memory, small talk, knowledge / Lumo hand-off. For each: specs from
the Kotlin tests first, then the skill, then delete the Kotlin.

### 6. Training from the skills
`nlu/brain/build_data.py` reads each skill's `[training]` templates instead of `gen4.py`'s
hand-written ones; `eval.py` becomes a gate (no act may lose more than its noise margin
against the shipped network). The round of 2026-11-12 needed five resumed trainings to get
from 34 regressions to 4: train longer from the start and balance examples per act.

### 7. Reminders, the rest of the way
Snooze and "move it to six"; listing and deleting reminders that live in the task app or
calendar (needs `Host::tasks()` / `Host::delete_task()`); an untimed "remind me to buy milk"
offered as a list item; the default time for date-only reminders as a setting.

### Later
Third-party skills as sandboxed WASM modules with signed manifests, on the same `Skill`
contract (Ari's `ari-skill-loader` is the reference).

## Known gaps in what exists

- The classifier tier passes no context yet (task 3).
- `Host::has` is not checked against a skill's declared capabilities at registration.
- Clock format is 24-hour in both languages; the app's 12/24 setting is not read.
- English contractions ("what's") are not expanded during normalisation.
- Timer names come from "what is left of the sentence"; unusual wordings can leave a stray word.
