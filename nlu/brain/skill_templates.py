"""Training sentences from the skills themselves.

Every skill of the Rust core (core/crates/iris-skills/data/<skill>/) says in its language files, under
[training], which sentences mean which of its intents, with {placeholders}. The manifest says which act
(the label of the trained network) an intent means. This module fills the placeholders and returns rows
for build_data.py, so a new skill or a new language brings its own training data and nothing is written
here per skill. Placeholders: item, list, when, title, duration, name, text, day.
"""
import os, re, sys, tomllib
sys.path.insert(0, os.path.dirname(os.path.dirname(__file__)))
import gen
from degrade import bad_variants

DEFAULT_DIR = os.path.join(os.path.dirname(__file__), "..", "..", "core", "crates", "iris-skills", "data")

FILLS = {
    "de": {
        "item": ["Milch", "Brot", "Eier", "Käse", "Butter", "Äpfel", "Zelda", "Nudeln", "Kaffee", "Joghurt", "Bananen", "Mario Kart", "Zahnpasta"],
        "list": ["einkaufs", "spiele", "arbeits", "wunsch", "pack", "todo"],
        "when": ["morgen um 8 Uhr", "um 16:30 Uhr", "in 20 Minuten", "heute Abend um acht", "am Freitag um 10 Uhr", "übermorgen um 14 Uhr", "in einer halben Stunde"],
        "title": ["den Zahnarzt", "Oma anrufen", "die Wäsche", "den Hund rausbringen", "den Müll rausbringen", "ein Paket abholen"],
        "duration": ["5 Minuten", "10 Minuten", "zwanzig Minuten", "eine halbe Stunde", "45 Minuten", "1 Stunde 30 Minuten"],
        "name": ["Nudel", "Pizza", "Eier", "Tee", "Wäsche"],
        "text": ["Milch kaufen", "Wlan Passwort", "Oma hat Geburtstag", "Zahnarzt anrufen", "Blumen gießen"],
        "day": ["heute", "morgen", "übermorgen", "am Freitag"],
    },
    "en": {
        "item": ["milk", "bread", "eggs", "cheese", "butter", "apples", "coffee", "bananas", "batteries"],
        "list": ["shopping", "grocery", "work", "wish", "todo"],
        "when": ["tomorrow at 8", "at 4:30 pm", "in 20 minutes", "tonight at eight", "on Friday at 10", "in an hour"],
        "title": ["call the dentist", "walk the dog", "do the laundry", "take out the trash", "pick up the parcel"],
        "duration": ["5 minutes", "10 minutes", "twenty minutes", "half an hour", "45 minutes"],
        "name": ["pasta", "pizza", "eggs", "tea", "laundry"],
        "text": ["buy milk", "wifi password", "mom's birthday", "call the dentist"],
        "day": ["today", "tomorrow", "Friday"],
    },
}


def load(skills_dir=DEFAULT_DIR):
    """(act, language, template) for every training template of every skill."""
    out = []
    if not os.path.isdir(skills_dir): return out
    for skill in sorted(os.listdir(skills_dir)):
        base = os.path.join(skills_dir, skill)
        mf = os.path.join(base, "skill.toml")
        if not os.path.isfile(mf): continue
        manifest = tomllib.load(open(mf, "rb"))
        acts = {i["id"]: i.get("acts", []) for i in manifest.get("intent", [])}
        for lang in FILLS:
            lf = os.path.join(base, f"{lang}.toml")
            if not os.path.isfile(lf): continue
            for intent, templates in tomllib.load(open(lf, "rb")).get("training", {}).items():
                for act in acts.get(intent, [])[:1]:
                    out += [(act, lang, t) for t in templates]
    return out


def fill(template, lang, rnd):
    def sub(m):
        key = m.group(1)
        if key not in FILLS[lang]: raise KeyError(f"unknown placeholder {{{key}}} in {template!r}")
        return rnd.choice(FILLS[lang][key])
    return re.sub(r"\{(\w+)\}", sub, template)


def rows(rnd, skills_dir=DEFAULT_DIR, per_template=30):
    out = []
    for act, lang, template in load(skills_dir):
        good = list({fill(template, lang, rnd) for _ in range(per_template)})
        bad = bad_variants(good, len(good), rnd.randrange(10**6))
        for text, w in [(g, 1.4) for g in good] + [(b, 1.1) for b in bad]:
            ctx = {} if rnd.random() < 0.6 else gen.make_ctx(rnd, None, True)
            out.append(gen.ex(text, ctx, act, w, "skill"))
    return out


if __name__ == "__main__":
    import collections, random, json
    t = load(sys.argv[1] if len(sys.argv) > 1 else DEFAULT_DIR)
    acts = json.load(open(os.path.join(os.path.dirname(__file__), "build", "acts.json")))["acts"] if os.path.exists(os.path.join(os.path.dirname(__file__), "build", "acts.json")) else None
    unknown = sorted({a for a, _, _ in t if acts and a not in acts})
    print(len(t), "templates;", collections.Counter(a for a, _, _ in t).most_common())
    if unknown: sys.exit(f"acts the network does not know: {unknown}")
    r = rows(random.Random(1))
    print(len(r), "rows; sample:", [(e["act"], e["text"]) for e in r[:3]])
