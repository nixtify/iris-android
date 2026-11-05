# Speed and size: network versus keyword rules

Measured on a desktop JVM (`NluBenchmarkTest`, 333 sentences, JIT warmed up). **A phone is slower**, so these are only for comparing the two
ways against each other. Real phone numbers come from the app log: `Nlu: model loaded in X ms` (once per process) and
`Nlu: predict took Y us` (per sentence).

| | Network (intent model) | Keyword rules (all parsers run) |
|---|---|---|
| Understanding one sentence, median | 45 µs | 277 µs |
| 95th percentile | 98 µs | 463 µs |
| Needs loading before the first sentence | yes: 80–310 ms on the desktop | no |
| Memory held | about 7.6 MB heap | negligible |
| File in the app | 8.8 MB (`assets/nlu/intent-model.txt`) | none (code) |

Notes
- The rules are fast because each parser rejects most sentences early; here all parsers ran on every sentence, which is the worst case.
  In the app the rules stop at the first match, so the real difference per sentence is smaller. Both are far below what a person can notice.
- The only cost that can be felt is the **load**. So the model is loaded ahead of time (when the chat or overlay opens, only if the
  "network only" beta is on) instead of at the first sentence. If the network-only switch is off, nothing is loaded for answering.
- A speech turn is dominated by listening and speaking (seconds), not by understanding (microseconds to a few milliseconds).
