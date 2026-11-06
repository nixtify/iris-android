# Dialogue layer (what carries out the network's decisions)

The network (see `ARCHITECTURE_BRAIN.md`) decides; these small, generic helpers in `org.stypox.dicio.iris.dialog` apply the decision. None of them contains per-feature context rules.

| network decision | helper | what it does |
|---|---|---|
| `op_list` (+ `nav`, `attr`) | `ListTalk`, `WeatherTalk` | answers from the list / weather just shown: after, before, first, last, the nth, a subject, "after <subject>"; room, time, teacher, length, subject, due, what; rain, temperature, clothes, condition |
| `op_pick` | `PickTalk` | chooses among offered options: ordinal, "the last", label ("work"), name |
| `op_revise` | `Ellipsis` | keeps the last function and every value the fragment does not mention ("and tomorrow?", "no, Tuesday", "in Munich?", "no, Tom"); also the anime calendar |
| `op_repeat` / `op_say_again` | `DialogState` | runs the last function again with fresh data / speaks the last answer again |
| `op_confirm`, `op_deny`, `op_answer` | `Assistant.continueDialog`, `SlotFill` | applied to the question Iris asked (yes/no, a value for a missing detail, a calendar choice) |
| a function + `src_*` heads = `ctx` | `Carry`, `FrameBuilder.fill` | takes a date / place / person from the previous turn ("what is on then?", "call him") |
| function + `tt`, `brk`, `rel` | `TimetableQuery` | school-week questions: day part, nth lesson, before/after a break, longest day, end of school, subject days, free periods |
| function + `src_subject`, `fut` | `UntisService`, `TrackerService`, `CalendarService` | homework / exams / room of one subject (named or the lesson on screen), "next exam", "does an anime still air today", "my next appointment" |
| unsure | `Fallback` | asks between two near functions, explains knowledge questions, asks what a fragment refers to; the online AI answers only with the user's consent |

`DialogState` is process memory only (20 minutes): last function(s), the list on screen with its focus, recent contact / song / place, the offered options. It is turned into the context text the network reads
(`DialogState.brainContext` → `BrainContext.compose`) and is never written to disk or to the log.

Switching back ("and off again") needs no helper: the network picks the opposite function from `last:` in the context.
