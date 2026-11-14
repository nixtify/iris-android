#!/usr/bin/env python3
"""Assembles the training examples (jsonl) from the sentence banks and the dialogue simulator, and the text corpus for vocabulary pruning."""
import os, sys, json, random, collections, re
sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__)))); sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import gen, gen2, gen3, gen4, skill_templates
from features import compose
from dataset import build_training, read
from featurize import normalize

OUT = os.path.join(os.path.dirname(__file__), "build")
HELD = ("test.tsv", "blind.tsv", "blind2.tsv", "blind3.tsv", "blind4.tsv", "blind5.tsv", "blind6.tsv", "blind7.tsv", "blind8.tsv", "blind9.tsv", "must_work.tsv", "blind_own.tsv")


def main():
    rnd = random.Random(2026)
    held = {normalize(t) for n in HELD for _, t in read(n)}
    base = build_training(None, held)
    ex = gen.first_turn(base, rnd) + gen.simulate(rnd, 0.6) + gen.timetable(rnd) + gen.subject_and_upcoming(rnd)
    ex = [e for e in ex if normalize(e["text"]) not in held or e["ctx"]]
    ex += [e for e in gen2.rows(rnd) if normalize(e["text"]) not in held]
    ex += [e for e in gen3.rows(rnd) if normalize(e["text"]) not in held]
    # The own features: some old rows meant them under the old act names; they move to the new acts, then the composed sentences join in.
    for e in ex: e["act"] = gen4.relabel(e["act"], e["text"])
    ex += [e for e in gen4.rows(rnd) if normalize(e["text"]) not in held]
    # Sentences the skills of the Rust core bring along ([training] in core/crates/iris-skills/data/<skill>/<lang>.toml).
    ex += [e for e in skill_templates.rows(rnd, os.environ.get("SKILLS_DIR", skill_templates.DEFAULT_DIR)) if normalize(e["text"]) not in held]
    for e in ex:
        if e["act"] == "weather": e["heads"].setdefault("wx", "none")
    os.makedirs(OUT, exist_ok=True)
    with open(os.path.join(OUT, "train.jsonl"), "w", encoding="utf-8") as f:
        for e in ex: f.write(json.dumps(e, ensure_ascii=False) + "\n")
    with open(os.path.join(OUT, "corpus.txt"), "w", encoding="utf-8") as f:
        for e in ex:
            c, u = compose(e["ctx"], e["text"]); f.write(c + "\n" + u + "\n")
    print(len(ex), collections.Counter(e["act"] for e in ex).most_common(8))


if __name__ == "__main__":
    main()
