# Prompt for the training AI: conversation data for the Brain

Read `nlu/README.md`, `nlu/HANDOFF.md` and `docs/ARCHITECTURE_BRAIN.md` first. The network now sees **conversation state + sentence** and outputs an act (a function or an `op_*`
context operation) and heads. The Kotlin app contains no per-feature context code, so the *only* way to make Iris cleverer in conversation is better data.

## Tasks
1. **Context catalogue**: extend `PREV` and `make_ctx` in `nlu/brain/gen.py` with realistic previous turns for EVERY function (what was shown, which values were said, which list is on screen).
2. **Phrase banks** (`nlu/ctx_gen.py`): add 30+ wordings per kind, German and English, good and speech-to-text-damaged: navigation (after / before / first / last / nth / by subject),
   attributes (room, time, teacher, length, due, what, rain, temp, clothes, condition), switch back, again, say again, revise (date / time / place / person), pick, yes / no / value.
3. **School week**: day parts, nth lesson, before/after the big break, first and last lesson, start/end of school, longest/shortest day, subject days, free periods
   (`gen.timetable`). Homework / exams / room **for one subject** (`src_subject=utt|ctx`), **for this lesson** (`ctx`), the **next** exam (`fut=next`).
4. **Anime and calendar**: "does an anime still air today" (`fut=upcoming`), "when does <show> come out", the calendar for any day including the past (own list by default, `scope=all` only on "all"),
   "my next appointment" (`fut=next`) vs "what is on tomorrow", progress/status writes, refresh, moved episodes.
5. **Open questions**: for every `waiting:` kind add answers that are values (`op_answer`), yes/no variants (`op_confirm` / `op_deny`), picks (`op_pick`), and sentences that ignore the question and start a
   new request (they must keep their own function).
6. **No context**: bare fragments (follow-ups, "yes", "the second one") with an empty context are `none`.
7. **Held-out sets** are never trained on. After you looked at errors of a set it is a development set; write a new certification set (`nlu/data/blind10.tsv`) after freezing the data.
8. Invented names, shows, subjects and places only. The owner's own spoken sentences (not Iris's answers) may be used (`data/real.tsv`).

## Report
Run `python nlu/brain/eval.py`, paste the table into `HANDOFF.md` (argmax and precision/coverage at 0.60 per set, the context score, list navigation / attribute accuracy, confident-wrong follow-up
fragments) and list what still fails. Stop rule: at most 8 rounds, and stop when two rounds in a row improve by < 0.5 points.
