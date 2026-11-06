"""Certification run: trains on everything (held-out sets excluded) and scores every held-out set and the must-work list.
Reports argmax accuracy, precision/coverage at the app's cutoff (0.60) and, for must_work.tsv, how many sentences are answered
correctly ABOVE the cutoff (the owner wants those to work offline). Usage: python nlu/certify.py"""
import sys, os
sys.path.insert(0, os.path.dirname(__file__))
from dataset import build_training, read
from core import Model
from featurize import normalize

CUT = 0.60
DEV = ["test.tsv", "blind.tsv", "blind2.tsv", "blind3.tsv", "blind4.tsv", "blind5.tsv", "blind6.tsv", "blind7.tsv", "blind8.tsv", "owner_heldout.tsv", "blind9.tsv"]
D = os.path.join(os.path.dirname(__file__), "data")
extra = sorted(f for f in os.listdir(D) if f.startswith("blind") and f.endswith(".tsv") and f not in DEV)  # newer sets, e.g. blind7.tsv
sets = DEV + extra + ["must_work.tsv"]
held = {normalize(t) for n in sets if os.path.exists(os.path.join(D, n)) for _, t in read(n)}
m = Model(build_training(None, held), C=20.0)
is_de = lambda t: any(w in t.lower().split() for w in ("ich", "mir", "mich", "wie", "was", "der", "die", "das", "und", "ist", "den", "mein", "meine", "bitte", "wann", "habe", "kannst", "du"))
print(f"{'set':14} {'n':>4} {'argmax':>7} {'answers@.6':>11} {'right@.6':>9}   de/en argmax")
tot = [0, 0, 0, 0]
for n in sets:
    if not os.path.exists(os.path.join(D, n)): continue
    d = read(n); p = m.predict([t for _, t in d])
    ok = [l == g for (l, _), (g, _) in zip(d, p)]
    a = [l == g for (l, _), (g, pr) in zip(d, p) if pr >= CUT]
    de = [o for (l, t), o in zip(d, ok) if is_de(t)]; en = [o for (l, t), o in zip(d, ok) if not is_de(t)]
    f = lambda x: f"{sum(x)/len(x):.0%}" if x else "-"
    print(f"{n:14} {len(d):>4} {sum(ok)/len(d):>7.1%} {len(a)/len(d):>11.0%} {sum(a)/max(1,len(a)):>9.1%}   {f(de)} / {f(en)}")
    if n == "must_work.tsv":
        miss = [(l, g, round(pr, 2), t) for (l, t), (g, pr) in zip(d, p) if g != l or pr < CUT]
        print(f"  must-work: {len(d)-len(miss)}/{len(d)} correct and >= {CUT}; failing:")
        for x in miss: print("   ", x)


# Follow-up fragments: the dialogue layer in the app handles these, so the network must be UNSURE (< cutoff) or pick an allowed label; a confident other label fails.
fu = os.path.join(D, "followups.tsv")
if os.path.exists(fu):
    rows = [l.rstrip("\n").split("\t") for l in open(fu, encoding="utf-8") if l.strip() and not l.startswith("#")]
    p = m.predict([r[0] for r in rows])
    bad = [(r[0], g, round(pr, 2), r[1]) for r, (g, pr) in zip(rows, p) if pr >= CUT and g not in r[1].split(",")]
    print(f"\nfollow-ups: {len(rows) - len(bad)}/{len(rows)} fine (unsure or an allowed label)")
    for b in bad: print("   CONFIDENT WRONG:", b)
