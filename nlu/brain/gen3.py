"""Real speech-to-text output from the owner's own reading of the training sentences (debug speech training). The sentence that was MEANT gives the label; what the
recogniser HEARD is the input. Extreme outliers (another language, unrelated words, pasted chatter) were removed by hand. Sentences only, no personal content."""
import gen

# (heard, label, heads)
W = {}
R = [
 ("Wann ist der nächste Sonnigtag?", "weather", dict(wx="next_sun")), ("Brauche ich heute ein Regenschirm?", "weather", {}), ("Brauche ich heute einen Ringschirm?", "weather", {}),
 ("Stellen Timer auf zehn Minuten.", "timer_set", {}), ("Wegmick morgen halb sieben.", "alarm_set", {}), ("Weg mich morgen um halben.", "alarm_set", {}), ("Wan klingelt mijn echte wecker.", "alarm_next", {}),
 ("Welchen Raum ist man in der nächste Stunde?", "school_room", {}), ("Das habe ich morgen in der Schule.", "school_timetable", {}), ("Welche Hausgang habe ich für die nächste Stunde?", "school_homework", dict(nav="after", fut="next")),
 ("Dann schreibe ich die nächste Klausur.", "school_exams", dict(fut="next")), ("Zählt morgen etwas aus.", "school_cancelled", {}), ("Dann habe ich am Freitag Schluss.", "school_timetable", dict(tt="day_end")),
 ("Wann habe ich am Brett im Schluss?", "school_timetable", dict(tt="day_end")), ("Am welchen Tag habe ich den längststen Schultag?", "school_timetable", dict(tt="longest_day")),
 ("Gibt es eine neue Schulnachricht?", "school_messages", {}), ("Was ist mein nächster Termin?", "calendar_query", dict(fut="next")), ("Tagmorgen um 15 Uhr ein Termin beim Zahnarztin.", "calendar_create", {}),
 ("Ich trage morgen um fünzehn Uhr einen Termin beim Zahnarzt ein.", "calendar_create", {}), ("Er erinnere mich daran, den Möhre zu bringen.", "tasks_create", {}), ("Erinnerte mich daran, den Müll aus.", "tasks_create", {}),
 ("Welche Aufgaben habe ich noch?", "tasks_list", {}), ("Welche Animees laufen heute?", "anime_airing", {}), ("Kommt heute noch ein Anüme raus. Anume.", "anime_airing", dict(fut="upcoming")),
 ("Wann kommen die neuesten Folgen von One Piece?", "anime_title", dict(fut="next")), ("Wann kommen die nächsten Folgen One more piece?", "anime_title", dict(fut="next")),
 ("Ich habe zwölf Volk von Bleach gesehen.", "anime_progress", dict(ep="explicit")), ("Sitze Frieden aufpausiert.", "anime_status", dict(status="PAUSED")), ("Selzefrierin aufpausiert.", "anime_status", dict(status="PAUSED")),
 ("Rufe Mama an.", "call", {}), ("navigere mich zum Bahnhof.", "navigation", {}), ("Navigere mich zum Bahnhof.", "navigation", {}), ("Öffnet die Kamera.", "open_app", {}), ("Ich spiele etwas Jazz.", "music_play", {}),
 ("Mache die Taschenlampe an.", "flashlight_on", {}), ("Mache die Taschen aber an.", "flashlight_on", {}), ("Dank dir.", "smalltalk_thanks", {}), ("Bis später.", "smalltalk_farewell", {}),
 ("Wie viele ist 7 mal 23?", "calculator", {}), ("Wie viel ist 17 mal 23?", "calculator", {}), ("Die Übersetze Guten Morgen ins Englische.", "translate", {}), ("Übersetze Guten Morgen aufs Englische.", "translate", {}),
 ("Suche im Internet auf günstig flügen.", "search_web", {}), ("Erzähl mir ein Witz!", "joke", {}), ("begeht es dir", "smalltalk_howareyou", {}), ("Ich zeige mir den Text von Bohmi Rapsodi.", "lyrics", {}),
 ("What the weather tomorrow?", "weather", dict(wx="none")), ("Show me the weather of the next week.", "weather", dict(wx="week")), ("Show me the weather for next week.", "weather", dict(wx="week")),
 ("Set a timer for 10 minutes.", "timer_set", {}), ("Set the timer for ten minutes.", "timer_set", {}), ("When is my exabel?", "alarm_next", {}), ("What do I have to do? I have to school tomorrow.", "school_timetable", {}),
 ("Do I have homework enough?", "school_homework", dict(src_subject="utt")), ("Do I have homework and math?", "school_homework", dict(src_subject="utt")), ("What homework do I have to do for next lesson?", "school_homework", dict(nav="after", fut="next")),
 ("Is any lesson canceled tomorrow?", "school_cancelled", {}), ("Which day is the is my longest school day?", "school_timetable", dict(tt="longest_day")), ("What is my calendar tomorrow?", "calendar_query", {}),
 ("When is my nächste points?", "calendar_query", dict(fut="next")), ("At the dentist appointment tomorrow at 3 pm", "calendar_create", {}), ("And then his appointment tomorrow at 3 p.m. Dark.", "calendar_create", {}),
 ("Remind me to take our scratch.", "tasks_create", {}), ("Which anime are today?", "anime_airing", {}), ("There's any any anyme still air today?", "anime_airing", dict(fut="upcoming")), ("Does any enemy still air today?", "anime_airing", dict(fut="upcoming")),
 ("I watched episode 12 of Bleach.", "anime_progress", dict(ep="explicit")), ("Which episode twelve of Bleach?", "anime_progress", dict(ep="explicit")), ("Set Freeron to on hold.", "anime_status", dict(status="PAUSED")), ("S crearin on hold.", "anime_status", dict(status="PAUSED")),
 ("Call mom.", "call", {}), ("Oh Mom.", "call", {}), ("Fourth the music", "music_pause", {}), ("False the mule.", "music_pause", {}), ("Show me the lyrics of Bohemia Farofsedi.", "lyrics", {}),
 ("How much long does my battery last?", "battery", dict(attr="length")), ("Turn the Wi-Fi off.", "system_settings", {}), ("What is 17 times 23?", "calculator", {}), ("Search the web for cheap files.", "search_web", {}), ("I see you later.", "smalltalk_farewell", {}),
]
APPS = ["A craft", "A crescent", "Makro Battery", "Akku Battery", "Eku battery", "A ages", "A Eagles", "Erium", "Ayrium", "Honey Hugh", "Anniheu", "Funny Hugh", "Annie Cook", "Ani Cuckoo", "Honey Zink", "Antenopot", "Kennerbot",
        "Articonf", "Arkticons", "Ordyal", "Or dial", "Orditor", "Eves Libre", "Ewed Libreum", "Obenbar", "Bid one", "Bitte Worden", "Antennapot", "Archiv Tune", "App verifier"]


def rows(rnd):
    out = []
    for heard, label, h in R:
        for _ in range(6):
            out.append(gen.ex(heard, {} if rnd.random() < .8 else gen.make_ctx(rnd, None, True, 0), label, 2.0, "stt", **h))
    for a in APPS:
        for lead in ["open", "öffne", "starte", "open the", "mach auf", "launch"]:
            out.append(gen.ex(f"{lead} {a}", {}, "open_app", 2.0, "stt"))
    return out
