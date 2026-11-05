# Intent model (small neural network for understanding wording)

A small model that guesses what a sentence is about ("weather", "school_next_lesson", ...). It does not answer and it does not
generate text. Iris first tries its exact rules; this model is the second stage and, for now, only runs in **shadow mode**:
it guesses along and the guess is written to the conversation log as `nlu=<intent>@<percent>` next to what really answered.

## Rounds
`rounds/round1.py` .. `round5.py`: per function 20 good English + 20 good German sentences per round, damaged copies made by `degrade.py`.
`python nlu/rounds.py` trains on everything BEFORE a round and tests on that round (unseen), then the round joins the training set: see `rounds_report.md`.
`blind2.tsv` is never trained on and never tuned on.

## Beta switch
Settings, Services, "Only the network understands (beta)": the keyword rules are bypassed; the network picks the function (`NetCommands.kt` turns its choice into a sentence the existing functions run). Under each answer a line shows `[Net: <intent> <percent> %]`. Below 30 % or for `none` the online AI answers as before. Default off.

## Data (per function: 20 good + 20 bad English, 20 good + 20 bad German)
`curated_good.py` (hand-written), `curated_extra.py` (extras from feedback), `degrade.py` (speech-recognition style damage for the bad ones, half weight), `labels.py` (sub-function labels).

## Files
- `gen_data.py` builds `data/train.tsv` from hand-written sentences and slot pools (invented text only).
- `data/test.tsv` hand-written test sentences. Used while tuning, so its score is optimistic.
- `data/blind.tsv` sentences written afterwards and never tuned on: the honest score. Add real sentences here.
- `data/real.tsv` real sentences from the user's exported logs (only the spoken lines, never Iris's answers, nothing private), trained on x4. Labels were set by hand from what the user obviously meant.
- `featurize.py` the feature definition; the app has the same in `IntentClassifier.kt` (a parity test keeps them equal).
- `train.py` trains, writes `app/src/main/assets/nlu/intent-model.txt`, the parity cases and `report.md`.
- `eval.py` scores the shipped model on any tsv (`label<TAB>sentence`).

## Run (NixOS)
```bash
nix-shell nlu/shell.nix
python nlu/gen_data.py        # only if you changed the sentence lists
python nlu/train.py
python nlu/eval.py nlu/data/blind.tsv
```
Then `./gradlew :app:testStableDebugUnitTest` checks that the app computes the same numbers as the trainer.

## Rules for the data
- No real personal data (lessons, teachers, rooms, places of the user, names, numbers, accounts). Invent examples.
- Add new sentences to the right label; add a few phrasings that are NOT in the templates to `blind.tsv` before looking at the score.
