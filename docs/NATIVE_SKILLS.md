# Native Iris skills and command ideas

Iris stores reminders, timers, notes and list entries on the phone. They do not require a task app or an online provider. The existing neural Brain, speech engines, calendar integrations and application theme are retained.

## Using the interface

- The list button at the top of Home opens **Your entries**: one sheet with the tabs Reminders, Timers, Notes and Lists.
- **New** opens the editor inside the same sheet. A reminder's time is chosen, not typed: Today, Tomorrow or a date from the calendar, the clock time, and Once/Daily/Weekdays/Weekly. A list entry names its list; existing lists are one tap away. Tapping an entry edits it.
- Deleting is immediate and offers Undo in the bar at the bottom. List entries have a tick box; ticked entries stay, struck through, until **Remove ticked**. Reminders are grouped into Upcoming and Done. A running timer shows its time left and a stop button.
- In the conversation, saved or requested entries appear as a card; a timer card counts down live, carries the timer controls and says when the timer was stopped. Tapping the card opens the sheet on the matching tab.

## One thought cloud when Iris is not sure

There are no standing suggestions. Only when the network is not sure what a sentence meant (or understood it by a narrow margin) one thought cloud rises from the left end of the input bar. It lists up to three readings of that sentence in clear type, each a whole request such as "Raum für morgen". They are the network's own nearest guesses for this sentence; a guess that needs a day and was said without one is offered for today and for tomorrow. Small talk, far-off guesses and context operations are never offered.

A tap runs the reading directly, with the values of the original sentence; saying the reading works too. The words stand still, only the cloud's outline breathes (not at all with reduced motion). The cloud leaves with the next message, with a downward swipe or through its accessibility action.

## The input bar in voice mode

The bar says what is really happening. After a tap on the microphone it shows a spinner and "Starting the microphone…" until the recogniser reports that it is ready. Only then do the moving bars, the accent outline and "Listening…" appear, followed by the words as they are understood. A long sentence keeps its newest words in view.

## Reminders and timers

Examples:

- `Erinnere mich morgen um acht an die Blumen.`
- `Erinnere mich an das Treffen in Berlin morgen um 8 Uhr.`
- `Remind me in ten minutes to call Alice.`
- `Erinnere mich täglich um 18 Uhr an die Pflanzen.`
- `Zeig meine Erinnerungen.`
- `Verschiebe die Erinnerung Blumen auf morgen um 9 Uhr.`
- `Lösche die Erinnerung Blumen.`
- `Timer für fünf Minuten.`
- `Wie lange läuft mein Timer noch?`
- `Stoppe den Timer.`

A missing title or time causes a follow-up question. Ambiguous alternatives, impossible dates, past explicit times and ambiguous/nonexistent local times around daylight-saving changes are rejected. Morning, afternoon and evening qualify the clock time. Recurrence supports daily, weekdays and weekly. A weekly example is `wöchentlich am Montag um 8 Uhr`. Recurring reminders retain the intended local clock time across a daylight-saving gap.

The SQLite record contains an ID, entry kind, title, list, due instant, zone, recurrence, original local time and pending/delivered state. AlarmManager schedules a private PendingIntent; a private receiver publishes a notification and advances recurrence only after a successful notify call. A stale broadcast cannot finish an edited/deleted entry. Repeated delivery uses a stable notification tag. Boot, package replacement, clock/zone changes and exact-alarm grants replan pending records. Existing occurrences keep their saved instant and zone when the device zone changes; subsequent recurring occurrences use the saved zone.

Allow notifications in **Your entries**. If exact-alarm access is missing, Iris uses Android's inexact scheduling and says that delivery may be delayed. A blocked reminder remains pending and is replanned after returning to Iris. Notification channels can also be blocked separately in Android settings. Force-stopping an app prevents Android background delivery until the app is opened again.

After a restart Android keeps an app's ordinary storage closed until the phone is unlocked for the first time. For that time Iris keeps a small plan in the device-protected storage: for each open timer or reminder its ID, its kind and when it rings (up to seven times of a repeating one), never a title. From it both ring before the unlocking; the notification says only "Reminder" or "Timer finished" and can be stopped without unlocking. After the unlocking the database counts again: what rang does not ring twice, reminders get their title without a sound (also one that was stopped before anybody could read it), and the next time of a repeating one is planned.

This does not work while the user restricts the battery use of Iris: from Android 13 on, the system then delivers neither `LOCKED_BOOT_COMPLETED` nor `BOOT_COMPLETED` until the app is started for another reason ([Android 13, Battery Resource Utilization](https://developer.android.com/about/versions/13/behavior-changes-13#battery-resource-utilization)). Until Iris is opened, nothing rings after a restart, whichever kind of alarm was used.

What comes more than a minute late names the time it was meant for. A timer that ended more than ten minutes ago is reported once instead of ringing for five minutes, and of a repeating reminder that was missed several times only the last one comes.

A reminder notification has the actions **Done** and **In 10 minutes**; the second creates a new single reminder, so a repeating one keeps its rhythm. Delivered single reminders stay under Done for 30 days.

A timer can be paused, resumed, made a minute longer, started again and stopped: with the buttons on its card in the conversation, in the sheet, on its notification, or by voice (`Pausiere den Timer.`, `Timer fortsetzen.`, `Verlängere den Timer um zwei Minuten.`, `Starte den Timer neu.`, `Stoppe den Timer.`). The Timers tab starts common lengths with one tap. A paused timer keeps its rest across restarts of the phone.

A running timer shows a silent countdown notification with **Pause**, **+1 min** and **Stop**. When it ends it rings on the alarm volume, repeating, until it is stopped (on the notification, in the sheet, or with "Stoppe den Timer") or five minutes have passed. The ringing uses a notification channel, not a foreground service: Do Not Disturb and a muted alarm volume silence it like other alarms of that kind.

Iris controls its own timers. It does not claim to inspect or cancel arbitrary timers created by other clock apps. Recurring clock alarms and dismissal still use Android's clock-app intents, with an explicit handoff response rather than a claim that the clock saved the change.

## Notes, lists and stopwatch

- `Notiere die Paketnummer 12345.`
- `Zeig meine Notizen.`
- `Setze Milch auf die Einkaufsliste.`
- `Lies die Einkaufsliste.`
- `Entferne Milch von der Einkaufsliste.`
- `Add milk to my shopping list.`
- `Starte die Stoppuhr.`, `Stoppe die Stoppuhr.`, `Stoppuhr zurücksetzen.`, `Stoppuhr ablesen.`

- `Hake Milch ab.`, `Leere die Einkaufsliste.`, `Was steht auf der Einkaufsliste?`

Named lists and their entries are stored locally. Removing or ticking off a list entry happens at once and can be undone; ambiguous matches ask which entry. Deleting a note or a reminder and emptying a whole list ask for confirmation first. Reading a list aloud names only the entries that are still open. Entry creation, supported edits/deletions and device settings have a five-minute, one-action Undo. An Undo does not overwrite an entry that has since changed. The UI has its own deletion Undo.

The stopwatch uses monotonic elapsed time and survives process recreation on the same boot. After reboot it resumes paused with its previously accumulated value; it does not guess an uncheckpointed running interval.

## Audio, display and apps

- `Lautstärke auf 40 Prozent.`, `Klingellautstärke auf 60 Prozent.`, `Leiser.`
- `Helligkeit auf 50 Prozent.`, `Heller.`, `Helligkeit automatisch.`
- `Nicht stören an.`, `Nicht stören aus.`, `Lautlos.`, `Vibration.`, `Klingeln.`
- `Was läuft gerade?`

Playback uses an accessible active MediaSession when the action is supported and otherwise sends media keys. Track information comes from player metadata. Session access requires the user to enable Iris Notification access. Volume, brightness and sound modes use Android APIs; missing special access opens the relevant Android settings and asks the user to repeat the command. On current Android versions Do Not Disturb changes Iris' own rule; other rules may continue to apply.

App opening retains phonetic matching and learned aliases. A close group of candidate apps now uses the existing Iris app cards and conversational choice rather than silently taking a second fuzzy guess. A confirmed spoken choice is learned as an alias locally.

## Notifications and other commands

- `Lies meine Benachrichtigungen.`
- `Lies die Nachrichten von Signal vor.`
- `Antworte bei Signal mit Ich komme später.`
- `Wecke mich werktags um sieben.`
- `Verwirf den nächsten Wecker.`
- `Wie viel sind fünf Meilen in Kilometern?`
- `70 Grad Fahrenheit in Celsius.`
- `36 km/h in m/s.`
- `Suche im Web nach Zugverbindungen.`
- `Rückgängig.`, `Befehle.`

Notification replies require an existing free-text RemoteInput action, conversation selection where needed, and confirmation of both recipient and message. At confirmation the notification must still have the same key and post time. Iris reports the handoff to the messaging app, not delivery to the recipient. No general SMS/new-chat sender is added.

"Hilfe", "Was kannst du", a bare "Stopp"/"Abbrechen" with no open question, and "Welches Lied läuft gerade?" are not handled here: they stay with the Brain (its own help, stopping, and song recognition through Audile). "Was läuft gerade?" answers from the active player when it names a title and otherwise also goes to the Brain. Stopping a timer by voice needs no confirmation and can be undone while its time has not passed.

Unit conversions cover length, mass, temperature, volume, speed and time. Gallon and cup mean US measures. German `Pfund` means 500 g; `lb`/`pound` means the international pound. Unsupported or dimensionally incompatible units are rejected. Explicit web-search commands open a browser locally; existing online-answer functionality remains available separately.

## Privacy and verification

New native skills use the existing privacy filter: their input and output are replaced with the private marker in exported conversation logs and cloud recent-turn context. Suggestion ranking runs locally. The entry database is included in Android device transfer; the existing policy excluding databases from cloud backup remains in effect.

Run:

```sh
./gradlew :app:testStableDebugUnitTest :app:lintStableDebug
./gradlew -Piris.abis=arm64-v8a :app:assembleStableDebug :app:assembleStableDebugAndroidTest
./gradlew :app:connectedStableDebugAndroidTest
```

The optional `iris.abis` property limits local APK output to the requested supported ABIs; normal distribution builds retain all existing splits and the universal APK.

Host tests cover parsing, time validation, recurrence, conversion, suggestions and privacy. Device tests cover real SQLite updates, stale reminder broadcasts, cloud selection and downward-swipe dismissal. A compiled instrumentation APK is not an executed device test. Verify notification permission denial/grant, blocked channels, exact/inexact delivery, reboot, app update, edits/deletes near delivery, dark/light themes, large fonts, keyboard, voice mode and swipe accessibility on a phone.

The trained network lives in the core repository (`core/models/brain`). The app's build copies it into `app/src/main/assets/brain/`, which Git does not track. Existing neural commands need that copy. The added explicit native commands and entry sheet do not require it. This work does not replace or retrain the Brain or speech models.
