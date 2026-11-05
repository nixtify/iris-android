# Round 7: contrast clusters the held-out sets showed as weak (light on/off, play/pause, timer cancel/query,
# task list vs homework vs exams, day overview vs date, task create vs call, joke/smalltalk, battery idioms, calendar read vs write).
GOOD = {
"flashlight_on": {
 "en": ["I need a light, it's dark in here","can't see a thing, light please","shine some light for me","light up the room with the phone","it's pitch black, give me some light","turn the lamp on","I'm in the cellar and need light","switch your torch on please","could you light things up with my phone","bit dark here, put the light on"],
 "de": ["ich brauche Licht, es ist dunkel hier","ich sehe nichts, mach Licht","leuchte mir mal","erhelle den Raum mit dem Handy","stockfinster hier, gib mir Licht","schalt die Lampe ein","ich bin im Keller und brauche Licht","mach bitte die Leuchte an","kannst du mit dem Handy leuchten","bisschen dunkel, Licht an"]},
"flashlight_off": {
 "en": ["that's enough light, switch it off","I don't need the torch any more","kill the light","the lamp can go off now","turn the flashlight off, I can see again","light off please","stop shining","put the light out","you can darken it again","the torch is still on, turn it off"],
 "de": ["genug Licht, mach es aus","ich brauche die Taschenlampe nicht mehr","Licht aus","die Lampe kann wieder aus","schalte die Leuchte aus, ich sehe wieder","mach das Licht bitte aus","hör auf zu leuchten","lösch das Licht","du kannst es wieder dunkel machen","die Lampe brennt noch, schalt sie ab"]},
"music_play": {
 "en": ["pick up the music where it stopped","carry on playing","resume the music","start playing again","let the music run again","continue the song","unpause it","go on with the track","play it again from where we were","get the music going again"],
 "de": ["spiel die Musik da weiter wo sie aufgehört hat","spiel weiter","setz die Musik fort","fang wieder an zu spielen","lass die Musik wieder laufen","mach mit dem Lied weiter","Pause beenden","mach mit dem Titel weiter","spiel es von vorhin weiter","bring die Musik wieder in Gang"]},
"music_pause": {
 "en": ["hold the music for a second","pause what's playing","freeze the song","stop the music for now","mute the tune for a moment","can you halt the song","silence the music please","stop playing","put the song on hold","that's enough music, pause"],
 "de": ["halt die Musik kurz an","pausiere das was läuft","friere das Lied ein","stopp die Musik erstmal","mach die Musik kurz stumm","kannst du das Lied anhalten","Musik bitte ruhig stellen","hör auf zu spielen","stell das Lied auf Pause","genug Musik, Pause"]},
"timer_cancel": {
 "en": ["get rid of the timer","scrap the countdown","I don't want the timer any more","shut off the timer","drop the timer","abort the countdown","the timer can be deleted","remove the running timer","turn the timer off","forget the timer"],
 "de": ["wirf den Timer weg","verwirf den Countdown","ich will den Timer nicht mehr","schalte den Timer ab","lass den Timer fallen","brich den Countdown ab","der Timer kann gelöscht werden","entferne den laufenden Timer","mach den Timer aus","vergiss den Timer"]},
"timer_query": {
 "en": ["how much time does the timer have left","is the timer nearly done","what's left on the countdown","how long until it goes off","how many minutes remain on the timer","check the timer for me","when does the timer finish","tell me the time remaining","is the countdown still running, how long","how far along is the timer"],
 "de": ["wie viel Zeit hat der Timer noch","ist der Timer fast fertig","was bleibt auf dem Countdown","wie lange bis er klingelt","wie viele Minuten sind auf dem Timer übrig","schau mal nach dem Timer","wann ist der Timer fertig","sag mir die Restzeit","läuft der Countdown noch, wie lange","wie weit ist der Timer"]},
"tasks_list": {
 "en": ["what's still on my list","read my to-do list","which chores are open","what do I still need to get done","show me my errands","what's on the agenda to do","any open to-dos","list my pending tasks","what jobs are waiting","what do I have to do today besides school"],
 "de": ["was steht noch auf meiner Liste","lies meine To-do-Liste vor","welche Aufgaben sind offen","was muss ich noch erledigen","zeig mir meine Besorgungen","was steht noch an zu tun","gibt es offene To-dos","liste meine ausstehenden Aufgaben auf","welche Arbeiten warten noch","was habe ich heute zu tun abgesehen von der Schule"]},
"tasks_create": {
 "en": ["remind me to call the plumber","note that I have to buy bread","don't let me forget the parcel","put picking up the laundry on my list","I must remember to water the plants","add renew passport to my tasks","make a task out of emailing the landlord","remind me to take the bins out tonight","save a to-do: pay the invoice","I have to cancel the newspaper, write it down"],
 "de": ["erinner mich daran den Klempner anzurufen","notier dass ich Brot kaufen muss","lass mich das Paket nicht vergessen","setz Wäsche abholen auf meine Liste","ich muss daran denken die Pflanzen zu gießen","füg Pass erneuern zu meinen Aufgaben hinzu","mach eine Aufgabe daraus den Vermieter anzumailen","erinnere mich daran heute Abend den Müll rauszubringen","speicher ein To-do: Rechnung bezahlen","ich muss die Zeitung abbestellen, schreib es auf"]},
"call": {
 "en": ["patch me through to Tom","get Anna on the phone","dial the doctor","connect me with my brother","ring up the bakery","call dad now","phone Mia","I want to speak to Jonas, call him","put a call through to the office","give mum a ring"],
 "de": ["stell mich zu Tom durch","hol Anna ans Telefon","wähl den Arzt","verbinde mich mit meinem Bruder","ruf bei der Bäckerei an","ruf Papa jetzt an","telefoniere mit Mia","ich will mit Jonas sprechen, ruf ihn an","stell einen Anruf ins Büro durch","gib Mama einen Anruf"]},
"school_homework": {
 "en": ["what homework do we have","is there homework in maths","which assignments are due","what do I need to prepare for school","homework for tomorrow","any exercises set for Friday","what did the teacher give us to do at home","show the assigned homework","which tasks does school want from me","is anything due for German class"],
 "de": ["welche Hausaufgaben haben wir","gibt es Hausaufgaben in Mathe","welche Aufgaben sind fällig","was muss ich für die Schule vorbereiten","Hausaufgaben für morgen","sind Übungen für Freitag aufgegeben","was hat der Lehrer uns zu Hause aufgegeben","zeig die aufgegebenen Hausaufgaben","welche Aufgaben will die Schule von mir","ist etwas fällig für Deutsch"]},
"school_exams": {
 "en": ["when is the next test at school","which exams are coming up","when do I write the maths test","any tests this week","what is the date of the next school exam","are there exams soon","when is the next class test","which subjects have a test","list my upcoming exams","do we have a test on Monday"],
 "de": ["wann ist die nächste Arbeit in der Schule","welche Prüfungen stehen an","wann schreibe ich die Mathearbeit","gibt es diese Woche Tests","wann ist die nächste Schulprüfung","stehen bald Klausuren an","wann ist der nächste Test","in welchen Fächern ist eine Arbeit","liste meine kommenden Klausuren","schreiben wir am Montag einen Test"]},
"calendar_query": {
 "en": ["is Wednesday afternoon blocked","am I free on Tuesday evening","what's in my calendar tomorrow","do I have appointments next week","is anything planned for Saturday","am I busy at noon","check my calendar for Friday","what's booked on the weekend","any meetings today","read my appointments for Monday"],
 "de": ["ist der Mittwochnachmittag belegt","bin ich Dienstagabend frei","was steht morgen in meinem Kalender","habe ich nächste Woche Termine","ist am Samstag etwas geplant","bin ich mittags beschäftigt","schau in meinen Kalender für Freitag","was ist am Wochenende gebucht","gibt es heute Besprechungen","lies meine Termine für Montag vor"]},
"calendar_create": {
 "en": ["block Wednesday afternoon for the dentist","put a meeting with Anna on Tuesday at four","enter lunch with Tom on Friday","schedule a haircut next Monday at ten","book Sunday morning for brunch in my calendar","create an appointment for tomorrow at nine","reserve Thursday evening for the cinema","add a call with the bank on Monday noon","make an entry for the school party","save a dentist date on the twelfth"],
 "de": ["blockiere Mittwochnachmittag für den Zahnarzt","trag ein Treffen mit Anna Dienstag um vier ein","setz Mittagessen mit Tom auf Freitag","plane einen Friseurtermin nächsten Montag um zehn","buch Sonntagvormittag für Brunch in meinen Kalender","lege einen Termin für morgen um neun an","reserviere Donnerstagabend fürs Kino","füg einen Anruf mit der Bank Montag mittags hinzu","mach einen Eintrag für die Schulparty","speicher einen Zahnarzttermin am Zwölften"]},
"day_overview": {
 "en": ["give me the rundown for today","what's my day look like","brief me on today","what's going on today","summarize my day","what's ahead of me today","walk me through my day","what do I have on today in total","today's overview please","what is my schedule and weather for today"],
 "de": ["gib mir den Überblick für heute","wie sieht mein Tag aus","fasse den heutigen Tag zusammen","was steht heute an","fass meinen Tag zusammen","was liegt heute vor mir","geh meinen Tag mit mir durch","was habe ich heute insgesamt","Tagesübersicht bitte","was ist mein Plan und das Wetter für heute"]},
"date": {
 "en": ["what's today's date","which day of the month is it","tell me the date","what date do we have","is it the fifth today","what's the date today","which day is it today","say today's date","what day are we on","what is the day and the month"],
 "de": ["welches Datum ist heute","der wievielte ist heute","sag mir das Datum","welches Datum haben wir","ist heute der Fünfte","wie ist das Datum heute","welcher Tag ist heute","nenn das heutige Datum","den wievielten haben wir","welcher Tag und welcher Monat ist es"]},
"joke": {
 "en": ["make me smile","tell me something funny","crack a joke","bring me to laugh","say something silly","got a funny one for me","lighten the mood with a joke","I want a laugh","cheer me up with a joke","throw a pun at me"],
 "de": ["bring mich zum Schmunzeln","erzähl mir was Lustiges","reiß einen Witz","bring mich zum Lachen","sag was Albernes","hast du was Lustiges für mich","lockere die Stimmung mit einem Witz","ich will lachen","muntere mich mit einem Witz auf","wirf mir ein Wortspiel hin"]},
"smalltalk": {
 "en": ["how was your day","what's up with you","hey buddy how are you","how's life","what are you up to","good to hear you, how are things","nice weather for a chat, how are you","do you like talking to me","tell me about yourself","are you having a good day"],
 "de": ["wie war dein Tag","was geht bei dir","hey Kumpel wie gehts dir","wie läuft das Leben","was machst du so","schön dich zu hören, wie ist die Lage","schönes Wetter für ein Gespräch, wie gehts","redest du gern mit mir","erzähl mir von dir","hast du einen guten Tag"]},
"battery": {
 "en": ["how much is left in the tank","am I about to run flat","is the phone going to die soon","how much juice do I have","is the charge getting low","how long will the phone last","what's the power level","do I need to plug in","is my battery nearly empty","how much power remains"],
 "de": ["wie viel ist noch im Tank","bin ich gleich leer","geht dem Handy bald der Saft aus","wie viel Saft habe ich noch","wird die Ladung knapp","wie lange hält das Handy noch","wie ist der Ladestand","muss ich ans Ladekabel","ist mein Akku fast leer","wie viel Strom ist noch übrig"]},
"none": {
 "en": ["when was the Berlin Wall built","who wrote Faust","how many people live in Japan","what is the capital of Peru","why is the sea salty","when did the Titanic sink","who painted the Mona Lisa","how far away is the moon","what year did the war end","who invented the telephone"],
 "de": ["wann wurde die Berliner Mauer gebaut","wer hat Faust geschrieben","wie viele Menschen leben in Japan","was ist die Hauptstadt von Peru","warum ist das Meer salzig","wann ist die Titanic gesunken","wer hat die Mona Lisa gemalt","wie weit ist der Mond entfernt","in welchem Jahr endete der Krieg","wer hat das Telefon erfunden"]},
"system_settings": {
 "en": ["turn the wifi off","switch off the wireless network","enable bluetooth","put airplane mode on","turn the mobile data off","dim the screen","switch on do not disturb","raise the volume","disable the hotspot","turn on the location"],
 "de": ["mach das Funknetz aus","schalte das WLAN ab","aktiviere Bluetooth","Flugmodus an","die mobilen Daten ausschalten","dimme den Bildschirm","Nicht stören einschalten","mach lauter","deaktiviere den Hotspot","schalte den Standort ein"]},
}
