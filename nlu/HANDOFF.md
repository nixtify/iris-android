# Handoff: Iris Brain training (for the next AI or developer)

You are continuing work on **Iris**, an Android voice assistant (Kotlin/Compose/Hilt, GPL-3.0, repo `madebycli/Iris`, branch
`brain/v1`). Read `nlu/README.md` and `docs/ARCHITECTURE_BRAIN.md` first. Your job: make the small network
(`nlu/brain/`, shipped as `app/src/main/assets/brain/brain.onnx`) understand the owner's way of speaking **in conversation**, honestly measured.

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

## Measured state
See the table at the end of this file (updated after every training run with `nlu/brain/eval.py`).

## What the network decides now (the contract is `nlu/brain/spec.py`)
* **act** = a function label (unchanged names: `alarm_set`, `school_homework`, `anime_airing`, … plus `none` for "not a feature, ask the online AI") or a **context operation**:
  `op_repeat`, `op_say_again`, `op_revise`, `op_list`, `op_pick`, `op_confirm`, `op_deny`, `op_answer`.
* **heads**: `nav`, `attr`, `tt`, `brk`, `rel`, `scope`, `status`, `ep`, `wx`, `fut`, `src_date`, `src_time`, `src_place`, `src_person`, `src_subject`.
* The **input** is a context text in front of the sentence: `last: …; before: …; screen: <type> list: <titles>; focus N; waiting: confirm | slot <name> | choice; known: …; a while ago`
  (`nlu/brain/features.py` = `BrainContext.kt`; the app and the trainer must produce the same text, `golden.tsv` checks it).
* You do NOT write Kotlin and you do NOT add "context rules per feature". You add **data**: for every function, first-turn sentences, and follow-up turns after realistic
  previous turns (extend `PREV` and the phrase banks in `gen.py` / `ctx_gen.py`).

## What good data looks like
1. First turns (no context) for every function, German and English, short and roundabout, good and damaged (speech-to-text) grammar.
2. Follow-ups after each function: "and tomorrow?", "which room?", "and after that?", "the third one", "and maths?", "and off again", "again", "say that again",
   "no, I meant Tuesday", "yes / no" when `waiting: confirm`, a bare value when `waiting: slot time|place|person|duration|title|date|text|app`, "the work number" when `waiting: choice`.
3. The same fragments with **empty** context must be `none` (so Iris asks what they refer to instead of guessing).
4. Per value the right source: "morgen" → `src_date=utt`; "dann / an dem Tag" → `src_date=ctx`; "ruf ihn an" → `src_person=ctx`; "Hausaufgaben für diese Stunde" → `src_subject=ctx`,
   "Hausaufgaben in Mathe" → `src_subject=utt`.
5. School/anime/calendar details that must work: homework/exams/room for one subject; "next exam" (`fut=next`); "does an anime still air today" (`fut=upcoming`); "my next appointment"
   (calendar_query + `fut=next`) vs. "what is on tomorrow"; anime calendar for any day incl. the past; own list by default, `scope=all` only when "all" is said.

## Stop rule
At most 8 rounds; stop when two rounds in a row improve the held-out average by < 0.5 points. Report honestly which sets are development sets.

## Privacy reminder
Real school/Untis data, city names, contacts, and Iris's own answers never enter the data. The context text contains list titles only during a running conversation, in memory, and is never logged.

## Measured state (int8 ONNX file through ONNX Runtime in Python, build #75; nothing device-tested)
| set | n | result | note |
|---|---|---|---|
| blind10 (written after the data was frozen) | 125 | first contact (build #74): 98.4 % argmax, 98 % answered at 0.60, 99.2 % of those right; the 3 misses were then trained on (round 6) → now a development set (100 %) | last clean number is the 98.4 % |
| scenarios10 (multi-turn) | 42 | first contact 36/42 acts; now 42/42 | development set |
| ctx_eval | 48 | 48/48 | development set |
| follow-up fragments without context | 31 | 31/31 not confidently wrong | |
| test, blind … blind5, owner_heldout | | 91-99 % | blind2/4/5 are development sets |
| blind6/7/8, must_work | | 90-98 % | development sets |
**blind11** (79 fresh sentences, written after the round-6 data was frozen, NOT trained on): 97.5 % argmax with the shipped int8 file (build #75), 99 % answered at 0.60, 98.7 % of those right. Misses: "habe ich nach der großen Pause noch Unterricht" (→ next lesson, 0.46) and "hallo Iris, wie schön dich zu hören" (→ generic small talk). It is the current clean certification set; keep it untrained and write blind12 for the next round. Known weak spots: small-talk sub-labels; "what is the third one" gets attribute subject; the int8 file can be 1-2 points below the float model.

## Round 7 (from the owner's conversation log of build #75)
Findings: (1) the app kept a list on screen after unrelated turns, so "and on" after the flashlight was read as a question about old lessons (fixed in the app: a turn that shows no list clears it);
(2) missing features: weather week / next rainy or sunny day / rain chart (head `wx`, `WeatherWeekCard`), homework for the next lesson, battery time left (estimate), "Can you open?" asks which app;
(3) data: interjections ("oh", "äh") are `smalltalk` (answered "Okay."), more switching-back wordings in both directions, battery duration follow-ups, weather several-day questions with and without context.
The `Net:` line in the log now ends with `ctx: last=… before=… screen=type/count focus=… known=… age=…` (no titles) so a wrong decision can be traced to the context the network saw.

### Measured after round 7 (build #76, int8 file, Python)
blind11 (not trained on): 97.5 % argmax, 99 % answered, 98.7 % right; blind10 99.2 % (development set since round 6), must_work 97.7 %, ctx_eval 47/48, follow-ups without context 31/31,
scenarios10 42/42 (development). The new head `wx` was checked on 9 weather sentences from the log plus German variants (all right) — these were written from the log, so they are development data, not a certification.
