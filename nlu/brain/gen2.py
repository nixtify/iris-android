"""Extra first-turn data for the classes that were thin: anime writes / changes / refresh, small-talk sub-labels, calendar "how does my day look",
"I want <app>", reminders, jokes, light. Invented or public show names only. Phrases are written freshly (not copied from held-out sets)."""
import itertools
import gen

SHOWS = ["One Piece", "Frieren", "Bleach", "Naruto", "Dandadan", "Solo Leveling", "Spy Family", "Jujutsu Kaisen", "Attack on Titan", "Sternenjäger", "Mondlicht Akademie", "Haikyuu",
         "Chainsaw Man", "Blue Lock", "Death Note", "Demon Slayer", "Vinland Saga", "Fire Force", "Mob Psycho", "Kaguya", "Oshi no Ko", "Tokyo Ghoul"]
APPS = ["Netflix", "Disney Plus", "Signal", "Spotify", "YouTube", "WhatsApp", "Prime Video", "Telegram", "Instagram", "die Kamera", "Maps", "den Browser", "Twitch", "Discord", "Reddit"]
CHORES = ["den Elektriker anrufen", "Brot kaufen", "die Miete überweisen", "Oma anrufen", "den Arzttermin ausmachen", "das Paket abholen", "Wäsche waschen"]
CHORES_EN = ["call the electrician", "buy bread", "pay the rent", "call grandma", "book the dentist", "pick up the parcel", "water the plants"]


def rows(rnd):
    out = []
    A = out.append

    def many(act, de, en, w=1.0, n=1, **h):
        for p in de + en:
            for _ in range(n):
                A(gen.ex(p, {} if rnd.random() < .85 else gen.make_ctx(rnd, None, True), act, w, "extra", **h))

    # ---- anime status ---------------------------------------------------------------------------------------------------------------------------------------------
    STAT = {"PAUSED": (["{t} pausieren", "setze {t} auf pausiert", "{t} auf Pause setzen", "ich pausiere {t}", "stell {t} auf pausiert", "{t} erstmal pausieren"], ["pause {t}", "put {t} on hold", "set {t} to paused", "hold {t} for now", "mark {t} as on hold"]),
            "COMPLETED": (["{t} auf abgeschlossen setzen", "setze {t} auf fertig", "ich bin mit {t} durch", "{t} ist abgeschlossen", "markiere {t} als gesehen"], ["mark {t} as completed", "set {t} to completed", "I finished {t}", "{t} is done", "I am done with {t}"]),
            "DROPPED": (["{t} abbrechen", "setze {t} auf abgebrochen", "ich schaue {t} nicht mehr", "{t} fliegt von der Liste", "ich breche {t} ab"], ["drop {t}", "mark {t} as dropped", "I stopped watching {t}", "set {t} to dropped", "I am dropping {t}"]),
            "PLANNING": (["{t} auf später schieben", "setze {t} auf geplant", "ich will {t} später schauen", "{t} kommt auf die Merkliste", "{t} vormerken"], ["plan to watch {t}", "set {t} to planning", "I want to watch {t} later", "put {t} on my plan to watch list", "add {t} to plan to watch"]),
            "CURRENT": (["ich schaue jetzt {t}", "setze {t} auf am Schauen", "{t} läuft wieder bei mir", "ich fange {t} an"], ["I am watching {t} now", "set {t} to watching", "start {t} on my list", "I started {t}"])}
    for st, (de, en) in STAT.items():
        for p in de + en:
            for t in rnd.sample(SHOWS, 6): A(gen.ex(p.format(t=t), {}, "anime_status", 1.0, "extra", status=st))
    # ---- anime progress ---------------------------------------------------------------------------------------------------------------------------------------
    for t in SHOWS:
        n = rnd.randint(2, 40)
        for p in ["ich habe Folge {n} von {t} gesehen", "{t} Folge {n} geschaut", "trag bei {t} Folge {n} ein", "setze {t} auf Folge {n}", "bei {t} bin ich bei Folge {n}", "{t} ist jetzt bei Episode {n}"]:
            A(gen.ex(p.format(t=t, n=n), {}, "anime_progress", 1.0, "extra", ep="explicit"))
        for p in ["I watched episode {n} of {t}", "set {t} to episode {n}", "I am on episode {n} of {t}", "update {t} to episode {n}", "log episode {n} of {t}"]:
            A(gen.ex(p.format(t=t, n=n), {}, "anime_progress", 1.0, "extra", ep="explicit"))
        for p in ["eine Folge weiter bei {t}", "ich habe die nächste Folge von {t} gesehen", "{t} eine Episode weiter", "hak die nächste Folge von {t} ab", "ich habe gerade noch eine Folge {t} geschaut"]:
            A(gen.ex(p.format(t=t), {}, "anime_progress", 1.0, "extra", ep="one_more"))
        for p in ["mark the next episode of {t} as watched", "one more episode of {t}", "I just watched another episode of {t}", "advance {t} by one episode", "add one episode to {t}"]:
            A(gen.ex(p.format(t=t), {}, "anime_progress", 1.0, "extra", ep="one_more"))
    # ---- refresh / changes -------------------------------------------------------------------------------------------------------------------------------------
    many("anime_refresh", ["aktualisiere den Anime Tracker", "Kiyori soll aktualisieren", "synchronisiere meine Anime Liste", "lade die Anime Liste neu", "bitte Kiyori zu synchronisieren", "Anime Daten neu laden", "hol die neuen Sendezeiten", "aktualisier die Anime Daten"],
         ["ask Kiyori to sync", "refresh the anime tracker", "sync my anime list", "update my anime data", "tell Kiyori to refresh", "reload the anime list", "pull the newest airing times"], 2.0, 3)
    many("anime_changes", ["wurde eine Folge verschoben", "gab es Änderungen an den Sendezeiten", "welche Folgen wurden verschoben", "ist bei den Anime etwas ausgefallen oder verschoben", "kommt eine Folge später als geplant", "hat sich bei den Anime Terminen was geändert", "wurden Sendetermine geändert"],
         ["did any episode get delayed", "which release times moved", "were any episodes postponed", "has any airing time changed", "is any episode coming later than planned", "anything moved in my anime schedule", "were any anime broadcasts rescheduled"], 2.0, 3)
    many("anime_airing", ["zeig mir alle Anime die morgen im Kalender stehen", "welche Anime laufen heute, alle, nicht nur meine", "was kommt gestern an Anime raus gewesen", "Anime Kalender für Samstag", "kommt heute noch ein Anime raus", "läuft heute Abend noch was", "welche Folgen kommen übermorgen"],
         ["show me every anime on the calendar tomorrow", "which anime air today, all of them", "anime calendar for Saturday", "does any anime still air today", "what aired yesterday", "which episodes come out the day after tomorrow", "is anything airing tonight"], 1.0, 2)
    # ---- small talk sub-labels -----------------------------------------------------------------------------------------------------------------------------
    ST = {"smalltalk_greeting": (["hallo", "hi Iris", "hey du", "guten Morgen", "guten Abend", "moin", "servus", "hallo zusammen", "huhu", "na du"], ["hello", "hi there", "hey Iris", "good morning", "good evening", "hey", "yo", "hi"]),
          "smalltalk_howareyou": (["wie geht es dir", "wie geht's", "wie läuft es bei dir", "alles klar bei dir", "was machst du so", "wie geht es dir denn heute", "na wie geht's dir", "was treibst du"], ["how are you", "how is it going", "how are you doing today", "what are you up to", "how are things with you", "you good", "what's up with you"]),
          "smalltalk_thanks": (["danke", "dankeschön", "vielen Dank", "danke dir", "super danke", "danke schön für die Hilfe"], ["thanks", "thank you", "thanks a lot", "thank you so much", "cheers", "appreciate it"]),
          "smalltalk_farewell": (["tschüss", "bis später", "bis dann", "ciao", "gute Nacht", "bis morgen", "mach's gut", "wir sehen uns", "auf Wiedersehen"], ["bye", "goodbye", "see you later", "good night", "talk to you later", "see you", "catch you later", "take care"]),
          "smalltalk_identity": (["wer bist du", "wie heißt du", "was bist du eigentlich", "bist du ein Roboter", "bist du eine KI", "stell dich mal vor", "bist du ein Bot"], ["who are you", "what is your name", "what are you", "are you a bot", "are you a robot", "are you an AI", "introduce yourself", "what should I call you"]),
          "smalltalk_help": (["was kannst du", "womit kann ich dich beauftragen", "was kannst du alles für mich tun", "welche Funktionen hast du", "wie kannst du mir helfen", "was sind deine Fähigkeiten", "hilf mir mal"], ["what can you do", "what features do you have", "how can you help me", "what are your skills", "what can I ask you", "what are you able to do", "help me out"]),
          "smalltalk_compliment": (["du bist toll", "du machst das richtig gut", "gut gemacht", "du bist die Beste", "klasse Arbeit", "du bist echt hilfreich", "das hast du super gemacht"], ["you are great", "good job", "you are doing really well", "nice work", "you are so helpful", "well done", "you are awesome"]),
          "smalltalk_love": (["ich liebe dich", "ich mag dich sehr", "ich hab dich lieb", "du bist mein Lieblingsassistent", "ich find dich süß"], ["I love you", "I really like you", "you are my favourite assistant", "I adore you", "I have a crush on you"]),
          "smalltalk_insult": (["du bist dumm", "du bist echt zu nichts zu gebrauchen", "du nervst", "halt den Mund", "du bist nutzlos", "du Idiot", "du bist schlecht", "so ein Mist mit dir"], ["you are stupid", "you are useless", "shut your mouth", "shut up", "you are annoying", "you idiot", "you are terrible", "you suck"]),
          "smalltalk_feeling_bad": (["mir geht es schlecht", "mir ist heute alles zu viel", "ich bin traurig", "ich fühle mich nicht gut", "ich hatte einen schlechten Tag", "mir geht's heute mies", "ich bin so müde und fertig"], ["I feel bad", "everything is too much today", "I am sad", "I am not feeling well", "I had a terrible day", "I feel awful", "I am so tired and done"]),
          "smalltalk_feeling_good": (["mir geht es super", "ich bin heute super drauf", "ich bin glücklich", "ich habe richtig gute Laune", "heute läuft alles", "mir geht's prima"], ["I feel great", "I am in a great mood", "I am happy", "today is going really well", "I feel fantastic", "I am doing great"])}
    for act, (de, en) in ST.items(): many(act, de, en, 1.5, 3)
    # ---- calendar day questions, apps, reminders, jokes, light ----------------------------------------------------------------------------------------
    many("calendar_query", ["wie sieht mein Tag morgen aus", "habe ich am Dienstag Nachmittag was vor", "ist der Freitagvormittag belegt", "bin ich am Donnerstag Nachmittag frei", "wie sieht es nächste Woche bei mir aus", "habe ich morgen Zeit", "ist am Montag was los bei mir"],
         ["how does my tomorrow look", "is Thursday afternoon blocked", "am I free on Tuesday afternoon", "do I have anything on Friday morning", "how does next week look for me", "do I have time tomorrow", "is Monday busy for me"], 1.5, 3)
    for a in APPS:
        for p in ["ich will {a}", "ich möchte {a} benutzen", "ich will {a} schauen", "{a} bitte", "mach mir {a} an"]: A(gen.ex(p.format(a=a), {}, "open_app", 1.0, "extra"))
        for p in ["I want {a}", "I want to use {a}", "I want to watch {a}", "give me {a}", "get me into {a}"]: A(gen.ex(p.format(a=a), {}, "open_app", 1.0, "extra"))
    for c, e in zip(CHORES, CHORES_EN):
        A(gen.ex(f"erinner mich daran {c}", {}, "tasks_create", 1.5, "extra")); A(gen.ex(f"erinnere mich {c}", {}, "tasks_create", 1.5, "extra"))
        A(gen.ex(f"remind me to {e}", {}, "tasks_create", 1.5, "extra")); A(gen.ex(f"remind me to {e} tomorrow", {}, "tasks_create", 1.5, "extra"))
    many("joke", ["hau mal einen Spruch raus", "reiß noch einen Spruch", "noch einen Witz bitte", "bring mich zum Lachen", "hast du noch einen"], ["got another one", "tell me another joke", "make me laugh", "one more joke", "crack a joke"], 1.5, 3)
    many("flashlight_on", ["ich brauche Licht, ich sehe nichts", "es ist stockdunkel hier", "mach mal Licht, ich sehe nichts", "leuchte mir bitte"], ["I can't see anything, light please", "it is pitch dark in here", "light please, I can't see", "shine a light for me"], 1.5, 3)
    many("flashlight_off", ["das reicht mit dem Licht", "genug Licht jetzt", "ich brauche kein Licht mehr"], ["that's enough light", "enough light now", "I don't need the light anymore"], 1.5, 3)

    # ---- with a conversation: weather questions on the weather on screen, switching back, picking a number, a corrected name ------------------------------------
    def ctxrows(prev_intents, de, en, act, n=6, expect="", ch=None, **h):
        for p in de + en:
            for _ in range(n):
                prev = gen.prev_for(rnd, prev_intents)
                A(gen.ex(p, gen.make_ctx(rnd, prev, rnd.random() < .5, 0, expect=expect, choice_titles=ch() if ch else None), act, 1.5, "extra", **h))
    W = ["weather"]
    ctxrows(W, ["soll ich einen Regenschirm mitnehmen", "brauche ich einen Schirm", "wird es nass", "regnet es dann"], ["do I need an umbrella", "will it rain then", "should I take an umbrella"], "op_list", nav="none", attr="rain")
    ctxrows(W, ["muss ich mich warm anziehen", "brauche ich eine Jacke", "was soll ich anziehen", "ist es kalt genug für einen Mantel"], ["should I wear a jacket", "what should I wear", "do I need a coat", "is it cold"], "op_list", nav="none", attr="clothes")
    ctxrows(W, ["wie warm wird es", "wie viel Grad sind es", "wie heiß wird es dann"], ["how many degrees will it be", "how warm is it going to be", "what is the temperature"], "op_list", nav="none", attr="temp")
    ctxrows(W, ["scheint die Sonne dann", "ist es bewölkt", "wie ist das Wetter dort genau"], ["will it be sunny", "is it cloudy", "what is the sky like"], "op_list", nav="none", attr="condition")
    ctxrows(["flashlight_on"], ["jetzt wieder dunkel", "mach es wieder aus", "das reicht, aus", "und wieder aus", "genug Licht"], ["and off again", "turn it back off", "that's enough", "off again please"], "flashlight_off")
    ctxrows(["flashlight_off"], ["ach doch, wieder Licht", "und wieder an", "mach es wieder an", "doch noch einmal Licht"], ["on again", "turn it back on", "actually light again", "and on again"], "flashlight_on")
    ctxrows(["music_play"], ["und wieder pausieren", "mach es wieder aus", "stopp doch wieder"], ["and pause again", "stop it again", "pause it again"], "music_pause")
    ctxrows(["music_pause"], ["und wieder weiter", "spiel wieder weiter", "mach wieder an"], ["resume it", "and play again", "continue again"], "music_play")
    names = lambda: ["Anna Beispiel"] * 3
    ctxrows(["call"], ["nimm die Handynummer", "die Mobilnummer bitte", "die Arbeitsnummer", "die private Nummer", "die erste", "die zweite"], ["take the mobile number", "the work number please", "the home number", "the first one", "the second one"], "op_pick", expect="choice", ch=names)
    ctxrows(["call"], ["nein, doch Papa", "nicht Anna sondern Tom", "ich meinte Mama"], ["no, I meant Dad", "not Anna but Tom", "actually call Mom"], "op_revise", n=4, src_person="utt")
    ctxrows(["school_timetable", "school_homework", "school_exams"], ["was habe ich davor", "und davor"], ["what do I have before that", "and before that"], "op_list", n=4, nav="before", attr="none")
    ctxrows(["school_timetable"], ["welche ist die dritte", "was ist die dritte Stunde"], ["what is the third one", "which is the third lesson"], "op_list", n=4, nav="nth", attr="subject")
    ctxrows(["school_timetable", "school_next_lesson"], ["wer hat mich in der Stunde", "wer unterrichtet mich da"], ["who teaches me then", "who has me in that lesson"], "op_list", n=4, nav="none", attr="teacher")
    ctxrows(["school_timetable", "school_homework"], ["und wo ist Physik", "und in welchem Raum ist Mathe"], ["and where is physics", "and which room is maths in"], "op_list", n=4, nav="subject", attr="room")
    ctxrows(["school_homework"], ["bis wann muss ich die Mathe Aufgabe abgeben", "wann ist die Abgabe"], ["when is the maths homework due", "when do I hand that in"], "op_list", n=4, nav="subject", attr="due")
    ctxrows(["calendar_query"], ["um wie viel Uhr ist der erste Termin", "wann ist der erste"], ["what time is the first appointment", "when is the first one"], "op_list", n=4, nav="first", attr="time")

    # ---- round 3: probes that failed ---------------------------------------------------------------------------------------------------------------------
    for t in SHOWS:
        for p in ["wann kommt die nächste Folge von {t}", "wann erscheint die nächste Episode von {t}", "wann läuft {t} wieder", "wann kommt {t} raus", "wann geht {t} weiter"]: A(gen.ex(p.format(t=t), {}, "anime_title", 1.5, "extra", fut="next"))
        for p in ["when does the next episode of {t} air", "when is {t} coming out", "when does {t} continue", "when is the next {t} episode"]: A(gen.ex(p.format(t=t), {}, "anime_title", 1.5, "extra", fut="next"))
    for sdict, de in ((gen.SUBJ_DE, True), (gen.SUBJ_EN, False)):
        for sj in sdict:
            for p in (["wann habe ich {s}", "an welchen Tagen habe ich {s}", "habe ich morgen {s}", "wann ist die nächste {s} Stunde", "wann habe ich das nächste Mal {s}"] if de else ["when do I have {s}", "which days do I have {s}", "do I have {s} tomorrow", "when is my next {s} lesson", "when is {s} next"]):
                A(gen.ex(p.format(s=sj), {}, "school_timetable", 1.5, "extra", tt="subject_days", src_subject="utt"))
    for g in ["schlig off", "schlick off", "flesh light off", "flash lied off", "flashlight of", "fleshlight off", "flash light of", "flash lights off", "schlig of", "flesh late off", "taschenlampe aus", "Taschenlampe ahs", "das licht aus bitte", "flasch light off"]:
        for _ in range(3): A(gen.ex(g, {}, "flashlight_off", 1.5, "extra"))
    for g in ["flash light on", "flesh light on", "flash lied on", "schlig on", "flashlight an", "fleshlight on", "taschenlampe an bitte", "taschenlamp an"]:
        for _ in range(3): A(gen.ex(g, {}, "flashlight_on", 1.5, "extra"))

    # ---- round 4: items of a shown list addressed by name, repeats, "then on <day>" ---------------------------------------------------------------------------
    def named(prev_intents, de, en, act, n=5, **h):
        for p in de + en:
            for _ in range(n):
                prev = gen.prev_for(rnd, prev_intents); c = gen.make_ctx(rnd, prev, rnd.random() < .5, 0)
                if not c.get("titles"): continue
                x = rnd.choice(c["titles"]); c["focus"] = -1
                A(gen.ex(p.format(x=x), c, act, 1.5, "extra", **h))
    named(["anime_airing", "anime_next", "anime_behind"], ["was ist mit {x}", "und {x}", "wie sieht es bei {x} aus", "was ist mit {x} los"], ["what about {x}", "and {x}", "how about {x}", "what is up with {x}"], "op_list", nav="subject")
    named(["calendar_query"], ["wann fängt {x} an", "um wie viel Uhr ist {x}", "wann ist {x}", "wann geht {x} los"], ["when does {x} start", "what time is {x}", "when is {x}", "what time does {x} begin"], "op_list", nav="subject", attr="time")
    named(["school_homework", "school_exams"], ["was sagt der Lehrer zu {x}", "und {x}", "was ist bei {x} aufgegeben", "was muss ich bei {x} machen"], ["what about {x}", "and {x}", "what do I have to do for {x}", "and the {x} one"], "op_list", nav="subject")
    for p in ["mach nochmal einen", "noch einen", "einen weiteren bitte", "mach das noch mal", "stell noch einen", "und noch einen"] + ["one more", "another one", "set another one", "do that once more", "make one more", "and another"]:
        for _ in range(8):
            prev = gen.prev_for(rnd, ["timer_set", "alarm_set", "joke", "calendar_create", "tasks_create", "call", "weather"])
            A(gen.ex(p, gen.make_ctx(rnd, prev, rnd.random() < .5, 0), "op_repeat", 1.5, "extra"))
    DAYS_DE = ["am Montag", "am Dienstag", "am Mittwoch", "am Freitag", "morgen", "übermorgen", "nächste Woche"]; DAYS_EN = ["on Monday", "on Tuesday", "on Friday", "tomorrow", "next week"]
    for p, ds in [("was habe ich dann {d}", DAYS_DE), ("und was ist dann {d} in der Schule", DAYS_DE), ("wie sieht {d} dann aus", DAYS_DE), ("what do I have then {d}", DAYS_EN), ("and what about school {d}", DAYS_EN)]:
        for d in ds:
            prev = gen.prev_for(rnd, ["school_timetable", "school_next_lesson", "school_room"]); A(gen.ex(p.format(d=d), gen.make_ctx(rnd, prev, rnd.random() < .5, 0), "school_timetable", 1.5, "extra", src_date="utt"))

    # ---- round 5: weather questions about the weather on screen must not be re-asked as a new weather request --------------------------------------------------
    for p, att in [("soll ich einen Regenschirm mitnehmen", "rain"), ("wird es heute noch regnen", "rain"), ("regnet es heute noch", "rain"), ("brauche ich einen Schirm dafür", "rain"), ("kommt noch Regen", "rain"),
                   ("should I take an umbrella", "rain"), ("will it still rain today", "rain"), ("is rain coming", "rain"), ("muss ich eine Jacke anziehen", "clothes"), ("do I need a jacket for that", "clothes"),
                   ("wie kalt ist es dann", "temp"), ("how cold will it be", "temp"), ("wie warm ist es genau", "temp")]:
        for _ in range(25):
            A(gen.ex(p, gen.make_ctx(rnd, gen.prev_for(rnd, ["weather"]), rnd.random() < .5, 0), "op_list", 1.5, "extra", nav="none", attr=att))

    # ---- round 6: the three misses of the fresh set, in other words and with other shows/days ----------------------------------------------------------------
    for d in ["Montag", "Dienstag", "Mittwoch", "Donnerstag", "Freitag"]:
        for p in ["wann habe ich am {d} frei", "wann ist am {d} Schule aus", "wann habe ich {d} Schluss", "wann bin ich am {d} fertig mit der Schule"]:
            A(gen.ex(p.format(d=d), {}, "school_timetable", 1.5, "extra", tt="day_end", src_date="utt"))
        for p in ["when am I done at school on {d}", "when is school over on {d}"]:
            A(gen.ex(p.format(d=d), {}, "school_timetable", 1.5, "extra", tt="day_end", src_date="utt"))
    for t in SHOWS:
        for p in ["läuft {t} noch", "läuft {t} gerade", "kommt {t} noch raus", "gibt es {t} noch weiter", "is {t} still airing", "is {t} still running", "is {t} still coming out"]:
            A(gen.ex(p.format(t=t), {}, "anime_title", 1.5, "extra"))
    for p in ["das war richtig stark", "das hast du stark gemacht", "stark von dir", "das war echt gut von dir", "richtig gut gemacht", "das hast du prima hingekriegt", "that was really good of you", "you did that well", "nicely done", "that was impressive", "great job Iris", "you nailed it"]:
        for _ in range(12): A(gen.ex(p, {}, "smalltalk_compliment", 1.5, "extra"))

    # ---- round 7 (from the owner's conversation log of build #75) ------------------------------------------------------------------------------------------
    CITY = ["Berlin", "Hamburg", "München", "Köln", "Leipzig", "Bremen", "Stuttgart", "Dresden", "Hannover"]
    WX = {"week": (["wie wird das Wetter die nächsten Tage", "Wetter für die ganze Woche", "gib mir eine Wochenübersicht vom Wetter", "Wettervorhersage für die nächste Woche", "wie wird die Woche wettermäßig", "zeig mir das Wetter für die nächsten sieben Tage", "ich will eine Wetter Wochenübersicht mit Regendiagramm", "Wetterwoche", "zeig mir alle Wetterdetails der nächsten Woche", "wie wird das Wetter diese Woche", "Wettervorhersage für die kommenden Tage", "zeig mir ein Regendiagramm für die Woche", "Wetter Übersicht für mehrere Tage", "wie sieht das Wetter die ganze Woche aus"],
                    ["show me the weather for the whole week", "weather for the next week", "week overview of the weather", "what is the forecast for the next few days", "weather for the coming days", "give me a rain graph for the week", "show me every weather detail for next week", "how is the weather this week", "seven day forecast", "show me the weather for the next ten days", "weather week overview with a rain chart", "what will the weather be like all week"]),
          "next_rain": (["wann regnet es das nächste Mal", "wann kommt der nächste Regen", "an welchem Tag regnet es als nächstes", "wann ist der nächste Regentag", "wann fängt es wieder an zu regnen", "zeig mir den nächsten Tag an dem es regnet", "wann gibt es wieder Regen"],
                        ["when does it rain next", "when is the next rain", "show me the next day where it rains", "going to next rain", "when is the next rainy day", "when will it rain again", "which is the next day with rain", "when is it going to rain next"]),
          "next_sun": (["wann scheint die Sonne das nächste Mal", "welcher Tag ist tatsächlich sonnig", "wann ist der nächste sonnige Tag", "an welchem Tag scheint die Sonne", "wann wird es wieder sonnig", "zeig mir den nächsten Sonnentag", "wann gibt es das nächste Mal Sonne"],
                       ["show me the next sunny day", "when is the next sunny day", "which day will actually be sunny", "when will the sun shine next", "next day with sun", "when will it be sunny again", "what is the next sunny day", "I want to know when it is next sunny"]),
          "rain_days": (["an welchen Tagen regnet es diese Woche", "welche Tage sind Regentage", "wie viele Regentage gibt es", "an welchen Tagen soll es regnen", "zeig mir alle Regentage"], ["on which days will it rain", "which days are rainy this week", "show me all rainy days", "how many rainy days are coming", "on what days does it rain"]),
          "sun_days": (["an welchen Tagen scheint die Sonne", "welche Tage sind sonnig diese Woche", "zeig mir alle Sonnentage", "an welchen Tagen wird es sonnig"], ["which days are sunny", "list the sunny days", "on which days is the sun out", "show me all sunny days this week"])}
    for mode, (de, en) in WX.items():
        for p in de + en:
            for _ in range(3): A(gen.ex(p, {}, "weather", 1.5, "extra", wx=mode, src_place="none", src_date="utt" if ("Woche" in p or "week" in p) else None))
            for c in rnd.sample(CITY, 3): A(gen.ex(p + (" in " + c), {}, "weather", 1.5, "extra", wx=mode, src_place="utt"))
            for _ in range(3): A(gen.ex(p, gen.make_ctx(rnd, gen.prev_for(rnd, ["weather", "time", "calendar_query"]), rnd.random() < .5, 0), "weather", 1.5, "extra", wx=mode))
    # a single day stays a single day
    for p in ["wie wird das Wetter morgen", "regnet es heute", "wie warm ist es gerade", "what is the weather today", "will it rain tomorrow", "how warm is it right now", "wie wird das Wetter am Freitag in Berlin", "wetter heute"]:
        for _ in range(4): A(gen.ex(p, {}, "weather", 1.5, "extra", wx="none"))
    # interjections and noise carry no request, whatever was said before
    for p in ["oh", "äh", "hm", "ah", "okay", "aha", "hmm", "ups", "oh nein", "oh ok", "na ja", "wow", "uh", "oh oh", "mhm", "ach so", "ach", "tja", "oh wow", "oh shit"]:
        for _ in range(10): A(gen.ex(p, gen.make_ctx(rnd, None, rnd.random() < .5, 0), "smalltalk", 1.5, "extra"))
    # switching back, many wordings, in both directions (the earlier turn is in the context, the opposite function is the answer)
    OFF = ["and again off", "off again", "turn it off again", "switch it off", "and off", "turn it off", "and now off", "okay off", "und wieder aus", "wieder aus", "mach es wieder aus", "und jetzt aus", "schalt es wieder aus", "jetzt wieder aus", "okay aus"]
    ON = ["and on", "and again on", "turn it back on", "on again", "and on again", "switch it on again", "light again", "turn it on again", "und wieder an", "wieder an", "mach es wieder an", "und jetzt an", "schalt es wieder an", "doch wieder an", "okay an"]
    for p in OFF:
        for _ in range(8):
            c = gen.make_ctx(rnd, gen.prev_for(rnd, ["flashlight_on"]), rnd.random() < .5, 0); c["last2"] = rnd.choice(["flashlight_off", "flashlight_on", "weather", "school_timetable"])
            A(gen.ex(p, c, "flashlight_off", 1.5, "extra"))
    for p in ON:
        for _ in range(8):
            c = gen.make_ctx(rnd, gen.prev_for(rnd, ["flashlight_off"]), rnd.random() < .5, 0); c["last2"] = rnd.choice(["flashlight_on", "flashlight_off", "weather", "school_timetable"])
            A(gen.ex(p, c, "flashlight_on", 1.5, "extra"))
    # battery: how long it lasts, first turn and after a battery answer
    BL = ["wie lange hält mein Akku noch", "wie lange hält er noch", "wie lange hält der Akku", "wie viele Stunden Akku sind noch übrig", "wie lange noch bis das Handy ausgeht", "Restlaufzeit vom Akku", "wie lange läuft das Handy noch", "und die Restzeit", "und wie lange hält er", "wie lange noch", "how long does my battery last", "how long does it hold", "how many hours of battery are left", "how long until my phone dies", "the remaining time of my battery", "and the remaining time", "and how long does it last", "how long will it last", "battery time left"]
    for p in BL:
        for _ in range(4): A(gen.ex(p, {}, "battery", 1.5, "extra", attr="length"))
        for _ in range(6): A(gen.ex(p, gen.make_ctx(rnd, gen.prev_for(rnd, ["battery"]), rnd.random() < .5, 0), "battery", 1.5, "extra", attr="length"))
    # homework for the next lesson (the subject comes from the timetable)
    for p in ["Hausaufgaben für die nächste Stunde", "welche Hausaufgaben habe ich für die nächste Stunde", "was haben wir für die nächste Stunde auf", "gibt es Hausaufgaben für meine nächste Stunde", "homework for my next lesson", "I mean my homework for the next lesson I have", "what homework do I have for the next class", "is there homework for the next period", "Hausaufgaben zur nächsten Stunde"]:
        for _ in range(4): A(gen.ex(p, {}, "school_homework", 1.5, "extra", nav="after", fut="next", src_subject="none"))
        for _ in range(4): A(gen.ex(p, gen.make_ctx(rnd, gen.prev_for(rnd, ["school_next_lesson", "school_timetable", "school_homework"]), rnd.random() < .5, 0), "school_homework", 1.5, "extra", nav="after", fut="next", src_subject="none"))
    # weather questions after a weather answer that ask for several days
    for mode, p in [("next_rain", "und wann regnet es als nächstes"), ("next_rain", "and when does it rain next"), ("next_sun", "und der nächste sonnige Tag"), ("next_sun", "and the next sunny day"), ("week", "und die ganze Woche"), ("week", "and for the whole week"), ("rain_days", "und an welchen Tagen regnet es"), ("sun_days", "and which days are sunny")]:
        for _ in range(10): A(gen.ex(p, gen.make_ctx(rnd, gen.prev_for(rnd, ["weather"]), rnd.random() < .5, 0), "weather", 1.5, "extra", wx=mode, src_place="ctx"))

    # ---- round 8 (log of build #76) -----------------------------------------------------------------------------------------------------------------------
    for p in ["all right", "alright", "okay cool", "fine", "good", "great", "cool", "nice", "sure", "alles klar", "na gut", "schön", "gut so", "passt schon", "perfekt", "super", "right", "I see"]:
        for _ in range(8): A(gen.ex(p, gen.make_ctx(rnd, None, rnd.random() < .5, 0), "smalltalk", 1.5, "extra"))
    UNDO_DE = ["mach das rückgängig", "mach das letzte rückgängig", "nimm das zurück", "das letzte wieder zurück", "rückgängig"]
    UNDO_EN = ["undo the last one", "undo the last change", "can you undo the last one", "undo that", "take that back", "revert that", "undo it"]
    for last, opp in [("flashlight_on", "flashlight_off"), ("flashlight_off", "flashlight_on"), ("music_play", "music_pause"), ("music_pause", "music_play")]:
        for p in UNDO_DE + UNDO_EN:
            for _ in range(5):
                c = gen.make_ctx(rnd, gen.prev_for(rnd, [last]), rnd.random() < .5, 0)
                A(gen.ex(p, c, opp, 1.5, "extra"))
    for p in ["füge Hausaufgaben für Montag zu meinen Aufgaben hinzu", "trag Hausaufgaben für Montag in meine Aufgaben ein", "add homework for Monday to my tasks", "put homework for Monday on my task list", "can you add homework for Monday on my tasks", "schreib Mathe Hausaufgaben auf meine Aufgabenliste"]:
        for _ in range(6): A(gen.ex(p, {}, "tasks_create", 1.5, "extra"))
        for _ in range(4): A(gen.ex(p, gen.make_ctx(rnd, gen.prev_for(rnd, ["school_homework", "tasks_list"]), rnd.random() < .5, 0), "tasks_create", 1.5, "extra"))
    for p in ["open comic room", "open comic you", "open komi ku", "open koumikku", "open comic o", "öffne komi ku", "mach komi ku auf", "open yagar launcher", "open yagara launcher", "open kyuri", "open kyogi"]:
        for _ in range(5): A(gen.ex(p, {}, "open_app", 1.5, "extra"))
        for _ in range(3): A(gen.ex(p, gen.make_ctx(rnd, None, rnd.random() < .5, 0), "open_app", 1.5, "extra"))
    return out
