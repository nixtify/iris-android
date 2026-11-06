# Dialogue architecture (context, follow-up questions, memory)

Goal: every function understands follow-up questions without the user repeating the context, in any wording, as ONE general mechanism, not special cases per function.

## Layers (one turn)
1. **Choice**: options Iris offered ("which number?") are chosen by `PickTalk` (ordinal, "the last", label such as "work", the name), also one turn later.
2. **Toggle**: an object-less switch ("and off again", "mach es wieder an", "switch it back") flips the switch used last (`Toggle`, the opposite comes from `FeatureSpecs`).
3. **Again**: "again / nochmal" runs the last request once more with fresh data; "say that again / wiederhole" repeats the last text.
4. **Shown things**: questions about what was just shown are answered from memory by `ListTalk` / `WeatherTalk`: navigate (after / before / the third / the last / "and maths?" / "after biology"), ask attributes (room, time, teacher, length, subject, due date, what exactly). Lists exist for lessons, homework, exams, calendar events, anime and the weather card.
5. **Ellipsis**: a short sentence that changes the last request ("and tomorrow?", "in Munich?", "no, I meant Tuesday", "no, Tom") keeps function and details and replaces only what it names (`Ellipsis`).
6. **Network**: otherwise the network chooses the function, `FrameBuilder` reads the details, `Carry` fills date / place words that point back ("what is on then?", "weather there"), `FrameBuilder.fill` fills pronouns ("call him", "the lyrics for it").
7. **Fallback**: when the network is unsure: ask back between two functions, explain knowledge questions, ask what a fragment refers to (`Fallback`).
Advanced school questions (day part, nth lesson, before/after the big break, longest day, end of school, a subject's days, free periods) run on the whole week (`TimetableQuery`) and again produce a lesson list for follow-ups.

## One table for all functions: `FeatureSpecs`
Each network label declares its follow-ups (`Follow.AGAIN, CORRECT, ELLIPSIS, INVERSE, PICK, ATTRIBUTE, NAVIGATE, PRONOUN, CARRY, MORE`). A unit test fails when a label of the model has no spec,
when a switch has no inverse, or when a list function does not declare navigation. New function = one line in `FeatureSpec.kt` + data for the network.

## Matrix (what works today; "-" = not applicable or not possible on Android)
| function | again | correct / ellipsis | switch back | pick | ask about item | navigate list | pronoun | carry date/place |
|---|---|---|---|---|---|---|---|---|
| weather | yes | yes (day, place) | - | - | yes (rain, warm, jacket) | - | - | yes (place, date) |
| time, date, battery, calculator | yes | - | - | - | - | - | - | - |
| alarm set / next / list | yes | yes (time, day) | - | - | - | - | - | yes |
| timer set | yes ("another one") | yes (duration) | - | - | - | - | - | - |
| timer query / cancel | yes | - | - | - | - | - | - | - (Android cannot read or cancel running timers) |
| calendar query | yes | yes (day) | - | - | yes (event times) | yes | - | yes |
| calendar create, day overview | yes | yes | - | - | - | - | - | yes |
| tasks create | yes | yes (title) | - | - | - | - | - | - |
| tasks list | yes | yes (day) | - | - | partial (due) | partial | - | - |
| school: timetable, next lesson, room | yes | yes (day) | - | - | yes (room, time, teacher, length, subject) | yes (after, before, nth, last, subject) | - | yes |
| school: week questions (day part, breaks, longest day, end of school, subject days, free periods) | yes | yes (day) | - | - | yes | yes | - | yes |
| school: homework, exams | yes | yes (day) | - | - | yes (due, what, room, time) | yes | - | yes |
| school: cancelled, messages | yes | yes (day) | - | - | - | - | - | yes |
| anime: calendar, next, behind, changes | yes | yes (day, all) | - | yes (progress / status on "the second") | yes (time, episode) | yes | - | yes |
| anime: progress, status | yes | yes (title) | - | yes | - | - | yes (last show) | - |
| music play / pause | yes | - | yes | - | - | - | - | - |
| music next / previous, song recognition | yes | - | - | - | - | - | - | - |
| lyrics, navigation, open app | yes | yes (replace the value) | - | - | - | - | yes (last song / place / app) | - |
| call | yes | yes (person) | - | yes (number list: "the work one") | - | - | yes ("call him") | - |
| flashlight on / off | yes | - | yes ("and off again") | - | - | - | - | - |
| system settings (Wi-Fi, ...) | yes | yes | - | - | - | - | - | - (Android only opens the panel) |
| memory, jokes, small talk | yes | - | - | - | - | - | - | - |
Limits that are Android's, not Iris's: running timers cannot be read, changed or cancelled; Wi-Fi / Bluetooth cannot be switched by an app, only their panel opened.

## Tests
`FeatureSpecTest` (registry), `ListTalkTest`, `ContextTalkTest` (weather, homework, exams, anime, carry, switches, picking), `EllipsisTest`, `TimetableQueryTest`, `FallbackTest`.
`nlu/data/followups.tsv` + `python nlu/certify.py` check that the network does not answer follow-up fragments with a confident WRONG function.
