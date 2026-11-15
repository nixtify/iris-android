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
