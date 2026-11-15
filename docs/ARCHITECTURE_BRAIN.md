# Iris Brain: how a sentence is understood

One small neural network sits in the middle. It reads **the conversation state and the sentence together** and decides what to do. The app only
carries out that decision. There are no keyword rules per feature and no per-feature "context code": a new feature needs data for the network and an
executor, nothing else.

```
 microphone / keyboard
        │  (STT: unchanged)
        ▼
 Polite.clean ── favorites (the user's own phrases: exact data, run first)
        │
        ▼
 DialogState ──► BrainContext ──► core: Context::compose()  "last: next lesson; screen: lesson list: Mathe, Englisch; focus 1; waiting: slot time; known: date"
        │                         │
        │            context text + sentence
        │                         ▼
        │            iris-brain in the Rust core (ONNX int8, ≈23 MB, pruned multilingual MiniLM, 6 layers, ONNX Runtime 1.28)
        │                         │
        │      act + heads (each with confidence)
        │                         ▼
        │   confident (≥ 0.60)?  ── no ─► Fallback: ask between two near functions / say what is missing / online AI (only with consent)
        │                         │ yes
        │                         ▼
        │   act = function ─► FrameBuilder (typed parsers read the VALUES) ─► Carry (values the network says come from the conversation)
        │                      ─► runStep (asks for the one missing value) ─► executor ─► persona answer
        │   act = op_* ──────► generic context operations (below)
        ▼
 DialogState.done(frame, reply)   ← what the next turn sees
```

## What the network outputs (`nlu/brain/spec.py` is the contract)

* **act**: one of ≈69 labels: the functions (alarm_set, timer_set, weather, calendar_query, school_*, anime_*, call, open_app, flashlight_on/off,
  smalltalk_*, `search_web`, …), `none` (not a feature → online AI), and the **context operations**:
  `op_repeat` (do it again), `op_say_again` (say that again), `op_revise` ("and tomorrow?", "no, Tuesday"), `op_list` (a question about the list on screen),
  `op_pick` (the second one / the work number), `op_confirm`, `op_deny`, `op_answer` (the value Iris asked for).
* **heads** (small classifiers on the same hidden state): `nav` (which item: after, before, first, last, nth, subject, after_subject), `attr` (what about it:
  room, time, teacher, length, subject, due, what, rain, temp, clothes, condition), `tt` (kind of timetable question: part of day, nth lesson, break, longest day,
  free periods, subject days, …), `brk`, `rel`, `scope` (anime: own list / all), `status`, `ep`, `wx` (weather over several days: week overview, next rainy / sunny day, all rainy / sunny days), `fut` (`upcoming` = only what is still to come, `next` = just the next one),
  and for every value a request needs **where it comes from**: `src_date`, `src_time`, `src_place`, `src_person`, `src_subject` ∈ {utt, ctx, none}.

The network never produces the values themselves (a date, a time, a name). Typed parsers in the app read them; the network decides what the sentence *means* and
which value goes where.

## Context operations are generic

| op | what happens (for any function) |
|---|---|
| `op_repeat` | run the last function again with fresh data |
| `op_say_again` | speak the last answer again |
| `op_revise` | `Ellipsis`: keep the last function and every value the fragment does not mention |
| `op_list` | answer from memory about the list/weather on screen: `nav` picks the item, `attr` the field (`ListTalk`, `WeatherTalk`) |
| `op_pick` | choose among offered options (`PickTalk`: ordinal, label, name) |
| `op_confirm` / `op_deny` / `op_answer` | applied to what Iris is waiting for (`Pending` → told to the network as `waiting: confirm \| slot <name> \| choice`) |

"Switching back" (flashlight off after on, music pause after play) needs no code: the network picks the opposite function from `last:` in the context.

## Loading and speed

The network lives in the Rust core (`core/crates/iris-brain`): tokenizer, context text and decoding in Rust, inference on ONNX Runtime 1.28, the library the app
already ships for speech (loaded at run time, so the APK does not grow). `BrainRuntime` asks the core to load it when the assistant opens or on the first sentence
(about 0.1 s on a desktop CPU), and to release it after three minutes of silence. One forward pass is about 2 ms on a desktop CPU. It runs on one thread without
spinning: as fast as two threads for one short sentence, at half the CPU time. A pure-Rust runtime (tract) was measured and not taken: about five times slower and
five times the CPU time. Nothing runs in the background. The tokenizer is a Unigram Viterbi over the pruned vocabulary (`pieces.tsv`), identical in Python and Rust
(the core's golden test compares ids and answers for the same sentences).

## Training (`nlu/brain/`)

`gen.py` is a simulator: it builds multi-turn examples (context + utterance → act + heads) from catalogues of previous turns, phrase banks and weak labelers;
`build_data.py` adds the first-turn corpus (`nlu/dataset.py`: rounds, curated sentences, the owner's own sentences, speech-recognition garbles).
`train.py` trains the pruned MiniLM on CPU; `eval.py` measures on held-out sets that are never trained on; `export.py` writes the int8 ONNX + `meta.txt` + `pieces.tsv`
into `app/src/main/assets/brain/` and refreshes `app/src/test/resources/brain/golden.tsv`.

See `nlu/HANDOFF.md` and `nlu/PROMPT_TRAINER_CONTEXT.md` for how to extend the data.

## Executors and honest limits

Executors (weather, alarm, timer, calendar, Untis, anime tracker, call, navigation, music, flashlight, …) stay Kotlin and are unchanged by the network. Android cannot
read or cancel running timers and cannot switch Wi-Fi/Bluetooth itself; Iris says so. Nothing in this architecture has been tested on a device.
