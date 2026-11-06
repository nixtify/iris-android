# Prompt for the training AI (paste this as the first message)

You are taking over the training of a small intent network for **Iris**, an Android voice assistant (repo `madebycli/Iris`,
branch `claude/anisync-base`; create your own branch from it, e.g. `nlu/training-1`, and push only there). The owner speaks German
and English, dictates by speech-to-text (so text is often damaged) and wants the network to be the *only* thing that decides what a
sentence means. Read these files first, in this order: `nlu/HANDOFF.md`, `nlu/README.md`, `nlu/rounds_report.md`, `nlu/audit_report.md`,
`nlu/BENCHMARK.md`. You have no `/goal` command: the goals below are your standing objectives; re-check them after every round and
stop only when they are met or you can say precisely why they cannot be.

## What the network does now (changed since earlier rounds)
Net first: the network picks one of 61 labels (46 functions + 4 anime actions + 11 smalltalk sub-labels), a Kotlin layer (`SlotReader.kt`) then reads the details (time, day, duration, name, app,
destination, title) from the same sentence and runs the function with typed input. Nothing re-parses a made-up sentence any more.
Consequences for the data:
- A label must mean "this function should run". `none` = not a feature: the online AI answers (knowledge questions, nonsense, chat that is
  not a feature). `smalltalk` = short phatic talk Iris answers itself (hello, thanks, how are you, insults), NOT emotional support or open chat.
- The label never needs to contain the details. Slot text ("in two days", "Anna", "YouTube Music") is free; vary it a lot (invented names only).
- The cutoff is **0.60** (`NET_MIN_CONFIDENCE` in `Assistant.kt`): below it, or for `none`, the sentence goes to the online AI. A correct
  answer below 0.60 therefore still fails offline. Goal 2 below is about pushing correct answers above the cutoff.
- Follow-up fragments ("and after that?", "anything else?", "and after biology?") cannot be solved by training; they need context in Kotlin.
  Do not invent labels for them; list the fragments you see in your report.

## How the owner speaks (design the data for this)
Direct, feature-oriented, with an expected answer in mind: "kannst du mir einen Timer stellen", "wann habe ich morgen einen Termin",
"wie sieht's morgen aus, habe ich frei", "erkennst du den Song", "bitte erkenne das Lied", "remind me to call the plumber".
The same request also comes roundabout (polite, subjunctive, passive, tag question, long, with filler words like "uh"). Cover both short
and long forms, German and English, correct and damaged (missing words, wrong endings, no punctuation, run-together words, number words
vs digits). Do NOT spend effort on slang/imagery without a feature behind it ("hör mal was dudelt da", "na du alter Freund").
Must work (and above 0.60): battery idioms ("how much is left in the tank", "am I about to run flat", "wie lange lädt/hält mein Akku"),
"reiß mal einen Spruch" (nice to have), "I need a light, it's dark", "pick up the music where I stopped", "mach das Funknetz aus" (wifi,
not flashlight), "is Wednesday afternoon blocked" / "wie sieht's morgen aus, habe ich frei" (calendar READ), "remind me to call the
plumber" (TASK, not calendar, not call), "I want Netflix" (open_app), "erkennst du den Song" (song_recognize), knowledge questions -> none.

## Goals (measure with `python nlu/certify.py`)
1. Held-out argmax accuracy >= 98 % on every set, German and English, good and damaged grammar. Current: blind3 97.9 %, blind2 96.2 %,
   blind4 95.7 %, blind5 94.3 %, blind6 95.6 %, must_work 94.0 %.
2. `must_work.tsv`: every sentence correct AND >= 0.60 (currently 77/83; the failing ones are listed by `certify.py`). Write NEW paraphrases
   for the regression list as you go (never train on `must_work.tsv`; it is excluded automatically like the blind sets).
3. Precision at 0.60 stays >= 98 % while coverage (share of sentences >= 0.60) rises toward >= 95 %.

## Rules
1. **Honest measurement.** Never report a score on sentences used for training or for diagnosing errors. Sets whose errors you studied
   become development sets; write a fresh certification set (`blind7.tsv`, ...) AFTER freezing the data, 150+ sentences, half German,
   a third damaged, not derived from the data you generated. Report argmax AND precision/coverage at 0.60, per language.
2. **Privacy.** Invented examples only: no real school/Untis data, places, names, accounts. The owner's own spoken sentences in
   `data/real.tsv` are allowed (they are the most valuable data); never add Iris's answers.
3. Do not edit Kotlin except regenerating the model asset and parity file through `train.py`; do not edit `filen/`-style third-party
   code; no keystores, APKs or secrets in git; GPL-3.0 applies.
4. Do not rename, merge or add labels (see HANDOFF). Report label ideas instead.
6. The owner's wider goal is conversation intelligence WITHOUT an LLM (no Gemma or similar): the smalltalk sub-labels (`smalltalk_*`) are part of your job; make them reliably >= 0.60 with short phatic sentences (see HANDOFF, last section).
7. Stop rule: at most 8 rounds; stop when two consecutive rounds gain less than 0.5 points on a fresh certification set, or all goals are met. Clean the data first (audit), then write sentences.
5. After training run `./gradlew :app:testStableDebugUnitTest` (parity test) and commit data, model asset, parity file and reports together.

## Plan
1. `python nlu/audit.py`: fix the mislabelled rows it lists (known German ambiguity: "Aufgaben" can be homework or to-dos; decide by
   the school context words, and add contrast pairs). Note whether the old low-quality templates (weight 0.5, `gen_data.py`) help or hurt via a
   walk-forward comparison; drop them if they hurt.
2. Train from scratch every time (`train.py` always does: the model is a logistic regression over character n-grams, there are no
   weights to keep). The question is data, not weights: keep the data, fix labels, change weights only if a walk-forward round proves it.
3. `python nlu/certify.py` for the baseline; then rounds aimed at the weakest functions/pairs (`python nlu/rounds.py N` tests round N
   on a model trained without it first; only then does the round join the training data). 10-20 new sentences per function and language.
4. Re-run certify, write the next fresh certification set, repeat until the goals are met or the remaining errors are explainable
   (then list them per cause in `nlu/rounds_report.md`).
5. Finish with a short report in `nlu/HANDOFF.md` ("Measured state" table updated) and push your branch. Do not open a pull request unless asked.
