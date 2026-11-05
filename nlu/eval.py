#!/usr/bin/env python3
"""Scores the shipped model file (what the app runs) on a tsv of 'label<TAB>sentence' lines. Usage: python nlu/eval.py nlu/data/blind.tsv"""
import collections, math, os, sys
import numpy as np
sys.path.insert(0, os.path.dirname(__file__))
from featurize import features
from labels import remap
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))

def load(path):
    lines = open(path, encoding="utf-8").read().split("\n")
    labels = lines[1].split(",")
    b = np.array([float(x) for x in lines[2].split()])
    feats = {}
    for ln in lines[3:]:
        if ln:
            f, idf, w = ln.split("\t")
            feats[f] = (float(idf), np.array([float(x) for x in w.split()]))
    return labels, b, feats

def predict(model, text):
    labels, b, feats = model
    cnt = collections.Counter(f for f in features(text) if f in feats)
    if not cnt:
        return "none", 0.0, 0.0
    v = {f: (1.0 + math.log(c)) * feats[f][0] for f, c in cnt.items()}
    norm = math.sqrt(sum(x * x for x in v.values()))
    z = b.copy()
    for f, x in v.items():
        z += feats[f][1] * (x / norm)
    e = np.exp(z - z.max()); p = e / e.sum(); o = np.argsort(-p)
    return labels[o[0]], float(p[o[0]]), float(p[o[0]] - p[o[1]])

if __name__ == "__main__":
    model = load(os.path.join(ROOT, "app/src/main/assets/nlu/intent-model.txt"))
    rows = [(remap(a, b), b) for a, b in (l.rstrip("\n").split("\t", 1) for l in open(sys.argv[1], encoding="utf-8") if "\t" in l)]
    ok = 0; wrong = []
    res = []
    for label, text in rows:
        got, p, m = predict(model, text)
        res.append((label, got, p))
        if got == label: ok += 1
        else: wrong.append((label, got, round(p, 2), text))
    print(f"{sys.argv[1]}: {ok}/{len(rows)} = {ok/len(rows):.1%}")
    for thr in (0.4, 0.5, 0.6, 0.7):
        sel = [(l, g) for l, g, p in res if p >= thr]
        print(f"  threshold {thr}: answers {len(sel)/len(rows):.0%}, {sum(1 for l, g in sel if l == g)/max(1,len(sel)):.1%} right")
    for w in wrong: print("  wrong:", w)
