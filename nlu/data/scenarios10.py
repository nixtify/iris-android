"""Fresh multi-turn certification cases (context, sentence, expected act, expected heads), written after the data was frozen. Invented titles only."""
LES = {"last": "school_timetable", "shown": "lesson", "titles": ["Mathematik", "Englisch", "Physik", "Sport"], "focus": -1, "has": ["date"], "age": 0}
LES1 = {"last": "school_next_lesson", "shown": "lesson", "titles": ["Chemie"], "focus": 0, "has": ["date"], "age": 0}
HW = {"last": "school_homework", "shown": "homework", "titles": ["Deutsch", "Biologie"], "focus": -1, "has": [], "age": 0}
ANI = {"last": "anime_airing", "shown": "anime", "titles": ["Frieren", "Bleach", "Dandadan"], "focus": -1, "has": ["date"], "age": 0}
WEA = {"last": "weather", "shown": "weather", "titles": ["Hamburg"], "focus": 0, "has": ["date", "place"], "age": 0}
EVT = {"last": "calendar_query", "shown": "event", "titles": ["Zahnarzt", "Training"], "focus": -1, "has": ["date"], "age": 0}
CASES = [
 (LES, "und was kommt danach", "op_list", {"nav": "after"}), (LES, "in welchem Raum ist die dritte Stunde", "op_list", {"nav": "nth", "attr": "room"}),
 (LES, "wer unterrichtet Physik", "op_list", {"nav": "subject", "attr": "teacher"}), (LES, "and what is the last one", "op_list", {"nav": "last"}),
 (LES, "wie lange dauert Sport", "op_list", {"nav": "subject", "attr": "length"}), (LES1, "welcher Raum war das nochmal", "op_list", {"attr": "room"}),
 (LES1, "und danach", "op_list", {"nav": "after"}), (LES1, "gibt es Hausaufgaben dafür", "school_homework", {"src_subject": "ctx"}),
 (LES1, "wann schreiben wir darin die nächste Arbeit", "school_exams", {"src_subject": "ctx"}), (HW, "bis wann ist die Deutsch Aufgabe fällig", "op_list", {"attr": "due"}),
 (HW, "and the second one", "op_list", {"nav": "nth"}), (HW, "und was sagt der Lehrer zur Biologie Aufgabe", "op_list", {"nav": "subject"}),
 (ANI, "und morgen", "op_revise", {"src_date": "utt"}), (ANI, "was ist mit Bleach", "op_list", {"nav": "subject"}), (ANI, "die zweite", "op_list", {"nav": "nth"}),
 (WEA, "and tomorrow", "op_revise", {"src_date": "utt"}), (WEA, "und in München", "op_revise", {"src_place": "utt"}), (WEA, "wird es heute noch regnen", "op_list", {"attr": "rain"}),
 (WEA, "how cold is it", "op_list", {"attr": "temp"}), (EVT, "wann fängt der Zahnarzt an", "op_list", {"attr": "time"}), (EVT, "und der zweite", "op_list", {"nav": "nth"}),
 ({"last": "flashlight_on", "age": 0}, "okay jetzt wieder aus", "flashlight_off", {}), ({"last": "flashlight_off", "age": 0}, "and on again", "flashlight_on", {}),
 ({"last": "music_play", "age": 0}, "stopp mal kurz", "music_pause", {}), ({"last": "timer_set", "age": 0}, "mach nochmal einen", "op_repeat", {}),
 ({"last": "weather", "age": 0}, "kannst du das wiederholen", "op_say_again", {}), ({"last": "call", "shown": "", "expect": "choice", "titles": ["Paula", "Paula"], "age": 0}, "die zweite Nummer", "op_pick", {}),
 ({"last": "call", "expect": "choice", "titles": ["Paula", "Paula"], "age": 0}, "nimm die Privatnummer", "op_pick", {}),
 ({"last": "alarm_set", "expect": "confirm", "age": 0}, "ja bitte", "op_confirm", {}), ({"last": "anime_status", "expect": "confirm", "age": 0}, "nee lass mal", "op_deny", {}),
 ({"last": "anime_progress", "expect": "confirm", "age": 0}, "yes do it", "op_confirm", {}), ({"last": "alarm_set", "expect": "slot", "slot": "time", "age": 0}, "um halb acht", "op_answer", {}),
 ({"last": "timer_set", "expect": "slot", "slot": "duration", "age": 0}, "twenty minutes", "op_answer", {}), ({"last": "call", "expect": "slot", "slot": "person", "age": 0}, "Papa", "op_answer", {}),
 ({"last": "weather", "expect": "slot", "slot": "place", "age": 0}, "in Köln", "op_answer", {}), ({"last": "calendar_create", "expect": "slot", "slot": "title", "age": 0}, "Elternabend", "op_answer", {}),
 ({"last": "call", "age": 0}, "ruf ihn nochmal an", "call", {"src_person": "ctx"}), ({"last": "lyrics", "age": 0}, "und der Text dazu", "lyrics", {}),
 ({"last": "school_timetable", "shown": "lesson", "titles": ["Kunst", "Musik"], "focus": -1, "has": ["date"], "age": 0}, "was habe ich dann am Montag", "school_timetable", {"src_date": "utt"}),
 ({}, "und danach", "none", {}), ({}, "ja", "none", {}), ({}, "die dritte", "none", {}),
]
