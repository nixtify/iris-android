# Iris Brain: the network behind the assistant

A small neural network (pruned multilingual MiniLM, 6 layers, ≈23 MB int8) that reads **conversation state + sentence** and outputs the function or context
operation plus a few heads (see `brain/spec.py`). It does not generate text. Architecture and runtime: `docs/ARCHITECTURE_BRAIN.md`.

## Pipeline (all in `nlu/brain/`)
| step | file | what |
|---|---|---|
| prune base | `prune.py` | one-time: HF `paraphrase-multilingual-MiniLM-L12-v2` → 6 layers + 31.5k-piece vocabulary (`base/`) |
| data | `gen.py`, `build_data.py` | simulator (multi-turn, context + sentence → act + heads) + first-turn corpus from `dataset.py` → `build/train.jsonl` |
| train | `train.py E N` | multi-task CPU training, `E` epochs of `N` examples → `build/brain.pt`, `build/acts.json` |
| measure | `eval.py` | held-out sets (never trained on), context cases, bare follow-up fragments |
| ship | `export.py` | int8 ONNX + `meta.txt` + `pieces.tsv` into `app/src/main/assets/brain/`, refreshes `app/src/test/resources/brain/golden.tsv` |

```bash
python3 -m venv /tmp/nluvenv && /tmp/nluvenv/bin/pip install torch transformers onnx onnxruntime numpy sentencepiece   # CPU torch is enough
cd nlu/brain
/tmp/nluvenv/bin/python build_data.py          # ~1 min
/tmp/nluvenv/bin/python train.py 3 30000       # ~35-45 min on 4 cores
/tmp/nluvenv/bin/python eval.py
/tmp/nluvenv/bin/python export.py
cd ../.. && ./gradlew :app:testStableDebugUnitTest --offline   # TokenizerGoldenTest: Kotlin tokenises exactly like Python
```

## Data (invented text only)
`dataset.py` collects the first-turn sentences: `rounds/round*.py` (good sentences per function, `degrade.py` makes speech-recognition-damaged copies),
`curated_*.py`, `grammar_gen.py`/`lex_gen.py`.
`brain/gen.py` adds context: previous-turn catalogue (`PREV`), phrase banks from `ctx_gen.py`, school-week grammar, subject/upcoming/next questions, yes/no/answer/pick
for open questions. Held-out sets in `data/` (`test`, `blind` … `blind9`, `must_work`, `ctx_eval`, `followups`) are never trained on.

## Rules
No real personal data (lessons, teachers, rooms, places, contacts, accounts); no secrets or APKs in git; honest numbers only (say which sets are development sets).
Labels and heads are a contract with the app: do not rename or add one without the matching change in `FrameRunner.kt` / `BrainTurn.kt` (app/iris/assistant) and `FrameBuilder.kt`.

## Training from the skills, and the gate

- `brain/skill_templates.py` reads the `[training]` templates of every skill of the Rust core
  (`core/crates/iris-skills/data/<skill>/<lang>.toml`; the manifest says which act an intent means) and
  `brain/build_data.py` adds them to the training data. A new skill or language brings its own sentences.
  `python skill_templates.py` checks that every act it names exists in `build/acts.json`.
- `brain/gate.py` is the check a retrained network has to pass: `python gate.py --write-baseline` stores the
  measurement of the shipped network in `data/baseline.json`; `python gate.py` fails (exit 1) when a held-out
  set loses more than 2 points of right-when-sure accuracy (3 of plain accuracy) or a context or follow-up case.
