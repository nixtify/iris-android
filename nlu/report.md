# Intent model report

Training rows: 5631 (older templates 1819 at weight 0.5, curated 3720: good en 936, bad en 919, good de 946, bad de 919 (bad at weight 0.5), real spoken 92 at weight 4), labels: 46, features kept: 15237, model file: 5.78 MB
Hand-written test set: 150 sentences, accuracy 99.3% (pruned model as shipped: 99.3%)

## Per intent (right / total)

- alarm_list: 4/4
- alarm_next: 4/4
- alarm_set: 4/4
- anime_airing: 3/3
- anime_behind: no test sentences
- anime_next: 1/1
- anime_title: no test sentences
- battery: 4/4
- calculator: 4/4
- calendar_create: 4/4
- calendar_query: 4/4
- call: 4/4
- date: 4/4
- day_overview: no test sentences
- flashlight_off: 3/3
- flashlight_on: 3/3
- joke: 3/3
- lyrics: 3/3
- memory_recall: 3/3
- memory_remember: 3/3
- music_next: 2/2
- music_pause: 2/2
- music_play: no test sentences
- music_previous: no test sentences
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
- tasks_create: no test sentences
- tasks_list: 4/4
- time: 4/5
- timer_cancel: 3/3
- timer_query: 3/3
- timer_set: 4/4
- translate: 4/4
- weather: 6/6

## Wrong answers

- expected time, got school_timetable (0.37): what time do we have
