#!/usr/bin/env python3
"""The gate a new network has to pass before it ships.

    python gate.py --write-baseline     measure the network in build/ and store it as the baseline
    python gate.py                      measure it and compare with the baseline

No set may lose more than MARGIN (default 2 points of right-when-sure accuracy, 3 of plain accuracy),
and the context and follow-up checks may not lose a single case. Exit code 1 means: do not ship.
"""
import os, sys, json
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import eval as E

BASELINE = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), "data", "baseline.json")
MARGIN_RIGHT = float(os.environ.get("GATE_MARGIN_RIGHT", "0.02"))
MARGIN_ARGMAX = float(os.environ.get("GATE_MARGIN_ARGMAX", "0.03"))


def main():
    scores = E.main()
    if "--write-baseline" in sys.argv:
        json.dump(scores, open(BASELINE, "w"), indent=1, sort_keys=True); print("baseline written:", BASELINE); return 0
    base = json.load(open(BASELINE))
    bad = []
    for name, now in scores.items():
        if name not in base: continue
        was = base[name]
        strict = name in ("ctx", "followups")
        if strict and now["argmax"] < was["argmax"] - 1e-9: bad.append(f"{name}: {was['argmax']:.3f} -> {now['argmax']:.3f}")
        elif not strict and (now["right"] < was["right"] - MARGIN_RIGHT or now["argmax"] < was["argmax"] - MARGIN_ARGMAX):
            bad.append(f"{name}: right {was['right']:.3f} -> {now['right']:.3f}, argmax {was['argmax']:.3f} -> {now['argmax']:.3f}")
    print("GATE:", "FAILED" if bad else "passed"); [print("  ", b) for b in bad]
    return 1 if bad else 0


if __name__ == "__main__":
    sys.exit(main())
