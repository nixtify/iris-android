"""Context-conditioned training data. The network's input is (sentence, conversation context); its output is the function to trigger, including the
context operations below. Rows carry the context encoded after the sentence (featurize.SEP), exactly as the app builds it.

Context operations (labels):
  ctx_list     a question / navigation about the list or item Iris just showed (nav + attr are told apart by two small heads, nav / attr)
  ctx_again    do the last thing once more
  ctx_say_again  repeat what Iris just said
  ctx_pick     choose one of the options Iris offered
  ctx_change   same function, changed details ("and tomorrow", "no, Tom")
Switching back is NOT an operation: "und wieder aus" after flashlight_on simply IS the function flashlight_off.
Everything is invented; no personal data.
"""
import random, zlib
SEP = "\x1f"   # only used by the retired n-gram pipeline; the phrase banks below are what brain/gen.py reuses
from degrade import bad_variants

SUBJECTS_DE = ["Mathe", "Physik", "Deutsch", "Englisch", "Sport", "Biologie", "Erdkunde", "Geschichte", "Chemie", "Kunst", "Musik", "Religion"]
SUBJECTS_EN = ["maths", "physics", "german", "english", "sport", "biology", "geography", "history", "chemistry", "art", "music"]
NAV = {  # label -> (de cores, en cores); "{s}" = subject
    "after": (["danach", "die danach", "was kommt danach", "und dann", "die nächste danach", "und danach"], ["after that", "the one after that", "what comes after", "and then", "and next"]),
    "before": (["davor", "die davor", "was war davor", "und davor"], ["before that", "the one before", "and before that"]),
    "first": (["die erste", "die erste davon", "ganz am Anfang"], ["the first one", "the very first", "the first"]),
    "last": (["die letzte", "die allerletzte", "ganz am Ende"], ["the last one", "the very last", "the last"]),
    "nth": (["die zweite", "die dritte", "die vierte", "die fünfte", "die 3.", "die 2. Stunde", "die sechste"], ["the second one", "the third one", "the fourth", "number three", "the 5th"]),
    "subject": (["{s}", "und {s}", "wie ist es mit {s}", "und die {s} Stunde"], ["{s}", "and {s}", "what about {s}", "how about {s}"]),
    "after_subject": (["nach {s}", "und nach {s}", "was kommt nach {s}", "nach der {s} Stunde"], ["after {s}", "and after {s}", "what comes after {s}"]),
}
ATTR = {  # attr -> (de, en) phrases (stand-alone question)
    "room": (["welcher Raum", "in welchem Raum", "wo ist das", "wo findet das statt", "und der Raum", "welcher Raum ist das"], ["which room", "what room", "where is that", "where does it take place", "and the room"]),
    "time": (["wann", "um wie viel Uhr", "wann fängt das an", "ab wann", "wann ist das", "wann geht das los"], ["when", "what time", "when does it start", "from when", "at what time"]),
    "teacher": (["wer unterrichtet das", "welcher Lehrer", "bei wem ist das", "welche Lehrerin"], ["who teaches that", "which teacher", "with whom is that"]),
    "length": (["wie lange geht das", "wie lange dauert das", "wie lang ist das"], ["how long is it", "how long does it last", "how long is that"]),
    "subject": (["welches Fach", "was ist das für ein Fach", "welche Stunde ist das"], ["what subject", "which subject", "which lesson is that"]),
    "due": (["bis wann ist das fällig", "wann ist die Abgabe", "bis wann muss ich das abgeben", "wann ist Deadline"], ["when is it due", "until when", "what is the deadline"]),
    "what": (["was genau", "worum geht es", "was steht da", "was muss ich machen"], ["what exactly", "what is it about", "what does it say", "what do I have to do"]),
    "rain": (["brauche ich einen Schirm", "regnet es", "wird es nass", "gibt es Regen", "wie ist die Regenwahrscheinlichkeit"], ["do I need an umbrella", "will it rain", "is it going to be wet", "chance of rain"]),
    "temp": (["wie warm ist es", "wie kalt", "wie viel Grad", "wie heiß wird es"], ["how warm is it", "how cold", "what temperature", "how hot"]),
    "clothes": (["brauche ich eine Jacke", "was ziehe ich an", "reicht ein Pullover", "brauche ich eine Mütze"], ["do I need a jacket", "what should I wear", "is a sweater enough"]),
    "condition": (["scheint die Sonne", "ist es windig", "wird es bewölkt", "gibt es Gewitter"], ["is it sunny", "is it windy", "will it be cloudy", "any thunderstorms"]),
}
SHOWN_ATTRS = {
    "lesson": ["room", "time", "teacher", "length", "subject"], "homework": ["due", "what", "subject"], "exam": ["room", "time", "subject"],
    "event": ["time", "what"], "anime": ["time", "subject"], "weather": ["rain", "temp", "clothes", "condition"],
}
SHOWN_LAST = {
    "lesson": ["school_next_lesson", "school_timetable", "school_room"], "homework": ["school_homework"], "exam": ["school_exams"],
    "event": ["calendar_query"], "anime": ["anime_airing", "anime_next", "anime_behind", "anime_changes"], "weather": ["weather"],
}
SWITCHES = {  # last -> (utterances that mean the opposite (-> label), utterances that mean "the same"/on-again)
    "flashlight_on": ("flashlight_off", ["und wieder aus", "mach es wieder aus", "schalte es aus", "und aus", "wieder ausmachen", "turn it off again", "and off again", "switch it off", "and now off", "off again", "kannst du sie wieder ausmachen"]),
    "flashlight_off": ("flashlight_on", ["und wieder an", "mach es wieder an", "schalte es wieder ein", "und an", "wieder anmachen", "turn it on again", "and on again", "switch it on", "and now on", "on again", "kannst du sie wieder anmachen"]),
    "music_play": ("music_pause", ["und wieder pausieren", "mach es wieder aus", "halt sie wieder an", "and pause again", "stop it again", "und aus", "pause it again"]),
    "music_pause": ("music_play", ["und wieder weiter", "mach sie wieder an", "spiel wieder weiter", "and play again", "start it again", "und an", "resume it again"]),
}
PICK_DE = ["die erste", "die zweite", "die dritte", "die letzte", "nimm die erste", "die Mobilnummer", "die Arbeitsnummer", "die private", "Arbeit", "Mobil", "die andere", "nummer zwei", "die mit der Arbeit", "die erste bitte"]
PICK_EN = ["the first one", "the second one", "the third", "the last one", "take the first", "the mobile number", "the work number", "the private one", "work", "mobile", "the other one", "number two", "the first please"]
AGAIN = ["nochmal", "noch einmal", "noch mal", "mach das nochmal", "bitte nochmal", "schon wieder", "again", "once more", "do it again", "do that again", "one more time", "und nochmal", "und wieder"]
SAYAGAIN = ["was war das", "what was that", "what was that again", "wie war das nochmal", "kannst du das noch mal sagen", "pardon", "sorry what", "sag das nochmal", "wiederhole das", "wiederhole", "was hast du gesagt", "wie bitte", "say that again", "repeat that", "what did you say", "come again", "kannst du das wiederholen", "can you repeat that"]
CHANGE = {
    "date": (["und wie wird es am Samstag", "und wie sieht es am Sonntag aus", "und für den Dienstag", "und morgen", "und übermorgen", "und am Freitag", "und am Wochenende", "und nächste Woche", "und heute", "stattdessen morgen", "doch lieber morgen", "und am Montag", "und für Donnerstag"],
             ["and what about Saturday", "and how about Sunday", "what about next Tuesday", "and how is it on Monday", "and tomorrow", "and the day after tomorrow", "and on Friday", "and on the weekend", "and next week", "and today", "tomorrow instead", "make it tomorrow", "and on Monday", "and for Thursday"]),
    "time": (["nein um acht", "nein um sieben", "doch lieber um neun", "lieber um halb sechs", "nein, um 6 Uhr", "und um 15 Uhr", "nein ich meinte acht Uhr"],
             ["no at eight", "no at seven", "make it nine", "rather at half past five", "no, at 6 o'clock", "and at 3 pm", "no I meant eight o'clock"]),
    "place": (["und wie ist es in Bremen", "und wie sieht es in Leipzig aus", "und wie wird es in Stuttgart", "und in Hamburg", "und in München", "und in Berlin", "nein in Köln", "und bei meiner Oma", "in Dresden"], ["and how is it in Bremen", "and what about Leipzig", "and how about Stuttgart", "and in Hamburg", "and in Munich", "and in Berlin", "no in Cologne", "in Dresden"]),
    "person": (["nein Tom", "nein, Anna", "nein ich meinte Oma", "doch lieber Papa", "nein Mama"], ["no Tom", "no, Anna", "no I meant grandma", "rather dad", "no mom"]),
    "title": (["nein, Brot kaufen", "nein ich meinte die Miete", "lieber Wäsche waschen"], ["no, buy bread", "no I meant the rent", "rather do the laundry"]),
}
CHANGE_LAST = {
    "date": ["weather", "calendar_query", "school_timetable", "school_homework", "school_exams", "school_cancelled", "anime_airing", "day_overview", "tasks_list", "alarm_next"],
    "time": ["alarm_set", "calendar_create", "timer_set", "weather"],
    "place": ["weather", "navigation"], "person": ["call"], "title": ["tasks_create", "memory_remember", "search_web", "open_app"],
}
DEAD_FOLLOWUPS = ["und danach", "und morgen", "die zweite", "wie lange geht das", "welcher Raum", "und wieder aus", "nochmal", "nein Tom", "and after that", "and tomorrow", "the second one", "which room", "off again", "again", "no Tom"]


def _ctx(**kw):
    return ";".join(f"{k}={v}" for k, v in kw.items() if v)


def _enc(text, ctx):
    return text + SEP + ctx if ctx else text


def generate(function_rows, seed=7):
    """function_rows: the existing (label, text, weight, kind, lang) training rows. Returns new rows with context."""
    rnd = random.Random(seed)
    out = []
    add = lambda label, text, ctx, w=1.0, kind="ctx", lang="": out.append((label, _enc(text, ctx), w, kind, lang))

    def subj(lang):
        return rnd.choice(SUBJECTS_DE if lang == "de" else SUBJECTS_EN)

    # 1. context lists: navigation / attribute questions about what was shown
    for shown, lasts in SHOWN_LAST.items():
        attrs = SHOWN_ATTRS[shown]
        for lang in ("de", "en"):
            for _ in range(160):
                last = rnd.choice(lasts)
                focus = "one" if (shown == "weather" or last in ("school_next_lesson", "school_room")) else "many"
                ctx = _ctx(last=last, shown=shown, focus=focus, age=rnd.choice(["0", "0", "1"]))
                navs = ["none"] if shown == "weather" else rnd.choice([["none"], list(NAV)])
                nav = rnd.choice(navs)
                attr = rnd.choice(attrs + ["none"] * 2) if nav != "none" else rnd.choice(attrs)
                parts = []
                if nav != "none":
                    cores = NAV[nav][0 if lang == "de" else 1]
                    n = rnd.choice(cores).replace("{s}", subj(lang))
                    parts.append(n)
                if attr != "none":
                    parts.append(rnd.choice(ATTR[attr][0 if lang == "de" else 1]))
                if not parts: continue
                order = parts if rnd.random() < 0.5 else parts[::-1]
                text = " ".join(order)
                text = rnd.choice(["", "", "und ", "and ", "aber ", "ok ", "hm "]) + text
                add("ctx_list", text, ctx, 1.0, "ctx_list", lang)
                out[-1] = out[-1] + ((nav, attr),)   # kept for the head trainers, dropped later

    # 2. switching back is the function itself, decided by the context
    for last, (label, phrases) in SWITCHES.items():
        for p in phrases:
            for _ in range(5):
                add(label, p, _ctx(last=last, age=rnd.choice(["0", "0", "1"])), 1.2)
    # the same words after something else are NOT a switch (and never a confident wrong function)
    for p in sum((v[1] for v in SWITCHES.values()), []):
        for last in ("weather", "school_next_lesson", "call", "tasks_list", "timer_set", ""):
            add("none", p, _ctx(last=last, age="0"), 0.6)

    # 3. again / say again / pick / change
    for last in ["weather", "timer_set", "call", "flashlight_on", "flashlight_off", "music_play", "joke", "school_timetable", "alarm_set", "tasks_list", "calendar_query", "song_recognize", "anime_airing", "search_web"]:
        for p in AGAIN:
            add("ctx_again", p, _ctx(last=last, age=rnd.choice(["0", "1"])), 1.0)
    for last in ["weather", "school_next_lesson", "joke", "smalltalk", "calendar_query", "tasks_list", "day_overview", "memory_recall"]:
        for p in SAYAGAIN:
            add("ctx_say_again", p, _ctx(last=last, age="0"), 1.0)
    for p in PICK_DE + PICK_EN:
        for _ in range(8):
            add("ctx_pick", p, _ctx(last="call", choice="contact", age="0"), 1.0)
    for kind, (de, en) in CHANGE.items():
        for p in de + en:
            for last in CHANGE_LAST[kind]:
                shown = next((s for s, ls in SHOWN_LAST.items() if last in ls), "")
                add("ctx_change", p, _ctx(last=last, shown=shown, focus="many" if shown else "", age=rnd.choice(["0", "1"])), 1.0)

    # 3b. every operation phrase WITHOUT the matching context is nothing (the network must learn that these need context)
    for p in AGAIN + SAYAGAIN + PICK_DE + PICK_EN:
        add("none", p, "", 1.0)
        add("none", p, _ctx(last="time", age="1"), 0.7)
    for kind, (de, en) in CHANGE.items():
        for p in de + en:
            add("none", p, "", 1.0)
    for shown, attrs in SHOWN_ATTRS.items():
        for a in attrs:
            for p in ATTR[a][0] + ATTR[a][1]:
                add("none", p, "", 0.8)
    # 4. the same fragments with no context at all: nothing to refer to -> none
    for p in DEAD_FOLLOWUPS + sum((c[0] + c[1] for c in NAV.values()), [])[:0]:
        add("none", p, "", 1.0)
        add("none", p, _ctx(last="time", age="1"), 0.7)     # irrelevant earlier turn
    # the PICK / list wording after the WRONG context is not an operation either
    for p in PICK_DE[:6] + PICK_EN[:6]:
        add("none", p, _ctx(last="weather", shown="weather", focus="one", age="0"), 0.5)

    # 5. complete requests keep their function whatever the context is (this is what teaches the network to use context only when it is needed)
    ctx_pool = [
        _ctx(last="school_next_lesson", shown="lesson", focus="one", age="0"), _ctx(last="school_timetable", shown="lesson", focus="many", age="0"),
        _ctx(last="weather", shown="weather", focus="one", age="0"), _ctx(last="call", choice="contact", age="0"), _ctx(last="flashlight_on", age="0"),
        _ctx(last="calendar_query", shown="event", focus="many", age="1"), _ctx(last="anime_airing", shown="anime", focus="many", age="0"), _ctx(last="timer_set", age="0"),
    ]
    for label, text, w, kind, lang in function_rows:
        if kind in ("good", "real", "bad") and rnd.random() < 0.28:
            add(label, text, rnd.choice(ctx_pool), w * 0.9, kind, lang)
    return out


def head_rows(rows):
    """(nav label, attr label, encoded text) from the ctx_list rows, for the two small heads."""
    nav, attr = [], []
    for r in rows:
        if r[0] == "ctx_list" and len(r) > 5:
            n, a = r[5]
            nav.append((n, r[1])); attr.append((a, r[1]))
    return nav, attr
