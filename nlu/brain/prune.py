#!/usr/bin/env python3
"""Builds the pruned base model: 6 pretrained layers of paraphrase-multilingual-MiniLM-L12-v2, with the vocabulary cut to what German/English speech needs.
Writes brain-base/{pieces.json, embeddings.npy, layers (torch state dict), config}."""
import os, sys, json, re, collections
import numpy as np, torch
sys.path.insert(0, os.path.dirname(__file__))
from tok import Unigram, SPECIAL, norm

HF = os.environ.get("IRIS_HF", "/tmp/claude-0/-home-user/389879f9-5e83-5f82-9141-721a58247ca2/scratchpad/hf")
OUT = os.path.join(os.path.dirname(__file__), "base")
LAT = re.compile(r"^▁?[0-9A-Za-zÀ-ÿ'’\-.,;:!?()/%&+€$@#*=<>\"“”„]+$")


def main(extra_text_file):
    t = json.load(open(os.path.join(HF, "tokenizer.json"), encoding="utf-8"))
    full = [[p, s] for p, s in t["model"]["vocab"]]
    # 1. pieces the corpus uses (tokenised with the FULL vocabulary), 2. all single characters, 3. the most probable Latin pieces
    fullu = Unigram(full)
    used = collections.Counter()
    for line in open(extra_text_file, encoding="utf-8"):
        for pid in fullu.encode(line.strip()): used[pid] += 1
    keep = set(range(len(SPECIAL)))
    keep |= set(used)
    for i, (p, s) in enumerate(full):
        if i < 4: continue
        if len(p.lstrip("▁")) <= 1 and LAT.match(p): keep.add(i)
    latin = [(s, i) for i, (p, s) in enumerate(full) if i >= 4 and LAT.match(p)]
    for s, i in sorted(latin, reverse=True)[:30000]: keep.add(i)
    order = sorted(keep)
    pieces = [full[i] for i in order]
    for k in range(4): pieces[k] = [SPECIAL[k], 0.0]
    json.dump(pieces, open(os.path.join(OUT, "pieces.json"), "w", encoding="utf-8"), ensure_ascii=False)
    from safetensors.torch import load_file
    sd = load_file(os.path.join(HF, "model.safetensors"))
    emb = sd["embeddings.word_embeddings.weight"][order]
    new = {k: v for k, v in sd.items() if k != "embeddings.word_embeddings.weight"}
    new["embeddings.word_embeddings.weight"] = emb
    # keep the first 6 encoder layers
    new = {k: v for k, v in new.items() if not (k.startswith("encoder.layer.") and int(k.split(".")[2]) >= 6)}
    torch.save(new, os.path.join(OUT, "base.pt"))
    print(f"kept {len(pieces)} of {len(full)} pieces; embeddings {tuple(emb.shape)}; corpus pieces used {len(used)}")


if __name__ == "__main__":
    os.makedirs(OUT, exist_ok=True); main(sys.argv[1])
