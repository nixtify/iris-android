# Handoff: intent network training (for the next AI or developer)

You are continuing work on **Iris**, an Android voice assistant (Kotlin/Compose/Hilt, GPL-3.0, repo `madebycli/Iris`, branch
`claude/anisync-base`). Read `nlu/README.md`, `nlu/rounds_report.md`, `nlu/BENCHMARK.md` first. Your job: make the small intent network
(`nlu/`, shipped as `app/src/main/assets/nlu/intent-model.txt`) understand the owner's way of speaking, **honestly measured**.

You have no `/goal` command. Treat the goals below as your standing objectives and re-check them after every round.

## Hard rules (the owner insists on these)
1. **Be honest.** Nothing here has been tested on a device. Never claim device success. Never report a score measured on sentences that
   were used for training or for diagnosing errors; say which sets are "development" and which are "certification".
2. **Tests use sentences that are not in the training data.** Held-out sets live in `nlu/data/` (`test`, `blind` .. `blind6`); `dataset.build_training`
   drops any training sentence identical to a held-out one. After you look at errors of a set, that set becomes a development set.
   Write a **new** certification set (`blind7.tsv` ...) after freezing the data, and report argmax accuracy AND precision at the confidence cutoff.
3. **Privacy.** No real school/Untis data, city names, contacts, accounts or Iris's own answers in data, logs or the online LLM context.
   Only invented examples; the owner's spoken sentences (not Iris's answers) are allowed (`data/real.tsv`).
4. No secrets, keystores, APKs in git. GPL-3.0 respected. Do not touch other repos (Kiyori, AI-Usage). Do not touch `legacy/main-before-anisync`.
5. The network is for **functions** (alarm, timer, calendar, tasks, school, music, battery ...). It must not become a chat or
   emotional-support model. "none" means: not a feature, hand over to the online AI (only with the owner's consent).

## What the owner wants (distilled from their spoken prompts; they dictate by speech-to-text, so expect damaged text)
- They speak **directly and in a short, intent-focused way**, like asking a person for a feature with an expected answer in mind:
  "kannst du mir einen Timer stellen", "wann habe ich morgen einen Termin", "wie sieht's morgen aus, habe ich frei",
  "erkennst du den Song", "bitte erkenne den Song, was läuft da für ein Lied". NOT vague slang like "hör mal was dudelt da" or "na du alter Freund".
- But the **same request can be phrased many ways**: short or long, polite, with subjunctive, passive, tag questions, idioms. The network must
  cope with "ausgeholt" (roundabout) sentences too. Both short and long forms must work, German and English, good grammar and bad grammar.
- **Must work (high priority):**
  - Battery idioms: "How much is left in the tank", "Am I about to run flat", "wie lange lädt mein Akku", "wie lange hält mein Akku noch".
  - Jokes: "Reiß mal einen Spruch" (nice to have). "Na du alter Freund" is NOT needed.
  - "I need a light, it's dark" -> flashlight on. "Pick up the music where I stopped" -> music resume. "Mach das Funknetz aus" -> system settings (wifi), NOT flashlight.
  - "Is Wednesday afternoon blocked" / "Wie sieht's morgen aus / habe ich frei" -> calendar READ, not create.
  - "**Remind me to call the plumber**" -> a **task** (never a calendar entry, never a phone call). Iris must then ask **when** ("Wann soll ich dich erinnern?"),
    take e.g. "Montag 13 Uhr" and hand task + time to the **task app** (Tasks.org, `ReminderTask.kt` + `Pending.ReminderWhen` in `Assistant.kt`). Whether Tasks.org
    parses the time from the title is unverified: check; if it does not, find a supported route (never invent an API).
  - Missing functions / knowledge questions: "I want Netflix" -> open_app (must work, currently weak: "I want Disney Plus" -> calculator 0.62).
    Knowledge questions ("wann wurde die Mauer gebaut") -> `none` (online AI), never an alarm.
  - Speech-to-text damage ("bad" sentences) must work too (point 5 of the owner's list): missing words, wrong endings, no punctuation, run-together words.
- The **confidence cutoff stays** (`NET_MIN_CONFIDENCE = 0.60` in `Assistant.kt`; below it or for `none` the online AI answers). But the owner wants the above
  sentences to land **above** the cutoff, so they work offline. Do not hide failures behind the cutoff; raise the confidence of correct answers with data.
- Don't optimise for slang/imagery ("hör mal was dudelt da"); optimise for how the owner really asks.

## Goals (re-measure after each round)
1. Held-out argmax accuracy >= 98 % on typical, exotic and abstract-grammar sets, EN+DE, good+bad grammar. **Not reached yet.**
2. Every "must work" sentence above is answered correctly **with confidence >= 0.60** (add a regression test list; paraphrases not in training).
3. Precision at the cutoff >= 98 % while coverage stays >= 90 %.

## Measured state (desktop, Python/sklearn model, honest labels)
| set | argmax | note |
|---|---|---|
| blind3 (typical, 194) | 97.9 % | |
| blind2 (exotic, 183) | 96.7 % | development set (errors were studied) |
| blind4 (exotic, 184) | 96.7 % | development set |
| blind5 (fresh, 87) | 94.3 % | development set |
| blind6 (owner's priorities, 45) | 97.8 % | written after round 8 data was frozen, but the owner's sentences themselves are in round8; weak evidence |
| round 6 abstract grammar | 91.3 % before training | |
| round 7 / 8 before training | 87.2 % / 91.4 % | first-contact scores, closest to real-world |
Cutoff 0.6 answers about 83-98 % of sentences at about 97.5-100 % precision. Remaining weak clusters: tasks_create vs memory_remember / calendar_create / call,
tasks_list vs school_homework, school_exams vs calendar_query, day_overview vs date, open_app vs system_settings/calculator, music_play vs pause/previous.

## Labels and the chain behind the network (read before touching labels)
The 61 labels (46 functions + 4 anime actions (progress, status, refresh, changes) + 11 smalltalk sub-labels, see `labels.py` `SMALLTALK`) are stable; **do not rename, merge or add a label without also changing the Kotlin side**, otherwise the label has nothing to run:
- `SlotReader.kt` (typed path): weather, time, date, alarm_set/next/list, timer_set/query/cancel, calendar_query/create, flashlight_on/off. Label + details -> typed request, no sentence re-parsing.
- `NetCommands.kt` (old path, being replaced step by step): everything else (school_*, tasks_*, open_app, search_web, call, navigation, music_*, anime_*, memory_*, ...). It builds a sentence the old keyword parsers re-read; this is where most end-to-end failures in the owner's logs came from.
- Reminders: `ReminderTask.kt` + `Pending.ReminderWhat/ReminderWhen` in `Assistant.kt` (task, asks what/when).
- You only train the labels. The owner/another session converts more functions to the typed path. New label ideas go in the report, not into the model file.
- Not solvable by training alone: short follow-ups ("and after biology?", "anything else?"). They need context (working memory), a Kotlin change.
- `data/real.tsv` now also contains the owner's spoken sentences from the net-only log (first-contact check before adding: 94.8 % argmax on 77 sentences, 2 of 71 wrong at cutoff 0.6).
- German "um" means "at": never strip it as a filler (a bug in APK #61).

## Tools added for the next training run
- `python nlu/certify.py`: one table with every held-out set (argmax, answers and precision at 0.60, de/en split) plus the must-work list.
- `python nlu/audit.py`: label audit (5-fold cross validation), writes `nlu/audit_report.md` (49 suspicious rows at the time of writing).
- `nlu/data/must_work.tsv`: the owner's priority sentences as fresh paraphrases, never trained on.
- `nlu/PROMPT_FOR_TRAINING_AI.md`: the ready-to-paste prompt.
- Is a retrain "from scratch" needed? The model is always trained from scratch (no weights are carried over). What matters is the data: keep it, fix the
  audit findings, re-weigh the oldest templates by walk-forward evidence. The label set did not change; what changed is what a label must be able to drive (typed details).

## Workflow
```bash
nix-shell nlu/shell.nix                      # NixOS; python venv with scikit-learn also works (/tmp/nluvenv in the last session)
python nlu/rounds.py N                        # walk-forward: test round N on a model trained before it
python nlu/train.py                           # train on everything, write the app asset + parity.tsv + report
./gradlew :app:testStableDebugUnitTest        # parity: Kotlin must compute the same as Python
./gradlew :app:assembleStablePerf             # perf APK (debug-signed; no own keystore exists)
```
Add a round = new `nlu/rounds/roundN.py` with `GOOD = {label: {"en": [...], "de": [...]}}` (10-20 sentences each; `degrade.py` makes the "bad" copies
at half weight; `grammar_gen.py` / `lex_gen.py` add frame and synonym data). Never train on blind sets. Commit data, model and reports together.

## Ideas not yet done
- More rounds aimed at the weak clusters above, then a fresh certification set.
- Real sentences from the owner's conversation log (`data/real.tsv`, spoken lines only) are worth more than invented ones.
- Slot parsing for the reminder time ("Montag 13 Uhr") instead of passing the free text on.
- Persistent chat history (7 days, delete button), long-term memory tier, Anime write actions only if Kiyori offers a write API (unverified).


## Conversation intelligence without an LLM (new owner goal)
Goal: maximise the network's and the conversation's intelligence WITHOUT a generative LLM (no Gemma or similar); everything smart comes from the network plus typed context.
Built so far (Kotlin): `Fallback.kt` (instead of a random "sorry I can't": a near miss between two functions is asked back as "Do you mean A or B?" and the answer
runs the chosen one; a knowledge question says that it needs the online AI; a fragment asks what it refers to; noise gets an example), follow-ups (a short fragment
with a day/time or "and ..." continues the last function within 10 minutes: "and tomorrow?"), 11 smalltalk sub-labels with their own canned replies.
For the training AI: the sub-labels (greeting, howareyou, thanks, farewell, identity, help, compliment, love, insult, feeling_bad, feeling_good) need many more
varied sentences (they were created in round 9 and are still low-confidence, 77 % answered at 0.60 on `blind7.tsv`). Keep them SHORT PHATIC TALK, not emotional support.
Open for Kotlin sessions: carrying slots across turns for every function (person for calls, last song for lyrics, last lesson for "and after that?"), a persistent chat history (7 days) and an opt-in long-term memory tier.

## Dialogue system (Kotlin, `org.stypox.dicio.iris.dialog`)
The network chooses the function; everything after that is typed and remembers the conversation:
- `Frame` = function + typed details (`RoutedIntent` / `UntisRequest` / named string slots). `FrameBuilder` builds it from the sentence and fills gaps / pronouns from the conversation ("ruf ihn an", "und der Text dazu").
- `DialogState` = last request, shown lists (the lessons of a day with the focus on the one just answered), recent contact / song / place. Process memory, 20 minutes, never logged.
- `ListTalk` answers questions about what was shown from memory (no new school-server request): "and after that?", "before that", "which room?", "who teaches that?", "how long?", "the third one", "the last one", "and maths?", "and after biology?".
- `Ellipsis` handles short changes of the last request: "and tomorrow?", "no, I meant Tuesday", "in Munich?", "no, Tom" (correction).
- `Fallback` asks back between two close functions, explains knowledge questions, and uses the previous function as a tie-breaker.
Training consequence: sentences like these must reach their normal function label (e.g. "und welcher Raum danach" is answered by ListTalk before the network is asked, but "und morgen?" should be low-confidence or the previous function's label).

## Anime (new)
Labels `anime_airing` (calendar for any day incl. the past; own list by default, everything only when the user says "all"), `anime_progress` ("I watched episode 5 of X"),
`anime_status` ("set X to paused"), `anime_refresh`, `anime_changes` ("was anything moved"). Round 10 has their data, `blind8.tsv` is a first-contact check (97.4 %).
Writes are confirmed in the chat and need the tracker's own permission; see `docs/TRACKER_CONTRACT_V2.md`. Use invented show names only.
