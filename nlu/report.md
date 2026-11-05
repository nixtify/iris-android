# Intent model report

Training rows: 2187 (+ 2187 noisy copies), labels: 37, features kept: 11522, model file: 3.54 MB
Hand-written test set: 150 sentences, accuracy 96.0% (pruned model as shipped: 96.0%)

## Per intent (right / total)

- alarm_list: 4/4
- alarm_next: 3/4
- alarm_set: 4/4
- anime: 4/4
- battery: 4/4
- calculator: 4/4
- calendar_create: 3/4
- calendar_query: 4/4
- call: 4/4
- date: 4/4
- flashlight: 6/6
- joke: 3/3
- lyrics: 3/3
- memory_recall: 2/3
- memory_remember: 3/3
- music_control: 4/4
- navigation: 4/4
- none: 5/5
- open_app: 4/4
- school_cancelled: 4/4
- school_exams: 4/4
- school_homework: 3/3
- school_messages: 3/3
- school_next_lesson: 4/5
- school_room: 5/5
- school_timetable: 5/5
- search_web: 4/4
- smalltalk: 5/5
- song_recognize: 3/4
- system_settings: 4/4
- tasks: 4/4
- time: 4/5
- timer_cancel: 3/3
- timer_query: 3/3
- timer_set: 4/4
- translate: 4/4
- weather: 6/6

## Wrong answers

- expected time, got school_timetable (0.57): what time do we have
- expected alarm_next, got weather (0.38): what time will i be woken tomorrow
- expected calendar_create, got calendar_query (0.48): put a meeting in my calendar for monday
- expected school_next_lesson, got school_exams (0.49): my next class
- expected song_recognize, got music_control (0.54): identify the music
- expected memory_recall, got none (0.32): what have you saved about me
