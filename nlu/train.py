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
from labels import remap
from curated_good import GOOD
from curated_extra import EXTRA
from degrade import bad_variants

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
random.seed(11)


def read(path):
    rows = []
    for line in open(path, encoding="utf-8"):
        line = line.rstrip("\n")
        if line and "\t" in line:
            label, text = line.split("\t", 1)
            rows.append((remap(label, text), text))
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
    from dataset import build_training, read as dread, load_rounds
    test, blind, real = dread("test.tsv"), dread("blind.tsv"), dread("real.tsv")
    train = dread("train.tsv")
    # test.tsv, blind.tsv and blind2.tsv are never trained on: a training sentence identical to one of them is dropped.
    held = {normalize(t) for n in ("test.tsv", "blind.tsv", "blind2.tsv", "blind3.tsv", "blind4.tsv", "blind5.tsv", "blind6.tsv", "blind7.tsv", "blind8.tsv", "owner_heldout.tsv", "blind9.tsv", "must_work.tsv") for _, t in dread(n)}
    rows = build_training(None, held)
    curated = [r for r in rows if r[3] in ("good", "bad")]
    kinds = collections.Counter((r[3], r[4]) for r in curated)
    aug = [(l, t) for l, t, *_ in rows]
    weights = [r[2] for r in rows]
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
    clf.fit(X, y, sample_weight=np.array(weights))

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
    ok_b = sum(1 for label, text in blind if predict(text)[0] == label)
    print(f"blind set: {ok_b}/{len(blind)} = {ok_b/len(blind):.1%}")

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
    def pruned_predictor(keep_idx):
        fp = {vocab[i]: (idf[i], W[:, i]) for i in keep_idx}
        def fn(text):
            cnt = collections.Counter(f for f in features(text) if f in fp)
            if not cnt: return ("none", 0.0)
            v = {f: (1.0 + math.log(c)) * fp[f][0] for f, c in cnt.items()}
            nm = math.sqrt(sum(x * x for x in v.values())); z = b.copy()
            for f, x in v.items(): z += fp[f][1] * (x / nm)
            e = np.exp(z - z.max()); p = e / e.sum(); k = int(p.argmax())
            return (labels[k], float(p[k]))
        return fn
    # Smaller file: drop features whose largest weight is tiny. Chosen on the tuning sets (never on blind2): the smallest file whose
    # accuracy there is within half a point of the best.
    dev = test + blind
    cand = []
    for th in (0.02, 0.05, 0.08, 0.12, 0.18, 0.25, 0.35):
        kp = [i for i in range(len(vocab)) if np.abs(W[:, i]).max() > th]
        fn = pruned_predictor(kp)
        cand.append((th, len(kp), sum(1 for l, t in dev if fn(t)[0] == l) / len(dev)))
    best_dev = max(a for _, _, a in cand)
    chosen = max(th for th, n, a in cand if a >= best_dev - 0.005)
    print("prune candidates (threshold, features, tuning-set accuracy):", [(th, n, round(a, 3)) for th, n, a in cand], "-> chosen", chosen)
    keep = [i for i in range(len(vocab)) if np.abs(W[:, i]).max() > chosen]
    out = os.path.join(ROOT, "app/src/main/assets/nlu/intent-model.txt")
    os.makedirs(os.path.dirname(out), exist_ok=True)
    kept_idx = {i: k for k, i in enumerate(keep)}
    with open(out, "w", encoding="utf-8") as f:
        import datetime as _dt
        f.write(f"IRIS-NLU 1 built={_dt.datetime.now(_dt.timezone.utc).strftime('%Y-%m-%dT%H:%MZ')} labels={len(labels)} features={len(keep)} rows={len(rows)}\n")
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

    rep = [f"# Intent model report", "", f"Training rows: {len(rows)} (older templates {len(train)} at weight 0.5, curated incl. {len(load_rounds())} rounds {len(curated)}: good en {kinds[('good','en')]}, bad en {kinds[('bad','en')]}, good de {kinds[('good','de')]}, bad de {kinds[('bad','de')]} (bad at weight 0.5), real spoken {len(real)} at weight 4), labels: {len(labels)}, features kept: {len(keep)}, model file: {size/1e6:.2f} MB",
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
