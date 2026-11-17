# Iris 1.2.0

The online AI is now a real, usable option, and Lumo works again.

- **Venice E2EE works.** Venice's current signature format is accepted. Every question is encrypted to a verified Intel TDX runtime, and an answer is accepted only when the attested key signed it for that request. If a check fails, the log says which one.
- **Settings reworked.** One switch turns the online AI on, and turning it on asks once for permission to send. The page follows the order you decide in: provider and its key, model and approval, the research AI, what the AI takes on, tidying up entries, the memory. With the AI off only the switch is shown.
- **Research AI.** An optional, stronger model only for knowledge questions, for example Lumo Max with thinking. It gets only the question and a request for a short answer. The assistant AI gets a note that you looked it up, with no extra request.
- **Lumo works again.** Lumo refused Iris's old setup message, so questions got no answer. Lumo now gets plain questions, and new chats start again.
- **Honest replies.** When the online AI is off, not set up, signed out, at its limit or unreachable, Iris says so and where to fix it, instead of a made-up "I don't know".
- **Tidying up reminders, tasks, notes and lists:** clean titles, the right list, a confirmation by default, your own sorting rules, and "Sort my reminders".
- **Memory:** named entries, learned from conversation by default, sent once per session.

Known limits: the online AI costs money at the provider (Venice bills per token; a few cents per month is typical). Lumo is only tested as a guest; with a Proton account it should work as before.

# Iris 1.1.1

The app now reports its real version (1.1.1, version code 111); 1.0.1 and 1.1.0 still said 1.0.0. Otherwise the same as 1.1.0.

If Android refuses the update with a signature conflict, the installed Iris came from a preview build signed with a test key: back up, uninstall it once, then install this release. Later releases update normally.

# Iris 1.1.0

More of Iris now lives in its Rust core ([iris-core](https://github.com/madebycli/iris-core)).

- **The trained network runs in the core.** Tokenizer, context and decoding are Rust; inference uses ONNX Runtime 1.28, the library the app already ships for speech. Same speed as before (about 2 ms per sentence) at half the CPU time (one thread instead of two), so less battery. The answers are the same as in 1.0.0 (381 test sentences, no decision changed). The app's own copy of the network is gone.
- **Reading requests moved into the core:** dates, clock times, durations, places, names to call, apps to open, anime details, the fallback when Iris is unsure, the readings offered to tap, language detection and the filler-word filter. Filler words such as "äh" and "ähm" at the start of a sentence are now removed as intended.
- **Fixed:** "Show my alarms" no longer freezes the app.

The 1.0.0 notes follow.

# Iris 1.0.0

The first stable release. Iris has a core written in Rust ([iris-core](https://github.com/madebycli/iris-core)) that understands and carries out everyday requests. The trained network that routes requests is part of that core. The Android app draws the interface, listens, speaks and reaches the services on the phone.

## What Iris does

- **Reminders:** one sentence or step by step (time first, then the title). Short titles, "at five" means the next five o'clock, moving a reminder, snoozing the one that just rang, "What do I have to do today?", repeating (daily, weekdays, weekly). Destination: Iris, the CalDAV task list, the calendar, or both.
- **Lists:** named by their content ("Einkaufsliste", "Einkaufszettel" and "Liste Einkauf" are one list), several entries in one sentence, ticking off, removing, emptying (asks first), today's entries, all lists at once.
- **Notes:** add in many phrasings, read, delete by part of the title.
- **Timers:** named, several at once, until a clock time, step by step with a name. Pause, resume, extend and restart; "Show my running timers" lists them.
- **Alarms** through the clock app, including repeating alarms ("wake me on weekdays at 6:30") and dismissing the next alarm (asks first). Iris is honest when Android gives no receipt.
- **The phone:** volume (media and ring), brightness, sound mode, Do Not Disturb, what is playing, web search, reading and answering notifications (asks before sending).
- **Also:** stopwatch, unit conversion, time and date, a list of example commands.
- **Dialogue:** undo ("undo"), "say that again", "do that again", a new request ends an open question, "forget it" cancels, two requests in one sentence both happen.
- **Settings** in three groups: the assistant, what Iris can do (Skills), and the app.

## Known limits

- Weather, school (Untis), calendar, contacts, calls, navigation and the anime tracker need their own setup in Settings, Skills.
- Iris cannot write new messages to contacts; it can answer a notification.
- A few questions about what is on screen are answered with suggestions to tap, not with text.

## Downloads

- Pick the APK for your phone: `arm64-v8a` for almost every phone of the last years, `armeabi-v7a` for older 32-bit phones, `x86` and `x86_64` for emulators and Intel devices. The `universal` APK contains all of them and is larger.
- `SHA256SUMS.txt` lists the checksums.

## Notes

- The signature of this release may differ from earlier preview builds: back up and reinstall if Android refuses the update.
- Not checked on many devices: please report sentences that go wrong.
