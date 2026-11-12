"""Makes 'bad' variants of good sentences: what speech recognition and tired speakers really produce.
Seeded and reproducible. Operations: dropped/doubled/swapped letters, glued or split words, dropped articles and auxiliaries,
adjacent word swap, filler words, word repeat, truncated end, known confusions (flashlight -> flash light, timer -> time are),
and a little German/English mixing."""
import random, re

CONFUSE = [("flashlight", "flash light"), ("timer", "time are"), ("timetable", "time table"), ("room", "groom"), ("lesson", "lessen"),
           ("off", "of"), ("alarm", "a larm"), ("weather", "whether"), ("tomorrow", "to morrow"), ("calendar", "calender"),
           ("homework", "home work"), ("anime", "any may"), ("next", "text"), ("Wetter", "Wetta"), ("morgen", "morgan"),
           ("Stundenplan", "Stunden Plan"), ("Taschenlampe", "Taschen Lampe"), ("Kalender", "Kallender"), ("Wecker", "Wäcker"),
           ("nächste", "nächste"), ("heute", "heut"), ("Hausaufgaben", "Haus aufgaben"), ("Raum", "Rahm"), ("bitte", "bitte")]
MIX = [("tomorrow", "morgen"), ("today", "heute"), ("tomorrow", "tomorow"), ("morgen", "tomorrow"), ("heute", "today"),
       ("next", "nächste"), ("my", "mein"), ("mein", "my")]
FILLERS = ["uh", "um", "äh", "ähm", "also", "hey", "ok", "so"]
ARTICLES = {"the", "a", "an", "der", "die", "das", "den", "dem", "einen", "ein", "eine", "my", "mein", "meinen", "meine"}
AUX = {"do", "does", "is", "are", "can", "could", "will", "would", "kannst", "könntest", "du", "bitte", "please"}


def _letters(s, rnd):
    w = list(s)
    idxs = [i for i, c in enumerate(w) if c.isalpha()]
    if len(idxs) < 4:
        return s
    i = rnd.choice(idxs)
    r = rnd.random()
    if r < 0.35: del w[i]
    elif r < 0.6: w.insert(i, w[i])
    elif r < 0.85 and i + 1 < len(w) and w[i + 1].isalpha(): w[i], w[i + 1] = w[i + 1], w[i]
    else: w[i] = rnd.choice("aeiounrst")
    return "".join(w)


def degrade(s, rnd):
    ops = rnd.sample(["letters", "glue", "split", "article", "aux", "swap", "filler", "repeat", "truncate", "confuse", "mix", "lower"], rnd.choice([1, 2, 2, 3]))
    out = s
    for op in ops:
        words = out.split()
        if op == "letters": out = _letters(out, rnd)
        elif op == "glue" and len(words) > 2:
            i = rnd.randrange(len(words) - 1); words[i:i + 2] = [words[i] + words[i + 1]]; out = " ".join(words)
        elif op == "split" and any(len(w) > 7 for w in words):
            i = rnd.choice([k for k, w in enumerate(words) if len(w) > 7]); w = words[i]; c = rnd.randrange(3, len(w) - 2); words[i:i + 1] = [w[:c], w[c:]]; out = " ".join(words)
        elif op == "article": out = " ".join(w for w in words if w.lower() not in ARTICLES) or out
        elif op == "aux": out = " ".join(w for w in words if w.lower() not in AUX) or out
        elif op == "swap" and len(words) > 2:
            i = rnd.randrange(len(words) - 1); words[i], words[i + 1] = words[i + 1], words[i]; out = " ".join(words)
        elif op == "filler": out = rnd.choice(FILLERS) + " " + out if rnd.random() < 0.6 else out + " " + rnd.choice(FILLERS)
        elif op == "repeat" and words:
            i = rnd.randrange(len(words)); words.insert(i, words[i]); out = " ".join(words)
        elif op == "truncate" and len(words) > 3: out = " ".join(words[:-1])
        elif op == "confuse":
            pairs = [(a, b) for a, b in CONFUSE if re.search(r"\b" + re.escape(a) + r"\b", out, re.I) and a != b]
            if pairs:
                a, b = rnd.choice(pairs); out = re.sub(r"\b" + re.escape(a) + r"\b", b, out, count=1, flags=re.I)
        elif op == "mix":
            pairs = [(a, b) for a, b in MIX if re.search(r"\b" + re.escape(a) + r"\b", out, re.I)]
            if pairs:
                a, b = rnd.choice(pairs); out = re.sub(r"\b" + re.escape(a) + r"\b", b, out, count=1, flags=re.I)
        elif op == "lower": out = out.lower()
    return out.strip()


def bad_variants(good, n, seed):
    """n distinct damaged sentences from a list of good ones (never identical to a good one)."""
    rnd = random.Random(seed)
    seen, out, tries = set(g.lower() for g in good), [], 0
    while len(out) < n and tries < n * 60:
        tries += 1
        v = degrade(rnd.choice(good), rnd)
        if v.lower() not in seen and len(v) >= 3:
            seen.add(v.lower()); out.append(v)
    return out
