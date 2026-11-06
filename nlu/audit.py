"""Label audit: finds training rows whose label the rest of the data disagrees with (likely wrong label or a sentence that
means two things). Run before retraining; fix or drop the rows listed in nlu/audit_report.md. 5-fold cross validation."""
import sys, os, zlib, collections
sys.path.insert(0, os.path.dirname(__file__))
from dataset import build_training, read
from core import Model
from featurize import normalize

HELD = ("test.tsv", "blind.tsv", "blind2.tsv", "blind3.tsv", "blind4.tsv", "blind5.tsv", "blind6.tsv", "blind7.tsv", "blind8.tsv", "owner_heldout.tsv", "blind9.tsv")
held = {normalize(t) for n in HELD if os.path.exists(os.path.join(os.path.dirname(__file__), "data", n)) for _, t in read(n)}
rows = build_training(None, held)
good = [r for r in rows if r[3] in ("good", "real", "template") or r[2] >= 0.9]
FOLDS = 5
fold = lambda r: zlib.crc32(normalize(r[1]).encode()) % FOLDS
flagged = []
for k in range(FOLDS):
    train = [r for r in rows if fold(r) != k]
    test = [r for r in good if fold(r) == k]
    m = Model(train, C=20.0)
    for r, (g, p) in zip(test, m.predict([r[1] for r in test])):
        if g != r[0] and p >= 0.7: flagged.append((r[0], g, round(p, 2), r[1]))
flagged.sort(key=lambda x: (x[0], -x[2]))
by = collections.Counter(f"{a} -> {b}" for a, b, _, _ in flagged)
with open(os.path.join(os.path.dirname(__file__), "audit_report.md"), "w") as f:
    f.write(f"# Label audit\n\n{len(flagged)} of {len(good)} good rows are labelled differently from what the rest of the data says (p >= 0.7).\n\n## Pairs\n")
    for k, c in by.most_common(25): f.write(f"- {k}: {c}\n")
    f.write("\n## Rows (label -> model says, p | sentence)\n")
    for a, b, p, t in flagged[:400]: f.write(f"- {a} -> {b} {p} | {t}\n")
print(len(flagged), "of", len(good)); print(by.most_common(12))
