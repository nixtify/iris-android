#!/usr/bin/env python3
"""Exports the trained network for the app: ONNX (int8), the tokenizer table, meta.txt (label sets and output offsets) and golden vectors for the Kotlin parity test.
Writes app/src/main/assets/brain/{brain.onnx, meta.txt, pieces.tsv} and app/src/test/resources/brain/golden.tsv."""
import os, sys, json, torch, numpy as np
sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__)))); sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from spec import HEADS
from tok import Unigram
from model import IrisBrain, Flat, encode
HERE = os.path.dirname(__file__); ROOT = os.path.dirname(os.path.dirname(HERE))
ASSETS = os.path.join(ROOT, "core/models/brain")  # the network lives in the core repository; the app copies it at build time; GOLD = os.path.join(ROOT, "app/src/test/resources/brain")


def main():
    acts = json.load(open(os.path.join(HERE, "build/acts.json")))["acts"]
    tok = Unigram.load(os.path.join(HERE, "base/pieces.json"))
    m = IrisBrain(len(tok.pieces), acts, pretrained=False); m.load_state_dict(torch.load(os.path.join(HERE, "build/brain.pt"))); m.eval()
    flat = Flat(m).eval()
    os.makedirs(ASSETS, exist_ok=True); os.makedirs(GOLD, exist_ok=True)
    ids = torch.randint(4, 1000, (2, 20)); mask = torch.ones_like(ids); us = torch.tensor([8, 10])
    fp = os.path.join(HERE, "build/brain-fp32.onnx")
    torch.onnx.export(flat, (ids, mask, us), fp, input_names=["ids", "mask", "ustart"], output_names=["logits"], dynamic_axes={"ids": {0: "b", 1: "t"}, "mask": {0: "b", 1: "t"}, "ustart": {0: "b"}, "logits": {0: "b"}}, opset_version=17, dynamo=False)
    from onnxruntime.quantization import quantize_dynamic, QuantType
    out = os.path.join(ASSETS, "brain.onnx")
    quantize_dynamic(fp, out, weight_type=QuantType.QInt8, per_channel=True)
    sizes = [len(acts)] + [len(v) for v in HEADS.values()]
    names = ["act"] + list(HEADS); off = np.cumsum([0] + sizes).tolist()
    with open(os.path.join(ASSETS, "meta.txt"), "w", encoding="utf-8") as f:     # plain lines, no JSON library needed in the app
        f.write("act:0:" + ",".join(acts) + "\n")
        for k, v in HEADS.items(): f.write(f"{k}:{dict(zip(names, off[:-1]))[k]}:" + ",".join(v) + "\n")
        f.write(f"total:{off[-1]}\n")
        import datetime; f.write(f"built:{datetime.date.today().isoformat()}\n")
    with open(os.path.join(ASSETS, "pieces.tsv"), "w", encoding="utf-8") as f:
        for p, s in tok.pieces: f.write(f"{p}\t{s}\n")
    # golden: texts + contexts -> token ids and logits of the int8 model (the app must reproduce the ids exactly and the logits closely)
    import onnxruntime as ort
    sess = ort.InferenceSession(out, providers=["CPUExecutionProvider"])
    cases = [({}, "wie wird das wetter morgen"), ({}, "Flashlight off"), ({"last": "flashlight_on", "age": 0}, "und wieder aus"),
             ({"last": "school_next_lesson", "shown": "lesson", "titles": ["Mathematik", "Physik", "Deutsch"], "focus": 0, "has": ["date"], "age": 0}, "und welcher Raum danach"),
             ({"last": "call", "expect": "choice", "shown": "", "age": 0}, "die zweite"), ({}, "Oi mama"), ({}, "Schön, dass es geklappt hat, ÄÖÜ ß")]
    gold = []
    for ctx, text in cases:
        i, u = encode(tok, ctx, text)
        lg = sess.run(None, {"ids": np.array([i], dtype=np.int64), "mask": np.ones((1, len(i)), dtype=np.int64), "ustart": np.array([u], dtype=np.int64)})[0][0]
        gold.append({"ctx": ctx, "text": text, "ids": i, "ustart": u, "logits": [round(float(x), 4) for x in lg]})
    def ctx_line(c):
        return ";".join(f"{k}={'|'.join(map(str, v)) if isinstance(v, list) else v}" for k, v in c.items() if v not in ("", None, []))
    with open(os.path.join(GOLD, "golden.tsv"), "w", encoding="utf-8") as f:
        for g in gold: f.write("\t".join([ctx_line(g["ctx"]), g["text"], " ".join(map(str, g["ids"])), str(g["ustart"]), " ".join(map(str, g["logits"]))]) + "\n")
    print("onnx", os.path.getsize(out) / 1e6, "MB; total outputs", off[-1])


if __name__ == "__main__":
    main()
