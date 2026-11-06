# Prompt for the training AI, round 2 (paste as the first message; it replaces the earlier prompt where they differ)

You continue the training of the Iris intent network (repo `madebycli/Iris`, start from branch `claude/anisync-base`, work on your own branch such as
`nlu/training-2`, push only there, no pull request unless asked). Read first, in this order: `nlu/PROMPT_FOR_TRAINING_AI.md` (rules, goals, stop rule: at most
8 rounds, stop when two rounds in a row gain < 0.5 points on a fresh set), `nlu/HANDOFF.md`, `nlu/README.md`, `nlu/rounds_report.md`, `nlu/audit_report.md`.
You have no `/goal` command; the goals in those files are your standing objectives. Everything there still holds. This file adds what is new.

## What is new
1. **The owner's real spoken sentences are now training data.** Every sentence the owner said in the last logs is in `nlu/data/real.tsv` (weight 4) with a hand-set label,
   except a deterministic ~30 % that are held out in `nlu/data/owner_heldout.tsv` (never train on it; `train.py`, `certify.py` and `audit.py` already exclude it). The
   held-out part is NOT independent of the rest (the owner repeats himself: "Next room." / "Next room"), so a high score there proves little. Treat it as a regression
   check and keep adding fresh owner sentences from future logs to a NEW held-out file (`owner_heldout2.tsv`) before you ever train on them.
2. **The owner's speech arrives through a speech-to-text engine that garbles it, often badly, because he speaks English with a German accent and mixes both
   languages.** `nlu/data/stt_garble.tsv` lists real examples; train on them (weight 3, already wired in `dataset.py`) and **generate many more with the same patterns**:
   - Real examples: "Oi mama" / "Oh, mama." = **call mama**; "Open water." = open weather; "Open more tip." = open (some app); "Schlig off." / "Flash light off." / "Flashlight of" /
     "Flashlight oh" = flashlight off; "Einmal for 10 Minuten." / "Hey Iris, time are 10 minutes." = timer for 10 minutes; "Next Class Text." = next class test;
     "Show me my next groom." = next room; "We I have to go now to the next room." = where do I have to go now; "What I have to do for the m tomorrow" = homework for math tomorrow;
     "You understand the song." = recognise the song; "Wie jedes dir." = wie geht es dir.
   - Patterns to expand: German-accent English (th->s/z, w->v, final -ed dropped, "room" -> "groom"/"rubber"), words swallowed or replaced by a similar-sounding word, a command word
     lost ("mama" alone, "Oi mama", "hoi Oma" = call), German and English mixed inside one sentence ("Einmal for 10 Minuten"), number words and digits mixed, filler words ("uh", "um",
     "äh") inside the sentence, trailing words from the next sentence. A short bare name after a greeting-like word is usually **call <name>**; add such cases for common family names
     (invented/common first names only).
   Keep every garbled variant tied to the label of the clean sentence it came from. Do not invent garbles that no speech engine would plausibly produce.
3. **New labels exist since the last prompt:** 61 in total = 46 functions + 11 `smalltalk_*` + 4 anime actions (`anime_progress`, `anime_status`, `anime_refresh`, `anime_changes`).
   `anime_airing` now also covers the calendar for any day including the past and "all anime in the calendar". Details: `HANDOFF.md` (Anime section).
4. **Confusions observed in real use (fix with contrast pairs, not with rules):** "Open weather" -> must be `open_app`, not `weather`; school room questions in many broken wordings
   ("Where I have to go now", "May I have to go to the next room?") -> `school_room`; `Fuck you`/insults -> `smalltalk_insult`; "Can you tell me a joke in German and in English?" -> `joke`
   (it went to `translate`); "Oi mama" -> `call`; knowledge-like statements and feedback to Iris ("No, the answer should be no...", "Why didn't you read them?") -> `none`.
5. **Short follow-ups are handled in Kotlin (dialogue system), not by the network:** "and after that?", "which room?", "and tomorrow?", "no, I meant Tuesday", "say that again".
   Do not train them as functions; if the network is unsure on them (low confidence) that is fine. Do make sure they do not get a *confident wrong* label (e.g. "and after that" -> `memory_remember`).

## Your job in this round (in this order)
1. `python nlu/audit.py` and fix label noise first. Then `python nlu/certify.py` for the baseline (note: `owner_heldout.tsv` and `blind8.tsv` are new columns).
2. Expand the garble data (point 2) with a script you keep in the repo (`nlu/garble_gen.py`), seeded and deterministic like the other generators; 15-30 variants per core command
   for the 20 most common functions of the owner (timer, flashlight, school_*, weather, call, open_app, smalltalk, joke, tasks, calendar, anime). Round-test them walk-forward
   (`python nlu/rounds.py N`) before they join the training set, as with every round.
3. Write NEW paraphrases for `must_work.tsv` that include garbled forms of the owner's phrases, and a fresh certification set (`blind9.tsv`, 150+ sentences, half German, a third garbled)
   AFTER you froze the data. Report argmax and precision/coverage at 0.60, per language and per clean/garbled.
4. Re-train (`python nlu/train.py`), run `./gradlew :app:testStableDebugUnitTest`, update the "Measured state" table in `HANDOFF.md`, commit data, model asset, parity file and reports
   together, push your branch.

## Rules (unchanged, repeated because they matter most)
- Honest numbers only: never report a score on sentences used for training or for studying errors; say which sets are development sets.
- Privacy: invented names only; no school/Untis data, places, accounts; the owner's own *spoken* sentences are allowed, Iris's answers never. Entries marked `[privat]` in logs are excluded.
- No Kotlin edits except regenerating the model asset and parity file through `train.py`. Do not rename, merge or add labels; report ideas instead.
- Stop rule: at most 8 rounds in total; stop earlier when the gain on the fresh set is < 0.5 points twice in a row or all goals are met.
