# Walk-forward rounds

Each round is tested on sentences the model had never seen, before it trains on them.

## Round 1: trained on 5633 rows, tested on 3676 new sentences: 85.6% right

bad de 84%, bad en 81%, good de 89%, good en 88%

34 of 3676 sentences (1%) were already in the training data in the same words; on the 3642 truly new ones: 85.5% right

Weakest functions (right/total):

- school_homework: 46/80
- flashlight_off: 47/80
- none: 53/80
- weather: 56/80
- timer_query: 56/80
- time: 57/80
- music_play: 57/80
- music_next: 58/80
- alarm_next: 60/80
- smalltalk: 61/79

Most frequent mix-ups (expected -> got): count

- flashlight_off -> flashlight_on: 27
- music_play -> music_pause: 19
- school_homework -> school_timetable: 13
- timer_query -> timer_cancel: 12
- weather -> calendar_query: 10
- calendar_create -> calendar_query: 9
- school_homework -> tasks_list: 9
- time -> weather: 8
- music_next -> music_previous: 8
- day_overview -> calendar_query: 7
- flashlight_on -> flashlight_off: 7
- music_next -> music_play: 7

Focus pairs (calendar vs anime vs school vs tasks vs music; errors in either direction):

- calendar_query <-> anime_airing: 1
- calendar_query <-> school_timetable: 4
- calendar_query <-> calendar_create: 9
- calendar_query <-> day_overview: 7
- school_next_lesson <-> anime_next: 6
- tasks_list <-> calendar_query: 1
- tasks_create <-> calendar_create: 2
- school_homework <-> tasks_list: 10
- school_room <-> navigation: 3
- music_pause <-> flashlight_off: 2
- anime_next <-> anime_airing: 3

## Round 2: trained on 9309 rows, tested on 3661 new sentences: 94.2% right

bad de 93%, bad en 93%, good de 95%, good en 96%

235 of 3661 sentences (6%) were already in the training data in the same words; on the 3426 truly new ones: 93.8% right

Weakest functions (right/total):

- weather: 58/80
- time: 64/80
- none: 65/80
- alarm_next: 66/80
- date: 68/79
- school_homework: 70/80
- translate: 70/80
- school_cancelled: 71/80
- tasks_list: 71/79
- calendar_query: 72/80

Most frequent mix-ups (expected -> got): count

- date -> weather: 9
- time -> weather: 6
- school_homework -> tasks_list: 6
- translate -> none: 6
- alarm_next -> alarm_set: 5
- calendar_query -> calendar_create: 5
- weather -> calendar_query: 4
- weather -> none: 4
- weather -> smalltalk: 4
- time -> timer_set: 4
- alarm_next -> calendar_query: 4
- timer_query -> timer_cancel: 4

Focus pairs (calendar vs anime vs school vs tasks vs music; errors in either direction):

- calendar_query <-> calendar_create: 5
- calendar_query <-> day_overview: 6
- school_next_lesson <-> music_next: 1
- tasks_list <-> calendar_query: 3
- school_homework <-> tasks_list: 7

## Round 3: trained on 12970 rows, tested on 3680 new sentences: 95.7% right

bad de 96%, bad en 95%, good de 96%, good en 97%

8 of 3680 sentences (0%) were already in the training data in the same words; on the 3672 truly new ones: 95.7% right

Weakest functions (right/total):

- none: 65/80
- music_play: 70/80
- music_pause: 70/80
- calendar_create: 71/80
- school_homework: 71/80
- call: 73/80
- tasks_list: 73/80
- school_exams: 74/80
- school_messages: 74/80
- smalltalk: 74/80

Most frequent mix-ups (expected -> got): count

- calendar_create -> calendar_query: 9
- school_homework -> tasks_list: 9
- call -> memory_remember: 6
- tasks_list -> day_overview: 5
- none -> day_overview: 5
- school_messages -> school_cancelled: 4
- music_play -> music_pause: 4
- search_web -> none: 4
- smalltalk -> music_previous: 4
- weather -> navigation: 3
- calendar_query -> calendar_create: 3
- school_next_lesson -> school_timetable: 3

Focus pairs (calendar vs anime vs school vs tasks vs music; errors in either direction):

- calendar_query <-> calendar_create: 12
- calendar_query <-> day_overview: 1
- school_next_lesson <-> anime_next: 1
- tasks_list <-> calendar_query: 1
- tasks_create <-> calendar_create: 1
- school_homework <-> tasks_list: 10
- anime_next <-> anime_airing: 1

## Round 4: trained on 16650 rows, tested on 3666 new sentences: 94.4% right

bad de 93%, bad en 93%, good de 95%, good en 96%

344 of 3666 sentences (9%) were already in the training data in the same words; on the 3322 truly new ones: 93.8% right

Weakest functions (right/total):

- timer_set: 51/80
- alarm_next: 62/80
- timer_query: 62/80
- calendar_query: 72/80
- song_recognize: 72/80
- smalltalk: 69/76
- weather: 73/80
- time: 73/80
- calendar_create: 74/80
- system_settings: 74/80

Most frequent mix-ups (expected -> got): count

- timer_set -> timer_cancel: 27
- timer_query -> timer_cancel: 9
- alarm_next -> alarm_list: 8
- alarm_next -> alarm_set: 6
- calendar_query -> calendar_create: 6
- flashlight_off -> flashlight_on: 5
- alarm_set -> alarm_next: 4
- alarm_next -> time: 4
- timer_query -> timer_set: 4
- calendar_create -> date: 4
- smalltalk -> weather: 4
- time -> school_next_lesson: 3

Focus pairs (calendar vs anime vs school vs tasks vs music; errors in either direction):

- calendar_query <-> anime_airing: 1
- calendar_query <-> calendar_create: 7
- calendar_query <-> day_overview: 1
- school_next_lesson <-> music_next: 3
- school_homework <-> tasks_list: 2
- anime_next <-> anime_airing: 2

## Round 5: trained on 20316 rows, tested on 3648 new sentences: 98.2% right

bad de 96%, bad en 97%, good de 100%, good en 100%

601 of 3648 sentences (16%) were already in the training data in the same words; on the 3047 truly new ones: 98.0% right

Weakest functions (right/total):

- school_next_lesson: 72/77
- school_exams: 75/80
- date: 75/79
- lyrics: 75/79
- timer_cancel: 76/80
- music_pause: 73/76
- school_cancelled: 76/79
- weather: 77/80
- alarm_next: 77/80
- school_timetable: 77/80

Most frequent mix-ups (expected -> got): count

- date -> day_overview: 4
- weather -> day_overview: 3
- music_pause -> music_play: 3
- timer_query -> time: 2
- timer_cancel -> music_pause: 2
- timer_cancel -> timer_set: 2
- school_exams -> alarm_list: 2
- school_cancelled -> school_messages: 2
- school_homework -> day_overview: 2
- tasks_create -> calendar_create: 2
- smalltalk -> time: 2
- time -> school_homework: 1

Focus pairs (calendar vs anime vs school vs tasks vs music; errors in either direction):

- calendar_query <-> day_overview: 1
- school_next_lesson <-> anime_next: 1
- school_next_lesson <-> music_next: 1
- tasks_create <-> calendar_create: 2
- anime_behind <-> anime_next: 1


## Round 6: trained on 27470 rows, tested on 2759 new sentences: 91.3% right

bad de 91%, bad en 90%, good de 94%, good en 93%

6 of 2759 sentences (0%) were already in the training data in the same words; on the 2753 truly new ones: 91.3% right

Weakest functions (right/total):

- day_overview: 31/60
- school_homework: 40/60
- music_pause: 44/60
- flashlight_off: 46/60
- tasks_list: 47/60
- school_exams: 49/60
- flashlight_on: 50/60
- smalltalk: 50/60
- timer_cancel: 50/59
- date: 51/60

Most frequent mix-ups (expected -> got): count

- day_overview -> date: 14
- tasks_list -> school_homework: 10
- school_exams -> calendar_query: 9
- school_homework -> tasks_list: 9
- flashlight_off -> flashlight_on: 9
- timer_cancel -> timer_query: 8
- music_pause -> music_play: 8
- date -> weather: 7
- time -> weather: 5
- day_overview -> calendar_query: 4
- flashlight_on -> school_room: 4
- flashlight_on -> flashlight_off: 4

Focus pairs (calendar vs anime vs school vs tasks vs music; errors in either direction):

- calendar_query <-> calendar_create: 2
- calendar_query <-> day_overview: 4
- tasks_create <-> calendar_create: 2
- school_homework <-> tasks_list: 19
- anime_next <-> anime_airing: 4
- anime_behind <-> anime_next: 1


## Round 6: trained on 27470 rows, tested on 2759 new sentences: 91.3% right

bad de 91%, bad en 90%, good de 94%, good en 93%

6 of 2759 sentences (0%) were already in the training data in the same words; on the 2753 truly new ones: 91.3% right

Weakest functions (right/total):

- day_overview: 31/60
- school_homework: 40/60
- music_pause: 44/60
- flashlight_off: 46/60
- tasks_list: 47/60
- school_exams: 49/60
- flashlight_on: 50/60
- smalltalk: 50/60
- timer_cancel: 50/59
- date: 51/60

Most frequent mix-ups (expected -> got): count

- day_overview -> date: 14
- tasks_list -> school_homework: 10
- school_exams -> calendar_query: 9
- school_homework -> tasks_list: 9
- flashlight_off -> flashlight_on: 9
- timer_cancel -> timer_query: 8
- music_pause -> music_play: 8
- date -> weather: 7
- time -> weather: 5
- day_overview -> calendar_query: 4
- flashlight_on -> school_room: 4
- flashlight_on -> flashlight_off: 4

Focus pairs (calendar vs anime vs school vs tasks vs music; errors in either direction):

- calendar_query <-> calendar_create: 2
- calendar_query <-> day_overview: 4
- tasks_create <-> calendar_create: 2
- school_homework <-> tasks_list: 19
- anime_next <-> anime_airing: 4
- anime_behind <-> anime_next: 1


## Round 7: trained on 30229 rows, tested on 1183 new sentences: 87.2% right

bad de 86%, bad en 86%, good de 89%, good en 90%

94 of 1183 sentences (8%) were already in the training data in the same words; on the 1089 truly new ones: 86.1% right

Weakest functions (right/total):

- tasks_create: 31/59
- smalltalk: 42/59
- tasks_list: 46/60
- joke: 48/58
- system_settings: 48/58
- flashlight_off: 50/60
- school_homework: 50/60
- battery: 49/58
- music_play: 53/59
- call: 53/59

Most frequent mix-ups (expected -> got): count

- tasks_create -> memory_remember: 15
- tasks_list -> school_timetable: 6
- flashlight_off -> music_pause: 5
- flashlight_off -> flashlight_on: 5
- tasks_list -> calendar_query: 5
- none -> alarm_next: 5
- tasks_create -> time: 4
- school_homework -> tasks_list: 4
- calendar_query -> weather: 4
- joke -> none: 4
- smalltalk -> none: 4
- smalltalk -> weather: 4

Focus pairs (calendar vs anime vs school vs tasks vs music; errors in either direction):

- calendar_query <-> day_overview: 2
- tasks_list <-> calendar_query: 5
- school_homework <-> tasks_list: 5
- music_pause <-> flashlight_off: 5


## Round 8: trained on 31412 rows, tested on 688 new sentences: 91.4% right

bad de 88%, bad en 92%, good de 93%, good en 95%

57 of 688 sentences (8%) were already in the training data in the same words; on the 631 truly new ones: 90.6% right

Weakest functions (right/total):

- calendar_query: 48/59
- tasks_create: 53/63
- open_app: 53/63
- music_play: 47/55
- battery: 55/62
- timer_query: 43/48
- timer_set: 49/52
- system_settings: 53/55
- flashlight_on: 54/56
- joke: 62/63

Most frequent mix-ups (expected -> got): count

- calendar_query -> day_overview: 6
- open_app -> system_settings: 4
- music_play -> music_pause: 4
- timer_query -> time: 4
- tasks_create -> calendar_create: 3
- tasks_create -> call: 3
- battery -> timer_query: 3
- music_play -> music_previous: 3
- tasks_create -> battery: 2
- tasks_create -> memory_remember: 2
- battery -> date: 2
- open_app -> weather: 2

Focus pairs (calendar vs anime vs school vs tasks vs music; errors in either direction):

- calendar_query <-> school_timetable: 2
- calendar_query <-> calendar_create: 2
- calendar_query <-> day_overview: 6
- tasks_create <-> calendar_create: 3
- timer_set <-> alarm_set: 1


## Round 9: trained on 33488 rows, tested on 813 new sentences: 34.7% right

bad de 31%, bad en 35%, good de 36%, good en 38%

79 of 813 sentences (10%) were already in the training data in the same words; on the 734 truly new ones: 28.7% right

Weakest functions (right/total):

- smalltalk_help: 0/70
- smalltalk_feeling_bad: 0/70
- smalltalk_feeling_good: 0/70
- smalltalk_insult: 5/70
- smalltalk: 7/60
- smalltalk_identity: 12/70
- smalltalk_love: 20/60
- smalltalk_compliment: 31/70
- smalltalk_farewell: 34/70
- smalltalk_howareyou: 55/69

Most frequent mix-ups (expected -> got): count

- smalltalk_insult -> smalltalk_compliment: 23
- smalltalk_help -> memory_recall: 22
- smalltalk -> joke: 17
- smalltalk_identity -> none: 15
- smalltalk -> memory_recall: 15
- smalltalk_feeling_good -> smalltalk_greeting: 14
- smalltalk_identity -> smalltalk_compliment: 12
- smalltalk_identity -> smalltalk_howareyou: 11
- smalltalk_help -> none: 11
- smalltalk_feeling_good -> day_overview: 11
- smalltalk_help -> smalltalk_howareyou: 10
- smalltalk_love -> joke: 10

Focus pairs (calendar vs anime vs school vs tasks vs music; errors in either direction):



## Round 10: trained on 34301 rows, tested on 414 new sentences: 32.1% right

bad de 33%, bad en 36%, good de 27%, good en 27%

5 of 414 sentences (1%) were already in the training data in the same words; on the 409 truly new ones: 31.5% right

Weakest functions (right/total):

- anime_progress: 0/64
- anime_status: 0/64
- anime_refresh: 0/60
- anime_changes: 0/60
- anime_airing: 50/72
- anime_next: 39/48
- anime_behind: 44/46

Most frequent mix-ups (expected -> got): count

- anime_refresh -> anime_airing: 39
- anime_progress -> anime_next: 18
- anime_progress -> anime_title: 17
- anime_changes -> anime_airing: 16
- anime_status -> music_pause: 13
- anime_changes -> school_cancelled: 13
- anime_changes -> anime_behind: 10
- anime_progress -> music_pause: 8
- anime_next -> anime_airing: 8
- anime_airing -> none: 7
- anime_progress -> anime_behind: 7
- anime_status -> none: 7

Focus pairs (calendar vs anime vs school vs tasks vs music; errors in either direction):

- calendar_query <-> anime_airing: 3
- anime_next <-> anime_airing: 12


## Round 11: trained on 34722 rows, tested on 199 new sentences: 95.0% right

bad de 95%, bad en 92%, good de 97%, good en 98%

28 of 199 sentences (14%) were already in the training data in the same words; on the 171 truly new ones: 94.2% right

Weakest functions (right/total):

- open_app: 72/79
- weather: 48/50
- school_room: 69/70

Most frequent mix-ups (expected -> got): count

- open_app -> school_messages: 5
- open_app -> weather: 2
- weather -> smalltalk_howareyou: 1
- weather -> none: 1
- school_room -> school_next_lesson: 1

Focus pairs (calendar vs anime vs school vs tasks vs music; errors in either direction):



## Round 12: trained on 34976 rows, tested on 146 new sentences: 28.1% right

bad de 25%, bad en 32%, good de 21%, good en 33%

3 of 146 sentences (2%) were already in the training data in the same words; on the 143 truly new ones: 28.7% right

Weakest functions (right/total):

- none: 14/76
- school_timetable: 27/70

Most frequent mix-ups (expected -> got): count

- school_timetable -> calendar_query: 13
- school_timetable -> school_next_lesson: 11
- none -> music_previous: 10
- school_timetable -> date: 9
- none -> alarm_next: 8
- none -> calendar_query: 7
- none -> school_room: 6
- none -> flashlight_off: 4
- none -> song_recognize: 4
- none -> school_next_lesson: 3
- none -> navigation: 3
- none -> music_next: 3

Focus pairs (calendar vs anime vs school vs tasks vs music; errors in either direction):

- calendar_query <-> school_timetable: 13

