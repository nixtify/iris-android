# Native Iris skills and command ideas

Iris stores reminders, timers, notes and list entries on the phone. They do not require a task app or an online provider. The existing neural Brain, speech engines, calendar integrations and application theme are retained.

## Using the interface

- The notebook button at the top of Home opens **Your entries**. Its reminders, timers, notes and lists use Iris cards, its modal sheet and its alert dialogs.
- Add, edit and delete entries there. Deleting asks for confirmation and offers Undo. A timer is started in the conversation and can be removed in the sheet.
- Four command ideas float directly above the input field as thought clouds. Suggestions respond locally to the draft. Tapping a cloud sends its displayed command; an incomplete reminder starts a question rather than saving a placeholder.
- Swipe the cloud area down to hide it. The sparkle button shows it again. Suggestions hide during voice mode, thinking and an open follow-up question.
- Floating motion follows the existing animation preference. Dismissal also has an accessibility action.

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

Allow notifications in **Your entries**. If exact-alarm access is missing, Iris uses Android's inexact scheduling and says that delivery may be delayed. A blocked reminder remains pending and is replanned after returning to Iris. Notification channels can also be blocked separately in Android settings. Timers produce a notification; this feature does not implement an indefinitely ringing foreground alarm. Force-stopping an app prevents Android background delivery until the app is opened again.

Iris controls its own timers. It does not claim to inspect or cancel arbitrary timers created by other clock apps. Recurring clock alarms and dismissal still use Android's clock-app intents, with an explicit handoff response rather than a claim that the clock saved the change.

## Notes, lists and stopwatch

- `Notiere die Paketnummer 12345.`
- `Zeig meine Notizen.`
- `Setze Milch auf die Einkaufsliste.`
- `Lies die Einkaufsliste.`
- `Entferne Milch von der Einkaufsliste.`
- `Add milk to my shopping list.`
- `Starte die Stoppuhr.`, `Stoppe die Stoppuhr.`, `Stoppuhr zurücksetzen.`, `Stoppuhr ablesen.`

Named lists and their entries are stored locally. A spoken deletion selects a specific entry and asks for confirmation; ambiguous matches ask which entry. Note and reminder deletion work the same way. Entry creation, supported edits/deletions and device settings have a five-minute, one-action Undo. An Undo does not overwrite an entry that has since changed. The UI has its own deletion Undo.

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
- `Rückgängig.`, `Abbrechen.`, `Hilfe.`

Notification replies require an existing free-text RemoteInput action, conversation selection where needed, and confirmation of both recipient and message. At confirmation the notification must still have the same key and post time. Iris reports the handoff to the messaging app, not delivery to the recipient. No general SMS/new-chat sender is added.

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

The base Git revision does not contain `app/src/main/assets/brain/brain.onnx`. Existing neural commands require that compatible model to be provided by the normal model/build process. The added explicit native commands and entry sheet do not require it. This work does not replace or retrain the Brain or speech models.
