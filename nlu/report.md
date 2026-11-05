# Intent model report

Training rows: 1819 (+ 1819 noisy copies), labels: 37, features kept: 10697, model file: 3.29 MB
Hand-written test set: 150 sentences, accuracy 98.7% (pruned model as shipped: 98.7%)

## Per intent (right / total)

- alarm_list: 4/4
- alarm_next: 3/4
- alarm_set: 4/4
- anime: 4/4
- battery: 4/4
- calculator: 4/4
- calendar_create: 4/4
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
- school_next_lesson: 5/5
- school_room: 5/5
- school_timetable: 5/5
- search_web: 4/4
- smalltalk: 5/5
- song_recognize: 4/4
- system_settings: 4/4
- tasks: 4/4
- time: 5/5
- timer_cancel: 3/3
- timer_query: 3/3
- timer_set: 4/4
- translate: 4/4
- weather: 6/6

## Wrong answers

- expected alarm_next, got weather (0.36): what time will i be woken tomorrow
- expected memory_recall, got none (0.38): what have you saved about me
