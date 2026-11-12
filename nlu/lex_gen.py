"""Vocabulary breadth: the same request with many words people use for the same thing (egg timer / kitchen timer / countdown,
torch / lamp / flashlight, Hausaufgaben / Hausis / Schulaufgaben, ...), with correct German articles.
General knowledge of everyday words; invented sentences. Training weight is lower than hand-written rounds."""
import random, zlib

# German nouns with gender: m / f / n. Forms: nom, acc articles.
DEF_NOM = {"m": "der", "f": "die", "n": "das", "p": "die"}; DEF_ACC = {"m": "den", "f": "die", "n": "das", "p": "die"}
INDEF_NOM = {"m": "ein", "f": "eine", "n": "ein", "p": ""}; INDEF_ACC = {"m": "einen", "f": "eine", "n": "ein", "p": ""}
DE = {
 "TIMER": [("Timer","m"),("Countdown","m"),("Eieruhr","f"),("Küchenuhr","f"),("Kurzzeitwecker","m"),("Stoppuhr","f"),("Zeitschaltuhr","f")],
 "ALARM": [("Wecker","m"),("Weckruf","m"),("Weckton","m"),("Wecksignal","n"),("Weckzeit","f"),("Alarm","m"),("Aufwachzeit","f")],
 "LIGHT": [("Taschenlampe","f"),("Lampe","f"),("Handylampe","f"),("Licht","n"),("Leuchte","f"),("Blitzlicht","n"),("Handylicht","n")],
 "SONG": [("Lied","n"),("Song","m"),("Stück","n"),("Titel","m"),("Track","m"),("Melodie","f"),("Musik","f")],
 "CAL": [("Kalender","m"),("Terminkalender","m"),("Terminplaner","m"),("Agenda","f"),("Planer","m")],
 "SCHOOL": [("Unterricht","m"),("Schule","f"),("Stunde","f"),("Schulstunde","f"),("Fach","n"),("Schultag","m")],
 "HW": [("Hausaufgaben","p"),("Hausis","p"),("Schulaufgaben","p"),("Schularbeiten","p")],
 "EXAM": [("Klausur","f"),("Arbeit","f"),("Test","m"),("Prüfung","f"),("Klassenarbeit","f"),("Leistungskontrolle","f"),("Schulaufgabe","f")],
 "TODO": [("Aufgaben","p"),("To Dos","p"),("Besorgungen","p"),("Erledigungen","p"),("Aufgabenliste","f"),("To Do Liste","f")],
 "WEATHER": [("Wetter","n"),("Wetterlage","f"),("Wettervorhersage","f"),("Witterung","f"),("Prognose","f")],
 "BATT": [("Akku","m"),("Batterie","f"),("Ladung","f"),("Akkustand","m"),("Ladestand","m")],
}
EN = {
 "TIMER": ["timer","countdown","egg timer","kitchen timer","stopwatch timer","countdown clock"],
 "ALARM": ["alarm","alarm clock","wake up call","wake time","buzzer","morning alarm"],
 "LIGHT": ["flashlight","torch","phone light","lamp","light","flash light"],
 "SONG": ["song","track","tune","piece","music","title"],
 "CAL": ["calendar","diary","agenda","planner","schedule"],
 "SCHOOL": ["lesson","class","period","school","subject","school day"],
 "HW": ["homework","assignments","school work","homework tasks","work for school"],
 "EXAM": ["exam","test","written test","class test","assessment","quiz"],
 "TODO": ["tasks","to dos","chores","errands","to do list","task list"],
 "WEATHER": ["weather","forecast","weather outlook","conditions outside","weather report"],
 "BATT": ["battery","charge","battery level","power","juice"],
}
DAYS_DE = ["heute","morgen","übermorgen","am Montag","am Freitag","am Wochenende","nächste Woche","heute Abend"]
DAYS_EN = ["today","tomorrow","the day after tomorrow","on Monday","on Friday","this weekend","next week","tonight"]
DUR_DE = ["5 Minuten","10 Minuten","20 Minuten","eine halbe Stunde","45 Sekunden","eine Stunde"]
DUR_EN = ["5 minutes","10 minutes","20 minutes","half an hour","45 seconds","one hour"]
TIME_DE = ["6 Uhr","7:30","halb acht","Viertel nach sechs","5:45","8 Uhr"]
TIME_EN = ["6 o'clock","7:30","half past seven","quarter past six","5:45","8 am"]

# Templates: {X} = noun, {X.da} definite accusative + noun, {X.dn} definite nominative + noun, {X.ia} indefinite accusative + noun,
# {D} day word, {DUR} duration, {T} clock time. German templates are grammatical for every noun of the slot.
T = {
"timer_set": (["Stell {TIMER.ia} auf {DUR}","Starte {TIMER.ia} für {DUR}","{TIMER} {DUR} bitte","Lass {TIMER.ia} {DUR} laufen","Setz {TIMER.ia} auf {DUR}","Mach {TIMER.ia} an, {DUR}","Ich brauche {TIMER.ia} für {DUR}","Kannst du {TIMER.ia} für {DUR} starten"],
              ["Set a {TIMER} for {DUR}","Start a {TIMER} for {DUR}","{TIMER} {DUR} please","Run a {TIMER} for {DUR}","I need a {TIMER} for {DUR}","Can you start a {TIMER} for {DUR}","Put a {TIMER} on for {DUR}","Begin a {TIMER}, {DUR}"]),
"timer_query": (["Wie lange läuft {TIMER.dn} noch","Wie viel Zeit ist noch auf {TIMER.dt}","Ist {TIMER.dn} bald durch","Wann ist {TIMER.dn} fertig","Was zeigt {TIMER.dn}","Wie weit ist {TIMER.dn}","Läuft {TIMER.dn} noch","Wie lange noch bei {TIMER.dt}"],
                ["How long is left on the {TIMER}","Is the {TIMER} almost done","When does the {TIMER} end","What does the {TIMER} show","How far along is the {TIMER}","Is the {TIMER} still running","How much longer on the {TIMER}","How much time remains on the {TIMER}"]),
"timer_cancel": (["Brich {TIMER.da} ab","Stopp {TIMER.da}","Lösch {TIMER.da}","Schalte {TIMER.da} aus","Vergiss {TIMER.da}","Beende {TIMER.da}","{TIMER.da} kannst du vergessen","Ich brauche {TIMER.da} nicht mehr, stopp ihn"],
                 ["Cancel the {TIMER}","Stop the {TIMER}","Delete the {TIMER}","Turn off the {TIMER}","Forget about the {TIMER}","End the {TIMER}","Never mind the {TIMER}","I don't need the {TIMER} anymore, stop it"]),
"alarm_set": (["Stell {ALARM.ia} auf {T}","Weck mich um {T}","{ALARM} für {D} um {T}","Ich brauche {ALARM.ia} um {T}","Erstelle {ALARM.ia} für {T}","Mach {ALARM.ia} für {D} um {T}","Kannst du {ALARM.ia} auf {T} stellen","Setz {ALARM.ia} {D} auf {T}"],
              ["Set an {ALARM} for {T}","Wake me at {T}","{ALARM} for {D} at {T}","I need an {ALARM} at {T}","Create an {ALARM} for {T}","Make an {ALARM} for {D} at {T}","Can you set an {ALARM} for {T}","Put an {ALARM} on for {D} at {T}"]),
"alarm_next": (["Wann ist {ALARM.dn}","Wann klingelt {ALARM.dn} {D}","Auf wie viel Uhr ist {ALARM.dn} gestellt","Wann geht {ALARM.dn} {D} los","Um wie viel Uhr ist {ALARM.dn} {D}","Wie früh ist {ALARM.dn}","Wann ertönt {ALARM.dn}","Was ist {ALARM.dn} {D}"],
               ["When is my {ALARM}","When does my {ALARM} ring {D}","What time is my {ALARM} set for","When does the {ALARM} go off {D}","What time is the {ALARM} {D}","How early is my {ALARM}","When will the {ALARM} sound","What's my {ALARM} {D}"]),
"flashlight_on": (["Schalte {LIGHT.da} ein","Mach {LIGHT.da} an","{LIGHT} an","Schalte {LIGHT.da} an","Ich brauche {LIGHT.da}","Aktiviere {LIGHT.da}","Kannst du {LIGHT.da} anmachen","Starte {LIGHT.da}"],
                  ["Turn on the {LIGHT}","Switch on the {LIGHT}","{LIGHT} on","Turn the {LIGHT} on","I need the {LIGHT}","Enable the {LIGHT}","Can you turn on the {LIGHT}","Start the {LIGHT}"]),
"flashlight_off": (["Schalte {LIGHT.da} aus","Mach {LIGHT.da} aus","{LIGHT} aus","Schalte {LIGHT.da} ab","Ich brauche {LIGHT.da} nicht mehr","Deaktiviere {LIGHT.da}","Kannst du {LIGHT.da} ausmachen","Stopp {LIGHT.da}"],
                   ["Turn off the {LIGHT}","Switch off the {LIGHT}","{LIGHT} off","Turn the {LIGHT} off","I don't need the {LIGHT} anymore","Disable the {LIGHT}","Can you turn off the {LIGHT}","Stop the {LIGHT}"]),
"music_play": (["Spiel {SONG.da}","Spiel {SONG.da} weiter","Setze {SONG.da} fort","Starte {SONG.da}","Mach {SONG.da} wieder an","{SONG} weiter","Lass {SONG.da} laufen","Spiel bitte {SONG.da} ab"],
               ["Play the {SONG}","Resume the {SONG}","Continue the {SONG}","Start the {SONG}","Turn the {SONG} back on","{SONG} on","Let the {SONG} play","Please play the {SONG}"]),
"music_pause": (["Pausiere {SONG.da}","Halte {SONG.da} an","Stopp {SONG.da}","Mach {SONG.da} aus","{SONG} aus","Stell {SONG.da} stumm","Leg {SONG.da} kurz auf Eis","Pause für {SONG.da}"],
                ["Pause the {SONG}","Hold the {SONG}","Stop the {SONG}","Turn off the {SONG}","{SONG} off","Mute the {SONG}","Put the {SONG} on hold","Pause for the {SONG}"]),
"music_next": (["Spiel {SONG.da} danach","Spring zum nächsten {SONG.nom}","Das nächste {SONG.nom} bitte","Überspring {SONG.da}","Nächstes {SONG.nom}","Geh zum nächsten {SONG.nom}","Wechsle zum nächsten {SONG.nom}","Weiter zum nächsten {SONG.nom}"],
               ["Skip to the next {SONG}","Play the next {SONG}","Next {SONG} please","Skip this {SONG}","Go to the next {SONG}","Switch to the next {SONG}","Move on to the next {SONG}","The next {SONG} please"]),
"music_previous": (["Spring zum vorherigen {SONG.nom}","Das vorherige {SONG.nom} bitte","Zurück zum letzten {SONG.nom}","Spiel das {SONG.nom} davor","Geh zum vorigen {SONG.nom}","Ein {SONG.nom} zurück","Vorheriges {SONG.nom}","Wechsle zum früheren {SONG.nom}"],
                   ["Go back to the previous {SONG}","The previous {SONG} please","Back to the last {SONG}","Play the {SONG} before","Go to the earlier {SONG}","One {SONG} back","Previous {SONG}","Switch to the prior {SONG}"]),
"song_recognize": (["Welches {SONG.nom} ist das","Wie heißt {SONG.dn} das gerade läuft","Erkenne {SONG.da} das läuft","Was ist das für {SONG.ia}","Wer singt {SONG.da}","Finde heraus welches {SONG.nom} läuft","Nenn mir {SONG.da} das gerade spielt","Kannst du {SONG.da} erkennen"],
                    ["What {SONG} is this","What's the name of the {SONG} that is playing","Identify the {SONG} that is on","What kind of {SONG} is this","Who sings this {SONG}","Find out which {SONG} is playing","Name the {SONG} that is playing","Can you recognize this {SONG}"]),
"lyrics": (["Zeig mir den Text zu {SONG.dd}","Text von {SONG.dd}","Ich will den Text von {SONG.dd} lesen","Zeig die Worte von {SONG.dd}","Hol den Text zu {SONG.dd}","Was wird in {SONG.dd} gesungen"],
           ["Show me the lyrics of this {SONG}","Lyrics for this {SONG}","I want to read the words of this {SONG}","Show the words of this {SONG}","Get the text of this {SONG}","What is sung in this {SONG}"]),
"calendar_query": (["Was steht {D} in meinem {CAL.nom}","Habe ich {D} etwas im {CAL.nom}","Zeig mir meinen {CAL.nom} für {D}","Was ist {D} in meinem {CAL.nom} eingetragen","Bin ich {D} laut {CAL.nom} frei","Schau in meinen {CAL.nom} {D}","Was habe ich {D} im {CAL.nom}","Lies meinen {CAL.nom} für {D} vor"],
                   ["What is in my {CAL} {D}","Do I have anything in my {CAL} {D}","Show me my {CAL} for {D}","What's entered in my {CAL} {D}","Am I free {D} according to my {CAL}","Check my {CAL} {D}","What do I have in my {CAL} {D}","Read my {CAL} for {D}"]),
"school_timetable": (["Was habe ich {D} in {SCHOOL.nom}","Wie sieht mein {SCHOOL.nom} {D} aus","Zeig mir meinen Stundenplan für {D}","Welche Stunden habe ich {D}","Zeig den {SCHOOL.nom} {D}","Was steht {D} im Stundenplan","Welche Fächer habe ich {D}","Gib mir meinen Schulplan für {D}"],
                     ["What do I have in {SCHOOL} {D}","What does my {SCHOOL} look like {D}","Show me my timetable for {D}","Which lessons do I have {D}","Show the {SCHOOL} {D}","What's on the timetable {D}","Which subjects do I have {D}","Give me my school plan for {D}"]),
"school_homework": (["Welche {HW.nom} habe ich {D}","Hast du {HW.nom} für {D}","Zeig mir meine {HW.nom}","Was sind die {HW.nom} für {D}","Welche {HW.nom} sind offen","Gibt es {HW.nom} für {D}","Liste meine {HW.nom} auf","Habe ich {D} {HW.nom}"],
                    ["What {HW} do I have {D}","Is there {HW} for {D}","Show me my {HW}","What are the {HW} for {D}","Which {HW} are open","Do we have {HW} for {D}","List my {HW}","Do I have {HW} {D}"]),
"school_exams": (["Wann ist meine nächste {EXAM.nom}","Habe ich {D} {EXAM.ia}","Welche {EXAM.nom} stehen an","Wann schreibe ich {EXAM.da}","Zeig meine {EXAM.nom} Termine","Gibt es {D} {EXAM.ia}","Wann ist {EXAM.dn}","Muss ich bald {EXAM.ia} schreiben"],
                 ["When is my next {EXAM}","Do I have a {EXAM} {D}","Which {EXAM} are coming up","When do I write the {EXAM}","Show my {EXAM} dates","Is there a {EXAM} {D}","When is the {EXAM}","Do I have to take a {EXAM} soon"]),
"school_cancelled": (["Welche {SCHOOL.nom} {OFF} {D}","Gibt es {D} Ausfälle","{SCHOOL.dn} {OFF} {D}, oder","Wird {D} {SCHOOL.da} vertreten","Fällt {D} etwas aus","Welche Stunden entfallen {D}","Ist {D} eine Vertretung eingeplant","Findet {SCHOOL.dn} {D} statt"],
                     ["Which {SCHOOL} {OFF} {D}","Are there cancellations {D}","The {SCHOOL} {OFF} {D}, right","Is the {SCHOOL} substituted {D}","Is anything off {D}","Which lessons are dropped {D}","Is a substitution planned {D}","Does the {SCHOOL} take place {D}"]),
"tasks_list": (["Zeig mir meine {TODO.nom}","Was steht auf meiner Liste {D}","Welche {TODO.nom} sind {D} fällig","Lies meine {TODO.nom} vor","Was habe ich {D} noch zu erledigen","Liste meine {TODO.nom} auf","Zeig offene {TODO.nom}","Was ist noch zu tun {D}"],
               ["Show me my {TODO}","What's on my list {D}","Which {TODO} are due {D}","Read my {TODO}","What do I still have to do {D}","List my {TODO}","Show open {TODO}","What's left to do {D}"]),
"weather": (["Wie ist {WEATHER.dn} {D}","Wie wird {WEATHER.dn} {D}","Sag mir {WEATHER.da} für {D}","Was sagt {WEATHER.dn} {D}","Zeig mir {WEATHER.da} für {D}","{WEATHER} {D}","Wie sieht {WEATHER.dn} {D} aus","Gib mir {WEATHER.da} für {D}"],
            ["What's the {WEATHER} {D}","How will the {WEATHER} be {D}","Tell me the {WEATHER} for {D}","What does the {WEATHER} say {D}","Show me the {WEATHER} for {D}","{WEATHER} {D}","What does the {WEATHER} look like {D}","Give me the {WEATHER} for {D}"]),
"battery": (["Wie hoch ist {BATT.dn}","Wie viel {BATT.nom} habe ich noch","Wie steht es um {BATT.da}","Sag mir {BATT.da}","Ist {BATT.dn} schwach","Prüf {BATT.da}","Wie ist {BATT.dn} jetzt","Wie viel {BATT.nom} ist übrig"],
            ["What's the {BATT}","How much {BATT} do I have left","How is the {BATT}","Tell me the {BATT}","Is the {BATT} low","Check the {BATT}","What's the {BATT} now","How much {BATT} is left"]),
}


def _de_noun(kind, spec):
    noun, g = spec
    return noun, g


def _fill_de(t, rnd):
    import re
    out = t
    for m in re.finditer(r"\{([A-Z]+)(?:\.(da|dn|ia|nom|dd|dt))?\}", t):
        key, form = m.group(1), m.group(2)
        if key in DE:
            noun, g = rnd.choice(DE[key])
            if form == "da": rep = f"{DEF_ACC[g]} {noun}"
            elif form == "dn": rep = f"{DEF_NOM[g]} {noun}"
            elif form == "ia": rep = (f"{INDEF_ACC[g]} {noun}").strip()
            elif form == "dt": rep = {"m": "dem", "f": "der", "n": "dem", "p": "den"}[g] + f" {noun}"
            elif form == "dd": rep = {"m": "diesem", "f": "dieser", "n": "diesem", "p": "diesen"}[g] + f" {noun}"
            else: rep = noun
            out = out.replace(m.group(0), rep, 1)
    out = out.replace("{D}", rnd.choice(DAYS_DE)).replace("{DUR}", rnd.choice(DUR_DE)).replace("{T}", rnd.choice(TIME_DE))
    return out.replace("{OFF}", rnd.choice(["fällt aus", "entfällt", "fällt weg", "findet nicht statt"]))


def _fill_en(t, rnd):
    import re
    out = t
    for m in re.finditer(r"\{([A-Z]+)\}", t):
        k = m.group(1)
        if k in EN: out = out.replace(m.group(0), rnd.choice(EN[k]), 1)
    out = out.replace("{D}", rnd.choice(DAYS_EN)).replace("{DUR}", rnd.choice(DUR_EN)).replace("{T}", rnd.choice(TIME_EN))
    return out.replace("{OFF}", rnd.choice(["is cancelled", "is off", "is dropped", "doesn't take place"]))


def generate(seed_tag=1, per=32):
    rows = []
    for label, (de_t, en_t) in T.items():
        for lang, temps, fn in (("de", de_t, _fill_de), ("en", en_t, _fill_en)):
            rnd = random.Random(zlib.crc32(f"{label}|{lang}|{seed_tag}|lex".encode()))
            seen = set()
            tries = 0
            while len(seen) < per and tries < per * 20:
                tries += 1
                s = fn(rnd.choice(temps), rnd)
                if "{" not in s and s.lower() not in seen: seen.add(s.lower()); rows.append((label, s[0].upper() + s[1:], lang))
    return rows


