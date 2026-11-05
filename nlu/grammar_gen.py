"""Grammar variety: the same request in many sentence shapes (polite, subjunctive, indirect question, embedded in 'I'd like to know ...').
Per function a few short CORES, each either a question clause ('q') or an action ('a'); every core is wrapped in several frames.
Invented content only. Used for training at a lower weight, so vocabulary comes from the hand-written rounds and shape from here."""
import random, zlib

# label: ("q"|"a", [english cores], [german cores])
#   q cores: embedded clause ("what time it is" / "wie spät es ist");  a cores: bare action ("turn on the flashlight" / "die Taschenlampe einzuschalten")
CORES = {
"weather": ("q", ["what the weather will be like tomorrow","whether it is going to rain today","how warm it gets on Sunday","if I need an umbrella"], ["wie das Wetter morgen wird","ob es heute regnet","wie warm es am Sonntag wird","ob ich einen Regenschirm brauche"]),
"time": ("q", ["what time it is","what the time is right now","how late it is","what the clock says"], ["wie spät es ist","wie viel Uhr es gerade ist","wie spät es schon ist","was die Uhr zeigt"]),
"date": ("q", ["what the date is today","which day it is","what day of the week it is","what date we have"], ["welches Datum heute ist","welcher Tag heute ist","welcher Wochentag heute ist","welches Datum wir haben"]),
"alarm_set": ("a", ["set an alarm for 7 o'clock","wake me at half past six","create an alarm for tomorrow at 5","put an alarm on for quarter to eight"], ["einen Wecker auf 7 Uhr stellen", "mich um halb sieben wecken", "einen Wecker für morgen um 5 erstellen", "einen Wecker auf Viertel vor acht stellen"]),
"alarm_next": ("q", ["when my next alarm rings","what time my alarm is set for","when I will be woken up","when the alarm goes off tomorrow"], ["wann mein nächster Wecker klingelt","auf wie viel Uhr mein Wecker gestellt ist","wann ich geweckt werde","wann morgen der Wecker losgeht"]),
"alarm_list": ("q", ["which alarms I have","how many alarms are set","what alarms are active","all the alarms I created"], ["welche Wecker ich habe","wie viele Wecker gestellt sind","welche Wecker aktiv sind","alle Wecker die ich erstellt habe"]),
"timer_set": ("a", ["set a timer for 10 minutes","start a countdown of five minutes","start a timer for half an hour","set a 20 minute timer"], ["einen Timer auf 10 Minuten stellen", "einen Countdown von fünf Minuten starten", "einen Timer für eine halbe Stunde starten", "einen 20 Minuten Timer stellen"]),
"timer_query": ("q", ["how much time is left on the timer","how long the countdown still runs","when the timer ends","what the timer shows"], ["wie viel Zeit auf dem Timer noch übrig ist","wie lange der Countdown noch läuft","wann der Timer endet","was der Timer zeigt"]),
"timer_cancel": ("a", ["cancel the timer","stop the countdown","delete the timer","turn off the timer"], ["den Timer abbrechen", "den Countdown stoppen", "den Timer löschen", "den Timer ausschalten"]),
"calendar_query": ("q", ["what is in my calendar tomorrow","if I have appointments on Friday","whether I am free on Saturday","what meetings I have today"], ["was morgen in meinem Kalender steht","ob ich am Freitag Termine habe","ob ich am Samstag frei bin","welche Meetings ich heute habe"]),
"calendar_create": ("a", ["add an appointment for tomorrow at 3 to my calendar","create a calendar event for Friday","put a meeting in my calendar on Monday","schedule a dentist visit next Tuesday"], ["einen Termin für morgen um 15 Uhr in meinen Kalender eintragen", "ein Kalenderereignis für Freitag erstellen", "ein Meeting am Montag in meinen Kalender setzen", "einen Zahnarzttermin für nächsten Dienstag planen"]),
"school_timetable": ("q", ["what lessons I have tomorrow","what is on my timetable","which classes I have on Thursday","what my school day looks like"], ["welche Stunden ich morgen habe","was auf meinem Stundenplan steht","welchen Unterricht ich am Donnerstag habe","wie mein Schultag aussieht"]),
"school_next_lesson": ("q", ["what my next lesson is","which class comes next","what subject I have next","what is next at school"], ["was meine nächste Stunde ist","welcher Unterricht als Nächstes kommt","welches Fach ich als Nächstes habe","was als Nächstes in der Schule ansteht"]),
"school_room": ("q", ["which room my next lesson is in","where I have to go for my next class","what the room of the next lesson is","where the next lesson takes place"], ["in welchem Raum meine nächste Stunde ist","wohin ich für meinen nächsten Unterricht muss","wie der Raum der nächsten Stunde heißt","wo die nächste Stunde stattfindet"]),
"school_exams": ("q", ["when my next exam is","which tests are coming up","if I have a test tomorrow","when I write the next class test"], ["wann meine nächste Klausur ist","welche Tests anstehen","ob ich morgen einen Test habe","wann ich die nächste Klassenarbeit schreibe"]),
"school_cancelled": ("q", ["whether any lesson is cancelled","which lessons are dropped tomorrow","if there are substitutions today","whether the first period is off"], ["ob eine Stunde ausfällt","welche Stunden morgen entfallen","ob es heute Vertretungen gibt","ob die erste Stunde ausfällt"]),
"school_homework": ("q", ["what homework I have for tomorrow","which assignments are due","if there is homework in math","what I have to do for school"], ["welche Hausaufgaben ich für morgen habe","welche Aufgaben fällig sind","ob es Hausaufgaben in Mathe gibt","was ich für die Schule machen muss"]),
"school_messages": ("q", ["if the school sent me a message","whether there are new messages in Untis","what the school announced","if I have new school mail"], ["ob die Schule mir eine Nachricht geschickt hat","ob es neue Nachrichten in Untis gibt","was die Schule angekündigt hat","ob ich neue Schulpost habe"]),
"day_overview": ("q", ["what my day looks like","what is going on today","what I should know about today","what the plan for today is"], ["wie mein Tag aussieht","was heute los ist","was ich über heute wissen sollte","wie der Plan für heute aussieht"]),
"flashlight_on": ("a", ["turn on the flashlight","switch on the torch","light up the room with my phone","put the flashlight on"], ["die Taschenlampe einschalten", "die Lampe anmachen", "den Raum mit dem Handy ausleuchten", "die Taschenlampe anschalten"]),
"flashlight_off": ("a", ["turn off the flashlight","switch off the torch","stop the light on my phone","put the flashlight off"], ["die Taschenlampe ausschalten", "die Lampe ausmachen", "das Licht am Handy stoppen", "die Taschenlampe abschalten"]),
"battery": ("q", ["how much battery is left","what my battery level is","how charged my phone is","if my battery is low"], ["wie viel Akku noch übrig ist","wie hoch mein Akkustand ist","wie voll mein Handy geladen ist","ob mein Akku schwach ist"]),
"call": ("a", ["call Anna","phone my mother","ring Max","dial Tom's number"], ["Anna anrufen", "meine Mutter anrufen", "Max anrufen", "Toms Nummer wählen"]),
"navigation": ("a", ["navigate to the station","guide me to the nearest pharmacy","start directions to Berlin","take me home"], ["zum Bahnhof navigieren", "mich zur nächsten Apotheke führen", "die Route nach Berlin starten", "mich nach Hause bringen"]),
"song_recognize": ("q", ["what song this is","which track is playing","who sings this","what this tune is called"], ["welcher Song das ist","welcher Titel gerade läuft","wer das singt","wie diese Melodie heißt"]),
"lyrics": ("a", ["show me the lyrics","display the song text","pull up the lyrics of this song","get the words of this track"], ["mir den Liedtext zeigen", "den Songtext anzeigen", "den Liedtext dieses Songs aufrufen", "die Worte dieses Titels holen"]),
"translate": ("a", ["translate hello into Spanish","say thank you in French","tell me the German word for house","translate this into English"], ["Hallo ins Spanische übersetzen", "Danke auf Französisch sagen", "mir das englische Wort für Haus nennen", "das ins Englische übersetzen"]),
"music_play": ("a", ["play the music","resume the song","continue playback","start some music"], ["die Musik abspielen", "das Lied fortsetzen", "die Wiedergabe fortsetzen", "etwas Musik starten"]),
"music_pause": ("a", ["pause the music","stop the song","hold the playback","pause the player"], ["die Musik pausieren", "das Lied stoppen", "die Wiedergabe anhalten", "den Player pausieren"]),
"music_next": ("a", ["skip to the next song","play the next track","move on to the next song","skip this one"], ["zum nächsten Lied springen", "den nächsten Titel spielen", "zum nächsten Song weitergehen", "dieses Lied überspringen"]),
"music_previous": ("a", ["go back to the previous song","play the track before","return to the last song","skip back one track"], ["zum vorherigen Lied zurückgehen", "den Titel davor spielen", "zum letzten Lied zurückkehren", "einen Titel zurückspringen"]),
"open_app": ("a", ["open the camera","start Spotify","launch the calculator app","open my gallery"], ["die Kamera öffnen", "Spotify starten", "die Taschenrechner App starten", "meine Galerie öffnen"]),
"search_web": ("a", ["search the web for hiking trails","google pizza recipes","look up train times online","find reviews of the new phone online"], ["im Web nach Wanderwegen suchen", "Pizzarezepte googeln", "Zugzeiten online nachschlagen", "Bewertungen zum neuen Handy online finden"]),
"calculator": ("a", ["calculate 45 plus 17","divide 100 by 4","work out 15 percent of 80","tell me what 12 times 7 is"], ["45 plus 17 berechnen", "100 durch 4 teilen", "15 Prozent von 80 ausrechnen", "mir sagen was 12 mal 7 ist"]),
"system_settings": ("a", ["turn off wifi","enable bluetooth","open the sound settings","switch on airplane mode"], ["das WLAN ausschalten", "Bluetooth aktivieren", "die Toneinstellungen öffnen", "den Flugmodus einschalten"]),
"tasks_list": ("q", ["what is on my to do list","which tasks are open","what I still have to do","what tasks are due today"], ["was auf meiner To Do Liste steht","welche Aufgaben offen sind","was ich noch tun muss","welche Aufgaben heute fällig sind"]),
"tasks_create": ("a", ["add buy milk to my tasks","create a task to call the bank","put clean the garage on my list","add a new to do: send the invoice"], ["Milch kaufen zu meinen Aufgaben hinzufügen", "eine Aufgabe erstellen die Bank anzurufen", "Garage aufräumen auf meine Liste setzen", "ein neues To Do hinzufügen: Rechnung schicken"]),
"anime_airing": ("q", ["which anime air today","what anime episodes come out tomorrow","if any of my shows air tonight","what new anime releases this weekend"], ["welche Anime heute laufen","welche Anime Folgen morgen erscheinen","ob heute Abend eine meiner Serien läuft","welche neuen Anime am Wochenende erscheinen"]),
"anime_next": ("q", ["which anime I should watch next","what my next anime episode is","which show is next on my list","what is next in my watchlist"], ["welchen Anime ich als Nächstes schauen sollte","was meine nächste Anime Folge ist","welche Serie als Nächstes auf meiner Liste ist","was als Nächstes auf meiner Watchlist steht"]),
"anime_behind": ("q", ["which anime I am behind on","how many episodes I have not watched","which shows I need to catch up on","where I fell behind in anime"], ["bei welchem Anime ich im Rückstand bin","wie viele Folgen ich nicht gesehen habe","welche Serien ich nachholen muss","wo ich im Anime zurückgefallen bin"]),
"anime_title": ("q", ["how far I am in Demo Show","what my progress in Sample Anime is","if I finished Beispielanime","what the status of Demo Show is"], ["wie weit ich bei Demo Show bin","wie mein Fortschritt bei Sample Anime ist","ob ich Beispielanime beendet habe","wie der Status von Demo Show ist"]),
"joke": ("a", ["tell me a joke","say something funny","make me laugh","crack a joke"], ["mir einen Witz erzählen", "etwas Lustiges sagen", "mich zum Lachen bringen", "einen Witz reißen"]),
"memory_remember": ("a", ["remember that I like tea","note that I am allergic to nuts","keep in mind that Max lives in Hamburg","write down that my cat is called Mia"], ["dir merken dass ich Tee mag", "notieren dass ich gegen Nüsse allergisch bin", "dir merken dass Max in Hamburg wohnt", "aufschreiben dass meine Katze Mia heißt"]),
"memory_recall": ("q", ["what you remember about me","what facts you saved about me","what I told you to remember","what is in your notes about me"], ["woran du dich bei mir erinnerst","welche Fakten du über mich gespeichert hast","was ich dir zu merken gesagt habe","was in deinen Notizen über mich steht"]),
"smalltalk": ("a", ["say hello","greet me","say good morning","thank you"], ["Hallo sagen", "mich begrüßen", "guten Morgen sagen", "danke sagen"]),
"none": ("q", ["who invented the telephone","how photosynthesis works","what the capital of Spain is","why the sky is blue"], ["wer das Telefon erfunden hat","wie Photosynthese funktioniert","was die Hauptstadt von Spanien ist","warum der Himmel blau ist"]),
}
FRAMES = {
 ("q", "en"): ["I'd like to know {c}","Could you tell me {c}","Do you happen to know {c}","I was wondering {c}","Can you find out {c}","Tell me {c}","I need to know {c}","Would you mind telling me {c}","Any idea {c}","Quick question: {c}","Please let me know {c}","I'm curious {c}"],
 ("a", "en"): ["Could you {c}","Would you please {c}","I'd like you to {c}","Please {c}","Can you {c}","I want you to {c}","Do me a favor and {c}","It would be great if you could {c}","Go ahead and {c}","How about you {c}","Would you mind to {c}","I need you to {c}"],
 ("q", "de"): ["Ich möchte wissen, {c}","Könntest du mir sagen, {c}","Weißt du zufällig, {c}","Ich frage mich, {c}","Kannst du herausfinden, {c}","Sag mir bitte, {c}","Ich muss wissen, {c}","Würdest du mir sagen, {c}","Hast du eine Ahnung, {c}","Kurze Frage: {c}","Lass mich bitte wissen, {c}","Mich interessiert, {c}"],
 ("a", "de"): ["Könntest du bitte {c}","Würdest du bitte {c}","Kannst du bitte {c}","Du könntest {c}","Es wäre nett, wenn du {c} könntest","Du solltest {c}","Bitte {c}","Kannst du {c}","Könntest du {c}","Du kannst {c}","Du musst jetzt {c}","Wenn du magst, kannst du {c}"],
}


def generate(seed_tag=1, per=24):
    rows = []
    for label, (kind, en, de) in CORES.items():
        for lang, cores in (("en", en), ("de", de)):
            frames = FRAMES[(kind, lang)]
            combos = [(c, f) for c in cores for f in frames]
            rnd = random.Random(zlib.crc32(f"{label}|{lang}|{seed_tag}".encode()))
            rnd.shuffle(combos)
            for c, f in combos[:per]:
                s = f.format(c=c)
                rows.append((label, s[0].upper() + s[1:], lang))
    return rows
