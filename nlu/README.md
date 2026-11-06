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
`curated_*.py`, `grammar_gen.py`/`lex_gen.py`, `data/real.tsv` (the owner's own spoken sentences; never Iris's answers), `data/stt_garble.tsv`.
`brain/gen.py` adds context: previous-turn catalogue (`PREV`), phrase banks from `ctx_gen.py`, school-week grammar, subject/upcoming/next questions, yes/no/answer/pick
for open questions. Held-out sets in `data/` (`test`, `blind` … `blind9`, `owner_heldout`, `must_work`, `ctx_eval`, `followups`) are never trained on.

## Rules
No real personal data (lessons, teachers, rooms, places, contacts, accounts); no secrets or APKs in git; honest numbers only (say which sets are development sets).
Labels and heads are a contract with the app: do not rename or add one without the matching change in `Assistant.kt` / `FrameBuilder.kt`.
