"""Training data for the Iris network: a dialogue SIMULATOR, not a list of sentences.

Every example is (conversation context, sentence) -> (act, head labels). The context is built from a simulated previous turn (what was done last, what is on screen with its
titles, what Iris is waiting for), so the network learns from examples how the same words mean different things in different situations.
Generic operations (repeat, revise, ask about the shown list, pick, yes/no, answer a question) are generated for ALL situations in the same way; a new function therefore
only needs its first-turn sentences (the existing rounds / real logs) and one entry in PREV below. Everything is invented; the owner's own spoken sentences come in through data/real.tsv.
"""
import os, sys, random, zlib
sys.path.insert(0, os.path.dirname(os.path.dirname(__file__)))
import ctx_gen as old        # phrase banks written earlier (navigation, attributes, switching, picking, change)
from spec import HEADS

SUBJ_DE = ["Mathematik", "Physik", "Deutsch", "Englisch", "Sport", "Biologie", "Erdkunde", "Geschichte", "Chemie", "Kunst", "Musik", "Religion", "Informatik", "Sozialwissenschaften"]
SUBJ_EN = ["Mathematics", "Physics", "German", "English", "Sports", "Biology", "Geography", "History", "Chemistry", "Art", "Music", "Religion", "Computer science"]
ANIME = ["Frieren", "Dandadan", "Blue Lock", "Solo Leveling", "Spy Family", "Bleach", "One Piece", "Kaiju No 8", "Oshi no Ko", "Mushoku Tensei", "Jujutsu Kaisen", "Haikyu", "Vinland Saga", "Mob Psycho"]
EVENTS = ["Zahnarzt", "Teambesprechung", "Mittagessen mit Anna", "Fahrstunde", "Friseur", "Elternabend", "Training", "Geburtstag Oma", "Dentist", "Team meeting", "Lunch with Tom", "Driving lesson"]
CITIES = ["Berlin", "Hamburg", "München", "Köln", "Dresden", "Leipzig", "Bremen", "Stuttgart"]
NAMES = ["Anna", "Tom", "Mama", "Papa", "Oma", "Lukas", "Mia", "Jonas", "Sophie", "Ben"]

# previous turn catalogue: intent, shown type, titles source, focus ("one" | "many" | ""), values the turn used (for "has"), weight
PREV = [
    ("school_next_lesson", "lesson", "subj", "one", ["date"], 3), ("school_room", "lesson", "subj", "one", ["date"], 2), ("school_timetable", "lesson", "subj", "many", ["date"], 3),
    ("school_homework", "homework", "subj", "many", [], 2), ("school_exams", "exam", "subj", "many", [], 2), ("school_cancelled", "", "", "", ["date"], 1),
    ("weather", "weather", "city", "one", ["date", "place"], 3), ("calendar_query", "event", "event", "many", ["date"], 2), ("day_overview", "", "", "", ["date"], 1),
    ("anime_airing", "anime", "anime", "many", ["date"], 2), ("anime_next", "anime", "anime", "one", [], 1), ("anime_behind", "anime", "anime", "many", [], 1),
    ("flashlight_on", "", "", "", [], 2), ("flashlight_off", "", "", "", [], 2), ("music_play", "", "", "", [], 1), ("music_pause", "", "", "", [], 1),
    ("alarm_set", "", "", "", ["time"], 2), ("timer_set", "", "", "", ["duration"], 2), ("calendar_create", "", "", "", ["date", "time"], 1),
    ("call", "", "", "", ["person"], 2), ("navigation", "", "", "", ["place"], 1), ("lyrics", "", "", "", ["song"], 1), ("song_recognize", "", "", "", ["song"], 1),
    ("tasks_list", "", "", "", [], 1), ("tasks_create", "", "", "", ["title"], 1), ("joke", "", "", "", [], 1), ("smalltalk_howareyou", "", "", "", [], 1),
    ("time", "", "", "", [], 1), ("battery", "", "", "", [], 1), ("search_web", "", "", "", ["query"], 1), ("open_app", "", "", "", ["app"], 1),
]
CHANGEABLE = {"date": ["weather", "calendar_query", "school_timetable", "school_homework", "school_exams", "school_cancelled", "anime_airing", "day_overview", "tasks_list", "alarm_next", "school_next_lesson", "school_room"],
              "time": ["alarm_set", "calendar_create", "timer_set", "weather"], "place": ["weather", "navigation"], "person": ["call"], "title": ["tasks_create", "memory_remember", "search_web", "open_app"]}


def titles(rnd, kind, de):
    if kind == "subj": pool = SUBJ_DE if de else SUBJ_EN; return rnd.sample(pool, rnd.randint(2, 7))
    if kind == "city": return [rnd.choice(CITIES)]
    if kind == "event": return rnd.sample(EVENTS, rnd.randint(1, 4))
    if kind == "anime": return rnd.sample(ANIME, rnd.randint(1, 5))
    return []


def make_ctx(rnd, prev=None, de=True, age=None, expect="", slot="", choice_titles=None):
    """A consistent conversation state after the simulated previous turn."""
    if prev is None: prev = rnd.choices(PREV, weights=[p[5] for p in PREV])[0]
    last, shown, tk, focus, has, _ = prev
    t = titles(rnd, tk, de) if shown else []
    if choice_titles: t = choice_titles
    ctx = {"last": last, "shown": shown, "titles": t, "focus": (rnd.randrange(len(t)) if focus == "one" and t else -1) if shown else -1,
           "has": list(has), "age": age if age is not None else rnd.choice([0, 0, 0, 1]), "expect": expect, "slot": slot}
    if rnd.random() < 0.3: ctx["last2"] = rnd.choice(PREV)[0]
    return ctx


def ex(text, ctx, act, w=1.0, kind="sim", **heads):
    return {"text": text, "ctx": ctx, "act": act, "heads": {k: v for k, v in heads.items() if v is not None}, "w": w, "kind": kind}


def prev_for(rnd, intents):
    c = [p for p in PREV if p[0] in intents]
    return rnd.choice(c) if c else None


def simulate(rnd, n_scale=1):
    out = []
    A = out.append
    # ---- list questions: navigation x attribute, for every shown type --------------------------------------------------------------------------------------------
    for shown, lasts in old.SHOWN_LAST.items():
        attrs = old.SHOWN_ATTRS[shown]
        for lang in ("de", "en"):
            de = lang == "de"
            for _ in range(int(260 * n_scale)):
                prev = prev_for(rnd, lasts)
                ctx = make_ctx(rnd, prev, de)
                nav = "none" if shown == "weather" else rnd.choice(["none"] * 2 + list(old.NAV))
                attr = rnd.choice(attrs) if nav == "none" else rnd.choice(attrs + ["none"] * 2)
                parts = []
                if nav != "none":
                    parts.append(rnd.choice(old.NAV[nav][0 if de else 1]).replace("{s}", rnd.choice(old.SUBJECTS_DE if de else old.SUBJECTS_EN)))
                if attr != "none": parts.append(rnd.choice(old.ATTR[attr][0 if de else 1]))
                if not parts: continue
                text = (rnd.choice(["", "", "und ", "and ", "aber ", "ok ", "hm "]) + " ".join(parts if rnd.random() < .5 else parts[::-1])).strip()
                A(ex(text, ctx, "op_list", nav=nav, attr=attr))
    # ---- switching back: the context decides which function it is --------------------------------------------------------------------------------------------------
    for last, (label, phrases) in old.SWITCHES.items():
        for p in phrases:
            for _ in range(10):
                A(ex(p, make_ctx(rnd, prev_for(rnd, [last]), rnd.random() < .5), label, 1.2))
    for p in sum((v[1] for v in old.SWITCHES.values()), []):
        for _ in range(6): A(ex(p, make_ctx(rnd, rnd.choice([q for q in PREV if q[0] not in old.SWITCHES]), rnd.random() < .5), "none", .6))
        A(ex(p, {}, "none", .8))
    # ---- again / say again / revise / pick ---------------------------------------------------------------------------------------------------------------------------
    for p in old.AGAIN:
        for _ in range(12): A(ex(p, make_ctx(rnd, None, rnd.random() < .5), "op_repeat"))
    for p in old.SAYAGAIN:
        for _ in range(12): A(ex(p, make_ctx(rnd, None, rnd.random() < .5, age=0), "op_say_again"))
    for kind, (de_p, en_p) in old.CHANGE.items():
        for p in de_p + en_p:
            for last in old.CHANGE_LAST[kind]:
                for _ in range(2):
                    prev = prev_for(rnd, [last])
                    h = {f"src_{'date' if kind == 'date' else kind}": "utt"} if kind in ("date", "time", "place", "person") else {}
                    A(ex(p, make_ctx(rnd, prev, rnd.random() < .5), "op_revise", **h))
    for p in old.PICK_DE + old.PICK_EN:
        for _ in range(10):
            A(ex(p, make_ctx(rnd, ("call", "", "", "", ["person"], 1), rnd.random() < .5, 0, expect="choice", choice_titles=[rnd.choice(NAMES)] * rnd.randint(2, 3)), "op_pick"))
    # ---- what Iris waits for: yes / no / the answer ------------------------------------------------------------------------------------------------------------------
    YES = ["ja", "ja bitte", "klar", "mach das", "gerne", "okay", "ok", "genau", "passt", "ja mach", "yes", "yes please", "sure", "do it", "go ahead", "okay do that", "fine", "yep"]
    NO = ["nein", "nein danke", "lieber nicht", "nö", "doch nicht", "lass es", "abbrechen", "vergiss es", "no", "no thanks", "not now", "never mind", "cancel", "forget it", "nope", "stop"]
    for p in YES:
        for _ in range(8): A(ex(p, make_ctx(rnd, rnd.choice(PREV), rnd.random() < .5, 0, expect="confirm"), "op_confirm"))
        A(ex(p, {}, "none", .8))
    for p in NO:
        for _ in range(8): A(ex(p, make_ctx(rnd, rnd.choice(PREV), rnd.random() < .5, 0, expect="confirm"), "op_deny"))
        A(ex(p, {}, "none", .8))
    ANSWERS = {"person": NAMES + ["meine Mutter", "mein Bruder", "my sister", "dad"], "place": CITIES + ["bei meiner Oma", "in Frankfurt", "Paris"], "time": ["um acht", "um halb sieben", "morgen früh um sieben", "at nine", "at half past six", "tonight at eight", "um 15 Uhr", "in einer Stunde"],
               "date": ["morgen", "am Freitag", "nächste Woche", "tomorrow", "on Friday", "next Tuesday", "übermorgen", "am 12. November"], "title": ["Brot kaufen", "die Miete überweisen", "buy bread", "call the landlord", "Wäsche waschen"],
               "duration": ["zehn Minuten", "fünf Minuten", "ten minutes", "half an hour", "eine Stunde"], "text": ["Hallo Welt", "guten Morgen", "good evening", "wo ist der Bahnhof"], "app": ["Spotify", "Kamera", "WhatsApp", "YouTube Music", "Maps"]}
    for slot, answers in ANSWERS.items():
        for a in answers:
            for _ in range(6):
                A(ex(a, make_ctx(rnd, rnd.choice(PREV), rnd.random() < .5, 0, expect="slot", slot=slot), "op_answer"))
    # ---- the same fragments with nothing to refer to: nothing -------------------------------------------------------------------------------------------------------
    dead = old.AGAIN + old.SAYAGAIN + old.PICK_DE + old.PICK_EN + old.DEAD_FOLLOWUPS + sum((a[0] + a[1] for a in old.ATTR.values()), []) + sum((a[0] + a[1] for a in old.CHANGE.values()), [])
    for p in dead:
        A(ex(p, {}, "none", .9))
        A(ex(p, make_ctx(rnd, rnd.choice([q for q in PREV if not q[1]]), rnd.random() < .5, 1), "none", .5))
    # ---- sources of values: sentence, conversation or nowhere ----------------------------------------------------------------------------------------------------
    DEICT_DATE = (["dann", "an dem Tag", "an diesem Tag", "am selben Tag", "zu der Zeit"], ["then", "that day", "on that day", "the same day"])
    EXPL_DATE = (["morgen", "heute", "am Freitag", "übermorgen", "am Montag", "nächste Woche", "am 12. November"], ["tomorrow", "today", "on Friday", "the day after tomorrow", "on Monday", "next week", "on November 12th"])
    DATE_Q = {"calendar_query": (["was steht {d} im Kalender", "habe ich {d} Termine", "was habe ich {d} vor"], ["what is on my calendar {d}", "do I have appointments {d}", "what am I doing {d}"]),
              "weather": (["wie wird das Wetter {d}", "regnet es {d}"], ["what is the weather {d}", "will it rain {d}"]),
              "school_timetable": (["was habe ich {d} in der Schule", "zeig mir den Stundenplan {d}"], ["what do I have at school {d}", "show me the timetable {d}"]),
              "anime_airing": (["welche Anime laufen {d}"], ["which anime air {d}"]), "tasks_list": (["welche Aufgaben habe ich {d}"], ["which tasks do I have {d}"]),
              "school_homework": (["was habe ich {d} auf"], ["what homework do I have {d}"]), "day_overview": (["wie sieht mein Tag aus {d}"], ["what does my day look like {d}"])}
    for intent, (dp, ep) in DATE_Q.items():
        for lang, ps, de in (("de", dp, True), ("en", ep, False)):
            for p in ps:
                for kind, bank in (("ctx", DEICT_DATE[0 if de else 1]), ("utt", EXPL_DATE[0 if de else 1])):
                    for d in bank:
                        for _ in range(2):
                            ctx = make_ctx(rnd, rnd.choice([q for q in PREV if "date" in q[4] or q[0] == "weather"]), de)
                            A(ex(p.replace("{d}", d), ctx, intent, src_date=kind))
                for _ in range(2): A(ex(p.replace("{d}", "").replace("  ", " ").strip(), make_ctx(rnd, rnd.choice(PREV), de), intent, src_date="none"))
    PLACE = {"weather": (["wie ist das Wetter {p}", "und {p} das Wetter"], ["what is the weather {p}", "and the weather {p}"]), "navigation": (["navigier mich {p} hin", "bring mich {p}"], ["navigate me {p}", "take me {p}"])}
    for intent, (dp, ep) in PLACE.items():
        for de, ps in ((True, dp), (False, ep)):
            for p in ps:
                for d in (["dort", "dorthin", "dahin"] if de else ["there", "over there"]): A(ex(p.replace("{p}", d), make_ctx(rnd, rnd.choice([q for q in PREV if q[0] in ("weather", "navigation", "calendar_query")]), de), intent, src_place="ctx"))
                for c in rnd.sample(CITIES, 4): A(ex(p.replace("{p}", ("in " if de else "in ") + c), make_ctx(rnd, rnd.choice(PREV), de), intent, src_place="utt"))
    for de, ps in ((True, ["ruf ihn an", "ruf sie an", "ruf ihn nochmal an", "kannst du ihn anrufen", "wähl ihn"]), (False, ["call him", "call her", "ring him", "call him again", "can you call her"])):
        for p in ps: A(ex(p, make_ctx(rnd, ("call", "", "", "", ["person"], 1), de), "call", src_person="ctx"))
    for n in NAMES:
        for p in ("ruf {n} an", "call {n}", "ruf {n} bitte an", "please call {n}"): A(ex(p.format(n=n), make_ctx(rnd, rnd.choice(PREV), rnd.random() < .5), "call", src_person="utt"))
    return out


# ---- weak labelers: the first-turn sentences come without head labels; these regexes only label TRAINING data, the network generalises beyond them -------------------------------
import re
_DAYS = "montag|dienstag|mittwoch|donnerstag|freitag|samstag|sonntag|monday|tuesday|wednesday|thursday|friday|saturday|sunday"


def tt_label(text):
    """(tt, brk, rel) for a school sentence."""
    t = text.lower()
    m = re.search(r"\b(nach|vor|after|before)\s+(?:der|dem|the)\s+(große[nr]?|grossen?|lange[nr]?|erste[nr]?|zweite[nr]?|dritte[nr]?|mittags|big|long|first|second|third|lunch)?\s*(?:pause|break|mittagspause|lunch break)", t)
    if m:
        w = m.group(2) or ""
        brk = "first" if w.startswith("erste") or w == "first" else "second" if w.startswith("zweite") or w == "second" else "third" if w.startswith("dritte") or w == "third" else "lunch" if w.startswith("mittag") or w == "lunch" else "big"
        return "break", brk, "before" if m.group(1) in ("vor", "before") else "after"
    if re.search(r"langtag|längste[nr]? tag|longest day|long day|meisten stunden|most lessons", t): return "longest_day", "none", "none"
    if re.search(r"kürzeste[nr]? tag|shortest day|am wenigsten stunden|früh(?:esten)? schluss|earliest finish", t): return "shortest_day", "none", "none"
    if re.search(r"freistunde|springstunde|free period|gap lesson|zwischenstunde", t): return "free", "none", "none"
    if re.search(r"schulschluss|\bschluss\b|feierabend|wann habe ich aus|wann endet|school ends|when do i finish|end of school", t): return "day_end", "none", "none"
    if re.search(r"schulbeginn|wann fängt .* an|wann beginnt|when does school start|school starts|start of school", t): return "day_start", "none", "none"
    if re.search(r"\b(erste|zweite|dritte|vierte|fünfte|sechste|siebte|achte|first|second|third|fourth|fifth|sixth|seventh|eighth)\s+(stunde|lesson|class|period)\b|\b(stunde|lesson|class|period)\s+\d", t): return "nth", "none", "none"
    if re.search(r"\b(letzte|last)\s+(stunde|lesson|class|period)\b|als letztes", t): return "last", "none", "none"
    if re.search(r"(" + _DAYS + r")(morgen|vormittag|nachmittag)|\b(morgens|vormittags?|früh|morning)\b", t) and re.search(_DAYS + r"|morgen|heute|today|tomorrow", t): return ("part_afternoon" if re.search(r"nachmittag|afternoon", t) else "part_morning"), "none", "none"
    if re.search(r"\bnachmittags?\b|afternoon", t) and re.search(_DAYS, t): return "part_afternoon", "none", "none"
    if re.search(r"\b(wann|when|an welchen tagen|which days|wie oft|how often)\b", t) and re.search(r"\b(mathe|mathematik|maths?|physik|physics|deutsch|german|englisch|english|sport|bio\w*|chemie|chemistry|kunst|art|musik|music|geschichte|history|erdkunde|geography|religion)\b", t): return "subject_days", "none", "none"
    return "none", "none", "none"


def anime_heads(label, text):
    t = text.lower(); h = {}
    if label == "anime_airing":
        h["scope"] = "all" if re.search(r"\b(alle|alles|all|everything|every|komplett\w*|gesamte\w*|ganze\w*|full)\b(?!\s+(meine|meinen|meiner|my|mine|von mir|of my))", t) and not re.search(r"meine liste|my list|am schauen|watching", t) else "mine"
    if label == "anime_status":
        st = "none"
        for k, rx in (("DROPPED", r"abgebrochen|abbrechen|aufgegeben|gedroppt|droppen|dropped|drop\b|aufhören|nicht mehr"), ("PAUSED", r"pausiert|pause|pausieren|on hold|paused|ruhen|angehalten"), ("COMPLETED", r"fertig|abgeschlossen|durch\b|beendet|completed|finished|done"),
                      ("PLANNING", r"geplant|plane|vormerken|planning|plan to watch|watch later|später schauen"), ("CURRENT", r"schaue|schau |sehe|gucke|watching|am schauen|laufend")):
            if re.search(rx, t): st = k; break
        h["status"] = st
    if label == "anime_progress":
        h["ep"] = "explicit" if re.search(r"(folge|episode|ep\.?)\s*\d|\d+\.?\s*(folge|episode)", t) else "one_more" if re.search(r"noch eine|eine weitere|nächste|next|one more|another", t) else "none"
    return h


def src_labels(label, text):
    t = text.lower(); h = {}
    if label in ("weather", "calendar_query", "school_timetable", "school_homework", "school_exams", "anime_airing", "day_overview", "tasks_list", "calendar_create", "school_next_lesson", "school_room", "school_cancelled"):
        explicit = re.search(r"\b(heute|morgen|übermorgen|gestern|vorgestern|today|tomorrow|yesterday|" + _DAYS + r"|nächste woche|diese woche|next week|this week|wochenende|weekend)\b|\d{1,2}\.\s?(\d{1,2}\.|januar|februar|märz|april|mai|juni|juli|august|september|oktober|november|dezember)", t)
        deictic = re.search(r"\b(dann|an dem tag|an diesem tag|am selben tag|then|that day|same day)\b", t)
        h["src_date"] = "utt" if explicit else "ctx" if deictic else "none"
    if label in ("alarm_set", "calendar_create"):
        h["src_time"] = "utt" if re.search(r"\b(um|at)\s+\w+|\d{1,2}[:.]\d{2}|uhr|o'clock|\b(am|pm)\b", t) else "none"
    if label == "weather":
        h["src_place"] = "ctx" if re.search(r"\b(dort|dorthin|dahin|there)\b", t) else "utt" if re.search(r"\b(in|bei|für|at|for)\s+[A-ZÄÖÜ]", text) else "none"
    if label == "call":
        h["src_person"] = "ctx" if re.search(r"\b(ihn|sie|ihm|ihr|him|her|them)\b", t) else "utt"
    return h


def timetable(rnd):
    out = []
    A = out.append
    DAYS_DE = ["Montag", "Dienstag", "Mittwoch", "Donnerstag", "Freitag"]; DAYS_EN = ["Monday", "Tuesday", "Wednesday", "Thursday", "Friday"]
    ORD_DE = ["erste", "zweite", "dritte", "vierte", "fünfte", "sechste", "siebte"]; ORD_EN = ["first", "second", "third", "fourth", "fifth", "sixth", "seventh"]
    BR = {"big": (["großen", "langen", ""], ["big", "long", ""]), "first": (["ersten"], ["first"]), "second": (["zweiten"], ["second"]), "lunch": (["Mittags"], ["lunch"])}
    for de in (True, False):
        D = DAYS_DE if de else DAYS_EN; O = ORD_DE if de else ORD_EN; S = SUBJ_DE if de else SUBJ_EN
        on = (lambda d: rnd.choice(["am " + d, d, "morgen", "heute", "übermorgen"])) if de else (lambda d: rnd.choice(["on " + d, d, "tomorrow", "today"]))
        for _ in range(int(150)):
            d = rnd.choice(D); intro = rnd.choice(["welche Stunde habe ich", "was habe ich", "welche Stunden habe ich", "kannst du mir sagen welche Stunde ich habe", ""] if de else ["which lesson do I have", "what do I have", "which lessons do I have", "can you tell me which lesson I have", ""])
            variants = []
            # part of the day
            if de:
                variants.append(("part_morning", "none", "none", f"{intro} {d}{rnd.choice(['morgen', 'vormittag'])}")); variants.append(("part_morning", "none", "none", f"{intro} {on(d)} {rnd.choice(['morgens', 'vormittags', 'früh'])}")); variants.append(("part_afternoon", "none", "none", f"{intro} {on(d)} {rnd.choice(['nachmittags', 'am Nachmittag'])}")); variants.append(("part_afternoon", "none", "none", f"{intro} {d}nachmittag"))
            else:
                variants.append(("part_morning", "none", "none", f"{intro} {on(d)} {rnd.choice(['in the morning', 'morning'])}")); variants.append(("part_afternoon", "none", "none", f"{intro} {on(d)} {rnd.choice(['in the afternoon', 'afternoon'])}"))
            # nth / last
            n = rnd.randrange(len(O))
            variants.append(("nth", "none", "none", (f"was ist meine {O[n]} Stunde {on(d)}" if de else f"what is my {O[n]} lesson {on(d)}")))
            variants.append(("nth", "none", "none", (f"{intro} {on(d)} in der {O[n]}n Stunde" if de else f"{intro} {on(d)} in the {O[n]} lesson")))
            variants.append(("last", "none", "none", (f"was ist meine letzte Stunde {on(d)}" if de else f"what is my last lesson {on(d)}")))
            # breaks
            for brk, (dws, ews) in BR.items():
                w = rnd.choice(dws if de else ews)
                for rel, rw in (("after", "nach" if de else "after"), ("before", "vor" if de else "before")):
                    art = "der" if de else "the"
                    pause = ("Pause" if de else "break")
                    variants.append(("break", brk, rel, f"{intro} {rw} {art} {w} {pause} {on(d)}".replace("  ", " ")))
            # aggregates
            variants += [("longest_day", "none", "none", rnd.choice(["an welchem Tag habe ich Langtag", "welcher ist mein längster Tag", "wann habe ich die meisten Stunden"] if de else ["which day is my longest day", "which is my longest school day", "when do I have the most lessons"])),
                         ("shortest_day", "none", "none", rnd.choice(["an welchem Tag habe ich früh Schluss", "welcher ist mein kürzester Tag"] if de else ["which day do I finish earliest", "which is my shortest day"])),
                         ("day_end", "none", "none", rnd.choice([f"wann ist {on(d)} Schluss", f"wann habe ich {on(d)} Schulschluss", f"wann endet die Schule {on(d)}"] if de else [f"when does school end {on(d)}", f"when do I finish {on(d)}"])),
                         ("day_start", "none", "none", rnd.choice([f"wann fängt die Schule {on(d)} an", f"wann beginnt der Unterricht {on(d)}"] if de else [f"when does school start {on(d)}", f"when does my first lesson start {on(d)}"])),
                         ("free", "none", "none", rnd.choice([f"habe ich {on(d)} eine Freistunde", "wann habe ich eine Freistunde"] if de else [f"do I have a free period {on(d)}", "when do I have a free period"])),
                         ("subject_days", "none", "none", rnd.choice(["wann habe ich diese Woche {s}", "an welchen Tagen habe ich {s}", "wie oft habe ich {s}"] if de else ["when do I have {s} this week", "on which days do I have {s}", "how often do I have {s}"]).replace("{s}", rnd.choice(S)))]
            for tt, brk, rel, text in rnd.sample(variants, 6):
                label = rnd.choice(["school_timetable"] * 4 + ["school_next_lesson", "school_room"])
                A(ex(" ".join(text.split()), make_ctx(rnd, rnd.choice(PREV) if rnd.random() < .5 else None, de) if rnd.random() < .5 else {}, label, tt=tt, brk=brk, rel=rel, src_date="utt" if re.search(_DAYS + "|morgen|heute|tomorrow|today", text, re.I) else "none"))
    return out


SUBJECT_WORDS = r"mathe\w*|physik|deutsch|englisch|sport|bio\w*|chemie|kunst|musik|geschichte|erdkunde|religion|informatik|maths?|physics|german|english|biology|chemistry|history|geography|art|music|sports?|computer science"


def more_labels(label, text):
    t = text.lower(); h = {}
    if label in ("school_homework", "school_exams", "school_room", "school_next_lesson", "school_timetable"):
        if re.search(r"\b(" + SUBJECT_WORDS + r")\b", t): h["src_subject"] = "utt"
        elif re.search(r"diese stunde|für die stunde|dazu\b|dafür|that lesson|this lesson|for it\b|for that\b|der stunde", t): h["src_subject"] = "ctx"
        else: h["src_subject"] = "none"
    if label in ("calendar_query", "school_exams", "tasks_list", "alarm_next"):
        h["fut"] = "next" if re.search(r"nächste[nrsm]?|next|als nächstes", t) else "none"
    if label in ("anime_airing", "calendar_query", "day_overview"):
        if re.search(r"\bnoch\b|\bstill\b|left|remaining|übrig|kommt heute noch", t): h["fut"] = "upcoming"
        elif "fut" not in h: h["fut"] = "none"
    return h


def subject_and_upcoming(rnd):
    """Specific questions: homework / exams / room of one subject, the lesson on screen, 'does anything still air today', 'my next appointment'."""
    out = []; A = out.append
    for de in (True, False):
        S = SUBJ_DE if de else SUBJ_EN
        hw = (["welche Hausaufgaben habe ich in {s}", "Hausaufgaben für {s}", "was habe ich in {s} auf", "gibt es Hausaufgaben in {s}", "was muss ich für {s} machen", "habe ich Hausaufgaben für {s} auf", "{s} Hausaufgaben bitte", "zeig mir die {s} Hausaufgaben"] if de else
              ["what homework do I have in {s}", "homework for {s}", "is there homework in {s}", "what do I have to do for {s}", "any {s} homework", "show me the {s} homework", "do I have homework for {s}"])
        hwc = (["welche Hausaufgaben habe ich für diese Stunde", "Hausaufgaben dazu", "was muss ich dafür machen", "gibt es dazu Hausaufgaben", "und die Hausaufgaben für die Stunde", "gibt es dafür Hausaufgaben"] if de else
               ["what homework is there for this lesson", "homework for that", "any homework for it", "what do I have to do for that", "is there homework for this lesson"])
        ex_ = (["wann schreibe ich {s}", "wann ist die {s} Klausur", "wann ist die nächste {s} Arbeit", "haben wir bald eine {s} Klausur"] if de else ["when is my {s} exam", "when do I write {s}", "when is the next {s} test", "do we have a {s} exam soon"])
        exc = (["wann schreibe ich das", "wann ist die Klausur dafür", "wann ist der Test dazu"] if de else ["when is the exam for that", "when do I write that", "when is the test for it"])
        rm = (["in welchem Raum habe ich {s}", "wo ist {s}", "wo findet {s} statt", "welcher Raum ist {s}"] if de else ["which room is {s} in", "where is {s}", "what room do I have {s} in"])
        for _ in range(120):
            s = rnd.choice(S)
            A(ex(rnd.choice(hw).replace("{s}", s), make_ctx(rnd, None, de) if rnd.random() < .4 else {}, "school_homework", src_subject="utt", fut="none"))
            A(ex(rnd.choice(ex_).replace("{s}", s), make_ctx(rnd, None, de) if rnd.random() < .4 else {}, "school_exams", src_subject="utt", fut="next" if "nächste" in " ".join(ex_) and rnd.random() < .2 else "none"))
            A(ex(rnd.choice(rm).replace("{s}", s), make_ctx(rnd, None, de) if rnd.random() < .4 else {}, "school_room", src_subject="utt"))
        for _ in range(60):
            ctx = make_ctx(rnd, prev_for(rnd, ["school_next_lesson", "school_room", "school_timetable"]), de)
            A(ex(rnd.choice(hwc), ctx, "school_homework", src_subject="ctx", fut="none"))
            A(ex(rnd.choice(exc), ctx, "school_exams", src_subject="ctx", fut="none"))
        for t in (["welche Hausaufgaben habe ich", "was habe ich auf", "zeig mir meine Hausaufgaben"] if de else ["what homework do I have", "show me my homework", "any homework"]):
            for _ in range(4): A(ex(t, make_ctx(rnd, None, de) if rnd.random() < .4 else {}, "school_homework", src_subject="none", fut="none"))
        up = (["kommt heute noch ein Anime raus", "läuft heute noch was", "gibt es heute noch neue Folgen", "kommt heute Abend noch eine Folge", "kommt heute noch eine Folge raus", "ist heute noch was angesetzt bei Anime", "was kommt heute noch an Anime"] if de else
              ["does any anime still come out today", "is there another episode today", "anything left to air today", "will another episode air today", "what is still airing today", "is there still an anime today"])
        for p in up:
            for _ in range(8): A(ex(p, make_ctx(rnd, None, de) if rnd.random() < .4 else {}, "anime_airing", scope="mine", fut="upcoming", src_date="utt"))
        for p in (["kommt heute ein Anime raus", "welche Anime kommen heute raus", "läuft heute was"] if de else ["does an anime come out today", "which anime come out today", "anything airing today"]):
            for _ in range(5): A(ex(p, {}, "anime_airing", scope="mine", fut="none", src_date="utt"))
        nxt = (["wann ist mein nächster Termin", "was ist mein nächster Termin", "was steht als Nächstes im Kalender", "nächster Termin bitte", "wann habe ich den nächsten Termin"] if de else ["when is my next appointment", "what is my next appointment", "what is next on my calendar", "next calendar event please"])
        for p in nxt:
            for _ in range(8): A(ex(p, make_ctx(rnd, None, de) if rnd.random() < .4 else {}, "calendar_query", fut="next", src_date="none"))
        ne = (["wann ist die nächste Klausur", "wann schreibe ich die nächste Arbeit", "nächste Klausur bitte"] if de else ["when is my next exam", "next exam please", "when is the next test"])
        for p in ne:
            for _ in range(6): A(ex(p, {}, "school_exams", fut="next", src_subject="none"))
    return out


def first_turn(rows, rnd):
    """The existing sentence banks (rounds, owner log, garbles): act = their label; most with no context, some with a random one (complete requests ignore the context)."""
    out = []
    for label, text, w, kind, lang in rows:
        h = {}
        if label.startswith("school_"): tt, brk, rel = tt_label(text); h.update(tt=tt, brk=brk, rel=rel)
        h.update(anime_heads(label, text)); h.update(src_labels(label, text)); h.update(more_labels(label, text))
        ctx = {} if rnd.random() < 0.55 else make_ctx(rnd, None, lang != "en")
        out.append(ex(text, ctx, label, w, "first", **h))
    return out
