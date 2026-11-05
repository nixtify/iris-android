#!/usr/bin/env python3
"""Trains the small intent model, measures it on the hand-written test set and writes the app's model file.

Usage (NixOS):  nix-shell nlu/shell.nix --run "python nlu/train.py"
Writes: app/src/main/assets/nlu/intent-model.txt, app/src/test/resources/nlu/parity.tsv, nlu/report.md
"""
import collections, math, os, random, sys
import numpy as np
from scipy.sparse import csr_matrix
from sklearn.linear_model import LogisticRegression

sys.path.insert(0, os.path.dirname(__file__))
from featurize import features, normalize

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
random.seed(11)


def read(path):
    rows = []
    for line in open(path, encoding="utf-8"):
        line = line.rstrip("\n")
        if line and "\t" in line:
            label, text = line.split("\t", 1)
            rows.append((label, text))
    return rows


def noisy(text):
    """Speech-recognition style damage: dropped or doubled letters, glued words."""
    w = list(text)
    if len(w) < 6:
        return text
    i = random.randrange(1, len(w) - 1)
    r = random.random()
    if r < 0.4 and w[i] != " ":
        del w[i]
    elif r < 0.7 and w[i] != " ":
        w.insert(i, w[i])
    elif w[i] == " ":
        del w[i]
    return "".join(w)


def main():
    train = read(os.path.join(ROOT, "nlu/data/train.tsv"))
    test = read(os.path.join(ROOT, "nlu/data/test.tsv"))
    # Real sentences from the user's own logs (invented-free, only the spoken lines, never Iris's answers), weighted x4.
    real_path = os.path.join(ROOT, "nlu/data/real.tsv")
    real = read(real_path) if os.path.exists(real_path) else []
    train = train + real * 4
    aug = train + [(l, noisy(t)) for l, t in train]
    labels = sorted({l for l, _ in aug})
    lab_idx = {l: i for i, l in enumerate(labels)}

    docs = [features(t) for _, t in aug]
    df = collections.Counter()
    for d in docs:
        df.update(set(d))
    vocab = sorted(f for f, c in df.items() if c >= 2)
    idx = {f: i for i, f in enumerate(vocab)}
    n = len(docs)
    idf = np.array([math.log((1 + n) / (1 + df[f])) + 1.0 for f in vocab])

    def vec(feats):
        cnt = collections.Counter(f for f in feats if f in idx)
        if not cnt:
            return {}
        v = {idx[f]: (1.0 + math.log(c)) * idf[idx[f]] for f, c in cnt.items()}
        norm = math.sqrt(sum(x * x for x in v.values()))
        return {k: x / norm for k, x in v.items()}

    def matrix(rows_feats):
        data, ri, ci = [], [], []
        for r, feats in enumerate(rows_feats):
            for c, x in vec(feats).items():
                ri.append(r); ci.append(c); data.append(x)
        return csr_matrix((data, (ri, ci)), shape=(len(rows_feats), len(vocab)))

    X = matrix(docs)
    y = np.array([lab_idx[l] for l, _ in aug])
    clf = LogisticRegression(C=20.0, max_iter=2000)
    clf.fit(X, y)

    def predict(text):
        xv = matrix([features(text)])
        p = clf.predict_proba(xv)[0]
        order = np.argsort(-p)
        return labels[order[0]], float(p[order[0]]), float(p[order[0]] - p[order[1]]), p

    # --- honest test --------------------------------------------------------------
    wrong, ok = [], 0
    per = collections.defaultdict(lambda: [0, 0])
    for label, text in test:
        got, p, m, _ = predict(text)
        per[label][1] += 1
        if got == label:
            ok += 1; per[label][0] += 1
        else:
            wrong.append((label, got, round(p, 2), text))
    acc = ok / len(test)

    # --- threshold: how often a confident answer is right ----------------------------
    best = None
    for thr in (0.3, 0.4, 0.5, 0.6, 0.7, 0.8):
        acc_n = tot = 0
        for label, text in test:
            got, p, m, _ = predict(text)
            if p >= thr:
                tot += 1; acc_n += got == label
        cover = tot / len(test)
        prec = acc_n / tot if tot else 0
        print(f"threshold {thr}: answers {cover:.0%} of sentences, {prec:.1%} of those right")

    # --- export ---------------------------------------------------------------------
    W = clf.coef_            # classes x features
    b = clf.intercept_
    # prune features whose weights are all tiny
    keep = [i for i in range(len(vocab)) if np.abs(W[:, i]).max() > 0.02]
    out = os.path.join(ROOT, "app/src/main/assets/nlu/intent-model.txt")
    os.makedirs(os.path.dirname(out), exist_ok=True)
    kept_idx = {i: k for k, i in enumerate(keep)}
    with open(out, "w", encoding="utf-8") as f:
        f.write("IRIS-NLU 1\n")
        f.write(",".join(labels) + "\n")
        f.write(" ".join(f"{x:.5f}" for x in b) + "\n")
        for i in keep:
            f.write(vocab[i].replace("\t", " ") + "\t" + f"{idf[i]:.4f}" + "\t" + " ".join(f"{W[c, i]:.4f}" for c in range(len(labels))) + "\n")
    size = os.path.getsize(out)

    # The pruned model is what the app runs: measure that one, and write parity cases for the Kotlin test.
    feats_pruned = {vocab[i]: (idf[i], W[:, i]) for i in keep}

    def predict_pruned(text):
        cnt = collections.Counter(f for f in features(text) if f in feats_pruned)
        if not cnt:
            return None
        v = {f: (1.0 + math.log(c)) * feats_pruned[f][0] for f, c in cnt.items()}
        norm = math.sqrt(sum(x * x for x in v.values()))
        z = b.copy()
        for f, x in v.items():
            z += feats_pruned[f][1] * (x / norm)
        e = np.exp(z - z.max()); p = e / e.sum()
        o = np.argsort(-p)
        return labels[o[0]], float(p[o[0]]), float(p[o[0]] - p[o[1]])

    ok2 = sum(1 for l, t in test if (predict_pruned(t) or ("?",))[0] == l)
    parity = os.path.join(ROOT, "app/src/test/resources/nlu/parity.tsv")
    os.makedirs(os.path.dirname(parity), exist_ok=True)
    with open(parity, "w", encoding="utf-8") as f:
        for _, t in test[::5]:
            r = predict_pruned(t)
            if r:
                f.write(f"{t}\t{r[0]}\t{r[1]:.4f}\n")

    rep = [f"# Intent model report", "", f"Training rows: {len(train)} (+ {len(train)} noisy copies), labels: {len(labels)}, features kept: {len(keep)}, model file: {size/1e6:.2f} MB",
           f"Hand-written test set: {len(test)} sentences, accuracy {acc:.1%} (pruned model as shipped: {ok2/len(test):.1%})", "", "## Per intent (right / total)", ""]
    for l in labels:
        a, t = per[l]
        rep.append(f"- {l}: {a}/{t}" if t else f"- {l}: no test sentences")
    rep += ["", "## Wrong answers", ""] + [f"- expected {e}, got {g} ({p}): {t}" for e, g, p, t in wrong]
    open(os.path.join(ROOT, "nlu/report.md"), "w", encoding="utf-8").write("\n".join(rep) + "\n")
    print(f"test accuracy {acc:.1%} (shipped {ok2/len(test):.1%}), model {size/1e6:.2f} MB, features {len(keep)}")
    for w in wrong[:40]:
        print("  wrong:", w)


if __name__ == "__main__":
    main()
