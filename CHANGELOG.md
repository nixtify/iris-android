# Iris 1.0.0

The first stable version. Iris now has a core written in Rust ([iris-core](https://github.com/madebycli/iris-core)) that understands and carries out the everyday things; the Android app draws, listens, speaks and reaches the services on the phone.

## New

- **Rust core.** Timers, reminders, lists, notes, alarms, the clock, the phone's own settings (volume, brightness, sound mode, Do Not Disturb), what is playing, notifications (read, answer), stopwatch, unit conversion, web search and the command examples are answered by the core first. The old Kotlin rules are removed; there is nothing to switch back to.
- **Reminders:** one sentence or step by step (time first, then the name), short titles ("Hund rausbringen", not the whole sentence), "um fünf" means the next five o'clock, move ("verschiebe die Erinnerung Oma auf 18 Uhr"), snooze the reminder that just rang ("erinnere mich in 10 Minuten nochmal"), "Was muss ich heute tun?", repetition (daily, weekdays, every Monday), and as destination Iris, the CalDAV task list, the calendar, or both.
- **Lists:** named by what is on them ("Einkaufsliste", "Einkaufszettel" and "Liste Einkauf" are one list), several entries in one sentence, "und noch Brot", "Auf welche Liste?" when none is named, tick, remove, empty (asks first), today's entries, all lists at once.
- **Notes:** every phrasing ("Schreib auf: …", "Füge … zu meinen Notizen hinzu"), read, delete by part of the title.
- **Timers:** named, several at once, until a clock time ("Timer bis 16:30"), asks for a name when built step by step.
- **Alarms** through the clock app, also repeating ("weck mich werktags um 6:30") and dismissing the next one (asks first), honest when Android gives no receipt; **time and date**.
- **Settings** in three groups: the assistant (general, speech, voice, AI, memory), what Iris can do (**Skills**, formerly Services, ordered by skill: reminders, tasks, calendar, weather, contacts, school, anime tracker, alarms, web search, notifications; and favorites), and the app (look, storage, about). The microphone permission moved to speech recognition.
- **Follow-up questions:** a new request ends an open question ("Welche Erinnerungen habe ich?" while Iris asks for a time), "Ach, vergiss es" cancels, two requests in one sentence ("Füge Käse hinzu und entferne Eier") both happen, entries named in part are found ("Lösche die Erinnerung Müll").
- **Timers** can be paused, resumed, extended and restarted; "Zeig mir meine aktiven Timer" lists them.
- **Undo** also takes back a change to the phone ("Lautstärke auf 40 Prozent", then "rückgängig").
- **Everywhere:** undo ("Rückgängig"), "sag das nochmal", "wiederhole das", backing out of any question in any words ("Nein, abbrechen", "Stopp vergiss es", "Halt").
- **The network** is told what was said and asked before, for better follow-ups.

## Checked

- 795 conversation checks in the core, and the app's 641 storm checks and 144 end-to-end checks (with the real network) pass through the core.
- Not checked on many devices: please report sentences that go wrong.

## Notes

- The release APK is for arm64 phones (practically every phone from the last years).
- The signature of this release may differ from earlier preview builds: back up and reinstall if Android refuses the update.
