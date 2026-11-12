#!/usr/bin/env python3
"""Builds nlu/data/train.tsv: sentences with their intent label, German and English, from hand-written bases and slot pools.

Everything here is invented example text (no real people, places of the user, lessons or accounts).
The honest test set is nlu/data/test.tsv: hand-written sentences that do NOT come from these templates.
"""
import itertools, random, sys
random.seed(7)

DAYS = ["heute", "morgen", "übermorgen", "am Montag", "am Dienstag", "am Freitag", "am Wochenende", "nächste Woche", "heute Abend",
        "today", "tomorrow", "on Monday", "on Friday", "this weekend", "next week", "tonight"]
PLACES = ["Berlin", "München", "Hamburg", "Köln", "Wien", "Paris", "London", "Rom", "Stuttgart", "Leipzig", "New York", "Madrid"]
NAMES = ["Anna", "Max", "Lisa", "Tom", "Mama", "Papa", "Oma", "Jonas", "Sophie", "Mia"]
TIMES = ["sechs Uhr", "7 Uhr", "halb acht", "um 6:30", "viertel nach fünf", "8 Uhr 15", "6 am", "7:30 pm", "half past six", "quarter to eight"]
MINS = ["fünf Minuten", "zehn Minuten", "eine Stunde", "30 Sekunden", "20 Minuten", "five minutes", "ten minutes", "an hour", "half an hour", "90 seconds"]
SUBJ = ["Mathe", "Deutsch", "Englisch", "Physik", "Biologie", "Chemie", "Geschichte", "Sport", "math", "english", "physics"]
APPS = ["Spotify", "WhatsApp", "die Kamera", "den Taschenrechner", "Chrome", "die Uhr", "Maps", "den Kalender", "the camera", "the calculator", "YouTube", "settings"]
LANGS = ["Englisch", "Deutsch", "Französisch", "Spanisch", "Italienisch", "English", "German", "French", "Spanish"]
WORDS = ["Katze", "Haus", "danke", "guten Morgen", "wie geht es dir", "where is the station", "thank you", "good night", "Flughafen"]
ANIMES = ["Beispielanime", "Demo Show", "Sample Anime"]
POLITE = ["", "", "", "bitte ", "kannst du ", "könntest du mir ", "hey iris ", "sag mal ", "can you ", "could you ", "please ", "iris "]
TAIL = ["", "", "", " bitte", " mal", " jetzt", " please", " für mich"]

def fill(s):
    out = s
    for key, pool in (("{day}", DAYS), ("{place}", PLACES), ("{name}", NAMES), ("{time}", TIMES), ("{dur}", MINS), ("{subj}", SUBJ),
                      ("{app}", APPS), ("{lang}", LANGS), ("{word}", WORDS), ("{anime}", ANIMES)):
        while key in out:
            out = out.replace(key, random.choice(pool), 1)
    return out

BASES = {
 "weather": ["wie wird das wetter {day}", "wie ist das wetter in {place}", "wetter {place} {day}", "regnet es {day}", "brauche ich {day} einen regenschirm", "ist es {day} kalt in {place}",
             "wie warm wird es {day}", "wird es {day} schneien", "soll ich eine jacke mitnehmen", "scheint {day} die sonne", "was sagt der wetterbericht für {place}", "wie viel grad sind es draußen",
             "what's the weather like {day}", "will it rain {day}", "weather in {place}", "do i need an umbrella", "how cold is it in {place}", "is it going to be sunny {day}", "temperature in {place} {day}", "will it snow in {place}", "regnet es morgen in {place}", "wie ist die wettervorhersage", "gewitter heute", "wie wird es am wochenende draußen", "what's the forecast for {day}", "is it going to storm tonight"],
 "time": ["wie spät ist es", "wie viel uhr ist es", "sag mir die uhrzeit", "wie spät haben wir es", "uhrzeit", "what time is it", "tell me the time", "what's the time", "current time", "time please", "hast du die uhr", "wie spät haben wir gerade", "what is the time right now", "do you have the time"],
 "date": ["welcher tag ist heute", "welches datum haben wir", "den wievielten haben wir heute", "was für ein tag ist heute", "what day is it", "what's the date today", "what is today's date", "which day is it"],
 "alarm_set": ["stell einen wecker auf {time}", "weck mich um {time}", "wecker {time}", "stelle mir einen wecker für {day} um {time}", "ich muss um {time} aufstehen weck mich", "set an alarm for {time}", "wake me up at {time}", "alarm at {time} {day}", "set my alarm to {time}"],
 "alarm_next": ["wann klingelt mein nächster wecker", "wann ist mein nächster wecker", "wann werde ich geweckt", "wie spät ist mein wecker gestellt", "when is my next alarm", "when does my alarm ring", "what time is my alarm set for", "next alarm", "um wie viel uhr klingelt mein wecker", "wann weckt mich mein wecker morgen", "what time does my alarm go off", "at what time will the alarm ring tomorrow"],
 "alarm_list": ["welche wecker habe ich", "zeig mir alle wecker", "liste meine wecker auf", "welche alarme sind aktiv", "which alarms do i have", "show all my alarms", "list my alarms", "what alarms are set", "was für wecker sind gestellt", "welche wecker sind eingestellt", "which alarms are set"],
 "timer_set": ["stell einen timer auf {dur}", "timer {dur}", "starte einen timer für {dur}", "erinnere mich in {dur}", "set a timer for {dur}", "timer for {dur}", "start a {dur} timer", "count down {dur}", "remind me in {dur}"],
 "timer_query": ["wie lange läuft der timer noch", "wie viel zeit ist noch auf dem timer", "wie lange noch beim timer", "how long is left on the timer", "how much time is left on my timer", "what timers are running"],
 "timer_cancel": ["stoppe den timer", "timer abbrechen", "lösche den timer", "beende den timer", "cancel the timer", "stop the timer", "delete my timer", "turn off the timer", "hör auf mit dem timer", "brich den timer ab", "timer stoppen", "stop my timer please"],
 "calendar_query": ["was steht {day} in meinem kalender", "habe ich {day} termine", "welche termine habe ich {day}", "was steht {day} an", "habe ich {day} etwas vor", "what's on my calendar {day}", "do i have appointments {day}", "what do i have {day}", "any events {day}", "am i free {day}"],
 "calendar_create": ["trag einen termin {day} ein", "neuer termin {day} um {time}", "erstelle einen kalendereintrag {day}", "füge {day} um {time} einen termin hinzu", "add an appointment {day} at {time}", "create a calendar event {day}", "schedule a meeting {day} at {time}", "new event {day}"],
 "school_timetable": ["wie sieht mein stundenplan {day} aus", "stundenplan {day}", "was habe ich {day} in der schule", "welche stunden habe ich {day}", "habe ich {day} schule", "zeig mir den stundenplan", "what's my timetable {day}", "show my school schedule {day}", "do i have school {day}", "timetable {day}", "which lessons do i have {day}", "was habe ich {day} für unterricht", "was für unterricht habe ich {day}", "wie sieht mein tag in der schule aus", "which classes are there {day}", "what lessons do i have {day}", "zeig mir meinen timetable"],
 "school_next_lesson": ["was ist meine nächste stunde", "nächste stunde", "welche stunde habe ich als nächstes", "was habe ich als nächstes", "was kommt jetzt", "welche stunde ist jetzt", "what is my next lesson", "next class", "what class do i have next", "which lesson is next", "next lesson please", "was habe ich als nächstes in der schule", "welche lesson kommt als nächstes", "nächste schulstunde", "what lesson is next"],
 "school_room": ["in welchem raum habe ich als nächstes unterricht", "welcher raum", "wo muss ich hin", "wo habe ich {subj}", "welcher raum ist {subj}", "wie finde ich den nächsten raum", "wohin muss ich als nächstes", "which room is my next lesson", "which room", "where do i have to go", "where is my next class", "what room is {subj} in"],
 "school_exams": ["wann schreibe ich die nächste klausur", "habe ich {day} eine klausur", "welche klausuren stehen an", "wann ist der nächste test", "klausuren diese woche", "when is my next exam", "do i have a test {day}", "upcoming exams", "next class test", "which exams are coming up", "gibt es diese woche tests", "any tests {day}", "wann ist die nächste arbeit", "stehen {day} prüfungen an"],
 "school_cancelled": ["fällt {day} etwas aus", "welche stunden fallen aus", "gibt es {day} ausfälle", "habe ich vertretung {day}", "fällt {subj} aus", "is any lesson cancelled {day}", "which lessons are cancelled", "any substitutions {day}", "is {subj} cancelled", "fallen diese woche stunden aus", "any lessons off {day}", "entfällt {day} unterricht"],
 "school_homework": ["welche hausaufgaben habe ich", "hausaufgaben {day}", "was ist in {subj} auf", "habe ich hausaufgaben für {day}", "what homework do i have", "homework for {day}", "do i have homework in {subj}", "was müssen wir für {day} machen", "was haben wir in {subj} auf", "what do we have to do for {subj}"],
 "school_messages": ["gibt es neue schulnachrichten", "zeig mir die untis nachrichten", "nachrichten von der schule", "habe ich neue mitteilungen von der schule", "any new school messages", "show my untis messages", "messages from school", "last school message"],
 "flashlight": ["schalte die taschenlampe an", "taschenlampe aus", "mach die taschenlampe an", "licht an", "taschenlampe", "mach die lampe aus", "turn on the flashlight", "flashlight off", "flashlight on", "turn off the torch", "switch on the flash light", "torch on"],
 "battery": ["wie viel akku habe ich noch", "akkustand", "wie voll ist mein handy", "wie viel prozent hat mein akku", "wie lange hält der akku noch", "how much battery do i have", "battery level", "how much charge is left", "what's my battery percentage", "battery"],
 "call": ["ruf {name} an", "ruf mal {name} an", "anrufen {name}", "telefoniere mit {name}", "wähle {name}", "call {name}", "phone {name}", "ring {name}", "dial {name}", "can you call {name}"],
 "navigation": ["navigiere nach {place}", "route nach {place}", "wie komme ich nach {place}", "bring mich nach {place}", "navigation zum bahnhof", "navigate to {place}", "directions to {place}", "take me to {place}", "how do i get to {place}", "route to the airport"],
 "song_recognize": ["welches lied ist das", "erkenne den song", "was ist das für ein lied", "shazam", "erkenne die musik", "wie heißt das lied das gerade läuft", "what song is this", "identify this song", "what's this song", "recognize the music", "name that tune"],
 "lyrics": ["liedtext von {word}", "zeig mir den songtext", "wie ist der text von dem lied", "lyrics zu {word}", "lyrics for this song", "show me the lyrics", "what are the lyrics of {word}", "songtext", "was wird in dem lied gesungen", "was singt er da", "what are they singing", "text von dem lied"],
 "translate": ["übersetze {word} auf {lang}", "wie sagt man {word} auf {lang}", "was heißt {word} auf {lang}", "translate {word} to {lang}", "how do you say {word} in {lang}", "what is {word} in {lang}", "translate this into {lang}"],
 "music_control": ["pause", "musik pausieren", "nächstes lied", "spiel weiter", "mach die musik aus", "voriges lied", "skip", "next song", "pause the music", "resume music", "previous song", "stop the music"],
 "open_app": ["öffne {app}", "starte {app}", "mach {app} auf", "open {app}", "launch {app}", "start {app}", "go to {app}", "bring me to {app}"],
 "search_web": ["suche nach {word}", "such mal nach {word} im internet", "google {word}", "was ist {word} bei wikipedia", "search for {word}", "look up {word}", "search the web for {word}", "duckduckgo {word}", "bing {word}", "google {word} bitte", "such im internet nach {word}", "google the history of {word}"],
 "calculator": ["was ist 12 mal 7", "wie viel ist 45 plus 17", "rechne 100 durch 4", "wurzel aus 144", "what is 12 times 7", "calculate 45 plus 17", "100 divided by 4", "square root of 144", "15 percent of 80", "wie viel sind 20 prozent von 50"],
 "system_settings": ["öffne die wlan einstellungen", "schalte bluetooth ein", "mach den flugmodus an", "ist wlan an", "stell die lautstärke ein", "öffne die helligkeit", "turn on bluetooth", "open wifi settings", "enable airplane mode", "is bluetooth on", "open sound settings", "switch off location"],
 "tasks": ["welche aufgaben habe ich", "was steht auf meiner to do liste", "zeig meine aufgaben für {day}", "neue aufgabe milch kaufen", "erinnere mich an die wäsche", "what tasks do i have", "show my to do list", "add a task buy milk", "my tasks for {day}", "what's on my todo list"],
 "anime": ["welche animes kommen {day} raus", "welche folgen erscheinen {day}", "was ist mein nächster anime", "welchen anime schaue ich als nächstes", "bei welchem anime hinke ich hinterher", "zeig mir {anime}", "which anime air {day}", "what episodes come out {day}", "what's my next anime", "which anime am i behind on", "show me {anime}", "any new episodes {day}"],
 "joke": ["erzähl mir einen witz", "sag einen witz", "kennst du einen guten witz", "bring mich zum lachen", "tell me a joke", "say something funny", "make me laugh", "got a joke", "erheitere mich", "bring mich mal zum lachen", "cheer me up with a joke", "erzähl was lustiges"],
 "memory_remember": ["merk dir dass ich gegen nüsse allergisch bin", "merke dir mein lieblingsessen ist pizza", "erinnere dich daran dass {name} geburtstag hat", "remember that i like tea", "remember my favorite color is blue", "note that {name} is on holiday", "denk dran dass {name} dienstags kommt", "merk dir {name} hat am montag geburtstag", "don't forget that i swim on tuesdays", "keep in mind that {name} is vegetarian"],
 "memory_recall": ["was weißt du über mich", "was hast du dir gemerkt", "woran erinnerst du dich", "what do you know about me", "what do you remember", "what did i tell you to remember"],
 "smalltalk": ["hallo", "hi iris", "guten morgen", "guten abend", "danke", "vielen dank", "wie geht es dir", "wer bist du", "hello", "thanks", "thank you", "how are you", "who are you", "good morning", "good night", "hey", "na du", "hi", "moin", "servus", "cheers", "schönen tag noch", "bis später", "tschüss", "bye", "see you later", "have a nice day", "hi there", "hallo iris", "na wie läuft es"],
 "none": ["wie hoch ist der mount everest", "wer hat das radio erfunden", "erkläre mir die relativitätstheorie", "schreibe ein gedicht über den herbst", "warum ist der himmel blau", "wie viele einwohner hat japan", "gib mir ein rezept für nudeln", "was ist der sinn des lebens",
          "who invented the telephone", "explain quantum computing", "write a poem about autumn", "why is the sky blue", "how many people live in india", "give me a recipe for pancakes", "what is the meaning of life", "tell me about the roman empire",
          "asdf gh jkl", "blah blah", "hmm okay", "ähm also", "wie funktioniert eine kaffeemaschine", "wer hat die glühbirne erfunden", "wer gewann die weltmeisterschaft 1998", "warum fliegen flugzeuge", "schreib mir eine geschichte über einen hund", "how does a car engine work", "who won the world cup in 2006", "write me a story about a robot", "what is the capital of canada", "erkläre mir wie ein computer funktioniert", "was ist die hauptstadt von polen", "tell me a fun fact about space"],
}

def variants(base):
    s = fill(base)
    p = random.choice(POLITE)
    t = random.choice(TAIL)
    # politeness and tails only on whole sentences, keep short commands short most of the time
    if len(s.split()) >= 3 and random.random() < 0.5:
        s = p + s + t
    return " ".join(s.split())

def main(n_per_base=6):
    rows = set()
    for label, bases in BASES.items():
        for b in bases:
            for _ in range(n_per_base):
                rows.add((label, variants(b)))
    rows = sorted(rows)
    random.shuffle(rows)
    out = sys.argv[1] if len(sys.argv) > 1 else "nlu/data/train.tsv"
    with open(out, "w", encoding="utf-8") as f:
        for label, text in rows:
            f.write(f"{label}\t{text}\n")
    print(len(rows), "rows,", len(BASES), "labels ->", out)

if __name__ == "__main__":
    main()
