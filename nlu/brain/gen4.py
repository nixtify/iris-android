"""Training data for the four own features: reminders, lists, notes, timers. Everything is invented. The sentences are composed from parts (verbs, entries, list
names, times, politeness) and damaged the way speech recognition damages them; some come with a conversation context. New acts: list_add, list_read, list_remove,
list_check, reminder_create, note_add, note_read (timer_set is the existing act)."""
import os, sys, random, re
sys.path.insert(0, os.path.dirname(os.path.dirname(__file__)))
import gen
from degrade import bad_variants

ITEMS = ["Milch", "Brot", "Eier", "Käse", "Butter", "Äpfel", "Zelda", "Hund rausbringen", "Zahnarzt anrufen", "Wäsche", "16 Brötchen", "Nudeln", "Zahnpasta", "Kaffee", "Batterien", "Geschenk für Mama",
         "Klopapier", "Mario Kart", "Joghurt", "Bananen", "Blumen gießen", "Müll rausbringen", "Oma anrufen", "Paket abholen", "Auto waschen", "Tomaten", "Reis", "Shampoo", "Mathe lernen", "Tickets buchen"]
ITEMS_EN = ["milk", "bread", "eggs", "cheese", "butter", "apples", "walk the dog", "call the dentist", "laundry", "coffee", "batteries", "a gift for mom", "toilet paper", "yogurt", "bananas", "water the plants"]
LISTS = ["Einkaufsliste", "Einkaufszettel", "Liste Einkauf", "Spieleliste", "Liste Spiele", "Todo Liste", "Wunschliste", "Packliste", "Liste Kleidung", "Kleidungsliste", "meine Liste", "die Liste", "Liste Schule", "Liste Garten"]
LISTS_EN = ["shopping list", "my list", "the list", "todo list", "grocery list", "wish list"]
TIMES = ["morgen um 8 Uhr", "um 16:30 Uhr", "in 20 Minuten", "heute Abend um acht", "übermorgen um 14 Uhr", "am Freitag um 10 Uhr", "morgen früh", "jeden Tag um 8 Uhr", "um halb fünf", "in einer Stunde", "morgen um halb neun", "um 17 Uhr", "um sechzehn Uhr dreißig", "heute um 18:30", "um 7 Uhr", "in zwei Stunden"]
TIMES_EN = ["tomorrow at 8", "at 4:30 pm", "in 20 minutes", "tonight at eight", "in an hour", "on Friday at 10", "tomorrow morning", "every day at 8", "at half past four"]
POLITE = ["", "", "", "", "bitte ", "kannst du ", "könntest du bitte ", "hey iris ", "ähm ", "also ", "ja ", "okay ", "ich möchte dass du "]
POLITE_EN = ["", "", "", "please ", "can you ", "could you please ", "hey iris ", "uh ", "ok "]
NUM = ["fünf", "zehn", "fünfzehn", "zwanzig", "dreißig", "eine halbe", "45", "90", "3", "5", "10", "25", "1"]


def relabel(label, text):
    """Old rows that meant the own features under the old act names."""
    t = text.lower()
    if label == "tasks_create" and re.search(r"erinner|remind", t): return "reminder_create"
    if label == "tasks_list" and re.search(r"liste|list|todo", t): return "list_read"
    return label


def pick(rnd, xs): return xs[rnd.randrange(len(xs))]


def lst(rnd): return pick(rnd, LISTS)


def add_sentences(rnd):
    it, l, p = pick(rnd, ITEMS), lst(rnd), pick(rnd, POLITE)
    forms = [
        f"füge {it} zur {l} hinzu", f"füge {it} zu meiner {l} hinzu", f"setze {it} auf die {l}", f"setz {it} auf meine {l}", f"schreib {it} auf die {l}", f"schreibe {it} auf die {l}",
        f"pack {it} auf die {l}", f"packe {it} auf meinen Einkaufszettel", f"trag {it} in die {l} ein", f"tu {it} auf die {l}", f"nimm {it} auf die {l} auf", f"notiere {it} auf der {l}",
        f"{it} zur {l} hinzufügen", f"{it} auf die {l} setzen", f"{it} auf die {l}", f"{it} {l} hinzufügen", f"zur {l} hinzufügen {it}", f"setze auf die {l} {it}", f"füge der {l} {it} hinzu",
        f"auf der {l} fehlt noch {it}", f"auf meiner {l} fehlt {it}", f"vergiss nicht {it} auf die {l} zu setzen", f"ich brauche noch {it}", f"ich muss noch {it} kaufen", f"{it} fehlt noch auf der {l}",
        f"und noch {it} auf die {l}", f"dazu noch {it}", f"setze {it} auf die {l} bitte", f"füge {it} hinzu", f"ich möchte {it} auf die {l} setzen", f"erstelle einen neuen Eintrag", f"neuer Eintrag für {l}",
        f"füge einen Eintrag hinzu", f"ich möchte etwas auf die {l} setzen", f"setze etwas auf die {l}", f"füge zur {l} etwas hinzu", f"setze {it} und {pick(rnd, ITEMS)} auf die {l}",
        f"füge {it}, {pick(rnd, ITEMS)} und {pick(rnd, ITEMS)} zur {l} hinzu"]
    s = pick(rnd, forms)
    return (p + s).strip()


def add_en(rnd):
    it, l, p = pick(rnd, ITEMS_EN), pick(rnd, LISTS_EN), pick(rnd, POLITE_EN)
    return (p + pick(rnd, [f"add {it} to my {l}", f"add {it} to the {l}", f"put {it} on the {l}", f"put {it} on my {l}", f"write {it} on the {l}", f"i need {it}", f"i need to buy {it}", f"{it} on the {l}", f"new list entry", f"add an entry to the {l}"])).strip()


def read_sentences(rnd):
    l, p = lst(rnd), pick(rnd, POLITE)
    forms = [f"was steht auf der {l}", f"was steht auf meiner {l}", f"was steht alles auf der {l}", f"was steht denn auf der {l}", f"zeig mir meine {l}", f"zeig mir die {l}", f"lies mir die {l} vor",
             "was muss ich einkaufen", "was muss ich noch einkaufen", "was brauche ich noch zum einkaufen", "was fehlt noch", f"gib mir mal meine {l}", f"{l}", f"meine {l} bitte", f"habe ich noch was auf der {l}",
             f"was ist auf meiner {l}", f"was fehlt noch auf der {l}", f"sag mir was auf der {l} steht", "welche listen habe ich", "zeig meine listen", "und was steht noch drauf", f"lies meine {l} vor",
             f"was steht auf {l}", f"zeig {l}", "liste", "meine liste", "alle listen"]
    return (p + pick(rnd, forms)).strip()


def read_en(rnd):
    l, p = pick(rnd, LISTS_EN), pick(rnd, POLITE_EN)
    return (p + pick(rnd, [f"what's on my {l}", f"what is on the {l}", f"show my {l}", f"read me my {l}", f"read the {l}", "what do i need to buy", "what's still on the list", f"show me the {l}", "which lists do i have"])).strip()


def remove_sentences(rnd):
    it, l, p = pick(rnd, ITEMS), lst(rnd), pick(rnd, POLITE)
    forms = [f"lösche {it} von der {l}", f"lösche {it} aus der {l}", f"entferne {it} von der {l}", f"entferne {it} aus der {l}", f"streich {it} von der {l}", f"streiche {it} von meinem Einkaufszettel", f"nimm {it} von der {l}",
             f"{it} von der {l} löschen", f"{it} von der {l} entfernen", f"lösche {it}", f"streich {it}", f"entferne {it}", f"lösche die {it} von der {l}", f"lösche alle Einträge in der {l}", f"lösche alles auf der {l}",
             f"leere die {l}", f"lösche die {l}", f"alles von der {l} löschen", f"bitte lösche alle Einträge in der {l}", "lösche alle Einträge von heute", f"räume die {l} auf", f"lösche alle Einträge", f"leere meine {l}"]
    return (p + pick(rnd, forms)).strip()


def remove_en(rnd):
    it, l, p = pick(rnd, ITEMS_EN), pick(rnd, LISTS_EN), pick(rnd, POLITE_EN)
    return (p + pick(rnd, [f"remove {it} from my {l}", f"delete {it} from the {l}", f"take {it} off the {l}", f"clear my {l}", f"empty the {l}", f"delete everything on the {l}", f"delete {it}"])).strip()


def check_sentences(rnd):
    it, l, p = pick(rnd, ITEMS), lst(rnd), pick(rnd, POLITE)
    forms = [f"hake {it} ab", f"hacke {it} ab", f"hake {it} auf der {l} ab", f"hake {it} von der {l} ab", f"hake die {it} ab", f"{it} abhaken", f"{it} ist erledigt", f"{it} habe ich gekauft", f"ich habe {it} gekauft",
             f"ich habe die {it} gekauft, hake sie ab", f"die {it} ist gekauft", "hake alles ab", "alles abhaken", f"hake alle Einträge auf der {l} ab", f"hake die {l} ab", f"alles von der {l} abhaken", "hake alle Einträge von heute ab",
             f"hake alles auf der {l} ab", f"hake, bitte, alles auf der {l} ab", f"{it} ist schon erledigt", f"markiere {it} als erledigt", f"setze {it} auf erledigt", "ich habe meine Hausaufgaben schon erledigt, hake sie ab", f"{it} gemacht"]
    return (p + pick(rnd, forms)).strip()


def check_en(rnd):
    it, p = pick(rnd, ITEMS_EN), pick(rnd, POLITE_EN)
    return (p + pick(rnd, [f"tick off {it}", f"check off {it}", f"check off {it} on the list", f"i bought {it}", f"i got {it}", f"mark {it} as done", f"cross off {it}", "tick everything off", f"{it} is done"])).strip()


def reminder_sentences(rnd):
    it, t, p = pick(rnd, ITEMS), pick(rnd, TIMES), pick(rnd, POLITE)
    forms = [f"erinnere mich {t} an {it}", f"erinnere mich an {it} {t}", f"erinner mich {t} daran dass ich {it} muss", f"erinnere mich {t} daran {it}", f"stelle mir eine erinnerung für {t} {it} ein", f"erstelle eine erinnerung für {t} {it}",
             f"erstelle mir eine aufgabe {t} {it}", f"erinnerung {it} {t}", f"erinnerung {t}: {it}", f"kannst du mich {t} an {it} erinnern", f"sag mir {t} bescheid dass ich {it} muss", f"vergiss nicht {it} {t}",
             f"ich möchte {t} an {it} erinnert werden", f"ich muss {t} {it}, sag mir bescheid", "erstelle eine erinnerung", "neue erinnerung", "erinnere mich", "erstelle eine aufgabe", "eine erinnerung bitte", "erinnerung",
             f"erinner mich dran {it}", f"mach mir eine erinnerung für {t} {it}", f"setze eine erinnerung für {t}: {it}", f"erinnere mich {t}", "füge eine erinnerung hinzu", f"erinner mich bitte {t} an {it}", f"weck mich nicht, erinnere mich {t} an {it}"]
    return (p + pick(rnd, forms)).strip()


def reminder_en(rnd):
    it, t, p = pick(rnd, ITEMS_EN), pick(rnd, TIMES_EN), pick(rnd, POLITE_EN)
    return (p + pick(rnd, [f"remind me {t} to {it}", f"remind me to {it} {t}", "create a reminder", "set a reminder", f"set a reminder for {t} to {it}", f"don't let me forget {it}", f"remind me about {it} {t}", "new reminder", "remind me"])).strip()


def note_sentences(rnd):
    it, p = pick(rnd, ITEMS), pick(rnd, POLITE)
    forms = [f"notiere {it}", f"notiere dir {it}", f"notiz {it}", f"notiz: {it}", f"füge zu meinen notizen hinzu {it}", f"füge {it} zu meinen notizen hinzu", f"schreib in meine notizen {it}", f"schreibe {it} in meine notizen",
             f"mach eine notiz {it}", f"leg eine notiz an {it}", f"schreib das auf {it}", f"schreib auf {it}", f"schreib dir auf {it}", "neue notiz", "erstelle eine notiz", "mach eine neue notiz", "ich möchte etwas notieren",
             "ich will mir was aufschreiben", "ich will etwas notieren", f"speichere die notiz {it}", "füge eine notiz hinzu", "eine notiz bitte", "notiz", f"setze {it} auf meine notizen", "ich möchte eine notiz machen", f"notier {it}"]
    return (p + pick(rnd, forms)).strip()


def note_en(rnd):
    it, p = pick(rnd, ITEMS_EN), pick(rnd, POLITE_EN)
    return (p + pick(rnd, [f"take a note {it}", f"note {it}", f"write this down {it}", "new note", "create a note", f"add {it} to my notes", f"write {it} in my notes", "i want to write something down"])).strip()


def note_read_sentences(rnd):
    p = pick(rnd, POLITE)
    return (p + pick(rnd, ["zeig meine notizen", "zeig mir meine notizen", "lies mir meine notizen vor", "was steht in meinen notizen", "welche notizen habe ich", "was habe ich mir notiert", "ich möchte meine notizen sehen",
                           "zeig mir was ich notiert habe", "meine notizen", "notizen anzeigen", "ich will meine notizen lesen", "was habe ich aufgeschrieben", "zeig mir meine notizen an"])).strip()


def note_read_en(rnd):
    return (pick(rnd, POLITE_EN) + pick(rnd, ["show my notes", "read my notes", "what notes do i have", "what did i write down", "show me my notes", "read me my notes"])).strip()


def timer_sentences(rnd):
    n, p = pick(rnd, NUM), pick(rnd, POLITE)
    unit = pick(rnd, ["minuten", "minuten", "min", "sekunden", "stunden"]); name = pick(rnd, ["Nudeln", "Eier", "Tee", "Pizza", "Wäsche", "Training", "Kuchen"])
    forms = [f"timer für {n} {unit}", f"stell nen timer auf {n} {unit}", f"mach mir einen zeitgeber für {n} {unit}", f"timer {name} {n} {unit}", f"timer für {name} {n} {unit}", "erstelle einen timer", "timer", f"timer auf {n} min",
             f"einen timer für {n} {unit} stellen", f"stelle den timer auf {n} {unit}", f"ein timer für {n} {unit}", f"setze einen timer auf {n} {unit}", f"starte einen timer für {n} {unit}", f"timer {n} {unit}",
             "neuer timer", "stelle einen timer", "ich brauche einen timer", f"timer bis 17 uhr", f"timer für eine halbe stunde", "timer anderthalb stunden", f"kannst du einen timer von {n} {unit} stellen"]
    return (p + pick(rnd, forms)).strip()


def timer_en(rnd):
    n = pick(rnd, ["five", "ten", "twenty", "30", "15", "3"])
    return (pick(rnd, POLITE_EN) + pick(rnd, [f"set a timer for {n} minutes", f"start a {n} minute timer", f"timer for {n} minutes", "set a timer", "new timer", f"timer for pasta {n} minutes", f"put a timer on for {n} minutes"])).strip()


# act -> (German generator, English generator, how many German, how many English)
SPEC = {
    "list_add": (add_sentences, add_en, 520, 70), "list_read": (read_sentences, read_en, 380, 60), "list_remove": (remove_sentences, remove_en, 340, 50), "list_check": (check_sentences, check_en, 340, 50),
    "reminder_create": (reminder_sentences, reminder_en, 560, 80), "note_add": (note_sentences, note_en, 380, 60), "note_read": (note_read_sentences, note_read_en, 110, 40), "timer_set": (timer_sentences, timer_en, 260, 50),
}


def rows(rnd):
    out = []
    for act, (gde, gen_en, nde, nen) in SPEC.items():
        good = list({gde(rnd) for _ in range(nde)}) + list({gen_en(rnd) for _ in range(nen)})
        bad = bad_variants(good, len(good), rnd.randrange(10**6))
        for text, w in [(g, 1.6) for g in good] + [(b, 1.2) for b in bad]:
            ctx = {} if rnd.random() < 0.6 else gen.make_ctx(rnd, None, True)
            out.append(gen.ex(text, ctx, act, w, "own"))
    return out
