# M1 verification – 2026-11-02

Build and test command: same memory-limited command as `M0_BASELINE.md`. `BUILD SUCCESSFUL in 2m 4s`.

| Suite | Tests | Failures/errors |
| --- | --- | --- |
| org.stypox.dicio.util.StringUtilsTest | 11 | 0 |
| org.stypox.dicio.util.LocaleUtilsTest | 4 | 0 |
| org.stypox.dicio.iris.nlu.NluGoldenTest | 371 | 0 |
| org.stypox.dicio.iris.agent.PersonaPackTest | 10 | 0 |
| org.stypox.dicio.iris.agent.ClassicTest | 5 | 0 |
| org.stypox.dicio.eval.SkillRankerTest | 6 | 0 |

Total: 407 tests, 0 failures/errors.

Golden corpus: 178 German + 177 English utterances, reference date 2026-11-02. Tests assert all serialized slots, not only intent names. Includes the user examples, missing slots, invalid clock values, compound duration, multilingual number words, next-weekday semantics and explicit clarification follow-ups. A separate early JVM run detected 38 failures before Unicode-boundary and clock-alternative corrections; the final app tests pass.

IntentRouter precedes Dicio; Weather/Time/Timer are typed calls through the existing evaluator and permission path. Forecast requests cannot fall into the old current-weather matcher. M2 is not implemented yet: the app honestly names the city and period and reports forecast unavailability. Calendar/date-specific alarms remain M3. No LLM or background task introduced.

APK SHA-256: `d27b14076cee4515a597a5892d916778ff5d5feb79fa8ffc755406afa1cd80d5`. Signature and installation metadata checked separately; no APK committed.

Not verified: actual speech on Pixel, UI flows, alarm provider behavior, NLU latency on target device. M0 device criterion remains pending. M2 service choice has been requested; external-provider integration is waiting for that answer.

Final hardening: out-of-range hour windows (allowed parser range one to 168 hours), oversized day offsets (up to 36500 days in the parser, not a claim of forecast availability), mixed invalid/valid date phrases and explicit/invalid weather clock slots are covered. Invalid temporal inputs cannot execute current-weather requests. All 355 original golden cases still pass.
