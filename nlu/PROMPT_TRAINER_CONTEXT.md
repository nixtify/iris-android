# Prompt for the training AI: context and follow-up questions (adds to PROMPT_TRAINER_ROUND2.md and PROMPT_FOR_TRAINING_AI.md)

Read `docs/DIALOGUE.md` first. The app now has ONE general dialogue layer in Kotlin (follow-ups, memory, pronouns, lists, switches, advanced timetable questions). The
network's part is: (a) choose the right function for the FIRST sentence in many wordings, (b) not to be confidently wrong on bare follow-up fragments, (c) recognise the
new school-week questions as school functions. You cannot test the Kotlin layer; you can protect its inputs.

## Tasks
1. **Follow-up fragments** (`nlu/data/followups.tsv`: fragment, allowed labels, handler). `python nlu/certify.py` prints "follow-ups: n/N fine". A fragment is fine when the network is unsure
   (< 0.60) or picks an allowed label; a confident OTHER label is a failure (it would bypass the context layer). Extend the file (it is a held-out check, never train on it) with 150+
   fragments in both languages and several wordings per kind: after / before / the third / the last / "and maths?" / "which room" / "who teaches that" / "how long" / "due when" /
   "and tomorrow" / "in Munich" / "no I meant ..." / "and off again" / "again" / "call him" / "the lyrics for it" / "the second one" / "the work number" / "is that enough for a jacket" /
   "do I need an umbrella". Include damaged speech-to-text forms. Then train the SAME kinds of fragments as `none` (see `rounds/round12.py`) so the app asks what they refer to when
   there is no context; keep fragments that are complete requests out of `none` ("and tomorrow's weather" is `weather`).
2. **School-week questions** are `school_timetable` (see `rounds/round12.py` and `blind9.tsv`, first-contact 74 %): day parts ("Monday morning", "Dienstagnachmittag"), the nth lesson, before/after
   the big / first / second / lunch break, first and last lesson, start and end of school, longest and shortest day, when a subject is on, free periods, "what comes after the break". Write
   many more wordings (long, polite, roundabout, garbled), German and English, 30+ per kind. Also add the same shapes for `school_next_lesson` / `school_room` where natural ("which room is
   the lesson after the big break in").
3. **First-sentence wording for every function in `docs/DIALOGUE.md`**: the network must also send "bis wann ist das fällig", "wer unterrichtet das" etc. nowhere confidently when asked
   without context (`none` is right), but the same content WITH its subject ("bis wann ist die Mathe Hausaufgabe fällig") is `school_homework`.
4. **Switches and options**: "turn it off" / "schalte es aus" without an object is ambiguous; make sure it is low-confidence or `flashlight_off`, never `music_pause` or a settings label.
5. **Multi-turn scripts**: create `nlu/data/dialogues.tsv` (id, turn, utterance, expected label of the network for turn 1, expected handler for later turns: ListTalk / Ellipsis / Toggle /
   PickTalk / Again / WeatherTalk / Carry / Pronoun) with 60+ dialogues, 4-8 turns each, covering EVERY function in the matrix, in German and English. The Kotlin side will run them as a
   regression suite; your side uses the first turn and the fragments for training and certification.
6. Keep all rules from the earlier prompts (honest numbers on unseen sets, privacy, invented names only, no Kotlin edits except regenerated model/parity, stop rule of at most 8 rounds
   and < 0.5 points twice).

## Report
Update the "Measured state" table in `HANDOFF.md` with: argmax and precision/coverage at 0.60 on a fresh certification set (`blind10.tsv`, written after freezing the data), the
follow-up score, the school-week first-contact score, and list the fragments that still fail with their confident wrong label.
