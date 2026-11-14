#!/usr/bin/env python3
"""Honest evaluation of the trained network on the held-out sets (never trained on). Plain sets are asked with an EMPTY context, ctx_eval.tsv with its context."""
import os, sys, json, torch, collections
sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__)))); sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from spec import HEADS
from tok import Unigram
from model import IrisBrain
from train import evaluate, ctx_from_old
from dataset import read as _read
import gen4


def read(name): return [(gen4.relabel(l, t), t) for l, t in _read(name)]

HERE = os.path.dirname(__file__); D = os.path.join(os.path.dirname(HERE), "data")
CUT = float(os.environ.get("CUT", "0.6"))


def load_model():
    acts = json.load(open(os.path.join(HERE, "build/acts.json")))["acts"]; ai = {a: i for i, a in enumerate(acts)}
    tok = Unigram.load(os.path.join(HERE, "base/pieces.json"))
    m = IrisBrain(len(tok.pieces), acts, pretrained=False); m.load_state_dict(torch.load(os.path.join(HERE, "build/brain.pt"))); m.eval()
    return m, tok, acts, ai


class OrtModel:
    """The shipped int8 file, run through ONNX Runtime: what the app computes (up to platform rounding)."""
    def __init__(self, acts):
        import onnxruntime as ort, numpy as np
        self.s = ort.InferenceSession(os.path.join(os.path.dirname(HERE), "..", "app/src/main/assets/brain/brain.onnx"), providers=["CPUExecutionProvider"]); self.acts = acts
        self.off = {}; o = len(acts); self.off["act"] = (0, len(acts))
        for k, v in HEADS.items(): self.off[k] = (o, o + len(v)); o += len(v)
    def eval(self): return self
    def train(self): return self
    def __call__(self, ids, mask, us):
        import numpy as np
        lg = torch.tensor(self.s.run(None, {"ids": ids.numpy(), "mask": mask.numpy(), "ustart": us.numpy()})[0])
        return lg[:, :len(self.acts)], {k: lg[:, a:b] for k, (a, b) in self.off.items() if k != "act"}


SETS = ["test.tsv", "blind.tsv", "blind2.tsv", "blind3.tsv", "blind4.tsv", "blind5.tsv", "blind6.tsv", "blind7.tsv", "blind8.tsv", "blind9.tsv", "must_work.tsv", "blind10.tsv", "blind11.tsv", "blind_own.tsv"]


def main():
    scores = {}
    m, tok, acts, ai = load_model()
    if os.environ.get("ONNX"): m = OrtModel(acts); print("evaluating the shipped int8 ONNX file")
    print(f"{'set':18} {'n':>4} {'argmax':>7} {'answers@'+str(CUT):>11} {'right@'+str(CUT):>10}")
    for name in SETS:
        rows = read(name)
        if not rows: continue
        res = evaluate(m, tok, acts, ai, [{"ctx": {}, "text": t, "act": l, "heads": {}} for l, t in rows])
        ok = [r[0] == l for (l, _), r in zip(rows, res)]; conf = [(r[0] == l) for (l, _), r in zip(rows, res) if r[1] >= CUT]
        print(f"{name:18} {len(rows):>4} {sum(ok)/len(rows):>7.1%} {len(conf)/len(rows):>11.0%} {sum(conf)/max(1,len(conf)):>10.1%}")
        scores[name] = {"n": len(rows), "argmax": sum(ok) / len(rows), "right": sum(conf) / max(1, len(conf))}
    # context cases
    rows = [l.rstrip("\n").split("\t") for l in open(os.path.join(D, "ctx_eval.tsv"), encoding="utf-8") if l.strip() and not l.startswith("#")]
    exp = {"ctx_list": "op_list", "ctx_pick": "op_pick", "ctx_again": "op_repeat", "ctx_say_again": "op_say_again", "ctx_change": "op_revise"}
    cases = [{"ctx": ctx_from_old(r[0]), "text": r[1], "act": exp.get(r[2], r[2]), "heads": {}} for r in rows]
    res = evaluate(m, tok, acts, ai, cases)
    ok = nav = attr = nl = 0
    for r, c, (a, p, hs) in zip(rows, cases, res):
        want = exp.get(r[2], r[2]); good = a == want and p >= CUT; ok += good
        if r[2] == "ctx_list":
            nl += 1; nav += hs["nav"] == r[3]; attr += hs["attr"] == r[4]
        if not good or (r[2] == "ctx_list" and (hs["nav"] != r[3] or hs["attr"] != r[4])): print("   CTX MISS:", r[1], "->", a, round(p, 2), hs["nav"], hs["attr"], "| expected", want, r[3:])
    print(f"context cases: {ok}/{len(rows)}; list navigation {nav}/{nl}, attribute {attr}/{nl}")
    scores["ctx"] = {"n": len(rows), "argmax": ok / len(rows), "right": ok / len(rows)}
    # follow-up fragments without any context: must not be confidently wrong
    fu = [l.rstrip("\n").split("\t") for l in open(os.path.join(D, "followups.tsv"), encoding="utf-8") if l.strip() and not l.startswith("#")]
    res = evaluate(m, tok, acts, ai, [{"ctx": {}, "text": r[0], "act": "none", "heads": {}} for r in fu])
    bad = [(r[0], a, round(p, 2)) for r, (a, p, _) in zip(fu, res) if p >= CUT and a not in r[1].split(",")]
    print(f"follow-up fragments without context: {len(fu) - len(bad)}/{len(fu)} fine"); [print("   CONFIDENT WRONG:", b) for b in bad]
    scores["followups"] = {"n": len(fu), "argmax": (len(fu) - len(bad)) / len(fu), "right": (len(fu) - len(bad)) / len(fu)}
    return scores


if __name__ == "__main__":
    main()
