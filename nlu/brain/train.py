#!/usr/bin/env python3
"""Trains the Iris network (multi-task fine-tuning of the pruned MiniLM) and evaluates it on the held-out sets. Usage: python train.py [epochs] [per_epoch_examples]"""
import os, sys, json, math, random, time, collections
import numpy as np, torch, torch.nn as nn, torch.nn.functional as F
sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__)))); sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from spec import HEADS, OPS
from tok import Unigram
from model import IrisBrain, encode
torch.set_num_threads(4); torch.manual_seed(7)
HERE = os.path.dirname(__file__)


def load():
    ex = [json.loads(l) for l in open(os.path.join(HERE, "build/train.jsonl"), encoding="utf-8")]
    acts = sorted({e["act"] for e in ex} | set(OPS) | {"none"})
    return ex, acts


def batchify(rows, tok, acts, ai, device="cpu"):
    enc = [encode(tok, r["ctx"], r["text"]) for r in rows]
    L = max(len(i) for i, _ in enc)
    ids = torch.full((len(rows), L), 1, dtype=torch.long); mask = torch.zeros((len(rows), L), dtype=torch.long); us = torch.zeros(len(rows), dtype=torch.long)
    for k, (i, u) in enumerate(enc): ids[k, :len(i)] = torch.tensor(i); mask[k, :len(i)] = 1; us[k] = u
    y = torch.tensor([ai[r["act"]] for r in rows])
    hy = {h: torch.tensor([HEADS[h].index(r["heads"][h]) if h in r["heads"] else -100 for r in rows]) for h in HEADS}
    w = torch.tensor([r.get("w", 1.0) for r in rows], dtype=torch.float)
    return ids, mask, us, y, hy, w


def evaluate(model, tok, acts, ai, rows, bs=64):
    model.eval(); out = []
    with torch.no_grad():
        for s in range(0, len(rows), bs):
            ids, mask, us, *_ = batchify(rows[s:s + bs], tok, acts, ai)
            a, hs = model(ids, mask, us)
            p = F.softmax(a, -1)
            for k in range(len(ids)):
                j = int(p[k].argmax()); out.append((acts[j], float(p[k, j]), {h: HEADS[h][int(hs[h][k].argmax())] for h in HEADS}))
    model.train(); return out


def ctx_from_old(s):
    """ctx_eval.tsv / followups use the old 'last=..;shown=..' strings."""
    d = dict(kv.split("=", 1) for kv in s.split(";") if "=" in kv) if s else {}
    c = {}
    if d.get("last"): c["last"] = d["last"]
    if d.get("shown"):
        c["shown"] = d["shown"]; c["titles"] = {"lesson": ["Mathematik", "Physik", "Deutsch", "Englisch"], "homework": ["Mathematik", "Deutsch"], "exam": ["Physik", "Chemie"], "event": ["Zahnarzt", "Meeting"], "anime": ["Frieren", "Dandadan"], "weather": ["Berlin"]}.get(d["shown"], [])
        c["focus"] = 1 if d.get("focus") == "one" else -1
    if d.get("choice"): c["expect"] = "choice"
    c["age"] = int(d.get("age", 0) or 0)
    return c if c.get("last") or c.get("shown") or c.get("expect") else {}


def main(epochs=3, per_epoch=30000):
    ex, acts = load(); ai = {a: i for i, a in enumerate(acts)}
    tok = Unigram.load(os.path.join(HERE, "base/pieces.json"))
    model = IrisBrain(len(tok.pieces), acts)
    print(sum(p.numel() for p in model.parameters()) / 1e6, "M params;", len(ex), "examples;", len(acts), "acts")
    scale = 1.0
    if os.environ.get("RESUME"):
        print(model.load_state_dict(torch.load(os.path.join(HERE, "build/brain.pt")), strict=False)); scale = float(os.environ.get("LR_SCALE", "0.6")); print("resumed, lr scale", scale)
    enc_params = list(model.enc.parameters()); other = [p for n, p in model.named_parameters() if not n.startswith("enc.")]
    opt = torch.optim.AdamW([{"params": enc_params, "lr": 6e-5 * scale}, {"params": other, "lr": 6e-4 * scale}], weight_decay=0.01)
    bs = 32; steps = epochs * (per_epoch // bs); sched = torch.optim.lr_scheduler.LambdaLR(opt, lambda s: min(1, s / 200) * max(0.05, 1 - s / steps))
    rnd = random.Random(3); step = 0; t0 = time.time(); model.train()
    for ep in range(epochs):
        sample = rnd.sample(ex, min(per_epoch, len(ex)))
        sample.sort(key=lambda r: len(r["text"]) + len(r["ctx"].get("titles", [])) * 6 + rnd.random() * 20)    # length-bucketed batches, shuffled order below
        batches = [sample[i:i + bs] for i in range(0, len(sample), bs)]; rnd.shuffle(batches); tot = 0.0
        for bi, rows in enumerate(batches):
            ids, mask, us, y, hy, w = batchify(rows, tok, acts, ai)
            if True:   # token dropout on the utterance: robustness to speech-to-text damage
                drop = (torch.rand(ids.shape) < 0.04) & (mask > 0) & (ids > 3) & (torch.arange(ids.shape[1])[None, :] >= us[:, None]); ids = ids.masked_fill(drop, 3)
            a, hs = model(ids, mask, us)
            loss = (F.cross_entropy(a, y, reduction="none") * w).mean()
            for h in HEADS:
                if (hy[h] >= 0).any(): loss = loss + 0.4 * F.cross_entropy(hs[h], hy[h], ignore_index=-100)
            opt.zero_grad(); loss.backward(); torch.nn.utils.clip_grad_norm_(model.parameters(), 1.0); opt.step(); sched.step(); step += 1; tot += float(loss)
            if bi % 100 == 0: print(f"ep {ep} batch {bi}/{len(batches)} loss {tot / (bi + 1):.3f} {time.time() - t0:.0f}s", flush=True)
        torch.save(model.state_dict(), os.path.join(HERE, "build/brain.pt"))
        print(f"epoch {ep} done {time.time() - t0:.0f}s", flush=True)
    json.dump({"acts": acts}, open(os.path.join(HERE, "build/acts.json"), "w"))


if __name__ == "__main__":
    main(int(sys.argv[1]) if len(sys.argv) > 1 else 3, int(sys.argv[2]) if len(sys.argv) > 2 else 30000)
